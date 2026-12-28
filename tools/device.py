"""What the scripts that try the app on an emulator share: they use it through its own buttons, and keep screenshots."""
import json, math, re, struct, subprocess, sys, time, zlib
import xml.etree.ElementTree as ET

apk, out = sys.argv[1:3]
# an older version to update from, where the script tries that
old = sys.argv[3] if len(sys.argv) > 3 else None
APP = "app.drizzle"


def adb(*a, binary=False, check=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=120, check=check)
    return r.stdout if binary else r.stdout.decode(errors="replace")


def shell(c): return adb("shell", c)


def shot(name):
    with open(f"{out}/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))
    print("picture", name)


def screen():
    for _ in range(5):
        shell("uiautomator dump /sdcard/ui.xml")
        t = shell("cat /sdcard/ui.xml")
        if t.lstrip().startswith("<?xml"):
            return [n.attrib for n in ET.fromstring(t.strip()).iter("node")]
        time.sleep(1)
    return []


def middle(n):
    a, b, c, d = map(int, re.findall(r"\d+", n["bounds"]))
    return (a + c) // 2, (b + d) // 2


def find(text, nodes=None):
    for n in nodes or screen():
        if re.fullmatch(text, n.get("text", "")) or re.fullmatch(text, n.get("content-desc", "")):
            return n


def tap(x, y): shell(f"input tap {x} {y}"); time.sleep(1.5)


def press(text, wait=15, must=True):
    end = time.time() + wait
    while time.time() < end:
        n = find(text)
        if n:
            tap(*middle(n))
            return True
        time.sleep(1)
    if must:
        shot("stuck")
        print("not there:", text, [n["text"] for n in screen() if n.get("text")])
        crashes()
        sys.exit(1)
    return False


def start(activity=".ui.WallpaperActivity"):
    # up to 1.0.111 the app opened on the wallpaper's page
    if "Error" in shell(f"am start -W -n {APP}/{activity} 2>&1") and "Wallpaper" in activity:
        shell(f"am start -W -n {APP}/.ui.MainActivity")
    time.sleep(4)


def bounds(n): return list(map(int, re.findall(r"\d+", n["bounds"])))


def tick(suite, *skins):
    """Loads skins of a suite in the list of files."""
    gallery = press("Files and folders", wait=3, must=False)      # up to 1.0.141 the list opened by itself
    if not find(skins[0] + ", folder"):
        press(suite + ", folder")
    w, h = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
    for s in skins:
        for _ in range(9):
            if find(s + r"\.ini"):
                break
            n = find(s + ", folder")
            if n and bounds(n)[3] < h * 0.93:
                tap(*middle(n))
            else:
                shell(f"input swipe {w // 2} {h * 7 // 10} {w // 2} {h * 5 // 10} 500")
                time.sleep(1)
        press(s + r"\.ini")
    if gallery:
        shell("input keyevent BACK")
        time.sleep(1)


def kept(file="drizzle"):
    """What the app saved, by name. Needs root."""
    t = shell(f"cat /data/data/{APP}/shared_prefs/{file}.xml")
    return {k: v.replace("&quot;", '"').replace("&amp;", "&") for k, v in re.findall(r'<string name="(.*?)">(.*?)</string>', t, re.S)}


def in_app(x, y, view=None):
    """Where a place of the screen is on the page Wallpaper, which shows all of it smaller."""
    a, b, c, d = view or bounds(find("The screen"))
    w, h = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
    s = min((c - a) / w, (d - b) / h)
    return int((a + c - w * s) / 2 + x * s), int((b + d - h * s) / 2 + y * s)


def histogram():
    """Puts the suite HistogramW11, which only the tests have, next to the app's own. Needs root."""
    import os, zipfile
    zipfile.ZipFile(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/test/resources/HistogramW11.zip")).extractall("/tmp/w11")
    there = f"/data/data/{APP}/files/Skins"
    adb("push", "/tmp/w11/HistogramW11", there + "/")
    shell(f"chown -R $(stat -c %u:%g {there}) {there}/HistogramW11; restorecon -R {there}/HistogramW11")


def crashes(): print("crashes:", *[l[l.find("AndroidRuntime") + 14:][:200] for l in shell("logcat -d -s AndroidRuntime:E").splitlines()][:40], sep="\n  ")


def pictures(n, w=1600, h=1000):
    """Landscapes to test with, each in its own colors."""
    skies = [((38, 70, 120), (244, 160, 110)), ((90, 160, 220), (225, 240, 250)), ((30, 26, 66), (200, 90, 130)), ((60, 120, 110), (240, 225, 170)), ((20, 30, 50), (90, 130, 170))]
    found = []
    for k in range(n):
        top, low = skies[k % len(skies)]
        hills = [[int(h * (0.55 + 0.13 * j) + 60 * math.sin(x / (170 + 60 * j) + k * 2 + j) + 25 * math.sin(x / 61 + k + 3 * j)) for x in range(w)] for j in range(3)]
        sx, sy, rows = 350 + 200 * k, 260 + 40 * (k % 3), bytearray()
        for y in range(h):
            sky = bytes(int(a + (b - a) * y / h) for a, b in zip(top, low))
            row = bytearray(sky * w)
            half = int(math.sqrt(max(0, 90 ** 2 - (y - sy) ** 2)))
            if half:
                row[(sx - half) * 3:(sx + half) * 3] = bytes((255, 236, 190)) * (2 * half)
            for j in range(3):
                shade = bytes(int(c * (0.55 - 0.16 * j)) for c in low)
                if y > min(hills[j]):
                    for x in range(w):
                        if y > hills[j][x]:
                            row[x * 3:x * 3 + 3] = shade
            rows += b"\0" + row
        part = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
        found.append(f"/tmp/photo-{k + 1}.png")
        open(found[-1], "wb").write(b"\x89PNG\r\n\x1a\n" + part(b"IHDR", struct.pack(">2I5B", w, h, 8, 2, 0, 0, 0)) + part(b"IDAT", zlib.compress(bytes(rows), 6)) + part(b"IEND", b""))
    return found
