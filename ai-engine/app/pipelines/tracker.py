"""Multi-player tracking using motion and shirt colour."""

from __future__ import annotations

from dataclasses import dataclass, field

import cv2
import numpy as np
from scipy.optimize import linear_sum_assignment

_IMPOSSIBLE = 1e6


@dataclass
class Observation:
    """One detected player in one sampled frame."""

    time: float
    segment: int
    box: np.ndarray  # pixels in the original frame
    point: np.ndarray  # box centre in the segment's stabilised coordinates
    ground: np.ndarray  # contact point with the pitch, stabilised coordinates
    size: float
    score: float
    colour: np.ndarray  # shirt colour in CIE Lab
    is_goalkeeper: bool = False


@dataclass
class Track:
    """A player followed over time."""

    track_id: int
    observations: list[Observation] = field(default_factory=list)
    velocity: np.ndarray = field(default_factory=lambda: np.zeros(2))
    colour: np.ndarray = field(default_factory=lambda: np.zeros(3))

    @property
    def last(self) -> Observation:
        return self.observations[-1]

    @property
    def is_goalkeeper(self) -> bool:
        if not self.observations:
            return False
        gk_frames = sum(1 for o in self.observations if o.is_goalkeeper)
        return gk_frames >= max(2, int(0.4 * len(self.observations)))

    def add(self, item: Observation) -> None:
        if not self.observations:
            self.colour = item.colour.astype(float)
        else:
            elapsed = item.time - self.last.time
            measured = (item.point - self.last.point) / max(elapsed, 1e-6)
            blend = 0.5 if len(self.observations) > 1 else 1.0
            self.velocity = (1 - blend) * self.velocity + blend * measured
            self.colour = 0.9 * self.colour + 0.1 * item.colour
        self.observations.append(item)

    def predict(self, time: float) -> np.ndarray:
        # A player rarely keeps a straight line for long, so extrapolate at most 0.6 s.
        return self.last.point + self.velocity * min(time - self.last.time, 0.6)


def shirt_colour(
    frame: np.ndarray, box: np.ndarray, grass: np.ndarray, upright: bool
) -> np.ndarray:
    """Median Lab colour of the upper-middle of a player, ignoring grass pixels."""
    x1, y1, x2, y2 = box
    width, height = x2 - x1, y2 - y1
    top, bottom = (0.15, 0.55) if upright else (0.2, 0.8)
    crop = frame[
        max(int(y1 + top * height), 0) : max(int(y1 + bottom * height), int(y1) + 2),
        max(int(x1 + 0.2 * width), 0) : max(int(x2 - 0.2 * width), int(x1) + 2),
    ]
    if crop.size == 0:
        return grass.copy()
    pixels = cv2.cvtColor(crop, cv2.COLOR_BGR2LAB).reshape(-1, 3).astype(float)
    contrast = np.linalg.norm(pixels - grass, axis=1)
    if not upright:
        # From above the shirt fills the box; exclude cast shadows on sunlit grass when possible.
        shirt = pixels[contrast > 22]
        if len(shirt) >= 4:
            lit = shirt[shirt[:, 0] > 45]
            if len(lit) >= max(4, int(0.35 * len(shirt))):
                shirt = lit
        return np.median(shirt if len(shirt) >= 4 else pixels, axis=0)
    # Small players blur into the grass, so rely on the pixels that differ from it the most.
    return np.median(pixels[contrast >= np.quantile(contrast, 0.6)], axis=0)


def grass_colour(frame: np.ndarray) -> np.ndarray:
    """Dominant green of the picture in Lab."""
    small = cv2.resize(frame, (160, 90), interpolation=cv2.INTER_AREA)
    hsv = cv2.cvtColor(small, cv2.COLOR_BGR2HSV).reshape(-1, 3)
    lab = cv2.cvtColor(small, cv2.COLOR_BGR2LAB).reshape(-1, 3).astype(float)
    green = (hsv[:, 0] > 30) & (hsv[:, 0] < 90) & (hsv[:, 1] > 40)
    return np.median(lab[green] if green.sum() > 200 else lab, axis=0)


