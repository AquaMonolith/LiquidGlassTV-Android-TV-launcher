#!/usr/bin/env python3
"""Disposable emulator: run the same explicit offline local test as a TV user."""
import argparse
import io
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

from PIL import Image

PACKAGE = "com.liquidglasstv.receiver.clocktest"
ACTIVITY = PACKAGE + "/com.liquidglasstv.receiver.ReceiverActivity"


def adb(*args, timeout=20):
    return subprocess.check_output(["adb", "-s", "emulator-5554", *args], timeout=timeout)


def hierarchy(report):
    adb("shell", "uiautomator", "dump", "/sdcard/receiver-smoke.xml", timeout=15)
    xml = adb("shell", "cat", "/sdcard/receiver-smoke.xml")
    (report / "hierarchy.xml").write_bytes(xml)
    return ET.fromstring(xml)


def nodes_for(report, text, timeout=25):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            tree = hierarchy(report)
            for node in tree.iter("node"):
                if text.casefold() in node.get("text", "").casefold():
                    return node
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(.4)
    raise AssertionError("Missing TV UI text: " + text)


def click(node):
    values = list(map(int, re.findall(r"\d+", node.attrib["bounds"])))
    x1, y1, x2, y2 = values
    if x2 <= x1 or y2 <= y1:
        raise AssertionError("Invisible control")
    adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))


def screen(report, name):
    raw = adb("exec-out", "screencap", "-p")
    (report / name).write_bytes(raw)
    return Image.open(io.BytesIO(raw)).convert("RGB")


def colorful(image, box):
    data = image.crop(box).resize((64, 36)).getdata()
    return sum(max(rgb)-min(rgb) > 80 and max(rgb)>120 for rgb in data)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--apk", required=True)
    p.add_argument("--report", type=pathlib.Path, required=True)
    args = p.parse_args()
    report = args.report
    report.mkdir(parents=True, exist_ok=True)
    adb("install", args.apk, timeout=45)
    adb("shell", "am", "start", "-W", "-n", ACTIVITY)
    local = nodes_for(report, "Проверить видео и звук локально")
    tree = hierarchy(report)
    surface = next((n for n in tree.iter("node") if n.get("class") == "android.view.SurfaceView"), None)
    # Some API images omit inactive non-clickable SurfaceView nodes. Validate
    # a central lower crop in that case, where the layout contains only SurfaceView.
    before = screen(report, "before.png")
    box = tuple(map(int, re.findall(r"\d+", surface.attrib["bounds"]))) if surface is not None else (
        before.width//5, before.height*2//3, before.width*4//5, before.height*9//10)
    if box[2]-box[0]<20 or box[3]-box[1]<20:
        raise AssertionError("Surface not visible")
    base = colorful(before, box)
    click(local)
    start = nodes_for(report, "Начать")
    click(start)
    evidence=[]
    deadline = time.monotonic()+3.1
    i=0
    while time.monotonic() < deadline:
        image = screen(report, "during-%02d.png" % i)
        evidence.append(colorful(image, box))
        i+=1
        time.sleep(.25)
    result = nodes_for(report, "Локальный тест: видеокадров передано", 35).get("text", "")
    print(result)
    print("Video color evidence:", base, evidence, "surface:", box)
    m = re.search(r"видеокадров передано (\d+), PCM-кадров передано (\d+), сбросов аудио (\d+), пропущено видео (\d+)", result)
    if not m:
        raise AssertionError("Missing decoder counters")
    video,pcm,adrop,vdrop=map(int,m.groups())
    # Require decoded video handed to Surface, actual Android AudioTrack writes,
    # and captured colored pixels. Count and disclose drops rather than inventing
    # a physical audio or A/V-sync measurement.
    if video<60 or pcm<96000 or max(evidence,default=0)<max(40,base+30):
        raise AssertionError("Insufficient local playback evidence")
    print("PASS Android runtime offline decode + actual Surface screenshot + AudioTrack write", video,pcm,adrop,vdrop)
    # Start a second explicit test, press TV Back while still executing, then
    # verify activity exits. No network permissions or connection UI are used.
    click(nodes_for(report,"Проверить видео и звук локально"))
    click(nodes_for(report,"Начать"))
    adb("shell","input","keyevent","KEYCODE_BACK")
    time.sleep(.5)
    windows=adb("shell","dumpsys","window","windows").decode(errors="replace")
    if any(PACKAGE in line for line in windows.splitlines() if "mCurrentFocus=" in line):
        raise AssertionError("Back did not exit receiver")
    print("PASS Back exits while local playback active")


if __name__ == "__main__":
    main()
