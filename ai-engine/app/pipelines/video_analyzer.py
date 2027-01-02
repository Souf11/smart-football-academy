"""Turns a match video into measured, per-player results."""

from __future__ import annotations

import base64
import logging
import math
import time
from collections.abc import Callable
from dataclasses import dataclass
from pathlib import Path
from uuid import UUID, uuid5

import cv2
import numpy as np

from app.core.config import Settings
from app.models.events import PitchCalibration, PlayerResult
from app.pipelines.ball import BallSighting, follow_ball, possession
from app.pipelines.detector import Detections, PlayerDetector
from app.pipelines.geometry import CameraMotion, apply_homography, image_to_pitch
from app.pipelines.metrics import heat_zones, measure
from app.pipelines.teams import split_teams, to_hex
from app.pipelines.tracker import (
    Observation,
    PlayerTracker,
    Track,
    grass_colour,
    shirt_colour,
    stitch,
)
from football_ai.quality import quality_report

logger = logging.getLogger(__name__)

PLAYER_NAMESPACE = UUID("6ba7b810-9dad-11d1-80b4-00c04fd430c8")
MAX_PLAYERS = 40
MAX_PER_TEAM = 10
MERGE_MAX_GAP_S = 12.0
MIN_OBSERVED_S = 8.0
MIN_GOALKEEPER_OBSERVED_S = 3.0
MAX_TRACK_POINTS = 1500
PITCH_MARGIN_M = 0.75
NON_PLAYER_MAX_TOP_KMH = 8.0
NON_PLAYER_MAX_AVG_KMH = 5.0
TOUCHLINE_ZONE_M = 3.0

Detect = Callable[[np.ndarray, "np.ndarray | None"], Detections]


class AnalysisError(Exception):
    """A problem with the video itself; its message is shown to the coach."""


@dataclass
class VideoAnalysis:
    """Everything measured in one video."""

    players: list[PlayerResult]
    calibrated: bool
    video_seconds: float
    analysed_seconds: float


def _thumbnail(frame: np.ndarray, box: np.ndarray) -> bytes:
    x1, y1, x2, y2 = box
    half = max(x2 - x1, y2 - y1, 16) * 0.75
    cx, cy = (x1 + x2) / 2, (y1 + y2) / 2
    crop = frame[
        max(int(cy - half), 0) : int(cy + half) + 1, max(int(cx - half), 0) : int(cx + half) + 1
    ]
    crop = cv2.resize(crop, (112, 112), interpolation=cv2.INTER_CUBIC)
    return cv2.imencode(".jpg", crop, [cv2.IMWRITE_JPEG_QUALITY, 80])[1].tobytes()


class _Reader:
    """Reads a video at a reduced frame rate."""

    def __init__(self, path: Path, sample_fps: float) -> None:
        self._capture = cv2.VideoCapture(str(path))
        if not self._capture.isOpened():
            raise AnalysisError("La vidéo est illisible.")
        fps = self._capture.get(cv2.CAP_PROP_FPS)
        self.fps = fps if fps and math.isfinite(fps) and 1 <= fps <= 240 else 25.0
        self.step = max(1, round(self.fps / sample_fps))
        self.seconds = max(0.0, self._capture.get(cv2.CAP_PROP_FRAME_COUNT)) / self.fps

    def __iter__(self):
        index = 0
        while self._capture.grab():
            if index % self.step == 0:
                ok, frame = self._capture.retrieve()
                if ok:
                    yield index / self.fps, frame
            index += 1

    def close(self) -> None:
        self._capture.release()


