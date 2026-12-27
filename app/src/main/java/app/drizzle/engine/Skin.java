// Drizzle, GPL v2. Follows Rainmeter's Skin and CommandHandler (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import android.graphics.Canvas;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** One running skin: reads its file, updates its measures and meters, draws them, and runs its actions. */
public final class Skin {
    public final Host host;
    /** The skins folder it is in. */
    public final Files files;
    /** "Suite\CPU" and "skin.ini". */
    public final String config, file;
    public int x, y, width, height;
    /** Milliseconds between updates; 0 or less means only on request. */
    public int updateEvery = 1000;
    int updates, defaultDivider = 1;
    boolean resized;
    /** Whether a tap stands for the mouse being over the skin right now. */
    public boolean over;
    private boolean closed;
    private int runDepth;

    final Parser parser;
    private final List<Measure> measures = new ArrayList<>();
    private final List<Meter> meters = new ArrayList<>();
    private final Mouse mouse = new Mouse();
    private int backMode, solid, solid2, skinWidth, skinHeight;
    private double solidAngle;
    private int[] margins = new int[4];
    private int bevel, light, dark;
    private Picture back;
    private Meter overMeter;
    private boolean dynamicSize;
    private String onRefresh = "", onUpdate = "", onClose = "", onScreen = "", onFocus = "", onUnfocus = "", onWake = "";
    /** AccurateText=1; without it text takes the room Windows' older drawing gave it. */
    boolean accurate;
    /** Milliseconds between the frames of a Bitmap meter's transition. */
    int transitionEvery = 100;
    private boolean transitions;
    /** Hidden by a bang; it still runs. */
    public boolean hidden;
    /** 0 to 255, how solid all of it is. */
    public int alpha = 255;
    private final Set<String> groups = new java.util.HashSet<>();
    private final Set<String> logged = Collections.synchronizedSet(new LinkedHashSet<>());

    Fonts fonts;
    private final Map<String, String> standIns = new LinkedHashMap<>();
    private final Set<String> seenFonts = new HashSet<>();
    private final boolean looking;
    /** For a skin on the PC's page, what the log would say of it, as level, section and message. Null for the others. */
    private Map<String, String[]> told;
    /** The files it was read from besides its own, in the order it reads them. */
    final Set<File> includes = new LinkedHashSet<>();
    /** What else it looked for in the skins folder, like pictures, for a skin on the PC's page. */
    private final Set<File> touched = Collections.synchronizedSet(new LinkedHashSet<>());
    public Map<String, String> variables() { return parser.variables(); }
    public List<File> includes() { return new ArrayList<>(includes); }
    public List<File> touched() { synchronized (touched) { return new ArrayList<>(touched); } }
    public String about(String key) { return parser.metadata.getOrDefault(Text.low(key), ""); }

    /** The files that a skin includes, also through others, without running it. */
    public static List<File> includes(Host host, Files files, String config, String file) {
        Skin s = new Skin(host, files, config, file, true);
        try { s.parser.load(s.path()); } catch (IOException | RuntimeException e) { /* what was found until then */ }
        return s.includes();
    }

    /** Which file each option of a skin counts from, by "section\nkey", without running it. */
    public static Map<String, File> origins(Host host, Files files, String config, String file) {
        Skin s = new Skin(host, files, config, file, true);
        s.parser.from = new LinkedHashMap<>();
        try { s.parser.load(s.path()); } catch (IOException | RuntimeException e) { /* what was found until then */ }
        return s.parser.from;
    }

    public Skin(Host host, Files files, String config, String file) throws IOException { this(host, files, config, file, false); load(); }

    private Skin(Host host, Files files, String config, String file, boolean looking) {
        this.host = host;
        this.files = files;
        this.config = config;
        this.file = file;
        this.looking = looking;
        parser = new Parser(this);
    }

    /** What a skin file says about itself, without running it. */
    public static final class Look {
        /** Measures and meters that don't work on the phone. */
        public final Set<String> missing = new LinkedHashSet<>();
        public final Map<String, String> metadata = new HashMap<>();
        public String error;
    }

    /** A skin only to be looked at: it's read and updated a few times, and its actions change nothing but its own looks. */
    public static Skin still(Host host, Files files, String config, String file) throws IOException {
        Skin s = new Skin(host, files, config, file, true);
        s.load();
        s.update();      // some show their first text only then
        s.update();
        return s;
    }

    /** One that runs for the PC's page only: like still, but it goes on, may load what it shows from the web, and remembers what went wrong. */
    public static Skin preview(Host host, Files files, String config, String file) throws IOException {
        Skin s = new Skin(host, files, config, file, true);
        s.told = Collections.synchronizedMap(new LinkedHashMap<>());
        s.load();
        s.update();
        return s;
    }
    public List<String[]> told() { synchronized (told) { return new ArrayList<>(told.values()); } }
    private void tell(Log.Level l, String section, String m) { if (told != null && told.size() < 100) told.put(section + "\n" + m, new String[]{l.shown, section == null ? "" : section, m}); }

    public static Look look(Host host, Files files, String config, String file) {
        Look l = new Look();
        Skin s = new Skin(host, files, config, file, true);
        try {
            s.parser.load(s.path());
            l.metadata.putAll(s.parser.metadata);
            boolean draws = false;
            for (String name : s.parser.sections) {
                Reader r = new Reader(s.parser, name, null, true);
                String type = r.text("Measure", "", false);
                if (!type.isEmpty()) {
                    String m = Measures.missing(type, r.text("Plugin", "", false), r, host.phone());
                    if (m != null) l.missing.add(m);
                    continue;
                }
                type = r.text("Meter", "", false);
                if (type.isEmpty()) continue;
                draws = true;
                if (!Meter.known(type)) l.missing.add(type + " meter");
            }
            if (!draws) l.error = "There is nothing to draw in it";
        } catch (IOException | RuntimeException e) { l.error = e.getMessage() == null ? e.toString() : e.getMessage(); }
        return l;
    }

    /** Remembers when a font isn't there. */
    void font(String face, boolean inline) {
        if (looking && told == null || !seenFonts.add(Text.low(face) + inline)) return;
        String s = fonts.standIn(face, inline), from = fonts.source(face, inline);
        if (s == null) { debug(null, "Font " + face + ": " + from); return; }
        standIns.put(face, s);
        notice(null, "The font " + face + " isn't here, using " + (from.startsWith("Android") || from.endsWith("Drizzle") ? s : s + ", " + from));
    }
    /** Fonts the skin asks for that aren't on the phone or in the suite, and what is used in their place. */
    public Map<String, String> standIns() { return standIns; }

    Phone phone() { return host.phone(); }

    /** What went wrong while the skin ran; each message once. The log has more. */
    public List<String> messages() { return new ArrayList<>(logged); }

    void error(String section, String m) { problem(Log.Level.ERROR, section, m); }
    void warning(String section, String m) { problem(Log.Level.WARNING, section, m); }
    void notice(String section, String m) { if (looking) tell(Log.Level.NOTICE, section, m); else host.log().notice(source(section), m); }
    void debug(String section, String m) { if (!looking) host.log().debug(source(section), m); }

