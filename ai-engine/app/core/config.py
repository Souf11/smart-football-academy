"""Configuration settings for the AI Engine."""

from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

DEFAULT_WEIGHTS = Path(__file__).resolve().parents[2] / "models" / "sfa-multiclass-v1.pt"


class Settings(BaseSettings):
    """Runtime settings loaded from environment variables."""

    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "smart-football-ai-engine"
    app_version: str = "1.0.0"
    model_version: str = "sfa-multiclass-tracking:3.0.0"
    log_level: str = "INFO"

    # RabbitMQ
    rabbitmq_host: str = "rabbitmq"
    rabbitmq_port: int = 5672
    rabbitmq_username: str = "academy"
    rabbitmq_password: str = "academy"
    rabbitmq_vhost: str = "/"
    analysis_exchange: str = "sfa.analysis.events"
    dead_letter_exchange: str = "sfa.analysis.dead"
    analysis_request_queue: str = "sfa.analysis.requests"
    analysis_request_routing_key: str = "analysis.requested"

    # MinIO / S3
    minio_endpoint: str = "minio:9000"
    minio_access_key: str = "minioadmin"
    minio_secret_key: str = "minioadmin"
    minio_bucket: str = "sfa-videos"
    minio_secure: bool = False

    # Redis (deduplication & job state)
    redis_host: str = "redis"
    redis_port: int = 6379
    redis_db: int = 0
    job_dedup_ttl_seconds: int = 604800  # 7 days
    max_job_attempts: int = 3

    # Pipeline tuning
    yolo_weights_path: str = str(DEFAULT_WEIGHTS)
    inference_device: str = ""  # empty picks CUDA, then Apple GPU, then CPU
    detection_confidence: float = 0.25
    sample_fps: float = 5.0
    # Stop reading a long video after this time and report the part that was covered.
    # Keep it below video-service's result timeout (two hours by default).
    max_processing_seconds: float = 5400.0
    default_sprint_kmh: float = 22.0
    default_high_intensity_kmh: float = 16.0
    enable_worker: bool = True


@lru_cache
def get_settings() -> Settings:
    """Return cached application settings."""
    return Settings()
