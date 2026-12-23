package com.bbgboard.keyboard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class CatalanDictTest {

    @Test
    public void catalanListStaysWithinLimits() throws Exception {
        Set<String> ca = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_ca.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) assertTrue(line, ca.add(line));
            }
        }
        assertTrue(ca.size() <= 15000);
        for (String w : new String[]{"és", "què", "però", "més", "gràcies", "perquè", "també", "col·legi",
                "pel·lícula", "feliç", "Catalunya", "Barcelona"}) {
            assertTrue(w, ca.contains(w));
        }
        String lower = "abcdefghijklmnopqrstuvwxyzàèéíïòóúüç·";
        for (String w : ca) {
            for (int i = 0; i < w.length(); i++) {
                char c = w.charAt(i);
                boolean ok = lower.indexOf(c) >= 0 || (i == 0 && lower.indexOf(Character.toLowerCase(c)) >= 0);
                assertTrue(w, ok);
            }
        }
        // Words typed without their accents are not in the list.
        for (String w : new String[]{"perque", "tambe", "despres", "gracies"}) assertFalse(w, ca.contains(w));
        // Real words without accents stay.
        for (String w : new String[]{"que", "mes", "es", "te", "fill"}) assertTrue(w, ca.contains(w));
        // The vulgar words of the safety rule are gone.
        for (String w : new String[]{"merda", "puta", "collons", "cony", "polla"}) assertFalse(w, ca.contains(w));
    }
}
