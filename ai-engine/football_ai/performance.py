"""Player-performance indicators from existing segments + trajectory.

No new model and no black box.  Everything here is arithmetic over the
rule-based possession segments, their pitch-metre start/end positions, the
cleaned trajectory and the physical KPIs that already exist:

* per-minute involvement (denominator = visible time, stated everywhere;
  a 20 s clip extrapolated to per-minute is noisy and is flagged),
* touches proxy + possession-duration distribution (individual dribble
  touches cannot be counted from owner segments -- a segment start is one
  control, and that limitation is in the output),
* progressive passes / carries and defensive/middle/attacking-third
  actions (need segment positions + a stated attacking direction),
* high-speed distance, repeated-sprint sequences, work-rate time windows
  and clip halves (fatigue drop-off is per-minute, never raw totals),
* descriptive role zones from where the player actually was (a zone
  profile, NOT a formation position),
* a transparent performance score: every component shows its raw value,
  reference, formula, weight and points.  References are placeholders for
  the academy to calibrate per age group/position -- they are not norms,
  and the score is hidden by the quality gates like everything else.

Identity/ball limits carry over unchanged: track IDs fragment (28-39 IDs
on the 5 sample clips), ball detection was 44.6% on clip 4, and event
labels are hypotheses.  Coach-confirmed merges and golden-set validation
come before any selection decision based on these numbers.
"""
from __future__ import annotations

import math
from collections import Counter
from typing import Hashable, Mapping, Sequence

import numpy as np

from .events import PossessionSegment
from .kpis import THRESHOLDS

# Placeholder references for the score (per visible minute unless stated).
# Calibrate per age group / position / clip type before comparing players.
DEFAULT_REFERENCES = {
    "involvement_per_min": 1.5,
    "progressive_actions_per_min": 0.3,
    "distance_per_min_m": 100.0,
    "high_speed_distance_per_min_m": 10.0,
    "recoveries_per_min": 0.2,
}
SCORE_WEIGHTS = {  # points out of 100 before renormalisation
    "involvement": 20.0,
    "ball_security": 20.0,
    "progression": 20.0,
    "physical_work_rate": 20.0,
    "defensive_contribution": 10.0,
    "availability": 10.0,
}
PROGRESSIVE_MIN_GAIN_M = 10.0
REPEATED_SPRINT_MAX_GAP_S = 30.0


def _team(team_of: Mapping, owner) -> int:
    if owner in team_of:
        return team_of[owner]
    return team_of.get(str(owner), -1)


def _seg_tuple(seg) -> tuple[Hashable, int, int]:
    if isinstance(seg, PossessionSegment):
        return seg.owner, seg.start_frame, seg.end_frame
    if isinstance(seg, Mapping):
        return seg["owner"], int(seg["start_frame"]), int(seg["end_frame"])
    owner, start, end = seg
    return owner, int(start), int(end)


def _xy(value):
    if value is None:
        return None
    arr = np.asarray(value, dtype=float).ravel()
    if arr.shape != (2,) or not np.isfinite(arr).all():
        return None
    return arr


def _third(x_m: float, pitch_length_m: float, attack_direction: int) -> str:
    """Third relative to the attacking direction (+1 attacks +x)."""
    frac = x_m / pitch_length_m if pitch_length_m else 0.5
    if attack_direction < 0:
        frac = 1.0 - frac
    return "defensive" if frac < 1 / 3 else "middle" if frac < 2 / 3 else "attacking"


def _forward_gain_m(x_from: float, x_to: float, attack_direction: int) -> float:
    return (x_to - x_from) * (1 if attack_direction >= 0 else -1)


def _is_progressive(x_from, x_to, pitch_length_m, attack_direction) -> bool:
    gain = _forward_gain_m(x_from, x_to, attack_direction)
    if gain >= PROGRESSIVE_MIN_GAIN_M:
        return True
    return (gain > 0
            and _third(x_from, pitch_length_m, attack_direction) != "attacking"
            and _third(x_to, pitch_length_m, attack_direction) == "attacking")


def _rate(count, minutes):
    return round(count / minutes, 3) if minutes else None


