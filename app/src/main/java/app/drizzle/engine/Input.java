// Drizzle, GPL v2. Follows Rainmeter's TextEdit meter and InputText (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What the user can type into. A wallpaper has no keyboard, so the app asks in a small window. */
final class Input {
    private Input() {}

    static final class TextEdit extends Meters.Str {
        private String text = "", initial, submit = "", focus = "", dismiss = "", pattern = "", hint = "", inputCase = "";
        private boolean multiline, readOnly, password, numbers, typed;
        private int most;
        private TextLine.Look own, faint;

        TextEdit(Skin s, String n) { super(s, n); }

        @Override void read(Reader r) {
            super.read(r);
            own = look;
            most = r.whole("MaxLength", 0);
            multiline = r.flag("Multiline", false);
            readOnly = r.flag("ReadOnly", false);
            password = r.flag("Password", false);
            inputCase = Text.low(r.text("InputCase", ""));
            String f = Text.low(r.text("InputFilter", "none"));
            numbers = f.equals("numeric") || f.equals("integer") || f.equals("decimal");
            pattern = f.equals("numeric") ? "[0-9]*" : f.equals("integer") ? "-?[0-9]*" : f.equals("decimal") ? "-?[0-9]*\\.?[0-9]*" : f.equals("regexp") ? r.text("InputRegExp", ".*") : "";
            String first = r.text("InitialText", "");
            if (!typed && !first.equals(initial)) text = shape(first);
            initial = first;
            submit = r.action("OnSubmitAction");
            focus = r.action("OnFocusAction");
            dismiss = r.action("OnDismissAction");
            hint = r.text("PlaceholderText", "");
            faint = new TextLine.Look();
            faint.accurate = own.accurate;
            faint.smooth = own.smooth;
            faint.color = r.color("PlaceholderFontColor", (int) ((own.color >>> 24) * 0.4) << 24 | own.color & 0xFFFFFF);
            faint.face = r.text("PlaceholderFontFace", own.face);
            if (faint.face.isEmpty()) faint.face = own.face;
            faint.points = (float) r.number("PlaceholderFontSize", own.points);
            faint.weight = own.weight;
            faint.italic = own.italic;
            String style = Text.low(r.text("PlaceholderStringStyle", ""));
            if (!style.isEmpty()) style(faint, style);
        }

        private String shape(String s) {
            if (!multiline) s = s.replace("\n", " ");
            if (most > 0 && s.length() > most) s = s.substring(0, most);
            return inputCase.equals("upper") ? s.toUpperCase(java.util.Locale.ROOT) : inputCase.equals("lower") ? Text.low(s) : s;
        }

        @Override String text() {
            boolean none = text.isEmpty();
            look = none ? faint : own;
            if (none) return hint;
            return password ? String.join("", Collections.nCopies(text.length(), "●")) : text;
        }

        private void refresh() { read(reader()); set(text()); skin.resized = true; skin.host.redraw(skin); }

        /** Asks for the text. OK stands for the Enter key. */
        void edit() {
            if (readOnly) return;
            if (!focus.isEmpty()) skin.run(focus, this);
            Host.Question q = new Host.Question();
            q.text = text;
            q.hint = hint;
            q.password = password;
            q.numbers = numbers;
            q.lines = multiline;
            q.most = most;
            skin.host.ask(skin, q, answer -> {
                if (!skin.alive()) return;
                if (answer != null) {
                    String s = shape(answer);
                    if (match(s) == null) { skin.notice(name, "The text doesn't fit the InputFilter"); return; }
                    text = s;
                    typed = true;
                    refresh();
                    if (!submit.isEmpty()) skin.run(submit, this);
                } else if (!dismiss.isEmpty()) skin.run(dismiss, this);
            });
        }

        /** The groups of the filter, or null when the text isn't allowed. */
        private String[] match(String s) {
            if (pattern.isEmpty()) return new String[]{s};
            try {
                Regex.Match m = Regex.of("^(?:" + pattern + ")$").find(s, 0);
                if (m == null) return null;
                String[] g = new String[m.count()];
                for (int i = 0; i < g.length; i++) g[i] = m.group(i);
                return g;
            } catch (Regex.Bad | Regex.TooMuch e) { return new String[]{s}; }
        }

        /** [$Input] and [$Input:Match1]. */
        String input(int group) {
            if (group == 0) return text;
            String[] g = match(text);
            return g == null || group >= g.length ? "" : g[group];
        }

