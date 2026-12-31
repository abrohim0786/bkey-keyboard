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

public class UkrainianDictTest {

    @Test
    public void ukrainianListStaysWithinLimits() throws Exception {
        Set<String> uk = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_uk.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) assertTrue(line, uk.add(line));
            }
        }
        assertTrue(uk.size() <= 25000);
        assertTrue(uk.contains("дякую"));
        assertTrue(uk.contains("привіт"));
        assertTrue(uk.contains("обов'язково"));
        assertTrue(uk.contains("сім'я"));
        assertTrue(uk.contains("Україна"));
        String lower = "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя'";
        for (String w : uk) {
            for (int i = 0; i < w.length(); i++) {
                char c = w.charAt(i);
                boolean ok = lower.indexOf(c) >= 0
                        || (i == 0 && lower.indexOf(Character.toLowerCase(c)) >= 0);
                assertTrue(w, ok);
            }
            assertFalse(w, w.startsWith("'") || w.endsWith("'"));
        }
        // The vulgar words of the safety rule are gone.
        assertFalse(uk.contains("сука"));
        assertFalse(uk.contains("шлюха"));
        assertFalse(uk.contains("мудак"));
    }
}
