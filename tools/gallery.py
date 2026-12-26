"""The gallery of skins: from Home to it, and skins from there onto the wallpaper, into a new widget and into one that is there."""
from homescreen import *

print(adb("install", "-r", apk, check=True))
shell("cmd alarm set-timezone America/New_York; settings put system screen_off_timeout 1800000")
adb("root")
time.sleep(3)
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])


def layout(file="drizzle"): return [p["config"].split("\\")[-1] for p in json.loads(kept(file).get("layout", "[]"))]
def words(): return [n["text"] for n in screen() if n.get("text")]


def gallery(name=None):
    """Opens it from Home, and finds a skin in it."""
    start(".ui.MainActivity")
    press("Home", wait=3, must=False)
    press(r"\d+ skins")
    time.sleep(5)
    if name:
        press("Find a skin")
        shell(f"input text {name}")
        time.sleep(2)
        shell("input keyevent BACK")        # the keyboard
        time.sleep(1)
        tap(*middle([n for n in screen() if n.get("text") == name and "EditText" not in n["class"]][-1]))
        time.sleep(2)


# the wallpaper as it is at first
start()
press("Fit this screen.*", must=False)
time.sleep(2)
press("Set wallpaper")
time.sleep(5)
press("(?i)Set wallpaper|Set as wallpaper|Apply")
time.sleep(2)
press("(?i)(Set )?home screen", wait=5, must=False)
time.sleep(4)

start(".ui.MainActivity")
time.sleep(2)
shot("home")
press(r"\d+ skins")
time.sleep(8)
shot("gallery")
print("gallery:", words())
for i in range(2):
    shell(f"input swipe {size[0] // 2} {size[1] * 8 // 10} {size[0] // 2} {size[1] * 3 // 10} 600")
    time.sleep(5)
    shot(f"gallery-{i + 2}")

# onto the wallpaper, where it waits for Save
before = layout()
gallery("Weather")
shot("gallery-skin")
print("skin:", words())
press("Add to the wallpaper")
time.sleep(3)
print("asks:", words())
shot("wallpaper-asks")
press("Fit this screen.*", wait=3, must=False)
time.sleep(2)
shot("wallpaper-added")
home()
time.sleep(2)
shot("home-before-save")
start()
time.sleep(1)
shot("wallpaper-waits")
press("Save")
time.sleep(1)
print("on the wallpaper:", before, "->", layout())
home()
time.sleep(2)
shot("home-after-save")

# into a new widget
gallery("Levels")
press("Add to a widget")
time.sleep(3)
shot("widget-pin")
old = ids()
pin()
shot("widget-new")
print("new widget:", words())
press("Save")
time.sleep(2)
new = [i for i in ids() if i not in old]
print("new:", new, layout(f"widget{new[0]}") if new else "none")
print("at", on_home("Levels"))
shot("home-widget")

# and into that one
gallery("Alarm")
press("Add to a widget")
time.sleep(2)
shot("widget-choose")
print("widgets:", words())
press("Levels")
time.sleep(3)
shot("widget-full")
press("(?i)Make all smaller.*")
shot("widget-added")
print("page:", words())
press("Save")
time.sleep(2)
print("in it:", layout(f"widget{new[0]}") if new else "none")
print("at", on_home("Levels, Alarm"))
shot("home-widget-two")
gallery()
shot("gallery-where")
print("where:", words())
gallery("Clock")
press("Edit")
time.sleep(3)
shot("gallery-edit")
shell("input keyevent BACK")
time.sleep(2)
print("back in it:", words())
shell("wm user-rotation lock 1")
time.sleep(5)
shot("gallery-sideways")
start(".ui.LogActivity")
print("log:", words()[:40])
crashes()
