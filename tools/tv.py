"""Installs an APK on the connected Android TV or its emulator and uses it with nothing but the keys of a remote."""
from device import *


def key(k, wait=0.6): shell(f"input keyevent {k}"); time.sleep(wait)


def named(n): return n.get("text") or n.get("content-desc")


def go(text, tries=45):
    """Moves the focus with the arrows until it is on something, then presses OK."""
    been = []
    for i in range(tries):
        nodes = screen()
        to = find(text, nodes)
        now = [n for n in nodes if n.get("focused") == "true" and n["bounds"] != "[0,0][1920,1080]"]
        at = now[-1] if now else None
        if at and re.search("GridView|ListView", at["class"]):
            at = next((n for n in nodes if n.get("selected") == "true"), None)
        if to and at:
            (x, y), (tx, ty) = middle(at), middle(to)
            a, b, c, d = bounds(at)
            # on it, or on the row it is in
            if at["bounds"] == to["bounds"] or named(at) and named(at) == named(to) or d - b < 170 and a <= tx <= c and b <= ty <= d:
                key("DPAD_CENTER", 2)
                return
            # up and down between the same two: to the side first
            stray = at["bounds"] in been and abs(tx - x) > 24
            been.append(at["bounds"])
            if abs(ty - y) > 24 and not stray:
                key("DPAD_DOWN" if ty > y else "DPAD_UP")
            else:
                key("DPAD_RIGHT" if tx > x else "DPAD_LEFT")
        else:
            key("DPAD_DOWN")
    shot("stuck")
    print("not reached:", text, [(named(n), n["bounds"], n.get("focused"), n.get("selected"), n["class"]) for n in screen() if named(n) or n.get("focused") == "true"])
    sys.exit(1)


def focus(): print("focus on:", [named(n) or n["class"] for n in screen() if n.get("focused") == "true"])


print(adb("install", "-r", apk, check=True))
photos = pictures(5)
shell("mkdir -p /sdcard/Pictures/Holiday")
for p in photos[:4]:
    adb("push", p, "/sdcard/Pictures/Holiday/")
shell("content call --uri content://media --method scan_volume --arg external_primary")
start(".ui.MainActivity")
time.sleep(2)
shot("tv-home")
start()
shot("tv-start")
go("(?i)Fit this screen.*")
time.sleep(2)
shot("tv")
for i in range(4):
    key("DPAD_DOWN")
shot("tv-focus")
go("Skins")
time.sleep(4)
shot("tv-skins")
key("BACK", 2)
go("Layouts")
time.sleep(1)
shot("tv-layouts")
key("BACK", 2)
go("Settings")
time.sleep(2)
shot("tv-settings")
key("BACK", 2)
# the gallery, and a skin from it
start(".ui.MainActivity")
go(r"\d+ skins")
time.sleep(6)
shot("tv-gallery")
focus()
go("Alarm")
time.sleep(2)
shot("tv-gallery-skin")
go("Add to the .*")
time.sleep(3)
shot("tv-gallery-added")
print("after it:", [named(n) for n in screen() if named(n)])
key("BACK", 1)
key("BACK", 1)
go("(?i)Don't save")
start()
time.sleep(20)
shot("tv-rest")
key("DPAD_DOWN", 2)
go("Background")
focus()
shot("tv-background")
# the app's own landscapes, one after the other
go("Landscapes")
time.sleep(1)
shot("tv-landscapes")
go("Change: .*")
go("10 seconds")
go("Done")
shell("settings put secure screensaver_components app.drizzle/.ui.Saver")
shell("settings put secure screensaver_enabled 1")
shell("service call dreams 1")
time.sleep(5)
for i in range(5):
    shot(f"tv-landscape-{i}")
    time.sleep(9)
key("BACK", 2)
start()
go("Background")
go("Slideshow")
time.sleep(2)
shot("tv-permission")
print("asked:", [named(n) for n in screen() if named(n)])
go("(?i)Allow all|Allow")
time.sleep(3)
shot("tv-storage")
go("Pictures, folder")
time.sleep(2)
go("Holiday, folder")
time.sleep(3)
shot("tv-folder")
go("Use")
time.sleep(4)
shot("tv-slideshow")
go("Shuffle")
focus()
go("Shuffle")
focus()
go("Change: .*")
go("10 seconds")
go("Done")
time.sleep(2)
adb("push", photos[4], "/sdcard/Pictures/Holiday/zz-new.png")
adb("root")
time.sleep(4)

# as the screensaver, the way the wiki says it
shell("settings put secure screensaver_components app.drizzle/.ui.Saver")
shell("settings put secure screensaver_enabled 1")
shell("logcat -c")
print(shell("service call dreams 1"))
time.sleep(5)
print(shell("dumpsys dreams")[:1500])
print("in front:", [l for l in shell("dumpsys window").splitlines() if "mCurrentFocus" in l])
for i in range(7):
    shot(f"tv-saver-{i}")
    time.sleep(8)
print("new one:", shell("content query --uri content://media/external/file --projection _data:media_type --where \"_data like '%zz-new%'\""))
print(shell("cat /data/data/app.drizzle/shared_prefs/drizzle.xml")[:3000])
print([l for l in shell("logcat -d -s AndroidRuntime:E").splitlines()[-20:]])
