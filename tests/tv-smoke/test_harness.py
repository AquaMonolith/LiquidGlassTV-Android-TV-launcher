"""Host-only checks of the environment guards; not a substitute for the real emulator smoke."""
import struct
import unittest
from unittest.mock import patch

from smoke import (EnvironmentError, assert_rendered_pixels, focus_evidence, has_live_listener,
                   parse_focus_evidence, cli_hierarchy, parse_probe_hierarchy, fixture_session_state,
                   return_from_fixture, screen_region, byte_difference)


class HarnessTest(unittest.TestCase):
    def test_full_window_dump_contains_display_focus(self):
        def dumpsys(*args):
            if args == ("dumpsys", "window"):
                return "Display 0:\n  mCurrentFocus=Window{f6 u0 com.liquidglasstv.launcher/.MainActivity}"
            if args == ("dumpsys", "input"):
                return "Input Dispatcher State:\n  FocusedWindows:\n    displayId=0, name='com.liquidglasstv.launcher/.MainActivity'"
            self.fail("Use full WindowManager dump, not its windows-only section")

        with patch("smoke.shell", side_effect=dumpsys):
            current, dispatcher = focus_evidence()
        self.assertIn("launcher", current)
        self.assertIn("launcher", dispatcher)

    def test_listener_must_be_live_and_match_component_and_user(self):
        component = "ComponentInfo{com.liquidglasstv.launcher/com.liquidglasstv.launcher.system.MediaIslandListener}"
        approved = "  All notification listeners (1) enabled for current profiles:\n    " + component
        live_header = "\n  Live notification listeners (1):\n    "
        self.assertFalse(has_live_listener(approved + live_header + "ComponentInfo{other/.Listener} (user 0): binder"))
        self.assertFalse(has_live_listener(approved + live_header + component + " (user 10): binder"))
        self.assertTrue(has_live_listener(approved + live_header + component + " (user 0): binder"))
        self.assertFalse(has_live_listener(approved + "\n  Live notification listeners (0):\n  Other section:\n    " + component + " (user 0): binder"))

    def test_stale_uiautomator_file_is_never_read_on_idle_timeout(self):
        def fake_adb(*args, **kwargs):
            if args[:3] == ("shell", "rm", "-f"):
                return b""
            if args[:3] == ("shell", "uiautomator", "dump"):
                return b"ERROR: could not get idle state."
            self.fail("A failed dump must never reuse the previous XML")
        with patch("smoke.adb", side_effect=fake_adb):
            with self.assertRaisesRegex(EnvironmentError, "fresh hierarchy"):
                cli_hierarchy()

    def test_non_idle_probe_requires_successful_new_tree(self):
        xml = '<hierarchy><node package="example" focused="true" /></hierarchy>'
        root = parse_probe_hierarchy("INSTRUMENTATION_RESULT: tree=" + xml + "\nINSTRUMENTATION_CODE: -1\n")
        self.assertEqual(root.find("node").get("package"), "example")
        for invalid in ("INSTRUMENTATION_CODE: -1", "INSTRUMENTATION_RESULT: tree=" + xml + "\nINSTRUMENTATION_CODE: 0",
                        "INSTRUMENTATION_RESULT: tree=<hierarchy></hierarchy>\nINSTRUMENTATION_CODE: -1"):
            with self.assertRaises(EnvironmentError):
                parse_probe_hierarchy(invalid)

    def test_session_proof_checks_exact_fixture_and_state_not_another_player(self):
        session = ("    LiquidGlassTVSmokeSession com.liquidglasstv.smokefixture/LiquidGlassTVSmokeSession (userId=0)\n"
                   "      active=true\n      state=PlaybackState {state=PLAYING(3), position=0}\n"
                   "      metadata: size=4, description=Smoke Fixture Title, Artist\n"
                   "    OtherSession com.other/OtherSession\n      state=PlaybackState {state=PAUSED(2), position=0}")
        self.assertTrue(fixture_session_state(session, 3, "Smoke Fixture Title"))
        self.assertTrue(fixture_session_state(session.replace("PLAYING(3)", "3"), 3, "Smoke Fixture Title"))
        self.assertFalse(fixture_session_state(session, 2, "Smoke Fixture Title"))
        self.assertFalse(fixture_session_state(session, 3, "Other track"))
        self.assertFalse(fixture_session_state(session.replace("active=true", "active=false"), 3, "Smoke Fixture Title"))
        self.assertTrue(fixture_session_state(session.replace("active=true", "active=false"),
                                              3, "Smoke Fixture Title", active=False))
        self.assertFalse(fixture_session_state(session, 3, "Smoke Fixture Title", active=False))

    def test_explicit_media_return_never_dispatches_home(self):
        with patch("smoke.key") as key, patch("smoke.shell") as shell, patch("smoke.wait_input_focus"):
            return_from_fixture(False)
            key.assert_not_called()
            shell.assert_called_once_with("am", "start", "-W", "-n", "com.liquidglasstv.launcher/.MainActivity")
        with patch("smoke.key") as key, patch("smoke.shell") as shell, patch("smoke.wait_input_focus"):
            return_from_fixture(True)
            key.assert_called_once_with(3, "com.liquidglasstv.smokefixture")
            shell.assert_not_called()

    def test_api30_singular_focus(self):
        actual = parse_focus_evidence(
            " mCurrentFocus=Window{f6 u0 com.liquidglasstv.launcher/.MainActivity}",
            "Input Dispatcher State:\n  FocusedWindow: name='com.liquidglasstv.launcher/.MainActivity'\n  DispatcherIsAlive: true")
        self.assertIn("launcher", actual[0])
        self.assertIn("launcher", actual[1])

    def test_api36_display_focus_list(self):
        actual = parse_focus_evidence(
            "  mCurrentFocus=Window{f6 u0 com.liquidglasstv.launcher/.MainActivity}",
            "Input Dispatcher State:\n\n  FocusedWindows:\n    displayId=0, name='com.liquidglasstv.launcher/.MainActivity'\n  FocusRequests:\n    displayId=0")
        self.assertIn("launcher", actual[1])
        self.assertNotIn("FocusRequests", actual[1])

    def test_focused_view_does_not_make_an_empty_input_window_valid(self):
        actual = parse_focus_evidence(
            "  mCurrentFocus=null",
            "Input Dispatcher State:\n  FocusedWindows:\n  FocusRequests:\n    displayId=0, name='com.liquidglasstv.launcher/.MainActivity'")
        self.assertEqual(("null", ""), actual)

    def test_opaque_black_rgba_screen_is_rejected(self):
        header = struct.pack("<IIII", 2, 1, 1, 0)
        with self.assertRaisesRegex(EnvironmentError, "entirely black"):
            assert_rendered_pixels(header + bytes([0, 0, 0, 255] * 2))
        assert_rendered_pixels(header + bytes([0, 0, 0, 255, 0, 9, 0, 255]))

    def test_older_rgb565_and_truncated_screen(self):
        header = struct.pack("<III", 1, 2, 4)
        assert_rendered_pixels(header + bytes([0, 0, 8, 0]))
        with self.assertRaisesRegex(EnvironmentError, "Truncated"):
            assert_rendered_pixels(header + bytes([0, 0, 8]))


    def test_scroll_region_diff_excludes_other_screen_pixels(self):
        header = struct.pack("<III", 3, 2, 1)
        a = header + bytes([10, 20, 30, 255] * 6)
        b = header + bytes([99, 20, 30, 255] + [10, 20, 30, 255] * 5)
        self.assertEqual(byte_difference(screen_region(a, [1, 0, 3, 2]), screen_region(b, [1, 0, 3, 2])), 0)
        self.assertGreater(byte_difference(screen_region(a, [0, 0, 1, 2]), screen_region(b, [0, 0, 1, 2])), 0)


if __name__ == "__main__":
    unittest.main()
