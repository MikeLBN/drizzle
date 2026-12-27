"""A widget's page has it where it is on the home screen, on the same piece of the wallpaper. The pictures are to be laid on each other."""
from homescreen import *

print(adb("install", "-r", apk, check=True))
adb("root")
time.sleep(3)
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
start()
press("Fit this screen.*", must=False)


def add(*skins):
    start(".ui.MainActivity")
    press("Home", wait=3, must=False)
    press(r"\d+ skins")
    time.sleep(4)
    press("Drizzle, .* skins, folded", wait=3, must=False)
    press(skins[0])
    press("Add to a widget")
    press("A new widget", wait=3, must=False)
    time.sleep(2)
    pin()
    press("Fit this widget.*", wait=5, must=False)
    press("Save")
    time.sleep(2)


def look(name, skin):
    """The home screen and the page, both with where the widget is."""
    at = on_home(skin)
    print(name, "on the home screen:", at)
    tap(at[0] + 4, at[3] - 4)
    home()
    on_home(skin)
    shot(f"{name}-home")
    start(".ui.MainActivity")
    press("Widgets")
    press(skin)
    time.sleep(3)
    shot(f"{name}-page")
    i = {n: kept(f"widget{n}") for n in ids()}
    print({n: {k: v for k, v in d.items() if k.startswith("lies")} for n, d in i.items()})
    if find("Hide buttons"):
        press("Hide buttons")
        time.sleep(4)
        shot(f"{name}-bare")
        shell("input keyevent BACK")
        time.sleep(1)
    shell("input keyevent BACK")
    time.sleep(1)


add("Clock")
start(".ui.MainActivity")
press("Widgets")
press("Clock")
time.sleep(2)
shot("before")
print("before a tap:", [n["text"] for n in screen() if n.get("text")][:9])
look("clock", "Clock")
# a bigger one, down to the dock and up to the top
add("Weather")
at = on_home("Weather")
for grip, to in (((at[0] + at[2]) // 2, at[3] - 2), 0.86), (((at[0] + at[2]) // 2, at[1] + 2), 0.05):
    a, b, c, d = on_home("Weather")
    grip = ((a + c) // 2, d - 2 if to > 0.5 else b + 2)
    shell(f"input swipe {(a + c) // 2} {(b + d) // 2} {(a + c) // 2} {(b + d) // 2} 900")
    time.sleep(1.5)
    drag(grip, (grip[0], size[1] * to, 0.6), hold=0.3)
    shell("input keyevent BACK")
    time.sleep(1)
    look("tall" if to < 0.5 else "low", "Weather")
print(shell("dumpsys window | grep -i -E 'wallpaper(X|Offset|Zoom|Scale)|mLastWallpaper' | head"))
# on another page of the home screen the wallpaper may lie elsewhere
crashes()
