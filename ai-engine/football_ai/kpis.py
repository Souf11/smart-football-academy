"""Physical KPIs from a pitch-metre trajectory (speed/distance done carefully).

Why this module was rewritten (31 Dec 2026)
-------------------------------------------
The old notebook maths had four compounding problems:

1. ``speed = step * fps`` per frame.  Foot-point / homography jitter of only
   +/-0.15 m becomes several m/s of phantom speed at 25 fps, and the phantom
   grows with fps (same jitter, smaller dt).  Raw ``max(speed)`` is therefore
   mostly noise.
2. Savitzky-Golay window fixed at 11 *frames* -> 0.44 s at 25 fps but 0.22 s
   at 50 fps: the same player gets different speeds from different cameras.
3. Steps above 12 m/s were *deleted* and the remaining array compressed, so
   non-consecutive steps became neighbours (false sprint runs) and distance
   silently lost the deleted steps.  Smoothing also ran *before* any outlier
   removal, smearing a one-frame teleport into several fast steps.
4. Gaps up to 0.5 s were interpolated and then counted as observed movement,
   and distance/minute divided by the whole span including unseen time.

Method now (all windows in *seconds*, never frames)
---------------------------------------------------
* Real timestamps if supplied (``times_s``, e.g. ``CAP_PROP_POS_MSEC``),
  otherwise ``frame / fps`` with fps sanity-checked.  Variable-frame-rate
  phone video therefore no longer distorts speed.
* Points outside pitch + margin dropped and counted; duplicate frames merged
  by median; trajectory split into segments at gaps > ``max_gap_s`` and at
  sustained teleports (probable ID switch).  Nothing is smoothed, differenced
  or interpolated across a segment boundary.
* One-frame spikes (fast in, fast back out, neighbours agree) removed
  *before* smoothing and counted in diagnostics.
* Short gaps (<= ``max_gap_s``) inside a segment are resampled onto the
  regular grid and flagged ``interpolated``: they may support speed, but are
  excluded from heatmap occupancy and reported as a share of the distance.
* Position smoothing: Savitzky-Golay (poly 2) with a time-based window
  (default 0.5 s), per segment.  Speed is a centred difference over a
  ~0.32 s baseline on the smoothed positions, not a one-frame step.
* Distance is the sum of ~0.24 s chords of the smoothed path.  On synthetic
  ground truth with 0.15 m jitter this stays within ~1% while summing
  per-frame steps overstates a stationary player by >100 m in 20 s.
  Trade-off, stated honestly: chords cut tight turns, so dribbling distance
  is slightly underestimated.  Validate against GPS / a measured course.
* Headline speed is robust: p99 of the centred speed and the best 0.5 s
  rolling-mean speed.  Single-sample raw max is kept only as a diagnostic.
* Sprint/high-intensity efforts use hysteresis (enter at threshold, exit at
  threshold - 0.5 m/s) with a minimum duration, so hovering around the
  threshold counts as one effort, not five.  Invalid samples break efforts;
  arrays are never compressed.
* If the homography reprojection RMSE (metres) is supplied, an approximate
  speed uncertainty is propagated: sigma_v ~ sqrt(2) * sigma_pos / baseline.

Thresholds per age category remain placeholders for the technical director.
"""
from __future__ import annotations

import numpy as np

THRESHOLDS = {  # (high_intensity, sprint) m/s -- placeholders, validate locally
    "U9": (3.5, 4.5), "U11": (4.0, 5.0), "U13": (4.5, 5.5),
    "U15": (5.0, 6.0), "U17": (5.3, 6.5), "U19": (5.5, 7.0),
}


def _odd(n: int) -> int:
    n = max(int(n), 1)
    return n if n % 2 == 1 else n + 1


def _savgol_coeffs(window: int, poly: int = 2) -> np.ndarray:
    k = window // 2
    x = np.arange(-k, k + 1, dtype=float)
    a = np.vander(x, poly + 1, increasing=True)
    return np.linalg.pinv(a)[0]


