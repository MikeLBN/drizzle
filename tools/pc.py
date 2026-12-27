"""Edits a skin on the phone with a real Firefox on this machine, the way a person on a PC would, and keeps screenshots."""
import base64
import os
import socket
import subprocess
import threading
import urllib.request
import sys
from homescreen import *

adb("install", "-r", apk, check=True)
adb("root")
time.sleep(3)
shell("cmd alarm set-timezone America/New_York")
size[:] = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
start()
press("Fit this screen.*", must=False)
short = "active" in sys.argv or "files" in sys.argv
if short:
    # two widgets, to see that the page tells them apart
    for skin in ("Clock", "Battery"):
        start(".ui.MainActivity")
        press("Home", wait=3, must=False)
        press(r"\d+ skins")
        time.sleep(4)
        press(skin)
        press("Add to a widget")
        press("A new widget", wait=3, must=False)
        time.sleep(2)
        pin()
        press("Fit this widget.*", wait=5, must=False)
        press("Save")
        time.sleep(2)
    start(".ui.MainActivity")
else:
    press("Home")
    press(r"\d+ fonts?")
    time.sleep(4)
    shot("fonts")
    print("fonts:", [n["text"] for n in screen() if n.get("text")][:20])
    press("On the phone, .*, folded")
    time.sleep(3)
    shot("fonts-open")
    press("Dancing Script", wait=3, must=False) or press("(Coming Soon|Carrois Gothic SC|Cutive Mono)", must=False)
    time.sleep(1)
    shot("font")
    press("Close", must=False)
    press("On the phone, .*, open")
    shell("input keyevent BACK")
    press("Wallpaper")
    v = bounds(find("The screen"))
    x, y = v[0] + (v[2] - v[0]) // 2, v[1] + (v[3] - v[1]) // 4
    shell(f"input swipe {x} {y} {x} {y} 900")
    press("Edit .*")
    time.sleep(2)
    press("Font")
    time.sleep(4)
    shot("font-picker")
    print("picker:", [n["text"] for n in screen() if n.get("text")][:20])
    press("On the phone, .*, folded.*")
    time.sleep(3)
    press("Carrois Gothic SC", wait=3, must=False)
    time.sleep(1)
    shot("font-in-editor")
    shell("input keyevent BACK")
    press("Discard", wait=3, must=False)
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
def text(k=0): return f".pane:nth-child({k + 1}) .text"
def titles(): return js("return [document.title, ...[...document.querySelectorAll('.pane')].map(p => p.querySelector('.name').textContent + (p.querySelector('.save').disabled ? '' : ' *'))]")
def links(): return js("return [...document.querySelectorAll('.links')].map(l => [...l.children].map(x => x.textContent))")


