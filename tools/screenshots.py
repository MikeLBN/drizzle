"""Installs an APK on the connected Android device or emulator, uses it through its own buttons, and keeps screenshots."""
import re, subprocess, sys, time
import xml.etree.ElementTree as ET

apk, out = sys.argv[1:3]
APP = "app.drizzle"


def adb(*a, binary=False, check=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=120, check=check)
    return r.stdout if binary else r.stdout.decode(errors="replace")


def shell(c): return adb("shell", c)


def shot(name):
    with open(f"{out}/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))
    print("picture", name)


def screen():
    for _ in range(5):
        shell("uiautomator dump /sdcard/ui.xml")
        t = shell("cat /sdcard/ui.xml")
        if t.lstrip().startswith("<?xml"):
            return [n.attrib for n in ET.fromstring(t.strip()).iter("node")]
        time.sleep(1)
    return []


def middle(n):
    a, b, c, d = map(int, re.findall(r"\d+", n["bounds"]))
    return (a + c) // 2, (b + d) // 2


def find(text, nodes=None):
    for n in nodes or screen():
        if re.fullmatch(text, n.get("text", "")) or re.fullmatch(text, n.get("content-desc", "")):
            return n


def tap(x, y): shell(f"input tap {x} {y}"); time.sleep(1.5)


def press(text, wait=15, must=True):
    end = time.time() + wait
    while time.time() < end:
        n = find(text)
        if n:
            tap(*middle(n))
            return True
        time.sleep(1)
    if must:
        shot("stuck")
        print("not there:", text, [n["text"] for n in screen() if n.get("text")])
        sys.exit(1)
    return False


def start(activity=".ui.MainActivity"):
    shell(f"am start -W -n {APP}/{activity}")
    time.sleep(4)


print(adb("install", "-r", apk, check=True))
# a tidy status bar, as Android's own demo mode shows it
shell("settings put global sysui_demo_allowed 1")
shell("settings put secure immersive_mode_confirmations confirmed")
for c in ("enter", "notifications -e visible false", "network -e wifi show -e level 4", "battery -e level 100 -e plugged false"):
    shell("am broadcast -a com.android.systemui.demo -e command " + c)

# right after installing
start()
shot("first-start")
press("Fit this screen.*")
time.sleep(3)
shot("histogram")

press("Skins")
time.sleep(4)
shot("skins")
size = list(map(int, re.findall(r"\d+", shell("wm size"))[-2:]))
print("size", size)

# an empty layout, then the skins of the suite Drizzle, each ticked in the list
shell("input keyevent BACK")
press("Layouts")
press("New empty layout")
shell("input text Drizzle")
time.sleep(1)
press("OK|Save|Done")
press("Skins")
press("Drizzle, folder|Drizzle")
for s in ("Clock", "Weather", "Music", "System", "Network", "Note"):
    if not find(s + r"\.ini"):
        press(s + ", folder|" + s)
    for _ in range(4):
        if find(s + r"\.ini"):
            break
        shell(f"input swipe {size[0] // 2} {size[1] * 3 // 4} {size[0] // 2} {size[1] // 2}")
        time.sleep(1)
    press(s + r"\.ini")
shot("skins-drizzle")
shell("input keyevent BACK")
time.sleep(1)
press("Fit this screen.*", must=False)
press("Not now", wait=6, must=False)
time.sleep(5)
shot("drizzle")
print([n["text"] for n in screen() if n.get("text")])
shell("dumpsys activity top | head -5")
