package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.BeforeClass;
import org.junit.Test;

public class SpellCheckerTest {

    private static SureMisspellings real;
    private static Set<String> allWords;
    private static final Map<String, Set<String>> wordsOf = new HashMap<>();
    private static final List<String> ALL = Arrays.asList(KeyboardPreferences.ALL_LANGUAGES);

    /** Built the same way as the service does, from the real lists and dictionaries. */
    @BeforeClass
    public static void build() throws Exception {
        real = new SureMisspellings();
        real.add("en", EnglishTypos.all());
        real.add("de", GermanTypos.all());
        real.add("it", ItalianTypos.all());
        real.add("pl", PolishTypos.all());
        real.add("nl", DutchTypos.all());
        real.add("ro", RomanianTypos.all());
        real.add("cs", CzechTypos.all());
        real.add("ca", CatalanTypos.all());
        real.add("sv", SwedishTypos.all());
        real.add("sw", SwahiliTypos.all());
        real.add("tr", TurkishTypos.all());
        real.add("id", IndonesianTypos.all());
        real.add("ms", MalayTypos.all());
        real.add("fil", FilipinoTypos.all());
        real.add("ru", RussianTypos.all());
        real.add("uk", UkrainianTypos.all());
        real.add("fa", FarsiTypos.all());
        real.add("bn", BanglaTypos.all());
        for (String lang : PredictionEngine.SURE_TYPO_LANGS) real.add(lang, PredictionEngine.sureTypos(lang));
        for (String lang : KeyboardPreferences.ALL_LANGUAGES) {
            File f = new File("src/main/assets/keytypos_" + lang + ".txt");
            if (!f.isFile()) continue;
            Map<String, String> pairs = new HashMap<>();
            for (String line : lines(f)) {
                int tab = line.indexOf('\t');
                if (tab > 0) pairs.put(line.substring(0, tab), line.substring(tab + 1).trim());
            }
            real.add(lang, pairs);
        }
        allWords = new HashSet<>();
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_") && n.endsWith(".txt"));
        for (File f : dicts) {
            String lang = f.getName().substring(5, f.getName().length() - 4);
            Set<String> own = new HashSet<>();
            List<String> words = new ArrayList<>();
            for (String line : lines(f)) {
                String w = line.trim().split("\\s+")[0];
                if (!w.isEmpty()) { words.add(w); allWords.add(w.toLowerCase(Locale.ROOT)); own.add(w.toLowerCase(Locale.ROOT)); }
            }
            wordsOf.put(lang, own);
            real.markRealWords(lang, words);
        }
    }

    private static List<String> lines(File f) throws Exception {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) if (!l.trim().isEmpty()) out.add(l);
        }
        return out;
    }

    @Test
    public void neverMarksARealWordOfAnyLanguage() {
        int checked = 0;
        for (String w : real.wrongForms()) {
            if (real.check(w, ALL) == null) continue;
            assertFalse(w + " is a real word", allWords.contains(w));
            checked++;
        }
        assertTrue("the lists are loaded", checked > 1000);
        for (String w : new String[]{"the", "and", "pes", "byl", "bylo", "sa", "fata", "plecam", "je", "mai",
                "hello", "Prague", "děkuji", "protože", "kurva", "byt", "hola", "est", "der", "die"}) {
            assertNull(w, real.check(w, ALL));
        }
    }

    @Test
    public void neverMarksARealWordOfALanguageThatIsOn() {
        int checked = 0;
        for (String lang : wordsOf.keySet()) {
            List<String> on = Collections.singletonList(lang);
            for (String w : real.wrongForms()) {
                if (real.check(w, on) == null) continue;
                assertFalse(lang + ": " + w + " is a real word", wordsOf.get(lang).contains(w));
                checked++;
            }
        }
        assertTrue(checked > 1000);
    }

    @Test
    public void aWordOfAnotherLanguageIsMarkedOnlyWhenThatLanguageIsOff() {
        // "teh" is a word in Indonesian and Malay only.
        assertEquals("the", real.check("teh", Arrays.asList("en", "ar")));
        assertNull(real.check("teh", Arrays.asList("en", "id")));
        assertNull(real.check("teh", Arrays.asList("en", "ms")));
        assertNull(real.check("teh", ALL));
    }

    @Test
    public void readsTheKeyboardsOwnFixes() {
        List<String> en = Collections.singletonList("en");
        assertEquals("receive", real.check("recieve", en));
        assertEquals("because", real.check("becuase", en));
        assertEquals("definitely", real.check("definately", en));
        assertNull(real.check("cant", en));
        assertNull(real.check("wont", en));
        assertNull(real.check("receive", en));
    }

    @Test
    public void marksCertainMisspellingsWithTheirFix() {
        assertEquals("děkuji", real.check("dekuji", ALL));
        assertEquals("protože", real.check("protoze", ALL));
        assertEquals("abandoned", real.check("abandonned", ALL));
        assertEquals("absolutely", real.check("absolutly", ALL));
    }

    @Test
    public void keepsTheCapitalAndSkipsDeliberateForms() {
        assertEquals("Děkuji", real.check("Dekuji", ALL));
        assertEquals("Absolutely", real.check("Absolutly", ALL));
        assertNull(real.check("ABSOLUTLY", ALL));
        assertNull(real.check("absoLutly", ALL));
    }

    @Test
    public void onlyLanguagesThatAreTurnedOn() {
        assertNull(real.check("dekuji", Arrays.asList("en", "ar")));
        assertEquals("děkuji", real.check("dekuji", Arrays.asList("cs")));
        assertNull(real.check("absolutly", Collections.singletonList("cs")));
        assertNull(real.check("perque", Arrays.asList("es", "en")));
        assertEquals("perquè", real.check("perque", Arrays.asList("ca")));
        assertEquals("perquè", real.check("perque", Arrays.asList("es", "ca")));
        assertNull(real.check("varfor", Arrays.asList("en", "de")));
        assertEquals("varför", real.check("varfor", Arrays.asList("sv")));
        assertEquals("ambayo", real.check("ambyo", Arrays.asList("sw")));
    }

    @Test
    public void linksNumbersAndShortTextAreLeftAlone() {
        for (String w : new String[]{null, "", "ab", "http://teh", "teh123", "@absolutly", "#absolutly",
                "absolutly!", "abs-olutly", "   "}) {
            assertNull(String.valueOf(w), real.check(w, ALL));
        }
        assertEquals("absolutely", real.check("  absolutly  ", ALL));
    }

    @Test
    public void disagreeingListsAreNeverMarked() {
        SureMisspellings s = new SureMisspellings();
        Map<String, String> a = new HashMap<>(); a.put("helo", "hello");
        Map<String, String> b = new HashMap<>(); b.put("helo", "hola");
        s.add("en", a);
        s.add("es", b);
        assertNull(s.check("helo", null));
        Map<String, String> c = new HashMap<>(); c.put("wrold", "world");
        s.add("en", c);
        s.add("es", c);
        assertEquals("world", s.check("wrold", null));
        s.removeRealWords(Collections.singletonList("Wrold"));
        assertNull(s.check("wrold", null));
    }

    @Test
    public void wordsTheUserTaughtAreNeverMarked() {
        SureMisspellings s = new SureMisspellings();
        Map<String, String> a = new HashMap<>(); a.put("dekuji", "děkuji");
        s.add("cs", a);
        assertEquals("děkuji", s.check("dekuji", null));
        s.removeRealWords(Collections.singletonList("dekuji"));
        assertNull(s.check("dekuji", null));
    }
}
