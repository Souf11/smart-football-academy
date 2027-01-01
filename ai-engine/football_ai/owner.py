from __future__ import annotations
import numpy as np

def assign_owners_pitch(players_by_frame, ball_xy_m, *, max_owner_distance_m=1.8, referee_ids=()):
    """Preferred owner assignment in pitch metres (perspective-correct),
    unlike the notebook pixel-distance x player-height rule.
    players_by_frame: list of [{id,team,xy_m}]; ball_xy_m: (n,2) with NaN."""
    owners=[]; refs=set(referee_ids)
    for f,players in enumerate(players_by_frame):
        if f>=len(ball_xy_m) or np.isnan(ball_xy_m[f,0]): owners.append(None); continue
        best,bd=None,1e18
        for p in players:
            if p["id"] in refs: continue
            d=float(np.linalg.norm(np.asarray(p["xy_m"])-np.asarray(ball_xy_m[f])))
            if d<bd: best,bd=p["id"],d
        owners.append(best if bd<=max_owner_distance_m else None)
    return owners


def assign_owners_pitch_detailed(players_by_frame, ball_xy_m, *,
                                 max_owner_distance_m=1.8, referee_ids=(),
                                 min_margin_m=0.3):
    """Pitch-metre owners + per-frame diagnostics for quality display.

    Each frame: {owner, distance_m, second_distance_m, margin_m, ambiguous}.
    ``ambiguous`` = another player almost as close (margin < min_margin_m):
    the app/report can flag those possessions instead of trusting them.
    Owner rule is identical to assign_owners_pitch.
    """
    owners, detail = [], []
    refs = set(referee_ids)
    for f, players in enumerate(players_by_frame):
        if f >= len(ball_xy_m) or np.isnan(ball_xy_m[f, 0]):
            owners.append(None)
            detail.append({"owner": None, "distance_m": None,
                           "second_distance_m": None, "margin_m": None,
                           "ambiguous": False, "reason": "ball_unknown"})
            continue
        dists = sorted(
            (float(np.linalg.norm(np.asarray(p["xy_m"], float)
                                  - np.asarray(ball_xy_m[f], float))), p["id"])
            for p in players if p["id"] not in refs)
        if not dists:
            owners.append(None)
            detail.append({"owner": None, "distance_m": None,
                           "second_distance_m": None, "margin_m": None,
                           "ambiguous": False, "reason": "no_players"})
            continue
        best_d, best = dists[0]
        second_d = dists[1][0] if len(dists) > 1 else None
        margin = None if second_d is None else round(second_d - best_d, 3)
        owner = best if best_d <= max_owner_distance_m else None
        owners.append(owner)
        detail.append({"owner": owner, "distance_m": round(best_d, 3),
                       "second_distance_m": None if second_d is None else round(second_d, 3),
                       "margin_m": margin,
                       "ambiguous": bool(owner is not None and margin is not None
                                         and margin < min_margin_m),
                       "reason": "ok" if owner is not None else "too_far"})
    return owners, detail
