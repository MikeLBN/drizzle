// Drizzle, GPL v2.
package app.drizzle.engine;

import java.util.EnumMap;
import java.util.Map;

/** The mouse actions of a skin or a meter. */
final class Mouse {
    enum Touch {
        PRESS("Press", "LeftMouseDownAction"), CLICK("Tap", "LeftMouseUpAction"), DOUBLE("Double click", "LeftMouseDoubleClickAction"), RIGHT("Right click", "RightMouseUpAction"), MIDDLE("Middle click", "MiddleMouseUpAction"),
        SCROLL_UP("Tap to scroll up", "MouseScrollUpAction"), SCROLL_DOWN("Tap to scroll down", "MouseScrollDownAction"), OVER("Mouse over", "MouseOverAction"), LEAVE("Mouse leaves", "MouseLeaveAction");
        final String shown, option;
        Touch(String shown, String option) { this.shown = shown; this.option = option; }
    }

    private final Map<Touch, String> actions = new EnumMap<>(Touch.class);
    /** Off until a bang turns them on again, and gone for good. */
    private final java.util.Set<Touch> off = java.util.EnumSet.noneOf(Touch.class), gone = java.util.EnumSet.noneOf(Touch.class);

    void read(Reader r) { for (Touch t : Touch.values()) actions.put(t, r.action(t.option)); }

    private String own(Touch t) { return off.contains(t) || gone.contains(t) ? "" : actions.getOrDefault(t, ""); }

    /** A tap is a double click too where nothing else is meant for a click. */
    String get(Touch t) { return t == Touch.CLICK && own(Touch.CLICK).isEmpty() && own(Touch.PRESS).isEmpty() ? own(Touch.DOUBLE) : own(t); }

    boolean has(Touch t) { return !get(t).isEmpty(); }
    boolean clicks() { return has(Touch.CLICK) || has(Touch.PRESS); }
    boolean scrolls() { return has(Touch.SCROLL_UP) || has(Touch.SCROLL_DOWN); }
    boolean hovers() { return has(Touch.OVER) || has(Touch.LEAVE); }

    /** !DisableMouseAction and its like, with "LeftMouseUpAction|MouseOverAction" or "*". */
    void change(String bang, String which) {
        for (Touch t : Touch.values()) {
            boolean named = which.trim().equals("*");
            for (String s : which.split("\\|")) named |= s.trim().equalsIgnoreCase(t.option);
            if (!named) continue;
            switch (bang) {
                case "disable": off.add(t); break;
                case "enable": off.remove(t); break;
                case "toggle": if (!off.remove(t)) off.add(t); break;
                case "clear": gone.add(t);
            }
        }
    }
}