def _colour_distance(a: np.ndarray, b: np.ndarray) -> np.ndarray:
    # Lightness changes with shadows, so it counts less than hue.
    return np.linalg.norm((a - b) * [0.5, 1.0, 1.0], axis=-1)


class PlayerTracker:
    """Associates detections frame by frame, strong detections first."""

    def __init__(self, max_gap_seconds: float = 2.0, start_score: float = 0.4) -> None:
        self._max_gap = max_gap_seconds
        self._start_score = start_score
        self._next_id = 1
        self._active: list[Track] = []
        self.tracks: list[Track] = []

    def update(self, items: list[Observation], time: float, segment: int) -> None:
        self._active = [
            t
            for t in self._active
            if time - t.last.time <= self._max_gap and t.last.segment == segment
        ]
        strong = [o for o in items if o.score >= self._start_score]
        weak = [o for o in items if o.score < self._start_score]
        waiting, unmatched = self._assign(self._active, strong, time)
        self._assign(waiting, weak, time)
        for item in unmatched:
            track = Track(self._next_id)
            self._next_id += 1
            track.add(item)
            self._active.append(track)
            self.tracks.append(track)

    def _assign(
        self, tracks: list[Track], items: list[Observation], time: float
    ) -> tuple[list[Track], list[Observation]]:
        if not tracks or not items:
            return tracks, items
        predicted = np.array([t.predict(time) for t in tracks])
        points = np.array([o.point for o in items])
        distance = np.linalg.norm(predicted[:, None] - points[None], axis=2)
        # A person is roughly `size` across, so the search radius follows the zoom level.
        radius = np.array(
            [t.last.size * (0.9 + 3.0 * min(time - t.last.time, 1.2)) for t in tracks]
        )
        colours = _colour_distance(
            np.array([t.colour for t in tracks])[:, None],
            np.array([o.colour for o in items])[None],
        )
        cost = distance / radius[:, None] + np.minimum(colours / 30.0, 1.5)
        cost[distance > radius[:, None]] = _IMPOSSIBLE
        # Hard colour gate: prevent an opposing-kit player from hijacking a track during a crossing.
        cost[colours > 30.0] = _IMPOSSIBLE
        rows, columns = linear_sum_assignment(cost)
        used_tracks, used_items = set(), set()
        for row, column in zip(rows, columns):
            if cost[row, column] < _IMPOSSIBLE:
                tracks[row].add(items[column])
                used_tracks.add(row)
                used_items.add(column)
        return (
            [t for i, t in enumerate(tracks) if i not in used_tracks],
            [o for i, o in enumerate(items) if i not in used_items],
        )


def stitch(tracks: list[Track], max_gap: float = 6.0) -> list[Track]:
    """Join pieces of the same player's path when a break has one clear continuation."""
    tracks = sorted(tracks, key=lambda t: t.observations[0].time)
    while True:
        cost = np.full((len(tracks), len(tracks)), _IMPOSSIBLE)
        for i, first in enumerate(tracks):
            for j, second in enumerate(tracks):
                start, end = second.observations[0], first.last
                gap = start.time - end.time
                if i == j or not 0 < gap <= max_gap or start.segment != end.segment:
                    continue
                reach = end.size * (1.0 + 2.5 * gap)
                distance = float(np.linalg.norm(first.predict(start.time) - start.point))
                colour = float(_colour_distance(first.colour, second.colour))
                if distance <= reach and colour <= 20:
                    cost[i, j] = distance / reach + colour / 20 + 0.1 * gap
        rows, columns = linear_sum_assignment(cost) if len(tracks) else ([], [])
        merges = {}
        for i, j in zip(rows, columns):
            rivals = np.sort(np.concatenate([np.delete(cost[i], j), np.delete(cost[:, j], i)]))
            if cost[i, j] < 1.4 and (len(rivals) == 0 or rivals[0] - cost[i, j] > 0.25):
                merges[i] = j
        if not merges:
            return tracks
        targets = set(merges.values())
        joined = []
        for i, track in enumerate(tracks):
            if i in targets:
                continue
            while i in merges:
                i = merges[i]
                for item in tracks[i].observations:
                    track.add(item)
            joined.append(track)
        tracks = joined
