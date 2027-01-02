import unittest
from perf_compare import require_disposable, parse_start_ms, parse_pss_kib, parse_gfx, parse_cpu_ticks, medians, case_order, verify_preferences


class FakeAdb:
    def __init__(self, serial="emulator-5554", emulator=True, installed=False):
        self.serial, self.emulator, self.installed = serial, emulator, installed
        self.calls = []

    def shell(self, *args, **kwargs):
        self.calls.append(args)
        replies = {
            ("getprop", "ro.kernel.qemu"): "1" if self.emulator else "0",
            ("getprop", "ro.hardware"): "ranchu",
            ("getprop", "ro.build.version.sdk"): "28",
            ("getprop", "sys.boot_completed"): "1",
            ("pm", "list", "features"): "feature:android.software.leanback",
            ("pm", "path", "com.liquidglasstv.launcher"): "package:test.apk" if self.installed else "",
        }
        return replies[args]


class PerfCompareTest(unittest.TestCase):
    def test_refuses_unconfirmed_and_physical_serial_before_any_adb(self):
        for serial, confirmed in [("emulator-5554", False), ("192.168.1.1:5555", True)]:
            adb = FakeAdb(serial)
            with self.assertRaises(RuntimeError):
                require_disposable(adb, confirmed)
            self.assertEqual(adb.calls, [])

    def test_refuses_non_emulator_or_existing_launcher(self):
        for adb in [FakeAdb(emulator=False), FakeAdb(installed=True)]:
            with self.assertRaises(RuntimeError):
                require_disposable(adb, True)

    def test_accepts_fresh_api28_emulator(self):
        require_disposable(FakeAdb(), True)

    def test_cross_over_balances_both_hardware_scenarios(self):
        order = case_order(True)
        self.assertEqual(len(order), 8)
        self.assertEqual(order[4:], list(reversed(order[:4])))
        for enabled in (False, True):
            labels = [label for case, label in order if case == enabled]
            self.assertEqual(labels, list(reversed(labels)))
            self.assertEqual(labels.count("baseline"), 2)
            self.assertEqual(labels.count("candidate"), 2)

    def test_verify_preferences_refuses_reset_configuration(self):
        class Prefs:
            def shell(self, *args):
                return """<map>
<boolean name="new_year_garland" value="true"/>
<boolean name="new_year_tree" value="true"/>
<string name="performance_mode">lite</string><string name="home_layout">cinematic</string>
<boolean name="show_weather" value="false"/><boolean name="ambient_on" value="false"/>
</map>"""
        verify_preferences(Prefs(), True, "lite")
        with self.assertRaises(RuntimeError):
            verify_preferences(Prefs(), False, "lite")
        with self.assertRaises(RuntimeError):
            verify_preferences(Prefs(), True, "balanced")

    def test_start_and_memory_parsers(self):
        self.assertEqual(parse_start_ms("Status: ok\nThisTime: 510\nTotalTime: 620\nWaitTime: 630"), 620)
        with self.assertRaises(RuntimeError):
            parse_start_ms("Error")
        self.assertEqual(parse_pss_kib("    TOTAL       12345       67890"), 12345)
        self.assertEqual(parse_pss_kib(" TOTAL PSS: 54321 TOTAL RSS: 98765"), 54321)
        self.assertIsNone(parse_pss_kib("No process found"))

    def test_frame_and_cpu_parsers(self):
        measured = parse_gfx("Total frames rendered: 70\nJanky frames: 14 (20.00%)\n50th percentile: 6ms\n95th percentile: 28ms")
        self.assertEqual(measured["idle_jank_percent"], 20.0)
        self.assertEqual(measured["idle_frame_p95_ms"], 28)
        self.assertIsNone(parse_gfx("Total frames rendered: 0\nJanky frames: 0")["idle_jank_percent"])
        self.assertEqual(parse_cpu_ticks("123 (launcher name) S 0 0 0 0 0 0 0 0 0 0 15 27 0"), 42)
        self.assertIsNone(parse_cpu_ticks(""))
        self.assertEqual(medians([{"v": 5, "x": None}, {"v": 3, "x": None}, {"v": 4, "x": None}]), {"v": 4, "x": None})


if __name__ == "__main__":
    unittest.main()