if "files" in sys.argv:
    items = lambda: js("return [document.getElementById('path').innerText.replace(/\\n/g, ' '), [...document.querySelectorAll('#items .row')].map(r => r.innerText.replace(/\\n/g, ' ') + (r.querySelector('img') ? ' (drawn)' : '') + (r.classList.contains('now') ? ' *' : ''))]")
    look = lambda: js("const p = document.getElementById('picture'), r = p.getBoundingClientRect(), s = document.getElementById('stage').getBoundingClientRect(); return [Math.round(r.x - s.x), Math.round(r.y - s.y), Math.round(r.width), Math.round(r.height), 'drawn at', p.naturalWidth, p.naturalHeight, 'in', Math.round(s.width), Math.round(s.height)]")
    middle = lambda: js("const s = document.getElementById('stage').getBoundingClientRect(); return [Math.round(s.x + s.width / 2), Math.round(s.y + s.height / 2)]")
    def act(kind, *what): ff(at + "/actions", {"actions": [{"type": kind, "id": kind, "actions": list(what)}]}); time.sleep(2)
    print("at first:", items())
    for t in ("Drizzle", "Weather"):
        click(f"//nav//summary[.='{t}']", "xpath")
    click("//nav//button[.='Weather.ini']", "xpath")
    time.sleep(4)
    print("its folder:", items(), look())
    picture("pc-files-fit")
    click("//div[@id='path']//button[.='Drizzle']", "xpath")
    click("//div[@id='items']//button[contains(.,'@Resources')]", "xpath")
    click("//div[@id='items']//button[contains(.,'Weather')]", "xpath")
    time.sleep(4)
    print("the pictures:", items())
    x, y = middle()
    act("wheel", {"type": "scroll", "x": x - 100, "y": y, "deltaX": 0, "deltaY": -400})
    print("the wheel, left of the middle:", look())
    act("pointer", {"type": "pointerMove", "x": x, "y": y}, {"type": "pointerDown", "button": 0}, {"type": "pointerMove", "x": x + 40, "y": y + 25, "duration": 200}, {"type": "pointerUp", "button": 0})
    print("dragged by 40, 25, and still there after the next picture:", look(), side()[1])
    click("#active")
    picture("pc-files")
    click("#active")
    click("#more")
    click("#more")
    time.sleep(1)
    print("+ twice:", look())
    act("pointer", {"type": "pointerMove", "x": x, "y": y}, *[{"type": t, "button": 0} for t in ("pointerDown", "pointerUp", "pointerDown", "pointerUp")])
    print("two clicks:", look())
    click("//div[@id='items']//button[contains(.,'Sun.png')]", "xpath")
    time.sleep(1)
    picture("pc-files-large")
    print("larger:", js("return document.querySelector('dialog').innerText"))
    click("dialog button")
    # a file dropped there
    js("""const d = new DataTransfer(); d.items.add(new File(['hi'], 'note.txt'));
    for (const t of ['dragover', 'drop']) document.querySelector('#items').dispatchEvent(new DragEvent(t, { dataTransfer: d, bubbles: true, cancelable: true }));""")
    time.sleep(2)
    print("dropped:", js("const d = document.querySelector('dialog'); return d ? [d.innerText, d.querySelector('input').value] : document.getElementById('state').textContent"))
    click("dialog button.main")
    time.sleep(3)
    print("and in the list:", [n for n in items()[1] if "note" in n], side()[0])
    click("//div[@id='items']//button[contains(.,'note.txt')]", "xpath")
    time.sleep(1)
    print("opened:", js("return document.title"), [n for n in items()[1] if "*" in n])
    # a font, and a folder that comes on the phone
    fonts = f"/data/data/{APP}/files/Skins/Drizzle/@Resources/Fonts"
    shell(f"mkdir -p {fonts}; cp /system/fonts/DancingScript-Regular.ttf {fonts}/")
    click("//div[@id='path']//button[.='@Resources']", "xpath")
    time.sleep(6)
    print("made on the phone:", items())
    click("//div[@id='items']//button[contains(.,'Fonts')]", "xpath")
    time.sleep(2)
    print("a font:", items())
    ff(at + "/window/rect", {"width": 1366, "height": 700})
    time.sleep(2)
    print("a small screen:", look(), js("return ['stage', 'files', 'items', 'log'].map(i => [i, Math.round(document.getElementById(i).getBoundingClientRect().height)])"))
    picture("pc-files-small")
    ff(at + "/window/rect", {"width": 860, "height": 800})
    time.sleep(2)
    picture("pc-files-narrow")
    print(shell("logcat -d -b crash"))
    ff(at, method="DELETE")
    sys.exit()