def _window_stats(t, xy, speed, segment, observed, lo, hi, hi_threshold):
    """Distance / high-speed distance inside [lo, hi) from cleaned trajectory.

    Chords over the sampled grid (same spirit as kpis.py); segment breaks
    and implausible steps are excluded, never bridged.
    """
    m = (t >= lo) & (t < hi)
    idx = np.where(m)[0]
    distance = hi_distance = covered = 0.0
    if len(idx) > 1:
        stride = max(1, len(idx) // 200)  # ~0.24 s chords at 25 fps scale
        anchors = idx[::stride]
        for a, b in zip(anchors, anchors[1:]):
            if segment[a] != segment[b]:
                continue
            dt = t[b] - t[a]
            if dt <= 0 or dt > 2.0:
                continue
            step = float(np.hypot(*(xy[b] - xy[a])))
            if step / dt > 12.0:
                continue
            distance += step
            covered += dt
            v = speed[a]
            if np.isfinite(v) and v >= hi_threshold:
                hi_distance += step
    return {"distance_m": round(distance, 1),
            "high_speed_distance_m": round(hi_distance, 1),
            "covered_s": round(covered, 1),
            "distance_per_min_m": round(distance / covered * 60, 1) if covered else None}


def player_performance(segments: Sequence, *, team_of: Mapping, fps: float,
                       target: Hashable,
                       visible_s: float | None = None,
                       clip_duration_s: float | None = None,
                       segment_positions: Sequence | None = None,
                       pitch_length_m: float = 105.0,
                       pitch_width_m: float = 68.0,
                       attack_direction: int = 1,
                       trajectory: Mapping | None = None,
                       physical_kpis: Mapping | None = None,
                       zones: Mapping | None = None,
                       category: str = "U19",
                       window_s: float = 300.0,
                       references: Mapping | None = None,
                       baseline: Mapping | None = None,
                       quality: Mapping | None = None,
                       min_flight_s: float = 0.16) -> dict:
    """Transparent player-performance block for report.json / the app.

    ``segment_positions`` is aligned with ``segments``: each item is
    ``(start_xy_m, end_xy_m)`` (either may be None).  ``trajectory`` is the
    dict from ``kpis.clean_trajectory`` (or compute_physical_kpis with
    ``return_trajectory=True``).  ``baseline`` is a previous performance
    dict (or a full report containing one) for delta fields.
    """
    if fps <= 0:
        raise ValueError("fps must be positive")
    if attack_direction not in (1, -1):
        raise ValueError("attack_direction must be +1 (attacking +x) or -1")
    refs = {**DEFAULT_REFERENCES, **dict(references or {})}
    segs = [_seg_tuple(s) for s in segments]
    positions = list(segment_positions or [])
    if positions and len(positions) != len(segs):
        raise ValueError("segment_positions must align with segments")
    team_t = _team(team_of, target)
    min_flight = max(1, round(min_flight_s * fps))
    warnings: list[str] = []

    target_segs = [(i, s) for i, s in enumerate(segs) if s[0] == target]
    durations_s = [(e - s + 1) / fps for _, (_, s, e) in target_segs]
    time_on_ball_s = sum(durations_s)
    if clip_duration_s is None and segs:
        clip_duration_s = (max(e for _, _, e in segs) + 1) / fps
    denom_s = visible_s if visible_s else clip_duration_s
    denom_min = denom_s / 60.0 if denom_s else None
    denom_label = "visible time" if visible_s else "clip time (visible unknown)"
    if denom_s and denom_s < 300:
        warnings.append(
            f"short observation ({denom_s:.0f} s): per-minute rates and the "
            "score are extrapolations -- compare only with similar clips")

    # --- events involving the target (same rules as events.py) -------------
    counts = Counter()
    _third_keys = ("possessions", "passes_completed", "passes_received",
                   "balls_lost", "recoveries", "progressive_passes",
                   "progressive_carries")
    third_actions = {t: Counter({k: 0 for k in _third_keys})
                     for t in ("defensive", "middle", "attacking")}
    progressive_passes = progressive_carries = 0
    pass_forward_gain = carry_forward_gain = 0.0
    progressive_available = bool(positions)

    def pos(i, which):
        if not positions:
            return None
        pair = positions[i]
        if pair is None:
            return None
        return _xy(pair[0] if which == "start" else pair[1])

    for i, (owner, s, e) in target_segs:
        start_xy, end_xy = pos(i, "start"), pos(i, "end")
        if start_xy is not None:
            third_actions[_third(start_xy[0], pitch_length_m, attack_direction)]["possessions"] += 1
        if start_xy is not None and end_xy is not None:
            gain = _forward_gain_m(start_xy[0], end_xy[0], attack_direction)
            carry_forward_gain += max(gain, 0.0)
            if _is_progressive(start_xy[0], end_xy[0], pitch_length_m, attack_direction):
                progressive_carries += 1
                third_actions[_third(start_xy[0], pitch_length_m, attack_direction)]["progressive_carries"] += 1

    for i in range(len(segs) - 1):
        p, q = segs[i], segs[i + 1]
        gap = q[1] - p[2]
        if p[0] == target and q[0] != target:
            same_team = _team(team_of, q[0]) == team_t and team_t != -1
            end_xy = pos(i, "end")
            third = (_third(end_xy[0], pitch_length_m, attack_direction)
                     if end_xy is not None else None)
            if same_team:
                counts["passes_completed"] += 1
                if third:
                    third_actions[third]["passes_completed"] += 1
                recv_xy = pos(i + 1, "start")
                if end_xy is not None and recv_xy is not None:
                    gain = _forward_gain_m(end_xy[0], recv_xy[0], attack_direction)
                    pass_forward_gain += max(gain, 0.0)
                    if _is_progressive(end_xy[0], recv_xy[0], pitch_length_m, attack_direction):
                        progressive_passes += 1
                        if third:
                            third_actions[third]["progressive_passes"] += 1
            elif gap >= min_flight:
                counts["intercepted_passes"] += 1
                if third:
                    third_actions[third]["balls_lost"] += 1
            else:
                counts["dispossessed"] += 1
                if third:
                    third_actions[third]["balls_lost"] += 1
        elif q[0] == target and p[0] != target:
            start_xy = pos(i + 1, "start")
            third = (_third(start_xy[0], pitch_length_m, attack_direction)
                     if start_xy is not None else None)
            if _team(team_of, p[0]) == team_t and team_t != -1:
                counts["passes_received"] += 1
                if third:
                    third_actions[third]["passes_received"] += 1
            else:
                counts["recoveries"] += 1
                if third:
                    third_actions[third]["recoveries"] += 1

    possessions = len(target_segs)
    balls_lost = counts["intercepted_passes"] + counts["dispossessed"]
    passes_attempted = counts["passes_completed"] + counts["intercepted_passes"]
    # Touches proxy: one control per possession segment.  Dribble touches
    # inside a segment are invisible to owner tracking -- stated, not hidden.
    touches_proxy = possessions
    involvement = possessions + counts["passes_received"] + counts["recoveries"]

    involvement_block = {
        "available": True,
        "denominator": denom_label,
        "denominator_s": round(denom_s, 1) if denom_s else None,
        "possessions": possessions,
        "touches_proxy": touches_proxy,
        "touches_proxy_note": "one control per possession segment; individual "
                              "dribble touches cannot be counted from owner segments",
        "involvement_actions": involvement,
        "involvement_formula": "possessions + passes_received + recoveries",
        "per_min": {
            "possessions": _rate(possessions, denom_min),
            "touches_proxy": _rate(touches_proxy, denom_min),
            "involvement": _rate(involvement, denom_min),
            "passes_completed": _rate(counts["passes_completed"], denom_min),
            "passes_received": _rate(counts["passes_received"], denom_min),
            "recoveries": _rate(counts["recoveries"], denom_min),
            "balls_lost": _rate(balls_lost, denom_min),
            "time_on_ball_s_per_min": _rate(time_on_ball_s, denom_min),
        },
    }

    if durations_s:
        arr = np.asarray(durations_s)
        possession_block = {
            "available": True,
            "possessions": possessions,
            "time_on_ball_s": round(time_on_ball_s, 2),
            "pct_of_denominator": round(100 * time_on_ball_s / denom_s, 1) if denom_s else None,
            "duration_mean_s": round(float(arr.mean()), 2),
            "duration_median_s": round(float(np.median(arr)), 2),
            "duration_p90_s": round(float(np.percentile(arr, 90)), 2),
            "duration_max_s": round(float(arr.max()), 2),
            "long_possessions_ge_5s": int((arr >= 5).sum()),
            "quick_release_le_2s": int((arr <= 2).sum()),
        }
    else:
        possession_block = {"available": False,
                            "reason": "target never owned the ball in the segments"}
        warnings.append("target has no possession segments: involvement/progression "
                        "describe absence, not necessarily performance (check identity)")

    progression_block = {
        "available": progressive_available,
        "attack_direction": attack_direction,
        "definition": f"forward gain >= {PROGRESSIVE_MIN_GAIN_M:.0f} m toward goal, "
                      "or moving into the attacking third with positive gain",
        "progressive_passes": progressive_passes if progressive_available else None,
        "progressive_carries": progressive_carries if progressive_available else None,
        "progressive_actions": (progressive_passes + progressive_carries)
                               if progressive_available else None,
        "progressive_actions_per_min": _rate(progressive_passes + progressive_carries,
                                             denom_min) if progressive_available else None,
        "pass_forward_gain_m": round(pass_forward_gain, 1) if progressive_available else None,
        "carry_forward_gain_m": round(carry_forward_gain, 1) if progressive_available else None,
    }
    if not progressive_available:
        progression_block["reason"] = ("segment pitch positions not supplied; "
                                       "progression/thirds need homography positions")

    thirds_block = {
        "available": progressive_available,
        "by_third": {t: dict(c) for t, c in third_actions.items()},
        "note": "action third = where the possession started (received/recovered) "
                "or ended (pass/loss), relative to attacking direction",
    }

    # --- physical: high-speed distance + repeated sprints ------------------
    kpis = dict(physical_kpis or {})
    hi_dist = kpis.get("high_intensity_distance_m")
    sprint_dist = kpis.get("sprint_distance_m")
    if sprint_dist is None:
        sprint_dist = (kpis.get("speed_band_distance_m") or {}).get(">=sprint")
    covered_min = (kpis.get("covered_time_s") or 0) / 60.0 or denom_min
    sprint_windows = []
    for w in kpis.get("sprint_efforts") or []:
        if isinstance(w, Mapping):
            sprint_windows.append((float(w["start_s"]), float(w["end_s"])))
        else:
            sprint_windows.append((float(w[0]), float(w[1])))
    sprint_windows.sort()
    sequences, current = [], []
    for w in sprint_windows:
        if current and w[0] - current[-1][1] > REPEATED_SPRINT_MAX_GAP_S:
            sequences.append(current); current = []
        current.append(w)
    if current:
        sequences.append(current)
    repeated = [s for s in sequences if len(s) >= 2]
    physical_block = {
        "available": bool(kpis),
        "high_speed_distance_m": hi_dist,
        "sprint_distance_m": sprint_dist,
        "high_speed_distance_per_min_m": _rate(hi_dist, covered_min)
                                         if isinstance(hi_dist, (int, float)) else None,
        "high_speed_share_of_distance_pct": (
            round(100 * hi_dist / kpis["distance_m"], 1)
            if isinstance(hi_dist, (int, float)) and kpis.get("distance_m") else None),
        "sprints": kpis.get("sprints_min_1s", len(sprint_windows) or None),
        "repeated_sprint": {
            "available": bool(sprint_windows),
            "definition": f"sprints whose starts follow the previous sprint end "
                          f"within {REPEATED_SPRINT_MAX_GAP_S:.0f} s form a sequence",
            "sequences_ge_2": len(repeated),
            "sprints_in_sequences": sum(len(s) for s in repeated),
            "max_sequence_length": max((len(s) for s in sequences), default=0),
        },
    }
    if not kpis:
        physical_block["reason"] = "physical KPIs not supplied"

    # --- work-rate windows + clip halves from the cleaned trajectory -------
    windows_block: dict = {"available": False,
                           "reason": "cleaned trajectory not supplied"}
    halves_block: dict = {"available": False,
                          "reason": "cleaned trajectory not supplied"}
    role_block: dict = {"available": False, "reason": "no trajectory/zones supplied"}
    if trajectory and trajectory.get("available", True) and "t_s" in trajectory:
        t = np.asarray(trajectory["t_s"], float)
        xy = np.asarray(trajectory["xy"], float)
        speed = np.asarray(trajectory["speed_m_s"], float)
        segment = np.asarray(trajectory["segment"])
        observed = np.asarray(trajectory.get("observed", np.ones(len(t), bool)), bool)
        hi_thr = THRESHOLDS.get(category, THRESHOLDS["U19"])[0]
        if len(t) > 1:
            t0, t1 = float(t[0]), float(t[-1])
            span = t1 - t0
            n_win = max(1, math.ceil(span / window_s)) if window_s > 0 else 1
            rows = []
            for k in range(n_win):
                lo, hi = t0 + k * window_s, min(t1, t0 + (k + 1) * window_s)
                stats_w = _window_stats(t, xy, speed, segment, observed, lo, hi, hi_thr)
                actions = sum(1 for _i, (_o, s, _e) in target_segs
                              if lo <= s / fps < hi)
                rows.append({"window": k + 1, "start_s": round(lo, 1),
                             "end_s": round(hi, 1), **stats_w,
                             "possessions_started": actions})
            windows_block = {"available": True, "window_s": window_s,
                             "windows": rows,
                             "note": "distance from trajectory chords per window; "
                                     "compare per-minute, windows may be partial"}
            mid = t0 + span / 2
            first = _window_stats(t, xy, speed, segment, observed, t0, mid, hi_thr)
            second = _window_stats(t, xy, speed, segment, observed, mid, t1 + 1e-9, hi_thr)
            drop = None
            if first["distance_per_min_m"] and second["distance_per_min_m"] is not None:
                drop = round(100 * (second["distance_per_min_m"]
                                    - first["distance_per_min_m"])
                             / first["distance_per_min_m"], 1)
            halves_block = {"available": True,
                            "note": "clip halves, not match halves unless the "
                                    "video is a full match",
                            "first_half": first, "second_half": second,
                            "work_rate_change_pct": drop}
            # Descriptive role zones from observed positions only.
            m = observed & np.isfinite(xy).all(axis=1)
            if m.sum() >= 10:
                pts = xy[m].copy()
                if attack_direction < 0:
                    pts[:, 0] = pitch_length_m - pts[:, 0]
                thirds_pct = {
                    name: round(100 * float(np.mean(
                        (pts[:, 0] / pitch_length_m >= lo_f)
                        & (pts[:, 0] / pitch_length_m < hi_f))), 1)
                    for name, lo_f, hi_f in (("defensive", 0, 1 / 3),
                                             ("middle", 1 / 3, 2 / 3),
                                             ("attacking", 2 / 3, 1.01))}
                channels_pct = {
                    name: round(100 * float(np.mean(
                        (pts[:, 1] / pitch_width_m >= lo_f)
                        & (pts[:, 1] / pitch_width_m < hi_f))), 1)
                    for name, lo_f, hi_f in (("y_low", 0, 1 / 3),
                                             ("centre", 1 / 3, 2 / 3),
                                             ("y_high", 2 / 3, 1.01))}
                avg = pts.mean(axis=0)
                main_third = max(thirds_pct, key=thirds_pct.get)
                main_channel = max(channels_pct, key=channels_pct.get)
                role_block = {
                    "available": True,
                    "thirds_pct": thirds_pct, "channels_pct": channels_pct,
                    "average_position_m_attacking_frame": [round(float(avg[0]), 1),
                                                           round(float(avg[1]), 1)],
                    "depth_spread_p10_p90_m": round(float(
                        np.percentile(pts[:, 0], 90) - np.percentile(pts[:, 0], 10)), 1),
                    "width_spread_p10_p90_m": round(float(
                        np.percentile(pts[:, 1], 90) - np.percentile(pts[:, 1], 10)), 1),
                    "zone_profile": f"mostly {main_third} third / {main_channel} channel",
                    "note": "descriptive zone profile from observed positions; "
                            "not a formation position or tactical role verdict",
                }
    elif zones:
        role_block = {"available": True, "zones_supplied": dict(zones),
                      "note": "zone profile supplied by heatmap; descriptive only"}

    # --- transparent score --------------------------------------------------
    display = (quality or {}).get("display", {}) if quality else {}
    gated = display.get("performance") is False or (
        quality is not None and (display.get("events") is False
                                 or display.get("physical_kpis") is False))

    def capped(value, reference):
        if value is None or not reference:
            return None
        return round(min(100.0, 100.0 * value / reference), 1)

    pass_accuracy = (round(100 * counts["passes_completed"] / passes_attempted, 1)
                     if passes_attempted else None)
    loss_rate = balls_lost / possessions if possessions else None
    ball_security = None
    if pass_accuracy is not None and loss_rate is not None:
        ball_security = round(0.6 * pass_accuracy
                              + 0.4 * max(0.0, 100.0 - 100.0 * loss_rate), 1)
    dist_per_min = kpis.get("distance_per_min_covered_m")
    physical_score = None
    if isinstance(dist_per_min, (int, float)):
        parts = [capped(dist_per_min, refs["distance_per_min_m"])]
        if physical_block["high_speed_distance_per_min_m"] is not None:
            parts.append(capped(physical_block["high_speed_distance_per_min_m"],
                                refs["high_speed_distance_per_min_m"]))
        physical_score = round(float(np.mean([p for p in parts if p is not None])), 1)
    availability = None
    if quality and isinstance(quality.get("target_visible_ratio"), (int, float)):
        availability = round(100 * quality["target_visible_ratio"], 1)
    elif kpis.get("coverage_ratio") is not None:
        availability = round(100 * kpis["coverage_ratio"], 1)

    component_defs = [
        ("involvement", capped(involvement_block["per_min"]["involvement"],
                               refs["involvement_per_min"]),
         involvement_block["per_min"]["involvement"], refs["involvement_per_min"],
         "min(100, involvement_per_min / reference * 100)"),
        ("ball_security", ball_security,
         {"pass_accuracy_pct": pass_accuracy, "losses_per_possession":
          round(loss_rate, 3) if loss_rate is not None else None},
         "pass accuracy + loss rate",
         "0.6*pass_accuracy_pct + 0.4*max(0, 100 - 100*losses/possessions)"),
        ("progression", capped(progression_block["progressive_actions_per_min"],
                               refs["progressive_actions_per_min"]),
         progression_block["progressive_actions_per_min"],
         refs["progressive_actions_per_min"],
         "min(100, progressive_actions_per_min / reference * 100)"),
        ("physical_work_rate", physical_score,
         {"distance_per_min_m": dist_per_min,
          "high_speed_distance_per_min_m":
              physical_block["high_speed_distance_per_min_m"]},
         {"distance_per_min_m": refs["distance_per_min_m"],
          "high_speed_distance_per_min_m": refs["high_speed_distance_per_min_m"]},
         "mean of capped distance/min and high-speed distance/min vs references"),
        ("defensive_contribution",
         capped(involvement_block["per_min"]["recoveries"], refs["recoveries_per_min"]),
         involvement_block["per_min"]["recoveries"], refs["recoveries_per_min"],
         "min(100, recoveries_per_min / reference * 100)"),
        ("availability", availability,
         quality.get("target_visible_ratio") if quality else kpis.get("coverage_ratio"),
         1.0, "100 * target visible ratio (or trajectory coverage)"),
    ]
    components = []
    weighted = weight_used = 0.0
    for name, score, raw, reference, formula in component_defs:
        weight = SCORE_WEIGHTS[name]
        points = round(score * weight / 100.0, 2) if score is not None else None
        if score is not None:
            weighted += points
            weight_used += weight
        components.append({"component": name, "score_0_100": score,
                           "weight": weight, "points": points,
                           "raw": raw, "reference": reference, "formula": formula,
                           "available": score is not None})
    total = round(100 * weighted / weight_used, 1) if weight_used else None
    score_block = {
        "available": total is not None and not gated,
        "total_0_100": total if not gated else None,
        "components": components,
        "weight_used": weight_used,
        "partial": weight_used < sum(SCORE_WEIGHTS.values()),
        "references_are_placeholders": True,
        "note": "transparent arithmetic vs placeholder references (calibrate per "
                "age/position/clip type); unavailable components renormalise "
                "weights and set partial=true; not a selection verdict",
    }
    if gated:
        score_block["hidden_by_quality_gate"] = True
        score_block["reason"] = "events/physical quality gate failed; see quality.warnings"
        warnings.append("performance score hidden by quality gate "
                        "(ball/homography/visibility below threshold)")

    result = {
        "available": True,
        "target_track_id": str(target), "team": team_t,
        "involvement": involvement_block,
        "possession_detail": possession_block,
        "progression": progression_block,
        "third_actions": thirds_block,
        "physical": physical_block,
        "work_rate_windows": windows_block,
        "clip_halves": halves_block,
        "role_zones": role_block,
        "performance_score": score_block,
        "counts": {"possessions": possessions, "touches_proxy": touches_proxy,
                   "passes_completed": counts["passes_completed"],
                   "passes_attempted": passes_attempted,
                   "pass_accuracy_pct": pass_accuracy,
                   "passes_received": counts["passes_received"],
                   "balls_lost": balls_lost,
                   "recoveries": counts["recoveries"]},
        "method": {
            "per_minute_denominator": denom_label,
            "progressive_definition": progression_block["definition"],
            "repeated_sprint_definition": physical_block["repeated_sprint"]["definition"],
            "score": "component arithmetic, see performance_score.components",
        },
        "warnings": warnings + [
            "track IDs are not confirmed players (sample clips: 28-39 IDs); "
            "confirm merges before ranking individuals",
            "event labels are rule-based hypotheses; ball detection gates apply "
            "(clip 4 sample: 44.6%)",
        ],
    }
    if baseline is not None:
        result["comparison_vs_baseline"] = compare_performance(result, baseline)
    return result


_COMPARE_PATHS = [
    ("involvement.per_min.involvement", "Involvement / min"),
    ("involvement.per_min.touches_proxy", "Touches proxy / min"),
    ("possession_detail.time_on_ball_s", "Time on ball (s)"),
    ("possession_detail.duration_median_s", "Median possession (s)"),
    ("progression.progressive_actions_per_min", "Progressive actions / min"),
    ("physical.high_speed_distance_per_min_m", "High-speed distance / min (m)"),
    ("physical.repeated_sprint.sequences_ge_2", "Repeated-sprint sequences"),
    ("clip_halves.work_rate_change_pct", "Work-rate change 2nd half (%)"),
    ("performance_score.total_0_100", "Performance score (transparent)"),
]


def _get(obj, dotted):
    cur = obj
    for part in dotted.split("."):
        if not isinstance(cur, Mapping) or part not in cur:
            return None
        cur = cur[part]
    return cur


def compare_performance(current: Mapping, baseline: Mapping) -> dict:
    """Deltas vs a baseline performance block (or full report containing one)."""
    base = baseline
    if isinstance(baseline, Mapping) and "player" in baseline:
        base = _get(baseline, "player.performance") or {}
    rows = []
    for path, label in _COMPARE_PATHS:
        cur, old = _get(current, path), _get(base, path)
        delta = (round(cur - old, 3)
                 if isinstance(cur, (int, float)) and isinstance(old, (int, float))
                 else None)
        rows.append({"metric": path, "label": label, "current": cur,
                     "baseline": old, "delta": delta,
                     "delta_pct": round(100 * delta / old, 1)
                                  if delta is not None and old else None})
    return {"available": any(r["delta"] is not None for r in rows),
            "metrics": rows,
            "note": "arithmetic deltas only; opponent, minutes, camera, identity "
                    "fragmentation and coverage can explain changes"}
