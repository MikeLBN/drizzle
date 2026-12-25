"""Puts an area for skins on the home screen as a widget, the way a person would, and keeps screenshots."""
from device import *

size = None


def home(): shell("input keyevent HOME"); time.sleep(2)


def on_home(name):
    """Goes to the page of the home screen that has a widget, and tells where it is."""
    home()
    for _ in range(6):
        n = find(name)
        if n:
            return bounds(n)
        shell(f"input swipe {size[0] * 9 // 10} {size[1] // 2} {size[0] // 10} {size[1] // 2} 200")
        time.sleep(1.5)
    print("not on the home screen:", name, [n["text"] or n["content-desc"] for n in screen() if n["text"] or n["content-desc"]])


def drag(*points, hold=1.2):
    """Holds the first point, then moves through the others, each a place and how long to stay there."""
    x, y = map(int, points[0])
    c = f"input motionevent DOWN {x} {y}; sleep {hold}"
    for nx, ny, wait in points[1:]:
        for k in range(1, 9):
            c += f"; input motionevent MOVE {int(x + (nx - x) * k // 8)} {int(y + (ny - y) * k // 8)}"
        c += f"; sleep {wait}"
        x, y = int(nx), int(ny)
    shell(c + f"; input motionevent UP {x} {y}")
    time.sleep(2)


def ids(): return sorted(int(x) for x in re.findall(r"widget(\d+)\.xml", shell(f"ls /data/data/{APP}/shared_prefs")))


def places(i):
    a = json.loads(kept(f"widget{i}")["arranged"])["each"]
    print(f"widget {i}:", a)
    return a[0]


def pin():
    press("(?i)Add to home screen|Add automatically|Add")
    time.sleep(4)


adb("install", "-r", old or apk, check=True)
shell("cmd alarm set-timezone America/New_York")
adb("root")
time.sleep(3)
size = list(map(int, re.findall(r"\d+", shell("wm size"))[-2:]))
start()
press("Fit this screen.*", must=False)

if old:
    # a widget of 1.0.64, which has one skin and fits it in
    start(".ui.SettingsActivity")
    press("Add a widget")
    time.sleep(2)
    pin()
    if not find("Once a minute"):
        home()
        press("Tap to choose a skin")
        time.sleep(3)
    press("Clock")
    time.sleep(3)
    print("before the update:", on_home("Clock"), kept().get("widgets"))
    shot("old-widget")
    print(adb("install", "-r", apk))
    time.sleep(8)
    print("after it:", on_home("Clock"), ids())
    shot("old-widget-updated")
    places(ids()[0])

