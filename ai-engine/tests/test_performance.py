import sys, unittest
from pathlib import Path
import numpy as np
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "src"))
from football_ai.events import build_possession_segments
from football_ai.kpis import compute_physical_kpis
from football_ai.performance import player_performance, compare_performance
from football_ai.quality import quality_report
from football_ai.report import build_report, summary_markdown

TEAM = {"7": 0, "12": 0, "9": 1}

def scenario():
    # 7 receives, carries forward, passes progressively to 12 in att third,
    # 12 loses to 9 after flight, 9 -> 7 immediate (recovery for 7)
    owners = (["12"]*25 + [None]*5 + ["7"]*50 + [None]*5 + ["12"]*25
              + [None]*10 + ["9"]*25 + ["7"]*25)
    segs = build_possession_segments(owners, fps=25)
    # aligned (start_xy, end_xy) pitch metres, attacking +x
    pos = [((30, 34), (32, 34)),      # 12
           ((40, 34), (58, 30)),      # 7 carry +18 m = progressive carry
           ((75, 28), (76, 28)),      # 12 receives in attacking third
           ((76, 28), (70, 34)),      # 9
           ((55, 34), (57, 34))]      # 7 recovery
    assert len(pos) == len(segs), (len(pos), len(segs))
    return segs, pos

def trajectory_and_kpis():
    fps = 25
    # 60 s: first half jog, second half faster with two sprint bursts close
    t = np.arange(0, 60 * fps) / fps
    v = np.where(t < 30, 3.0, 5.0)
    v[(t >= 40) & (t < 42)] = 8.0
    v[(t >= 50) & (t < 52)] = 8.0   # 8 s gap -> repeated sprint sequence
    x = 5 + np.cumsum(v) / fps
    xy = np.stack([x, np.full(len(t), 34.0)], 1)
    k = compute_physical_kpis(list(range(len(t))), xy, fps=fps, category="U19",
                              pitch_length_m=400.0, return_trajectory=True)
    return k

class TestPerformance(unittest.TestCase):
    def test_involvement_progression_thirds(self):
        segs, pos = scenario()
        perf = player_performance(segs, team_of=TEAM, fps=25, target="7",
                                  visible_s=60, segment_positions=pos)
        self.assertEqual(perf["counts"]["possessions"], 2)
        self.assertEqual(perf["counts"]["touches_proxy"], 2)
        self.assertEqual(perf["counts"]["passes_completed"], 1)
        self.assertEqual(perf["counts"]["passes_received"], 1)
        self.assertEqual(perf["counts"]["recoveries"], 1)
        # involvement = 2 possessions + 1 received + 1 recovery = 4 / 1 min
        self.assertEqual(perf["involvement"]["per_min"]["involvement"], 4.0)
        self.assertEqual(perf["progression"]["progressive_carries"], 1)
        self.assertEqual(perf["progression"]["progressive_passes"], 1)  # 58->75
        self.assertEqual(perf["third_actions"]["by_third"]["middle"]["possessions"], 2)
        self.assertGreater(perf["possession_detail"]["duration_median_s"], 0)
        self.assertTrue(any("short observation" in w for w in perf["warnings"]))

    def test_attack_direction_flip(self):
        segs, pos = scenario()
        perf = player_performance(segs, team_of=TEAM, fps=25, target="7",
                                  visible_s=600, segment_positions=pos,
                                  attack_direction=-1)
        # Same movement is now backwards: no progressive actions
        self.assertEqual(perf["progression"]["progressive_actions"], 0)
        self.assertEqual(perf["third_actions"]["by_third"]["middle"]["possessions"], 2)  # x=40,55 flip to middle

    def test_physical_windows_halves_repeated_sprint(self):
        segs, pos = scenario()
        k = trajectory_and_kpis()
        perf = player_performance(segs, team_of=TEAM, fps=25, target="7",
                                  visible_s=60, segment_positions=pos,
                                  trajectory=k["trajectory"], physical_kpis=k,
                                  window_s=20)
        self.assertGreater(perf["physical"]["high_speed_distance_m"], 0)
        self.assertIsNotNone(perf["physical"]["high_speed_distance_per_min_m"])
        self.assertGreaterEqual(
            perf["physical"]["repeated_sprint"]["sequences_ge_2"], 1)
        self.assertEqual(len(perf["work_rate_windows"]["windows"]), 3)
        self.assertTrue(perf["clip_halves"]["available"])
        self.assertGreater(perf["clip_halves"]["work_rate_change_pct"], 0)
        self.assertTrue(perf["role_zones"]["available"])
        self.assertIn("zone_profile", perf["role_zones"])

    def test_score_transparent_and_partial(self):
        segs, pos = scenario()
        perf = player_performance(segs, team_of=TEAM, fps=25, target="7",
                                  visible_s=600, segment_positions=pos)
        score = perf["performance_score"]
        self.assertTrue(score["available"])
        self.assertTrue(score["partial"])  # no physical/availability inputs
        for c in score["components"]:
            self.assertIn("formula", c); self.assertIn("reference", c)
            self.assertIn("weight", c)
        used = [c for c in score["components"] if c["available"]]
        expect = round(100 * sum(c["points"] for c in used)
                       / sum(c["weight"] for c in used), 1)
        self.assertEqual(score["total_0_100"], expect)

    def test_quality_gate_hides_score_and_report_section(self):
        segs, pos = scenario()
        q = quality_report(n_frames=500, ball_detected_frames=223,  # clip 4: 44.6%
                           homography_frames=500, distinct_track_ids=39,
                           target_visible_frames=500, fps=25)
        self.assertFalse(q["display"]["performance"])
        perf = player_performance(segs, team_of=TEAM, fps=25, target="7",
                                  visible_s=20, segment_positions=pos, quality=q)
        self.assertFalse(perf["performance_score"]["available"])
        self.assertIsNone(perf["performance_score"]["total_0_100"])
        report = build_report(config={}, quality=q,
                              player={"track_ids": [7], "team": 0,
                                      "performance": perf})
        self.assertTrue(report["player"]["performance"]["hidden_by_quality_gate"])
        self.assertIn("player.performance", report["gated_sections"])
        self.assertIn("Player performance", summary_markdown(report))

    def test_baseline_comparison(self):
        segs, pos = scenario()
        base = player_performance(segs, team_of=TEAM, fps=25, target="7",
                                  visible_s=120, segment_positions=pos)
        cur = player_performance(segs, team_of=TEAM, fps=25, target="7",
                                 visible_s=60, segment_positions=pos,
                                 baseline=base)
        comp = cur["comparison_vs_baseline"]
        row = next(r for r in comp["metrics"]
                   if r["metric"].endswith("per_min.involvement"))
        self.assertEqual(row["delta"], 2.0)  # 4/min vs 2/min
        self.assertTrue(compare_performance(cur, {"player": {"performance": base}})["available"])

    def test_no_positions_no_invention(self):
        segs, _ = scenario()
        perf = player_performance(segs, team_of=TEAM, fps=25, target="7",
                                  visible_s=600)
        self.assertFalse(perf["progression"]["available"])
        self.assertIsNone(perf["progression"]["progressive_passes"])
        prog = next(c for c in perf["performance_score"]["components"]
                    if c["component"] == "progression")
        self.assertFalse(prog["available"])

if __name__ == "__main__":
    unittest.main()
