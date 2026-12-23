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

public class GreekDictTest {

    @Test
    public void greekListStaysWithinLimits() throws Exception {
        Set<String> el = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_el.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) assertTrue(line, el.add(line));
            }
        }
        assertTrue(el.size() <= 15000);
        for (String w : new String[]{"και", "είναι", "ευχαριστώ", "καλημέρα", "γεια", "ναι", "όχι",
                "πολύ", "Ελλάδα", "Αθήνα"}) {
            assertTrue(w, el.contains(w));
        }
        String lower = "αβγδεζηθικλμνξοπρστυφχψωάέήίόύώϊϋΐΰς";
        for (String w : el) {
            for (int i = 0; i < w.length(); i++) {
                char c = w.charAt(i);
                boolean ok = lower.indexOf(c) >= 0 || (i == 0 && lower.indexOf(Character.toLowerCase(c)) >= 0);
                assertTrue(w, ok);
                // ς only ends a word, σ never does.
                if (c == 'ς') assertTrue(w, i == w.length() - 1);
            }
            if (w.length() > 1) assertFalse(w, w.endsWith("σ"));
        }
        // Words typed without their tonos are not in the list.
        for (String w : new String[]{"ειναι", "ευχαριστω", "καλημερα", "πολυ"}) assertFalse(w, el.contains(w));
        // Real words without a tonos stay.
        for (String w : new String[]{"και", "να", "το", "πως"}) assertTrue(w, el.contains(w));
        // The vulgar words of the safety rule are gone.
        for (String w : new String[]{"μαλάκα", "γαμώ", "πουτάνα", "σκατά"}) assertFalse(w, el.contains(w));
    }
}
