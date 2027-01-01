import sys, unittest
from pathlib import Path
import numpy as np
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "src"))
from football_ai.kpis import clean_trajectory, compute_physical_kpis
from football_ai.heatmap import occupancy_grid, sample_weights, zone_occupancy

RNG = np.random.default_rng(7)

class TestSpeed(unittest.TestCase):
    def test_stationary_jitter_is_not_speed(self):
        # +/-0.15 m homography jitter, 20 s: old per-frame maths invented
        # >100 m and several m/s; chord distance + centred speed must not.
        for fps in (25, 50):
            n = 20 * fps
            xy = np.tile([50.0, 34.0], (n, 1)) + RNG.normal(0, 0.15, (n, 2))
            k = compute_physical_kpis(np.arange(n), xy, fps=fps)
            self.assertLess(k["distance_m"], 15, (fps, k))
            self.assertLess(k["speed_p99_kmh"], 5.0, (fps, k))
            self.assertEqual(k["sprints_min_1s"], 0)

    def test_constant_run_speed_fps_independent(self):
        for fps in (25, 30, 50):
            n = 10 * fps
            t = np.arange(n) / fps
            xy = np.stack([10 + 7 * t, np.full(n, 34.0)], axis=1)
            xy = xy + RNG.normal(0, 0.10, xy.shape)
            k = compute_physical_kpis(np.arange(n), xy, fps=fps)
            self.assertAlmostEqual(k["distance_m"], 70, delta=4)
            self.assertAlmostEqual(k["speed_p99_kmh"], 25.2, delta=3.0)
            self.assertGreaterEqual(k["sprints_min_1s"], 1)

    def test_timestamps_override_wrong_container_fps(self):
        # Container claims 25 fps but frames are really 0.1 s apart (VFR):
        # 5 m/s for 10 s. Using timestamps must recover 5 m/s, not 12.5.
        n = 101
        times = np.arange(n) * 0.1
        xy = np.stack([10 + 5 * times, np.full(n, 34.0)], axis=1)
        k = compute_physical_kpis(np.arange(n), xy, fps=25, times_s=times)
        self.assertAlmostEqual(k["speed_p99_kmh"], 18.0, delta=1.5)
        self.assertAlmostEqual(k["distance_m"], 50, delta=3)

    def test_spike_removed_before_smoothing(self):
        fps, n = 25, 250
        t = np.arange(n) / fps
        xy = np.stack([20 + 3 * t, np.full(n, 34.0)], axis=1)
        xy[125] += [8.0, 6.0]  # one-frame teleport
        k = compute_physical_kpis(np.arange(n), xy, fps=fps)
        self.assertEqual(k["diagnostics"]["spikes_removed"], 1)
        self.assertLess(k["max_speed_kmh_raw_diagnostic"], 20)
        self.assertAlmostEqual(k["distance_m"], 30, delta=3)

    def test_gap_and_teleport_not_counted_as_distance(self):
        fps = 25
        frames = list(range(125)) + list(range(250, 375))  # 5 s unseen gap
        xy = [[20 + 0.12 * i, 34] for i in range(125)] + \
             [[70 + 0.12 * i, 34] for i in range(125)]  # reappears 35 m away
        k = compute_physical_kpis(frames, xy, fps=fps)
        self.assertLess(k["distance_m"], 35)  # ~30 m seen, jump excluded
        self.assertLess(k["coverage_ratio"], 0.75)
        self.assertTrue(k["warnings"])

    def test_sprint_hysteresis_one_effort(self):
        # Speed crosses 7.0, dips to 6.7 (above exit 6.5), crosses again:
        # one effort, not two. Build via piecewise-constant velocity.
        fps = 25
        v = np.concatenate([np.full(25, 3.0), np.full(50, 7.4),
                            np.full(25, 6.7), np.full(50, 7.4),
                            np.full(50, 3.0)])
        x = 5 + np.cumsum(v) / fps
        xy = np.stack([x, np.full(len(v), 34.0)], axis=1)
        k = compute_physical_kpis(np.arange(len(v)), xy, fps=fps, category="U19")
        self.assertEqual(k["sprints_min_1s"], 1, k["sprint_efforts"])

    def test_implausible_fps_and_pitch_rejected(self):
        with self.assertRaises(ValueError):
            clean_trajectory([0, 1], [[0, 0], [1, 0]], fps=0)
        with self.assertRaises(ValueError):
            clean_trajectory([0, 1], [[0, 0], [1, 0]], fps=25, pitch_length_m=0)

    def test_homography_uncertainty_reported(self):
        n = 250
        xy = np.stack([10 + 0.2 * np.arange(n), np.full(n, 34.0)], axis=1)
        k = compute_physical_kpis(np.arange(n), xy, fps=25, homography_rmse_m=0.3)
        self.assertGreater(k["speed_uncertainty_kmh_approx"], 0)

class TestHeatmap(unittest.TestCase):
    def test_occupancy_sums_to_100_and_zones(self):
        xy = np.array([[10, 34]] * 50 + [[90, 10]] * 50, dtype=float)
        w = np.ones(100)
        occ = occupancy_grid(xy, w)
        self.assertAlmostEqual(occ["raw_grid_pct"].sum(), 100.0, places=6)
        self.assertAlmostEqual(occ["grid_pct"].sum(), 100.0, places=6)
        z = zone_occupancy(xy, w)
        self.assertEqual(z["thirds_pct"]["defensive"], 50.0)
        self.assertEqual(z["thirds_pct"]["attacking"], 50.0)
        self.assertEqual(z["average_position_m"], [50.0, 22.0])

    def test_weights_exclude_interpolated_and_gaps(self):
        t = np.arange(10) / 25
        observed = np.ones(10, bool); observed[5] = False
        segment = np.zeros(10, int); segment[8:] = 1
        w = sample_weights(t, observed, segment)
        self.assertEqual(w[5], 0.0)
        self.assertLessEqual(w.max(), 0.5)

    def test_time_weighting_not_frame_counting(self):
        # Same place, but second cluster represents 10x the time.
        xy = np.array([[20, 34], [80, 34]], dtype=float)
        z = zone_occupancy(xy, np.array([1.0, 10.0]))
        self.assertGreater(z["thirds_pct"]["attacking"], 90)

if __name__ == "__main__":
    unittest.main()