def analyze_video(
    video_path: Path,
    team_id: UUID,
    settings: Settings,
    calibration: PitchCalibration | None = None,
    detect: Detect | None = None,
) -> VideoAnalysis:
    """Detect, track and measure the players in a video."""
    reader = _Reader(video_path, settings.sample_fps)
    detect = detect or PlayerDetector(settings).detect
    motion, tracker = CameraMotion(), PlayerTracker()
    snapshots: dict[int, tuple[float, bytes]] = {}
    balls: list[BallSighting] = []
    frames = 0
    boxes = np.zeros((0, 4))
    grass: np.ndarray | None = None
    # Homography from the stabilised picture of `pitch_segment` to pitch metres.
    to_pitch: np.ndarray | None = None
    pitch_segment = -1
    width = height = 0
    analysed = 0.0
    started = time.monotonic()
    try:
        for now, frame in reader:
            if time.monotonic() - started > settings.max_processing_seconds:
                logger.warning("Time budget reached after %.0f s of video", now)
                break
            height, width = frame.shape[:2]
            to_origin = motion.update(frame, boxes)
            if calibration and to_pitch is None:
                last_frame = now + reader.step / reader.fps >= reader.seconds
                if now >= calibration.atSeconds - 0.5 / settings.sample_fps or last_frame:
                    marked = image_to_pitch(calibration, width, height)
                    to_pitch = marked @ np.linalg.inv(to_origin)
                    pitch_segment = motion.segment
            region = None
            if to_pitch is not None and motion.segment == pitch_segment:
                region = _pitch_outline(calibration, to_pitch @ to_origin)
            if grass is None or int(now) % 30 == 0:
                grass = grass_colour(frame)
            found = detect(frame, region)
            boxes = found.boxes
            items = _observations(
                frame,
                boxes,
                found.scores,
                now,
                motion.segment,
                to_origin,
                grass,
                found.is_goalkeeper,
            )
            if items and len(found.ball_boxes):
                size = float(np.median([o.size for o in items]))
                centres = (found.ball_boxes[:, :2] + found.ball_boxes[:, 2:]) / 2
                balls += [
                    BallSighting(now, motion.segment, point, float(score), size)
                    for point, score in zip(apply_homography(to_origin, centres), found.ball_scores)
                ]
            frames += 1
            tracker.update(items, now, motion.segment)
            _keep_snapshots(tracker.tracks, now, frame, snapshots)
            analysed = min(now + reader.step / reader.fps, reader.seconds or math.inf)
    finally:
        reader.close()

    pieces = {t.track_id: t.observations[0] for t in tracker.tracks}
    tracks = stitch([t for t in tracker.tracks if len(t.observations) >= 3])
    if to_pitch is not None:
        tracks = [t for t in tracks if _on_pitch(t, calibration, to_pitch, pitch_segment)]
    minimum = min(MIN_OBSERVED_S, analysed / 3)
    gk_minimum = min(MIN_GOALKEEPER_OBSERVED_S, analysed / 3)
    tracks = [
        t
        for t in tracks
        if len(t.observations) / settings.sample_fps >= (gk_minimum if t.is_goalkeeper else minimum)
    ]
    tracks.sort(key=lambda t: len(t.observations), reverse=True)
    tracks = tracks[:MAX_PLAYERS]
    if not tracks:
        raise AnalysisError("Aucun joueur n’a pu être suivi dans cette vidéo.")

    first_seen = {id(observation): track_id for track_id, observation in pieces.items()}
    groups = split_teams(
        np.array([t.colour for t in tracks]),
        np.array([len(t.observations) for t in tracks], dtype=float),
    )
    # Keep detected goalkeepers under "Gardiens et autres" so they never consume an outfield slot.
    groups = [None if t.is_goalkeeper else g for t, g in zip(tracks, groups)]
    tracks, groups = _limit_squad(tracks, groups)
    ball_path = follow_ball(balls, analysed)
    share = possession(
        ball_path,
        [(group, t.observations) for t, group in zip(tracks, groups)],
        frames,
        reader.step / reader.fps,
    )
    homography_frames = sum(
        1 for t in tracks if any(o.segment == pitch_segment for o in t.observations)
    ) if to_pitch is not None else 0
    quality = quality_report(
        n_frames=frames,
        ball_detected_frames=len(ball_path),
        homography_frames=frames if homography_frames else 0,
        distinct_track_ids=len(tracks),
        target_visible_frames=max((len(t.observations) for t in tracks), default=0),
        fps=settings.sample_fps,
    )
    players = []
    for track, group in zip(tracks, groups):
        # A stitched track has one snapshot per piece: show the sharpest.
        photos = [
            snapshots[first_seen[id(o)]]
            for o in track.observations
            if first_seen.get(id(o)) in snapshots
        ]
        candidate = _result(
            len(players) + 1,
            track,
            group,
            share[group] if share and group else None,
            max(photos)[1] if photos else None,
            (width, height),
            team_id,
            settings,
            calibration if to_pitch is not None else None,
            to_pitch,
            pitch_segment,
            quality,
        )
        if _looks_like_non_player(
            candidate,
            track,
            calibration if to_pitch is not None else None,
            to_pitch,
            pitch_segment,
        ):
            logger.info("Excluding likely non-player %s (%s)", candidate.trackingId, group)
            continue
        players.append(candidate)
    if not players:
        raise AnalysisError("Aucun joueur n’a pu être suivi dans cette vidéo.")
    return VideoAnalysis(
        players, to_pitch is not None, round(reader.seconds, 1), round(analysed, 1)
    )


