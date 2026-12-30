"""Unit tests for the AI Engine FastAPI service, CV pipeline, and RabbitMQ contract."""

import json
import os
import threading
from pathlib import Path
from unittest.mock import MagicMock
from uuid import uuid4

os.environ.setdefault("ENABLE_WORKER", "false")

import cv2
import numpy as np
from fastapi.testclient import TestClient

from app.api.main import app
from app.core.config import Settings
from app.models.events import AnalysisCompletedEvent, AnalysisFailedEvent
from app.pipelines.video_analyzer import analyze_video
from app.workers.analysis_worker import AnalysisWorker


def _create_synthetic_video(path: Path, frames: int = 16) -> Path:
    fourcc = cv2.VideoWriter_fourcc(*"mp4v")
    writer = cv2.VideoWriter(str(path), fourcc, 8.0, (320, 180))
    for i in range(frames):
        frame = np.zeros((180, 320, 3), dtype=np.uint8)
        frame[:, :] = (34, 139, 34)  # green pitch background
        cx = 40 + i * 12
        cy = 90 + (i % 4) * 5
        cv2.circle(frame, (cx, cy), 12, (255, 255, 255), -1)
        writer.write(frame)
    writer.release()
    return path


def test_health_endpoint() -> None:
    with TestClient(app) as client:
        response = client.get("/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ok"
    assert "modelVersion" in body


def test_analyze_video_produces_valid_player_results(tmp_path: Path) -> None:
    video_path = _create_synthetic_video(tmp_path / "sample.mp4")
    settings = Settings(enable_worker=False, sample_fps=8.0)

    results = analyze_video(
        video_path=video_path,
        team_id=uuid4(),
        title="U15 Training",
        category="U15",
        settings=settings,
    )

    assert len(results) >= 1
    for player in results:
        assert 1 <= player.jerseyNumber <= 99
        assert 0.0 <= player.distanceKm <= 30.0
        assert 0.0 <= player.topSpeedKmh <= 60.0
        assert 0.0 <= player.confidence <= 1.0
        assert len(player.heatZones) >= 1


def test_worker_process_message_and_deduplication(tmp_path: Path) -> None:
    video_path = _create_synthetic_video(tmp_path / "clip.mp4")
    settings = Settings(enable_worker=False, sample_fps=8.0)
    worker = AnalysisWorker(settings)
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
            "createdAt": "2026-12-25T10:00:00Z",
        }
    ).encode("utf-8")

    routing_key, event = worker.process_message(payload)
    assert routing_key == "analysis.completed"
    validated = AnalysisCompletedEvent.model_validate(event)
    assert str(validated.jobId) == job_id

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
    assert "interrupted" in event["reason"]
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
    assert json.loads(channel.basic_publish.call_args.kwargs["body"])["reason"] == "unavailable"
