"""Installs an APK on the connected Android phone or emulator, puts skins on its home screen as widgets, and keeps screenshots."""
from device import *

print(adb("install", "-r", apk, check=True))
shell("cmd alarm set-timezone America/New_York")
adb("root")
time.sleep(3)
size = list(map(int, re.findall(r"\d+", shell("wm size"))[-2:]))


def running(): return "WidgetService" in shell(f"dumpsys activity services {APP}")


def home(): shell("input keyevent HOME"); time.sleep(2)


def spent():
    """What the app used of the processor so far, in seconds."""
    pid = shell(f"pidof {APP}").strip()
    f = shell(f"cat /proc/{pid}/stat").rsplit(")", 1)[-1].split() if pid else []
    return (pid, (int(f[11]) + int(f[12])) / 100) if f else (pid, 0)


def used(name, seconds):
    a = spent()
    time.sleep(seconds)
    b = spent()
    print(f"{name}: {(b[1] - a[1]) / seconds * 100:.1f} % of one core, process {a[0]} {b[0]}, service {running()}")


def choose(skin):
    for _ in range(12):
        n = find(skin)
        if n:
            tap(*middle(n))
            return time.sleep(3)
        shell(f"input swipe {size[0] // 2} {size[1] * 7 // 10} {size[0] // 2} {size[1] * 4 // 10} 600")
        time.sleep(1)
    shot("stuck")
    print("not in the list:", skin, [n["text"] for n in screen() if n.get("text")])


def add(skin):
    start(".ui.SettingsActivity")
    press("Add a widget")
    time.sleep(2)
    shot("add-" + skin.lower())
    press("(?i)Add to home screen|Add automatically|Add")
    time.sleep(3)
    if not find("Once a minute"):
        print("its page didn't open by itself")
        home()
        press("Tap to choose a skin")
        time.sleep(3)
    time.sleep(3)
    shot("choose-" + skin.lower())
    choose(skin)


def on_home(name):
    """Goes to the page of the home screen that has it, and tells where it is."""
    home()
    for _ in range(6):
        n = find(name)
        if n:
            return list(map(int, re.findall(r"\d+", n["bounds"])))
        shell(f"input swipe {size[0] * 9 // 10} {size[1] // 2} {size[0] // 10} {size[1] // 2} 200")
        time.sleep(1.5)
    print("not on the home screen:", name)


def drag(*points):
    """Holds the first point, then moves through the others, each a place and how long to stay there."""
    x, y = points[0]
    c = f"input motionevent DOWN {x} {y}; sleep 1.2"
    for i in range(1, len(points)):
        nx, ny, wait = points[i]
        for k in range(1, 9):
            c += f"; input motionevent MOVE {x + (nx - x) * k // 8} {y + (ny - y) * k // 8}"
        c += f"; sleep {wait}"
        x, y = nx, ny
    shell(c + f"; input motionevent UP {x} {y}")
    time.sleep(2)


def kept():
    m = re.search(r'<string name="widgets">(.*?)</string>', shell("cat /data/data/app.drizzle/shared_prefs/drizzle.xml").replace("&quot;", '"'))
    return m and m.group(1)


start()
press("Fit this screen.*", must=False)
for name in ("Clock", "Weather", "System"):
    add(name)
print("widgets:", kept())