    private String source(String section) { return config + "\\" + file + (section == null ? "" : " - [" + section + "]"); }

    private void problem(Log.Level l, String section, String m) {
        if (looking && told == null) return;
        if (!parser.ignored.isEmpty() && parser.aboutIgnored(m)) { debug(section, m + " (DrizzleIgnore)"); return; }
        if (looking) { tell(l, section, m); return; }
        if (logged.size() < 100) logged.add(section == null ? m : "[" + section + "] " + m);
        host.log().add(l, source(section), m, false);
    }

    String root() { int i = config.indexOf('\\'); return i < 0 ? config : config.substring(0, i); }
    String resources() { return Files.ROOT + root() + "\\@Resources\\"; }
    String path() { return Files.ROOT + config + "\\" + file; }
    /** A file of the skins folder, or one of the phone's own by its Windows path, like C:\Pictures\a.jpg. Null when it can't be reached. */
    File find(String path) { File f = files.find(path); if (told != null && f != null) touched.add(f); return f != null || path.startsWith("S:") ? f : phone().folder(path); }
    String absolute(String p) { return p.isEmpty() || Files.absolute(p) ? p : Files.ROOT + config + "\\" + p; }

    Measure measure(String name) { for (Measure m : measures) if (m.name.equalsIgnoreCase(name)) return m; return null; }
    Meter meter(String name) { for (Meter m : meters) if (m.name.equalsIgnoreCase(name)) return m; return null; }
    private Section section(String name) { Section s = measure(name); return s != null ? s : meter(name); }

    // ---- loading

    private void load() throws IOException {
        if (!looking) notice(null, "Refreshing skin");
        boolean debug = host.log().debug;
        if (debug) parser.watchOptions();
        parser.load(path());
        Reader r = new Reader(parser, "Rainmeter", null, false);
        skinWidth = r.whole("SkinWidth", 0);
        skinHeight = r.whole("SkinHeight", 0);
        for (String g : r.text("Group", "").split("\\|")) groups.add(Text.low(g.trim()));
        margins = r.p.toRect(r.text("BackgroundMargins", ""));
        backMode = r.whole("BackgroundMode", 0);
        bevel = r.whole("BevelType", 0);
        light = r.color("BevelColor", 0xFFFFFFFF);
        dark = r.color("BevelColor2", 0xFF000000);
        String picture = r.text("Background", "");
        if (!picture.isEmpty() && (backMode == 0 || backMode == 3 || backMode == 4)) {
            back = new Picture(this, "Rainmeter", "", false);
            back.read(r);
            back.load(picture);
        }
        solid = r.color("SolidColor", 0xFF808080);
        solid2 = r.color("SolidColor2", solid);
        solidAngle = r.number("GradientAngle", 0);
        dynamicSize = r.flag("DynamicWindowSize", false);
        mouse.read(r);
        tipsHidden = r.flag("ToolTipHidden", false);
        onRefresh = r.action("OnRefreshAction");
        onUpdate = r.action("OnUpdateAction");
        onClose = r.action("OnCloseAction");
        onScreen = r.action("OnDisplayMetricsChangeAction");
        onFocus = r.action("OnFocusAction");
        onUnfocus = r.action("OnUnfocusAction");
        onWake = r.action("OnWakeAction");
        accurate = r.whole("SyntaxVersion", 1) >= 2 || r.flag("AccurateText", false);
        transitionEvery = Math.max(16, r.whole("TransitionUpdate", 100));
        updateEvery = r.whole("Update", 1000);
        defaultDivider = r.whole("DefaultUpdateDivider", 1);

        File suite = files.find(resources() + "Fonts");
        List<File> local = new ArrayList<>();
        for (int i = 1; ; i++) {
            String f = r.text(i == 1 ? "LocalFont" : "LocalFont" + i, "");
            if (f.isEmpty()) break;
            File real = files.find(absolute(f));
            if (real != null && real.isFile()) local.add(real); else error(null, "Unable to load font: " + f);
        }
        fonts = local.isEmpty() ? host.fonts().suite(suite) : host.fonts().with(suite, local);

        if (debug && suite != null) debug(null, "Fonts of the suite: " + fonts.names());

        Meter previous = null;
        for (String s : parser.sections) {
            if (s.equalsIgnoreCase("Rainmeter") || s.equalsIgnoreCase("Variables") || s.equalsIgnoreCase("Metadata")) continue;
            Reader own = new Reader(parser, s, null, false);
            String type = own.text("Measure", "", false);
            if (!type.isEmpty()) {
                String plugin = own.text("Plugin", "", false);
                Measure m = Measures.create(type, plugin, this, s);
                measures.add(m);
                String no = m instanceof Measures.Missing ? null : Measures.missing(type, plugin, new Reader(parser, s, null, true), phone());
                if (no != null) { if (looking) tell(Log.Level.WARNING, s, "Android doesn't give " + no); else host.log().warning(source(s), "Android doesn't give " + no); }       // the skin's details say it too
                continue;
            }
            type = own.text("Meter", "", false);
            if (type.isEmpty()) continue;
            Meter m = Meter.create(type, this, s);
            if (m == null) continue;
            m.previous = previous;
            meters.add(previous = m);
        }
        if (meters.isEmpty()) throw new IOException("There is nothing to draw in " + config + "\\" + file);

        // where a meter is depends on the one it's in, so that comes first
        for (Meter m : meters) m.readContainer(m.reader());
        for (Measure m : measures) m.read(m.reader());
        for (Meter m : meters) { m.read(m.reader()); m.start(); }
        for (Measure m : measures) m.start();
        for (Meter m : meters) updateMeter(m, true);
        resize();
        update(true);
        if (debug) unused();
        if (!onRefresh.isEmpty()) run(onRefresh, null);
    }

    List<Measure> measures() { return measures; }
    boolean alive() { return !closed; }

    /** Which meter each one's "R" and "r" positions count from: the one before it in the same container. */
    void relate() {
        Map<Meter, Meter> last = new HashMap<>();
        for (Meter m : meters) m.items.clear();
        for (Meter m : meters) if (m.container != null) m.container.items.add(m);
        Meter previous = null;
        for (Meter m : meters) {
            if (m.container != null) { m.previous = last.getOrDefault(m.container, m.container); last.put(m.container, m); }
            else { m.previous = previous; previous = m; }
        }
    }

    private boolean music;
    /** NowPlaying needs a permission that only the user can give, so the app says so once. */
    void asksMusic() { if (!music && !looking) { music = true; host.asksMusic(this); } }

    private final Set<String> asks = new HashSet<>();
    /** Something else that needs a permission: "steps", "nearby", "sound" or "notify". */
    public void asks(String what) { if (!looking && asks.add(what)) host.asks(this, what); }

