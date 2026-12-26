"""The skins of the suite Drizzle that show what only Android has: on the wallpaper, in a widget, and what taps on them do."""
from homescreen import *

print(adb("install", "-r", apk, check=True))
adb("root")
time.sleep(3)
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
shell(f"pm grant {APP} android.permission.RECORD_AUDIO; appops set {APP} WRITE_SETTINGS allow; cmd notification allow_dnd {APP}")
shell("settings put secure location_mode 3; settings put system screen_off_timeout 1800000")
front = lambda: "".join(re.findall(r"topResumedActivity=\S+ \S+ (\S+)", shell("dumpsys activity activities"))[:1])
torch = lambda: "".join(re.findall(r"[Tt]orch.*", shell("dumpsys media.camera"))[:1])
volume = lambda: re.search(r"STREAM_MUSIC:.*?streamVolume:(\d+)", shell("dumpsys audio"), re.S).group(1)
get = lambda k: shell(f"settings get {k}").strip()


def page():
    """The page Wallpaper, with its picture of the screen."""
    for _ in range(4):
        start()
        n = find("The screen")
        if n:
            return bounds(n)
        press("Wallpaper", wait=2, must=False)
    shot("no-page")
    return bounds(find("The screen"))


def layout(name, *skins):
    """A new layout with these skins, from top to bottom, in the order of the list."""
    page()
    press("Layouts")
    press("New empty layout")
    shell(f"input text {name}")
    time.sleep(1)
    press("OK")
    press("Skins")
    time.sleep(3)
    tick("Drizzle", *skins)
    shell("input keyevent BACK")
    time.sleep(2)
    press("Not now", wait=3, must=False)
    press("Fit this screen.*", wait=3, must=False)
    time.sleep(2)


def placed(): return {p["config"].split("\\")[-1]: p for p in json.loads(kept()["layout"])}


def at(p, x, y): return int(p["x"] * size[0] + x * p["zoom"] / 100), int(p["y"] * size[1] + y * p["zoom"] / 100)


start()
press("Fit this screen.*", must=False)
# the home screen without its own icons, which would cover the skins
db = shell("ls /data/data/com.google.android.apps.nexuslauncher/databases/launcher*.db").split()
for f in db:
    print(f, shell(f"sqlite3 {f} 'delete from favorites; select count(*) from favorites'"))
shell("pm disable com.google.android.as; am force-stop com.google.android.apps.nexuslauncher")
layout("Hands", "Alarm", "Compass", "Controls", "Levels")
shot("hands-page")
print({k: (round(p["x"], 3), round(p["y"], 3), p["zoom"]) for k, p in placed().items()})
press("Set wallpaper")
time.sleep(5)
press("(?i)Set wallpaper|Set as wallpaper|Apply")
time.sleep(2)
press("(?i)(Set )?home screen", wait=5, must=False)
time.sleep(4)
page()
press("Save", wait=2, must=False)
p = placed()
home()
time.sleep(3)
shot("hands")


def do(skin, x, y, what, look, name=None):
    home()
    was = look()
    tap(*at(p[skin], x, y))
    time.sleep(1.5)
    print(f"{skin}: {what}: {was} -> {look()}")
    if name:
        shot(name)


do("Controls", 60, 40, "flashlight", torch, "light")
do("Controls", 140, 40, "ringer", lambda: "".join(re.findall(r"- mode \(external\) = \w+", shell("dumpsys audio"))[:1]))
do("Controls", 220, 40, "quiet", lambda: get("global zen_mode"), "quiet")
do("Controls", 220, 40, "quiet", lambda: get("global zen_mode"))
do("Controls", 300, 40, "auto rotate", lambda: get("system accelerometer_rotation"), "turn")
time.sleep(4)
print("auto rotate a little later:", get("system accelerometer_rotation"))
shot("turn-later")
do("Controls", 60, 130, "Wi-Fi", front, "wifi")
do("Levels", 155, 33, "media to 25", volume)
do("Levels", 245, 33, "media to 75", volume, "volume")
do("Levels", 200, 159, "brightness to 50", lambda: get("system screen_brightness"))
do("Alarm", 134, 135, "5 minutes", front, "timer")
do("Alarm", 230, 75, "alarms", front)
shell("am force-stop com.google.android.deskclock")
# the others, and what they look like when something isn't allowed
layout("Facts", "Apps", "Battery", "Spectrum", "Steps")
time.sleep(3)
shot("facts-page")
press("Save", wait=2, must=False)
p = placed()
home()
time.sleep(3)
shot("facts")
do("Steps", 200, 60, "steps", front, "steps")
do("Battery", 200, 60, "battery", front, "battery")

for k, x, y in ((5, 60, 130), (7, 220, 130), (8, 300, 130)):
    do("Apps", x, y, f"app {k}", front, f"app-{k}")
# another app in the last place, from the skin's own menu in the app
view = page()
x, y = in_app(*at(p["Apps"], 180, 90), view)
shell(f"input swipe {x} {y} {x} {y} 900")
time.sleep(1.5)
shot("apps-menu")
press("Change app 8", wait=5)
time.sleep(1.5)
shot("apps-pick")
press("Contacts|Clock", wait=5)
time.sleep(3)
shot("apps-picked")
print("App8 is", re.findall(r"App8=.*", shell(f"cat /data/data/{APP}/files/Skins/Drizzle/Apps/Apps.ini")))

# in a widget
start()
press("Widgets")
before = ids()
press("Add")
time.sleep(2)
pin()
i = [i for i in ids() if i not in before][0]
a, b, c, d = on_home("Tap to add skins")
shell(f"input swipe {(a + c) // 2} {(b + d) // 2} {(a + c) // 2} {(b + d) // 2} 900")
time.sleep(1.5)
drag(((a + c) // 2, d - 2), ((a + c) // 2, size[1] * 0.72, 0.6), hold=0.3)
shell("input keyevent BACK")
time.sleep(1)
on_home("Tap to add skins")
press("Tap to add skins")
time.sleep(3)
press("Skins")
time.sleep(3)
tick("Drizzle", "Controls", "Levels", "Apps")
shell("input keyevent BACK")
time.sleep(2)
press("Fit this widget.*", wait=2, must=False)
shot("widget-page")
press("Save")
time.sleep(2)
k = {n.split("\\")[-1].lower(): v for n, v in places(i)["skins"].items()}


def there(skin, x, y, what, look, name=None):
    a = on_home(r"Controls.*")
    sx, sy, sz = k[skin.lower()]
    was = look()
    tap(int(a[0] + sx + x * sz / 100), int(a[1] + sy + y * sz / 100))
    time.sleep(2.5)
    print(f"widget: {skin}: {what}: {was} -> {look()}")
    if name:
        shot(name)


shell("settings put global zen_mode 0")
there("Controls", 300, 40, "auto rotate", lambda: get("system accelerometer_rotation"))
there("Controls", 60, 40, "flashlight", torch, "widget")
there("Controls", 60, 40, "flashlight", torch)
there("Controls", 140, 130, "Bluetooth", front)
there("Levels", 245, 33, "media to 75", volume)
there("Levels", 180, 33, "media to 40", volume, "widget-2")
there("Apps", 220, 40, "app 3", front)
start(".ui.LogActivity")
shot("log")
print("log:", [n["text"] for n in screen() if n.get("text")][:80])
crashes()
