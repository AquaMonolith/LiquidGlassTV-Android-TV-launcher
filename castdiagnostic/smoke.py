#!/usr/bin/env python3
"""Exercise the actual TV entry point; playback failure is useful diagnostic evidence."""
import subprocess,time,xml.etree.ElementTree as ET
P="com.liquidglasstv.castdiagnostic"
def adb(*args,timeout=30):
    return subprocess.check_output(["adb",*args],stderr=subprocess.STDOUT,timeout=timeout).decode(errors="replace").strip()
def ui():
    adb("shell","uiautomator","dump","/sdcard/castdiagnostic.xml",timeout=30)
    return ET.fromstring(adb("shell","cat","/sdcard/castdiagnostic.xml"))
def until(pred,secs=50):
    deadline=time.monotonic()+secs
    while time.monotonic()<deadline:
        try:
            root=ui()
            if pred(root): return root
        except (ValueError,ET.ParseError,subprocess.SubprocessError): pass
        time.sleep(1)
    raise AssertionError("TV UI condition not met")
def labels(root): return [n.attrib.get("text","") for n in root.iter("node")]
def focus(root,text):
    return any(n.attrib.get("text")==text and n.attrib.get("focused")=="true" and n.attrib.get("enabled")=="true" for n in root.iter("node"))
def has(root,s): return any(s in label for label in labels(root))
def key(k): adb("shell","input","keyevent",k)
def launch(): 
    adb("shell","am","start","-W","-n",P+"/.DiagnosticActivity")
    return until(lambda r:focus(r,"Start test") or focus(r,"Начать тест"))
def result(root):
    return has(root,"PCM written") or has(root,"PCM записано") or has(root,"No PCM evidence") or has(root,"Нет данных PCM")
root=launch(); print("PASS TV entry and focused start:",labels(root),flush=True)
key("KEYCODE_DPAD_CENTER")
root=until(lambda r:result(r) or focus(r,"Stop") or focus(r,"Стоп"))
if not result(root): key("KEYCODE_DPAD_CENTER")
root=until(result,85); print("PASS short diagnostics result:",labels(root),flush=True)
until(lambda r:focus(r,"Start test") or focus(r,"Начать тест"))
key("KEYCODE_DPAD_RIGHT")
until(lambda r:focus(r,"30s test") or focus(r,"Тест 30 сек."))
key("KEYCODE_DPAD_CENTER")
root=until(lambda r:focus(r,"Stop") or focus(r,"Стоп") or result(r))
if not result(root): key("KEYCODE_DPAD_CENTER")
root=until(result,90); print("PASS long test terminal evidence:",labels(root),flush=True)
key("KEYCODE_BACK")
deadline=time.monotonic()+15
while time.monotonic()<deadline:
    if not any(P in line for line in adb("shell","dumpsys","activity","activities").splitlines() if "mResumedActivity:" in line or "topResumedActivity=" in line): break
    time.sleep(1)
else: raise AssertionError("Back did not exit")
adb("shell","am","force-stop",P)
deadline=time.monotonic()+15
while time.monotonic()<deadline:
    processes=adb("shell","ps","-A")
    if all(P not in line.split()[-1:] for line in processes.splitlines()): break
    time.sleep(1)
else: raise AssertionError("process survived force-stop: "+processes)
print("PASS verified no exact package process after force-stop",flush=True)
print("PASS Back exit and force-stop; no native casting tested",flush=True)
