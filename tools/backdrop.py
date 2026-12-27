"""A widget's page has it where and as big as it is on the home screen, on the same piece of the wallpaper. The pictures are to be laid on each other."""
import glob
import os
from homescreen import *

print(adb("install", "-r", apk, check=True))
adb("root")
time.sleep(3)
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
start()
press("Fit this screen.*", must=False)


def run(*a): print(subprocess.run(a, capture_output=True, text=True, check=True).stderr[-400:], end="")


def build(folder="/tmp/host"):
    """The small home screen of tools/host, with the tools of Android's SDK."""
    sdk, here = os.environ["ANDROID_HOME"], os.path.dirname(os.path.abspath(__file__)) + "/host"
    newest = lambda p: sorted(glob.glob(f"{sdk}/{p}"), key=lambda x: [int(n) for n in re.findall(r"\d+", x.rsplit("/", 1)[1])])[-1]
    tools, jar = newest("build-tools/[0-9]*[0-9]"), newest("platforms/android-[0-9][0-9]") + "/android.jar"
    os.makedirs(folder, exist_ok=True)
    run("javac", "--release", "17", "-cp", jar, "-d", folder, f"{here}/Host.java")
    run(f"{tools}/d8", "--lib", jar, "--min-api", "28", "--output", folder, *glob.glob(f"{folder}/drizzle/host/*.class"))
    run(f"{tools}/aapt2", "link", "-I", jar, "--manifest", f"{here}/AndroidManifest.xml", "-o", f"{folder}/raw.apk")
    run("zip", "-qj", f"{folder}/raw.apk", f"{folder}/classes.dex")
    run(f"{tools}/zipalign", "-f", "4", f"{folder}/raw.apk", f"{folder}/host.apk")
    if not os.path.exists(f"{folder}/key"):
        run("keytool", "-genkeypair", "-keystore", f"{folder}/key", "-storepass", "testing", "-alias", "k", "-keyalg", "RSA", "-dname", "CN=test")
    run(f"{tools}/apksigner", "sign", "--ks", f"{folder}/key", "--ks-pass", "pass:testing", f"{folder}/host.apk")
    return f"{folder}/host.apk"


def told(): print({n: {k: v for k, v in kept(f"widget{n}").items() if k.startswith("taps")} for n in ids()})


# the emulator's own home screen
start(".ui.MainActivity")
press("Home", wait=3, must=False)
press(r"\d+ skins")
time.sleep(4)
press("Drizzle, .* skins, folded", wait=3, must=False)
press("Clock")
press("Add to a widget")
press("A new widget", wait=3, must=False)
time.sleep(2)
pin()
press("Fit this widget.*", wait=5, must=False)
press("Save")
time.sleep(2)
at = on_home("Clock")
print("on the home screen:", at)
for x, y in ((at[0] + 5, at[3] - 5), (at[2] - 5, at[1] + 5)):
    tap(x, y)
    on_home("Clock")
told()
shot("own-home")
start(".ui.MainActivity")
press("Widgets")
press("Clock")
time.sleep(3)
shot("own-page")
shell("input keyevent BACK")

# one that lays the widget out wider than the screen and shows it smaller, with the numbers of a phone that does
print(adb("install", "-r", build(), check=True), shell("appwidget grantbind --package drizzle.host --user 0"))
X, Y, W, H, K = 68, 120, 1142, 1285, 0.832


def small(): shell(f"am start -W -n drizzle.host/.Host --ei w {W} --ei h {H} --ei x {X} --ei y {Y} --ef scale {K}"); time.sleep(3)


small()
shot("small-empty")
tap(X + 300, Y + 300)
time.sleep(3)
print("its page:", [n["text"] for n in screen() if n.get("text")][:9])
press("Skins")
time.sleep(5)
press("Drizzle, .* skins, folded", wait=3, must=False)
press("Clock")
shell("input keyevent BACK")
time.sleep(2)
press("Fit this widget.*", wait=5, must=False)
time.sleep(1)
shot("small-page-before")
press("Save")
time.sleep(2)
for x, y in ((X + 8, Y + 8), (X + int(W * K) - 12, Y + int(H * K) - 12)):
    small()
    tap(x, y)
small()
told()
shot("small-home")
start(".ui.MainActivity")
press("Widgets")
time.sleep(2)
shot("small-list")
for n in [n for n in screen() if re.search("Clock", n.get("text", "") + n.get("content-desc", ""))]: print(n["text"], n["content-desc"], n["bounds"])
c = [n for n in screen() if n.get("text") == "Clock"]
tap(*middle(c[-1]))
time.sleep(3)
print("its page:", [n["text"] for n in screen() if n.get("text")][:9])
shot("small-page")
# a drag goes as far as the finger
drag((X + 200, Y + 150), (X + 200, Y + 550, 0.4), hold=0.1)
shot("small-page-moved")
crashes()