if short:
    marks = lambda: js("return [...document.querySelectorAll('nav .on')].filter(r => r.offsetParent).map(r => r.dataset.at + ': ' + r.firstChild.dataset.on)")
    rows = lambda: js("return [...document.querySelectorAll('nav summary, nav .open')].filter(r => r.offsetParent).map(r => r.textContent + (r.parentElement.classList.contains('has') ? ' *' : ''))")
    print("folded:", rows())
    click("//nav//summary[.='HistogramW11']", "xpath")
    click("//nav//summary[.='Time']", "xpath")
    picture("pc-active-off")
    print("marked:", marks(), rows())
    click("#active")
    picture("pc-active")
    print("only those:", marks(), rows())
    # a skin more on the phone, while the page is open
    start(".ui.MainActivity")
    press("Widgets")
    time.sleep(1)
    press("Battery")
    time.sleep(2)
    press("Skins")
    time.sleep(4)
    press("Alarm")
    time.sleep(4)
    print("after a change on the phone:", marks())
    click("//nav//button[.='Clock.ini']", "xpath")
    time.sleep(3)
    picture("pc-active-open")
    press("Alarm")
    time.sleep(4)
    print("and back, with a skin open:", marks(), side()[1])
    click("#active")
    print("all again:", rows())
    print(shell("logcat -d -b crash"))
    ff(at, method="DELETE")
    sys.exit()
for t in ("Drizzle", "Clock"):
    click(f"//nav//summary[.='{t}']", "xpath")
click("//nav//button[.='Clock.ini']", "xpath")
time.sleep(4)
print("open:", side(), links())
picture("pc-clock")

# another color, typed and saved with the keyboard; then a mistake
js("const t = document.querySelector('.text'); t.focus(); t.setSelectionRange(t.value.length, t.value.length); t.scrollTop = t.scrollHeight")
write(text(), "\n[MeasureBroken]\nMeasure=Calc\nFormula=(1+\n\n[MeterMine]\nMeter=String\nX=20\nY=5R\nFontSize=16\nFontColor=255,180,60\nAntiAlias=1\nText=Typed on the PC\n")
time.sleep(1)
print("not saved yet:", titles())
write(text(), "\ue009s\ue000")
time.sleep(4)
print("saved:", side(), titles())
print("rows match the text:", js("return document.querySelectorAll('.paint div').length === document.querySelector('.text').value.split('\\n').length"))
click("#log li.Error")
print("goes to:", js("const t = document.querySelector('.text'); return t.value.slice(t.selectionStart, t.selectionEnd)"))
click("#colors")
picture("pc-light")
click("#colors")
# without the mistake again
js("const t = document.querySelector('.text'); t.value = t.value.replace(/\\n\\[MeasureBroken\\][^]*?\\n\\n/, '\\n'); t.dispatchEvent(new Event('input'))")
click(".save")
time.sleep(3)

# the file it includes, next to it, and a change there that shows in the same picture
click(".links button")
time.sleep(2)
print("next to it:", titles(), links()[1][:4], side()[1])
js("const t = document.querySelectorAll('.text')[1]; const v = t.value.replace(/^Sky=.*$/m, 'Sky=255,150,70'); t.value = v; t.dispatchEvent(new Event('input')); t.focus()")
time.sleep(1)
picture("pc-two")
print("the second isn't saved:", titles())
was = js("return document.getElementById('picture').src.length")
write(text(1), "\ue009s\ue000")
time.sleep(4)
print("saved both:", titles(), "the picture changed:", was, js("return document.getElementById('picture').src.length"))
picture("pc-two-saved")
click("//div[contains(@class,'links')]//button[contains(.,'Weather.ini')]", "xpath")
time.sleep(3)
print("a skin that uses it, in the other place:", titles(), side()[1])
print("on the phone's page:", [n["text"] for n in screen() if n["text"]][-3:])
shot("pc-connected")

# a skin to this machine, and back under another name of the suite
click("#download")
picture("pc-download")
print("asks:", js("return document.querySelector('dialog').innerText"))
js("""window.got = null; const u = URL.createObjectURL; URL.createObjectURL = b => { b.arrayBuffer().then(a => { window.got = Array.from(new Uint8Array(a)); }); return u.call(URL, b); };
HTMLAnchorElement.prototype.click = function () { window.saved = this.download; };""")
click("dialog button.main")
time.sleep(4)
got = bytes(js("return window.got") or [])
print("downloaded:", js("return window.saved"), len(got), got[-7:], side()[0])
open("/tmp/one.rmskin", "wb").write(got)
import zipfile
with zipfile.ZipFile("/tmp/one.rmskin") as z:
    print([n for n in z.namelist()][:12], z.read("RMSKIN.ini").decode("utf-16"))
