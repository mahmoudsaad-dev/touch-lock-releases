"""Drives TouchBridge on a booted emulator: install, start the panel, press X, press Home,
open the report screen. Screenshots and logcat land in the artifacts folder."""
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


def sh(cmd, timeout=120):
    r = subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=timeout)
    LOG.write("$ %s\n%s%s\n" % (cmd, r.stdout, r.stderr))
    LOG.flush()
    return (r.stdout or "") + (r.stderr or "")


def shot(name):
    data = subprocess.run("adb exec-out screencap -p", shell=True,
                          capture_output=True, timeout=120).stdout
    path = os.path.join(OUT, name)
    with open(path, "wb") as f:
        f.write(data)
    LOG.write("shot %s (%d bytes)\n" % (name, len(data)))
    LOG.flush()


def alive():
    return sh("adb shell pidof " + PKG).strip()


def crash_seen():
    out = sh("adb logcat -d -t 400")
    return "FATAL EXCEPTION" in out


def dump():
    sh("adb shell uiautomator dump /sdcard/ui.xml")
    subprocess.run("adb pull /sdcard/ui.xml /tmp/ui.xml", shell=True, capture_output=True)
    try:
        return ET.parse("/tmp/ui.xml").getroot()
    except Exception:
        return None


def find_bounds(root, wants):
    if root is None:
        return None
    for n in root.iter("node"):
        t = (n.get("text") or "") + " " + (n.get("content-desc") or "")
        for w in wants:
            if w in t:
                m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
                if m:
                    a, b, c, d = map(int, m.groups())
                    if c > a and d > b:
                        return ((a + c) // 2, (b + d) // 2)
    return None


def tap(wants, tag, tries=4):
    for _ in range(tries):
        p = find_bounds(dump(), wants)
        if p:
            sh("adb shell input tap %d %d" % p)
            LOG.write("tap %s at %s\n" % (tag, p))
            LOG.flush()
            time.sleep(1.8)
            return True
        time.sleep(1.5)
    LOG.write("MISS %s\n" % tag)
    LOG.flush()
    shot("miss-%s.png" % tag)
    return False


def step(tag):
    LOG.write("=== %s alive=%s crash=%s\n" % (tag, alive(), crash_seen()))
    LOG.flush()


sh("adb wait-for-device")
sh("adb shell settings put global window_animation_scale 0")
sh("adb shell settings put global transition_animation_scale 0")
sh("adb shell settings put global animator_duration_scale 0")
print(sh("adb install -r " + APK))
print(sh("adb shell appops set %s SYSTEM_ALERT_WINDOW allow" % PKG))
sh("adb shell pm grant %s android.permission.POST_NOTIFICATIONS" % PKG)
sh("adb shell settings put secure enabled_accessibility_services %s/%s.BridgeA11yService"
   % (PKG, PKG))
sh("adb shell settings put secure accessibility_enabled 1")
sh("adb logcat -c")
step("installed")

# 1. main screen
sh("adb shell am start -W -n %s/.MainActivity" % PKG)
time.sleep(3)
shot("01-main.png")
step("main-open")

# 2. the report screen (this used to crash the app)
tap(["تقرير فحص"], "open-report")
shot("02-report.png")
step("report-open")
tap(["سجل الأعطال"], "crash-log")
shot("03-crash-log.png")
step("crash-log-open")
tap(["رجوع"], "report-back")
step("report-back")

# 3. a region, so the panel has something to show
tap(["أضف منطقة"], "add-region")
shot("04-region.png")
tap(["حفظ"], "save-region")
shot("05-main-with-region.png")
step("region-saved")

# 4. start the panel (the crash he reports)
tap(["تشغيل اللوحة"], "start-panel")
shot("06-disclosure.png")
tap(["موافق"], "consent")
shot("07-projection-ask.png")
tap(["Start now", "ابدأ الآن", "بدء الآن", "السماح", "Allow"], "projection-ok")
time.sleep(3)
shot("08-panel.png")
step("panel-started")

# 5. press X, then Home
tap(["\u2715"], "panel-x")
shot("09-after-x.png")
step("after-x")
sh("adb shell input keyevent KEYCODE_HOME")
time.sleep(3)
shot("10-home.png")
step("home")

# 6. back to the app: the crash log screen again, now that something may have gone wrong
sh("adb shell am start -W -n %s/.MainActivity" % PKG)
time.sleep(2)
shot("11-main-again.png")
tap(["تقرير فحص"], "open-report-2")
shot("12-report-again.png")
step("report-again")

sh("adb logcat -d > " + os.path.join(OUT, "logcat.txt"))
sh("adb shell dumpsys window windows > " + os.path.join(OUT, "windows.txt"))
sh("adb shell dumpsys activity services %s > %s" % (PKG, os.path.join(OUT, "services.txt")))
step("done")
LOG.close()
print("driver finished")
