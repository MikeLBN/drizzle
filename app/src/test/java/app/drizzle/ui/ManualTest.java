package app.drizzle.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Parts of a page like the manual's, and nothing in them that could do something. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ManualTest {
    private static final String AT = "https://docs.rainmeter.net/manual/x/", PAGE = "<html><body><nav><a href='/'>Menu</a><dl></dl></nav><h1 class=\"t\">X</h1><hr /><p>About X.</p><div><h2 class=\"alert-heading\">Note</h2>Mind.</div>\n<h2>Options</h2><dl>"
            + "<dt>General</dt><dd>All.</dd><dt id=\"One\"><code>One</code> <small>Default: <code>0</code></small></dt><dd><p>First &lt;b&gt; &amp; <a href=\"!y/#Z\" onclick=\"bad()\">y</a>, <a href=\"#Two\">two</a>.</p><dl><dt>In it</dt><dd>deep</dd></dl></dd>"
            + "<dt id=\"Two\"><code id=\"Old\">Two</code></dt><dd>Second<br>line<img src=x onerror=bad()><script>bad('<p>')</script></dd><dt><code>Bare</code></dt><dd>No id.</dd></dl><h2 id=\"More\">More</h2><p>Text</p><h3>Sub</h3><p>x</p><h2>End</h2></body></html>";

    private static String part(String id) throws Exception { return Manual.clean(Manual.cut(PAGE, id), AT).toString().replace("\\/", "/"); }

    @Test public void parts() throws Exception {
        assertEquals("[[\"p\",\"About X.\"],[\"div\",[\"h2\",\"Note\"],\"Mind.\"],\"\\n\"]", part(""));
        assertEquals("[[\"dt\",[\"code\",\"One\"],\" \",[\"small\",\"Default: \",[\"code\",\"0\"]]],[\"dd\",[\"p\",\"First <b> & \",[\"a\",\"https://docs.rainmeter.net/manual/y/#Z\",\"y\"],\", \",[\"a\",\"https://docs.rainmeter.net/manual/x/#Two\",\"two\"],\".\"],[\"dl\",[\"dt\",\"In it\"],[\"dd\",\"deep\"]]]]", part("One"));
        assertEquals("[[\"dt\",[\"code\",\"Two\"]],[\"dd\",\"Second\",[\"br\"],\"line\"]]", part("Two"));
        assertEquals("an old name in the term", part("Two"), part("Old"));
        assertEquals("[[\"dt\",[\"code\",\"Bare\"]],[\"dd\",\"No id.\"]]", part("=Bare"));
        assertEquals("[[\"h2\",\"More\"],[\"p\",\"Text\"],[\"h3\",\"Sub\"],[\"p\",\"x\"]]", part("More"));
        assertNull(Manual.cut(PAGE, "Gone"));
    }

    @Test public void onlyPlainWords() throws Exception {
        JSONArray a = Manual.clean("<p style='x' onclick=\"y\">a<svg><p>no</p></svg><a href=\"javascript:bad()\">b</a><a href=\"data:x\">c</a><a href='https://a@b.c/'>d</a></i><b>e<i>f</p>g<iframe src=x>h</iframe><unknown>i</unknown>&deg;&#8594;<", AT);
        assertEquals("[[\"p\",\"a\",[\"a\",\"\",\"b\"],[\"a\",\"\",\"c\"],[\"a\",\"\",\"d\"],[\"b\",\"e\",[\"i\",\"f\"]]],\"g\",\"i\",\"\u00B0\u2192<\"]", a.toString().replace("\\/", "/"));
        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 50000; i++) deep.append("<b>");
        assertFalse(Manual.clean(deep.toString(), AT).toString().length() > 200000);
    }
}
