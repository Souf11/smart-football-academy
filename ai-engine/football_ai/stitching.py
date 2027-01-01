from __future__ import annotations
import numpy as np

def suggest_track_merges(tracks, *, max_gap_s=3.0, max_distance_m=8.0, min_appearance_cos=0.75):
    """Suggest (never auto-apply) merges for fragmented track IDs.
    tracks: [{id,team,start_s,end_s,end_xy_m,start_xy_m,appearance(optional)}]
    A coach/analyst confirms merges in the app; wrong auto-merges corrupt stats."""
    out=[]
    for a in tracks:
        for b in tracks:
            if a["id"]==b["id"] or b["start_s"]<=a["end_s"]: continue
            gap=b["start_s"]-a["end_s"]
            if gap>max_gap_s or a.get("team")!=b.get("team"): continue
            dist=float(np.linalg.norm(np.asarray(b["start_xy_m"])-np.asarray(a["end_xy_m"])))
            if dist>max_distance_m: continue
            cos=None
            if a.get("appearance") is not None and b.get("appearance") is not None:
                va,vb=np.asarray(a["appearance"],float),np.asarray(b["appearance"],float)
                cos=float(va@vb/(np.linalg.norm(va)*np.linalg.norm(vb)+1e-9))
                if cos<min_appearance_cos: continue
            score=round(1-(gap/max_gap_s)*0.4-(dist/max_distance_m)*0.4+(0.2 if cos else 0),3)
            out.append({"from_id":a["id"],"to_id":b["id"],"gap_s":round(gap,2),"distance_m":round(dist,2),
                        "appearance_cos":None if cos is None else round(cos,3),"score":score,
                        "action":"ask_coach_to_confirm","status":"pending_coach_confirmation",
                        "reason":"same team, short time gap, close pitch position"
                                 + (", similar appearance" if cos is not None else "")})
    return sorted(out,key=lambda x:-x["score"])


def apply_confirmed_merges(track_ids, confirmed_pairs):
    """Apply ONLY coach-confirmed (from_id, to_id) merges.

    Returns {original_id: canonical_id}.  Chains resolve to the earliest
    id; cycles and self-merges raise ValueError instead of corrupting
    stats.  Suggestions from suggest_track_merges must never be passed
    here without a human confirming each pair.
    """
    parent = {t: t for t in track_ids}
    def find(x):
        seen = []
        while parent.get(x, x) != x:
            if x in seen:
                raise ValueError(f"merge cycle involving {x!r}")
            seen.append(x); x = parent[x]
        return x
    for a, b in confirmed_pairs:
        if a == b:
            raise ValueError("cannot merge a track with itself")
        for x in (a, b):
            parent.setdefault(x, x)
        ra, rb = find(a), find(b)
        if ra == rb:
            continue
        # Canonical = the earlier/from side root, deterministically.
        parent[rb] = ra
        if find(a) == find(b) and a != b and parent.get(ra) == rb:
            raise ValueError("merge cycle")
    # Cycle check over the whole map.
    return {t: find(t) for t in parent}
