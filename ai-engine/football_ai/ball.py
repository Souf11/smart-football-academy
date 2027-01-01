from __future__ import annotations
import numpy as np

def clean_ball_track(candidates, *, fps, max_gap_s=0.5, max_jump_px_per_frame=120.0):
    """candidates: per-frame list of (x,y,conf,w,h) or None.
    Picks by confidence with a motion gate, then interpolates short gaps only.
    Returns (xy array with NaN, detected_mask)."""
    n=len(candidates); xy=np.full((n,2),np.nan); last=None; last_f=-10**9
    for f,cands in enumerate(candidates):
        if not cands: continue
        ranked=sorted(cands,key=lambda c:c[2],reverse=True)
        chosen=None
        for c in ranked:
            if last is None or np.hypot(c[0]-last[0],c[1]-last[1])<=max_jump_px_per_frame*max(1,f-last_f):
                chosen=c; break
        if chosen is None: continue
        xy[f]=chosen[:2]; last=chosen[:2]; last_f=f
    detected=~np.isnan(xy[:,0])
    # interpolate gaps <= max_gap_s, never extrapolate ends
    idx=np.where(detected)[0]; max_gap=max(1,round(max_gap_s*fps))
    for a,b in zip(idx,idx[1:]):
        if 1<b-a<=max_gap+1:
            for f in range(a+1,b): xy[f]=xy[a]+(xy[b]-xy[a])*(f-a)/(b-a)
    return xy,detected
