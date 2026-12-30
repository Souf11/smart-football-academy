"""RabbitMQ worker consuming `sfa.analysis.requests` and publishing v1 analysis results."""

from __future__ import annotations

import json
import logging
import tempfile
import threading
import time
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from pathlib import Path
from uuid import uuid4

import pika
import redis

from app.core.config import Settings
from app.core.storage import VideoStorageClient
from app.models.events import AnalysisCompletedEvent, AnalysisFailedEvent, AnalysisRequestedEvent
from app.pipelines.video_analyzer import AnalysisError, analyze_video

logger = logging.getLogger(__name__)


class AnalysisWorker:
    """Background RabbitMQ consumer that processes video analysis jobs."""

    def __init__(self, settings: Settings) -> None:
        self._settings = settings
        self._storage = VideoStorageClient(settings)
        self._stop_event = threading.Event()
        self._thread: threading.Thread | None = None
        self._executor = ThreadPoolExecutor(max_workers=1, thread_name_prefix="sfa-ai-analysis")
        self._local_done: set[str] = set()
        self._local_attempts: Counter[str] = Counter()
        self._redis = redis.Redis(
            host=settings.redis_host,
            port=settings.redis_port,
            db=settings.redis_db,
            decode_responses=True,
            socket_connect_timeout=2,
            socket_timeout=2,
        )
        self.connected = False
        self.processed_count = 0
        self.failed_count = 0

    def start(self) -> None:
        """Start the consumer loop in a daemon thread."""
        if self._thread and self._thread.is_alive():
            return
        self._stop_event.clear()
        self._thread = threading.Thread(target=self._run_loop, name="sfa-ai-worker", daemon=True)
        self._thread.start()

    def stop(self) -> None:
        """Signal the consumer thread to stop."""
        self._stop_event.set()
        if self._thread and self._thread.is_alive():
            self._thread.join(timeout=5)

    def _is_duplicate_job(self, job_id: str) -> bool:
        """Return whether a result for this job was already published."""
        try:
            return bool(self._redis.exists(f"sfa:ai:job:{job_id}:done"))
        except redis.RedisError as exc:
            logger.warning("Redis deduplication unavailable (%s); using in-memory state", exc)
            return job_id in self._local_done

    def _record_attempt(self, job_id: str) -> int:
        """Count attempts so a job that crashes the worker is not redelivered forever."""
        self._local_attempts[job_id] += 1
        key = f"sfa:ai:job:{job_id}:attempts"
        try:
            attempts = int(self._redis.incr(key))
            self._redis.expire(key, self._settings.job_dedup_ttl_seconds)
            return attempts
        except redis.RedisError as exc:
            logger.warning("Redis attempt counter unavailable (%s); using in-memory state", exc)
            return self._local_attempts[job_id]

    def _mark_done(self, job_id: str) -> None:
        """Remember a published result; until then a redelivered job is processed again."""
        self._local_attempts.pop(job_id, None)
        self._local_done.add(job_id)
        try:
            self._redis.set(
                f"sfa:ai:job:{job_id}:done", "1", ex=self._settings.job_dedup_ttl_seconds
            )
        except redis.RedisError as exc:
            logger.warning("Could not record finished job in Redis: %s", exc)

    def _publish_event(
        self,
        channel: pika.adapters.blocking_connection.BlockingChannel,
        routing_key: str,
        payload: dict,
    ) -> None:
        body = json.dumps(payload, default=str).encode("utf-8")
        properties = pika.BasicProperties(
            content_type="application/json",
            delivery_mode=2,
            message_id=str(payload["eventId"]),
        )
        channel.basic_publish(
            exchange=self._settings.analysis_exchange,
            routing_key=routing_key,
            body=body,
            properties=properties,
            mandatory=False,
        )

    def process_message(self, raw_body: bytes) -> tuple[str, dict]:
        """Parse an `analysis.requested` event, run the CV pipeline, and return its outcome."""
        request = AnalysisRequestedEvent.model_validate_json(raw_body)
        if self._is_duplicate_job(str(request.jobId)):
            logger.info("Skipping duplicate jobId=%s", request.jobId)
            return ("duplicate", {})

        try:
            if self._record_attempt(str(request.jobId)) > self._settings.max_job_attempts:
                raise AnalysisError("L’analyse a été interrompue trop de fois.")
            with tempfile.TemporaryDirectory(prefix="sfa-video-") as tmp_dir:
                local_file = Path(tmp_dir) / f"{request.videoId}.mp4"
                self._storage.download_to_file(request.objectKey, local_file)
                analysis = analyze_video(
                    video_path=local_file,
                    team_id=request.teamId,
                    settings=self._settings,
                    calibration=request.calibration,
                )

            completed = AnalysisCompletedEvent(
                eventId=uuid4(),
                academyId=request.academyId,
                jobId=request.jobId,
                videoId=request.videoId,
                teamId=request.teamId,
                completedAt=datetime.now(timezone.utc),
                modelVersion=self._settings.model_version,
                calibrated=analysis.calibrated,
                videoSeconds=analysis.video_seconds,
                analysedSeconds=analysis.analysed_seconds,
                players=analysis.players,
            )
            self.processed_count += 1
            return ("analysis.completed", completed.model_dump(mode="json"))
        except Exception as exc:
            logger.exception("Analysis failed for jobId=%s: %s", request.jobId, exc)
            self.failed_count += 1
            failed = AnalysisFailedEvent(
                eventId=uuid4(),
                academyId=request.academyId,
                jobId=request.jobId,
                videoId=request.videoId,
                teamId=request.teamId,
                completedAt=datetime.now(timezone.utc),
                modelVersion=self._settings.model_version,
                # Internal errors stay in the log; the coach only sees problems with the video.
                reason=(
                    str(exc)[:500]
                    if isinstance(exc, AnalysisError)
                    else "Une erreur technique a interrompu l’analyse."
                ),
            )
            return ("analysis.failed", failed.model_dump(mode="json"))

    def _on_message(self, channel, method, _properties, body: bytes) -> None:
        try:
            # Analyse in another thread so this one keeps answering RabbitMQ heartbeats.
            analysis = self._executor.submit(self.process_message, body)
            while not analysis.done():
                channel.connection.process_data_events(time_limit=0.5)
            routing_key, payload = analysis.result()
            if routing_key != "duplicate":
                self._publish_event(channel, routing_key, payload)
                self._mark_done(payload["jobId"])
            channel.basic_ack(delivery_tag=method.delivery_tag)
        except Exception as exc:
            logger.error("Rejecting invalid message to DLQ: %s", exc)
            channel.basic_nack(delivery_tag=method.delivery_tag, requeue=False)

    def _declare_topology(self, channel) -> None:
        """Declare exchanges, queues, dead-letter queue, and bindings matching the Java services."""
        request_queue = self._settings.analysis_request_queue
        dlx = self._settings.dead_letter_exchange
        dlq = f"{request_queue}.dead"

        channel.exchange_declare(
            exchange=self._settings.analysis_exchange, exchange_type="topic", durable=True
        )
        channel.exchange_declare(exchange=dlx, exchange_type="direct", durable=True)
        channel.queue_declare(queue=dlq, durable=True)
        channel.queue_bind(exchange=dlx, queue=dlq, routing_key=request_queue)
        channel.queue_declare(
            queue=request_queue,
            durable=True,
            arguments={
                "x-dead-letter-exchange": dlx,
                "x-dead-letter-routing-key": request_queue,
            },
        )
        channel.queue_bind(
            exchange=self._settings.analysis_exchange,
            queue=request_queue,
            routing_key=self._settings.analysis_request_routing_key,
        )

    def _run_loop(self) -> None:
        credentials = pika.PlainCredentials(
            self._settings.rabbitmq_username, self._settings.rabbitmq_password
        )
        params = pika.ConnectionParameters(
            host=self._settings.rabbitmq_host,
            port=self._settings.rabbitmq_port,
            virtual_host=self._settings.rabbitmq_vhost,
            credentials=credentials,
            heartbeat=60,
            blocked_connection_timeout=300,
        )

        while not self._stop_event.is_set():
            connection = None
            try:
                connection = pika.BlockingConnection(params)
                channel = connection.channel()
                self._declare_topology(channel)
                channel.basic_qos(prefetch_count=1)
                channel.basic_consume(
                    queue=self._settings.analysis_request_queue,
                    on_message_callback=self._on_message,
                )
                self.connected = True
                logger.info(
                    "AI worker connected to RabbitMQ queue %s",
                    self._settings.analysis_request_queue,
                )

                while not self._stop_event.is_set():
                    connection.process_data_events(time_limit=1.0)
            except Exception as exc:
                self.connected = False
                logger.warning("RabbitMQ worker disconnected (%s); retrying in 5s", exc)
                time.sleep(5)
            finally:
                self.connected = False
                if connection and connection.is_open:
                    try:
                        connection.close()
                    except Exception:
                        pass
