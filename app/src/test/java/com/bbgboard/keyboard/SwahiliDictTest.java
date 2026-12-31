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

public class SwahiliDictTest {

    @Test
    public void swahiliListStaysWithinLimits() throws Exception {
        Set<String> sw = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_sw.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) assertTrue(line, sw.add(line));
            }
        }
        assertTrue(sw.size() <= 20000);
        for (String w : new String[]{"na", "ya", "kwa", "katika", "habari", "asante", "karibu", "sana",
                "samahani", "rafiki", "nyumbani", "je"}) {
            assertTrue(w, sw.contains(w));
        }
        // Plain Latin letters only (no q or x, which Swahili words don't use); a city keeps its capital.
        for (String w : sw) assertTrue(w, w.matches("[a-pr-wyzA-PR-WYZ][a-pr-wyz]{1,19}"));
        // Misspellings found in web text are not in the list.
        for (String w : new String[]{"amabayo", "badaye", "kapuni", "shuguli", "maendelo"}) assertFalse(w, sw.contains(w));
        // The vulgar and offensive words of the safety rule are gone.
        for (String w : new String[]{"malaya", "mkundu", "shoga", "mavi", "kahaba"}) assertFalse(w, sw.contains(w));
    }
}