    /** For debug mode: options in the file that Drizzle never looked at, so they do nothing here. */
    private void unused() {
        menu();
        for (String s : parser.sections) {
            if (s.equalsIgnoreCase("Variables") || s.equalsIgnoreCase("Metadata") || measure(s) == null && meter(s) == null && !s.equalsIgnoreCase("Rainmeter")) continue;
            if (measure(s) instanceof Measures.Missing) continue;
            List<String> l = parser.unused(s);
            if (!l.isEmpty()) debug(s, "Options without effect here: " + String.join(", ", l));
        }
    }

    /** The skin leaves the screen; anything it still had planned is dropped. */
    public void close() {
        if (closed) return;
        if (!onClose.isEmpty()) run(onClose, null);
        closed = true;
        for (Measure m : measures) m.close();
    }

    // ---- updating

    private boolean updateMeasure(Measure m, boolean force) {
        if (force) m.counter = m.divider;
        if (m.divider < 0 && !force) return false;
        return m.update(m.dynamic && m.counter + 1 >= m.divider);
    }

    private boolean updateMeter(Meter m, boolean force) {
        if (force) m.counter = m.divider;
        if (m.divider < 0 && !force) return false;
        if (m.dynamic && m.counter + 1 >= m.divider) m.read(m.reader());
        return m.update();
    }

    public void update() { update(false); }

    /** For a skin that isn't updated as often as it asks: what is due only every so many updates counts those it missed. */
    public void update(int missed) {
        updates += missed;
        for (Measure m : measures) m.missed(missed);
        for (Meter m : meters) m.missed(missed);
        update(false);
    }

    private void update(boolean all) {
        if (closed) return;
        updates++;
        for (Measure m : measures) if (updateMeasure(m, all)) { m.didUpdate(); m.didChange(); }
        boolean draw = all;
        for (Meter m : meters) if (updateMeter(m, all)) { draw = true; m.didUpdate(); }
        if (dynamicSize) resized = true;
        if (draw || resized) redraw();
        if (!onUpdate.isEmpty()) run(onUpdate, null);
    }

    private void redraw() {
        if (resized) resize();
        host.redraw(this);
        if (transitions) return;
        for (Meter m : meters) if (m.moving()) { transitions = true; host.later(this::move, transitionEvery); return; }
    }

    /** The next frame of what moves by itself. */
    private void move() { transitions = false; if (!closed) redraw(); }

    /** The screen has another size now. */
    /** Whether something in it was made with the size of the screen, which most options read only once. */
    public boolean usesScreen;
    int screenWide() { usesScreen = true; return host.screenWidth(this); }
    int screenHigh() { usesScreen = true; return host.screenHeight(this); }

    public void screenChanged() { if (!closed && !onScreen.isEmpty()) run(onScreen, null); }

    private void resize() {
        resized = false;
        int w = Math.max(skinWidth, margins[0]), h = Math.max(skinHeight, margins[1]);
        for (Meter m : meters) if (m.container == null) { w = Math.max(w, m.x(false) + m.w); h = Math.max(h, m.y(false) + m.h); }
        width = w + margins[2];
        height = h + margins[3];
        // a picture as it is decides the size by itself
        if (back != null) { width = backMode == 0 ? back.width() : Math.max(width, back.width()); height = backMode == 0 ? back.height() : Math.max(height, back.height()); }
    }

    /** Draws at 0,0 in the skin's own pixels. */
    public void draw(Canvas c) {
        if (hidden || alpha == 0) return;
        int save = alpha < 255 ? c.saveLayerAlpha(0, 0, width, height, alpha) : c.save();
        c.clipRect(0, 0, width, height);
        if (backMode == 2) {
            if (solid != solid2) c.drawRect(0, 0, width, height, Meter.gradient(solid, solid2, solidAngle, 0, 0, width, height));
            else if (solid >>> 24 != 0) c.drawRect(0, 0, width, height, Meter.fill(solid, false));
            if (bevel != 0) Meter.bevel(c, 0, 0, width, height, bevel == 2 ? dark : light, bevel == 2 ? light : dark);
        } else if (back != null && back.bitmap != null) {
            android.graphics.RectF all = new android.graphics.RectF(0, 0, width, height);
            if (backMode == 4) back.tile(c, all); else back.stretch(c, all, backMode == 3 ? margins : new int[4]);
        }
        for (Meter m : meters) if (m.container == null) m.showAll(c);
        c.restoreToCount(save);
    }

    // ---- touch

    /** $MouseX$, [$MouseY:%] and so on: where the finger is in the meter or the skin, in pixels or as a part of it. */
    private String mouse(String a, Meter m, int px, int py) {
        if (!Text.low(a).contains("$mouse")) return a;
        int left = m == null ? 0 : m.x(false), top = m == null ? 0 : m.y(false), w = Math.max(1, m == null ? width : m.w), h = Math.max(1, m == null ? height : m.h);
        for (String[] k : new String[][]{{"MouseX:%", "" + (int) ((px - left + 1) * 100.0 / w)}, {"MouseY:%", "" + (int) ((py - top + 1) * 100.0 / h)}, {"MouseX", "" + (px - left)}, {"MouseY", "" + (py - top)}})
            a = a.replaceAll("(?i)\\[\\$" + k[0] + "\\]|\\$" + k[0] + "\\$", k[1]);
        return a;
    }

    private boolean act(Mouse.Touch t, int px, int py) {
        Meter m = at(px, py, a -> a.has(t));
        String a = (m == null ? mouse : m.mouse).get(t);
        if (a.isEmpty()) { if (t != Mouse.Touch.PRESS) debug(null, t.shown + " at " + px + "," + py + ": no action"); return false; }
        debug(m == null ? null : m.name, t.shown + " at " + px + "," + py + ": " + a);
        run(mouse(a, m, px, py), m);
        return true;
    }

    private boolean has(Mouse.Touch t) {
        if (mouse.has(t)) return true;
        for (Meter m : meters) if (!m.hidden && m.mouse.has(t)) return true;
        return false;
    }

    /** Whether taps on its sides work like a mouse wheel. */
    public boolean scrolls() { return has(Mouse.Touch.SCROLL_UP) || has(Mouse.Touch.SCROLL_DOWN); }

    /** The front meter at this place that has such an action, or null. */
    private Meter at(int px, int py, Predicate<Mouse> has) { for (int i = meters.size() - 1; i >= 0; i--) { Meter m = meters.get(i); if (!m.hidden && has.test(m.mouse) && m.touched(px, py)) return m; } return null; }