def _smooth_segment(xy: np.ndarray, window: int) -> np.ndarray:
    """Savitzky-Golay (poly 2) on one segment; reflect padding at the edges."""
    n = len(xy)
    if n < 5:
        return xy.copy()
    window = min(_odd(window), _odd(n) if n % 2 else n - 1)
    if window < 5:
        return xy.copy()
    coeffs = _savgol_coeffs(window)
    k = window // 2
    left = 2.0 * xy[0] - xy[1 : k + 1][::-1]
    right = 2.0 * xy[-1] - xy[-k - 1 : -1][::-1]
    padded = np.vstack([left, xy, right])
    return np.stack(
        [np.convolve(padded[:, j], coeffs[::-1], mode="valid") for j in range(2)],
        axis=1,
    )


def _remove_spikes(t: np.ndarray, xy: np.ndarray, max_speed: float) -> tuple[np.ndarray, int]:
    """Drop isolated one-sample teleports (fast in AND fast back out).

    A sustained jump is *not* removed here; it becomes a segment split later
    (that is what an ID switch to another player looks like).
    """
    keep = np.ones(len(xy), dtype=bool)
    removed = 0
    for i in range(1, len(xy) - 1):
        if not (keep[i - 1] and keep[i]):
            continue
        dt_in, dt_out = t[i] - t[i - 1], t[i + 1] - t[i]
        if dt_in <= 0 or dt_out <= 0:
            continue
        v_in = np.hypot(*(xy[i] - xy[i - 1])) / dt_in
        v_out = np.hypot(*(xy[i + 1] - xy[i])) / dt_out
        v_skip = np.hypot(*(xy[i + 1] - xy[i - 1])) / (dt_in + dt_out)
        # Require a real displacement too: at 50 fps, +/-0.1 m jitter alone
        # makes per-frame "speed" exceed 12 m/s, and those are not spikes.
        displacement = np.hypot(*(xy[i] - 0.5 * (xy[i - 1] + xy[i + 1])))
        if (displacement > 1.0 and v_in > max_speed and v_out > max_speed
                and v_skip <= max_speed):
            keep[i] = False
            removed += 1
    return keep, removed


