import unittest
from unittest.mock import patch
from perf_compare import require_disposable, parse_start_ms, parse_pss_kib, parse_gfx, parse_cpu_ticks, medians, case_order, verify_preferences, select_default_home, choose_return_method, warm_return, run_case, measure_once, verify_weather_ui, WEATHER_CACHE, WEATHER_COORDS, PACKAGE, COMPONENT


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
                return f"""<map>
<boolean name="new_year_garland" value="false"/>
<boolean name="new_year_tree" value="false"/>
<string name="performance_mode">lite</string><string name="home_layout">cinematic</string>
<boolean name="show_weather" value="true"/><boolean name="ambient_on" value="false"/>
<string name="weather_style">strip</string><string name="weather_cache_coords">{WEATHER_COORDS}</string>
<string name="weather_cache">{WEATHER_CACHE}</string>
</map>"""
        verify_preferences(Prefs(), True, "lite")
        with self.assertRaises(RuntimeError):
            verify_preferences(Prefs(), False, "lite")
        with self.assertRaises(RuntimeError):
            verify_preferences(Prefs(), True, "balanced")

    def test_home_selection_is_bounded_and_reports_actual_resolver(self):
        class HomeAdb:
            def __init__(self, resolves, command_fails=False):
                self.resolves, self.command_fails = iter(resolves), command_fails
                self.calls = []
            def shell(self, *args):
                self.calls.append(args)
                if "set-home-activity" in args:
                    if self.command_fails:
                        raise RuntimeError("unsupported")
                    return "Success"
                return next(self.resolves)
        stock = "com.google.android.tvlauncher/.HomeScreen"
        adb = HomeAdb([stock, "   " + COMPONENT])
        with patch("perf_compare.time.sleep"):
            check = select_default_home(adb, tries=3)
        self.assertTrue(check["available"])
        self.assertEqual(len(adb.calls), 3)
        adb = HomeAdb([stock] * 2, command_fails=True)
        with patch("perf_compare.time.sleep"):
            check = select_default_home(adb, tries=2)
        self.assertFalse(check["available"])
        self.assertIn("unsupported", check["selection"])
        self.assertEqual(check["resolver"], stock)
        self.assertEqual(len(adb.calls), 3)

    def test_preflight_selects_single_method_for_both_variants(self):
        class Cleanup:
            def __init__(self):
                self.uninstalls = []
            def command(self, *args):
                self.uninstalls.append(args)
        for values, expected in [([False, True], "explicit_activity"),
                                 ([True, False], "explicit_activity"),
                                 ([True, True], "home")]:
            adb = Cleanup()
            with patch("perf_compare.install_debug") as install, \
                    patch("perf_compare.seed_preferences") as seed, \
                    patch("perf_compare.select_default_home",
                          side_effect=[{"available": x} for x in values]), \
                    patch("perf_compare.start_cold") as cold, \
                    patch("perf_compare.verify_preferences") as verify, \
                    patch("perf_compare.verify_weather_ui"), \
                    patch("perf_compare.time.sleep"):
                method, checks = choose_return_method(adb, {"baseline":"a", "candidate":"b"}, "lite")
            self.assertEqual(method, expected)
            self.assertEqual(list(checks), ["baseline", "candidate"])
            self.assertEqual(install.call_count, 2)
            for call in seed.call_args_list + verify.call_args_list:
                self.assertEqual(call.args, (adb, False, "lite"))
            self.assertEqual(cold.call_count, 2)
            self.assertEqual(adb.uninstalls, [("uninstall", PACKAGE)] * 2)

    def test_warm_methods_use_same_settings_and_pid_guard(self):
        class WarmAdb:
            def __init__(self, pid="42"):
                self.pid, self.calls = pid, []
            def shell(self, *args):
                self.calls.append(args)
                return self.pid if args[0] == "pidof" else ""
        for method, expected in [("home", ("input", "keyevent", "3")),
                                 ("explicit_activity", ("am", "start", "-n", COMPONENT))]:
            adb = WarmAdb()
            with patch("perf_compare.wait_focus") as focus:
                self.assertIsInstance(warm_return(adb, "42", method), float)
                self.assertEqual([x.args for x in focus.call_args_list],
                                 [(adb, "settings"), (adb, PACKAGE)])
            self.assertEqual(adb.calls, [
                ("am", "start", "-W", "-a", "android.settings.SETTINGS"),
                expected, ("pidof", PACKAGE)])
            with patch("perf_compare.wait_focus"), self.assertRaises(RuntimeError):
                warm_return(WarmAdb(pid="99"), "42", method)

    def test_explicit_activity_does_not_report_home_latency(self):
        class MetricAdb:
            def shell(self, *args, **kwargs):
                if args[0] == "pidof":
                    return "42"
                if args[:2] == ("dumpsys", "meminfo"):
                    return "TOTAL 12345"
                return ""
        for method, home, resume in [("home", 55.0, None), ("explicit_activity", None, 55.0)]:
            adb = MetricAdb()
            with patch("perf_compare.start_cold", return_value=123), \
                    patch("perf_compare.warm_return", return_value=55.0) as warm, \
                    patch("perf_compare.verify_weather_ui") as weather, \
                    patch("perf_compare.time.sleep"):
                sample = measure_once(adb, 8, method, True)
                self.assertEqual(weather.call_count, 2)
            self.assertEqual(sample["home_focus_roundtrip_ms"], home)
            self.assertEqual(sample["activity_resume_focus_roundtrip_ms"], resume)
            self.assertEqual(sample["cold_start_am_total_ms"], 123)
            self.assertEqual(sample["settled_pss_kib"], 12345)
            warm.assert_called_once_with(adb, "42", method)

    def test_home_failure_after_preflight_does_not_switch_mode(self):
        class Cleanup:
            def __init__(self):
                self.calls = []
            def command(self, *args):
                self.calls.append(args)
        adb = Cleanup()
        with patch("perf_compare.install_debug"), patch("perf_compare.seed_preferences"), \
                patch("perf_compare.select_default_home", return_value={"available": False}), \
                patch("perf_compare.measure_once") as measure, self.assertRaises(RuntimeError):
            run_case(adb, "apk", False, "lite", 3, 8, "home")
        measure.assert_not_called()
        self.assertEqual(adb.calls, [("uninstall", PACKAGE)])

    def test_weather_markers_enforce_enabled_and_disabled(self):
        class Surface:
            def __init__(self, labels, package=PACKAGE, success=True):
                self.labels, self.package, self.success = labels, package, success
                self.calls = 0
            def shell(self, *args):
                self.calls += 1
                if not self.success:
                    return "INSTRUMENTATION_CODE: 0"
                nodes = '<node package="' + self.package + '" text=""/>'
                nodes += "".join(f'<node package="{self.package}" text="{label}"/>' for label in self.labels)
                return "INSTRUMENTATION_RESULT: tree=<hierarchy>" + nodes + "</hierarchy>\nINSTRUMENTATION_CODE: -1"
        all_markers = Surface(["31°", "32°", "33°", "34°"])
        with patch("perf_compare.time.sleep"):
            verify_weather_ui(all_markers, True)
            verify_weather_ui(Surface([]), False)
            with self.assertRaises(RuntimeError):
                verify_weather_ui(Surface(["31°"]), True)
            with self.assertRaises(RuntimeError):
                verify_weather_ui(all_markers, False)
            for invalid in (Surface([], package="other"), Surface([], success=False)):
                with self.assertRaises(RuntimeError):
                    verify_weather_ui(invalid, False)
                self.assertEqual(invalid.calls, 3)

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
