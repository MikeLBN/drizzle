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
press("Add")
time.sleep(2)
pin()
at = on_home("Tap to add skins")
if at:
    a, b, c, d = at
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
tick("Test", "Keys")
press("Test, folder")
tick("Drizzle", "Music")
shell("input keyevent BACK")
for _ in range(3):
    time.sleep(2)
    press("Not now", wait=2, must=False)
    press("Fit this widget.*", wait=2, must=False)
shot("page")
press("Save|Done", wait=2, must=False)
i = ids()[-1]
k = {n.split("\\")[-1]: v for n, v in places(i)["skins"].items()}
at = on_home(".*Keys.*")
print("on the home screen:", at, k)
shot("home")
wrong = []


def button(skin, name, off=(0, 0)):
    """The middle of a button of the skin, or a place next to it."""
    if skin == "keys":
        n = [r[0] for r in rows].index(name)
        x, y = 90 + 180 * (n % 2), 190 + 70 * (n // 2)
    else:
        x, y = {"PLAYPAUSE": 178, "NEXT": 214, "BACK": 142}[name], 98
    sx, sy, z = k[skin]
    return int(at[0] + sx + x * z / 100 + off[0]), int(at[1] + sy + y * z / 100 + off[1])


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


def check(state, skin, name, off=(0, 0)):
    """Taps, and tells whether what plays is another than before."""
    if name != "LOUDER" and not playing()[0]:
        print("Chrome is gone")
        chrome()
        on_home(".*Keys.*")
    was = playing()
    shell("input tap %d %d" % button(skin, name, off))
    time.sleep(2.5)
    now = playing()
    of = {"PLAYPAUSE": lambda p: p[0] and p[0][0], "NEXT": lambda p: p[0] and p[0][2], "BACK": lambda p: p[0] and p[0][2], "LOUDER": lambda p: p[1] and p[1][1], "QUIETER": lambda p: p[1] and p[1][1]}[name]
    good = of(was) != of(now)
    print("ok   " if good else "WRONG", state, skin, name, off if any(off) else "", of(was), "->", of(now))
    if not good:
        wrong.append((state, skin, name))
        shot("wrong-%d" % len(wrong))


def pid(): return shell(f"pidof {APP}").strip()


def round_(state, dead):
    """Each button once, and once with the app ended before each tap."""
    for skin in ("keys", "music"):
        for on in (True, False):
            for name in ("PLAYPAUSE", "NEXT"):
                plays(on)
                if dead:
                    shell(f"kill -9 {pid()}")
                    time.sleep(1.5)
                    if pid():
                        print("(Android started it again at once)")
                check(f"{state}, {'ended' if dead else 'there'}, {'playing' if on else 'paused'}", skin, name)
    plays(True)
    for name in ("QUIETER", "LOUDER"):
        if dead:
            shell(f"kill -9 {pid()}")
            time.sleep(1.5)
        check(f"{state}, {'ended' if dead else 'there'}", "keys", name)


def pace(name):
    start()
    press("Widgets")
    time.sleep(2)
    if not find(name):
        press("Live|Once a minute")
        press(name)
        time.sleep(1)
    on_home(".*Keys.*")


for access in (False, True):
    if access:
        shell(f"cmd notification allow_listener {APP}/app.drizzle.phone.MusicAccess")
        time.sleep(2)
        start()
        time.sleep(2)
        on_home(".*Keys.*")
        time.sleep(2)
        shot("home-access")
    for p in ("Live", "Once a minute"):
        pace(p)
        state = ("access" if access else "no access") + ", " + p
        round_(state, False)
        round_(state, True)
# a while after the last use
print("a minute without the app")
plays(True)
time.sleep(65)
check("access, Once a minute, after a minute", "keys", "PLAYPAUSE")
time.sleep(0.5)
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
on_home(".*Keys.*")
round_("wallpaper, Once a minute", False)
# next to a button, as a finger does
for skin in ("keys", "music"):
    check("next to it", skin, "PLAYPAUSE", (0, 45))
print("audio:", shell(f"dumpsys audio | grep -i hardening | grep {APP} | tail -5"))
print(f"WRONG: {len(wrong)}", *wrong, sep="\n  ")
crashes()
print("log:", *[l[:200] for l in shell("logcat -d").splitlines() if re.search(r"Background activity|MediaSession.*drizzle|drizzle.*(denied|not allowed)", l)][-15:], sep="\n  ")