    /**
     * A finger has no wheel and doesn't hover. A tap on the left third of what scrolls is the wheel down, on its right third up;
     * a meter with its own click comes first. A tap is also the mouse coming over what is there. When that brings something
     * to light, like the other side of a skin, the tap was for that and the next one clicks. Else it clicks as well.
     */
    public boolean tap(int px, int py) {
        if (closed) return false;
        // a Button meter runs its own command, and then the mouse actions that it or the skin has, as in Rainmeter
        Frames.Button pushed = null;
        boolean own = false;
        for (int i = meters.size() - 1; i >= 0 && pushed == null; i--) {
            Meter m = meters.get(i);
            if (m instanceof Input.TextEdit && !m.hidden && m.touched(px, py)) { ((Input.TextEdit) m).edit(); return true; }
            if (m instanceof Frames.Button && ((Frames.Button) m).on(px, py)) {
                pushed = (Frames.Button) m;
                pushed.press();
                if (pushed.command.isEmpty()) continue;
                own = true;
                debug(m.name, "Button at " + px + "," + py + ": " + pushed.command);
                run(mouse(pushed.command, m, px, py), m);
                if (closed) return true;
            }
        }
        focus(true);
        Meter click = at(px, py, Mouse::clicks), wheel = at(px, py, Mouse::scrolls);
        boolean all = wheel == null && mouse.scrolls();
        if (!own && (wheel != null || all) && (click == null || click == wheel)) {
            int left = all ? 0 : wheel.x(false), wide = all ? width : wheel.w;
            Mouse.Touch t = px < left + wide / 3 ? Mouse.Touch.SCROLL_DOWN : px >= left + wide - wide / 3 ? Mouse.Touch.SCROLL_UP : null;
            if (t != null && (all ? mouse : wheel.mouse).has(t)) return act(t, px, py);
        }
        // the mouse is gone from where it was, and what that brings back isn't news
        if (at(px, py, Mouse::hovers) != overMeter) out();
        Set<Meter> before = new HashSet<>();
        for (Meter m : meters) if (!m.hidden) before.add(m);
        Meter button = click != null ? click : at(px, py, a -> a.has(Mouse.Touch.PRESS));
        if (hover(px, py) && pushed == null && !swapped(before, button, px, py)) return true;
        // only a right click is meant for it, like a cover that opens its player
        if (!own && click == null && !mouse.clicks() && at(px, py, m -> m.has(Mouse.Touch.RIGHT)) != null) return act(Mouse.Touch.RIGHT, px, py);
        boolean pressed = has(Mouse.Touch.PRESS) && act(Mouse.Touch.PRESS, px, py);
        return act(Mouse.Touch.CLICK, px, py) || pressed || pushed != null;
    }

    /**
     * Buttons often only change their looks under the mouse, some by showing another meter in their place. That tap was for the button.
     * It wasn't when it brought more buttons to light, or when there was nothing to click.
     */
    private boolean swapped(Set<Meter> before, Meter click, int px, int py) {
        if (click == null) return false;
        boolean more = false;
        for (Meter m : meters) if (!m.hidden && !before.contains(m) && taps(m)) more = true;
        if (!more || click.hidden) return true;
        Meter now = at(px, py, a -> a.clicks() || a.has(Mouse.Touch.PRESS));
        return now != click && now != null && Math.abs(now.w - click.w) * 3 <= click.w && Math.abs(now.h - click.h) * 3 <= click.h;
    }

    /** A place that does something when it's tapped, and a point in it to tap. */
    public static final class Spot {
        public final int left, top, right, bottom, x, y;
        Spot(int left, int top, int right, int bottom, int x, int y) { this.left = left; this.top = top; this.right = right; this.bottom = bottom; this.x = x; this.y = y; }
    }

    /** Where taps do something, for a home screen that only tells which area was tapped. The ones behind come first; when there are too many, those go. */
    public List<Spot> spots(int most) {
        List<Spot> l = new ArrayList<>();
        if (closed || hidden) return l;
        if (mouse.clicks() || mouse.hovers()) spot(l, null, 0, 0, width, height);
        if (mouse.scrolls()) { spot(l, null, 0, 0, width / 3, height); spot(l, null, width - width / 3, 0, width, height); }
        for (Meter m : meters) {
            if (!taps(m) || m.w <= 0 || m.h <= 0) continue;
            int x = m.x(false), y = m.y(false), third = m.w / 3;
            String does = m instanceof Frames.Button ? ((Frames.Button) m).command : "";
            for (Mouse.Touch t : Mouse.Touch.values()) does += m.mouse.get(t);
            does = Text.low(does);
            // a slider: where the finger is decides, so it gets several
            int across = does.contains("$mousex") ? 10 : 1, down = does.contains("$mousey") ? 10 : 1;
            if (across == 1 && down == 1 && m.mouse.scrolls()) {
                if (m.mouse.clicks() || m.mouse.hovers()) spot(l, m, x + third, y, x + m.w - third, y + m.h);
                spot(l, m, x, y, x + third, y + m.h);
                spot(l, m, x + m.w - third, y, x + m.w, y + m.h);
            } else for (int i = 0; i < across; i++) for (int k = 0; k < down; k++) spot(l, m, x + m.w * i / across, y + m.h * k / down, x + m.w * (i + 1) / across, y + m.h * (k + 1) / down);
        }
        return l.size() > most ? new ArrayList<>(l.subList(l.size() - most, l.size())) : l;
    }

    private static boolean taps(Meter m) { return !m.hidden && (m instanceof Input.TextEdit || m instanceof Frames.Button && !((Frames.Button) m).command.isEmpty() || m.mouse.clicks() || m.mouse.scrolls() || m.mouse.hovers() || m.mouse.has(Mouse.Touch.RIGHT) && !m.skin.mouse.clicks()); }

    /** Finds a point where nothing else is in front: the middle, or one near it. */
    private void spot(List<Spot> l, Meter m, int left, int top, int right, int bottom) {
        left = Math.max(0, left); top = Math.max(0, top); right = Math.min(width, right); bottom = Math.min(height, bottom);
        if (right <= left || bottom <= top) return;
        // a button's own command wants a point where its picture isn't empty, like on the line of a ring
        Frames.Button own = m instanceof Frames.Button && !((Frames.Button) m).command.isEmpty() ? (Frames.Button) m : null;
        for (Frames.Button b = own; ; b = null) {
            for (int i : new int[]{4, 3, 5, 2, 6, 1, 7}) for (int k : new int[]{4, 3, 5, 2, 6, 1, 7}) {
                int x = left + (right - left) * k / 8, y = top + (bottom - top) * i / 8;
                if (front(x, y) == m && (b == null || b.on(x, y))) { l.add(new Spot(left, top, right, bottom, x, y)); return; }
            }
            if (b == null) return;
        }
    }
    private Meter front(int x, int y) { for (int i = meters.size() - 1; i >= 0; i--) { Meter m = meters.get(i); if (taps(m) && m.touched(x, y)) return m; } return null; }

    /** What the mouse's other buttons would do here, as title and what to run. For the menu of a held skin. */
    public List<String[]> otherButtons(int px, int py) {
        List<String[]> l = new ArrayList<>();
        for (Mouse.Touch t : Mouse.OTHER_BUTTONS) { Meter m = at(px, py, a -> a.has(t)); if (m != null || mouse.has(t)) l.add(new String[]{t.shown, t.name()}); }
        return l;
    }
    public void press(String button, int px, int py) { if (!closed) act(Mouse.Touch.valueOf(button), px, py); }

