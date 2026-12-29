"""FastAPI entrypoint for the Smart Football Academy AI Engine."""

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from prometheus_fastapi_instrumentator import Instrumentator

from app.core.config import get_settings
from app.workers.analysis_worker import AnalysisWorker

settings = get_settings()
logging.basicConfig(level=getattr(logging, settings.log_level.upper(), logging.INFO))
worker = AnalysisWorker(settings)


@asynccontextmanager
async def lifespan(_app: FastAPI):
    """Manage background RabbitMQ worker lifecycle."""
    if settings.enable_worker:
        worker.start()
    try:
        yield
    finally:
        worker.stop()


app = FastAPI(
    title="Smart Football Academy AI Engine",
    version=settings.app_version,
    lifespan=lifespan,
)

Instrumentator().instrument(app).expose(app, endpoint="/metrics")


@app.get("/health")
def health() -> dict:
    """Liveness probe used by Docker/Kubernetes."""
    return {
        "status": "ok",
        "service": settings.app_name,
        "modelVersion": settings.model_version,
    }


@app.get("/ready")
def ready() -> dict:
    """Readiness probe reporting RabbitMQ worker connection and job counts."""
    return {
        "status": "ready" if (not settings.enable_worker or worker.connected) else "connecting",
        "workerEnabled": settings.enable_worker,
        "rabbitConnected": worker.connected,
        "exchange": settings.analysis_exchange,
        "queue": settings.analysis_request_queue,
        "processedJobs": worker.processed_count,
        "failedJobs": worker.failed_count,
    }
