"""Things that skins for Windows do, tried on a phone: a visualizer for what is playing, right clicks, programs, and what the update check says."""
from homescreen import *
from player import *

RATE = 22050
with wave.open("/tmp/song.wav", "wb") as f:
    f.setnchannels(1), f.setsampwidth(2), f.setframerate(RATE)
    # low, middle and high tones, each beating at its own pace, and not loud
    f.writeframes(b"".join(struct.pack("<h", int(1500 * sum(a * math.sin(2 * math.pi * h * i / RATE) * (0.5 + 0.5 * math.sin(2 * math.pi * p * i / RATE)) for h, p, a in ((90, 2, 1), (900, 1.3, 0.7), (6000, 0.7, 0.4))))) for i in range(RATE * 20)))

bars = 24
sound = """[Rainmeter]
Update=33
[Sound]
Measure=Plugin
Plugin=AudioLevel
FFTSize=2048
FFTOverlap=1024
FFTAttack=20
FFTDecay=200
Bands=%d
FreqMin=40
FreqMax=12000
Sensitivity=45
[Loud]
Measure=Plugin
Plugin=AudioLevel
Parent=Sound
Type=RMS
[Back]
Meter=Image
SolidColor=20,26,36
W=350
H=200
[Bar]
BarColor=120,190,255
BarOrientation=Vertical
Y=10
W=10
H=150
[Text]
Meter=String
MeasureName=Loud
Percentual=1
Text=Loud: %%1%%
X=10
Y=170
FontColor=255,255,255
AntiAlias=1
""" % bars
for i in range(bars):
    sound += f"[B{i}]\nMeasure=Plugin\nPlugin=AudioLevel\nParent=Sound\nType=Band\nBandIdx={i}\n[M{i}]\nMeter=Bar\nMeterStyle=Bar\nMeasureName=B{i}\nX={10 + 14 * i}\n"
ways = """[Rainmeter]
Update=1000
RightMouseUpAction=[!SetVariable Last "right on the skin"][!Update]
[Variables]
Last=nothing
@Include=#@#..\\@Resources\\more.inc
[Where]
Measure=String
String=%USERPROFILE%
[Back]
Meter=Image
SolidColor=60,40,70
W=350
H=200
ToolTipText=A tip that a mouse would show
[Text]
Meter=String
MeasureName=Where
Text=#FromFile##CRLF#%1#CRLF#last: #Last#
DynamicVariables=1
FontSize=12
FontColor=255,255,255
AntiAlias=1
X=10
Y=5
[Calc]
Meter=String
Text=Browser
FontSize=13
FontColor=255,255,255
SolidColor=110,80,120
X=10
Y=140
W=150
H=45
LeftMouseUpAction=["C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe" "https://example.com"]
[Right]
Meter=String
Text=Right only
FontSize=13
FontColor=255,255,255
SolidColor=110,80,120
X=180
Y=140
W=150
H=45
RightMouseUpAction=[!SetVariable Last "right on the button"][!Update]
"""
install()
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
there = f"/data/data/{APP}/files/Skins/Try"
shell(f"mkdir -p {there}/Sound {there}/Ways {there}/@Resources")
for name, text in {"Sound/Sound.ini": sound, "Ways/Ways.ini": ways, "@Resources/more.inc": "[Variables]\nFromFile=read from an included file\n"}.items():
    open("/tmp/skin", "w").write(text)
    adb("push", "/tmp/skin", f"{there}/{name}")
owner = shell(f"stat -c %u:%g /data/data/{APP}").strip()
shell(f"chown -R {owner} /data/data/{APP}/files; restorecon -R /data/data/{APP}/files")
chrome()
start()
press("Fit this screen.*", must=False)
press("Layouts")
press("New empty layout")
shell("input text Try")
time.sleep(1)
press("OK")
press("Skins")
time.sleep(3)
tick("Try", "Sound", "Ways")
shell("input keyevent BACK")
time.sleep(2)
for _ in range(2):
    press("Fit this screen.*", wait=4, must=False)
time.sleep(1)
shot("ways-asks")
print("asks:", [n["text"] for n in screen() if n.get("text")])
press("Allow", wait=4)
time.sleep(2)
shot("ways-android")
print("Android asks:", [n["text"] for n in screen() if n.get("text")])
press("While using the app", wait=5, must=False)
time.sleep(3)
print("Chrome plays:", playing())
for i in range(3):
    shot(f"ways-sound-{i}")
    time.sleep(0.4)
view = bounds(find("The screen"))
at = {p["config"].split("\\")[-1]: p for p in json.loads(kept()["layout"])}


def on_skin(x, y):
    p, z = at["Ways"], at["Ways"]["zoom"] / 100
    return in_app(p["x"] * size[0] + x * z, p["y"] * size[1] + y * z, view)


tap(*on_skin(250, 160))
shot("ways-right")
x, y = on_skin(60, 60)
shell(f"input swipe {x} {y} {x} {y} 1200")
time.sleep(2)
shot("ways-menu")
print("menu:", [n["text"] for n in screen() if n.get("text")])
press("Right.*click.*|Right.*", wait=3, must=False)
shot("ways-menu-right")
tap(*on_skin(60, 160))
time.sleep(3)
print("in front after chrome.exe:", re.findall(r"topResumedActivity=.*", shell("dumpsys activity activities")))
shot("ways-calculator")

# behind the home screen
start()
press("Set wallpaper")
time.sleep(5)
press("(?i)Set wallpaper|Set as wallpaper|Apply")
time.sleep(2)
press("(?i)(Set )?home screen", wait=5, must=False)
time.sleep(3)
home()
time.sleep(2)
for i in range(3):
    shot(f"ways-home-{i}")
    time.sleep(0.4)
shell("input keyevent MEDIA_STOP")
time.sleep(3)
print("Chrome:", playing())
shot("ways-home-silent")

# the update check, against the real releases
start()
press("Settings")
for _ in range(8):
    if find("Check for updates|Install Drizzle.*"):
        break
    shell(f"input swipe 500 1800 500 700 300")
    time.sleep(1)
n = find("Check for updates|Install Drizzle.*")
shell("input tap %d %d" % middle(n))
time.sleep(0.2)
shot("update-asking")
time.sleep(5)
shot("update-found")
print("update:", [n["text"] for n in screen() if n.get("text")])
n = find("Install")
if n:
    shell("input tap %d %d" % middle(n))
    for i in range(3):
        shot(f"update-loading-{i}")
    time.sleep(10)
    shot("update-android")
    print("then:", [n["text"] for n in screen() if n.get("text")])
    if press("Settings", wait=3, must=False):
        time.sleep(3)
        for n in screen():
            if n.get("checkable") == "true":
                tap(*middle(n))
                break
        shell("input keyevent BACK")
        time.sleep(3)
        shot("update-allowed")
    if press("(?i)update|install", wait=5, must=False):
        time.sleep(12)
        shot("update-end")
        print("at the end:", [n["text"] for n in screen() if n.get("text")])
start(".ui.LogActivity")
shot("ways-log")
print("log:", [n["text"] for n in screen() if n.get("text")])
crashes()
