"""Drives TouchBridge on a booted emulator: install, report screen, region, panel, X, Home.

Every step is written to artifacts/drive.log with the app's pid before and after and a
screenshot, so the log alone shows whether the app survived. Taps are found by reading the
screen with uiautomator; when the target is below the fold the driver scrolls to it.
"""
import hashlib
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APK = sys.argv[1] if len(sys.argv) > 1 else "out/tb.apk"
OUT = sys.argv[2] if len(sys.argv) > 2 else "artifacts"
PKG = "dev.mahmoud.touchbridge"
os.makedirs(OUT, exist_ok=True)
LOG = open(os.path.join(OUT, "drive.log"), "a", encoding="utf-8")
FAILS = []


def log(msg):
    LOG.write(msg + "\n")
    LOG.flush()
    print(msg)


def sh(cmd, timeout=180):
    try:
        r = subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=timeout)
        out = (r.stdout or "") + (r.stderr or "")
    except subprocess.TimeoutExpired:
        out = "TIMEOUT"
    log("$ %s\n%s" % (cmd, out.strip()[:1500]))
    return out


def shot(name):
    data = subprocess.run("adb exec-out screencap -p", shell=True,
                          capture_output=True, timeout=180).stdout
    with open(os.path.join(OUT, name), "wb") as f:
        f.write(data)
    h = hashlib.sha256(data).hexdigest()[:12]
    log("shot %s (%d bytes, %s)" % (name, len(data), h))
    return h


def alive():
    return sh("adb shell pidof " + PKG).strip()


def nodes():
    sh("adb shell uiautomator dump /sdcard/ui.xml")
    xml = subprocess.run("adb exec-out cat /sdcard/ui.xml", shell=True,
                         capture_output=True, timeout=120).stdout
    if not xml.strip():
        return []
    try:
        root = ET.fromstring(xml.decode("utf-8", "replace"))
    except Exception as e:
        log("dump parse failed: %s" % e)
        return []
    out = []
    for n in root.iter("node"):
        b = n.get("bounds") or ""
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
        if not m:
            continue
        a, bb, c, d = map(int, m.groups())
        out.append({"text": n.get("text") or "", "desc": n.get("content-desc") or "",
                    "cls": n.get("class") or "", "click": n.get("clickable") == "true",
                    "cx": (a + c) // 2, "cy": (bb + d) // 2,
                    "area": max(0, c - a) * max(0, d - bb)})
    return out


def show(ns, tag):
    log("--- %s: %d nodes" % (tag, len(ns)))
    for n in ns[:60]:
        t = (n["text"] or n["desc"]).replace("\n", " ")[:40]
        if t:
            log("    %s @%d,%d  %s" % (n["cls"].split(".")[-1], n["cx"], n["cy"], t))


def find(ns, wants):
    for n in ns:
        t = n["text"] + " " + n["desc"]
        for w in wants:
            if w in t and n["area"] > 0:
                return n
    return None


def top():
    for _ in range(3):
        sh("adb shell input swipe 160 200 160 560 200")
        time.sleep(0.5)


def tap(wants, tag, scrolls=8):
    top()
    for attempt in range(scrolls + 1):
        ns = nodes()
        n = find(ns, wants)
        if n:
            time.sleep(1.5)
            ns2 = nodes()
            n = find(ns2, wants) or n
            before = shot("pre-%s.png" % tag)
            sh("adb shell input tap %d %d" % (n["cx"], n["cy"]))
            time.sleep(2.0)
            after = shot("%s.png" % tag)
            log("tap %s at %d,%d screen %s -> %s" % (tag, n["cx"], n["cy"], before, after))
            return True
        if attempt == 0:
            show(ns, "miss-" + tag)
        # walk down the page looking for it
        sh("adb shell input swipe 160 520 160 260 300")
        time.sleep(1.0)
    FAILS.append(tag)
    log("MISS %s" % tag)
    shot("miss-%s.png" % tag)
    return False


def step(tag):
    pid = alive()
    crash = sh("adb logcat -d -t 300 | grep -c 'FATAL EXCEPTION'").strip()
    log("=== %s  pid=%s  fatal-lines=%s" % (tag, pid or "DEAD", crash))
    return pid


sh("adb wait-for-device")
for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    sh("adb shell settings put global %s 0" % s)
sh("adb install -r " + APK)
sh("adb shell wm size 1080x1920")
sh("adb shell wm density 420")
time.sleep(2)
sh("adb shell appops set %s SYSTEM_ALERT_WINDOW allow" % PKG)
sh("adb shell settings put secure enabled_accessibility_services %s/%s.BridgeA11yService"
   % (PKG, PKG))
sh("adb shell settings put secure accessibility_enabled 1")
sh("adb logcat -c")
log("device: " + sh("adb shell getprop ro.build.version.release").strip()
    + " / api " + sh("adb shell getprop ro.build.version.sdk").strip()
    + " / " + sh("adb shell wm size").strip())
step("installed")

sh("adb shell am start -W -n %s/.MainActivity" % PKG)
time.sleep(3)
shot("01-main.png")
step("main-open")

# 1. the report screen, then the crash log button inside it (this used to crash the app)
tap(["تقرير فحص"], "02-report")
step("report-open")
tap(["سجل الأعطال"], "03-crash-log")
step("crash-log-open")
tap(["رجوع"], "04-report-back")
step("report-back")

# 2. a region, so the panel has a rectangle to show
tap(["أضف منطقة"], "05-add-region")
step("region-screen")
tap(["حفظ"], "06-save-region")
step("region-saved")

# 3. start the panel (the crash he reports)
tap(["تشغيل اللوحة"], "07-start-panel")
step("disclosure")
tap(["موافق"], "08-consent")
step("consent")
tap(["Start now", "ابدأ الآن", "بدء الآن", "السماح", "Allow", "متابعة"], "09-projection-ok")
time.sleep(3)
shot("10-panel.png")
step("panel-started")

# 4. X, then Home
ns = nodes()
show(ns, "panel-nodes")
frame = re.search(r"touchbridge[^\n]*\n(?:.*\n){0,12}?.*?mFrame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]",
                  sh("adb shell dumpsys window windows | grep -A12 touchbridge"))
log("panel frame match: %s" % (frame.groups() if frame else "none"))
if not tap(["\u2715"], "11-panel-x") and frame:
    l, t, r, b = map(int, frame.groups())
    log("falling back to a tap on the panel's top-right corner")
    sh("adb shell input tap %d %d" % (r - 30, t + 30))
    time.sleep(2.0)
    shot("11-panel-x-frame.png")
step("after-x")
sh("adb shell input keyevent KEYCODE_HOME")
time.sleep(3)
shot("12-home.png")
step("home")

# 5. back into the app and straight to the report screen again
sh("adb shell am start -W -n %s/.MainActivity" % PKG)
time.sleep(2)
shot("13-main-again.png")
tap(["تقرير فحص"], "14-report-again")
step("report-again")

try:
    sh("adb logcat -d > " + os.path.join(OUT, "logcat.txt"))
except Exception as e:
    log("logcat dump failed: %s" % e)
sh("adb shell dumpsys window windows > " + os.path.join(OUT, "windows.txt"))
sh("adb shell dumpsys activity services %s > %s" % (PKG, os.path.join(OUT, "services.txt")))
log("MISSED STEPS: " + (", ".join(FAILS) if FAILS else "none"))
step("done")
LOG.close()
print("driver finished, missed: %s" % (FAILS,))
