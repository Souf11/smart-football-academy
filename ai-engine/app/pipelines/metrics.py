"""Distance, speed, sprint and heat-map calculations on pitch coordinates."""

from __future__ import annotations

from dataclasses import dataclass

import numpy as np

from app.models.events import HeatZone

STEP_S = 0.2
MAX_GAP_S = 2.0
SMOOTHING_S = 0.4
MAX_HUMAN_KMH = 38.0
GRID = (20, 13)


@dataclass
class Movement:
    distance_m: float
    high_intensity_m: float
    top_speed_kmh: float
    average_speed_kmh: float
    sprints: int


def _smooth(values: np.ndarray, sigma_steps: float) -> np.ndarray:
    radius = int(np.ceil(3 * sigma_steps))
    kernel = np.exp(-0.5 * (np.arange(-radius, radius + 1) / sigma_steps) ** 2)
    kernel /= kernel.sum()
    # Mirror about the end points so the start and end of a run are not shortened.
    before = 2 * values[0] - values[1 : radius + 1][::-1]
    after = 2 * values[-1] - values[-radius - 1 : -1][::-1]
    return np.convolve(np.concatenate([before, values, after]), kernel, mode="valid")


def _runs(flags: np.ndarray) -> list[tuple[int, int]]:
    edges = np.flatnonzero(np.diff(np.concatenate([[0], flags.astype(int), [0]])))
    return list(zip(edges[::2], edges[1::2]))


def measure(
    pieces: list[tuple[np.ndarray, np.ndarray]], sprint_kmh: float, intense_kmh: float
) -> Movement:
    """Measure continuous pieces of (times, positions in metres).

    Gaps longer than MAX_GAP_S are not bridged, so unseen running is never invented.
    """
    distance = intense = seconds = top = 0.0
    sprints = 0
    for times, positions in pieces:
        breaks = np.flatnonzero(np.diff(times) > MAX_GAP_S) + 1
        for t, p in zip(np.split(times, breaks), np.split(positions, breaks)):
            if len(t) < 3 or t[-1] - t[0] < 1.0:
                continue
            grid = np.arange(t[0], t[-1] + 1e-6, STEP_S)
            sigma = SMOOTHING_S / STEP_S
            if len(grid) <= int(np.ceil(3 * sigma)):
                continue
            path = np.column_stack(
                [_smooth(np.interp(grid, t, p[:, axis]), sigma) for axis in (0, 1)]
            )
            steps = np.linalg.norm(np.diff(path, axis=0), axis=1)
            speed = steps / STEP_S * 3.6
            plausible = speed <= MAX_HUMAN_KMH
            distance += float(steps[plausible].sum())
            intense += float(steps[plausible & (speed >= intense_kmh)].sum())
            seconds += len(steps) * STEP_S
            # Smoothing has half its data at the ends of a path, so peaks are not read there.
            edge = round(2 * sigma)
            speed, plausible = speed[edge:-edge], plausible[edge:-edge]
            # Top speed must be held for one second; a single noisy step does not count.
            second = round(1.0 / STEP_S)
            if len(speed) >= second:
                held = np.convolve(speed, np.ones(second) / second, mode="valid")
                held = held[held <= MAX_HUMAN_KMH]
                top = max(top, float(held.max()) if len(held) else 0.0)
            sprints += sum(
                1 for a, b in _runs(plausible & (speed >= sprint_kmh)) if (b - a) * STEP_S >= 1.0
            )
    average = distance / seconds * 3.6 if seconds else 0.0
    return Movement(distance, intense, top, average, sprints)


def heat_zones(positions: np.ndarray) -> list[HeatZone]:
    """Occupancy of a grid; `positions` are fractions of the pitch (or picture)."""
    columns, rows = GRID
    cells = np.floor(np.clip(positions, 0, 0.9999) * [columns, rows]).astype(int)
    counts = np.zeros((columns, rows))
    np.add.at(counts, (cells[:, 0], cells[:, 1]), 1)
    peak = counts.max()
    return [
        HeatZone(
            x=round((x + 0.5) * 100 / columns, 2),
            y=round((y + 0.5) * 100 / rows, 2),
            intensity=round(float(counts[x, y] / peak), 3),
        )
        for x, y in np.argwhere(counts > 0)
    ]
