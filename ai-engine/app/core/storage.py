"""MinIO / S3 object storage client for downloading raw video assets."""

from pathlib import Path
from urllib.parse import urlparse

from minio import Minio

from app.core.config import Settings


class VideoStorageClient:
    """Downloads video objects from the private MinIO bucket."""

    def __init__(self, settings: Settings) -> None:
        endpoint = settings.minio_endpoint
        secure = settings.minio_secure
        if endpoint.startswith(("http://", "https://")):
            parsed = urlparse(endpoint)
            endpoint = parsed.netloc
            secure = parsed.scheme == "https"
        self._bucket = settings.minio_bucket
        self._client = Minio(
            endpoint,
            access_key=settings.minio_access_key,
            secret_key=settings.minio_secret_key,
            secure=secure,
        )

    def download_to_file(self, object_key: str, destination: Path) -> Path:
        """Download `object_key` from the configured bucket into `destination`."""
        destination.parent.mkdir(parents=True, exist_ok=True)
        self._client.fget_object(self._bucket, object_key, str(destination))
        return destination
