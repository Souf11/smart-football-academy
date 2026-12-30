"""Pydantic schemas matching the Spring Boot RabbitMQ v1 contract."""

from datetime import datetime
from typing import Literal
from uuid import UUID

from pydantic import BaseModel, Field


class ImagePoint(BaseModel):
    """Position in a video frame as a fraction of its width and height."""

    x: float = Field(ge=-1.0, le=2.0)
    y: float = Field(ge=-1.0, le=2.0)


class PitchCalibration(BaseModel):
    """Four corners of a known pitch area, marked by the coach on a video frame.

    Points are ordered top-left, top-right, bottom-right, bottom-left as seen in the image.
    """

    atSeconds: float = Field(ge=0.0)
    area: Literal["FULL", "LEFT_HALF", "RIGHT_HALF", "LEFT_BOX", "RIGHT_BOX"] = "FULL"
    lengthM: float = Field(default=105.0, ge=40.0, le=130.0)
    widthM: float = Field(default=68.0, ge=25.0, le=100.0)
    points: list[ImagePoint] = Field(min_length=4, max_length=4)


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
    calibration: PitchCalibration | None = None
    createdAt: datetime


class HeatZone(BaseModel):
    """Normalized pitch coordinate (0-100) and intensity (0-1)."""

    x: float = Field(ge=0.0, le=100.0)
    y: float = Field(ge=0.0, le=100.0)
    intensity: float = Field(ge=0.0, le=1.0)


class PlayerResult(BaseModel):
    """Per-player measured metrics validated by analytics-service.

    A metric that could not be measured is null; it is never replaced by a default value.
    """

    trackingId: str = Field(min_length=1, max_length=100)
    playerId: UUID
    jerseyNumber: int = Field(ge=1, le=99)
    playerName: str = Field(min_length=1, max_length=200)
    distanceKm: float | None = Field(default=None, ge=0.0, le=30.0)
    sprints: int | None = Field(default=None, ge=0, le=1000)
    topSpeedKmh: float | None = Field(default=None, ge=0.0, le=60.0)
    passes: int | None = Field(default=None, ge=0, le=10000)
    shots: int | None = Field(default=None, ge=0, le=1000)
    teamPossessionPct: float | None = Field(default=None, ge=0.0, le=100.0)
    confidence: float = Field(ge=0.0, le=1.0)
    heatZones: list[HeatZone] = Field(max_length=5000)
    aiSummary: str = Field(max_length=10000)
    avgSpeedKmh: float | None = Field(default=None, ge=0.0, le=60.0)
    highIntensityKm: float | None = Field(default=None, ge=0.0, le=30.0)
    observedSeconds: float = Field(ge=0.0)
    teamGroup: Literal["A", "B"] | None = None
    shirtColour: str = Field(pattern=r"^#[0-9a-f]{6}$")
    thumbnail: str | None = Field(default=None, max_length=20000)  # base64 JPEG
    # [tenths of a second, x, y, width, height], position and size in thousandths of the picture
    track: list[list[int]] = Field(max_length=2000)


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
    calibrated: bool
    videoSeconds: float = Field(ge=0.0)
    analysedSeconds: float = Field(ge=0.0)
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