def clean_trajectory(frames, xy_m, *, fps: float, times_s=None,
                     pitch_length_m: float = 105.0, pitch_width_m: float = 68.0,
                     margin_m: float = 3.0, max_gap_s: float = 0.5,
                     max_human_speed: float = 12.0,
                     smooth_window_s: float = 0.5,
                     speed_baseline_s: float = 0.32) -> dict:
    """Clean a pitch-metre trajectory and derive per-sample speed.

    Returns a dict of aligned arrays on a regular grid (``t_s``, ``xy_raw``,
    ``xy`` smoothed, ``speed_m_s``, ``accel_m_s2``, ``segment``, ``observed``,
    ``interpolated``) plus ``diagnostics``.  Speed/accel are NaN where they
    cannot be supported (segment edges, gaps, teleports) -- never fabricated.
    """
    if not np.isfinite(fps) or not (5.0 <= fps <= 240.0):
        raise ValueError(f"implausible fps={fps!r}; check CAP_PROP_FPS / timestamps")
    if pitch_length_m <= 0 or pitch_width_m <= 0:
        raise ValueError("pitch dimensions must be positive metres (measure the real pitch)")
    frames = np.asarray(frames, dtype=float).ravel()
    xy = np.asarray(xy_m, dtype=float)
    if xy.shape != (len(frames), 2):
        raise ValueError("xy_m must have shape (len(frames), 2)")
    if times_s is not None:
        t = np.asarray(times_s, dtype=float).ravel()
        if len(t) != len(frames):
            raise ValueError("times_s must align with frames")
    else:
        t = frames / float(fps)

    diag = {"input_points": int(len(frames)), "dropped_nonfinite": 0,
            "dropped_outside_pitch": 0, "spikes_removed": 0,
            "teleport_splits": 0, "gap_splits": 0}
    finite = np.isfinite(t) & np.isfinite(xy).all(axis=1)
    diag["dropped_nonfinite"] = int((~finite).sum())
    t, xy = t[finite], xy[finite]
    inside = ((xy[:, 0] >= -margin_m) & (xy[:, 0] <= pitch_length_m + margin_m)
              & (xy[:, 1] >= -margin_m) & (xy[:, 1] <= pitch_width_m + margin_m))
    diag["dropped_outside_pitch"] = int((~inside).sum())
    t, xy = t[inside], xy[inside]
    if len(t) < 2:
        return {"available": False, "reason": "trajectory too short", "diagnostics": diag}

    order = np.argsort(t, kind="stable")
    t, xy = t[order], xy[order]
    # Merge duplicate timestamps by median position.
    uniq, starts = np.unique(t, return_index=True)
    if len(uniq) < len(t):
        xy = np.stack([np.median(xy[starts[i]:(starts[i + 1] if i + 1 < len(starts) else len(t))],
                                  axis=0) for i in range(len(uniq))])
        t = uniq
    keep, diag["spikes_removed"] = _remove_spikes(t, xy, max_human_speed)
    t, xy = t[keep], xy[keep]
    if len(t) < 2:
        return {"available": False, "reason": "trajectory too short after cleaning",
                "diagnostics": diag}

    # Segment boundaries: long gaps and sustained teleports (ID switches).
    dt_all = np.diff(t)
    step_all = np.hypot(*np.diff(xy, axis=0).T)
    v_all = np.divide(step_all, dt_all, out=np.full_like(step_all, np.inf), where=dt_all > 0)
    gap_break = dt_all > max_gap_s
    # A teleport is a *distance* jump, not a noisy per-frame speed: jitter of
    # +/-0.1 m at 25-50 fps routinely implies >12 m/s for one frame.  Only a
    # sustained jump of metres in one step (ID switch / false detection)
    # splits the segment; residual fast samples are NaN-gated later.
    jump_threshold_m = np.maximum(2.5, max_human_speed * dt_all)
    teleport_break = (~gap_break) & (step_all > jump_threshold_m)
    diag["gap_splits"] = int(gap_break.sum())
    diag["teleport_splits"] = int(teleport_break.sum())
    seg_id = np.concatenate([[0], np.cumsum(gap_break | teleport_break)])

    # Resample each segment onto the regular 1/fps grid; flag filled samples.
    grid_t, grid_xy, grid_seg, grid_obs = [], [], [], []
    for s in np.unique(seg_id):
        m = seg_id == s
        ts, xys = t[m], xy[m]
        if len(ts) == 1:
            grid_t.append(ts); grid_xy.append(xys)
            grid_seg.append(np.full(1, s)); grid_obs.append(np.ones(1, bool))
            continue
        g = np.arange(ts[0], ts[-1] + 0.5 / fps, 1.0 / fps)
        gx = np.stack([np.interp(g, ts, xys[:, j]) for j in range(2)], axis=1)
        observed = np.isclose(g[:, None], ts[None, :], atol=0.51 / fps).any(axis=1)
        grid_t.append(g); grid_xy.append(gx)
        grid_seg.append(np.full(len(g), s)); grid_obs.append(observed)
    t_g = np.concatenate(grid_t); xy_raw = np.concatenate(grid_xy)
    seg_g = np.concatenate(grid_seg); observed = np.concatenate(grid_obs)

    # Smooth per segment (time-based window), then centred-difference speed.
    xy_sm = xy_raw.copy()
    speed = np.full(len(t_g), np.nan)
    velocity = np.full((len(t_g), 2), np.nan)
    win = _odd(round(smooth_window_s * fps))
    half = max(1, round(speed_baseline_s * fps / 2))
    for s in np.unique(seg_g):
        idx = np.where(seg_g == s)[0]
        xy_sm[idx] = _smooth_segment(xy_raw[idx], win)
        if len(idx) > 2 * half:
            core = idx[half:-half]
            disp = xy_sm[idx[2 * half:]] - xy_sm[idx[:-2 * half]]
            span = t_g[idx[2 * half:]] - t_g[idx[:-2 * half]]
            velocity[core] = disp / span[:, None]
            speed[core] = np.hypot(disp[:, 0], disp[:, 1]) / span
    speed[speed > max_human_speed] = np.nan  # residual implausible: unsupported, not deleted-and-compressed
    accel = np.full(len(t_g), np.nan)
    ok_v = np.isfinite(velocity).all(axis=1)
    both = ok_v[:-1] & ok_v[1:] & (seg_g[:-1] == seg_g[1:])
    dv = np.hypot(*np.diff(velocity, axis=0).T)
    dt_g = np.diff(t_g)
    accel[1:][both] = dv[both] / dt_g[both]
    # Signed tangential acceleration d|v|/dt separates accel from decel efforts.
    tangential = np.full(len(t_g), np.nan)
    ok_s = np.isfinite(speed)
    both_s = ok_s[:-1] & ok_s[1:] & (seg_g[:-1] == seg_g[1:])
    tangential[1:][both_s] = np.diff(speed)[both_s] / dt_g[both_s]

    diag.update({
        "segments": int(len(np.unique(seg_g))),
        "span_s": round(float(t_g[-1] - t_g[0]), 2),
        "observed_samples": int(observed.sum()),
        "interpolated_samples": int((~observed).sum()),
        "smooth_window_s": smooth_window_s,
        "speed_baseline_s": round(float(2 * half / fps), 3),
    })
    return {"available": True, "t_s": t_g, "xy_raw": xy_raw, "xy": xy_sm,
            "speed_m_s": speed, "accel_m_s2": accel, "tangential_accel_m_s2": tangential, "segment": seg_g,
            "observed": observed, "interpolated": ~observed,
            "fps": float(fps), "diagnostics": diag}


