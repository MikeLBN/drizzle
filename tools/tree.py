"""The folders of a suite in the gallery, with only the skins that ship: from Home, and on the page of the wallpaper."""
from homescreen import *

print(adb("install", "-r", apk, check=True))
adb("root")
time.sleep(3)
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
words = lambda: [n["text"] for n in screen() if n.get("text")]
down = lambda: (shell(f"input swipe {size[0] // 2} {size[1] * 4 // 5} {size[0] // 2} {size[1] * 2 // 5} 900"), time.sleep(1.5))


def to(name):
    for _ in range(14):
        n = find(name)
        if n and bounds(n)[3] < size[1] * 0.75:
            return tap(*middle(n))
        down()
    print("not found:", name, words())


start()
press("Fit this screen.*", must=False)
start(".ui.MainActivity")
press("Home", wait=3, must=False)
press(r"\d+ skins")
time.sleep(4)
press("Drizzle, .* skins, open")
time.sleep(1)
shot("tree-top")
print("top:", words())
to("NET, .* skins, open")
time.sleep(1)
down()
time.sleep(4)
shot("tree-folders")
print("folders:", words())
start()
press("Skins")
time.sleep(5)
press("Loaded, .* skins, open")
time.sleep(1)
shot("tree-wallpaper")
to("NET, .* skins, folded")
time.sleep(4)
shot("tree-wallpaper-folders")
print("on the wallpaper's page:", words())
crashes()
