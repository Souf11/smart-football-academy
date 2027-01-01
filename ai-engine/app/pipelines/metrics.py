"""Distance, speed, sprint and heat-map calculations backed by football_ai."""

from __future__ import annotations

from dataclasses import dataclass, field

import numpy as np

from app.models.events import HeatZone
from football_ai.heatmap import occupancy_grid, sample_weights, zone_occupancy
from football_ai.kpis import compute_physical_kpis

MAX_GAP_S = 2.0
MAX_HUMAN_KMH = 36.5  # realistic peak sprint cap (~10.14 m/s) to suppress pan drift spikes
GRID = (20, 13)


@dataclass
class Movement:
    distance_m: float
    high_intensity_m: float
    top_speed_kmh: float
    average_speed_kmh: float
    sprints: int
    accel_efforts: int = 0
    decel_efforts: int = 0
    coverage_ratio: float = 0.0
    zones: dict = field(default_factory=dict)
    warnings: list[str] = field(default_factory=list)


def _infer_fps(times: np.ndarray) -> float:
    if len(times) < 2:
        return 5.0
    diffs = np.diff(times)
    diffs = diffs[diffs > 0]
    if not len(diffs):
        return 5.0
    fps = 1.0 / float(np.median(diffs))
    return float(np.clip(fps, 5.0, 240.0))


def measure(
    pieces: list[tuple[np.ndarray, np.ndarray]],
    sprint_kmh: float,
    intense_kmh: float,
    *,
    pitch_length_m: float = 105.0,
    pitch_width_m: float = 68.0,
    max_gap_s: float = MAX_GAP_S,
) -> Movement:
    """Measure continuous pieces of (times, positions in metres) via football_ai.kpis.

    Gaps longer than `max_gap_s` and sustained teleports split the trajectory so
    unseen running is never invented.
    """
    distance = intense = covered_s = top = 0.0
    sprints = accel_efforts = decel_efforts = 0
    warnings: list[str] = []
    all_xy: list[np.ndarray] = []
    all_w: list[np.ndarray] = []
    total_span = 0.0

    for times, positions in pieces:
        t = np.asarray(times, dtype=float).ravel()
        p = np.asarray(positions, dtype=float)
        if len(t) < 3 or t[-1] - t[0] < 1.0:
            continue
        fps = _infer_fps(t)
        # Ensure Savitzky-Golay and speed baseline suppress pixel-rounding jitter at 5 fps.
        smooth_window_s = max(0.5, 7.0 / fps)
        speed_baseline_s = max(0.32, 6.0 / fps)
        frames = np.arange(len(t), dtype=float)
        kpi = compute_physical_kpis(
            frames,
            p,
            fps=fps,
            times_s=t,
            pitch_length_m=pitch_length_m,
            pitch_width_m=pitch_width_m,
            max_gap_s=max_gap_s,
            max_human_speed=MAX_HUMAN_KMH / 3.6,
            smooth_window_s=smooth_window_s,
            speed_baseline_s=speed_baseline_s,
            high_intensity_m_s=intense_kmh / 3.6,
            sprint_m_s=sprint_kmh / 3.6,
            return_trajectory=True,
        )
        if not kpi.get("available"):
            continue
        distance += float(kpi["distance_m"])
        intense += float(kpi["high_intensity_distance_m"])
        covered_s += float(kpi["covered_time_s"])
        total_span += float(kpi["duration_span_s"])
        sustained_top = float(kpi["speed_max_sustained_0p5s_kmh"])
        top = max(top, sustained_top if sustained_top > 0 else float(kpi["speed_p99_kmh"]))
        sprints += int(kpi["sprints_min_1s"])
        accel_efforts += int(kpi["accel_efforts_ge_2p5"])
        decel_efforts += int(kpi["decel_efforts_ge_2p5"])
        warnings.extend(kpi.get("warnings", []))

        traj = kpi["trajectory"]
        w = sample_weights(traj["t_s"], traj["observed"], traj["segment"])
        all_xy.append(traj["xy_raw"])
        all_w.append(w)

    average = distance / covered_s * 3.6 if covered_s else 0.0
    coverage = round(covered_s / total_span, 3) if total_span else 0.0
    zones: dict = {}
    if all_xy:
        zones = zone_occupancy(
            np.vstack(all_xy),
            np.concatenate(all_w),
            pitch_length_m=pitch_length_m,
            pitch_width_m=pitch_width_m,
        )
    return Movement(
        distance_m=distance,
        high_intensity_m=intense,
        top_speed_kmh=top,
        average_speed_kmh=average,
        sprints=sprints,
        accel_efforts=accel_efforts,
        decel_efforts=decel_efforts,
        coverage_ratio=coverage,
        zones=zones,
        warnings=list(dict.fromkeys(warnings)),
    )


def heat_zones(positions: np.ndarray) -> list[HeatZone]:
    """Time-weighted occupancy grid via football_ai.heatmap.

    `positions` are normalised fractions of the pitch (or picture) in [0, 1].
    """
    pts = np.asarray(positions, dtype=float)
    if len(pts) == 0:
        return []
    columns, rows = GRID
    weights = np.ones(len(pts), dtype=float)
    scaled = np.clip(pts, 0.0, 1.0 - 1e-6) * np.array([columns, rows], dtype=float)
    try:
        occ = occupancy_grid(
            scaled,
            weights,
            pitch_length_m=float(columns),
            pitch_width_m=float(rows),
            cell_m=1.0,
            smooth_sigma_m=0.0,
        )
    except ValueError:
        return []
    grid = occ["raw_grid_pct"].T  # (columns, rows)
    peak = float(grid.max())
    if peak <= 0:
        return []
    return [
        HeatZone(
            x=round((x + 0.5) * 100 / columns, 2),
            y=round((y + 0.5) * 100 / rows, 2),
            intensity=round(float(grid[x, y] / peak), 3),
        )
        for x, y in np.argwhere(grid > 0)
    ]
