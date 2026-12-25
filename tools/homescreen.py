"""What the scripts that try widgets share."""
from device import *

size = []


def home(): shell("input keyevent HOME"); time.sleep(2)


def on_home(name):
    """Goes to the page of the home screen that has a widget, and tells where it is."""
    home()
    for _ in range(6):
        n = find(name)
        if n:
            return bounds(n)
        shell(f"input swipe {size[0] * 9 // 10} {size[1] // 2} {size[0] // 10} {size[1] // 2} 200")
        time.sleep(1.5)
    print("not on the home screen:", name, [n["text"] or n["content-desc"] for n in screen() if n["text"] or n["content-desc"]])


def drag(*points, hold=1.2):
    """Holds the first point, then moves through the others, each a place and how long to stay there."""
    x, y = map(int, points[0])
    c = f"input motionevent DOWN {x} {y}; sleep {hold}"
    for nx, ny, wait in points[1:]:
        for k in range(1, 9):
            c += f"; input motionevent MOVE {int(x + (nx - x) * k // 8)} {int(y + (ny - y) * k // 8)}"
        c += f"; sleep {wait}"
        x, y = int(nx), int(ny)
    shell(c + f"; input motionevent UP {x} {y}")
    time.sleep(2)


def ids(): return sorted(int(x) for x in re.findall(r"widget(\d+)\.xml", shell(f"ls /data/data/{APP}/shared_prefs")))


def places(i):
    a = json.loads(kept(f"widget{i}")["arranged"])["each"]
    print(f"widget {i}:", a)
    return a[0]


def pin():
    press("(?i)Add to home screen|Add automatically|Add")
    time.sleep(4)
