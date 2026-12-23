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

public class SwedishDictTest {

    @Test
    public void swedishListStaysWithinLimits() throws Exception {
        Set<String> sv = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_sv.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) assertTrue(line, sv.add(line));
            }
        }
        assertTrue(sv.size() <= 15000);
        for (String w : new String[]{"är", "och", "för", "också", "något", "varför", "göra", "måste",
                "tack", "hej", "Sverige", "Stockholm"}) {
            assertTrue(w, sv.contains(w));
        }
        String lower = "abcdefghijklmnopqrstuvwxyzåäöé";
        for (String w : sv) {
            for (int i = 0; i < w.length(); i++) {
                char c = w.charAt(i);
                boolean ok = lower.indexOf(c) >= 0 || (i == 0 && lower.indexOf(Character.toLowerCase(c)) >= 0);
                assertTrue(w, ok);
            }
        }
        // Words typed without their Å Ä Ö are not in the list.
        for (String w : new String[]{"varfor", "nagot", "ocksa", "gora", "maste"}) assertFalse(w, sv.contains(w));
        // Real words without those letters stay.
        for (String w : new String[]{"har", "sa", "man", "var"}) assertTrue(w, sv.contains(w));
        // The vulgar words of the safety rule are gone.
        for (String w : new String[]{"fitta", "kuk", "knulla", "hora"}) assertFalse(w, sv.contains(w));
    }
}