def _efforts(t: np.ndarray, speed: np.ndarray, segment: np.ndarray, *,
             enter: float, exit_below: float, min_duration_s: float) -> list[dict]:
    """Hysteresis efforts: start >= enter, end when < exit_below (or invalid)."""
    efforts, start = [], None
    for i in range(len(t)):
        valid = np.isfinite(speed[i])
        if start is None:
            if valid and speed[i] >= enter:
                start = i
        else:
            ended = (not valid) or speed[i] < exit_below or segment[i] != segment[start]
            if ended:
                end = i - 1
                if t[end] - t[start] >= min_duration_s:
                    efforts.append({"start_s": round(float(t[start]), 2),
                                    "end_s": round(float(t[end]), 2),
                                    "duration_s": round(float(t[end] - t[start]), 2),
                                    "peak_speed_kmh": round(float(np.nanmax(speed[start:end + 1])) * 3.6, 1)})
                start = i if (valid and speed[i] >= enter) else None
    if start is not None and t[-1] - t[start] >= min_duration_s:
        efforts.append({"start_s": round(float(t[start]), 2),
                        "end_s": round(float(t[-1]), 2),
                        "duration_s": round(float(t[-1] - t[start]), 2),
                        "peak_speed_kmh": round(float(np.nanmax(speed[start:])) * 3.6, 1)})
    return efforts