    boolean tipsHidden;
    /** The tool tip that a mouse would bring up there, or "". */
    public String tip(int px, int py) {
        for (int i = meters.size() - 1; i >= 0; i--) {
            Meter m = meters.get(i);
            if (!m.hidden && !m.toolTip.isEmpty() && m.touched(px, py)) return (m.toolTitle.isEmpty() ? "" : m.withMeasures(m.toolTitle, 0, 1, 0, false) + "\n") + m.withMeasures(m.toolTip, 0, 1, 0, false);
        }
        return "";
    }

    private boolean focused;
    /** The skin that was tapped last has the focus, as a window that was clicked. */
    public void focus(boolean on) {
        if (closed || focused == on) return;
        focused = on;
        String a = on ? onFocus : onUnfocus;
        if (!a.isEmpty()) run(a, null);
    }
    /** The screen went on again. */
    public void woke() { if (!closed && !onWake.isEmpty()) run(onWake, null); }

    private void hover(Meter m, Mouse.Touch t) {
        String a = (m == null ? mouse : m.mouse).get(t);
        if (a.isEmpty()) return;
        debug(m == null ? null : m.name, t.shown + ": " + a);
        run(a, m);
    }

    /** The mouse comes over the skin and a meter. True when that showed something that was hidden. */
    private boolean hover(int px, int py) {
        Set<Meter> before = new HashSet<>();
        for (Meter m : meters) if (m.hidden) before.add(m);
        if (!over && mouse.has(Mouse.Touch.OVER)) { over = true; hover(null, Mouse.Touch.OVER); }
        Meter m = at(px, py, Mouse::hovers);
        if (m != overMeter) {
            out();
            overMeter = m;
            if (m != null) { over = true; hover(m, Mouse.Touch.OVER); }
        }
        for (Meter k : before) if (!k.hidden) return true;
        return false;
    }

    private void out() {
        Meter m = overMeter;
        overMeter = null;
        if (m != null) hover(m, Mouse.Touch.LEAVE);
    }

    /** The mouse leaves again: some seconds after the tap, or when something else is tapped. */
    public void leave() {
        if (!over) return;
        over = false;
        out();
        hover(null, Mouse.Touch.LEAVE);
    }

    /** The skin's own menu: title and action pairs. "-" is a separator. */
    public List<String[]> menu() {
        List<String[]> out = new ArrayList<>();
        Reader r = new Reader(parser, "Rainmeter", null, false);
        for (int i = 1; ; i++) {
            String num = i == 1 ? "" : Integer.toString(i), title = r.text("ContextTitle" + num, "");
            if (title.isEmpty()) break;
            String action = r.action("ContextAction" + num);
            if (action.isEmpty() && title.replace("-", "").length() > 0) break;
            out.add(new String[]{title, action});
        }
        return out;
    }

    // ---- actions

    /** Runs "[!Bang arg "arg 2"][!Bang]", one bang, or a program. */
    public void run(String action, Section at) {
        if (closed || runDepth > 20) return;
        runDepth++;
        try { command(action, at, true); } finally { runDepth--; }
    }

    private void command(String c, Section at, boolean many) {
        c = c.replaceFirst("^\\s+", "");
        if (c.isEmpty() || closed) return;
        if (c.charAt(0) == '!') {
            c = c.substring(1);
            if (Text.starts(c, 0, "RainmeterExecute")) c = c.substring(9);
            if (Text.starts(c, 0, "Execute")) { int i = c.indexOf('['); if (i >= 0) command(c.substring(i), at, true); return; }
            if (Text.starts(c, 0, "Rainmeter")) c = c.substring(9);
            int space = c.indexOf(' ');
            bang(space < 0 ? c : c.substring(0, space), space < 0 ? new ArrayList<>() : args(c.substring(space + 1), at), at);
            return;
        }
        if (many && c.charAt(0) == '[') {
            int depth = 0, start = -1;
            for (int i = 0; i < c.length() && !closed; i++) {
                char ch = c.charAt(i);
                if (ch == '[') { if (depth++ == 0) start = i + 1; }
                else if (ch == ']' && --depth == 0 && start >= 0) {
                    String one = c.substring(start, i).trim();
                    if (one.length() > 1 && "&#$\\".indexOf(one.charAt(0)) >= 0) {
                        String v = parser.replaceMeasures("[" + one + "]", at);
                        if (!v.equals("[" + one + "]")) { command(v, at, true); continue; }
                    }
                    if (Text.starts(one, 0, "!Delay ")) {
                        String rest = c.substring(i + 1);
                        int ms = parser.toInt(parser.replaceMeasures(one.substring(7).trim(), at), 0);
                        host.later(() -> run(rest, at), Math.max(0, ms));
                        return;
                    }
                    command(one, at, false);
                } else if (ch == '"' && c.startsWith("\"\"\"", i)) {
                    int end = c.indexOf("\"\"\"", i + 3);
                    if (end >= 0) i = end + 2;
                }
            }
            return;
        }
        if (Text.starts(c, 0, "playstop")) { host.play(null, false); return; }
        if (Text.starts(c, 0, "play ") || Text.starts(c, 0, "playloop ")) {
            boolean loop = Text.starts(c, 0, "playloop ");
            String f = absolute(Text.unquote(parser.replaceMeasures(c.substring(loop ? 9 : 5).trim(), at)));
            File sound = find(f);
            if (sound != null && sound.isFile()) host.play(sound, loop); else error(null, "Sound not found: " + f);
            return;
        }
        Measure m = measure(c);
        if (m != null) { command(m.string(0, 1, -1, false), at, true); return; }
        c = parser.replaceMeasures(c, at);
        String program = c, rest = "";
        if (c.startsWith("\"")) {
            int end = c.indexOf('"', 1);
            program = end < 0 ? c.substring(1) : c.substring(1, end);
            rest = end < 0 ? "" : c.substring(end + 1);
        } else if (!Text.starts(c, 0, Files.ROOT)) {        // a skin's own file may have spaces in its name
            int space = c.indexOf(' ');
            if (space > 0) { program = c.substring(0, space); rest = c.substring(space + 1); }
        }
        // [#U#] makes "[[!Update...]]", which Rainmeter takes for a program that doesn't exist
        if (program.isEmpty() || program.startsWith("[")) return;
        host.run(this, program, rest.trim());
    }

    List<String> words(String s) { return args(s, null); }

    /** Splits at spaces; "quoted" and """quoted "twice"""" parts stay whole. */
    List<String> args(String s, Section at) {
        List<String> out = new ArrayList<>();
        int i = 0, n = s.length();
        while (true) {
            while (i < n && s.charAt(i) == ' ') i++;
            if (i >= n) return out;
            int end;
            String a;
            if (s.startsWith("\"\"\"", i)) {
                end = s.indexOf("\"\"\" ", i + 3);
                if (end < 0) end = s.lastIndexOf("\"\"\"");
                if (end <= i) end = n;
                a = s.substring(Math.min(n, i + 3), end);
                i = end + 3;
            } else if (s.charAt(i) == '"') {
                end = s.indexOf('"', i + 1);
                a = s.substring(i + 1, end < 0 ? n : end);
                i = end < 0 ? n : end + 1;
            } else {
                end = s.indexOf(' ', i);
                if (end < 0) end = n;
                a = s.substring(i, end).replace("\"", "");
                i = end;
            }
            out.add(parser.replaceMeasures(a, at));
        }
    }

