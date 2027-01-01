"""Assemble report.json + a PDF-ready summary + comparison fields.

No new model: this packages existing stats/KPIs/zones/analytics, applies
the quality display gates (hidden sections are replaced by the warning,
never silently shown), and renders a plain Markdown/HTML summary the app
can print to PDF.  Comparison is arithmetic on two reports with explicit
quality/config mismatch warnings -- it does not prove improvement.
"""
from __future__ import annotations

import html
from typing import Mapping

SCHEMA_VERSION = "1.2"

# Metrics compared by default: (dotted path in report, label, higher_is_better|None)
COMPARISON_METRICS = [
    ("player.stats.time_on_ball_s", "Time on ball (s)", None),
    ("player.stats.passes_completed", "Passes completed", True),
    ("player.stats.pass_accuracy_pct", "Pass accuracy (%)", True),
    ("player.stats.balls_lost", "Balls lost", False),
    ("player.stats.recoveries", "Recoveries", True),
    ("player.physical_kpis.distance_m", "Distance (m)", None),
    ("player.physical_kpis.distance_per_min_covered_m", "Distance / covered min (m)", None),
    ("player.physical_kpis.high_intensity_distance_m", "High-intensity distance (m)", None),
    ("player.physical_kpis.speed_p99_kmh", "Robust speed p99 (km/h)", None),
    ("player.physical_kpis.sprints_min_1s", "Sprints >=1 s", None),
    ("player.physical_kpis.accel_efforts_ge_2p5", "Accel efforts >=2.5 m/s2", None),
    ("player.physical_kpis.decel_efforts_ge_2p5", "Decel efforts >=2.5 m/s2", None),
    ("player.performance.involvement.per_min.involvement", "Involvement / visible min", None),
    ("player.performance.progression.progressive_actions_per_min", "Progressive actions / min", True),
    ("player.performance.physical.high_speed_distance_per_min_m", "High-speed distance / min (m)", None),
    ("player.performance.performance_score.total_0_100", "Performance score (transparent)", None),
]


def _get(obj, dotted, default=None):
    cur = obj
    for part in dotted.split("."):
        if not isinstance(cur, Mapping) or part not in cur:
            return default
        cur = cur[part]
    return cur


def build_report(*, config: Mapping, quality: Mapping, player: Mapping,
                 all_players: Mapping | None = None,
                 track_merge_suggestions: list | None = None,
                 artifacts: Mapping | None = None,
                 model_versions: Mapping | None = None,
                 video: Mapping | None = None,
                 baseline_report: Mapping | None = None) -> dict:
    """Versioned result JSON.  Sections the quality gates hide are kept
    only as ``{"available": False, "hidden_by_quality_gate": True, ...}``
    so the app cannot accidentally render unreliable numbers."""
    display = (quality or {}).get("display", {})
    player = dict(player or {})
    gated = []
    if display.get("events") is False:
        for key in ("stats", "events"):
            if key in player:
                player[key] = {"available": False, "hidden_by_quality_gate": True,
                               "reason": "ball detection below gate; see quality.warnings"}
                gated.append(f"player.{key}")
    if display.get("physical_kpis") is False and "physical_kpis" in player:
        player["physical_kpis"] = {"available": False, "hidden_by_quality_gate": True,
                                   "reason": "homography/visibility below gate; see quality.warnings"}
        gated.append("player.physical_kpis")
    if display.get("heatmap") is False and "zones" in player:
        player["zones"] = {"available": False, "hidden_by_quality_gate": True,
                           "reason": "no homography coverage; zones would not be metres"}
        gated.append("player.zones")
    if display.get("performance") is False and "performance" in player:
        player["performance"] = {"available": False, "hidden_by_quality_gate": True,
                                 "reason": "ball/homography/visibility below gate; "
                                           "performance mixes events + physical KPIs"}
        gated.append("player.performance")
    if display.get("pass_network") is False and all_players:
        all_players = {**all_players,
                       "pass_network": {"available": False, "hidden_by_quality_gate": True,
                                        "reason": "ball detection below gate"}}
        gated.append("all_players.pass_network")

    report = {
        "schema_version": SCHEMA_VERSION,
        "video": dict(video or {}),
        "config": dict(config or {}),
        "quality": dict(quality or {}),
        "player": player,
        "all_players": dict(all_players or {}),
        "identity": {
            "target_track_ids": player.get("track_ids", []),
            "track_merge_suggestions": track_merge_suggestions or [],
            "merge_policy": "suggestions only; coach confirms, never auto-applied",
        },
        "artifacts": dict(artifacts or {}),
        "model_versions": dict(model_versions or {}),
        "gated_sections": gated,
        "comparison": None,
    }
    if baseline_report is not None:
        report["comparison"] = compare_reports(report, baseline_report)
    return report


