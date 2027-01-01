import sys, unittest
from pathlib import Path
import numpy as np
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "src"))
from football_ai.events import build_possession_segments, classify_events, summarise_target
from football_ai.kpis import compute_physical_kpis
from football_ai.homography import estimate_homography, homography_gate, transform_points
from football_ai.ball import clean_ball_track
from football_ai.quality import quality_report
from football_ai.stitching import suggest_track_merges

class TestEvents(unittest.TestCase):
    def test_long_gap_same_owner_not_merged(self):
        owners=["T"]*10+[None]*50+["T"]*10
        segs=build_possession_segments(owners,fps=25)
        self.assertEqual(len(segs),2)  # notebook merged these into 1
    def test_short_gap_merged_and_pass(self):
        owners=["T"]*10+[None]*5+["A"]*10
        segs=build_possession_segments(owners,fps=25)
        ev=classify_events(segs,target="T",team_of={"T":0,"A":0},fps=25)
        self.assertEqual(ev[0]["type"],"pass_completed")
    def test_intercepted_vs_dispossessed(self):
        owners=["T"]*10+[None]*10+["B"]*10
        segs=build_possession_segments(owners,fps=25)
        ev=classify_events(segs,target="T",team_of={"T":0,"B":1},fps=25)
        self.assertEqual(ev[0]["type"],"intercepted_pass")
        owners2=["T"]*10+["B"]*10
        segs2=build_possession_segments(owners2,fps=25)
        ev2=classify_events(segs2,target="T",team_of={"T":0,"B":1},fps=25)
        self.assertEqual(ev2[0]["type"],"dispossessed")
    def test_stats_denominator_named(self):
        owners=["T"]*25+["A"]*25
        segs=build_possession_segments(owners,fps=25)
        ev=classify_events(segs,target="T",team_of={"T":0,"A":0},fps=25)
        s=summarise_target(segs,ev,target="T",team_of={"T":0,"A":0},fps=25)
        self.assertEqual(s["team_share_of_owned_ball_pct"],100.0)

class TestKpis(unittest.TestCase):
    def test_distance_and_gap_split(self):
        frames=list(range(0,51))+list(range(200,251))
        xy=[[f*0.2,0] for f in range(51)]+[[50+(f-200)*0.2,0] for f in range(200,251)]
        k=compute_physical_kpis(frames,xy,fps=25,category="U19")
        self.assertTrue(k["available"]); self.assertGreater(k["distance_m"],15)
        self.assertLess(k["distance_m"],25)  # gap jump not counted

class TestHomography(unittest.TestCase):
    def test_recovers_transform(self):
        src=np.array([[0,0],[1000,0],[1000,600],[0,600],[500,300]],float)
        dst=src*np.array([105/1000,68/600])
        H,diag=estimate_homography(src,dst)
        self.assertLess(diag["reprojection_rmse_m"],0.01)
        self.assertAlmostEqual(transform_points([[500,300]],H)[0,0],52.5,places=3)

class TestBallQualityStitch(unittest.TestCase):
    def test_ball_motion_gate_and_interp(self):
        cands=[[(0,0,.9,10,10)],None,[(20,0,.9,10,10)],[(5000,0,.99,10,10)]]
        xy,det=clean_ball_track(cands,fps=25)
        self.assertFalse(np.isnan(xy[1,0])); self.assertTrue(np.isnan(xy[3,0]))
    def test_quality_gates(self):
        q=quality_report(n_frames=100,ball_detected_frames=40,homography_frames=50,
                         distinct_track_ids=60,target_visible_frames=90,fps=25)
        self.assertFalse(q["display"]["events"]); self.assertTrue(q["warnings"])
    def test_stitch_suggestion(self):
        tracks=[{"id":7,"team":0,"start_s":0,"end_s":10,"end_xy_m":[50,34]},
                {"id":31,"team":0,"start_s":11,"end_s":20,"start_xy_m":[52,35]}]
        self.assertEqual(suggest_track_merges(tracks)[0]["to_id"],31)

if __name__=="__main__": unittest.main()
