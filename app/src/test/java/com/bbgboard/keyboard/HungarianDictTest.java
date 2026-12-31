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

public class HungarianDictTest {

    @Test
    public void hungarianListStaysWithinLimits() throws Exception {
        Set<String> hu = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_hu.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) assertTrue(line, hu.add(line));
            }
        }
        assertTrue(hu.size() == 20000);
        for (String w : new String[]{"és", "nem", "hogy", "köszönöm", "miért", "szeretnék", "holnap", "jól",
                "szia", "őket", "Magyarország", "Budapest"}) {
            assertTrue(w, hu.contains(w));
        }
        String lower = "abcdefghijklmnopqrstuvwxyzáéíóöőúüű";
        for (String w : hu) {
            for (int i = 0; i < w.length(); i++) {
                char c = w.charAt(i);
                boolean ok = lower.indexOf(c) >= 0 || (i == 0 && lower.indexOf(Character.toLowerCase(c)) >= 0);
                assertTrue(w, ok);
            }
        }
        // Words typed without their marks are not in the list.
        for (String w : new String[]{"koszonom", "miert", "latom", "muszály"}) assertFalse(w, hu.contains(w));
        // Real words without marks stay.
        for (String w : new String[]{"meg", "kor", "fel", "egyet"}) assertTrue(w, hu.contains(w));
        // No names of people.
        for (String w : new String[]{"péter", "Péter", "anna", "Anna", "jános", "János", "john"}) assertFalse(w, hu.contains(w));
        // The vulgar words of the safety rule are gone.
        for (String w : new String[]{"kurva", "fasz", "baszd", "geci", "picsa"}) assertFalse(w, hu.contains(w));
    }
}
