"""Pydantic schemas matching the Spring Boot RabbitMQ v1 contract."""

from datetime import datetime
from typing import Literal
from uuid import UUID

from pydantic import BaseModel, Field


class AnalysisRequestedEvent(BaseModel):
    """Inbound event published by video-service on routing key `analysis.requested`."""

    schemaVersion: Literal[1] = 1
    eventId: UUID
    type: Literal["analysis.requested"]
    academyId: UUID
    jobId: UUID
    videoId: UUID
    teamId: UUID
    matchId: UUID | None = None
    title: str = Field(min_length=1, max_length=200)
    category: str = Field(min_length=1, max_length=30)
    objectKey: str = Field(min_length=1)
    createdAt: datetime


class HeatZone(BaseModel):
    """Normalized pitch coordinate (0-100) and intensity (0-1)."""

    x: float = Field(ge=0.0, le=100.0)
    y: float = Field(ge=0.0, le=100.0)
    intensity: float = Field(ge=0.0, le=1.0)


class PlayerResult(BaseModel):
    """Per-player measured metrics validated by analytics-service."""

    trackingId: str = Field(min_length=1, max_length=100)
    playerId: UUID
    jerseyNumber: int = Field(ge=1, le=99)
    playerName: str = Field(min_length=1, max_length=200)
    distanceKm: float = Field(ge=0.0, le=30.0)
    sprints: int = Field(ge=0, le=1000)
    topSpeedKmh: float = Field(ge=0.0, le=60.0)
    passes: int = Field(ge=0, le=10000)
    shots: int = Field(ge=0, le=1000)
    teamPossessionPct: float = Field(ge=0.0, le=100.0)
    confidence: float = Field(ge=0.0, le=1.0)
    heatZones: list[HeatZone] = Field(max_length=5000)
    aiSummary: str = Field(max_length=10000)


class AnalysisCompletedEvent(BaseModel):
    """Outbound event consumed by video-service and analytics-service."""

    schemaVersion: Literal[1] = 1
    eventId: UUID
    type: Literal["analysis.completed"] = "analysis.completed"
    academyId: UUID
    jobId: UUID
    videoId: UUID
    teamId: UUID
    completedAt: datetime
    modelVersion: str = Field(min_length=1, max_length=200)
    players: list[PlayerResult] = Field(min_length=1, max_length=100)


class AnalysisFailedEvent(BaseModel):
    """Outbound failure event consumed by video-service."""

    schemaVersion: Literal[1] = 1
    eventId: UUID
    type: Literal["analysis.failed"] = "analysis.failed"
    academyId: UUID
    jobId: UUID
    videoId: UUID
    teamId: UUID
    completedAt: datetime
    modelVersion: str = Field(min_length=1, max_length=200)
    reason: str = Field(default="Video analysis failed", max_length=500)
