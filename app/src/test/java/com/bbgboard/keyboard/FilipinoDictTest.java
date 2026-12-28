package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

public class FilipinoDictTest {

    private static List<String> words() throws Exception {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_fil.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) out.add(line);
            }
        }
        return out;
    }

    @Test
    public void listStaysWithinLimits() throws Exception {
        List<String> list = words();
        Set<String> set = new HashSet<>(list);
        assertEquals("no repeated words", list.size(), set.size());
        assertTrue(list.size() <= 25000);
        for (String w : list) {
            assertTrue(w, w.length() >= 2 && w.length() <= 20);
            for (int i = 0; i < w.length(); i++) {
                char c = w.charAt(i);
                assertTrue(w, (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == 'ñ' || c == 'Ñ'
                        || (c == '\'' && i > 0 && i < w.length() - 1));   // iba't
            }
        }
        assertTrue(set.contains("salamat"));
        assertTrue(set.contains("Pilipinas"));
        assertFalse(set.contains("pilipinas"));
    }

    @Test
    public void unsafeAndEnglishWordsAreGone() throws Exception {
        Set<String> set = new HashSet<>(words());
        for (String w : new String[]{"puta", "putangina", "tangina", "gago", "tarantado", "bobo", "tanga", "sex",
                "school", "love", "the", "to"}) {
            assertFalse(w, set.contains(w));
        }
    }
}