def compare_reports(current: Mapping, baseline: Mapping) -> dict:
    """Delta fields vs a previous report (same player/clip type ideally).

    Warns when quality or config differ enough that deltas may be an
    artefact of coverage/camera/pitch, not of the player.
    """
    rows = []
    for path, label, higher in COMPARISON_METRICS:
        cur, base = _get(current, path), _get(baseline, path)
        if not isinstance(cur, (int, float)) or not isinstance(base, (int, float)):
            rows.append({"metric": path, "label": label, "current": cur,
                         "baseline": base, "delta": None, "delta_pct": None,
                         "direction": "unavailable"})
            continue
        delta = round(cur - base, 2)
        rows.append({
            "metric": path, "label": label, "current": cur, "baseline": base,
            "delta": delta,
            "delta_pct": round(100 * delta / base, 1) if base else None,
            "direction": ("same" if delta == 0 else
                          "up" if delta > 0 else "down"),
            "higher_is_better": higher,
        })
    warnings = []
    for key in ("ball_detection_ratio", "homography_coverage_ratio",
                "target_visible_ratio"):
        cur = _get(current, f"quality.{key}"); base = _get(baseline, f"quality.{key}")
        if isinstance(cur, (int, float)) and isinstance(base, (int, float)) \
                and abs(cur - base) >= 0.15:
            warnings.append(f"{key} differs by {abs(cur-base):.2f}: deltas may "
                            "reflect coverage, not performance")
    for key in ("category", "camera_mode", "tracker",
                "pitch_length_m", "pitch_width_m"):
        if _get(current, f"config.{key}") != _get(baseline, f"config.{key}"):
            warnings.append(f"config.{key} differs between reports: compare with care")
    if current.get("gated_sections") or baseline.get("gated_sections"):
        warnings.append("one report has quality-gated sections: those metrics are unavailable")
    return {"available": any(r["delta"] is not None for r in rows),
            "metrics": rows, "warnings": warnings,
            "note": "arithmetic deltas only; different opponents/minutes/camera "
                    "can explain changes -- not proof of improvement"}


def _fmt(value) -> str:
    if value is None:
        return "-"
    if isinstance(value, float):
        return f"{value:g}"
    return str(value)


