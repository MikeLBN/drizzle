"""Installs an APK on the connected Android device or emulator, uses it through its own buttons, and keeps screenshots."""
import json, re, subprocess, sys, time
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
# the phone's own clock and the city in the weather skin agree
shell("cmd alarm set-timezone America/New_York")
print([l for l in shell("pm list packages").split() if re.search("music|media|player|chrome", l)])
shell("settings put secure immersive_mode_confirmations confirmed")

# right after installing
start()
shot("first-start")
press("Fit this screen.*")
time.sleep(3)
shot("histogram")
shell("input swipe 540 485 540 485 1200")      # hold the processor skin
time.sleep(2)
shot("menu")
print("menu:", [n["text"] for n in screen() if n.get("text")])
shell("input keyevent BACK")
time.sleep(1)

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
press("Allow", wait=6, must=False)     # music info: Android's own page opens
shot("access")
shell("cmd notification allow_listener app.drizzle/app.drizzle.phone.MusicAccess")
start()
time.sleep(3)
shot("drizzle-empty")

# the city, typed in after a tap on the weather
adb("root")
time.sleep(3)
prefs = shell("cat /data/data/app.drizzle/shared_prefs/drizzle.xml").replace("&quot;", '"')
layout = json.loads(re.search(r'<string name="layout">(.*?)</string>', prefs).group(1))
print(layout)
for p in layout:
    if p["config"].endswith("Weather"):
        tap(int(p["x"] * size[0] + 180 * p["zoom"] / 100), int(p["y"] * size[1] + 75 * p["zoom"] / 100) + 0)
time.sleep(2)
shot("ask")
shell("input text New%sYork")
time.sleep(1)
press("OK|Save|Done")
time.sleep(15)
shot("drizzle")
start(".ui.SettingsActivity")
shot("settings")
shell("input keyevent BACK")
start(".ui.LogActivity")
shot("log")
shell("input keyevent BACK")
start()
press("Skins")
press("Clock, folder|Clock")
press(r"About Clock\.ini")
press("Edit")
time.sleep(3)
shot("editor")

# another folder with skins, the way a person adds it
shell("mkdir -p /sdcard/Skins/Mine/Word && printf '[Rainmeter]\\nUpdate=1000\\n[M]\\nMeter=String\\nText=From the folder\\nFontSize=20\\nFontColor=255,255,255' > /sdcard/Skins/Mine/Word/Word.ini")
shell("appops set app.drizzle MANAGE_EXTERNAL_STORAGE allow")
shell("logcat -c")
start()
press("Skins")
press("Folders")
press("Add a folder")
press("Internal storage")
press("Skins/")
press("Use this folder")
time.sleep(3)
shot("folder-added")
if not find(r"Word\.ini"):
    if not find("Word"):
        press("Mine, folder|Mine")
    press("Word, folder|Word")
press(r"Word\.ini")
shell("input keyevent BACK")
time.sleep(3)
shot("folder-skin")
start(".ui.LogActivity")
shot("folder-log")
print([l for l in shell("logcat -d -s AndroidRuntime:E").splitlines()[-20:]])
