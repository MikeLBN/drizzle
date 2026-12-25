"""Plays sound in Chrome, an app Drizzle knows nothing about, and controls and shows it with skins written for Windows."""
import http.server, threading, wave
from device import *

# a page with two songs, as any music site tells them to Android
with wave.open("/tmp/song.wav", "wb") as f:
    f.setnchannels(1), f.setsampwidth(2), f.setframerate(8000)
    f.writeframes(b"".join(struct.pack("<h", int(900 * math.sin(i / 8000 * 2 * math.pi * 220))) for i in range(8000 * 180)))
pictures(2, 800, 800)
open("/tmp/index.html", "w").write("""<!DOCTYPE html><meta name=viewport content="width=device-width"><title>Songs</title><body style="font-size:40px">
<button id=p style="width:100%;height:300px;font-size:60px">Play it</button><audio id=a loop></audio><script>
// all of it at once, so that it can go to any place
fetch('song.wav').then(r=>r.blob()).then(b=>{a.src=URL.createObjectURL(b);});
let songs=[['First song','The Testers','Emulated'],['Second song','The Others','Emulated too']],at=0;
function show(){let s=songs[at];document.title=s[0];navigator.mediaSession.metadata=new MediaMetadata({title:s[0],artist:s[1],album:s[2],artwork:[{src:'photo-'+(at+1)+'.png',sizes:'800x800',type:'image/png'}]});}
for(let[k,d]of[['nexttrack',1],['previoustrack',-1]])navigator.mediaSession.setActionHandler(k,()=>{at=(at+d+2)%2;a.currentTime=0;show();});
navigator.mediaSession.setActionHandler('seekto',e=>{a.currentTime=e.seekTime;});
p.onclick=()=>{show();a.play();};</script>""")


class Quiet(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a): super().__init__(*a, directory="/tmp")
    def log_message(self, *a): pass


threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8123), Quiet).serve_forever, daemon=True).start()
print(adb("install", "-r", apk, check=True))
adb("root")
time.sleep(3)
adb("reverse", "tcp:8123", "tcp:8123")
shell("echo 'chrome --disable-fre --no-default-browser-check --no-first-run --disable-notifications' > /data/local/tmp/chrome-command-line")
shell("am set-debug-app --persistent com.android.chrome")


def playing():
    """What Android itself says about the player."""
    t = shell("dumpsys media_session")
    s = re.search(r"com\.android\.chrome.*?state=PlaybackState \{state=(\w+)[^}]*position=(\d+).*?description=(.*?)\n", t, re.S)
    v = re.search(r"STREAM_MUSIC:.*?Muted: (\w+).*?streamVolume:(\d+)", shell("dumpsys audio"), re.S)
    return (s and s.groups(), v and v.groups())


# two skins the way they are written for Windows, for players that Android doesn't have
shell(f"mkdir -p /data/data/{APP}/files/Skins/Test/Keys")
rows = [("PLAYPAUSE", '[!CommandMeasure "Key" "PlayPause"]'), ("NEXT", '[!CommandMeasure "Key" "NextTrack"]'), ("BACK", "[!SendKey MediaPrevTrack]"), ("STOP", '[!CommandMeasure Key Stop]'),
        ("LOUDER", "[!CommandMeasure Key VolumeUp]"), ("QUIETER", "[!SendKey VolumeDown]"), ("MUTE", "[!CommandMeasure Key VolumeMute]"), ("HALF", '[!CommandMeasure Player "SetPosition 50"]')]
ini = "[Rainmeter]\nUpdate=1000\n[Key]\nMeasure=Plugin\nPlugin=MediaKey.dll\n[Player]\nMeasure=Plugin\nPlugin=NowPlaying\nPlayerName=Spotify\nPlayerType=Title\n"
for t in ("Artist", "Album", "Cover", "Duration", "Position", "Progress", "State", "Status", "Volume"):
    ini += f"[{t}]\nMeasure=NowPlaying\nPlayerName=[Player]\nPlayerType={t}\n"
