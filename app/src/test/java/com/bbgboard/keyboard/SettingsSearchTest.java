package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.Test;

public class SettingsSearchTest {

    private static final SettingsSearch.Tr EN = (ar, en) -> en;
    private static final SettingsSearch.Tr AR = (ar, en) -> ar;

    private static List<String> titles(String q, SettingsSearch.Tr t, boolean plus, boolean play) {
        List<String> out = new ArrayList<>();
        for (SettingsSearch.Entry e : SettingsSearch.search(q, t, plus, play)) {
            out.add(SettingsSearch.shownTitle(t.tr(e.ar, e.en)));
        }
        return out;
    }

    private static String javaLiteral(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** Every title in the index is a tr(ar, en) pair the settings pages really show. */
    @Test
    public void everyTitleMatchesTheSettingsPages() throws Exception {
        String src = new String(Files.readAllBytes(
                new File("src/main/java/com/bbgboard/keyboard/MainActivity.java").toPath()), StandardCharsets.UTF_8);
        List<String> missing = new ArrayList<>();
        List<String[]> pairs = new ArrayList<>();
        for (SettingsSearch.Entry e : SettingsSearch.ENTRIES) {
            pairs.add(new String[]{e.ar, e.en});
            if (e.foldEn != null) pairs.add(new String[]{e.foldAr, e.foldEn});
        }
        for (int s = SettingsSearch.LANGUAGE; s <= SettingsSearch.SUPPORT; s++) {
            String en = SettingsSearch.screenTitle(s, EN);
            String ar = SettingsSearch.screenTitle(s, AR);
            assertFalse("screen " + s, en.isEmpty());
            pairs.add(new String[]{ar, en});
        }
        for (String[] p : pairs) {
            Pattern pat = Pattern.compile("tr\\(\\s*\"" + Pattern.quote(javaLiteral(p[0]))
                    + "\"\\s*,\\s*\"" + Pattern.quote(javaLiteral(p[1])) + "\"\\s*\\)");
            if (!pat.matcher(src).find()) missing.add(p[1]);
        }
        assertTrue("Not on any settings page: " + missing, missing.isEmpty());
    }

    @Test
    public void matchesTitlesOnlyNotDescriptions() {
        assertTrue(titles("number row", EN, false, false).contains("Number row"));
        // "in capitals" is only in the grey line under "Uppercase English keys".
        assertTrue(titles("in capitals", EN, false, false).isEmpty());
    }

    @Test
    public void bestMatchFirst() {
        List<String> r = titles("swipe", EN, false, false);
        assertEquals("Swipe gestures & animation", r.get(0));
        assertTrue(r.contains("Horizontal swipe to select"));
        assertTrue(titles("vol", EN, false, false).contains("Sound volume"));
    }

    @Test
    public void arabicIgnoresHamzaAndMarks() {
        assertTrue(titles("اخفاء", AR, false, false).contains("إخفاء كلماتي المتعلَّمة في التخفي"));
        assertTrue(titles("المتعلمة", AR, false, false).contains("إخفاء كلماتي المتعلَّمة في التخفي"));
        assertTrue(titles("الكلمة التالية", AR, false, false).contains("توقع الكلمة التالية تلقائياً"));
    }

    @Test
    public void plusAndPlayOptionsOnlyInTheirBuilds() {
        assertTrue(titles("GIF", EN, false, false).isEmpty());
        assertTrue(titles("GIF", EN, true, false).contains("Show the GIF tab in the emoji panel"));
        assertTrue(titles("GIF", EN, false, true).contains("Show the GIF tab in the emoji panel"));
        assertTrue(titles("support", EN, false, false).isEmpty());
        assertTrue(titles("support", EN, false, true).contains("Support bkey"));
    }

    @Test
    public void emptyQueryShowsNothing() {
        assertTrue(titles("  ", EN, true, true).isEmpty());
    }
}
