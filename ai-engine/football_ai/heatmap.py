"""Professional player heatmap: time-weighted occupancy, zones, real scale.

What was wrong with the old heatmap
-----------------------------------
* mplsoccer KDE with ``levels=100, thresh=0.02, cmap="hot"`` and no colour
  bar: pretty, but the colours meant nothing quantitative, the bandwidth was
  a hidden default that changes with sample count, and density spilled
  outside the pitch.
* It plotted the *smoothed, gap-interpolated* trajectory, so invented
  positions during occlusions counted as time spent there, and every frame
  weighed the same regardless of fps or visibility.
* No zone occupancy (thirds/channels), no average position, no attacking
  direction, and a full yellow trajectory line drawn over the top
  ("spaghetti") that hid the density it was meant to explain.

This module instead
-------------------
* Builds a time-weighted occupancy grid in metres (default 2 m cells):
  each observed sample weighs the time until the next observed sample
  (capped), interpolated samples weigh zero.  Cell values are
  "% of observed time", sum to 100 before display smoothing, and the
  colour bar says so.
* Smooths only for display with a stated Gaussian sigma in metres
  (default 3 m), renormalises, and clips the scale at the 99.5th percentile
  so one hot cell does not wash out the rest.
* Draws a clean pitch (markings scaled proportionally for youth pitches --
  measure the real pitch; proportional markings are an assumption to check),
  attacking-direction arrow, thirds/channels occupancy labels, average
  position marker, and an honest footer (observed time, samples, cell size,
  smoothing).  Synthetic/example data is labelled on the image itself.
* Pure matplotlib/numpy: no mplsoccer/seaborn dependency, same coordinates
  (x = length 0..L left-to-right, y = width 0..W bottom-to-top).  Flip with
  ``attacking="right-to-left"`` data-side via ``flip_x=True`` if the team
  attacked the other way; do not silently mirror y.
"""
from __future__ import annotations

import numpy as np


def sample_weights(t_s, observed, segment, *, max_weight_s: float = 0.5) -> np.ndarray:
    """Seconds represented by each sample; interpolated/gap samples weigh 0."""
    t = np.asarray(t_s, dtype=float)
    w = np.zeros(len(t))
    if len(t) < 2:
        return w
    dt = np.diff(t)
    same = np.asarray(segment[:-1]) == np.asarray(segment[1:])
    w[:-1] = np.where(same & np.asarray(observed[:-1], dtype=bool),
                      np.minimum(dt, max_weight_s), 0.0)
    # Last observed sample of each segment represents one median step.
    med = np.median(dt[same]) if same.any() else 0.0
    last = np.ones(len(t), dtype=bool)
    last[:-1] = ~same
    w[last & np.asarray(observed, dtype=bool)] = med
    return w


def zone_occupancy(xy_m, weights, *, pitch_length_m: float = 105.0,
                   pitch_width_m: float = 68.0) -> dict:
    """% of weighted time in thirds (def/mid/att) and channels (left/centre/right).

    Assumes x increases toward the attacked goal; flip x beforehand if not.
    Left/right are from the attacking team's view (y high = left when
    attacking left-to-right in the usual broadcast orientation is *not*
    assumed -- labels say "y-low / centre / y-high" in the raw dict and the
    figure maps them to the drawn pitch).
    """
    xy = np.asarray(xy_m, dtype=float)
    w = np.asarray(weights, dtype=float)
    ok = np.isfinite(xy).all(axis=1) & (w > 0)
    xy, w = xy[ok], w[ok]
    total = w.sum()
    if total <= 0:
        return {"available": False, "reason": "no weighted samples"}
    def pct(mask):
        return round(float(w[mask].sum() / total * 100), 1)
    L, W = pitch_length_m, pitch_width_m
    return {
        "available": True, "observed_time_s": round(float(total), 1),
        "thirds_pct": {"defensive": pct(xy[:, 0] < L / 3),
                       "middle": pct((xy[:, 0] >= L / 3) & (xy[:, 0] < 2 * L / 3)),
                       "attacking": pct(xy[:, 0] >= 2 * L / 3)},
        "channels_pct": {"y_low": pct(xy[:, 1] < W / 3),
                         "centre": pct((xy[:, 1] >= W / 3) & (xy[:, 1] < 2 * W / 3)),
                         "y_high": pct(xy[:, 1] >= 2 * W / 3)},
        "average_position_m": [round(float(np.average(xy[:, 0], weights=w)), 1),
                               round(float(np.average(xy[:, 1], weights=w)), 1)],
    }


