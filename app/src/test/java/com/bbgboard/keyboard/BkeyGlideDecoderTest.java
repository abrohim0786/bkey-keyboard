package com.bbgboard.keyboard;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BkeyGlideDecoderTest {

    private Map<Character, BkeyGlideDecoder.KeyPoint> qwerty;
    private Map<String, Integer> dict;

    @Before
    public void setUp() {
        qwerty = new HashMap<>();
        String[] rows = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
        float[] rowOffset = {0f, 0.5f, 1.5f};
        float keyW = 100f;
        float rowH = 140f;
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            for (int c = 0; c < row.length(); c++) {
                char ch = row.charAt(c);
                float x = (rowOffset[r] + c + 0.5f) * keyW;
                float y = (r + 0.5f) * rowH;
                qwerty.put(ch, new BkeyGlideDecoder.KeyPoint(ch, x, y));
            }
        }

        dict = new HashMap<>();
        // English words
        dict.put("hello", 9500);
        dict.put("help", 4200);
        dict.put("hero", 1800);
        dict.put("world", 8800);
        dict.put("word", 5100);
        dict.put("work", 6200);
        dict.put("keyboard", 5400);
        dict.put("thanks", 7600);
        dict.put("thank", 4100);
        dict.put("think", 5900);
        dict.put("good", 9100);
        dict.put("morning", 6800);
        dict.put("you", 9900);
        dict.put("your", 9200);
        // Hinglish / Benglish words
        dict.put("namaste", 4500);
        dict.put("bhai", 7200);
        dict.put("kya", 8100);
        dict.put("achha", 5300);
        dict.put("bhalo", 4900);
        dict.put("kemon", 4600);
        dict.put("tumi", 5000);
    }

    private List<BkeyGlideDecoder.TouchPoint> synthesizePath(String keys, float jitterX, float jitterY) {
        List<BkeyGlideDecoder.TouchPoint> pts = new ArrayList<>();
        for (int i = 0; i < keys.length() - 1; i++) {
            BkeyGlideDecoder.KeyPoint a = qwerty.get(keys.charAt(i));
            BkeyGlideDecoder.KeyPoint b = qwerty.get(keys.charAt(i + 1));
            int steps = 6;
            for (int s = 0; s < steps; s++) {
                float t = s / (float) steps;
                float x = a.x + t * (b.x - a.x) + (s == 0 ? jitterX : 0f);
                float y = a.y + t * (b.y - a.y) + (s == 0 ? jitterY : 0f);
                pts.add(new BkeyGlideDecoder.TouchPoint(x, y));
            }
        }
        BkeyGlideDecoder.KeyPoint last = qwerty.get(keys.charAt(keys.length() - 1));
        pts.add(new BkeyGlideDecoder.TouchPoint(last.x - jitterX * 0.5f, last.y + jitterY * 0.5f));
        return pts;
    }

    @Test
    public void decodesEnglishGlidePathsAccurately() {
        List<String> resHello = BkeyGlideDecoder.decode(synthesizePath("helo", 12f, -8f), qwerty, dict, 3);
        assertFalse(resHello.isEmpty());
        assertEquals("hello", resHello.get(0));

        List<String> resWorld = BkeyGlideDecoder.decode(synthesizePath("world", -10f, 10f), qwerty, dict, 3);
        assertFalse(resWorld.isEmpty());
        assertEquals("world", resWorld.get(0));

        List<String> resKeyboard = BkeyGlideDecoder.decode(synthesizePath("keyboard", 8f, -12f), qwerty, dict, 3);
        assertFalse(resKeyboard.isEmpty());
        assertEquals("keyboard", resKeyboard.get(0));

        List<String> resThanks = BkeyGlideDecoder.decode(synthesizePath("thanks", -8f, 6f), qwerty, dict, 3);
        assertFalse(resThanks.isEmpty());
        assertEquals("thanks", resThanks.get(0));
    }

    @Test
    public void decodesHinglishAndBenglishGlidePaths() {
        List<String> resNamaste = BkeyGlideDecoder.decode(synthesizePath("namaste", 10f, 5f), qwerty, dict, 3);
        assertFalse(resNamaste.isEmpty());
        assertEquals("namaste", resNamaste.get(0));

        List<String> resBhai = BkeyGlideDecoder.decode(synthesizePath("bhai", -6f, 8f), qwerty, dict, 3);
        assertFalse(resBhai.isEmpty());
        assertEquals("bhai", resBhai.get(0));

        List<String> resBhalo = BkeyGlideDecoder.decode(synthesizePath("bhalo", 14f, -10f), qwerty, dict, 3);
        assertFalse(resBhalo.isEmpty());
        assertEquals("bhalo", resBhalo.get(0));

        List<String> resKemon = BkeyGlideDecoder.decode(synthesizePath("kemon", -10f, 10f), qwerty, dict, 3);
        assertFalse(resKemon.isEmpty());
        assertEquals("kemon", resKemon.get(0));
    }

    @Test
    public void decodesLargeDictionaryUnderFifteenMilliseconds() {
        Map<String, Integer> bigDict = new HashMap<>(dict);
        for (int i = 0; i < 12000; i++) {
            bigDict.put("word" + (char) ('a' + (i % 26)) + (char) ('a' + ((i / 26) % 26)) + i, 50 + (i % 400));
        }
        List<BkeyGlideDecoder.TouchPoint> path = synthesizePath("keyboard", 5f, 5f);
        // Warm up JIT cleanly, then verify latency < 15ms.
        for (int w = 0; w < 5; w++) {
            BkeyGlideDecoder.decode(path, qwerty, bigDict, 3);
        }
        long t0 = System.nanoTime();
        List<String> out = BkeyGlideDecoder.decode(path, qwerty, bigDict, 3);
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
        assertEquals("keyboard", out.get(0));
        assertTrue("Expected decode under 15ms, took " + elapsedMs + "ms", elapsedMs < 15L);
    }
}