def _limit_squad(
    tracks: list[Track], groups: list[str | None]
) -> tuple[list[Track], list[str | None]]:
    """Keep at most MAX_PER_TEAM outfield players per team (goalkeepers wear a separate kit).

    A team fields 10 outfield players in the same shirt colour, so extra tracks in that group
    are fragments of a player who was lost and found again. Each fragment is merged into the
    closest-in-time track of the same team that is never seen at the same moment; a fragment
    that overlaps every candidate is dropped.
    """
    kept_tracks: list[Track] = []
    kept_groups: list[str | None] = []
    for group in {g for g in groups if g}:
        members = sorted(
            (t for t, g in zip(tracks, groups) if g == group),
            key=lambda t: len(t.observations),
            reverse=True,
        )
        squad, extras = members[:MAX_PER_TEAM], members[MAX_PER_TEAM:]
        for fragment in extras:
            times = {o.time for o in fragment.observations}
            start, end = fragment.observations[0].time, fragment.last.time
            best, best_gap = None, MERGE_MAX_GAP_S
            for candidate in squad:
                if times & {o.time for o in candidate.observations}:
                    continue
                first, last = candidate.observations[0].time, candidate.last.time
                gap = max(first - end, start - last, 0.0)
                if gap < best_gap:
                    best, best_gap = candidate, gap
            if best is not None:
                best.observations = sorted(
                    best.observations + fragment.observations, key=lambda o: o.time
                )
        kept_tracks += squad
        kept_groups += [group] * len(squad)
    for track, group in zip(tracks, groups):
        if group is None:
            kept_tracks.append(track)
            kept_groups.append(None)
    order = sorted(range(len(kept_tracks)), key=lambda i: -len(kept_tracks[i].observations))
    return [kept_tracks[i] for i in order], [kept_groups[i] for i in order]


def _pitch_outline(calibration: PitchCalibration, frame_to_pitch: np.ndarray) -> np.ndarray | None:
    """The pitch (plus a margin) as a polygon in the current frame, if it is well defined."""
    m = PITCH_MARGIN_M
    x1, y1 = calibration.lengthM + m, calibration.widthM + m
    corners = np.array([[-m, -m], [x1, -m], [x1, y1], [-m, y1]])
    inverse = np.linalg.inv(frame_to_pitch)
    depth = np.column_stack([corners, np.ones(4)]) @ inverse[2]
    if not (np.all(depth > 0) or np.all(depth < 0)):
        return None  # part of the pitch is behind the camera
    outline = apply_homography(inverse, corners)
    # Players stand above the ground line, so extend the far side upwards a little.
    raised = outline.copy()
    raised[:, 1] -= 0.04 * np.ptp(outline[:, 1])
    return cv2.convexHull(np.float32(np.vstack([outline, raised])))[:, 0]


