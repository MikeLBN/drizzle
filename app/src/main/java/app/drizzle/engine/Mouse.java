// Drizzle, GPL v2.
package app.drizzle.engine;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The mouse actions of a skin or a meter. */
final class Mouse {
    enum Touch {
        PRESS("Press", "LeftMouseDownAction"), CLICK("Tap", "LeftMouseUpAction"), DOUBLE("Double click", "LeftMouseDoubleClickAction"),
        RIGHT("Right click", "RightMouseUpAction", "RightMouseDownAction", "RightMouseDoubleClickAction"), MIDDLE("Middle click", "MiddleMouseUpAction", "MiddleMouseDownAction", "MiddleMouseDoubleClickAction"),
        BACK("Back button", "X1MouseUpAction", "X1MouseDownAction", "X1MouseDoubleClickAction"), FORWARD("Forward button", "X2MouseUpAction", "X2MouseDownAction", "X2MouseDoubleClickAction"),
        SCROLL_UP("Tap to scroll up", "MouseScrollUpAction", "MouseScrollRightAction"), SCROLL_DOWN("Tap to scroll down", "MouseScrollDownAction", "MouseScrollLeftAction"),
        OVER("Mouse over", "MouseOverAction"), LEAVE("Mouse leaves", "MouseLeaveAction");
        final String shown;
        /** The first one that a skin has is meant. A finger makes no difference between the others. */
        final List<String> options;
        Touch(String shown, String... options) { this.shown = shown; this.options = Arrays.asList(options); }
    }

    /** What no tap can do, but the menu of a held skin. */
    static final List<Touch> OTHER_BUTTONS = List.of(Touch.RIGHT, Touch.MIDDLE, Touch.BACK, Touch.FORWARD);

    private final Map<String, String> actions = new HashMap<>();
    /** Off until a bang turns them on again, and gone for good. */
    private final Set<String> off = new HashSet<>(), gone = new HashSet<>();

    void read(Reader r) { for (Touch t : Touch.values()) for (String o : t.options) actions.put(o, r.action(o)); }

    private String own(Touch t) {
        for (String o : t.options) {
            String a = off.contains(o) || gone.contains(o) ? "" : actions.getOrDefault(o, "");
            if (!a.isEmpty()) return a;
        }
        return "";
    }

    /** A tap is a double click too where nothing else is meant for a click. */
    String get(Touch t) { return t == Touch.CLICK && own(Touch.CLICK).isEmpty() && own(Touch.PRESS).isEmpty() ? own(Touch.DOUBLE) : own(t); }

    boolean has(Touch t) { return !get(t).isEmpty(); }
    boolean clicks() { return has(Touch.CLICK) || has(Touch.PRESS); }
    boolean scrolls() { return has(Touch.SCROLL_UP) || has(Touch.SCROLL_DOWN); }
    boolean hovers() { return has(Touch.OVER) || has(Touch.LEAVE); }

    /** !DisableMouseAction and its like, with "LeftMouseUpAction|MouseOverAction" or "*". */
    void change(String bang, String which) {
        for (Touch t : Touch.values()) for (String o : t.options) {
            boolean named = which.trim().equals("*");
            for (String s : which.split("\\|")) named |= s.trim().equalsIgnoreCase(o);
            if (!named) continue;
            switch (bang) {
                case "disable": off.add(o); break;
                case "enable": off.remove(o); break;
                case "toggle": if (!off.remove(o)) off.add(o); break;
                case "clear": gone.add(o);
            }
        }
    }
}
