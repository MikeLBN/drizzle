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


def kept():
    m = re.search(r'<string name="widgets">(.*?)</string>', shell("cat /data/data/app.drizzle/shared_prefs/drizzle.xml").replace("&quot;", '"'))
    return m and m.group(1)


start()
press("Fit this screen.*", must=False)
add("Clock")
home()
shot("home-clock")
add("Weather")
add("System")
home()
print("widgets:", kept())
time.sleep(5)
shot("home")
time.sleep(1)
shot("home-2")
print("notices:", [l.strip() for l in shell("dumpsys notification --noredact").splitlines() if "pkg=app.drizzle" in l][:3])
used("live", 20)

# taps: the clock changes between 24 and 12 hours, the weather asks for a city
nodes = screen()
print("home:", [(n.get("content-desc"), n["bounds"]) for n in nodes if n.get("content-desc")])
c = find("Clock", nodes)
if c:
    a, b, d, e = map(int, re.findall(r"\d+", c["bounds"]))
    shell(f"input tap {a + (d - a) * 6 // 10} {b + (e - b) * 35 // 100}")
    time.sleep(2)
    shot("tapped-clock")
w = find("Weather", nodes)
if w:
    a, b, d, e = map(int, re.findall(r"\d+", w["bounds"]))
    shell(f"input tap {a + (d - a) * 75 // 100} {b + (e - b) * 35 // 100}")
    time.sleep(3)
    shot("tapped-weather")
    if press("OK", wait=3, must=False) or True:
        shell("input text Lisbon")
        press("OK", wait=3, must=False)
time.sleep(8)
home()
shot("home-tapped")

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
for s in ("Clock", "Weather", "System"):
    press(s)
    press("Once a minute")
    shot("page-" + s.lower())
    press("Done")
home()
used("once a minute", 70)
shot("home-minute")
print("clock:", shell("date"))
print(shell("dumpsys alarm | grep -A3 'app.drizzle.MINUTE' | head -8"))
shell(f"am kill {APP}")
time.sleep(1)
print("ended:", spent())
time.sleep(65)
print("a minute later:", spent())
shot("home-ended")

# live again, then an update of the app and a restart of the phone
start(".ui.SettingsActivity")
press("Clock")
press("Live")
press("Done")
home()
print("live again:", running())
print(adb("install", "-r", apk))
time.sleep(8)
print("after an update:", running(), kept())
shot("home-updated")
adb("reboot")
time.sleep(20)
subprocess.run(["timeout", "150", "bash", "-c", 'adb wait-for-device; until [ "$(timeout 10 adb shell getprop sys.boot_completed | tr -d "\\r")" = 1 ]; do sleep 2; done'])
time.sleep(25)
adb("root")
time.sleep(3)
shell("wm dismiss-keyguard")
home()
print("after a restart:", running(), kept())
shot("home-restarted")
time.sleep(1)
shot("home-restarted-2")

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
home()
time.sleep(3)
shot("home-wallpaper")
used("with the wallpaper", 15)
time.sleep(60)
print("a minute later:", running())

# one's skin is gone
shell("mv /data/data/app.drizzle/files/Skins/Drizzle/System /data/data/app.drizzle/files/Skins/System-away")
time.sleep(70)
shot("home-missing")
shell("mv /data/data/app.drizzle/files/Skins/System-away /data/data/app.drizzle/files/Skins/Drizzle/System")
time.sleep(65)
shot("home-back")
start(".ui.LogActivity")
shot("widgets-log")
print("log:", [n["text"] for n in screen() if n.get("text")])
print([l for l in shell("logcat -d -s AndroidRuntime:E").splitlines()[-20:]])
