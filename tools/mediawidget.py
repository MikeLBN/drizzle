"""The media buttons of skins in a widget, tapped on the home screen itself, in every state the app can be in."""
from homescreen import *
from player import *

print("Android", shell("getprop ro.build.version.release").strip(), shell("getprop ro.build.version.sdk").strip())
install()
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
keys()
chrome()
start()
press("Fit this screen.*", must=False)
press("Widgets")
# a widget for each, so that neither is in the way of the other
which = {}
for suite, skin in (("Test", "Keys"), ("Drizzle", "Music")):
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
    tick(suite, skin)
    shell("input keyevent BACK")
    for _ in range(2):
        time.sleep(2)
        press("Not now", wait=2, must=False)
        press("Fit this widget.*", wait=2, must=False)
    shot("page-" + skin.lower())
    press("Save")
    time.sleep(2)
    which[skin.lower()] = [i for i in ids() if i not in before][0]
    start()
    press("Widgets")
    time.sleep(2)
k = {n: list(places(i)["skins"].values())[0] for n, i in which.items()}
at, now_on = {}, None
print("skins:", k)


def go(skin, always=False):
    """To the page of the home screen that has the widget."""
    global now_on
    if now_on != skin or always:
        at[skin] = on_home(skin.capitalize())
        now_on = skin


for n in k:
    go(n)
    shot("home-" + n)
wrong = []


def button(skin, name, off=(0, 0)):
    """The middle of a button of the skin, or a place next to it."""
    if skin == "keys":
        n = [r[0] for r in rows].index(name)
        x, y = 90 + 180 * (n % 2), 190 + 70 * (n // 2)
    else:
        x, y = {"PLAYPAUSE": 178, "NEXT": 214, "BACK": 142}[name], 98
    sx, sy, z = k[skin]
    return int(at[skin][0] + sx + x * z / 100 + off[0]), int(at[skin][1] + sy + y * z / 100 + off[1])


def plays(on):
    """Has the player playing or paused, without Drizzle."""
    for _ in range(3):
        p = playing()[0]
        if p and (p[0] in ("3", "PLAYING")) == on:
            return True
        shell("cmd media_session dispatch " + ("play" if on else "pause"))
        time.sleep(2)
    print("the player doesn't", playing())
    return False


def check(state, skin, name, off=(0, 0), press_for=0):
    """Taps, and tells whether what plays is another than before."""
    if name != "LOUDER" and not playing()[0]:
        print("Chrome is gone")
        chrome()
        go(skin, True)
    go(skin)
    was = playing()
    x, y = button(skin, name, off)
    shell(f"input swipe {x} {y} {x} {y} {press_for}" if press_for else f"input tap {x} {y}")
    time.sleep(2.5)
    now = playing()
    of = {"PLAYPAUSE": lambda p: p[0] and p[0][0], "NEXT": lambda p: p[0] and p[0][2], "BACK": lambda p: p[0] and p[0][2], "LOUDER": lambda p: p[1] and p[1][1], "QUIETER": lambda p: p[1] and p[1][1]}[name]
    good = of(was) != of(now)
    print("ok   " if good else "WRONG", state, skin, name, off if any(off) else "", press_for or "", of(was), "->", of(now))
    if not good:
        wrong.append((state, skin, name))
        shot("wrong-%d" % len(wrong))
        front = shell("dumpsys activity activities | grep -m1 topResumedActivity").strip()
        print("     in front:", front)
        print("     ", *[l[:230] for l in shell("logcat -d -t 400").splitlines() if re.search(r"MediaSession|AudioHard|app\.drizzle|MediaKey", l)][-8:], sep="\n      ")
        if "auncher" not in front:
            go(skin, True)
    return good


def pid(): return shell(f"pidof {APP}").strip()


def round_(state, dead):
    """Each button, also with the app ended before each tap."""
    state += ", ended" if dead else ", there"
    for skin in ("keys", "music"):
        go(skin)
        for on, name in ((True, "PLAYPAUSE"), (False, "PLAYPAUSE"), (True, "NEXT")):
            plays(on)
            if dead:
                shell(f"kill -9 {pid()}")
                time.sleep(1.5)
            check(f"{state}, {'playing' if on else 'paused'}", skin, name)
    plays(True)
    for name in ("QUIETER", "LOUDER"):
        if dead:
            shell(f"kill -9 {pid()}")
            time.sleep(1.5)
        check(state, "keys", name)


def pace(name):
    start()
    press("Widgets")
    time.sleep(2)
    if not find(name):
        press("Live|Once a minute")
        press(name)
        time.sleep(1)
        # the other one
        if find("Live" if name != "Live" else "Once a minute"):
            press("Live" if name != "Live" else "Once a minute")
            press(name)
            time.sleep(1)
    go("keys", True)


for access in (False, True):
    if access:
        shell(f"cmd notification allow_listener {APP}/app.drizzle.phone.MusicAccess")
        time.sleep(2)
        go("music", True)
        time.sleep(3)
        # both rest between the minutes now, and show it all the same
        shot("home-access")
        shell("cmd media_session dispatch pause")
        time.sleep(1.5)
        shot("home-access-paused")
        plays(True)
    for p in ("Live", "Once a minute"):
        pace(p)
        state = ("access" if access else "no access") + ", " + p
        round_(state, False)
        round_(state, True)
        # a finger stays longer than a machine, also while the widget changes
        good = 0
        for ms in (120, 250, 330, 120, 250, 330):
            good += check(state + ", finger", "music", "PLAYPAUSE", press_for=ms)
        print("with a finger:", good, "of 6")
# a while after the last use
print("a minute without the app")
plays(True)
time.sleep(65)
check("access, Once a minute, after a minute", "keys", "PLAYPAUSE")
time.sleep(0.5)
time.sleep(1.5)
shot("home-paused")
check("access, Once a minute, after a minute", "music", "PLAYPAUSE")
shot("home-playing")
# as the wallpaper too
start()
press("Set wallpaper")
time.sleep(5)
press("(?i)Set wallpaper|Set as wallpaper|Apply")
time.sleep(2)
press("(?i)(Set )?home screen", wait=5, must=False)
time.sleep(4)
go("keys", True)
round_("wallpaper, Once a minute", False)
# next to a button, as a finger does
check("next to it", "music", "PLAYPAUSE", (0, 45))
print("audio:", shell(f"dumpsys audio | grep -i hardening | grep {APP} | tail -5"))
print(f"WRONG: {len(wrong)}", *wrong, sep="\n  ")
crashes()
print("log:", *[l[:200] for l in shell("logcat -d").splitlines() if re.search(r"Background activity|MediaSession.*drizzle|drizzle.*(denied|not allowed)", l)][-15:], sep="\n  ")