def _observations(
    frame: np.ndarray,
    boxes: np.ndarray,
    scores: np.ndarray,
    now: float,
    segment: int,
    to_origin: np.ndarray,
    grass: np.ndarray,
    is_goalkeeper: np.ndarray | None = None,
) -> list[Observation]:
    if not len(boxes):
        return []
    sizes = boxes[:, 2:] - boxes[:, :2]
    centres = (boxes[:, :2] + boxes[:, 2:]) / 2
    # Seen from the side players touch the pitch at their feet; from above, under their centre.
    upright = float(np.median(sizes[:, 1] / np.maximum(sizes[:, 0], 1))) > 1.35
    feet = np.column_stack([centres[:, 0], boxes[:, 3]]) if upright else centres
    points, ground = apply_homography(to_origin, centres), apply_homography(to_origin, feet)
    return [
        Observation(
            time=now,
            segment=segment,
            box=boxes[i],
            point=points[i],
            ground=ground[i],
            size=float(np.sqrt(sizes[i].prod())) if not upright else float(sizes[i, 1]) * 0.6,
            score=float(scores[i]),
            colour=shirt_colour(frame, boxes[i], grass, upright),
            is_goalkeeper=bool(is_goalkeeper[i]) if is_goalkeeper is not None else False,
        )
        for i in range(len(boxes))
    ]


def _keep_snapshots(
    tracks: list[Track], now: float, frame: np.ndarray, snapshots: dict[int, tuple[float, bytes]]
) -> None:
    for track in reversed(tracks[-200:]):
        last = track.last
        if last.time != now:
            continue
        quality = last.score * last.size
        if track.track_id not in snapshots or quality > 1.15 * snapshots[track.track_id][0]:
            snapshots[track.track_id] = (quality, _thumbnail(frame, last.box))


def _on_pitch(
    track: Track, calibration: PitchCalibration, to_pitch: np.ndarray, segment: int
) -> bool:
    ground = np.array([o.ground for o in track.observations if o.segment == segment])
    if not len(ground):
        return True
    x, y = apply_homography(to_pitch, ground).T
    m = PITCH_MARGIN_M
    inside = (x > -m) & (x < calibration.lengthM + m) & (y > -m) & (y < calibration.widthM + m)
    # Managers, linesmen and substitutes stand on or outside the touchlines.
    strictly = (
        (x > 0.5)
        & (x < calibration.lengthM - 0.5)
        & (y > 0.75)
        & (y < calibration.widthM - 0.75)
    )
    return bool(inside.mean() > 0.65 and (inside & strictly).mean() > 0.5)


def _looks_like_non_player(
    result: PlayerResult,
    track: Track,
    calibration: PitchCalibration | None,
    to_pitch: np.ndarray | None,
    pitch_segment: int,
) -> bool:
    """Drop ungrouped sideline staff/managers (wrong kit + slow or hugging a touchline)."""
    if track.is_goalkeeper:
        return False
    if result.teamGroup is not None or calibration is None or to_pitch is None:
        return False
    is_slow = (
        result.topSpeedKmh is not None
        and result.avgSpeedKmh is not None
        and result.topSpeedKmh < NON_PLAYER_MAX_TOP_KMH
        and result.avgSpeedKmh < NON_PLAYER_MAX_AVG_KMH
    )
    measured = [o for o in track.observations if o.segment == pitch_segment]
    near_touchline = False
    if measured:
        _, y = apply_homography(to_pitch, np.array([o.ground for o in measured])).T
        edge_dist = np.minimum(y, calibration.widthM - y)
        near_touchline = float(np.median(edge_dist)) < TOUCHLINE_ZONE_M
    return is_slow or near_touchline


