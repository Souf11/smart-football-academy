"""QA regression and edge-case tests for the AI Engine and CV pipeline."""

from __future__ import annotations

import os
from unittest.mock import MagicMock

import numpy as np
import pytest
from fastapi.testclient import TestClient

os.environ.setdefault("ENABLE_WORKER", "false")

from app.api.main import app
from app.models.events import PitchCalibration
from app.pipelines.detector import Detections, PlayerDetector
from app.pipelines.geometry import image_to_pitch
from app.pipelines.metrics import heat_zones
from app.pipelines.tracker import Observation, Track, shirt_colour
from app.pipelines.video_analyzer import _limit_squad, _on_pitch


def _full_pitch() -> PitchCalibration:
    corners = [(0.1, 0.1), (0.9, 0.1), (0.9, 0.9), (0.1, 0.9)]
    return PitchCalibration(
        atSeconds=0.0,
        points=[{"x": x, "y": y} for x, y in corners],
    )


def _obs(
    time: float,
    x: float,
    y: float,
    colour: np.ndarray | None = None,
    *,
    is_goalkeeper: bool = False,
) -> Observation:
    pt = np.array([x, y], dtype=float)
    return Observation(
        time=time,
        segment=0,
        box=np.array([x - 5, y - 15, x + 5, y], dtype=float),
        point=pt,
        ground=pt,
        size=15.0,
        score=0.9,
        colour=np.array([220.0, 128.0, 128.0]) if colour is None else colour,
        is_goalkeeper=is_goalkeeper,
    )


def test_ready_endpoint_contract() -> None:
    with TestClient(app) as client:
        response = client.get("/ready")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ready"
    assert body["analyticsEngine"] == "football-performance-ai"
    assert body["exchange"] == "sfa.analysis.events"
    assert body["queue"] == "sfa.analysis.requests"
    assert isinstance(body["processedJobs"], int)
    assert isinstance(body["failedJobs"], int)


def test_events_from_owners_empty_and_single_team() -> None:
    with TestClient(app) as client:
        empty = client.post(
            "/v1/events/from-owners",
            json={"fps": 25.0, "owners": [], "target": "T", "team_of": {"T": 0}},
        )
        assert empty.status_code == 200
        assert empty.json()["segments"] == []
        assert empty.json()["events"] == []

        single = client.post(
            "/v1/events/from-owners",
            json={"fps": 25.0, "owners": ["T"] * 25, "target": "T", "team_of": {"T": 0}},
        )
        assert single.status_code == 200
        assert len(single.json()["segments"]) == 1
        assert single.json()["stats"]["possessions"] == 1


def test_heat_zones_handles_empty_and_clamps_out_of_bounds() -> None:
    assert heat_zones(np.zeros((0, 2))) == []
    zones = heat_zones(np.array([[-0.5, 1.5], [0.5, 0.5], [0.5, 0.5]]))
    assert len(zones) == 2
    assert all(0.0 <= z.x <= 100.0 and 0.0 <= z.y <= 100.0 for z in zones)
    assert max(z.intensity for z in zones) == pytest.approx(1.0)


def test_on_pitch_rejects_sideline_staff_and_keeps_center_player() -> None:
    calibration = _full_pitch()
    to_pitch = image_to_pitch(calibration, 1000, 1000)
    # y=95 px is just outside top touchline (100 px)
    sideline = Track(1, [_obs(i * 0.2, 500.0, 95.0) for i in range(10)])
    # y=500 px is dead center of pitch
    midfield = Track(2, [_obs(i * 0.2, 500.0, 500.0) for i in range(10)])
    assert _on_pitch(sideline, calibration, to_pitch, 0) is False
    assert _on_pitch(midfield, calibration, to_pitch, 0) is True


def test_overhead_shirt_colour_ignores_dark_cast_shadow() -> None:
    # Build a synthetic overhead crop: bright red shirt on top, jet-black shadow below.
    crop = np.zeros((40, 40, 3), dtype=np.uint8)
    crop[:20, :] = (30, 30, 230)  # BGR red
    crop[20:, :] = (5, 5, 5)  # cast shadow
    grass = np.array([120.0, 95.0, 160.0])  # typical green turf in Lab
    colour = shirt_colour(crop, np.array([0, 0, 40, 40], dtype=float), grass, upright=False)
    # Lightness must reflect the sunlit shirt, not the black shadow (L < 45).
    assert colour[0] > 80.0


def test_limit_squad_preserves_goalkeepers_separately_from_ten_outfield() -> None:
    outfield = [Track(i, [_obs(t * 0.2, float(i), 50.0) for t in range(30)]) for i in range(12)]
    gk = Track(99, [_obs(t * 0.2, 10.0, 50.0, is_goalkeeper=True) for t in range(10)])
    tracks = [*outfield, gk]
    groups: list[str | None] = ["A"] * 12 + [None]
    kept, kept_groups = _limit_squad(tracks, groups)
    assert kept_groups.count("A") == 10
    assert kept_groups.count(None) == 1
    assert any(t.track_id == 99 for t in kept)


def test_multiclass_detector_drops_referee_and_flags_goalkeeper() -> None:
    detector = object.__new__(PlayerDetector)
    detector._device = "cpu"
    detector._confidence = 0.25
    detector._player = 2
    detector._goalkeeper = 1
    detector._ball = 0
    detector._player_classes = [2, 1]
    detector._scale = 1.0

    fake_boxes = MagicMock()
    fake_boxes.__len__.return_value = 4
    fake_boxes.xyxy.cpu.return_value.numpy.return_value = np.array(
        [
            [10, 10, 30, 50],  # player
            [100, 10, 120, 50],  # goalkeeper
            [200, 10, 220, 50],  # referee (must be dropped)
            [300, 300, 310, 310],  # ball
        ],
        dtype=float,
    )
    fake_boxes.conf.cpu.return_value.numpy.return_value = np.array([0.9, 0.85, 0.88, 0.7])
    fake_boxes.cls.cpu.return_value.numpy.return_value = np.array([2, 1, 3, 0])

    fake_result = MagicMock()
    fake_result.boxes = fake_boxes
    detector._model = MagicMock()
    detector._model.predict.return_value = [fake_result]

    frame = np.zeros((400, 400, 3), dtype=np.uint8)
    # Verify _run explicitly excludes referee class 3 from predict(..., classes=...)
    out: Detections = detector._run(frame, 1.0, None)
    called_classes = detector._model.predict.call_args.kwargs["classes"]
    assert 3 not in called_classes
    assert set(called_classes) == {0, 1, 2}
    # And even if a referee box were returned, it is excluded from player outputs.
    assert len(out.boxes) == 2
    assert out.is_goalkeeper is not None
    assert sorted(bool(x) for x in out.is_goalkeeper) == [False, True]
    assert len(out.ball_boxes) == 1
