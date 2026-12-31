package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** "Symbols on long-press": the symbol first, then the language's letters, the capital still there. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
public class LetterSymbolsTest {

    private final KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());

    private boolean shift;

    @SuppressWarnings("unchecked")
    private Map<String, BlackBerryKeyboardView.KeyDef> letters(String lang) throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        prefs.setEnabledLanguages(Arrays.asList(lang));
        BlackBerryKeyboardView v = new BlackBerryKeyboardView(c, prefs, new SoundController(c, prefs));
        v.switchToLanguage(lang);
        v.measure(View.MeasureSpec.makeMeasureSpec(1170, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST));
        v.layout(0, 0, 1170, v.getMeasuredHeight());
        if (shift) {
            Field s = BlackBerryKeyboardView.class.getDeclaredField("isShift");
            s.setAccessible(true);
            s.set(v, true);
            java.lang.reflect.Method rebuild = BlackBerryKeyboardView.class.getDeclaredMethod("rebuildKeys");
            rebuild.setAccessible(true);
            rebuild.invoke(v);
        }
        Field f = BlackBerryKeyboardView.class.getDeclaredField("rows");
        f.setAccessible(true);
        Map<String, BlackBerryKeyboardView.KeyDef> out = new HashMap<>();
        for (List<BlackBerryKeyboardView.KeyDef> row : (List<List<BlackBerryKeyboardView.KeyDef>>) f.get(v)) {
            for (BlackBerryKeyboardView.KeyDef k : row) {
                if (k.type == BlackBerryKeyboardView.KeyType.CHAR && Character.isLetter(k.main.charAt(0))) out.put(k.main, k);
            }
        }
        return out;
    }

    @Test
    public void offByDefault() throws Exception {
        assertFalse(prefs.isLetterSymbolsEnabled());
        BlackBerryKeyboardView.KeyDef n = letters("en").get("n");
        assertEquals(Arrays.asList("N"), n.alts);
        assertEquals("", n.sub);
    }

    @Test
    public void theSymbolComesFirstAndNothingIsLost() throws Exception {
        for (String lang : KeyboardPreferences.ALL_LANGUAGES) {
            prefs.setLetterSymbolsEnabled(false);
            Map<String, BlackBerryKeyboardView.KeyDef> off = letters(lang);
            prefs.setLetterSymbolsEnabled(true);
            Map<String, BlackBerryKeyboardView.KeyDef> on = letters(lang);
            assertEquals(lang, off.keySet(), on.keySet());
            for (String l : off.keySet()) {
                BlackBerryKeyboardView.KeyDef a = off.get(l), b = on.get(l);
                assertTrue(lang + " " + l, b.alts.containsAll(a.alts));
                assertEquals(lang + " " + l + " looks the same", a.sub, b.sub);
                assertEquals(lang + " " + l, b.alts.size(), new java.util.HashSet<>(b.alts).size());
            }
        }
    }

    @Test
    public void whereTheyAre() throws Exception {
        prefs.setLetterSymbolsEnabled(true);
        assertEquals(Arrays.asList("!", "ñ", "N"), letters("en").get("n").alts);
        assertEquals(Arrays.asList("3", "é", "è", "ê", "ë", "E"), letters("en").get("e").alts);
        assertEquals(Arrays.asList("#", "ß", "S"), letters("en").get("s").alts);
        assertEquals(Arrays.asList("4", "R"), letters("en").get("r").alts);
        for (BlackBerryKeyboardView.KeyDef k : letters("en").values()) assertTrue(k.main, k.alts.size() <= 6);
        assertEquals(Arrays.asList("!", "N"), letters("id").get("n").alts);
        assertEquals(Arrays.asList("3", "é", "E"), letters("es").get("e").alts);
        assertEquals(Arrays.asList("#", "ś", "S"), letters("pl").get("s").alts);
        assertTrue(letters("ar").get("س").alts.isEmpty());
        prefs.setNumberRowEnabled(true);
        assertEquals(Arrays.asList("Q"), letters("en").get("q").alts);
        assertEquals(Arrays.asList("@", "á", "à", "â", "ä", "A"), letters("en").get("a").alts);
    }

    @Test
    public void englishWithShift() throws Exception {
        prefs.setLetterSymbolsEnabled(true);
        shift = true;
        assertEquals(Arrays.asList("3", "É", "È", "Ê", "Ë"), letters("en").get("E").alts);
        assertEquals(Arrays.asList("#", "ß"), letters("en").get("S").alts);
    }

    @Test
    public void theDelayKeepsItsDefaultAndItsLimits() {
        assertEquals(260, prefs.getLongPressDelayMs());
        prefs.setLongPressDelayMs(50);
        assertEquals(200, prefs.getLongPressDelayMs());
        prefs.setLongPressDelayMs(900);
        assertEquals(700, prefs.getLongPressDelayMs());
    }
}
