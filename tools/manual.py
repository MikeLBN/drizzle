"""Makes assets/editor/manual.json from a clone of github.com/rainmeter/rainmeter-docs: python3 tools/manual.py CLONE
Only names, page addresses and anchors, none of the text: that is CC BY-NC-SA 3.0, and the phone loads it from docs.rainmeter.net when someone asks for it."""
import glob
import html
import json
import os
import re
import sys

root = os.path.join(sys.argv[1], "source", "manual")
pages, groups = [], {}


def page(address):
    if address not in pages:
        pages.append(address)
    return pages.index(address)


def add(group, name, address, anchor):
    groups.setdefault(group, {}).setdefault(name.lower(), [page(address), anchor])


def names(term):
    """A dt's names: MeasureName, MeasureName2, MeasureName3... is measurename and, for any number, measurename#."""
    term = re.sub(r"<small>.*?</small>", "", term, flags=re.S)
    term = re.sub(r"<em>\s*[Nn]\s*</em>", "#", term)
    l = [html.unescape(re.sub(r"<[^>]+>", "", n)) for c in re.findall(r"<code[^>]*>(.*?)</code>", term, re.S) for n in re.split(r",|\s\.\.\s|\s", c)]
    return [n.strip().rstrip(".") for n in l if n.strip(" .")]


def terms(text, group, address, valid=r"@?[A-Za-z][A-Za-z0-9]*#?"):
    for attributes, term in re.findall(r"<dt([^>]*)>(.*?)</dt>", text, re.S):
        anchor = re.search(r'id="([^"]+)"', attributes)
        l = [n for n in names(term) if re.fullmatch(valid, n)]
        for n in l:
            # without an anchor the page still has the name in the term
            add(group, n, address, anchor.group(1) if anchor else "=" + n)
            inner = re.search(r'<code id="([^"]+)"', term)
            if inner:
                add(group, inner.group(1), address, inner.group(1))
            m = re.fullmatch(r"(.*[A-Za-z])([3-9])", n)
            if m:
                add(group, m.group(1) + "#", address, anchor.group(1) if anchor else "=" + n)


def read(path):
    text = open(os.path.join(root, path), encoding="utf-8").read()
    address = re.search(r"^permalink: (.*)$", text, re.M).group(1).strip().replace("index.html", "")
    return text, address if address.endswith("/") else address + "/"


general = {"measures/general-options/": "measure", "meters/general-options/": "meter"}
for path in sorted(glob.glob("**/*.html", root_dir=root, recursive=True)):
    text, address = read(path)
    kind, _, rest = path.partition("/")
    if kind in ("measures", "meters") and rest != "index.html":
        one = kind[:-1]
        if rest.startswith("general-options/"):
            terms(text, "image" if "image-options" in rest else one, address)
            continue
        name = rest.replace("/index", "").removesuffix(".html")
        if "/" in name:
            terms(text, f"{one} {name.split('/')[0]}", address)
            continue
        group = f"{one} {name}"
        add(group, "", address, "")
        # options are the terms before its commands
        cut = re.search(r'<h2[^>]*id="(MeasureCommands|measureCommands|Bangs)"', text)
        end = re.search(r"<h2(?![^>]*alert)", text[cut.end():]) if cut else None
        options = text[:cut.start()] + (text[cut.end() + end.start():] if end else "") if cut else text
        if name == "shape":
            for attributes, term in re.findall(r"<dt([^>]*)>(.*?)</dt>", text, re.S):
                anchor = re.search(r'id="([^"]+)"', attributes)
                if anchor and anchor.group(1) != "Shape":
                    for n in names(term):
                        if re.fullmatch(r"[A-Za-z]+\d?", n):
                            add("shape", n, address, anchor.group(1))
            text2 = re.search(r'<dt id="Shape">.*?</dt>', text, re.S).group(0)
            terms(text2, group, address)
        else:
            terms(options, group, address)
        if "image-options" in text and one == "meter":
            groups[group]["*"] = "image"
    elif path == "bangs.html":
        for attributes, term in re.findall(r"<dt([^>]*)>(.*?)</dt>", text, re.S):
            anchor = re.search(r'id="([^"]+)"', attributes)
            for n in names(term):
                n = n.strip("[]")
                if anchor and re.fullmatch(r"![A-Za-z]+|Play|PlayLoop|PlayStop", n):
                    add("bang", n, address, anchor.group(1))
    elif path == "scale-and-zoom.html":
        add("bang", "!SetZoomFactor", address, "SetZoomFactor")
    elif path == "mouse-actions.html":
        terms(text, "mouse", address)
    elif path == "groups.html":
        for g in ("measure", "meter", "rainmeter"):
            add(g, "Group", address, "Group")
    elif path.startswith("skins/rainmeter-section/"):
        terms(text, "rainmeter", address)
        if path.endswith("section/index.html"):
            add("section", "Rainmeter", address, "")
    elif path == "skins/metadata-section.html":
        terms(text, "metadata", address)
        add("section", "Metadata", address, "")
    elif path == "skins/include-option.html":
        for n in ("@Include", "@Include#"):
            add("any", n, address, "Include")
    elif path == "variables/index.html":
        add("section", "Variables", address, "")
    elif path in ("variables/built-in-variables.html", "variables/mouse-variables.html"):
        for attributes, term in re.findall(r"<dt([^>]*)>(.*?)</dt>", text, re.S):
            anchor = re.search(r'id="([^"]+)"', attributes)
            for n in names(term):
                if anchor and re.fullmatch(r"#[^#]+#|\$[^$]+\$|\[\$?[^\]]+\]", n):
                    add("variable", re.sub(r"\d+(?=#$)|@N(?=#$)|@#(?=#$)", "", n), address, anchor.group(1))

# other names of the same measures
for name, other in {"netin": "net", "netout": "net", "nettotal": "net", "physicalmemory": "memory", "swapmemory": "memory", "win7audio": "audio"}.items():
    groups["measure " + name] = "measure " + other

out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/main/assets/editor/manual.json")
with open(out, "w", encoding="utf-8") as f:
    json.dump({"pages": pages, "groups": groups}, f, separators=(",", ":"), ensure_ascii=False)
print(os.path.getsize(out), "bytes,", len(pages), "pages,", sum(len(g) for g in groups.values() if isinstance(g, dict)), "names")
