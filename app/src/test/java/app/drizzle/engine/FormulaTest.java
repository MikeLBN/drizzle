package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class FormulaTest {
    private static void is(double want, String f) throws Exception { assertEquals(f, want, Formula.checked(f, n -> n.equals("m2") ? 7.0 : null), 1e-9); }

    @Test public void theSuitesOwn() throws Exception {
        is(27.75, "(15*1.85)");
        is(25.5, "(15*1.7)");
        is(480, "(482-2)");
        is(10.5, "(15*0.7)");
        is(500.0 * 1048576, "(500*1048576)");
        is(0, "m2 = 0");
        is(1, "m2 = 7");
    }

    @Test public void order() throws Exception {
        is(14, "2+3*4");
        is(-1, "-3+2");
        is(-5, "(5)-10");
        is(6, "2*-3+12");
        is(8, "2**3");
        is(1, "7 % 3");
        is(5, "1 = 1 ? 5 : 6");
        is(6, "1 > 2 ? 5 : 6");
        is(3, "round(3.14159)");
        is(3.14, "round(3.14159, 2)");
        is(4, "max(4, min(3, 9))");
        is(5, "clamp(9, 1, 5)");
        is(255, "0xff");
        is(Math.PI, "PI");
        is(-Math.PI / 2, "(-PI/2)");
        is(2, "sqrt(4)");
        is(1, "(m2 > 5) && (m2 < 9)");
    }

    @Test public void mistakes() {
        for (String s : new String[]{"(1+2", "nope + 1", "1/0", "min(1)", "3 +"}) assertThrows(s, Formula.Bad.class, () -> Formula.checked(s, n -> null));
    }
}
