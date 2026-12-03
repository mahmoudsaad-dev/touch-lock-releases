"""Drives TouchBridge on a booted emulator and records what the phone actually did.

Install, open the report screen, add a region, start the panel, press X, press Home,
open the report screen again. Every step logs the app's pid and the number of FATAL
lines in logcat, plus a screenshot, so the log alone shows whether the app survived.
Taps are found by reading the screen; the driver scrolls the screen it really has.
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
W, H = 1080, 1920


def log(msg):
    LOG.write(str(msg) + "\n")
    LOG.flush()
    print(msg)


def sh(cmd, timeout=180):
    try:
        r = subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=timeout)
        out = (r.stdout or "") + (r.stderr or "")
    except Exception as e:
        out = "FAILED: %s" % e
    log("$ %s\n%s" % (cmd, out.strip()[:1200]))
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
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        out.append({"text": n.get("text") or "", "desc": n.get("content-desc") or "",
                    "cls": (n.get("class") or "").split(".")[-1],
                    "click": n.get("clickable") == "true",
                    "x1": x1, "y1": y1, "x2": x2, "y2": y2,
                    "cx": (x1 + x2) // 2, "cy": (y1 + y2) // 2,
                    "area": max(0, x2 - x1) * max(0, y2 - y1)})
    return out


def show(ns, tag):
    log("--- %s: %d nodes" % (tag, len(ns)))
    for n in ns[:70]:
        t = (n["text"] or n["desc"]).replace("\n", " ")[:40]
        if t:
            log("    %s%s @%d,%d %s" % (n["cls"], " [click]" if n["click"] else "",
                                        n["cx"], n["cy"], t))


def find(ns, wants):
    for n in ns:
        t = (n["text"] + " " + n["desc"]).lower()
        for w in wants:
            if w.lower() in t and n["area"] > 0:
                return n
    return None


def clickable_around(ns, x, y):
    best = None
    for n in ns:
        if n["click"] and n["x1"] <= x <= n["x2"] and n["y1"] <= y <= n["y2"]:
            if best is None or n["area"] < best["area"]:
                best = n
    return best


def swipe(frm, to, ms=400):
    sh("adb shell input swipe %d %d %d %d %d"
       % (int(frm[0]), int(frm[1]), int(to[0]), int(to[1]), ms))
    time.sleep(0.8)


def to_top():
    for _ in range(4):
        swipe((W * 0.5, H * 0.22), (W * 0.5, H * 0.88))
    time.sleep(1.0)


def tap(wants, tag, scrolls=8):
    to_top()
    for attempt in range(scrolls + 1):
        ns = nodes()
        n = find(ns, wants)
        if n:
            time.sleep(1.0)
            ns = nodes()
            n = find(ns, wants) or n
            target = clickable_around(ns, n["cx"], n["cy"]) or n
            before = shot("pre-%s.png" % tag)
            sh("adb shell input tap %d %d" % (target["cx"], target["cy"]))
            time.sleep(2.2)
            after = shot("%s.png" % tag)
            log("tap %s at %d,%d (%s) %s -> %s"
                % (tag, target["cx"], target["cy"], target["cls"], before, after))
            if after != before:
                return True
            log("tap %s changed nothing, trying once more" % tag)
            sh("adb shell input tap %d %d" % (target["cx"], target["cy"] + 6))
            time.sleep(2.0)
            again = shot("%s-b.png" % tag)
            if again != after:
                return True
        else:
            if attempt == 0:
                show(ns, "miss-" + tag)
        swipe((W * 0.5, H * 0.8), (W * 0.5, H * 0.3))
    FAILS.append(tag)
    log("MISS %s" % tag)
    shot("miss-%s.png" % tag)
    return False


def step(tag):
    pid = alive()
    fatal = sh("adb logcat -d -t 400 | grep -c 'FATAL EXCEPTION'").strip().split("\n")[-1]
    log("=== %s  pid=%s  fatal-lines=%s" % (tag, pid or "DEAD", fatal))
    return pid


try:
    sh("adb wait-for-device")
    for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh("adb shell settings put global %s 0" % s)
    sh("adb shell wm size 1080x1920")
    sh("adb shell wm density 420")
    time.sleep(2)
    size = sh("adb shell wm size").strip().split("\n")[-1]
    log("wm size: " + size)
    m = re.search(r"(\d+)x(\d+)", size)
    if m:
        W, H = int(m.group(1)), int(m.group(2))
    log("screen: %dx%d" % (W, H))

    sh("adb root")
    time.sleep(3)
    sh("adb wait-for-device")
    sh("adb install -r " + APK)
    sh("adb shell appops set %s SYSTEM_ALERT_WINDOW allow" % PKG)
    sh("adb shell settings put secure enabled_accessibility_services %s/%s.BridgeA11yService"
       % (PKG, PKG))
    sh("adb shell settings put secure accessibility_enabled 1")
    sh("adb logcat -c")
    step("installed")

    sh("adb shell am start -W -n %s/.MainActivity" % PKG)
    time.sleep(3)
    shot("01-main.png")
    step("main-open")

    # 1. report screen and the crash log button inside it (this used to crash the app)
    tap(["تقرير فحص"], "02-report")
    step("report-open")
    tap(["سجل الأعطال"], "03-crash-log")
    step("crash-log-open")
    tap(["رجوع"], "04-report-back")
    step("report-back")

    # 2. a region, so the panel has a rectangle to show.
    # Hitting the row on this tiny emulator screen is unreliable, so the region screen is
    # opened directly (adb root is allowed on this image) and saved with its own button.
    sh("adb shell am start -W -n %s/.RegionActivity" % PKG)
    time.sleep(2)
    shot("05-region.png")
    step("region-screen")
    tap(["حفظ"], "06-save-region")
    step("region-saved")
    sh("adb shell am start -W -n %s/.MainActivity" % PKG)
    time.sleep(2)
    shot("06b-main-with-region.png")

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
    frame = re.search(r"mFrame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]",
                      sh("adb shell dumpsys window windows | grep -B14 -A6 APPLICATION_OVERLAY"))
    if not frame:
        frame = re.search(r"mFrame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]",
                          sh("adb shell dumpsys window windows | grep -A18 touchbridge"))
    log("panel frame match: %s" % (frame.groups() if frame else "none",))
    if not tap(["\u2715"], "11-panel-x") and frame:
        l, t, r, b = map(int, frame.groups())
        log("fallback tap on the panel's top-right corner")
        sh("adb shell input tap %d %d" % (r - 40, t + 40))
        time.sleep(2.0)
        shot("11-panel-x-frame.png")
    step("after-x")

    sh("adb shell input keyevent KEYCODE_HOME")
    time.sleep(3)
    shot("12-home.png")
    step("home")

    # 5. back into the app, then the report screen again
    sh("adb shell am start -W -n %s/.MainActivity" % PKG)
    time.sleep(2)
    shot("13-main-again.png")
    tap(["تقرير فحص"], "14-report-again")
    step("report-again")
except Exception as e:
    log("DRIVER ERROR: %r" % (e,))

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
