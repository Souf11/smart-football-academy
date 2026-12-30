"""Configuration settings for the AI Engine."""

from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Runtime settings loaded from environment variables."""

    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "smart-football-ai-engine"
    app_version: str = "1.0.0"
    model_version: str = "sfa-cv-pipeline:1.0.0"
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
    yolo_weights_path: str = ""
    sample_fps: float = 2.0
    max_frames_to_process: int = 300
    default_sprint_kmh: float = 22.0
    default_high_intensity_kmh: float = 16.0
    enable_worker: bool = True


@lru_cache
def get_settings() -> Settings:
    """Return cached application settings."""
    return Settings()
