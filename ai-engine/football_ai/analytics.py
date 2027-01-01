"""Easy, honest team analytics from possession segments (no new model).

Everything here is counting over the existing rule-based possession
segments.  A same-team owner change is called a completed pass, an
opponent change after a flight gap an intercepted pass, an immediate
opponent change a dispossession, and gaining the ball from an opponent a
recovery.  Shots/clearances/tackles/dribbles cannot be separated this way
and are deliberately not invented.  Track IDs are not players: if IDs
fragment, per-ID rows fragment too -- coach-confirmed merges first.
"""
from __future__ import annotations

from collections import Counter, defaultdict
from typing import Hashable, Mapping, Sequence

from .events import PossessionSegment


def _team(team_of: Mapping, owner) -> int:
    # JSON round-trips turn int keys into strings; accept both.
    if owner in team_of:
        return team_of[owner]
    return team_of.get(str(owner), -1)


def all_player_summary(segments: Sequence[PossessionSegment], *, team_of: Mapping,
                       fps: float, visible_frames_by_id: Mapping | None = None,
                       average_positions_m: Mapping | None = None,
                       min_flight_s: float = 0.16) -> dict:
    """Per-track-ID + per-team possession/pass summary and basic pass network.

    Returns JSON-ready dict: ``players`` (sorted by time on ball),
    ``teams``, ``pass_network`` {nodes, edges} where an edge is a same-team
    owner change (count + share of that team's completed passes), and
    ``method``/``warnings`` stating the limits.
    """
    if fps <= 0:
        raise ValueError("fps must be positive")
    visible_frames_by_id = visible_frames_by_id or {}
    average_positions_m = average_positions_m or {}
    min_flight = max(1, round(min_flight_s * fps))

    def blank(owner):
        return {"track_id": str(owner), "team": _team(team_of, owner),
                "visible_s": (round(visible_frames_by_id[owner] / fps, 2)
                              if owner in visible_frames_by_id else None),
                "possessions": 0, "time_on_ball_s": 0.0,
                "passes_completed": 0, "passes_received": 0,
                "intercepted_passes": 0, "dispossessed": 0,
                "balls_lost": 0, "recoveries": 0,
                "average_position_m": average_positions_m.get(
                    owner, average_positions_m.get(str(owner)))}

    players: dict[Hashable, dict] = {}
    def row(owner):
        if owner not in players:
            players[owner] = blank(owner)
        return players[owner]

    for owner in visible_frames_by_id:  # include visible-but-never-owned IDs
        row(owner)
    owned_frames = Counter()
    for seg in segments:
        r = row(seg.owner)
        r["possessions"] += 1
        owned_frames[seg.owner] += seg.frames
    for owner, frames in owned_frames.items():
        players[owner]["time_on_ball_s"] = round(frames / fps, 2)

    edges: Counter = Counter()
    transitions = Counter()
    for p, q in zip(segments, segments[1:]):
        if p.owner == q.owner:
            continue
        gap = q.start_frame - p.end_frame
        same_team = _team(team_of, p.owner) == _team(team_of, q.owner) \
            and _team(team_of, p.owner) != -1
        if same_team:
            transitions["pass_completed"] += 1
            row(p.owner)["passes_completed"] += 1
            row(q.owner)["passes_received"] += 1
            edges[(p.owner, q.owner)] += 1
        elif gap >= min_flight:
            transitions["intercepted_pass"] += 1
            row(p.owner)["intercepted_passes"] += 1
            row(q.owner)["recoveries"] += 1
        else:
            transitions["dispossessed"] += 1
            row(p.owner)["dispossessed"] += 1
            row(q.owner)["recoveries"] += 1
    for r in players.values():
        r["balls_lost"] = r["intercepted_passes"] + r["dispossessed"]
        attempted = r["passes_completed"] + r["intercepted_passes"]
        r["passes_attempted"] = attempted
        r["pass_accuracy_pct"] = (round(100 * r["passes_completed"] / attempted, 1)
                                  if attempted else None)
        # Weighted pass-network involvement (made + received), simple and stated.
        r["pass_involvement"] = r["passes_completed"] + r["passes_received"]

    total_owned = sum(s.frames for s in segments)
    teams: dict[str, dict] = {}
    for team in sorted({r["team"] for r in players.values()}):
        rows = [r for r in players.values() if r["team"] == team]
        team_frames = sum(s.frames for s in segments
                          if _team(team_of, s.owner) == team)
        made = sum(r["passes_completed"] for r in rows)
        intercepted = sum(r["intercepted_passes"] for r in rows)
        teams[str(team)] = {
            "team": team, "track_ids": len(rows),
            "time_on_ball_s": round(team_frames / fps, 2),
            # Denominator is owned-ball time only, NOT match/clip time.
            "share_of_owned_ball_pct": (round(100 * team_frames / total_owned, 1)
                                        if total_owned else None),
            "passes_completed": made, "passes_received": sum(r["passes_received"] for r in rows),
            "intercepted_passes": intercepted,
            "pass_accuracy_pct": (round(100 * made / (made + intercepted), 1)
                                  if made + intercepted else None),
            "balls_lost": sum(r["balls_lost"] for r in rows),
            "recoveries": sum(r["recoveries"] for r in rows),
        }

    team_pass_total = Counter()
    for (a, _b), n in edges.items():
        team_pass_total[_team(team_of, a)] += n
    edge_rows = [{"from_track_id": str(a), "to_track_id": str(b),
                  "team": _team(team_of, a), "passes": n,
                  "share_of_team_passes_pct": round(
                      100 * n / team_pass_total[_team(team_of, a)], 1)
                  if team_pass_total[_team(team_of, a)] else None}
                 for (a, b), n in edges.most_common()]
    nodes = [{"track_id": r["track_id"], "team": r["team"],
              "passes_completed": r["passes_completed"],
              "passes_received": r["passes_received"],
              "pass_involvement": r["pass_involvement"],
              "average_position_m": r["average_position_m"]}
             for r in sorted(players.values(),
                             key=lambda r: -r["pass_involvement"])]

    warnings = []
    if len(players) > 30:
        warnings.append("many track IDs: rows are track fragments, not confirmed "
                        "players; confirm merges before ranking individuals")
    if not segments:
        warnings.append("no possession segments: all-player summary is empty")
    return {
        "available": bool(segments),
        "players": sorted(players.values(),
                          key=lambda r: (-r["time_on_ball_s"], r["track_id"])),
        "teams": teams,
        "pass_network": {"nodes": nodes, "edges": edge_rows},
        "transitions": dict(transitions),
        "owned_ball_time_s": round(total_owned / fps, 2),
        "method": {"same_team_change": "completed pass (rule-based hypothesis)",
                   "opponent_change_after_flight": "intercepted pass",
                   "opponent_change_immediate": "dispossessed",
                   "min_flight_s": min_flight_s,
                   "share_denominator": "owned-ball time only, not clip time"},
        "warnings": warnings,
    }


