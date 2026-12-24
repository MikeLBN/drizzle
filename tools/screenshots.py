"""Installs an APK on the connected Android phone or emulator, uses it through its own buttons, and keeps screenshots."""
from device import *

print(adb("install", "-r", apk, check=True))
# the phone's own clock and the city in the weather skin agree
shell("cmd alarm set-timezone America/New_York")
print([l for l in shell("pm list packages").split() if re.search("music|media|player|chrome", l)])
shell("settings put secure immersive_mode_confirmations confirmed")

# right after installing
start()
shot("first-start")
press("Fit this screen.*")
time.sleep(3)
shot("histogram")
shell("input swipe 540 485 540 485 1200")      # hold the processor skin
time.sleep(2)
shot("menu")
print("menu:", [n["text"] for n in screen() if n.get("text")])
shell("input keyevent BACK")
time.sleep(1)

press("Skins")
time.sleep(4)
shot("skins")
size = list(map(int, re.findall(r"\d+", shell("wm size"))[-2:]))
print("size", size)

# an empty layout, then the skins of the suite Drizzle, each ticked in the list
shell("input keyevent BACK")
press("Layouts")
press("New empty layout")
shell("input text Drizzle")
time.sleep(1)
press("OK|Save|Done")
press("Skins")
press("Drizzle, folder|Drizzle")
for s in ("Clock", "Weather", "Music", "System", "Network", "Note"):
    if not find(s + r"\.ini"):
        press(s + ", folder|" + s)
    for _ in range(4):
        if find(s + r"\.ini"):
            break
        shell(f"input swipe {size[0] // 2} {size[1] * 3 // 4} {size[0] // 2} {size[1] // 2}")
        time.sleep(1)
    press(s + r"\.ini")
shot("skins-drizzle")
shell("input keyevent BACK")
time.sleep(1)
press("Fit this screen.*", must=False)
press("Allow", wait=6, must=False)     # music info: Android's own page opens
shot("access")
shell("cmd notification allow_listener app.drizzle/app.drizzle.phone.MusicAccess")
start()
time.sleep(3)
shot("drizzle-empty")

# the city, typed in after a tap on the weather
adb("root")
time.sleep(3)
prefs = shell("cat /data/data/app.drizzle/shared_prefs/drizzle.xml").replace("&quot;", '"')
layout = json.loads(re.search(r'<string name="layout">(.*?)</string>', prefs).group(1))
print(layout)
for p in layout:
    if p["config"].endswith("Weather"):
        tap(int(p["x"] * size[0] + 180 * p["zoom"] / 100), int(p["y"] * size[1] + 75 * p["zoom"] / 100) + 0)
time.sleep(2)
shot("ask")
shell("input text New%sYork")
time.sleep(1)
press("OK|Save|Done")
time.sleep(15)
shot("drizzle")
start(".ui.SettingsActivity")
shot("settings")
shell("input keyevent BACK")
start(".ui.LogActivity")
shot("log")
shell("input keyevent BACK")
start()
press("Skins")
press("Clock, folder|Clock")
press(r"About Clock\.ini")
press("Edit")
time.sleep(3)
shot("editor")

# the background: a picture from the gallery, then a folder as a slideshow
photos = pictures(5)
shell("mkdir -p /sdcard/Pictures/Holiday")
for p in photos[:4]:
    adb("push", p, "/sdcard/Pictures/Holiday/")
shell("content call --uri content://media --method scan_volume --arg external_primary")
start()
press("Background")
press("Pictures")
time.sleep(4)
shot("gallery")
photo = [n for n in screen() if re.match("Photo", n.get("content-desc", ""))]
print("in the gallery:", [n["content-desc"] for n in photo])
for n in photo[:3]:
    tap(*middle(n))
press(r"Add.*|Done")
time.sleep(4)
shot("background-picture")
press("Slideshow")
time.sleep(1)
shot("pictures-permission")
press("Allow all|Allow")
time.sleep(3)
shot("folder-storage")
press("Pictures, folder")
time.sleep(2)
press("Holiday, folder")
time.sleep(3)
shot("folder-pictures")
press("Use this folder")
time.sleep(4)
shot("background-slideshow")
press("Change: .*")
press("10 seconds")
press("Done")


def slide():
    time.sleep(1)
    return json.loads(re.search(r'<string name="back">(.*?)</string>', shell("cat /data/data/app.drizzle/shared_prefs/drizzle.xml").replace("&quot;", '"')).group(1))


print("slideshow:", slide())
adb("push", photos[4], "/sdcard/Pictures/Holiday/zz-new.png")
new = lambda: shell("content query --uri content://media/external/file --projection _data:media_type --where \"_data like '%zz-new%'\"")
print("new one:", new())
press("Background")
press("Next")
time.sleep(2)
press("Done")
print("new one:", new())
for i in range(6):
    time.sleep(9)
    shot(f"slide-{i}")
shell("mv /sdcard/Pictures/Holiday /sdcard/Pictures/Away")
time.sleep(25)
press("Background")
time.sleep(1)
shot("folder-away")
press("Done")
shell("mv /sdcard/Pictures/Away /sdcard/Pictures/Holiday")
start(".ui.LogActivity")
shot("slideshow-log")
shell("input keyevent BACK")

# another folder with skins, the way a person adds it
shell("mkdir -p /sdcard/Skins/Mine/Word && printf '[Rainmeter]\\nUpdate=1000\\n[M]\\nMeter=String\\nText=From the folder\\nFontSize=20\\nFontColor=255,255,255' > /sdcard/Skins/Mine/Word/Word.ini")
shell("appops set app.drizzle MANAGE_EXTERNAL_STORAGE allow")
shell("logcat -c")
start()
press("Skins")
press("Folders")
press("Add a folder")
press("Internal storage")
press("Skins/")
press("Use this folder")
time.sleep(3)
shot("folder-added")
if not find(r"Word\.ini"):
    if not find("Word"):
        press("Mine, folder|Mine")
    press("Word, folder|Word")
press(r"Word\.ini")
shell("input keyevent BACK")
time.sleep(3)
shot("folder-skin")
start(".ui.LogActivity")
shot("folder-log")
print([l for l in shell("logcat -d -s AndroidRuntime:E").splitlines()[-20:]])