        void bang(String what, String arg) {
            switch (what) {
                case "focus": case "select": case "selectall": if (what.equals("focus")) edit(); return;
                case "submit": if (!submit.isEmpty()) skin.run(submit, this); return;
                case "settext": text = shape(arg); typed = true; refresh(); return;
                case "clear": text = ""; typed = true; refresh(); return;
                case "reset": typed = false; text = shape(initial); refresh();
            }
        }
    }

    /** The InputText plugin. */
    static final class InputText extends Measure {
        private static final String TOKEN = "$UserInput$";
        private static final String[] OPTIONS = {"DefaultValue", "X", "Y", "W", "H", "FontFace", "FontSize", "FontColor", "SolidColor", "StringStyle", "StringAlign", "InputLimit", "InputNumber", "Password", "FocusDismiss", "TopMost"};
        private String input = "";
        private boolean open;
        InputText(Skin s, String n) { super(s, n); }
        @Override void measure() {}
        @Override String ownString() { return substitute(input); }

        private static final class Step { String variable, command = ""; Host.Question q; boolean asks; }

        private Host.Question question(Reader r) {
            Host.Question q = new Host.Question();
            for (String o : OPTIONS) apply(q, o, r.text(o, ""));
            return q;
        }
        private void apply(Host.Question q, String option, String v) {
            if (v.isEmpty()) return;
            switch (option) {
                case "DefaultValue": q.text = v; break;
                case "InputLimit": q.most = skin.parser.toInt(v, 0); break;
                case "InputNumber": q.numbers = skin.parser.toInt(v, 0) != 0; break;
                case "Password": q.password = skin.parser.toInt(v, 0) != 0;
            }
        }

        @Override void command(String c) {
            if (open) return;
            c = c.trim();
            Reader r = reader();
            List<Step> steps = new ArrayList<>();
            int space = c.indexOf(' ');
            if (space < 0) {        // one word: the variable that gets the text
                Step s = new Step();
                s.variable = c;
                s.q = question(r);
                s.asks = true;
                steps.add(s);
            } else {
                if (!c.substring(0, space).equalsIgnoreCase("ExecuteBatch")) { skin.warning(name, "!CommandMeasure: Unknown command: " + c.substring(0, space)); return; }
                String range = c.substring(space + 1).trim().split("\\s+")[0];
                int first = 1, last = 10_000;
                if (!range.equalsIgnoreCase("All")) {
                    String[] p = range.split("-");
                    int a = Text.whole(p[0], 0), b = p.length > 1 ? Text.whole(p[1], 0) : a;
                    if (a > 0 && b > 0) { first = a; last = b; }
                }
                for (int i = first; i <= last; i++) {
                    String line = r.action("Command" + i);
                    if (line.isEmpty()) break;
                    Step s = new Step();
                    s.q = question(r);
                    for (String o : OPTIONS) line = take(s.q, line, o);
                    s.command = line;
                    s.asks = Text.low(line).contains(Text.low(TOKEN));
                    steps.add(s);
                }
            }
            next(steps, 0, r.action("OnDismissAction"));
        }

        /** Takes a DefaultValue="x" out of a command line. */
        private String take(Host.Question q, String line, String option) {
            int i = Text.low(line).indexOf(" " + Text.low(option) + "=");
            if (i < 0) return line;
            int from = i + option.length() + 2, end;
            String v;
            if (from < line.length() && line.charAt(from) == '"') { end = line.indexOf('"', from + 1); if (end < 0) end = line.length(); v = line.substring(from + 1, end); end = Math.min(line.length(), end + 1); }
            else { end = from; while (end < line.length() && " \t\"".indexOf(line.charAt(end)) < 0) end++; v = line.substring(from, end); }
            apply(q, option, skin.parser.replaceMeasures(v, this));
            return line.substring(0, i) + line.substring(end);
        }

        private void next(List<Step> steps, int at, String dismiss) {
            for (int i = at; i < steps.size() && skin.alive(); i++) {
                Step s = steps.get(i);
                if (!s.asks) { skin.run(s.command, null); continue; }
                int then = i + 1;
                open = true;
                skin.host.ask(skin, s.q, answer -> {
                    open = false;
                    if (!skin.alive()) return;
                    if (answer == null) { if (!dismiss.isEmpty()) skin.run(dismiss, null); return; }
                    input = answer.trim();
                    if (s.variable != null) skin.parser.setVariable(s.variable, input);
                    else { int k = Text.low(s.command).indexOf(Text.low(TOKEN)); skin.run(s.command.substring(0, k) + input + s.command.substring(k + TOKEN.length()), null); }
                    next(steps, then, dismiss);
                });
                return;
            }
        }
    }
}