def occupancy_grid(xy_m, weights, *, pitch_length_m: float = 105.0,
                   pitch_width_m: float = 68.0, cell_m: float = 2.0,
                   smooth_sigma_m: float = 3.0) -> dict:
    """Time-weighted occupancy grid (% of observed time per cell)."""
    xy = np.asarray(xy_m, dtype=float)
    w = np.asarray(weights, dtype=float)
    ok = np.isfinite(xy).all(axis=1) & (w > 0)
    xy, w = xy[ok], w[ok]
    if w.sum() <= 0:
        raise ValueError("no weighted samples for heatmap")
    nx = max(1, int(np.ceil(pitch_length_m / cell_m)))
    ny = max(1, int(np.ceil(pitch_width_m / cell_m)))
    grid, _, _ = np.histogram2d(
        np.clip(xy[:, 0], 0, pitch_length_m - 1e-9),
        np.clip(xy[:, 1], 0, pitch_width_m - 1e-9),
        bins=[nx, ny], range=[[0, pitch_length_m], [0, pitch_width_m]],
        weights=w)
    grid = grid.T / w.sum() * 100.0  # rows = y, % of observed time, sums to 100
    raw = grid.copy()
    if smooth_sigma_m > 0:
        sigma_cells = smooth_sigma_m / cell_m
        radius = max(1, int(np.ceil(3 * sigma_cells)))
        xs = np.arange(-radius, radius + 1)
        kernel = np.exp(-0.5 * (xs / sigma_cells) ** 2)
        kernel /= kernel.sum()
        for axis in (0, 1):
            padded = np.pad(grid, [(radius, radius)] * 2, mode="reflect")
            grid = np.apply_along_axis(
                lambda m: np.convolve(m, kernel, mode="valid"), axis, padded)
            # apply_along_axis shrank only `axis`; trim the other padding back
            grid = grid[radius:-radius, :] if axis == 1 else grid[:, radius:-radius]
        grid = grid / grid.sum() * 100.0
    return {"grid_pct": grid, "raw_grid_pct": raw, "cell_m": cell_m,
            "smooth_sigma_m": smooth_sigma_m,
            "extent": (0, pitch_length_m, 0, pitch_width_m)}


def _draw_pitch(ax, L: float, W: float, line: str = "white", lw: float = 1.4):
    """Clean pitch markings, scaled proportionally for non-standard pitches."""
    import matplotlib.patches as patches
    sx, sy = L / 105.0, W / 68.0
    ax.set_facecolor("#175733")
    ax.add_patch(patches.Rectangle((0, 0), L, W, fill=False, ec=line, lw=lw + 0.4))
    ax.plot([L / 2, L / 2], [0, W], color=line, lw=lw)
    ax.add_patch(patches.Circle((L / 2, W / 2), 9.15 * sx, fill=False, ec=line, lw=lw))
    ax.plot(L / 2, W / 2, "o", color=line, ms=3)
    for flip in (False, True):
        def X(v):
            return L - v if flip else v
        for box_l, box_w in ((16.5 * sx, 40.32 * sy), (5.5 * sx, 18.32 * sy)):
            x0 = X(box_l) if flip else 0
            ax.add_patch(patches.Rectangle(
                (min(x0, X(0)) if flip else 0, (W - box_w) / 2),
                box_l, box_w, fill=False, ec=line, lw=lw))
        ax.plot(X(11 * sx), W / 2, "o", color=line, ms=3)
    ax.set_xlim(-2, L + 2)
    ax.set_ylim(-2, W + 2)
    ax.set_aspect("equal")
    ax.axis("off")


