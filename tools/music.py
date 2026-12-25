"""Plays sound in Chrome, an app Drizzle knows nothing about, and controls and shows it with skins written for Windows."""
from player import *

install()
keys()
chrome()
start()
press("Fit this screen.*", must=False)
press("Layouts")
press("New empty layout")
shell("input text Music")
time.sleep(1)
press("OK")
press("Skins")
time.sleep(3)
tick("Test", "Keys")
press("Test, folder")
tick("Drizzle", "Music")
shell("input keyevent BACK")
time.sleep(2)
press("Fit this screen.*", wait=4, must=False)
time.sleep(1)
press("Fit this screen.*", wait=4, must=False)
time.sleep(1)
shot("music-asks")
print("asks:", [n["text"] for n in screen() if n.get("text")])
# without the permission the keys work already
press("Not now", wait=3, must=False)
view = bounds(find("The screen"))
w, h = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
at = {p["config"].split("\\")[-1]: p for p in json.loads(kept()["layout"])}
print("places:", at, view)


def key(name):
    i = [r[0] for r in rows].index(name)
    p = at["Keys"]
    z = p["zoom"] / 100
    tap(*in_app(p["x"] * w + (90 + 180 * (i % 2)) * z, p["y"] * h + (190 + 70 * (i // 2)) * z, view))
    time.sleep(2)
    print(name, "->", playing())


if not playing()[0]:
    # the emulator may end Chrome when it needs its memory
    print("Chrome is gone:", [l for l in shell("logcat -d -b events,main,system").splitlines() if re.search("(am_kill|am_proc_died|Killing|has died).*chrome", l)][-8:])
    shell("am start -a android.intent.action.VIEW -d http://localhost:8123/index.html com.android.chrome")
    time.sleep(8)
    press("Play it")
    time.sleep(4)
    print("Chrome plays again:", playing())
    start()
for n in ("PLAYPAUSE", "PLAYPAUSE", "NEXT", "BACK", "LOUDER", "LOUDER", "QUIETER", "MUTE", "MUTE"):
    key(n)
shot("keys-without-permission")
press("Save")
time.sleep(2)

# the permission, the way a person gives it
press("Settings")
press("Music info")
time.sleep(3)
shot("access-1")
print("Android's page:", [n["text"] for n in screen() if n.get("text")])
n = [x for x in screen() if x.get("checkable") == "true"]
if n:
    tap(*middle(n[0]))
    time.sleep(2)
    shot("access-2")
    print("then:", [x["text"] for x in screen() if x.get("text")])
    press("Allow", wait=5, must=False)
print("given:", APP in shell("settings get secure enabled_notification_listeners"))
start()
time.sleep(3)
shot("music")
for n in ("NEXT", "HALF", "PLAYPAUSE"):
    key(n)
    shot("music-" + n.lower())
key("PLAYPAUSE")
key("STOP")
shot("music-stop")
start(".ui.LogActivity")
shot("music-log")
crashes()
