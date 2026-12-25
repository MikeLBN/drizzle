"""A bar of media buttons the way suites for Windows have it, Meter=Button with mouse actions, on the home screen as the wallpaper and
in a widget: first with the version before, then with this one."""
from homescreen import *
from player import *


def ring(path, inside):
    """A round button on nothing, three times next to each other, as Rainmeter wants it."""
    w, h, rows_ = 192, 64, bytearray()
    for y in range(h):
        rows_ += b"\0"
        for x in range(w):
            u = x % 64
            r = math.hypot(u - 31.5, y - 31.5)
            on = 27 < r < 31 or inside(u, y)
            rows_ += bytes((255, 255, 255, 255 if on else 0))
    part = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    open(path, "wb").write(b"\x89PNG\r\n\x1a\n" + part(b"IHDR", struct.pack(">2I5B", w, h, 8, 6, 0, 0, 0)) + part(b"IDAT", zlib.compress(bytes(rows_))) + part(b"IEND", b""))


ini = """[Rainmeter]
MouseLeaveAction=[!delay 150][!HideFade]
MouseScrollUpAction=!CommandMeasure "MeasureMediaKey" "VolumeUp"
MouseScrollDownAction=!CommandMeasure "MeasureMediaKey" "VolumeDown"
MiddleMouseUpAction=[!Refresh]
Update=-1

[MeasureMediaKey]
Measure=MediaKey

[ButtonBack]
Meter=Button
ButtonImage=#@#/img/prev.png
LeftMouseUpAction=!CommandMeasure "MeasureMediaKey" "PrevTrack"

[ButtonPlay]
Meter=Button
ButtonImage=#@#/img/play
x=78r
LeftMouseUpAction=!CommandMeasure "MeasureMediaKey" "PlayPause"
RightMouseUpAction=!CommandMeasure "MeasureMediaKey" "Stop"
DynamicVariables=1

[ButtonNext]
Meter=Button
ButtonImage=#@#/img/next.png
x=78r
LeftMouseUpAction=!CommandMeasure "MeasureMediaKey" "NextTrack"
"""
print("Android", shell("getprop ro.build.version.release").strip())
new_apk = apk
print(adb("install", "-r", old, check=True))
adb("root")
time.sleep(3)
adb("reverse", "tcp:8123", "tcp:8123")
shell("echo 'chrome --disable-fre --no-default-browser-check --no-first-run --disable-notifications' > /data/local/tmp/chrome-command-line")
shell("am set-debug-app --persistent com.android.chrome")
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
there = f"/data/data/{APP}/files/Skins/Bar"
shell(f"mkdir -p {there}/Buttons {there}/@Resources/img")
open("/tmp/bar.ini", "w").write(ini)
adb("push", "/tmp/bar.ini", there + "/Buttons/Buttons.ini")
for n, inside in {"prev": lambda x, y: 22 < x < 40 and abs(y - 32) < (x - 22) * 0.6, "play": lambda x, y: 24 < x < 42 and abs(y - 32) < (42 - x) * 0.6, "next": lambda x, y: 24 < x < 42 and abs(y - 32) < (42 - x) * 0.6}.items():
    ring(f"/tmp/{n}.png", inside)
    adb("push", f"/tmp/{n}.png", f"{there}/@Resources/img/{n}.png")
owner = shell(f"stat -c %u:%g /data/data/{APP}").strip()
shell(f"chown -R {owner} /data/data/{APP}/files; restorecon -R /data/data/{APP}/files")
chrome()

# as the wallpaper, in the middle of the screen
start()
press("Fit this screen.*", must=False)
press("Layouts")
press("New empty layout")
shell("input text Bar")
time.sleep(1)
press("OK")
press("Skins")
time.sleep(3)
tick("Bar", "Buttons")
shell("input keyevent BACK")
time.sleep(2)
press("Fit this screen.*", wait=4, must=False)
time.sleep(1)


def bar(): return json.loads(kept()["layout"])[0]


p, z = bar(), bar()["zoom"] / 100
a = in_app(p["x"] * size[0] + 32 * z, p["y"] * size[1] + 5 * z)
drag(a, (*in_app(p["x"] * size[0] + 32 * z, 0.55 * size[1]), 0.3), hold=0.1)
shot("bar-page")
press("Set wallpaper")
time.sleep(5)
press("(?i)Set wallpaper|Set as wallpaper|Apply")
time.sleep(2)
press("(?i)(Set )?home screen", wait=5, must=False)
time.sleep(4)
start()
press("Save", wait=2, must=False)
p = bar()
print("on the wallpaper at", p)
# and in a widget, on a page of its own
press("Widgets")
before = ids()
press("Add")
time.sleep(2)
pin()
if not find("Layouts"):
    on_home("Tap to add skins")
    press("Tap to add skins")
    time.sleep(3)
press("Skins")
time.sleep(3)
tick("Bar", "Buttons")
shell("input keyevent BACK")
time.sleep(2)
press("Fit this widget.*", wait=2, must=False)
press("Save")
time.sleep(2)
i = [i for i in ids() if i not in before][0]
sx, sy, sz = list(places(i)["skins"].values())[0]


def go(where):
    if where == "widget":
        a = on_home("Buttons")
        return a[0] + sx, a[1] + sy, sz / 100
    home()
    return p["x"] * size[0], p["y"] * size[1], p["zoom"] / 100


def tries(version):
    good = 0
    for access in (False, True):
        shell(f"cmd notification {'allow' if access else 'disallow'}_listener {APP}/app.drizzle.phone.MusicAccess")
        time.sleep(2)
        for where in ("wallpaper", "widget"):
            x, y, z = go(where)
            if not access:
                shot(f"bar-{where}")
            for k, name in ((1, "play"), (1, "play"), (2, "next"), (0, "prev")):
                if not playing()[0]:
                    chrome()
                    x, y, z = go(where)
                was = playing()[0]
                tap(int(x + (32 + 78 * k) * z), int(y + 32 * z))
                time.sleep(1.5)
                now = playing()[0]
                does = was and now and (was[0] != now[0] if name == "play" else was[2] != now[2])
                good += bool(does)
                print("ok   " if does else "WRONG", version, where, "with access" if access else "without", name, was, "->", now)
    print(f"{version}: {good} of 16")
    start(".ui.LogActivity")
    shot("bar-log-" + version)


tries("before")
print(adb("install", "-r", new_apk))
time.sleep(8)
tries("now")
crashes()