def summary_markdown(report: Mapping, *, title: str = "Player performance report") -> str:
    """PDF-ready one-page summary (Markdown; app prints/renders to PDF)."""
    q = report.get("quality", {}); p = report.get("player", {})
    lines = [f"# {title}", "",
             f"Track IDs: {_fmt(p.get('track_ids'))} · Team: {_fmt(p.get('team'))} · "
             f"Schema: {_fmt(report.get('schema_version'))}", "",
             "## Quality (read first)",
             f"- Ball detected: {_fmt(q.get('ball_detection_ratio'))} · "
             f"Homography: {_fmt(q.get('homography_coverage_ratio'))} · "
             f"Target visible: {_fmt(q.get('target_visible_ratio'))} · "
             f"Distinct track IDs: {_fmt(q.get('distinct_track_ids'))}"]
    for w in q.get("warnings", []):
        lines.append(f"- ⚠️ {w}")
    if report.get("gated_sections"):
        lines.append(f"- Hidden by quality gates: {', '.join(report['gated_sections'])}")

    def section(name, data, keys):
        lines.extend(["", f"## {name}"])
        if not isinstance(data, Mapping) or data.get("available") is False \
                or data.get("hidden_by_quality_gate"):
            reason = data.get("reason") if isinstance(data, Mapping) else None
            lines.append(f"_Unavailable{': ' + reason if reason else ''}._")
            return
        for key, label in keys:
            if key in data:
                lines.append(f"- {label}: **{_fmt(data[key])}**")

    section("Ball stats (rule-based hypotheses)", p.get("stats", {}), [
        ("visible_s", "Visible (s)"), ("possessions", "Possessions"),
        ("time_on_ball_s", "Time on ball (s)"),
        ("passes_completed", "Passes completed"),
        ("passes_attempted", "Passes attempted"),
        ("pass_accuracy_pct", "Pass accuracy (%)"),
        ("balls_lost", "Balls lost"), ("recoveries", "Recoveries"),
        ("passes_received", "Passes received"),
        ("team_share_of_owned_ball_pct", "Team share of owned ball (%)")])
    section("Physical KPIs", p.get("physical_kpis", {}), [
        ("distance_m", "Distance (m)"),
        ("distance_per_min_covered_m", "Distance / covered min (m)"),
        ("high_intensity_distance_m", "High-intensity distance (m)"),
        ("sprint_distance_m", "Sprint distance (m)"),
        ("speed_p99_kmh", "Robust speed p99 (km/h)"),
        ("speed_max_sustained_0p5s_kmh", "Sustained speed 0.5 s (km/h)"),
        ("sprints_min_1s", "Sprints >=1 s"),
        ("accel_efforts_ge_2p5", "Accel efforts >=2.5 m/s²"),
        ("decel_efforts_ge_2p5", "Decel efforts >=2.5 m/s²"),
        ("coverage_ratio", "Trajectory coverage")])
    kpis = p.get("physical_kpis", {})
    if isinstance(kpis, Mapping) and kpis.get("speed_band_distance_m"):
        bands = ", ".join(f"{k}: {_fmt(v)} m"
                          for k, v in kpis["speed_band_distance_m"].items())
        lines.append(f"- Speed-band distance: {bands}")
    zones = p.get("zones", {})
    lines.extend(["", "## Zones"])
    if isinstance(zones, Mapping) and zones.get("thirds_pct"):
        lines.append(f"- Thirds DEF/MID/ATT (%): {_fmt(zones['thirds_pct'])}")
        lines.append(f"- Channels (%): {_fmt(zones.get('channels_pct'))}")
        lines.append(f"- Average position (m): {_fmt(zones.get('average_position_m'))}")
    else:
        lines.append("_Unavailable._")

    perf = p.get("performance", {})
    lines.extend(["", "## Player performance (transparent components)"])
    if isinstance(perf, Mapping) and perf.get("available") and not perf.get("hidden_by_quality_gate"):
        inv = _get(perf, "involvement.per_min", {}) or {}
        lines.append(f"- Involvement: **{_fmt(inv.get('involvement'))}/min** "
                     f"(touches proxy {_fmt(inv.get('touches_proxy'))}/min, "
                     f"denominator {_fmt(_get(perf, 'involvement.denominator'))})")
        lines.append(f"- Progressive actions/min: "
                     f"**{_fmt(_get(perf, 'progression.progressive_actions_per_min'))}** · "
                     f"High-speed distance/min: "
                     f"**{_fmt(_get(perf, 'physical.high_speed_distance_per_min_m'))} m** · "
                     f"Repeated-sprint sequences: "
                     f"**{_fmt(_get(perf, 'physical.repeated_sprint.sequences_ge_2'))}**")
        lines.append(f"- Zone profile: {_fmt(_get(perf, 'role_zones.zone_profile'))} "
                     "(descriptive, not a formation position)")
        score = perf.get("performance_score", {})
        lines.append(f"- Performance score: **{_fmt(score.get('total_0_100'))}/100**"
                     f"{' (partial: some components unavailable)' if score.get('partial') else ''} "
                     "-- placeholder references, calibrate per age/position")
        for c in score.get("components", []):
            lines.append(f"  - {c['component']}: {_fmt(c.get('score_0_100'))}/100 "
                         f"(weight {_fmt(c.get('weight'))}, raw {_fmt(c.get('raw'))}, "
                         f"ref {_fmt(c.get('reference'))})")
        for w in perf.get("warnings", []):
            lines.append(f"- ⚠️ {w}")
    else:
        reason = perf.get("reason") if isinstance(perf, Mapping) else None
        lines.append(f"_Unavailable{': ' + reason if reason else ''}._")

    ap = report.get("all_players", {})
    lines.extend(["", "## Teams / pass network (basic)"])
    if isinstance(ap, Mapping) and ap.get("teams"):
        for team in ap["teams"].values():
            lines.append(f"- Team {_fmt(team.get('team'))}: "
                         f"{_fmt(team.get('share_of_owned_ball_pct'))}% of owned ball, "
                         f"{_fmt(team.get('passes_completed'))} passes completed")
        edges = _get(ap, "pass_network.edges", []) or []
        for e in edges[:5]:
            lines.append(f"- Pass link {e['from_track_id']} → {e['to_track_id']}: "
                         f"{e['passes']} ({_fmt(e.get('share_of_team_passes_pct'))}% of team passes)")
    else:
        lines.append("_Unavailable._")

    comp = report.get("comparison")
    if comp:
        lines.extend(["", "## Comparison vs baseline"])
        for r in comp.get("metrics", []):
            if r.get("delta") is not None:
                lines.append(f"- {r['label']}: {_fmt(r['baseline'])} → {_fmt(r['current'])} "
                             f"(Δ {_fmt(r['delta'])}, {_fmt(r['delta_pct'])}%)")
        for w in comp.get("warnings", []):
            lines.append(f"- ⚠️ {w}")

    sugg = _get(report, "identity.track_merge_suggestions", []) or []
    lines.extend(["", "## Identity check",
                  f"- Track-merge suggestions awaiting coach confirmation: {len(sugg)}",
                  "- Event labels are rule-based hypotheses; validate on annotated clips "
                  "before selection decisions."])
    return "\n".join(lines) + "\n"


def summary_html(report: Mapping, *, title: str = "Player performance report") -> str:
    """Minimal print-ready HTML wrapping the Markdown summary (escaped).

    Deliberately dependency-free: the app/browser prints this to PDF.
    It is a summary page, not a designed report template.
    """
    md = summary_markdown(report, title=title)
    body = []
    for line in md.splitlines():
        esc = html.escape(line)
        if line.startswith("# "):
            body.append(f"<h1>{html.escape(line[2:])}</h1>")
        elif line.startswith("## "):
            body.append(f"<h2>{html.escape(line[3:])}</h2>")
        elif line.startswith("- "):
            body.append(f"<p>{esc[2:]}</p>")
        elif line.strip():
            body.append(f"<p>{esc}</p>")
    return ("<!doctype html><html><head><meta charset=\"utf-8\">"
            f"<title>{html.escape(title)}</title>"
            "<style>body{font-family:system-ui,Arial,sans-serif;max-width:800px;"
            "margin:24px auto;line-height:1.45}h1{font-size:22px}h2{font-size:16px;"
            "margin-top:20px}@media print{body{margin:0}}</style></head><body>"
            + "\n".join(body) + "</body></html>\n")
