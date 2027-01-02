#!/usr/bin/env python3
"""Unit coverage for bounded Settings selector/port parsing. No adb execution."""
import importlib.util
from pathlib import Path
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

spec=importlib.util.spec_from_file_location("runner",Path(__file__).with_name("run-system-emulator-test.py"))
runner=importlib.util.module_from_spec(spec)
spec.loader.exec_module(runner)

def view(focused="Enable", package="com.android.tv.settings"):
    return ET.fromstring('<hierarchy><node package="'+package+'"><node package="'+package+'" focusable="true" focused="'+str(focused=="Enable").lower()+'"><node package="'+package+'" text="Enabled"/></node><node package="'+package+'" focusable="true" focused="'+str(focused=="Disable").lower()+'"><node package="'+package+'" text="Disabled"/></node></node></hierarchy>')

class RunnerTests(unittest.TestCase):
    def test_focus_parent_not_other_preference(self):
        self.assertTrue(runner.focused_label(view(),"Enabled"))
        self.assertFalse(runner.focused_label(view(),"Disabled"))
    def test_foreign_ui_rejected(self):
        self.assertFalse(runner.focused_label(view(package="com.other"),"Enabled"))
    def test_activate_only_exact_focus(self):
        with patch.object(runner,"shell") as shell, patch.object(runner,"snapshot",return_value=view()), patch.object(runner.time,"sleep"):
            runner.activate_label(view("Disable"),"Enabled")
            self.assertEqual([call.args[-1] for call in shell.call_args_list],["KEYCODE_DPAD_DOWN","KEYCODE_DPAD_CENTER"])
    def test_never_press_center_on_wrong_focus(self):
        with patch.object(runner,"shell") as shell, patch.object(runner,"snapshot",return_value=view("Disable")), patch.object(runner.time,"sleep"):
            with self.assertRaisesRegex(RuntimeError,"not focusable"):
                runner.activate_label(view("Disable"),"Enabled",limit=2)
            self.assertFalse(any(call.args[-1]=="KEYCODE_DPAD_CENTER" for call in shell.call_args_list))
    def test_already_focused_single_center(self):
        with patch.object(runner,"shell") as shell:
            runner.activate_label(view(),"Enabled")
            shell.assert_called_once_with("input","keyevent","KEYCODE_DPAD_CENTER")
    def test_sanitized_wifi_status(self):
        with patch.object(runner,"shell",return_value="Wifi is connected to \"AndroidWifi\""):
            self.assertTrue(runner.wifi_connected())
        with patch.object(runner,"shell",return_value="Wifi is enabled\nWifi is not connected"):
            self.assertFalse(runner.wifi_connected())
    def test_distinct_port_and_pair(self):
        root=ET.fromstring('<h><node package="com.android.tv.settings" text="192.0.2.1:36521"/><node package="com.android.tv.settings" resource-id="com.android.tv.settings:id/pairing_code" text="123456"/></h>')
        self.assertEqual(runner.extract_pair(root),("123456",36521))
        root.append(ET.fromstring('<node text="192.0.2.1:36522"/>'))
        self.assertFalse(runner.has_port(root))

if __name__=="__main__":unittest.main()
