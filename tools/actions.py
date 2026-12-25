"""What !Android has the phone do, tapped in a skin, and what Android says about it afterwards.
On the home screen a few of them, and with the word app all of them on the app's page."""
import sys
from homescreen import *

print(adb("install", "-r", apk, check=True))
adb("root")
time.sleep(3)
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
prefs = lambda k: (lambda: shell(f"settings get system {k}").strip())
volume = lambda: re.search(r"STREAM_MUSIC:.*?streamVolume:(\d+)", shell("dumpsys audio"), re.S).group(1)
front = lambda: "".join(re.findall(r"topResumedActivity=\S+ \S+ (\S+)", shell("dumpsys activity activities"))[:1])
torch = lambda: "".join(re.findall(r"[Tt]orch.*", shell("dumpsys media.camera"))[:3])
does = [("VolumeMedia 100", volume), ("VolumeMedia -30", volume), ("Ringer Vibrate", lambda: "".join(re.findall(r"- mode \(external\) = \w+", shell("dumpsys audio"))[:1])), ("Ringer Silent", front), ("DoNotDisturb Toggle", lambda: shell("settings get global zen_mode").strip()),
        ("Brightness 40", front), ("AutoRotate On", prefs("accelerometer_rotation")), ("ScreenTimeout 120", prefs("screen_off_timeout")), ("Flashlight Toggle", torch), ("Vibrate 100", lambda: "\n".join(re.findall(r".*drizzle.*", shell("dumpsys vibrator_manager"))[-1:])),
        ('Message "Tea is ready"', front), ('Speak "Hello"', front), ("Settings Battery", front), ("Wifi", front), ("App Chrome", front), ('Alarm 7:30 "Get up"', front), ("Timer 300 Tea", front), ("Camera", front), ("Dial 123", front), ("Sms 123 Hello", front), ("Map Berlin", front), ("Share Hello", front), ("Fly", front)]
ini = "[Rainmeter]\nUpdate=1000\n[Measure]\nMeasure=Plugin\nPlugin=Android\nAndroidType=VolumeMedia\n[S]\nFontSize=11\nFontColor=255,255,255\nSolidColor=60,80,110\nAntiAlias=1\nStringAlign=CenterCenter\nW=170\nH=36\n"
for i, (n, _) in enumerate(does):
    act = f"[!CommandMeasure Measure \"\"\"{n}\"\"\"]" if i % 2 else f"[!Android {n}]"
    ini += f"[B{i}]\nMeter=String\nMeterStyle=S\nText={n}\nX={90 + 180 * (i % 2)}\nY={24 + 44 * (i // 2)}\nLeftMouseUpAction={act}\n"
there = f"/data/data/{APP}/files/Skins/Do"
shell(f"mkdir -p {there}/It")
open("/tmp/it.ini", "w").write(ini)
adb("push", "/tmp/it.ini", there + "/It/It.ini")
# a few of them for the home screen, where Android is stricter
few = [("VolumeMedia 20", volume), ("VolumeMedia 80", volume), ("Flashlight Toggle", torch), ("Vibrate 150", does[9][1]), ('Message "Tea is ready"', front), ("Settings Battery", front), ("App Chrome", front), ("Brightness 60", front)]
ini = ini[:ini.index("[B0]")] + "".join(f"[B{i}]\nMeter=String\nMeterStyle=S\nText={n}\nX={90 + 180 * (i % 2)}\nY={24 + 44 * (i // 2)}\nLeftMouseUpAction=[!Android {n}]\n" for i, (n, _) in enumerate(few))
shell(f"mkdir -p {there}/Few")
open("/tmp/few.ini", "w").write(ini)
adb("push", "/tmp/few.ini", there + "/Few/Few.ini")
owner = shell(f"stat -c %u:%g /data/data/{APP}").strip()
shell(f"chown -R {owner} /data/data/{APP}/files; restorecon -R /data/data/{APP}/files")
start()
press("Fit this screen.*", must=False)
press("Layouts")
press("New empty layout")
shell("input text Do")
time.sleep(1)
press("OK")
press("Skins")
time.sleep(3)
tick("Do", "It")
shell("input keyevent BACK")
time.sleep(2)
press("Fit this screen.*", wait=4, must=False)
time.sleep(1)
shot("do")
view = bounds(find("The screen"))
p = json.loads(kept()["layout"])[0]