    /** Rainmeter's bangs for skins, their meters and measures: how many words each takes. One more names another skin, or "*" for all. */
    private static final Map<String, Integer> COUNTS = new HashMap<>();
    /** The bangs that also come with ...Group, for a group of skins. */
    private static final Set<String> FOR_SKINS = new HashSet<>();
    static {
        for (String s : ("redraw 0 update 0 refresh 0 setupdate 1 forceenablevisiblemode 0 hide 0 show 0 toggle 0 hidefade 0 showfade 0 togglefade 0 fadeduration 1 move 2 setanchor 2 setzoomfactor 1 zpos 1 changezpos 1 clickthrough 1 draggable 1 "
                + "snapedges 1 keeponscreen 1 autoselectscreen 1 settransparency 1 showblur 0 hideblur 0 toggleblur 0 addblur 1 removeblur 1 skincustommenu 0 setvariable 2 setoption 3 movemeter 3 pluginbang 1 "
                + "showmeter 1 hidemeter 1 togglemeter 1 updatemeter 1 updatemeasure 1 enablemeasure 1 disablemeasure 1 togglemeasure 1 pausemeasure 1 unpausemeasure 1 togglepausemeasure 1 commandmeasure 2 "
                + "enablemouseaction 2 disablemouseaction 2 clearmouseaction 2 togglemouseaction 2 setoptiongroup 3 "
                + "showmetergroup 1 hidemetergroup 1 togglemetergroup 1 updatemetergroup 1 updatemeasuregroup 1 enablemeasuregroup 1 disablemeasuregroup 1 togglemeasuregroup 1 pausemeasuregroup 1 unpausemeasuregroup 1 togglepausemeasuregroup 1 "
                + "commandmeasuregroup 2 enablemouseactiongroup 2 disablemouseactiongroup 2 clearmouseactiongroup 2 togglemouseactiongroup 2").replaceAll("(\\D) (\\d)", "$1=$2").split(" "))
            COUNTS.put(s.substring(0, s.indexOf('=')), s.charAt(s.length() - 1) - '0');
        FOR_SKINS.addAll(Arrays.asList("redraw update refresh hide show toggle hidefade showfade togglefade fadeduration zpos clickthrough draggable snapedges keeponscreen autoselectscreen settransparency setvariable".split(" ")));
    }
    /** What only Windows' desktop has. Skins use these for their looks there, so they are no error. */
    private static final Set<String> WINDOWS = new HashSet<>(Arrays.asList("forceenablevisiblemode setanchor clickthrough draggable snapedges keeponscreen autoselectscreen showblur hideblur toggleblur addblur removeblur traymenu lsboxhook".split(" ")));

    private void bang(String name, List<String> a, Section at) {
        String b = Text.low(name), first = a.isEmpty() ? "" : a.get(0), second = a.size() > 1 ? a.get(1) : "";
        if (looking && (b.equals("writekeyvalue") || b.equals("log") || b.startsWith("commandmeasure") || b.equals("pluginbang") || b.equals("sendkey") || b.equals("android") || b.indexOf(':') > 0)) return;
        if (b.indexOf(':') > 0) { if (named(b, name, a)) return; error(null, "Invalid bang: !" + name); return; }
        switch (b) {
            case "writekeyvalue": write(a); return;
            case "log": say(a); return;
            case "sendkey": if (!Extras.key(this, null, first)) error(null, "!SendKey: There is no key " + first); return;
            case "about": host.about(first, null); return;
            case "debug": aboutSkin(a); return;
            case "activateconfig": if (!a.isEmpty()) host.show(this, first, second); return;
            case "deactivateconfig": host.hide(this, a.isEmpty() ? config : first); return;
            case "toggleconfig": if (!a.isEmpty()) { if (host.skin(this, first) != null) host.hide(this, first); else host.show(this, first, second); } return;
            case "deactivateconfiggroup": for (Skin s : all()) if (s.groups.contains(Text.low(first))) host.hide(s, s.config); return;
            case "delay": return;
            case "resetstats": case "quit": debug(null, "!" + name + " does nothing on Android"); return;
            case "refreshapp": case "restart": host.refreshAll(); return;
            case "loadlayout": if (!a.isEmpty()) host.loadLayout(first); return;
            case "setwallpaper": if (!a.isEmpty()) wallpaper(first, second); return;
            case "setclip": host.copy(first); return;
            case "android": host.android(this, at == null ? null : at.name, a); return;
            case "manage": host.manage(); return;
            case "skinmenu": {
                Skin s = a.isEmpty() ? this : host.skin(this, first);
                if (s == null) warning(null, "!SkinMenu: \"" + first + "\" is not active"); else host.menu(s);
                return;
            }
            case "editskin": host.edit(this, a.isEmpty() ? config : first, a.isEmpty() ? file : second); return;
            case "setwindowposition": {
                Skin s = a.size() == 3 || a.size() == 5 ? host.skin(this, a.remove(a.size() - 1)) : this;
                if (s == null || a.size() != 2 && a.size() != 4) error(null, "!SetWindowPosition: Invalid parameters"); else s.place(a);
                return;
            }
        }
        if (WINDOWS.contains(b) || b.endsWith("group") && WINDOWS.contains(b.substring(0, b.length() - 5))) { debug(null, "!" + name + " does nothing on Android"); return; }
        if (b.endsWith("mouseactionskingroup")) {
            if (a.size() < 2) { error(null, "!" + name + ": Incorrect number of arguments"); return; }
            for (Skin s : all()) if (s.groups.contains(Text.low(second))) s.mouse.change(b.substring(0, b.length() - 20), first);
            return;
        }
        boolean skins = !COUNTS.containsKey(b) && b.endsWith("group") && FOR_SKINS.contains(b.substring(0, b.length() - 5));
        String plain = skins ? b.substring(0, b.length() - 5) : b;
        Integer count = COUNTS.get(plain);
        if (count == null) { error(null, "Invalid bang: !" + name); return; }
        int n = count;
        if (b.equals("setoption") && a.size() == 2 && at != null) a.add(0, at.name);
        // without the quotes around both
        if (b.equals("pluginbang") && a.size() == 2 && first.indexOf(' ') < 0) a = new ArrayList<>(List.of(first + " " + second));
        if (b.equals("commandmeasure") && a.size() == 1 && first.indexOf(' ') > 0) {
            a.clear();
            a.add(first.substring(0, first.indexOf(' ')));
            a.add(first.substring(first.indexOf(' ') + 1));
        }
        if (a.size() < n || skins && a.size() == n) { error(null, "!" + name + ": Incorrect number of arguments"); return; }
        if (skins) { for (Skin s : all()) if (s.groups.contains(Text.low(a.get(n)))) s.one(plain, name, a); }
        else if (a.size() == n) one(b, name, a);
        else if (a.get(n).equals("*") || a.get(n).isEmpty()) for (Skin s : all()) s.one(b, name, a);
        else {
            Skin s = host.skin(this, a.get(n));
            if (s != null) s.one(b, name, a); else warning(null, "!" + name + ": Skin \"" + a.get(n) + "\" is not active");
        }
    }

