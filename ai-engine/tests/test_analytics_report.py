import sys, unittest
from pathlib import Path
import numpy as np
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "src"))
from football_ai.events import build_possession_segments
from football_ai.analytics import all_player_summary, team_compactness
from football_ai.quality import quality_report
from football_ai.owner import assign_owners_pitch, assign_owners_pitch_detailed
from football_ai.stitching import suggest_track_merges, apply_confirmed_merges
from football_ai.kpis import compute_physical_kpis
from football_ai.report import build_report, compare_reports, summary_markdown, summary_html

TEAM = {"7": 0, "12": 0, "9": 1}

def segments():
    # 7 -> 12 same team (pass), 12 -> 9 opponent after flight (intercepted),
    # 9 -> 7 immediate opponent change (dispossessed by 9, recovery for 7)
    owners = ["7"]*25 + [None]*5 + ["12"]*25 + [None]*10 + ["9"]*25 + ["7"]*25
    return build_possession_segments(owners, fps=25)

class TestAllPlayers(unittest.TestCase):
    def test_summary_and_pass_network(self):
        ap = all_player_summary(segments(), team_of=TEAM, fps=25,
                                visible_frames_by_id={"7": 100, "12": 80, "9": 90, "99": 50})
        rows = {r["track_id"]: r for r in ap["players"]}
        self.assertEqual(rows["7"]["passes_completed"], 1)
        self.assertEqual(rows["12"]["passes_received"], 1)
        self.assertEqual(rows["12"]["intercepted_passes"], 1)
        self.assertEqual(rows["9"]["recoveries"], 1)
        self.assertEqual(rows["7"]["recoveries"], 1)
        self.assertIn("99", rows)  # visible, never owned
        self.assertEqual(ap["pass_network"]["edges"][0]["from_track_id"], "7")
        self.assertEqual(ap["pass_network"]["edges"][0]["share_of_team_passes_pct"], 100.0)
        self.assertAlmostEqual(
            sum(t["share_of_owned_ball_pct"] for t in ap["teams"].values()), 100.0, places=0)
    def test_compactness(self):
        frames = [[{"id": "7", "xy_m": [40, 20]}, {"id": "12", "xy_m": [60, 40]},
                   {"id": "13", "xy_m": [50, 34]}, {"id": "9", "xy_m": [80, 34]}]]
        c = team_compactness(frames, team_of={**TEAM, "13": 0})
        self.assertTrue(c["available"])
        self.assertEqual(c["teams"]["0"]["mean_length_m"], 20.0)

class TestQualityOwnerStitch(unittest.TestCase):
    def test_quality_gates_extended(self):
        q = quality_report(n_frames=500, ball_detected_frames=223,
                           homography_frames=500, distinct_track_ids=39,
                           target_visible_frames=500, fps=25)
        self.assertFalse(q["display"]["events"])       # clip-4-like ball 44.6%
        self.assertFalse(q["display"]["pass_network"])
        self.assertTrue(q["display"]["physical_kpis"])
        self.assertEqual(q["level"], "caution")
        self.assertIn("events", q["display_reasons"])
    def test_owner_pitch_metres_and_ambiguity(self):
        players = [[{"id": 7, "team": 0, "xy_m": [50, 34]},
                    {"id": 12, "team": 0, "xy_m": [50.2, 34]},
                    {"id": 1, "team": -1, "xy_m": [50.05, 34]}],
                   [{"id": 7, "team": 0, "xy_m": [10, 10]}]]
        ball = np.array([[50.1, 34.0], [50.0, 34.0]])
        owners, detail = assign_owners_pitch_detailed(players, ball, referee_ids=(1,))
        self.assertEqual(owners[0], 7)
        self.assertTrue(detail[0]["ambiguous"])  # 12 almost as close; referee ignored
        self.assertIsNone(owners[1])             # >1.8 m away
        self.assertEqual(assign_owners_pitch(players, ball, referee_ids=(1,)), owners)
    def test_merge_suggestion_and_confirmed_apply(self):
        tracks = [{"id": 7, "team": 0, "start_s": 0, "end_s": 10, "end_xy_m": [50, 34]},
                  {"id": 31, "team": 0, "start_s": 11, "end_s": 20, "start_xy_m": [52, 35]}]
        sugg = suggest_track_merges(tracks)
        self.assertEqual(sugg[0]["status"], "pending_coach_confirmation")
        mapping = apply_confirmed_merges([7, 31, 12], [(7, 31)])
        self.assertEqual(mapping[31], 7); self.assertEqual(mapping[12], 12)
        with self.assertRaises(ValueError):
            apply_confirmed_merges([7], [(7, 7)])