write("#file", "/tmp/one.rmskin")
time.sleep(3)
picture("pc-upload")
print("asks:", js("return document.querySelector('dialog').innerText"))
click("dialog button.main")
time.sleep(4)
print("installed:", side()[0], titles())
with zipfile.ZipFile("/tmp/New.zip", "w") as z:
    z.writestr("Hello/Hello.ini", "[Rainmeter]\nUpdate=1000\n[Text]\nMeter=String\nFontSize=24\nFontColor=255,255,255\nAntiAlias=1\nText=Hello from the PC\n")
write("#file", "/tmp/New.zip")
time.sleep(3)
click("dialog button.main")
time.sleep(4)
print("a .zip:", side(), titles())
open("/tmp/note.txt", "w").write("hi")
write("#file", "/tmp/note.txt")
time.sleep(2)
picture("pc-add")
print("asks:", js("return document.querySelector('dialog').innerText"))
click("dialog button.main")
time.sleep(3)
print("added:", side()[0], shell(f"ls /data/data/{APP}/files/Skins /data/data/{APP}/files/Skins/Hello").split())
# something dropped onto the page
js("""const d = new DataTransfer(); d.items.add(new File(['[Rainmeter]\\n[T]\\nMeter=String\\nText=Dropped\\n'], 'Drop.ini'));
for (const t of ['dragover', 'drop']) document.querySelector('nav details').dispatchEvent(new DragEvent(t, { dataTransfer: d, bubbles: true, cancelable: true }));""")
time.sleep(2)
print("dropped:", js("const d = document.querySelector('dialog'); return d ? [d.innerText, d.querySelector('input').value] : document.getElementById('state').textContent"))
js("const d = document.querySelector('dialog'); if (d) d.close('')")
time.sleep(1)

# a font from the list, drawn by the phone
js("document.querySelectorAll('nav details').forEach(d => d.open = true)")
click("//nav//button[.='Clock.ini']", "xpath")
time.sleep(2)
js("const t = document.querySelector('.pane.active .text'), i = t.value.indexOf('MeterStyle=Words') + 5; t.focus(); t.setSelectionRange(i, i)")
click(".pane.active .font")
time.sleep(4)
picture("pc-fonts")
print("fonts:", js("return [document.querySelectorAll('.fonts button').length, document.querySelectorAll('.fonts img').length, [...document.querySelectorAll('.fonts .part')].map(h => h.textContent + h.getAttribute('aria-expanded'))]"))
js("[...document.querySelectorAll('.fonts .part')].pop().click()")
time.sleep(4)
picture("pc-fonts-open")
js("[...document.querySelectorAll('.fonts .part')].pop().click()")
write("dialog input", "dancing")
time.sleep(2)
picture("pc-fonts-found")
write("dialog input", "\ue007")
time.sleep(1)
print("in the text:", js("const t = document.querySelector('.pane.active .text'), i = t.value.indexOf('MeterStyle=Words'); return [t.value.slice(i, i + 60), t.value.slice(t.selectionStart - 9, t.selectionEnd)]"))
write(".pane.active .text", "\ue009s\ue000")
time.sleep(4)
picture("pc-fonts-used")
print("with it:", side())

# with the phone's home screen in front, and with its screen off
home()
js("document.querySelectorAll('nav details').forEach(d => d.open = true)")
click("//nav//button[.='System.ini']", "xpath")
time.sleep(3)
print("home screen in front:", side())
shell("input keyevent SLEEP")
time.sleep(20)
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
