from __future__ import annotations
import numpy as np

def _normalise(pts):
    c=pts.mean(0); d=np.sqrt(((pts-c)**2).sum(1)).mean() or 1.0; s=np.sqrt(2)/d
    T=np.array([[s,0,-s*c[0]],[0,s,-s*c[1]],[0,0,1]],float)
    return (pts-c)*s,T

def estimate_homography(src_px, dst_m):
    """DLT homography (no OpenCV needed). Returns (H, diagnostics)."""
    src=np.asarray(src_px,float); dst=np.asarray(dst_m,float)
    if len(src)<4 or src.shape!=dst.shape: raise ValueError("need >=4 matching points")
    sn,Ts=_normalise(src); dn,Td=_normalise(dst); A=[]
    for (x,y),(u,v) in zip(sn,dn):
        A.append([-x,-y,-1,0,0,0,u*x,u*y,u]); A.append([0,0,0,-x,-y,-1,v*x,v*y,v])
    _,S,Vt=np.linalg.svd(np.asarray(A)); Hn=Vt[-1].reshape(3,3)
    H=np.linalg.inv(Td)@Hn@Ts; H=H/H[2,2]
    proj=transform_points(src,H); err=np.hypot(*(proj-dst).T)
    return H,{"n_points":len(src),"reprojection_rmse_m":round(float(np.sqrt((err**2).mean())),3),
              "reprojection_max_m":round(float(err.max()),3),"condition":float(np.linalg.cond(H))}

def transform_points(pts,H):
    pts=np.asarray(pts,float); ph=np.c_[pts,np.ones(len(pts))]@np.asarray(H,float).T
    return ph[:,:2]/ph[:,2:3]

def homography_gate(diag, *, max_rmse_m=1.5, min_points=6) -> dict:
    ok=diag["n_points"]>=min_points and diag["reprojection_rmse_m"]<=max_rmse_m
    return {"usable_for_kpis":bool(ok),"reason":"ok" if ok else "too few points or reprojection error too high; show heatmap only, hide physical KPIs"}
