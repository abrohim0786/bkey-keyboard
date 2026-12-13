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

public class CzechDictTest {

    @Test
    public void czechListStaysWithinLimits() throws Exception {
        Set<String> cs = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_cs.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) assertTrue(line, cs.add(line));
            }
        }
        assertTrue(cs.size() <= 20000);
        for (String w : new String[]{"je", "že", "jsem", "děkuji", "můžu", "protože", "a", "v", "z", "Česko", "Praha"}) {
            assertTrue(w, cs.contains(w));
        }
        String lower = "abcdefghijklmnopqrstuvwxyzáčďéěíňóřšťúůýž";
        for (String w : cs) {
            for (int i = 0; i < w.length(); i++) {
                char c = w.charAt(i);
                boolean ok = lower.indexOf(c) >= 0 || (i == 0 && lower.indexOf(Character.toLowerCase(c)) >= 0);
                assertTrue(w, ok);
            }
        }
        // Words typed without their marks are not in the list.
        for (String w : new String[]{"dekuji", "muzu", "protoze", "nevim"}) assertFalse(w, cs.contains(w));
        // Real words without marks stay.
        for (String w : new String[]{"byt", "pes", "auto", "ale", "tady"}) assertTrue(w, cs.contains(w));
        // The vulgar words of the safety rule are gone, real words that look alike stay.
        for (String w : new String[]{"kurva", "píča", "kokot", "prdel", "hovno"}) assertFalse(w, cs.contains(w));
        for (String w : new String[]{"sekundu", "smrdí"}) assertTrue(w, cs.contains(w));
    }
}
