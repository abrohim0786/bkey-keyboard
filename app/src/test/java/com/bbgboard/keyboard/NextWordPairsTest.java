package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class NextWordPairsTest {

    private static String key(String w) {
        return PredictionEngine.fold(w.replace('\u2019', '\'').toLowerCase(Locale.ROOT));
    }

    @Test
    public void everyLanguageHasPairsMadeOfItsOwnWords() throws Exception {
        for (File dict : new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_"))) {
            String lang = dict.getName().substring(5, dict.getName().length() - 4);
            if (KeyboardPreferences.LANG_EN_IN.equals(lang)) continue; // overlay on dict_en.txt, reuses pairs_en.txt
            Set<String> words = new HashSet<>();
            for (String w : Files.readAllLines(dict.toPath(), StandardCharsets.UTF_8)) {
                for (String part : w.trim().split(" ")) words.add(key(part));
            }
            Set<String> pairs = new HashSet<>();
            for (String row : Files.readAllLines(new File("src/main/assets/pairs_" + lang + ".txt").toPath(), StandardCharsets.UTF_8)) {
                String[] halves = row.split("\t");
                assertEquals(lang + " " + row, 2, halves.length);
                assertTrue(lang + " " + halves[0], words.contains(key(halves[0])));
                String[] next = halves[1].split(" ");
                assertEquals(lang + " " + row, 0, next.length % 2);
                for (int i = 0; i < next.length; i += 2) {
                    assertTrue(lang + " " + next[i], words.contains(key(next[i])));
                    int weight = Integer.parseInt(next[i + 1]);
                    assertTrue(lang + " " + row, weight > 0 && weight <= 60);
                    assertTrue(lang + " " + row, pairs.add(halves[0] + " " + next[i]));
                }
            }
            assertEquals(lang, KeyboardPreferences.LANG_VI.equals(lang) ? 5000 : 500, pairs.size());
        }
    }

    private static List<String> after(String lang, String word) {
        Context context = RuntimeEnvironment.getApplication();
        KeyboardPreferences prefs = new KeyboardPreferences(context);
        prefs.setEnabledLanguages(Arrays.asList(KeyboardPreferences.LANG_EN, lang));
        PredictionEngine engine = new PredictionEngine(context, prefs);
        boolean arabic = KeyboardPreferences.LANG_AR.equals(lang);
        if (!arabic) engine.setActiveLatinLanguage(lang);
        return engine.getThreeSuggestions("", word, arabic);
    }

    @Test
    public void thePairsReachTheBar() {
        String[][] cases = {{"ar", "يجب", "أن"}, {"ar", "بالنسبة", "لي"}, {"en", "going", "to"}, {"fr", "beaucoup", "de"},
                {"es", "tal", "vez"}, {"de", "zum", "Beispiel"}, {"ru", "друг", "друга"}, {"tr", "özür", "dilerim"},
                {"hi", "बारे", "में"}, {"uk", "день", "народження"}};
        for (String[] c : cases) {
            List<String> bar = after(c[0], c[1]);
            assertTrue(c[0] + " " + c[1] + " " + bar, bar.contains(c[2]));
        }
    }
}
