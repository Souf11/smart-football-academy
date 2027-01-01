from __future__ import annotations

# Display gates: below these, precise-looking numbers mislead coaches.
GATES = {"ball_min": 0.6, "homography_min": 0.8, "target_visible_min": 0.5}

def quality_report(*, n_frames, ball_detected_frames, homography_frames, distinct_track_ids,
                   target_visible_frames, fps) -> dict:
    """Gate what the app is allowed to display. Never show precise-looking
    KPIs when coverage is poor; show a warning instead.

    ``display`` booleans are the contract; ``display_reasons`` explains each
    gate for the UI, and ``level`` is a coarse good/caution/poor badge.
    """
    def ratio(a): return round(a/n_frames,3) if n_frames else 0.0
    ball=ratio(ball_detected_frames); homo=ratio(homography_frames); vis=ratio(target_visible_frames)
    warnings=[]
    if ball<GATES["ball_min"]: warnings.append("Ball detected in <60% of frames: pass/loss counts are unreliable.")
    if homo<GATES["homography_min"]: warnings.append("Homography missing in >20% of frames: hide or flag physical KPIs.")
    if vis<GATES["target_visible_min"]: warnings.append("Target visible <50% of clip: stats describe visible time only.")
    if distinct_track_ids>40: warnings.append("Many track IDs: likely fragmentation/ID switches; confirm merges.")
    elif distinct_track_ids>30: warnings.append("Track IDs above a normal squad+referees: likely some fragmentation; check merge suggestions.")
    display={
      "events": ball>=GATES["ball_min"],
      "physical_kpis": homo>=GATES["homography_min"] and vis>=GATES["target_visible_min"],
      "heatmap": homo>0,
      "zones": homo>=GATES["homography_min"],
      "all_player_summary": ball>=GATES["ball_min"],
      "pass_network": ball>=GATES["ball_min"],
      "comparison": ball>=GATES["ball_min"] and homo>=GATES["homography_min"],
      # Performance mixes ball events + physical KPIs + zones: all must pass.
      "performance": ball>=GATES["ball_min"] and homo>=GATES["homography_min"] and vis>=GATES["target_visible_min"],
    }
    reasons={
      "events": f"ball {ball:.0%} vs gate {GATES['ball_min']:.0%}",
      "physical_kpis": f"homography {homo:.0%} (gate {GATES['homography_min']:.0%}), target visible {vis:.0%} (gate {GATES['target_visible_min']:.0%})",
      "heatmap": f"homography {homo:.0%} (any coverage draws, zones need the gate)",
      "zones": f"homography {homo:.0%} vs gate {GATES['homography_min']:.0%}",
      "all_player_summary": f"ball {ball:.0%} vs gate {GATES['ball_min']:.0%}",
      "pass_network": f"ball {ball:.0%} vs gate {GATES['ball_min']:.0%}",
      "comparison": "needs events + physical KPI gates on both reports",
      "performance": "needs ball + homography + visibility gates (events and physical KPIs both feed it)",
    }
    level = "good" if all(display.values()) and distinct_track_ids<=30 else (
        "poor" if not display["events"] and not display["physical_kpis"] else "caution")
    return {"duration_s":round(n_frames/fps,2) if fps else None,
      "ball_detection_ratio":ball,"homography_coverage_ratio":homo,
      "target_visible_ratio":vis,"distinct_track_ids":distinct_track_ids,
      "level":level,"gates":dict(GATES),
      "display":display,"display_reasons":reasons,
      "warnings":warnings}