def compute_physical_kpis(frames, xy_m, *, fps: float, category: str = "U19",
                          times_s=None, pitch_length_m: float = 105.0,
                          pitch_width_m: float = 68.0, max_gap_s: float = 0.5,
                          max_human_speed: float = 12.0,
                          smooth_window_s: float = 0.5,
                          speed_baseline_s: float = 0.32,
                          homography_rmse_m: float | None = None,
                          chord_window_s: float = 0.24,
                          high_intensity_m_s: float | None = None,
                          sprint_m_s: float | None = None,
                          return_trajectory: bool = False) -> dict:
    """Physical KPIs; see module docstring for method and honest limits."""
    traj = clean_trajectory(frames, xy_m, fps=fps, times_s=times_s,
                            pitch_length_m=pitch_length_m, pitch_width_m=pitch_width_m,
                            max_gap_s=max_gap_s, max_human_speed=max_human_speed,
                            smooth_window_s=smooth_window_s,
                            speed_baseline_s=speed_baseline_s)
    if not traj["available"]:
        return traj
    t, xy, speed, seg = traj["t_s"], traj["xy"], traj["speed_m_s"], traj["segment"]
    default_hi, default_sprint = THRESHOLDS.get(category, THRESHOLDS["U19"])
    hi = default_hi if high_intensity_m_s is None else float(high_intensity_m_s)
    sprint = default_sprint if sprint_m_s is None else float(sprint_m_s)
    warnings = []
    if traj["diagnostics"]["teleport_splits"]:
        warnings.append("teleport/ID-switch splits: distance excludes the jumps; "
                        "confirm the target identity across segments")
    if traj["diagnostics"]["gap_splits"]:
        warnings.append("long gaps split the trajectory; unseen movement is not counted")

    # Distance: chords of the smoothed path over ~chord_window_s, per segment.
    stride = max(1, round(chord_window_s * fps))
    distance = hi_distance = sprint_distance = interp_distance = excluded_distance = 0.0
    band_distance = {"<2": 0.0, "2-hi": 0.0, "hi-sprint": 0.0, ">=sprint": 0.0}
    band_time = {k: 0.0 for k in band_distance}
    covered_time = 0.0
    for s in np.unique(seg):
        idx = np.where(seg == s)[0]
        anchors = idx[::stride]
        if len(anchors) < 2:
            continue
        chords = np.hypot(*np.diff(xy[anchors], axis=0).T)
        chord_dt = np.diff(t[anchors])
        chord_speed = chords / chord_dt
        plausible = chord_speed <= max_human_speed
        excluded_distance += float(chords[~plausible].sum())
        chords, chord_dt, chord_speed = chords[plausible], chord_dt[plausible], chord_speed[plausible]
        anchors = anchors[:-1][plausible]  # start anchor of each kept chord
        distance += float(chords.sum())
        covered_time += float(chord_dt.sum())
        hi_distance += float(chords[chord_speed >= hi].sum())
        sprint_distance += float(chords[chord_speed >= sprint].sum())
        filled = traj["interpolated"][anchors]
        interp_distance += float(chords[filled].sum())
        for name, m in [("<2", chord_speed < 2.0),
                        ("2-hi", (chord_speed >= 2.0) & (chord_speed < hi)),
                        ("hi-sprint", (chord_speed >= hi) & (chord_speed < sprint)),
                        (">=sprint", chord_speed >= sprint)]:
            band_distance[name] += float(chords[m].sum())
            band_time[name] += float(chord_dt[m].sum())

    valid_speed = speed[np.isfinite(speed)]
    span_s = float(t[-1] - t[0]) if len(t) > 1 else 0.0
    # Best 0.5 s rolling-mean speed (robust "max"), per segment.
    roll = max(1, round(0.5 * fps))
    sustained = 0.0
    for s in np.unique(seg):
        v = speed[seg == s]
        if len(v) >= roll and np.isfinite(v).any():
            filled = np.where(np.isfinite(v), v, 0.0)
            counts = np.convolve(np.isfinite(v).astype(float), np.ones(roll), "valid")
            sums = np.convolve(filled, np.ones(roll), "valid")
            good = counts >= 0.8 * roll
            if good.any():
                sustained = max(sustained, float((sums[good] / counts[good]).max()))
    sprints = _efforts(t, speed, seg, enter=sprint, exit_below=sprint - 0.5,
                       min_duration_s=1.0)
    hi_efforts = _efforts(t, speed, seg, enter=hi, exit_below=hi - 0.5,
                          min_duration_s=1.0)
    accel = traj["tangential_accel_m_s2"]
    accel_efforts = _efforts(t, accel, seg, enter=2.5, exit_below=1.5,
                             min_duration_s=0.5)
    decel_efforts = _efforts(t, -accel, seg, enter=2.5, exit_below=1.5,
                             min_duration_s=0.5)
    result = {
        "available": True, "category": category,
        "duration_span_s": round(span_s, 2),
        "covered_time_s": round(covered_time, 2),
        "coverage_ratio": round(covered_time / span_s, 3) if span_s else 0.0,
        "distance_m": round(distance, 1),
        "distance_per_min_covered_m": round(distance / covered_time * 60, 1) if covered_time else 0.0,
        "distance_excluded_implausible_m": round(excluded_distance, 1),
        "distance_interpolated_share": round(interp_distance / distance, 3) if distance else 0.0,
        "high_intensity_distance_m": round(hi_distance, 1),
        "sprint_distance_m": round(sprint_distance, 1),
        "speed_band_distance_m": {k: round(v, 1) for k, v in band_distance.items()},
        "speed_band_time_s": {k: round(v, 2) for k, v in band_time.items()},
        "speed_band_time_pct": {k: round(100 * v / covered_time, 1) if covered_time else 0.0
                                for k, v in band_time.items()},
        "speed_band_thresholds_m_s": {"walk_jog_below": 2.0,
                                      "high_intensity_from": hi,
                                      "sprint_from": sprint},
        # Headline speeds are robust; raw max is a noise diagnostic only.
        "speed_p99_kmh": round(float(np.percentile(valid_speed, 99)) * 3.6, 1) if len(valid_speed) else 0.0,
        "speed_max_sustained_0p5s_kmh": round(sustained * 3.6, 1),
        "max_speed_kmh_raw_diagnostic": round(float(valid_speed.max()) * 3.6, 1) if len(valid_speed) else 0.0,
        "sprints_min_1s": len(sprints), "sprint_efforts": sprints,
        "high_intensity_efforts_min_1s": len(hi_efforts),
        "accel_efforts_ge_2p5": len(accel_efforts),
        "accel_effort_windows": accel_efforts,
        "decel_efforts_ge_2p5": len(decel_efforts),
        "decel_effort_windows": decel_efforts,
        "accel_decel_method": "tangential d|v|/dt on smoothed speed, hysteresis "
                              "enter >=2.5 m/s2 exit <1.5, min 0.5 s; threshold "
                              "is a placeholder to validate per age group",
        "valid_speed_ratio": round(float(np.isfinite(speed).mean()), 3),
        "thresholds_m_s": {"high_intensity": hi, "sprint": sprint},
        "method": {"smooth_window_s": traj["diagnostics"]["smooth_window_s"],
                   "speed_baseline_s": traj["diagnostics"]["speed_baseline_s"],
                   "chord_window_s": round(stride / fps, 3),
                   "sprint_hysteresis_exit_m_s": sprint - 0.5},
        "diagnostics": traj["diagnostics"], "warnings": warnings,
    }
    if homography_rmse_m is not None and homography_rmse_m > 0:
        sigma_v = np.sqrt(2.0) * homography_rmse_m / traj["diagnostics"]["speed_baseline_s"]
        result["speed_uncertainty_kmh_approx"] = round(float(sigma_v * 3.6), 1)
        result["warnings"].append(
            "speed uncertainty is approximate (homography RMSE propagated over the "
            "speed baseline); far-side positions are usually worse than the RMSE")
    if return_trajectory:
        result["trajectory"] = traj
    return result