def do(k):
    z = p["zoom"] / 100
    tap(*in_app(p["x"] * size[0] + (90 + 180 * (k % 2)) * z, p["y"] * size[1] + (24 + 44 * (k // 2)) * z, view))
    time.sleep(2)


for allowed in (False, True) if "app" in sys.argv else ():
    if allowed:
        shell(f"cmd notification allow_dnd {APP}; appops set {APP} WRITE_SETTINGS allow")
    for k, (n, look) in enumerate(does):
        if allowed and k not in (3, 4, 5, 6, 7):
            continue
        do(k)
        print(("allowed: " if allowed else "") + n, "->", look())
        name = f"do-{'allowed-' if allowed else ''}{k:02d}"
        shot(name)
        if APP + "/.ui.WallpaperActivity" not in front():
            start()
            time.sleep(1)
            press("Cancel", wait=1, must=False)
print("brightness:", prefs("screen_brightness")())
start(".ui.LogActivity")
shot("do-log")
print("log:", [n["text"] for n in screen() if n.get("text")])


def round_(where, at):
    for k, (n, look) in enumerate(few):
        x, y, z = at()
        tap(int(x + (90 + 180 * (k % 2)) * z), int(y + (24 + 44 * (k // 2)) * z))
        time.sleep(1)
        shot(f"few-{where}-{k}")
        print(f"{where}: {n} ->", look())
        if n in ("Settings Battery", "Brightness 60"):
            time.sleep(3)
            shot(f"few-{where}-{k}-later")
            print("     ", [w["text"] for w in screen() if w.get("text")][:6])
    # its banner would take the next taps
    shell("am force-stop com.google.android.deskclock")


# behind the home screen, without and with what lets a wallpaper open apps
shell("input keyevent BACK")
time.sleep(2)
start()
press("Layouts")
press("New empty layout")
shell("input text Few")
time.sleep(1)
press("OK")
press("Skins")
time.sleep(3)
tick("Do", "Few")
shell("input keyevent BACK")
time.sleep(2)
press("Fit this screen.*", wait=4, must=False)
time.sleep(1)
p = json.loads(kept()["layout"])[0]
z = p["zoom"] / 100
drag(in_app(p["x"] * size[0] + 180 * z, p["y"] * size[1] + 3 * z, view), (*in_app(p["x"] * size[0] + 180 * z, 0.35 * size[1], view), 0.3), hold=0.1)
shot("few-page")
press("Set wallpaper")
time.sleep(5)
press("(?i)Set wallpaper|Set as wallpaper|Apply")
time.sleep(2)
press("(?i)(Set )?home screen", wait=5, must=False)
time.sleep(4)
start()
press("Save", wait=2, must=False)
p = json.loads(kept()["layout"])[0]


def wall():
    home()
    return p["x"] * size[0], p["y"] * size[1], p["zoom"] / 100


round_("wallpaper", wall)
shell(f"appops set {APP} SYSTEM_ALERT_WINDOW allow")
round_("wallpaper-allowed", wall)
shell(f"appops set {APP} SYSTEM_ALERT_WINDOW default")
start()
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
tick("Do", "Few")
shell("input keyevent BACK")
time.sleep(2)
press("Fit this widget.*", wait=2, must=False)
press("Save")
time.sleep(2)
i = [i for i in ids() if i not in before][0]
sx, sy, sz = list(places(i)["skins"].values())[0]


def widget():
    a = on_home("Few")
    return a[0] + sx, a[1] + sy, sz / 100


round_("widget", widget)
start(".ui.LogActivity")
shot("few-log")
print("log:", [n["text"] for n in screen() if n["text"]][:60])
crashes()
