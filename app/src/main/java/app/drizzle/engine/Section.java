// Drizzle, GPL v2. Follows Rainmeter's Section and Group (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.util.HashSet;
import java.util.Set;

/** What measures and meters have in common. */
public abstract class Section {
    public final Skin skin;
    public final String name;
    boolean dynamic;
    int divider = 1, counter = 1;
    String onUpdate = "";
    private final Set<String> groups = new HashSet<>();

    Section(Skin skin, String name) { this.skin = skin; this.name = name; }

    void read(Reader r) {
        int d = r.whole("UpdateDivider", skin.defaultDivider);
        if (d != divider) counter = divider = d;
        dynamic = r.flag("DynamicVariables", false);
        onUpdate = r.action("OnUpdateAction");
        groups.clear();
        for (String g : r.text("Group", "").split("\\|")) if (!g.trim().isEmpty()) groups.add(Text.low(g.trim()));
    }

    abstract Reader reader();

    boolean inGroup(String g) { return groups.contains(Text.low(g.trim())); }

    boolean count() {
        if (++counter < divider) return false;
        counter = 0;
        return true;
    }

    void missed(int updates) { if (divider > 1) counter = Math.min(divider - 1, counter + updates); }

    void didUpdate() { if (!onUpdate.isEmpty()) skin.run(onUpdate, this); }
}
