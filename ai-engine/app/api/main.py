"""FastAPI entrypoint for the Smart Football Academy AI Engine."""

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from prometheus_fastapi_instrumentator import Instrumentator
from pydantic import BaseModel

from app.core.config import get_settings
from app.workers.analysis_worker import AnalysisWorker
from football_ai.analytics import all_player_summary
from football_ai.events import build_possession_segments, classify_events, summarise_target
from football_ai.performance import player_performance

settings = get_settings()
logging.basicConfig(level=getattr(logging, settings.log_level.upper(), logging.INFO))
worker = AnalysisWorker(settings)


class OwnerSequenceRequest(BaseModel):
    """Request payload for the synchronous football_ai event/performance endpoint."""

    fps: float = 25.0
    owners: list[str | None]
    target: str
    team_of: dict[str, int]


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
        "analyticsEngine": "football-performance-ai",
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
        "analyticsEngine": "football-performance-ai",
    }


@app.post("/v1/events/from-owners")
def events_from_owners(req: OwnerSequenceRequest) -> dict:
    """Synchronous football-performance-ai event, summary and performance analysis."""
    segs = build_possession_segments(req.owners, fps=req.fps)
    events = classify_events(segs, target=req.target, team_of=req.team_of, fps=req.fps)
    stats = summarise_target(segs, events, target=req.target, team_of=req.team_of, fps=req.fps)
    return {
        "segments": [s.to_dict() for s in segs],
        "events": events,
        "stats": stats,
        "all_players": all_player_summary(segs, team_of=req.team_of, fps=req.fps),
        "performance": player_performance(
            segs,
            team_of=req.team_of,
            fps=req.fps,
            target=req.target,
            clip_duration_s=len(req.owners) / req.fps,
        ),
    }
