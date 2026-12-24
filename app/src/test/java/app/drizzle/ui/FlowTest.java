package app.drizzle.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Skins on a screen of another shape. */
public class FlowTest {
    private static List<Flow.Box> boxes(float... v) { List<Flow.Box> l = new ArrayList<>(); for (int i = 0; i < v.length; i += 4) l.add(new Flow.Box(v[i], v[i + 1], v[i + 2], v[i + 3])); return l; }

    private static String s(List<Flow.Box> l) { StringBuilder b = new StringBuilder(); for (Flow.Box x : l) b.append(Math.round(x.x)).append(',').append(Math.round(x.y)).append(' '); return b.toString().trim(); }

    private static void fits(List<Flow.Box> l, float w, float h) {
        for (Flow.Box a : l) {
            assertTrue(s(l), a.x >= 0 && a.y >= 0 && a.x + a.w <= w + 1 && a.y + a.h <= h + 1);
            for (Flow.Box b : l) if (a != b) assertTrue(s(l), a.x + a.w <= b.x + 1 || b.x + b.w <= a.x + 1 || a.y + a.h <= b.y + 1 || b.y + b.h <= a.y + 1);
        }
    }

    @Test public void aColumnBecomesTwo() {
        List<Flow.Box> l = boxes(90, 100, 900, 400, 90, 520, 900, 400, 90, 940, 900, 400, 90, 1360, 900, 400);
        assertEquals(1, Flow.to(l, 1080, 2400, 2400, 1080, 20), 0);
        fits(l, 2400, 1080);
        assertEquals(l.get(0).x, l.get(1).x, 0);
        assertEquals(l.get(2).x, l.get(3).x, 0);
        assertEquals(l.get(0).y, l.get(2).y, 0);
        assertEquals("the gap stays", 420, l.get(1).y - l.get(0).y, 0.1f);
        assertEquals("in the middle, as before", l.get(0).x, 2400 - l.get(2).x - 900, 1);
    }

    @Test public void twoColumnsBecomeOne() {
        List<Flow.Box> l = boxes(200, 80, 900, 400, 200, 500, 900, 400, 1300, 80, 900, 400, 1300, 500, 900, 400);
        assertEquals(1, Flow.to(l, 2400, 1080, 1080, 2400, 20), 0);
        fits(l, 1080, 2400);
        for (Flow.Box b : l) assertEquals(l.get(0).x, b.x, 0);
        assertTrue(s(l), l.get(1).y < l.get(2).y);
    }

    @Test public void aRowStaysARow() {
        // three small ones side by side above a tall column
        List<Flow.Box> l = boxes(50, 100, 300, 200, 390, 100, 300, 200, 730, 100, 300, 200, 50, 320, 980, 700, 50, 1040, 980, 700);
        assertEquals(1, Flow.to(l, 1080, 2400, 2400, 1080, 20), 0);
        fits(l, 2400, 1080);
        assertEquals(l.get(0).y, l.get(2).y, 0);
        assertEquals(340, l.get(1).x - l.get(0).x, 0.1f);
    }

    @Test public void whatFitsStaysTogether() {
        List<Flow.Box> l = boxes(700, 1900, 300, 100, 700, 2020, 300, 100);
        assertEquals(1, Flow.to(l, 1080, 2400, 2400, 1080, 20), 0);
        fits(l, 2400, 1080);
        assertEquals(120, l.get(1).y - l.get(0).y, 0.1f);
        assertTrue("still at the lower right", l.get(0).x > 1200 && l.get(0).y > 540);
        // a foldable phone that opens
        l = boxes(90, 100, 900, 400, 90, 520, 900, 400);
        assertEquals(1, Flow.to(l, 1080, 2400, 2076, 2152, 20), 0);
        assertEquals("588,100 588,520", s(l));
    }

    @Test public void smallerOnlyWhenItMustBe() {
        List<Flow.Box> l = boxes(40, 100, 1000, 1100, 40, 1220, 1000, 1100);
        float s = Flow.to(l, 1080, 2400, 2400, 1080, 20);
        assertTrue("" + s, s < 1 && s > 0.8f);
        fits(l, 2400, 1080);
        // on top of each other stays so
        l = boxes(40, 100, 1000, 900, 100, 200, 300, 300);
        Flow.to(l, 1080, 2400, 2400, 1080, 20);
        assertTrue(s(l), l.get(1).x > l.get(0).x && l.get(1).x < l.get(0).x + l.get(0).w);
    }
}