def render_heatmap(xy_m, weights, *, pitch_length_m: float = 105.0,
                   pitch_width_m: float = 68.0, title: str = "Player heatmap",
                   subtitle: str = "", cell_m: float = 2.0,
                   smooth_sigma_m: float = 3.0, flip_x: bool = False,
                   synthetic: bool = False, path: str | None = None,
                   dpi: int = 200):
    """Render the heatmap figure; returns (fig, zones dict).  Saves if path."""
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    from matplotlib.colors import LinearSegmentedColormap

    xy = np.asarray(xy_m, dtype=float).copy()
    w = np.asarray(weights, dtype=float)
    if flip_x:
        xy[:, 0] = pitch_length_m - xy[:, 0]
    zones = zone_occupancy(xy, w, pitch_length_m=pitch_length_m,
                           pitch_width_m=pitch_width_m)
    occ = occupancy_grid(xy, w, pitch_length_m=pitch_length_m,
                         pitch_width_m=pitch_width_m, cell_m=cell_m,
                         smooth_sigma_m=smooth_sigma_m)
    grid = occ["grid_pct"]
    cmap = LinearSegmentedColormap.from_list(
        "occupancy", [(0, (1, 1, 0, 0.0)), (0.25, (1, 0.85, 0, 0.45)),
                      (0.55, (1, 0.45, 0, 0.75)), (0.8, (0.9, 0.1, 0, 0.92)),
                      (1.0, (0.55, 0, 0, 0.98))])
    vmax = max(float(np.percentile(grid[grid > 0], 99.5)) if (grid > 0).any() else 1.0, 1e-6)

    fig, ax = plt.subplots(figsize=(12, 7.6))
    fig.patch.set_facecolor("#0e3d24")
    _draw_pitch(ax, pitch_length_m, pitch_width_m)
    img = ax.imshow(grid, extent=occ["extent"], origin="lower", cmap=cmap,
                    vmin=0, vmax=vmax, interpolation="bilinear", zorder=2)
    _draw_pitch_lines_only(ax, pitch_length_m, pitch_width_m)
    # Thirds dividers + occupancy labels.
    for frac in (1 / 3, 2 / 3):
        ax.plot([pitch_length_m * frac] * 2, [0, pitch_width_m],
                color="white", lw=0.9, ls=(0, (4, 4)), alpha=0.55, zorder=3)
    thirds = zones["thirds_pct"]
    for frac, label in [(1 / 6, f"DEF\n{thirds['defensive']:.0f}%"),
                        (0.5, f"MID\n{thirds['middle']:.0f}%"),
                        (5 / 6, f"ATT\n{thirds['attacking']:.0f}%")]:
        ax.text(pitch_length_m * frac, pitch_width_m + 1.2, label, ha="center",
                va="bottom", color="white", fontsize=10, fontweight="bold")
    channels = zones["channels_pct"]
    for frac, pct in [(1 / 6, channels["y_low"]), (0.5, channels["centre"]),
                      (5 / 6, channels["y_high"])]:
        ax.text(-1.2, pitch_width_m * frac, f"{pct:.0f}%", ha="right",
                va="center", color="white", fontsize=10, fontweight="bold")
    avg = zones["average_position_m"]
    ax.plot(avg[0], avg[1], marker="X", ms=13, mfc="white", mec="black",
            mew=1.2, zorder=5)
    ax.annotate("average position", (avg[0], avg[1]), xytext=(6, 8),
                textcoords="offset points", color="white", fontsize=9,
                fontweight="bold", zorder=5,
                bbox=dict(boxstyle="round,pad=0.25", fc="black", alpha=0.45, ec="none"))
    ax.set_ylim(-10, pitch_width_m + 8)
    ax.annotate("", xy=(pitch_length_m * 0.62, -4.2),
                xytext=(pitch_length_m * 0.38, -4.2),
                arrowprops=dict(arrowstyle="->", color="white", lw=1.6),
                annotation_clip=False)
    ax.text(pitch_length_m / 2, -6.4, "attacking direction", ha="center",
            color="white", fontsize=9, style="italic")
    cbar = fig.colorbar(img, ax=ax, shrink=0.82, pad=0.015)
    cbar.set_label("% of observed time per cell (smoothed)", color="white")
    cbar.ax.tick_params(colors="white")
    cbar.outline.set_edgecolor("white")
    heading = title + ("  —  SYNTHETIC EXAMPLE DATA" if synthetic else "")
    ax.set_title(heading + (f"\n{subtitle}" if subtitle else ""),
                 color="white", fontsize=15, fontweight="bold", pad=26)
    fig.text(0.01, 0.005,
             f"Observed time {zones['observed_time_s']:.0f} s · cell {cell_m:.0f} m · "
             f"Gaussian smoothing σ={smooth_sigma_m:.0f} m (display only) · "
             f"interpolated/gap samples excluded · pitch {pitch_length_m:.0f}×{pitch_width_m:.0f} m"
             + (" · SYNTHETIC preview, not a real player" if synthetic else ""),
             color="#cfe8d8", fontsize=8.5)
    fig.tight_layout(rect=(0, 0.045, 1, 0.96))
    if path:
        fig.savefig(path, dpi=dpi, facecolor=fig.get_facecolor(),
                    bbox_inches="tight")
    return fig, zones


def _draw_pitch_lines_only(ax, L: float, W: float):
    """Re-stroke markings above the heat layer (no facecolor reset)."""
    import matplotlib.patches as patches
    sx, sy = L / 105.0, W / 68.0
    for patch in [patches.Rectangle((0, 0), L, W, fill=False, ec="white", lw=1.6),
                  patches.Circle((L / 2, W / 2), 9.15 * sx, fill=False,
                                 ec="white", lw=1.2)]:
        patch.set_zorder(4)
        ax.add_patch(patch)
    ax.plot([L / 2, L / 2], [0, W], color="white", lw=1.2, zorder=4)
    for flip in (False, True):
        for box_l, box_w in ((16.5 * sx, 40.32 * sy), (5.5 * sx, 18.32 * sy)):
            x0 = L - box_l if flip else 0
            p = patches.Rectangle((x0, (W - box_w) / 2), box_l, box_w,
                                  fill=False, ec="white", lw=1.2, zorder=4)
            ax.add_patch(p)