    /** The newer form that names the kind first: !Skin:Load, !WebParser:Refetch Measure, !TextEdit:Clear. */
    private boolean named(String b, String name, List<String> a) {
        int i = b.indexOf(':');
        String kind = b.substring(0, i), what = b.substring(i + 1);
        if (kind.equals("skin")) {
            String old = what.equals("load") ? "ActivateConfig" : what.equals("unload") ? "DeactivateConfig" : what.equals("toggle") ? "ToggleConfig" : what.equals("edit") ? "EditSkin" : null;
            if (old != null) bang(old, a, null);
            return old != null;
        }
        if (kind.equals("textedit")) {
            if (!Arrays.asList("focus", "dismiss", "submit", "select", "selectall", "settext", "scrollbyline", "resetscroll", "clear", "reset").contains(what)) return false;
            if (what.equals("dismiss")) return true;
            String who = a.isEmpty() ? "" : a.get(0), arg = a.size() > 1 ? a.get(1) : "";
            boolean any = false;
            for (Meter m : new ArrayList<>(meters)) if (m instanceof Input.TextEdit && (a.isEmpty() || m.name.equalsIgnoreCase(who) || Text.starts(who, 0, "Group=") && m.inGroup(who.substring(6)))) { ((Input.TextEdit) m).bang(what, arg); any = true; }
            if (!any) error(null, "!" + name + ": Meter [" + who + "] not found");
            return true;
        }
        Class<?> of = kind.equals("webparser") ? Web.class : kind.equals("actiontimer") ? Extras.ActionTimer.class : kind.equals("loop") ? Extras.Loop.class : kind.equals("nowplaying") ? Extras.NowPlaying.class : kind.equals("audio") ? Measures.Audio.class : null;
        if (of == null) return false;
        // without a name it is for the only measure of that kind
        String who = a.isEmpty() ? "" : a.get(0), rest = a.size() > 1 ? String.join(" ", a.subList(1, a.size())) : "";
        List<Measure> to = new ArrayList<>();
        for (Measure m : measures) if (of.isInstance(m) && (a.isEmpty() || m.name.equalsIgnoreCase(who) || Text.starts(who, 0, "Group=") && m.inGroup(who.substring(6)))) to.add(m);
        if (to.isEmpty() && a.size() == 1) { rest = who; for (Measure m : measures) if (of.isInstance(m)) to.add(m); if (to.size() > 1) to.clear(); }
        if (to.isEmpty()) error(null, "!" + name + ": Measure [" + who + "] not found");
        for (Measure m : to) m.command((what + " " + rest).trim());
        return true;
    }

    /** !SetWindowPosition: pixels or a part of the screen like "50%", from the other side with "R", and which point of the skin is meant. */
    private void place(List<String> a) {
        int[] at = new int[2];
        for (int i = 0; i < 2; i++) {
            int all = i == 0 ? host.screenWidth(this) : host.screenHeight(this), own = i == 0 ? width : height;
            double p = along(a.get(i), all), anchor = a.size() == 4 ? along(a.get(i + 2), own) : 0;
            at[i] = (int) Math.round(p - anchor);
        }
        host.move(this, at[0], at[1]);
    }
    private double along(String s, int all) {
        s = Text.low(s.trim()).replaceFirst("@\\d+$", "");
        boolean back = s.endsWith("r") || s.endsWith("b");
        if (back) s = s.substring(0, s.length() - 1);
        boolean part = s.endsWith("%");
        double v = parser.toDouble(part ? s.substring(0, s.length() - 1) : s, 0);
        if (part) v = v * all / 100;
        return back ? all - v : v;
    }

    private void say(List<String> a) {
        if (a.isEmpty()) return;
        Log.Level l = Log.Level.NOTICE;
        if (a.size() > 1) {
            l = null;
            for (Log.Level x : Log.Level.values()) if (x.shown.equalsIgnoreCase(a.get(1))) l = x;
            if (l == null) { error(null, "!Log: Invalid type"); return; }
        }
        host.log().add(l, source(null), a.get(0), true);
    }

    private void aboutSkin(List<String> a) {
        if (a.size() < 2) { host.about(a.isEmpty() ? "" : a.get(0), null); return; }
        Skin s = a.get(0).equalsIgnoreCase("Skin") ? host.skin(this, a.get(1)) : null;
        if (s != null) host.about("Skin", s); else error(null, a.size() == 2 && a.get(0).equalsIgnoreCase("Skin") ? "!Debug: Config not active: " + a.get(1) : "!Debug: Invalid parameters");
    }

    private List<Skin> all() { List<Skin> l = new ArrayList<>(); for (Skin s : host.skins()) l.add(s); return l; }

