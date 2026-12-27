"""Notifications from skins: from a widget, live and once a minute, and from the wallpaper."""
from homescreen import *

print(adb("install", "-r", apk, check=True))
adb("root")
time.sleep(3)
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])


def there():
    """Drizzle's notifications, as Android has them."""
    l = []
    for r in shell("dumpsys notification --noredact").split("NotificationRecord(")[1:]:
        if f"pkg={APP}" in r[:300]:
            g = lambda k: "".join(re.findall(rf"android\.{k}=String \((.*?)\)\n", r)[:1])
            l.append((g("title"), g("text"), "".join(re.findall(r"channel=(\w+)", r)[:1])))
    return sorted(set(l))


top = "[Rainmeter]\nUpdate=1000\n[T]\nMeter=String\nX=20\nY=20\nFontSize=22\nFontColor=255,255,255\nAntiAlias=1\nW=300\nH=90\nSolidColor=30,60,90\nText="
skins = {
    "Tea": top + "Tea\nLeftMouseUpAction=[!Android NotifyClear]\n[N]\nMeasure=Time\nFormat=%H:%M\n[C]\nMeasure=Calc\nFormula=1\nUpdateDivider=1\n"
           "OnUpdateAction=[!Android Notify \"Tea\" \"It has been ready since [N]\" now][!Android Notify \"Tea\" \"Two cups are left\" same]\n",
    "Wall": top + "Wall\n[C]\nMeasure=Calc\nFormula=1\nIfCondition=C=1\nIfTrueAction=[!Android Notify \"The wallpaper says hello\"]\n"}
start()
press("Fit this screen.*", must=False)
for n, t in skins.items():
    d = f"/data/data/{APP}/files/Skins"
    open(f"/tmp/{n}.ini", "w").write(t)
    shell(f"mkdir -p {d}/Own/{n}")
    adb("push", f"/tmp/{n}.ini", f"{d}/Own/{n}/{n}.ini")
    shell(f"chown -R $(stat -c %u:%g {d}) {d}/Own; restorecon -R {d}/Own")


def gallery(name, to):
    start(".ui.MainActivity")
    press("Home", wait=3, must=False)
    press(r"\d+ skins")
    time.sleep(4)
    for s in ("Drizzle", "HistogramW11"):
        press(s + ", .* skins, open", wait=3, must=False)
    press(name)
    press(to)
    time.sleep(2)


gallery("Tea", "Add to a widget")
pin()
press("Its own pixels.*", wait=5, must=False)
print("before it is allowed:", there())
time.sleep(3)
shot("notify-ask")
print("asks:", [n["text"] for n in screen() if n.get("text")][:12])
press("Allow")
time.sleep(2)
shot("notify-android")
press("(?i)Allow")
time.sleep(5)
press("Its own pixels.*", wait=3, must=False)
press("Save")
time.sleep(3)
print("allowed:", there())
home()
time.sleep(16)      # Android waits ten seconds before it shows that an app keeps running
print("on the home screen:", there())
shell("cmd statusbar expand-notifications")
time.sleep(3)
shot("notify")
print("shade:", [n["text"] for n in screen() if n.get("text")])
press("(?i)Clear all", wait=4, must=False)
time.sleep(5)
print("cleared, five seconds later:", there())
shell(f"kill -9 $(pidof {APP})")
time.sleep(12)
print("started anew:", there(), "runs:", shell(f"pidof {APP}").strip())
# a tap in the widget takes them back
a, b, c, d = on_home("Tea")
tap((a + c) // 2, (b + d) // 2)
time.sleep(1)
# once a minute
start(".ui.MainActivity")
press("Widgets")
time.sleep(1)
press("Tea")
time.sleep(2)
press("Live")
time.sleep(1)
press("Once a minute", wait=2, must=False)
press("Save", wait=2, must=False)
home()
time.sleep(5)
print("once a minute:", there(), shell("date +%H:%M").strip())
time.sleep(65)
print("a minute later:", there(), shell("date +%H:%M").strip())
# the wallpaper itself
gallery("Wall", "Add to the wallpaper")
press("Its own pixels.*|Fit this screen.*", wait=3, must=False)
press("Save")
time.sleep(2)
print("from the page:", there())
home()
shell(f"am force-stop {APP}")
start(".ui.WallpaperActivity")
press("Set wallpaper", wait=4, must=False)
time.sleep(5)
press("(?i)Set wallpaper|Set as wallpaper|Apply", wait=4, must=False)
time.sleep(2)
press("(?i)(Set )?home screen", wait=5, must=False)
time.sleep(4)
home()
time.sleep(4)
print("with the wallpaper:", there(), "drizzle" in shell("dumpsys wallpaper"))
start(".ui.LogActivity")
print("log:", [n["text"] for n in screen() if n.get("text")][:30])
start(".ui.SettingsActivity")
for _ in range(4):
    if find("Notifications"):
        break
    shell(f"input swipe {size[0] // 2} {size[1] * 7 // 10} {size[0] // 2} {size[1] * 3 // 10} 500")
    time.sleep(1)
shot("notify-settings")
crashes()
