"""Shows every AndroidType of the wiki's page in skins, sets what the emulator can set, and looks whether the skins say so."""
import datetime, os, tempfile
from homescreen import *

print(adb("install", "-r", apk, check=True))
adb("root")
time.sleep(3)
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
page = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../wiki/Phone-data.md")).read()
types = re.findall(r"^\| `(\w+)` \|", page, re.M)
print(len(types), "values")

# three skins, so that all of it is readable
folder = tempfile.mkdtemp()
parts = [types[i::3] for i in range(3)]
for i, part in enumerate(parts):
    ini = "[Rainmeter]\nUpdate=1000\n[S]\nFontSize=8\nFontColor=255,255,255\nAntiAlias=1\nSolidColor=20,26,36\nW=230\nH=17\nClipString=1\nX=0\nY=17r\n"
    for t in part:
        ini += f"[M{t}]\nMeasure=Plugin\nPlugin=Android\nAndroidType={t}\n"
    ini += "[Tick]\nMeasure=Calc\nFormula=Counter % 5\nIfCondition=Tick = 0\nIfTrueAction=" + "".join(f'[!Log "{t} = [M{t}] ([M{t}:])" Notice]' for t in part) + "\nDynamicVariables=1\n"
    for k, t in enumerate(part):
        ini += f"[T{t}]\nMeter=String\nMeterStyle=S\nMeasureName=M{t}\nNumOfDecimals=1\nText={t}  %1\n" + ("Y=0\n" if k == 0 else "")
    os.makedirs(f"{folder}/Phone data/Part {i + 1}")
    open(f"{folder}/Phone data/Part {i + 1}/Part {i + 1}.ini", "w").write(ini)
start()
press("Fit this screen.*", must=False)
shell(f"mkdir -p /data/data/{APP}/files/Skins")
adb("push", f"{folder}/Phone data", f"/data/data/{APP}/files/Skins/")
owner = shell(f"stat -c %u:%g /data/data/{APP}").strip()
shell(f"chown -R {owner} /data/data/{APP}/files; restorecon -R /data/data/{APP}/files")

# what the emulator can pretend
for c in ("power ac off", "power status discharging", "power capacity 55", "sensor set light 250", "sensor set pressure 1004", "sensor set temperature 21.5", "sensor set humidity 44",
          "sensor set acceleration 0:9.81:0", "gsm signal-profile 3"):
    print(c, adb("emu", *c.split()).strip())
for c in ("svc nfc enable", "cmd media_session volume --stream 3 --set 5", "settings put system screen_off_timeout 1800000", "settings put system font_scale 1.0", "cmd uimode night yes",
          "am start -a android.intent.action.SET_ALARM --ei android.intent.extra.alarm.HOUR 7 --ei android.intent.extra.alarm.MINUTES 30 --ez android.intent.extra.alarm.SKIP_UI true"):
    print(c, shell(c).strip()[:200])
time.sleep(4)
shell("settings put secure location_mode 3; dumpsys battery set level 55")

shell(f"am force-stop {APP}")
start()
press("Fit this screen.*", wait=3, must=False)
press("Layouts")
press("New empty layout")
shell("input text Phone")
time.sleep(1)
press("OK")
press("Skins")
time.sleep(3)
tick("Phone data", "Part 1", "Part 2", "Part 3")
shell("input keyevent BACK")
time.sleep(2)
for _ in range(6):
    # it asks once for each permission, then how big the skins should be
    t = [n["text"] for n in screen() if n.get("text")]
    if find("(?i)Count your steps\\?|Show Bluetooth devices\\?"):
        print("asks:", t)
        shot("asks-steps" if find("(?i)Count your steps\\?") else "asks-bluetooth")
        press("(?i)Allow|Continue|Yes")
        time.sleep(2)
        shot("android-asks-" + str(_))
        print("Android asks:", [n["text"] for n in screen() if n.get("text")])
        press("(?i)Allow", must=False)
        time.sleep(1)
    elif not press("(?i)Fit this screen.*", wait=2, must=False) and not press("(?i)Its own pixels.*", wait=1, must=False):
        break
time.sleep(8)
shot("phone-data")
start(".ui.LogActivity")
time.sleep(2)
shot("phone-data-log")


def read():
    """The values as the skins wrote them into Drizzle's log."""
    v = {}
    for l in shell(f"cat /data/data/{APP}/files/*.log /data/data/{APP}/files/*/*.log 2>/dev/null").splitlines():
        m = re.search(r"\b(\w+) = (.*) \((.*?)\)", l)
        if m and m[1] in types:
            v[m[1]] = (m[2], m[3])
    return v


start(".ui.SettingsActivity")
for _ in range(9):
    if find("Log to a file"):
        break
    shell(f"input swipe {size[0] // 2} {size[1] * 7 // 10} {size[0] // 2} {size[1] * 3 // 10} 400")
    time.sleep(1)
press("Log to a file")
shot("settings")
start()
time.sleep(15)
v = read()
for t in types:
    print(f"  {t}: {v.get(t)}")
print("missing in the log:", [t for t in types if t not in v])
for t, want in {"BatteryStatus": "Discharging", "BatteryPlug": "None", "Light": "250", "Pressure": "1004", "Temperature": "21.5", "Humidity": "44", "TiltY": "90", "LocationOn": "On", "DarkMode": "On",
                "ScreenWidth": str(size[0]), "ScreenHeight": str(size[1]), "ScreenTimeout": "1800", "ApiLevel": shell("getprop ro.build.version.sdk").strip(), "Model": shell("getprop ro.product.model").strip()}.items():
    got = v.get(t, ("nothing",))[0]
    print("right" if got == want else "WRONG", t, got, "wanted", want)
got = v.get("NextAlarm", ("nothing",))[0]
print("right" if re.search("7:30", got) else "WRONG", "NextAlarm", got)

# the skin that comes with Drizzle, big
start()
press("Layouts")
press("New empty layout")
shell("input text Shipped")
time.sleep(1)
press("OK")
press("Skins")
time.sleep(3)
tick("Drizzle", "Phone")
shell("input keyevent BACK")
press("Fit this screen.*", wait=4, must=False)
time.sleep(6)
shot("phone")

# with the screen off nothing may listen
print("listening now:", len(re.findall(APP, shell("dumpsys sensorservice | sed -n '/active connections/,/Previous Registrations/p'"))))
shell("input keyevent HOME")
time.sleep(25)
print("listening 25 seconds after leaving:", len(re.findall(APP, shell("dumpsys sensorservice | sed -n '/active connections/,/Previous Registrations/p'"))))
crashes()
