"""Unit tests for the AI Engine FastAPI service, CV pipeline, and RabbitMQ contract."""

import json
import os
import threading
from pathlib import Path
from unittest.mock import MagicMock, patch
from uuid import uuid4

os.environ.setdefault("ENABLE_WORKER", "false")

import cv2
import numpy as np
import pytest
from fastapi.testclient import TestClient

from app.api.main import app
from app.core.config import Settings
from app.models.events import AnalysisCompletedEvent, AnalysisFailedEvent, PitchCalibration
from app.pipelines.ball import BallSighting, follow_ball, possession
from app.pipelines.detector import Detections, merge_overlapping
from app.pipelines.geometry import apply_homography, image_to_pitch
from app.pipelines.metrics import measure
from app.pipelines.tracker import Observation
from app.pipelines.video_analyzer import AnalysisError, _looks_like_non_player, analyze_video
from app.workers.analysis_worker import AnalysisWorker

SETTINGS = Settings(enable_worker=False)


PLAYERS = [((230, 230, 230), 30 + 18 * i) for i in range(4)] + [
    ((160, 60, 30), 110 + 18 * i) for i in range(4)
]


def _create_synthetic_video(path: Path, seconds: float = 6.0, pan: float = 0.0) -> Path:
    """Eight players in two shirts crossing a 105 x 68 m pitch at 4 px (= 1 m) per metre."""
    writer = cv2.VideoWriter(str(path), cv2.VideoWriter_fourcc(*"mp4v"), 10.0, (640, 400))
    rng = np.random.default_rng(1)
    pitch = np.full((400, 900, 3), (60, 140, 60), np.uint8)
    noise = rng.integers(-18, 18, (100, 225, 1)).astype(np.float32)
    pitch = np.clip(pitch + cv2.resize(noise, (900, 400))[..., None], 0, 255).astype(np.uint8)
    for frame_number in range(int(seconds * 10)):
        now = frame_number / 10
        offset = round(pan * now)
        frame = pitch[:, offset : offset + 640].copy()
        for index, (colour, y) in enumerate(PLAYERS):
            x = 60 + 12 * now + 5 * index - offset  # 12 px/s is 3 m/s, or 10.8 km/h
            cv2.rectangle(frame, (round(x) - 5, y - 5), (round(x) + 5, y + 5), colour, -1)
        writer.write(frame)
    writer.release()
    return path


def _detect_shirts(frame: np.ndarray, _region: np.ndarray | None) -> Detections:
    """Stands in for the neural network: finds anything that is not grass."""
    blurred = frame.astype(int)
    shirts = (np.abs(blurred - [60, 140, 60]).max(axis=2) > 60).astype(np.uint8)
    _, _, stats, _ = cv2.connectedComponentsWithStats(shirts)
    stats = stats[1:][stats[1:, 4] > 30].astype(float)
    boxes = np.column_stack(
        [stats[:, 0], stats[:, 1], stats[:, 0] + stats[:, 2], stats[:, 1] + stats[:, 3]]
    )
    return Detections(boxes, np.full(len(boxes), 0.9), np.zeros((0, 4)), np.zeros(0))


def _full_pitch() -> PitchCalibration:
    corners = [(20, 20), (440, 20), (440, 292), (20, 292)]
    return PitchCalibration(atSeconds=0, points=[{"x": x / 640, "y": y / 400} for x, y in corners])


