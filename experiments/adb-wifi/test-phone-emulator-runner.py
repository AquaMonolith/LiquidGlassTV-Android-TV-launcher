#!/usr/bin/env python3
import importlib.util
from pathlib import Path
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

spec=importlib.util.spec_from_file_location("phone_runner",Path(__file__).with_name("run-phone-emulator-test.py"))
p=importlib.util.module_from_spec(spec);spec.loader.exec_module(p)

def modal():
    return ET.fromstring('<h><node package="com.android.settings" text="192.0.2.1:35031"/><node package="com.android.settings" resource-id="com.android.settings:id/pairing_code" text="123456"/><node package="com.android.settings" resource-id="com.android.settings:id/ip_addr" text="192.0.2.1:36641"/></h>')

class PhoneTests(unittest.TestCase):
    def test_modal_uses_pair_port_not_data_port(self):
        self.assertEqual(p.extract_phone_pair(modal()),("123456",36641))
    def test_foreign_code_not_accepted(self):
        root=modal();root[1].set("package","com.other")
        with self.assertRaises(RuntimeError):p.extract_phone_pair(root)
    def test_reject_legacy_pair_port(self):
        root=modal();root[2].set("text","192.0.2.1:5555")
        with self.assertRaises(RuntimeError):p.extract_phone_pair(root)
    def test_refuse_tv_even_with_telephony(self):
        items=["1","ranchu","34","feature:android.hardware.telephony\nfeature:android.hardware.type.television"]
        with patch.object(p.r,"SERIAL","emulator-5554"),patch.object(p.r,"shell",side_effect=items):
            with self.assertRaisesRegex(RuntimeError,"Android TV"):p.require_phone()
    def test_refuse_physical_serial(self):
        with patch.object(p.r,"SERIAL","real-phone"),patch.object(p.r,"shell") as shell:
            with self.assertRaises(RuntimeError):p.require_phone()
            shell.assert_not_called()
if __name__=="__main__":unittest.main()
