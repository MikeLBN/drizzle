"""What !Android has the phone do, tapped in a skin, and what Android says about it afterwards."""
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


for allowed in (False, True):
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
crashes()