class TestKpiBandsAccel(unittest.TestCase):
    def test_speed_bands_and_accel_decel(self):
        fps = 25
        # accelerate 0->8 m/s over 2 s, cruise 2 s, decelerate to 0 over 2 s
        t = np.arange(0, 6 * fps) / fps
        v = np.piecewise(t, [t < 2, (t >= 2) & (t < 4), t >= 4],
                         [lambda x: 4 * x, 8.0, lambda x: 8 - 4 * (x - 4)])
        x = np.cumsum(v) / fps
        k = compute_physical_kpis(list(range(len(t))), np.stack([10 + x, np.full(len(t), 34.0)], 1),
                                  fps=fps, category="U19")
        self.assertTrue(k["available"])
        self.assertAlmostEqual(sum(k["speed_band_time_pct"].values()), 100.0, delta=1.0)
        self.assertGreater(k["speed_band_distance_m"][">=sprint"], 0)
        self.assertGreaterEqual(k["accel_efforts_ge_2p5"], 1)
        self.assertGreaterEqual(k["decel_efforts_ge_2p5"], 1)

class TestReport(unittest.TestCase):
    def _report(self, ball=450, passes=2, distance=140.0):
        q = quality_report(n_frames=500, ball_detected_frames=ball,
                           homography_frames=500, distinct_track_ids=28,
                           target_visible_frames=450, fps=25)
        return build_report(
            config={"category": "U19", "camera_mode": "mobile", "tracker": "botsort.yaml",
                    "pitch_length_m": 105.0, "pitch_width_m": 68.0},
            quality=q,
            player={"track_ids": [7], "team": 0,
                    "stats": {"time_on_ball_s": 6.4, "passes_completed": passes,
                              "pass_accuracy_pct": 66.7, "balls_lost": 1, "recoveries": 1},
                    "physical_kpis": {"available": True, "distance_m": distance,
                                      "distance_per_min_covered_m": 420.0,
                                      "high_intensity_distance_m": 31.0,
                                      "speed_p99_kmh": 24.1, "sprints_min_1s": 2,
                                      "accel_efforts_ge_2p5": 3, "decel_efforts_ge_2p5": 2,
                                      "speed_band_distance_m": {"<2": 50.0, ">=sprint": 18.0}},
                    "zones": {"thirds_pct": {"defensive": 18, "middle": 47, "attacking": 35},
                              "channels_pct": {"y_low": 55, "centre": 32, "y_high": 13},
                              "average_position_m": [58.2, 24.6]}},
            all_players=all_player_summary(segments(), team_of=TEAM, fps=25))
    def test_gates_hide_sections(self):
        r = self._report(ball=223)  # 44.6% like clip 4
        self.assertTrue(r["player"]["stats"]["hidden_by_quality_gate"])
        self.assertTrue(r["all_players"]["pass_network"]["hidden_by_quality_gate"])
        self.assertIn("player.stats", r["gated_sections"])
        md = summary_markdown(r)
        self.assertIn("Hidden by quality gates", md)
    def test_comparison_and_summary(self):
        cur, base = self._report(passes=4, distance=160.0), self._report(passes=2, distance=140.0)
        comp = compare_reports(cur, base)
        row = next(r for r in comp["metrics"] if r["metric"].endswith("passes_completed"))
        self.assertEqual(row["delta"], 2); self.assertEqual(row["delta_pct"], 100.0)
        md = summary_markdown({**cur, "comparison": comp})
        self.assertIn("Pass link 7", md); self.assertIn("Comparison vs baseline", md)
        self.assertIn("<h1>", summary_html(cur))

if __name__ == "__main__":
    unittest.main()