# from the page each got to one page, and as wide as the screen
w = size[0]
row = 293
top = 223
for i, name in enumerate(("Clock", "Weather", "System")):
    at = on_home(name)
    print(name, at)
    if not at:
        continue
    a, b, c, d = at
    if i > 0:
        goal = [None, top + 2 * row, top + 4 * row][i]
        pages = []
        drag((a + 200, b + 200), (a + 260, b + 260, 0.5), (4, 900, 1.2), (a + 200, goal + 150, 1.5))
        shot(f"moved-{i}")
        shell("input keyevent BACK")
        at = on_home(name)
        print("now", at)
        a, b, c, d = at or (a, b, c, d)
    shell(f"input swipe {a + 200} {b + 150} {a + 200} {b + 150} 900")
    time.sleep(1.5)
    shot("held-" + name.lower())
    print("held:", [(n.get("text"), n.get("content-desc"), n["bounds"]) for n in screen() if n.get("content-desc") or n.get("text")])
    drag((c - 4, (b + d) // 2), (w - 30, (b + d) // 2, 0.4))
    shell("input keyevent BACK")
    time.sleep(1)
    shot("sized-" + name.lower())

# taps: the weather asks for a city, the clock changes between 24 and 12 hours
at = on_home("Weather")
if at:
    a, b, c, d = at
    tap((a + c) // 2, (b + d) // 2)
    time.sleep(3)
    shot("tapped-weather")
    shell("input text Lisbon")
    press("OK", wait=3, must=False)
    time.sleep(10)
on_home("Clock")
shot("home")
time.sleep(1)
shot("home-2")
print("notices:", [l.strip() for l in shell("dumpsys notification --noredact").splitlines() if "pkg=app.drizzle" in l][:3])
used("live", 20)
at = on_home("Clock")
if at:
    a, b, c, d = at
    print("clock", at)
    for part in (55, 65, 75):
        shell(f"input tap {a + (c - a) * part // 100} {(b + d) // 2 - 60}")
        time.sleep(1.5)
        shot(f"tapped-clock-{part}")
    # the pencil of a widget that is held
    shell(f"input swipe {a + 200} {b + 150} {a + 200} {b + 150} 900")
    time.sleep(1.5)
    n = find("(?i).*(settings|reconfigure|edit).*")
    print("pencil:", n and (n["content-desc"], n["bounds"]))
    if n:
        tap(*middle(n))
        time.sleep(3)
        shot("pencil")
        press("Network", wait=5, must=False)
        on_home("Network")
        shot("home-other")

# the screen off
shell("input keyevent SLEEP")
time.sleep(3)
used("screen off", 30)
shell("input keyevent WAKEUP")
shell("wm dismiss-keyguard")
time.sleep(3)
shot("home-after-off")

# once a minute
start(".ui.SettingsActivity")
shot("settings-widgets")
for s in ("Network|Clock", "Weather", "System"):
    press(s)
    press("Once a minute")
    shot("page-" + s[:5].lower())
    press("Done")
on_home("Weather")
used("once a minute", 70)
shot("home-minute")
print(shell("dumpsys alarm | grep -A3 'app.drizzle.MINUTE' | head -8"))
shell(f"am kill {APP}")
time.sleep(1)
print("ended:", spent())
on_home("Weather")
time.sleep(65)
print("a minute later:", spent())
shot("home-ended")

# live again, then an update of the app and a restart of the phone
start(".ui.SettingsActivity")
press("Network|Clock")
press("Live")
press("Done")
home()
print("live again:", running())
print(adb("install", "-r", apk))
time.sleep(8)
print("after an update:", running(), kept())
on_home("Weather")
time.sleep(62)
shot("home-updated")
# as the wallpaper too: then nothing else has to keep the app running
start()
press("Set wallpaper", must=False)
time.sleep(4)
shot("set-wallpaper")
press("(?i)Set wallpaper|Set", must=False)
time.sleep(2)
shot("set-where")
press("(?i)Home screen", wait=5, must=False)
time.sleep(4)
on_home("Weather")
time.sleep(3)
shot("home-wallpaper")
used("with the wallpaper", 15)
time.sleep(60)
print("a minute later:", running())

# one's skin is gone
shell("mv /data/data/app.drizzle/files/Skins/Drizzle/System /data/data/app.drizzle/files/Skins/System-away")
time.sleep(66)
on_home("Weather")
shot("home-missing")
shell("mv /data/data/app.drizzle/files/Skins/System-away /data/data/app.drizzle/files/Skins/Drizzle/System")
time.sleep(62)
shot("home-back")

# the home screen's own list of widgets
home()
shell(f"input swipe {w // 2} 1450 {w // 2} 1450 1200")
time.sleep(1.5)
shot("home-menu")
press("Widgets", wait=5, must=False)
time.sleep(3)
shell("input text Drizzle") if press("Search", wait=5, must=False) else None
time.sleep(3)
shot("widget-list")
press("Drizzle.*", wait=4, must=False)
time.sleep(2)
shot("widget-list-open")
start(".ui.LogActivity")
shot("widgets-log")
print("log:", [n["text"] for n in screen() if n.get("text")])
print([l for l in shell("logcat -d -s AndroidRuntime:E").splitlines()[-20:]])