def test_health_endpoint() -> None:
    with TestClient(app) as client:
        response = client.get("/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ok"
    assert "modelVersion" in body
    assert body["analyticsEngine"] == "football-performance-ai"


def test_events_from_owners_endpoint() -> None:
    payload = {
        "fps": 25.0,
        "owners": ["T"] * 10 + [None] * 5 + ["A"] * 10,
        "target": "T",
        "team_of": {"T": 0, "A": 0},
    }
    with TestClient(app) as client:
        response = client.post("/v1/events/from-owners", json=payload)
    assert response.status_code == 200
    body = response.json()
    assert "segments" in body
    assert "events" in body
    assert "stats" in body
    assert "all_players" in body
    assert "performance" in body


def test_manager_like_ungrouped_track_is_filtered() -> None:
    from app.models.events import PlayerResult
    from app.pipelines.tracker import Track

    calibration = _full_pitch()
    to_pitch = image_to_pitch(calibration, 640, 400)
    # Slow dark-jacket person near the top touchline (y=25 px -> ~1.25 m inside).
    obs = Observation(
        time=0.0,
        segment=0,
        box=np.array([100, 10, 110, 25], float),
        point=np.array([105, 17.5], float),
        ground=np.array([105, 25.0], float),
        size=10.0,
        score=0.8,
        colour=np.array([35, 38, 47], float),
    )
    track = Track(track_id=33, observations=[obs])
    base = dict(
        trackingId="track-33",
        playerId=uuid4(),
        jerseyNumber=28,
        playerName="Joueur détecté 28",
        distanceKm=0.009,
        sprints=0,
        topSpeedKmh=5.4,
        avgSpeedKmh=4.0,
        highIntensityKm=0.0,
        confidence=0.6,
        observedSeconds=8.6,
        shirtColour="#23262f",
        heatZones=[],
        aiSummary="",
        track=[],
    )
    manager = PlayerResult(**base, teamGroup=None)
    player_a = PlayerResult(**base, teamGroup="A")
    assert _looks_like_non_player(manager, track, calibration, to_pitch, 0) is True
    assert _looks_like_non_player(player_a, track, calibration, to_pitch, 0) is False

    # A stationary goalkeeper detected as class "goalkeeper" must NOT be dropped.
    gk_obs = [
        Observation(
            time=i * 0.2,
            segment=0,
            box=obs.box,
            point=obs.point,
            ground=obs.ground,
            size=obs.size,
            score=0.9,
            colour=obs.colour,
            is_goalkeeper=True,
        )
        for i in range(4)
    ]
    gk_track = Track(track_id=99, observations=gk_obs)
    assert gk_track.is_goalkeeper is True
    assert _looks_like_non_player(manager, gk_track, calibration, to_pitch, 0) is False


def test_squad_is_limited_to_ten_outfield_per_team_by_merging_fragments() -> None:
    from app.pipelines.tracker import Track
    from app.pipelines.video_analyzer import _limit_squad

    def track(track_id: int, start: int, count: int) -> Track:
        spot = np.array([float(track_id), 0.0])
        items = [
            Observation(i / 5, 0, np.zeros(4), spot, spot, 10.0, 0.9, np.zeros(3))
            for i in range(start, start + count)
        ]
        return Track(track_id, items)

    full = [track(i, 0, 100) for i in range(10)]  # ten outfield players seen the whole clip
    fragment = track(99, 101, 20)  # eleventh track: same player re-found later
    overlapping = track(98, 10, 20)  # seen at the same time as everyone: a duplicate
    tracks = [*full, fragment, overlapping]
    kept, groups = _limit_squad(tracks, ["A"] * len(tracks))
    assert len(kept) == 10 and groups == ["A"] * 10
    assert sum(len(t.observations) for t in kept) == 10 * 100 + 20


def test_tracker_does_not_switch_ids_between_opposing_kits() -> None:
    from app.pipelines.tracker import PlayerTracker

    tracker = PlayerTracker()
    white = np.array([240.0, 125.0, 125.0])  # white shirt in Lab
    green = np.array([215.0, 80.0, 175.0])  # neon-green shirt in Lab

    def obs(t: float, x: float, colour: np.ndarray) -> Observation:
        pt = np.array([x, 50.0])
        return Observation(t, 0, np.array([x - 5, 40, x + 5, 60], float), pt, pt, 20.0, 0.9, colour)

    tracker.update([obs(0.0, 100.0, white), obs(0.0, 105.0, green)], 0.0, 0)
    # Opposing players cross right onto each other's positions: colour gate must keep IDs separate.
    tracker.update([obs(0.2, 105.0, white), obs(0.2, 100.0, green)], 0.2, 0)
    assert len(tracker.tracks) == 2
    assert np.allclose(tracker.tracks[0].observations[-1].colour, white)
    assert np.allclose(tracker.tracks[1].observations[-1].colour, green)


@pytest.mark.parametrize("pan", [0.0, 15.0])
def test_players_are_measured_in_metres_even_when_the_camera_moves(
    tmp_path: Path, pan: float
) -> None:
    video = _create_synthetic_video(tmp_path / "match.mp4", pan=pan)
    result = analyze_video(video, uuid4(), SETTINGS, _full_pitch(), _detect_shirts)

    assert result.calibrated
    assert len(result.players) == len(PLAYERS)
    for player in result.players:
        assert player.distanceKm == pytest.approx(0.0177, abs=0.0012)
        assert player.topSpeedKmh == pytest.approx(10.8, abs=0.8)
        assert player.sprints == 0
        assert player.thumbnail and player.track
    groups = sorted(p.teamGroup or "-" for p in result.players)
    assert groups == ["A"] * 4 + ["B"] * 4


def test_nothing_is_invented_when_it_cannot_be_measured(tmp_path: Path) -> None:
    video = _create_synthetic_video(tmp_path / "match.mp4")
    result = analyze_video(video, uuid4(), SETTINGS, detect=_detect_shirts)

    assert not result.calibrated
    for player in result.players:
        assert player.distanceKm is player.topSpeedKmh is player.sprints is None
        assert player.passes is player.shots is player.teamPossessionPct is None


def test_a_video_without_players_fails_with_a_clear_reason(tmp_path: Path) -> None:
    video = _create_synthetic_video(tmp_path / "match.mp4", seconds=2)
    empty = Detections(np.zeros((0, 4)), np.zeros(0), np.zeros((0, 4)), np.zeros(0))
    with pytest.raises(AnalysisError, match="Aucun joueur"):
        analyze_video(video, uuid4(), SETTINGS, detect=lambda *_: empty)
    (tmp_path / "broken.mp4").write_bytes(b"not a video")
    with pytest.raises(AnalysisError, match="illisible"):
        analyze_video(tmp_path / "broken.mp4", uuid4(), SETTINGS, detect=lambda *_: empty)


def test_time_budget_reports_the_part_that_was_covered(tmp_path: Path) -> None:
    video = _create_synthetic_video(tmp_path / "match.mp4")
    clock = iter(range(1000))
    settings = SETTINGS.model_copy(update={"max_processing_seconds": 20})
    with patch("app.pipelines.video_analyzer.time.monotonic", lambda: next(clock)):
        result = analyze_video(video, uuid4(), settings, detect=_detect_shirts)
    assert result.video_seconds == 6.0
    assert result.analysed_seconds == pytest.approx(4.0, abs=0.3)


@pytest.mark.parametrize("area, expected", [("FULL", (105, 68)), ("LEFT_HALF", (52.5, 68))])
def test_marked_corners_map_to_the_chosen_area(area: str, expected: tuple[float, float]) -> None:
    points = [
        {"x": 0.2, "y": 0.2},
        {"x": 0.7, "y": 0.25},
        {"x": 0.9, "y": 0.9},
        {"x": 0.1, "y": 0.8},
    ]
    calibration = PitchCalibration(atSeconds=0, area=area, points=points)
    matrix = image_to_pitch(calibration, 1000, 500)
    corners = apply_homography(matrix, np.array([[200, 100], [900, 450]]))
    assert corners[0] == pytest.approx([0, 0], abs=1e-3)
    assert corners[1] == pytest.approx(expected, abs=1e-3)


def test_speed_ignores_noise_and_long_gaps() -> None:
    times = np.arange(0, 20, 0.2)
    still = np.random.default_rng(0).normal(0, 0.1, (len(times), 2))
    assert measure([(times, still)], 22, 16).top_speed_kmh < 3
    # Unseen for ten seconds, then 50 m away: that run was not observed, so it is not counted.
    path = np.column_stack([np.where(times < 5, 0.0, 50.0), np.zeros(len(times))])
    seen = (times < 5) | (times > 15)
    assert measure([(times[seen], path[seen])], 22, 16).distance_m < 1
    sprint = np.column_stack([times * 7, np.zeros(len(times))])  # 25.2 km/h
    result = measure([(times, sprint)], 22, 16)
    assert (result.sprints, round(result.top_speed_kmh, 1)) == (1, 25.2)


def test_players_cut_by_a_tile_edge_are_counted_once() -> None:
    boxes = np.array([[0, 0, 10, 20], [0, 0, 10, 9], [1, 0, 11, 20], [40, 0, 50, 20]], float)
    kept = merge_overlapping(boxes, np.array([0.9, 0.6, 0.8, 0.7]))
    assert sorted(kept) == [0, 3]


def _sighting(time: float, x: float, score: float = 0.6) -> BallSighting:
    return BallSighting(time, 0, np.array([x, 0.0]), score, 10.0)


def test_ball_path_ignores_fixed_marks_and_impossible_jumps() -> None:
    items = [_sighting(i / 5, 5.0 * i) for i in range(50)]
    items += [_sighting(i / 5, 900.0, 0.9) for i in range(50)]  # a penalty spot
    items.append(_sighting(4.0, 5000.0, 0.7))
    path = follow_ball(items, 10.0)
    assert len(path) == 50
    assert all(p.point[0] < 300 for p in path.values())


def test_possession_needs_a_visible_ball_and_counts_control_time() -> None:
    def player(x: float) -> list[Observation]:
        spot = np.array([x, 0.0])
        return [
            Observation(i / 5, 0, np.zeros(4), spot, spot, 10.0, 0.9, np.zeros(3))
            for i in range(100)
        ]

    players = [("A", player(0.0)), ("B", player(200.0))]
    path = {i / 5: _sighting(i / 5, 0.0 if i < 75 else 200.0) for i in range(100)}
    assert possession(path, players, 100, 0.2) == pytest.approx({"A": 75.0, "B": 25.0})
    rarely_seen = {t: s for t, s in path.items() if t < 5}
    assert possession(rarely_seen, players, 100, 0.2) is None


def test_worker_process_message_and_deduplication(tmp_path: Path) -> None:
    video_path = _create_synthetic_video(tmp_path / "clip.mp4")
    worker = AnalysisWorker(SETTINGS)
    worker._redis = MagicMock()
    worker._redis.exists.side_effect = [0, 1]
    worker._redis.incr.return_value = 1
    worker._storage = MagicMock()
    worker._storage.download_to_file.side_effect = lambda _key, dest: (
        dest.write_bytes(video_path.read_bytes()) or dest
    )

    job_id = str(uuid4())
    payload = json.dumps(
        {
            "schemaVersion": 1,
            "eventId": job_id,
            "type": "analysis.requested",
            "academyId": str(uuid4()),
            "jobId": job_id,
            "videoId": str(uuid4()),
            "teamId": str(uuid4()),
            "title": "U17 Match",
            "category": "U17",
            "objectKey": "academy/team/video.mp4",
            "calibration": _full_pitch().model_dump(mode="json"),
            "createdAt": "2026-12-25T10:00:00Z",
        }
    ).encode("utf-8")

    with patch("app.pipelines.video_analyzer.PlayerDetector") as detector:
        detector.return_value.detect = _detect_shirts
        routing_key, event = worker.process_message(payload)
    assert routing_key == "analysis.completed"
    validated = AnalysisCompletedEvent.model_validate(event)
    assert str(validated.jobId) == job_id
    assert validated.calibrated and validated.players[0].distanceKm is not None

    dup_key, _ = worker.process_message(payload)
    assert dup_key == "duplicate"


def test_worker_emits_failed_event_on_download_error() -> None:
    settings = Settings(enable_worker=False)
    worker = AnalysisWorker(settings)
    worker._redis = MagicMock()
    worker._redis.exists.return_value = 0
    worker._redis.incr.return_value = 1
    worker._storage = MagicMock()
    worker._storage.download_to_file.side_effect = RuntimeError("MinIO object missing")

    job_id = str(uuid4())
    payload = json.dumps(
        {
            "schemaVersion": 1,
            "eventId": job_id,
            "type": "analysis.requested",
            "academyId": str(uuid4()),
            "jobId": job_id,
            "videoId": str(uuid4()),
            "teamId": str(uuid4()),
            "title": "U17 Match",
            "category": "U17",
            "objectKey": "academy/team/missing.mp4",
            "createdAt": "2026-12-25T10:00:00Z",
        }
    ).encode("utf-8")

    routing_key, event = worker.process_message(payload)
    assert routing_key == "analysis.failed"
    validated = AnalysisFailedEvent.model_validate(event)
    assert str(validated.jobId) == job_id


def test_worker_declares_complete_rabbitmq_topology() -> None:
    settings = Settings(enable_worker=False)
    worker = AnalysisWorker(settings)
    channel = MagicMock()

    worker._declare_topology(channel)

    channel.exchange_declare.assert_any_call(
        exchange="sfa.analysis.events", exchange_type="topic", durable=True
    )
    channel.exchange_declare.assert_any_call(
        exchange="sfa.analysis.dead", exchange_type="direct", durable=True
    )
    channel.queue_declare.assert_any_call(queue="sfa.analysis.requests.dead", durable=True)
    channel.queue_bind.assert_any_call(
        exchange="sfa.analysis.dead",
        queue="sfa.analysis.requests.dead",
        routing_key="sfa.analysis.requests",
    )
    channel.queue_bind.assert_any_call(
        exchange="sfa.analysis.events",
        queue="sfa.analysis.requests",
        routing_key="analysis.requested",
    )


class _FakeRedis:
    """Keeps state across worker instances, as a real Redis does across restarts."""

    def __init__(self) -> None:
        self.data: dict[str, int | str] = {}

    def exists(self, key: str) -> int:
        return int(key in self.data)

    def incr(self, key: str) -> int:
        self.data[key] = int(self.data.get(key, 0)) + 1
        return self.data[key]

    def expire(self, _key: str, _seconds: int) -> None:
        pass

    def set(self, key: str, value: str, ex: int) -> None:
        self.data[key] = value


def _request(job_id: str) -> bytes:
    return json.dumps(
        {
            "schemaVersion": 1,
            "eventId": job_id,
            "type": "analysis.requested",
            "academyId": str(uuid4()),
            "jobId": job_id,
            "videoId": str(uuid4()),
            "teamId": str(uuid4()),
            "title": "U17 Match",
            "category": "U17",
            "objectKey": "academy/team/video.mp4",
            "createdAt": "2026-12-25T10:00:00Z",
        }
    ).encode("utf-8")


def _worker(state: _FakeRedis) -> AnalysisWorker:
    worker = AnalysisWorker(Settings(enable_worker=False))
    worker._redis = state
    worker._storage = MagicMock()
    worker._storage.download_to_file.side_effect = RuntimeError("unavailable")
    return worker


def test_job_interrupted_before_publishing_is_processed_again_after_a_restart() -> None:
    state, body = _FakeRedis(), _request(str(uuid4()))
    # The first worker finishes the analysis but dies before publishing its result.
    assert _worker(state).process_message(body)[0] == "analysis.failed"

    channel = MagicMock()
    restarted = _worker(state)
    restarted._on_message(channel, MagicMock(delivery_tag=1), None, body)
    channel.basic_publish.assert_called_once()
    channel.basic_ack.assert_called_once_with(delivery_tag=1)

    restarted._on_message(channel, MagicMock(delivery_tag=2), None, body)
    channel.basic_publish.assert_called_once()
    channel.basic_ack.assert_called_with(delivery_tag=2)


def test_job_that_keeps_crashing_the_worker_is_reported_as_failed() -> None:
    state, body = _FakeRedis(), _request(str(uuid4()))
    for _ in range(3):
        _worker(state).process_message(body)
    worker = _worker(state)
    routing_key, event = worker.process_message(body)
    assert routing_key == "analysis.failed"
    assert "interrompue" in event["reason"]
    worker._storage.download_to_file.assert_not_called()


def test_heartbeats_are_served_while_a_video_is_analysed() -> None:
    worker = _worker(_FakeRedis())
    heartbeat = threading.Event()

    def download(_key: str, _dest: Path) -> None:
        assert heartbeat.wait(5), "RabbitMQ was not serviced during the analysis"
        raise RuntimeError("unavailable")

    worker._storage.download_to_file.side_effect = download
    channel = MagicMock()
    channel.connection.process_data_events.side_effect = lambda time_limit: heartbeat.set()
    worker._on_message(channel, MagicMock(delivery_tag=1), None, _request(str(uuid4())))
    assert json.loads(channel.basic_publish.call_args.kwargs["body"])["reason"].startswith(
        "Une erreur technique"
    )