def _result(
    number: int,
    track: Track,
    group: str | None,
    team_possession: float | None,
    photo: bytes | None,
    picture: tuple[int, int],
    team_id: UUID,
    settings: Settings,
    calibration: PitchCalibration | None,
    to_pitch: np.ndarray | None,
    pitch_segment: int,
    quality: dict | None = None,
) -> PlayerResult:
    items = track.observations
    observed = len(items) / settings.sample_fps
    centres = np.array([(o.box[:2] + o.box[2:]) / 2 for o in items]) / picture
    movement = None
    where = centres
    if calibration and to_pitch is not None:
        measured = [o for o in items if o.segment == pitch_segment]
        if measured:
            metres = apply_homography(to_pitch, np.array([o.ground for o in measured]))
            movement = measure(
                [(np.array([o.time for o in measured]), metres)],
                settings.default_sprint_kmh,
                settings.default_high_intensity_kmh,
                pitch_length_m=calibration.lengthM,
                pitch_width_m=calibration.widthM,
            )
            where = metres / [calibration.lengthM, calibration.widthM]
    span = items[-1].time - items[0].time + 1 / settings.sample_fps
    continuity = min(1.0, observed / span)
    confidence = float(np.mean([o.score for o in items])) * (0.5 + 0.5 * continuity)

    stride = max(1, math.ceil(len(items) / MAX_TRACK_POINTS))
    scale = np.array([*picture, *picture])
    path = []
    for item in items[::stride]:
        x1, y1, x2, y2 = np.clip(item.box / scale, 0, 1) * 1000
        path.append([round(item.time * 10), round(x1), round(y1), round(x2 - x1), round(y2 - y1)])

    summary = (
        f"Gardien détecté, suivi pendant {observed:.0f} s."
        if track.is_goalkeeper
        else f"Suivi pendant {observed:.0f} s."
    )
    if movement:
        summary += (
            f" Distance {movement.distance_m:.0f} m, vitesse moyenne "
            f"{movement.average_speed_kmh:.1f} km/h, pointe {movement.top_speed_kmh:.1f} km/h."
        )
        if movement.accel_efforts or movement.decel_efforts:
            summary += (
                f" Accélérations : {movement.accel_efforts}, "
                f"décélérations : {movement.decel_efforts}."
            )
        if movement.zones.get("available"):
            thirds = movement.zones["thirds_pct"]
            summary += (
                f" Zones DEF/MIL/ATT : {thirds['defensive']:.0f}% / "
                f"{thirds['middle']:.0f}% / {thirds['attacking']:.0f}%."
            )
    else:
        summary += " Terrain non calibré : distances et vitesses non mesurées."
    if quality:
        summary += f" Qualité : {quality['level']}."
    return PlayerResult(
        trackingId=f"track-{track.track_id}",
        playerId=uuid5(PLAYER_NAMESPACE, f"{team_id}:track-{track.track_id}"),
        jerseyNumber=(number - 1) % 99 + 1,
        playerName=f"Joueur détecté {number}",
        distanceKm=round(min(movement.distance_m / 1000, 30.0), 3) if movement else None,
        sprints=movement.sprints if movement else None,
        topSpeedKmh=round(movement.top_speed_kmh, 1) if movement else None,
        avgSpeedKmh=round(movement.average_speed_kmh, 1) if movement else None,
        highIntensityKm=round(movement.high_intensity_m / 1000, 3) if movement else None,
        teamPossessionPct=round(team_possession, 1) if team_possession is not None else None,
        confidence=round(min(1.0, confidence), 3),
        observedSeconds=round(observed, 1),
        teamGroup=group,
        shirtColour=to_hex(track.colour),
        thumbnail=base64.b64encode(photo).decode() if photo else None,
        heatZones=heat_zones(where),
        track=path,
        aiSummary=summary,
    )