ini += "[Web]\nMeasure=Plugin\nPlugin=WebNowPlaying\nPlayerType=Player\n[WebTitle]\nMeasure=Plugin\nPlugin=WebNowPlaying\nPlayerType=Title\n"
ini += "[Back]\nMeter=Image\nSolidColor=20,26,36\nW=360\nH=470\n[Picture]\nMeter=Image\nMeasureName=Cover\nX=10\nY=10\nW=130\nH=130\nPreserveAspectRatio=2\n"
ini += "[S]\nFontSize=12\nFontColor=255,255,255\nAntiAlias=1\nX=150\nY=4R\n[Text1]\nMeter=String\nMeterStyle=S\nY=10\nMeasureName=Player\nMeasureName2=Artist\nMeasureName3=Album\nMeasureName4=Position\nMeasureName5=Duration\nMeasureName6=State\nMeasureName7=Volume\nMeasureName8=WebTitle\nMeasureName9=Web\n"
ini += "Text=%1#CRLF#%2#CRLF#%3#CRLF#%4 of %5#CRLF#state %6, volume %7#CRLF#%8 in %9\n"
for i, (n, does) in enumerate(rows):
    ini += f"[B{i}]\nMeter=String\nText={n}\nFontSize=13\nFontColor=255,255,255\nSolidColor=60,80,110\nStringAlign=CenterCenter\nX={90 + 180 * (i % 2)}\nY={190 + 70 * (i // 2)}\nW=160\nH=56\nLeftMouseUpAction={does}\n"
open("/tmp/keys.ini", "w").write(ini)
adb("push", "/tmp/keys.ini", f"/data/data/{APP}/files/Skins/Test/Keys/Keys.ini")
owner = shell(f"stat -c %u:%g /data/data/{APP}").strip()
shell(f"chown -R {owner} /data/data/{APP}/files; restorecon -R /data/data/{APP}/files")

shell("am start -a android.intent.action.VIEW -d http://localhost:8123/index.html com.android.chrome")
time.sleep(12)
shot("chrome")
if not find("Play it"):
    for t in ("Use without an account", "Accept & continue", "No thanks", "Got it"):
        press(t, wait=3, must=False)
press("Play it")
time.sleep(4)
print("Chrome plays:", playing())
shot("chrome-playing")

start()
press("Fit this screen.*", must=False)
press("Layouts")
press("New empty layout")
shell("input text Music")
time.sleep(1)
press("OK")
press("Skins")
time.sleep(3)
tick("Test", "Keys")
press("Test, folder")
tick("Drizzle", "Music")
shell("input keyevent BACK")
time.sleep(2)
press("Fit this screen.*", wait=4, must=False)
time.sleep(1)
press("Fit this screen.*", wait=4, must=False)
time.sleep(1)
shot("music-asks")
print("asks:", [n["text"] for n in screen() if n.get("text")])
# without the permission the keys work already
press("Not now", wait=3, must=False)
view = bounds(find("The screen"))
w, h = map(int, re.findall(r"\d+", shell("wm size"))[-2:])
at = {p["config"].split("\\")[-1]: p for p in json.loads(kept()["layout"])}
print("places:", at, view)


def key(name):
    i = [r[0] for r in rows].index(name)
    p = at["Keys"]
    z = p["zoom"] / 100
    tap(*in_app(p["x"] * w + (90 + 180 * (i % 2)) * z, p["y"] * h + (190 + 70 * (i // 2)) * z, view))
    time.sleep(2)
    print(name, "->", playing())


if not playing()[0]:
    # the emulator may end Chrome when it needs its memory
    print("Chrome is gone:", [l for l in shell("logcat -d -b events,main,system").splitlines() if re.search("(am_kill|am_proc_died|Killing|has died).*chrome", l)][-8:])
    shell("am start -a android.intent.action.VIEW -d http://localhost:8123/index.html com.android.chrome")
    time.sleep(8)
    press("Play it")
    time.sleep(4)
    print("Chrome plays again:", playing())
    start()
for n in ("PLAYPAUSE", "PLAYPAUSE", "NEXT", "BACK", "LOUDER", "LOUDER", "QUIETER", "MUTE", "MUTE"):
    key(n)
shot("keys-without-permission")

# the permission, the way a person gives it
press("Settings")
press("Music info")
time.sleep(3)
shot("access-1")
print("Android's page:", [n["text"] for n in screen() if n.get("text")])
n = [x for x in screen() if x.get("checkable") == "true"]
if n:
    tap(*middle(n[0]))
    time.sleep(2)
    shot("access-2")
    print("then:", [x["text"] for x in screen() if x.get("text")])
    press("Allow", wait=5, must=False)
print("given:", APP in shell("settings get secure enabled_notification_listeners"))
start()
time.sleep(3)
shot("music")
for n in ("NEXT", "HALF", "PLAYPAUSE"):
    key(n)
    shot("music-" + n.lower())
key("PLAYPAUSE")
key("STOP")
shot("music-stop")
start(".ui.LogActivity")
shot("music-log")
crashes()