def team_compactness(positions_by_frame, *, team_of: Mapping) -> dict:
    """Basic team shape from pitch-metre positions per frame.

    positions_by_frame: iterable of [{id, xy_m}] (or {id: xy_m} dicts).
    Reports mean width/length (max-min spread) and centroid per team over
    frames with >=3 located players of that team.  Spread is sensitive to
    one false detection, so it is a demo indicator, not a coaching verdict.
    """
    import numpy as np

    spreads: dict[int, list] = defaultdict(list)
    centroids: dict[int, list] = defaultdict(list)
    for frame in positions_by_frame:
        items = frame.items() if isinstance(frame, Mapping) else \
            ((p["id"], p["xy_m"]) for p in frame)
        by_team: dict[int, list] = defaultdict(list)
        for owner, xy in items:
            team = _team(team_of, owner)
            if team == -1 or xy is None:
                continue
            xy = np.asarray(xy, dtype=float)
            if xy.shape == (2,) and np.isfinite(xy).all():
                by_team[team].append(xy)
        for team, pts in by_team.items():
            if len(pts) >= 3:
                arr = np.asarray(pts)
                spreads[team].append(arr.max(axis=0) - arr.min(axis=0))
                centroids[team].append(arr.mean(axis=0))
    out = {}
    for team in sorted(spreads):
        sp = np.asarray(spreads[team]); ce = np.asarray(centroids[team])
        out[str(team)] = {
            "team": team, "frames_used": len(sp),
            "mean_length_m": round(float(sp[:, 0].mean()), 1),
            "mean_width_m": round(float(sp[:, 1].mean()), 1),
            "mean_centroid_m": [round(float(ce[:, 0].mean()), 1),
                                round(float(ce[:, 1].mean()), 1)],
        }
    return {"available": bool(out), "teams": out,
            "method": "mean max-min spread of located players per frame (>=3/team)",
            "warnings": [] if out else ["not enough located players per frame"]}