    private void one(String b, String name, List<String> a) {
        String first = a.isEmpty() ? "" : a.get(0);
        boolean group = b.endsWith("group");
        if (group) b = b.substring(0, b.length() - 5);
        if (Text.starts(first, 0, "Group=")) { group = true; first = first.substring(6); }
        switch (b) {
            case "redraw": redraw(); return;
            case "setupdate": updateEvery = parser.toInt(first, updateEvery); return;
            case "hide": case "hidefade": case "show": case "showfade": case "toggle": case "togglefade": hidden = b.startsWith("hide") || b.startsWith("toggle") && !hidden; host.redraw(this); return;
            case "settransparency": alpha = Math.max(0, Math.min(255, parser.toInt(first, 255))); host.redraw(this); return;
            case "move": host.move(this, parser.toInt(first, 0), parser.toInt(a.get(1), 0)); return;
            case "zpos": case "changezpos": host.front(this, parser.toInt(first, 0) > 0); return;
            case "fadeduration": return;
            case "skincustommenu": host.menu(this); return;
            case "pluginbang": { List<String> w = new ArrayList<>(Arrays.asList(first.trim().split("\\s+", 2))); if (w.size() == 2) one("commandmeasure", name, w); return; }
            case "enablemouseaction": case "disablemouseaction": case "clearmouseaction": case "togglemouseaction": {
                String how = b.substring(0, b.length() - 11), which = a.get(1);
                if (first.equalsIgnoreCase("Rainmeter") && !group) { mouse.change(how, which); return; }
                String who = group && !a.get(0).startsWith("Group=") ? a.get(1) : first, what = group && !a.get(0).startsWith("Group=") ? a.get(0) : which;
                need(name, who, group, each(who, group, meters, m -> m.mouse.change(how, what)));
                return;
            }
            case "update": update(false); return;
            case "refresh": host.refresh(this); return;
            case "setzoomfactor": host.zoom(this, parser.toDouble(first, 1) * 100); return;
            case "setvariable": {
                Double v = parser.formula(a.get(1));
                parser.setVariable(first, v == null || !a.get(1).endsWith(")") ? a.get(1) : Text.dropZeros(Text.fixed(v, 5)));
                return;
            }
            case "setoption": {
                String key = a.get(1), value = a.get(2);
                boolean any = each(first, group, measures, s -> option(s, key, value));
                any |= each(first, group, meters, s -> option(s, key, value));
                if (!any && first.equalsIgnoreCase("Rainmeter") && Text.starts(key, 0, "Context")) parser.set("Rainmeter", key, value);
                return;
            }
            case "showmeter": case "hidemeter": case "togglemeter": {
                String what = b;
                need(name, first, group, each(first, group, meters, m -> {
                    m.hidden = what.equals("hidemeter") || what.equals("togglemeter") && !m.hidden;
                    parser.set(m.name, "Hidden", m.hidden ? "1" : "0");
                }));
                resized = true;
                return;
            }
            case "movemeter": {
                int nx = parser.toInt(a.get(0), 0), ny = parser.toInt(a.get(1), 0);
                need(name, a.get(2), false, each(a.get(2), false, meters, m -> { parser.set(m.name, "X", nx + ""); parser.set(m.name, "Y", ny + ""); m.read(m.reader()); }));
                resized = true;
                return;
            }
            case "updatemeter":
                need(name, first, group, each(first, group, meters, m -> { if (updateMeter(m, true)) m.didUpdate(); }));
                resized = true;
                return;
            case "updatemeasure":
                need(name, first, group, each(first, group, measures, m -> { if (updateMeasure(m, true)) { m.didUpdate(); m.didChange(); } }));
                return;
            case "enablemeasure": case "disablemeasure": case "togglemeasure": {
                String what = b;
                need(name, first, group, each(first, group, measures, m -> { m.disabled = what.equals("disablemeasure") || what.equals("togglemeasure") && !m.disabled; parser.set(m.name, "Disabled", m.disabled ? "1" : "0"); }));
                return;
            }
            case "pausemeasure": case "unpausemeasure": case "togglepausemeasure": {
                String what = b;
                need(name, first, group, each(first, group, measures, m -> { m.paused = what.equals("pausemeasure") || what.equals("togglepausemeasure") && !m.paused; parser.set(m.name, "Paused", m.paused ? "1" : "0"); }));
                return;
            }
            case "commandmeasure": need(name, first, group, each(first, group, measures, m -> m.command(a.get(1)))); return;
        }
        warning(null, "!" + name + " isn't supported on Android");
    }

    private void wallpaper(String file, String position) {
        File f = find(absolute(file));
        if (f != null && f.isFile()) host.wallpaper(f, Text.low(position)); else error(null, "!SetWallpaper: File not found: " + file);
    }

    private void option(Section s, String key, String value) {
        s.dynamic = true;       // read again at the next update
        if (value.isEmpty()) parser.remove(s.name, key); else parser.set(s.name, key, value);
    }

    private void need(String bang, String name, boolean group, boolean found) { if (!found && !group && !name.equals("*")) { if (bang.equalsIgnoreCase("CommandMeasure")) warning(null, "!" + bang + ": [" + name + "] not found"); else error(null, "!" + bang + ": [" + name + "] not found"); } }

    private static <T extends Section> boolean each(String name, boolean group, List<T> all, Consumer<T> what) {
        Predicate<T> is = name.equals("*") && !group ? s -> true : group ? s -> s.inGroup(name) : s -> s.name.equalsIgnoreCase(name);
        boolean any = false;
        for (T s : new ArrayList<>(all)) if (is.test(s)) { what.accept(s); any = true; }
        return any;
    }

    private void write(List<String> a) {
        if (a.size() < 3) { error(null, "!WriteKeyValue: Invalid parameters"); return; }
        String to = a.size() > 3 ? absolute(a.get(3)) : path();
        File f = files.find(to);
        if (f == null || !f.isFile()) { error(null, "!WriteKeyValue: File not found: " + to); return; }
        debug(null, "!WriteKeyValue: Writing to: " + to);
        Double v = a.get(2).endsWith(")") ? parser.formula(a.get(2)) : null;
        try { Ini.write(f, a.get(0), a.get(1), v == null ? a.get(2).replaceAll("\r\n|\r|\n", "#CRLF#") : Text.dropZeros(Text.fixed(v, 5))); }
        catch (IOException e) { error(null, "!WriteKeyValue: Failed to write to: " + to + ": " + e.getMessage()); }
    }

    // ---- for the log's Skins page

    /** One measure as Rainmeter shows it: its number and its text. */
    public static final class Value {
        public final String name, number, text;
        /** The range and what the phone doesn't tell; "" for variables. */
        public final String more;
        Value(String name, String number, String text, String more) { this.name = name; this.number = number; this.text = text; this.more = more; }
    }

    private static String cut(String s) { return s == null ? "" : s.length() > 256 ? s.substring(0, 255) + "…" : s; }
    private static String plain(double v) { return Text.dropZeros(Text.fixed(v, 5)); }

    public List<Value> measureValues() {
        List<Value> l = new ArrayList<>();
        for (Measure m : measures) l.add(new Value(m.name, m.known ? plain(m.value()) : Measure.NO_DATA, cut(m.string(Measure.NO_SCALE, 1, -1, false)),
                "Min value: " + plain(m.min) + "\nMax value: " + plain(m.max) + (m.known ? "" : "\nThe phone doesn't give this value") + (m.estimated ? "\nAn estimate" : "") + (m.disabled ? "\nDisabled" : "") + (m.paused ? "\nPaused" : "")));
        return l;
    }

    public List<Value> variableValues() {
        List<Value> l = new ArrayList<>();
        for (Map.Entry<String, String> e : parser.variables().entrySet()) l.add(new Value(e.getKey(), "", cut(e.getValue()), ""));
        return l;
    }

    /** What a text with #Variables# and [Measures], or a formula, comes to right now. */
    public String evaluate(String text, boolean formula) {
        String s = parser.replaceMeasures(parser.replaceVariables(text, null, true), null);
        if (!formula) return cut(s);
        try { return plain(Formula.eval(s, parser::nameInFormula)); } catch (Formula.Bad e) { return "Formula failed to parse: " + e.getMessage(); }
    }

    // ---- for tests

    /** The text a String meter shows. */
    public String shown(String meter) { Meter m = meter(meter); return m instanceof Meters.Str ? ((Meters.Str) m).shown() : null; }
    /** x, y, width and height of a meter. */
    public int[] place(String meter) { Meter m = meter(meter); return m == null ? null : new int[]{m.x(false), m.y(false), m.w, m.h}; }
    public List<String> meterNames() { List<String> l = new ArrayList<>(); for (Meter m : meters) l.add(m.name); return l; }
    public String option(String section, String key) { return parser.get(section, key); }
}
