from __future__ import annotations
from dataclasses import dataclass, asdict
from collections import Counter
from typing import Hashable, Iterable, Mapping, Sequence

@dataclass
class PossessionSegment:
    owner: Hashable
    start_frame: int
    end_frame: int  # inclusive
    @property
    def frames(self) -> int: return self.end_frame-self.start_frame+1
    def to_dict(self): return {**asdict(self), "owner": str(self.owner)}

def build_possession_segments(owner_raw: Sequence[Hashable|None], *, fps: float,
                              min_possession_s: float=0.12, max_merge_gap_s: float=0.5) -> list[PossessionSegment]:
    """Collapse per-frame owners into segments.

    Improvement over the notebook: same-owner runs are merged ONLY across a
    short loose-ball gap. The notebook merged across any gap, which can erase
    a loss + recovery when the same player regains the ball much later.
    Thresholds are in seconds (fps-independent), not frames.
    """
    if fps <= 0: raise ValueError("fps must be positive")
    min_frames=max(1, round(min_possession_s*fps)); max_gap=max(0, round(max_merge_gap_s*fps))
    runs=[]
    for f,o in enumerate(owner_raw):
        if runs and runs[-1][0]==o and runs[-1][2]==f-1: runs[-1][2]=f
        else: runs.append([o,f,f])
    runs=[r for r in runs if r[0] is not None and r[2]-r[1]+1>=min_frames]
    segs=[]
    for o,s,e in runs:
        if segs and segs[-1].owner==o and s-segs[-1].end_frame-1<=max_gap:
            segs[-1].end_frame=e
        else: segs.append(PossessionSegment(o,s,e))
    return segs

def classify_events(segments: Sequence[PossessionSegment], *, target: Hashable,
                    team_of: Mapping[Hashable,int], fps: float, min_flight_s: float=0.16) -> list[dict]:
    """Rule-based events. Labels are hypotheses, not ground truth.

    A same-team transition is a completed pass; opponent after a flight gap is
    labelled intercepted_pass, opponent immediately is dispossessed. Shots,
    clearances, tackles, dribbles and out-of-bounds cannot be distinguished by
    possession changes alone and are deliberately not invented here.
    """
    events=[]; team_t=team_of.get(target,-1); min_flight=max(1,round(min_flight_s*fps))
    for p,q in zip(segments,segments[1:]):
        gap=q.start_frame-p.end_frame
        if p.owner==target and q.owner!=target:
            if team_of.get(q.owner,-1)==team_t:
                typ,label="pass_completed","Passe réussie"
            elif gap>=min_flight:
                typ,label="intercepted_pass","Passe interceptée"
            else:
                typ,label="dispossessed","Dépossédé"
            events.append({"frame":p.end_frame,"time_s":round(p.end_frame/fps,3),"type":typ,"label_fr":label,"from_owner":str(p.owner),"to_owner":str(q.owner),"gap_frames":gap})
        elif q.owner==target and p.owner!=target:
            if team_of.get(p.owner,-1)==team_t: typ,label="pass_received","Passe reçue"
            else: typ,label="recovery","Récupération"
            events.append({"frame":q.start_frame,"time_s":round(q.start_frame/fps,3),"type":typ,"label_fr":label,"from_owner":str(p.owner),"to_owner":str(q.owner),"gap_frames":gap})
    return events

def summarise_target(segments, events, *, target, team_of, fps, visible_frames=None) -> dict:
    cnt=Counter(e["type"] for e in events)
    passes_ok=cnt["pass_completed"]; attempted=passes_ok+cnt["intercepted_pass"]
    owned=sum(s.frames for s in segments if s.owner==target)
    team_t=team_of.get(target,-1)
    team_owned=sum(s.frames for s in segments if team_of.get(s.owner,-1)==team_t)
    all_owned=sum(s.frames for s in segments)
    return {
        "visible_s": None if visible_frames is None else round(visible_frames/fps,2),
        "possessions": sum(s.owner==target for s in segments),
        "time_on_ball_s": round(owned/fps,2),
        "passes_attempted": attempted, "passes_completed": passes_ok,
        "pass_accuracy_pct": None if not attempted else round(100*passes_ok/attempted,1),
        "balls_lost": cnt["intercepted_pass"]+cnt["dispossessed"],
        "intercepted_passes": cnt["intercepted_pass"], "dispossessed": cnt["dispossessed"],
        "recoveries": cnt["recovery"], "passes_received": cnt["pass_received"],
        # Denominator is owned-ball time only, NOT match time. Name says so.
        "team_share_of_owned_ball_pct": None if not all_owned else round(100*team_owned/all_owned,1),
    }
