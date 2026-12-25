"""Edits a skin on the phone with a real Firefox on this machine, the way a person on a PC would, and keeps screenshots."""
import base64
import os
import socket
import subprocess
import threading
import urllib.request
from homescreen import *

adb("install", "-r", apk, check=True)
adb("root")
time.sleep(3)
shell("cmd alarm set-timezone America/New_York")
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
start()
press("Fit this screen.*", must=False)
press("Settings")
press("Edit on a PC")
time.sleep(1)
shot("pc-off")
press("Turn on")
time.sleep(2)
shot("pc-on")
texts = [n["text"] for n in screen() if n["text"]]
print(texts)
address = next(t for t in texts if t.startswith("http://"))
code = next(t for t in texts if re.fullmatch(r"\d{3} \d{3}", t))
ip, port = re.search(r"//([\d.]+):(\d+)", address).groups()

# the emulator's network can't be reached from here, so this machine answers at the same address and hands it all to the phone
subprocess.run(["sudo", "ip", "addr", "add", ip + "/32", "dev", "lo"], check=True)
door = socket.create_server((ip, int(port)))


def hand(c):
    n = subprocess.Popen(["adb", "shell", "-T", f"nc {ip} {port}"], stdin=subprocess.PIPE, stdout=subprocess.PIPE)

    def there():
        try:
            while b := c.recv(65536):
                n.stdin.write(b)
                n.stdin.flush()
        except OSError:
            pass
    threading.Thread(target=there, daemon=True).start()
    try:
        while b := os.read(n.stdout.fileno(), 65536):
            c.sendall(b)
    except OSError:
        pass
    c.close()
    n.kill()


def answer():
    while True:
        threading.Thread(target=hand, args=(door.accept()[0],), daemon=True).start()


threading.Thread(target=answer, daemon=True).start()

driver = os.path.join(os.environ.get("GECKOWEBDRIVER", "/usr/bin"), "geckodriver")
subprocess.Popen([driver, "--port", "4444"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
time.sleep(3)


def ff(what, body=None, method=None):
    r = urllib.request.Request("http://127.0.0.1:4444" + what, None if body is None else json.dumps(body).encode(), {"Content-Type": "application/json"}, method=method)
    try:
        return json.load(urllib.request.urlopen(r, timeout=60))["value"]
    except urllib.error.HTTPError as e:
        print("Firefox says", e.read()[:400])
        raise


at = "/session/" + ff("/session", {"capabilities": {"alwaysMatch": {"moz:firefoxOptions": {"args": ["-headless"]}, "unhandledPromptBehavior": "ignore"}}})["sessionId"]
ff(at + "/window/rect", {"width": 1500, "height": 930})


def one(css, by="css selector"): return list(ff(at + "/element", {"using": by, "value": css}).values())[0]
def click(css, by="css selector"): ff(f"{at}/element/{one(css, by)}/click", {}); time.sleep(1)
def write(css, s): ff(f"{at}/element/{one(css)}/value", {"text": s})
def js(s, *a): return ff(at + "/execute/sync", {"script": s, "args": list(a)})
def picture(name): open(f"{out}/{name}.png", "wb").write(base64.b64decode(ff(at + "/screenshot"))); print("picture", name)
def side(): return js("return [document.getElementById('state').textContent, document.getElementById('size').textContent, [...document.querySelectorAll('#log li')].map(x => x.textContent), document.getElementById('picture').hidden]")


ff(at + "/url", {"url": address})
time.sleep(2)
write("#code", "111111")
click("#login button")
print("wrong code:", js("return document.getElementById('wrong').textContent"))
picture("pc-login")
js("document.getElementById('code').value = ''")
write("#code", code)
click("#login button")
time.sleep(2)
picture("pc-list")
for t in ("Drizzle", "Clock"):
    click(f"//nav//summary[.='{t}']", "xpath")
click("//nav//button[.='Clock.ini']", "xpath")
time.sleep(4)
print("open:", side())
picture("pc-clock")

# another color, typed and saved with the keyboard; then a mistake
js("const t = document.getElementById('text'); t.focus(); t.setSelectionRange(t.value.length, t.value.length); t.scrollTop = t.scrollHeight")
write("#text", "\n[MeasureBroken]\nMeasure=Calc\nFormula=(1+\n\n[MeterMine]\nMeter=String\nY=5R\nFontSize=16\nFontColor=255,180,60\nAntiAlias=1\nText=Typed on the PC\n")
time.sleep(1)
print("not saved yet:", js("return [document.title, document.getElementById('save').disabled]"))
write("#text", "\ue009s\ue000")
time.sleep(4)
print("saved:", side(), js("return [document.title, document.getElementById('save').disabled]"))
picture("pc-edited")
print("rows match the text:", js("return document.querySelectorAll('#paint div').length === document.getElementById('text').value.split('\\n').length"))
click("#log li.Error")
print("goes to:", js("const t = document.getElementById('text'); return t.value.slice(t.selectionStart, t.selectionEnd)"))
click("#colors")
picture("pc-light")
click("#colors")
click("//nav//summary[.='@Resources']", "xpath")
click("//nav//button[.='Look.inc']", "xpath")
time.sleep(2)
print("an included file:", side())
print("on the phone's page:", [n["text"] for n in screen() if n["text"]][-3:])
shot("pc-connected")

# with the phone's home screen in front, and with its screen off
home()
click("//nav//summary[.='System']", "xpath")
click("//nav//button[.='System.ini']", "xpath")
time.sleep(3)
print("home screen in front:", side())
shell("input keyevent SLEEP")
time.sleep(20)
click("//nav//summary[.='Weather']", "xpath")
click("//nav//button[.='Weather.ini']", "xpath")
time.sleep(5)
print("screen off:", side())
picture("pc-weather")
shell("input keyevent WAKEUP")
time.sleep(1)
shell("wm dismiss-keyguard")
time.sleep(2)
start()
shot("pc-phone")
start(".ui.PcActivity")
press("Turn off")
time.sleep(5)
print("off:", side()[0])
print(shell("dumpsys activity services app.drizzle | grep -c PcService"), "of its service left")
print(shell("logcat -d -b crash"))
ff(at, method="DELETE")