# a new one, first empty and made as big as wanted
start()
press("Widgets")
time.sleep(2)
shot("widgets-first")
press("Add")
time.sleep(2)
shot("widget-pin")
before = ids()
pin()
shot("widget-empty")
new = [i for i in ids() if i not in before]
print("new:", new, "page:", bool(find("Layouts")))
at = on_home("Tap to add skins")
print("empty at", at)
shot("home-empty")
if at:
    a, b, c, d = at
    shell(f"input swipe {(a + c) // 2} {(b + d) // 2} {(a + c) // 2} {(b + d) // 2} 900")
    time.sleep(1.5)
    shot("home-held")
    drag(((a + c) // 2, d - 2), ((a + c) // 2, size[1] * 0.72, 0.6), hold=0.3)
    shell("input keyevent BACK")
    time.sleep(1)
    at = on_home("Tap to add skins")
    print("bigger:", at)
    press("Tap to add skins")
    time.sleep(3)

shell(f"cmd notification allow_listener {APP}/app.drizzle.phone.MusicAccess")
# skins, put in and arranged as on the wallpaper
press("Skins")
time.sleep(3)
tick("Drizzle", "Clock", "Weather", "Music", "System", "Network")
shot("widget-skins")
shell("input keyevent BACK")
time.sleep(3)
shot("widget-fit")
press("Fit this widget.*", wait=5, must=False)
time.sleep(1)
i = new[0] if new else ids()[-1]
p = places(i)
shot("widget-page")
view = bounds(find("The widget"))
print("view", view, "area", p["w"], p["h"])
ox, oy = (view[0] + view[2] - p["w"]) // 2, (view[1] + view[3] - p["h"]) // 2
k = {n.split("\\")[-1]: v for n, v in p["skins"].items()}


def box(n):
    x, y, z = k[n]
    w, h = {"clock": (360, 132), "weather": (360, 176), "music": (360, 132), "system": (360, 112), "network": (360, 110)}[n]
    return ox + x, oy + y, w * z / 100, h * z / 100


def move(n, x, y):
    bx, by, w, h = box(n)
    if abs(bx - ox - x) + abs(by - oy - y) < 4:
        return tap(int(bx + 40), int(by + 30))      # there already, and holding it would open its menu
    drag((bx + 40, by + 30), (ox + x + 40, oy + y + 30, 0.4), hold=0.1)
    k.update({m.split("\\")[-1]: v for m, v in places(i)["skins"].items()})


def resize(n, zoom):
    """With the dot at the corner of the one that was touched last."""
    x, y, w, h = box(n)
    f = zoom / k[n][2]
    drag((x + w + 6, y + h + 6), (x + w * f, y + h * f, 0.4), hold=0.1)
    k.update({m.split("\\")[-1]: v for m, v in places(i)["skins"].items()})


# some big, some small, next to each other and below each other
tap(int(box("system")[0] + 40), int(box("system")[1] + 30))
resize("system", 103)
move("system", 592, 48)
shot("widget-moving")
move("network", 487, 703)
resize("network", 132)
move("music", 0, 703)
resize("music", 132)
move("clock", 0, 0)
resize("clock", 160)
move("weather", 0, 223)
resize("weather", 267)
shot("widget-sized")
x, y, w, h = box("weather")
shell(f"input swipe {int(x + 60)} {int(y + 20)} {int(x + 60)} {int(y + 20)} 1000")
time.sleep(2)
shot("widget-menu")
print("menu:", [n["text"] for n in screen() if n.get("text")])
press("Size: .*")
time.sleep(1)
shot("widget-size")
shell("input keyevent BACK")
time.sleep(1)
press("Background")
time.sleep(1)
shot("widget-background")
press("Done")
shot("widget-arranged")
shell("input keyevent BACK")
time.sleep(2)
names = r"Clock, Weather, .*|.*Network.*"
at = on_home(names)
time.sleep(2)
shot("home-area")
print("area on the home screen:", at)

# taps: each reaches its own skin
if at:
    k = {n.split("\\")[-1]: v for n, v in places(i)["skins"].items()}
    ox, oy = at[0], at[1]
    x, y, w, h = box("weather")
    tap(int(x + w / 2), int(y + h / 2))
    time.sleep(3)
    shot("tapped-weather")
    shell("input text New%sYork")
    press("OK", wait=3, must=False)
    time.sleep(12)
    at = on_home(names)
    x, y, w, h = box("clock")
    tap(int(x + w * 0.62), int(y + h * 0.35))
    time.sleep(3)
    shot("home-tapped")

    # another size: the skins stay as they are
    was = places(i)["skins"]
    a, b, c, d = at
    shell(f"input swipe {(a + c) // 2} {b + 30} {(a + c) // 2} {b + 30} 900")
    time.sleep(1.5)
    shot("home-area-held")
    drag(((a + c) // 2, d - 2), ((a + c) // 2, d - 330, 0.6), hold=0.3)
    home()
    print("smaller:", on_home(names))
    shot("home-smaller")
    now = places(i)["skins"]
    print("the skins stay:", now == was)
    press(names)
    a, b, c, d = on_home(names)
    shell(f"input swipe {(a + c) // 2} {b + 30} {(a + c) // 2} {b + 30} 900")
    time.sleep(1.5)
    n = find("(?i).*(settings|reconfigure|edit).*")
    print("pencil:", n and (n["content-desc"], n["bounds"]))
    if n:
        tap(*middle(n))
        time.sleep(3)
        shot("widget-smaller")
        shell("input keyevent BACK")
    home()
    on_home(names)
    shell(f"input swipe {(a + c) // 2} {b + 30} {(a + c) // 2} {b + 30} 900")
    time.sleep(1.5)
    drag(((a + c) // 2, d - 2), ((a + c) // 2, d + 330, 0.6), hold=0.3)
    home()
    print("as before:", on_home(names))
    shot("home-again")

# all of them in the app
start()
press("Widgets")
time.sleep(3)
shot("widgets")
press("Live")
time.sleep(1)
shot("widgets-pace")
press("Once a minute")
time.sleep(1)
start()
press("Settings")
time.sleep(1)
shot("settings")
# an update of the app and the screen off and on
print(adb("install", "-r", apk))
time.sleep(8)
print("after another update:", places(i))
shell("input keyevent SLEEP")
time.sleep(5)
shell("input keyevent WAKEUP")
shell("wm dismiss-keyguard")
time.sleep(4)
on_home(names)
shot("home-after")
crashes()
