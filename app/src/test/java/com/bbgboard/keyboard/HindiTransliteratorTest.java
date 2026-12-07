package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.FileInputStream;
import java.util.List;

import org.junit.BeforeClass;
import org.junit.Test;

public class HindiTransliteratorTest {

    private static HindiTransliterator t;

    @BeforeClass
    public static void load() throws Exception {
        try (FileInputStream in = new FileInputStream("src/main/assets/dict_hi.txt")) {
            t = HindiTransliterator.fromStream(in);
        }
    }

    private static String top(String roman) {
        List<String> c = t.candidates(roman, 3);
        return c.isEmpty() ? null : c.get(0);
    }

    @Test
    public void everydayChatWords() {
        String[][] cases = {
                {"main", "मैं"}, {"mai", "मैं"}, {"hu", "हूँ"}, {"hai", "है"}, {"hain", "हैं"},
                {"kya", "क्या"}, {"kaise", "कैसे"}, {"ho", "हो"}, {"aap", "आप"}, {"namaste", "नमस्ते"},
                {"dhanyavad", "धन्यवाद"}, {"shukriya", "शुक्रिया"}, {"accha", "अच्छा"}, {"achha", "अच्छा"},
                {"theek", "ठीक"}, {"thik", "ठीक"}, {"nahi", "नहीं"}, {"ghar", "घर"}, {"raha", "रहा"},
                {"tum", "तुम"}, {"kahan", "कहाँ"}, {"pyar", "प्यार"}, {"dost", "दोस्त"}, {"bahut", "बहुत"},
                {"kal", "कल"}, {"aaj", "आज"}, {"khana", "खाना"}, {"kahna", "कहना"}, {"pani", "पानी"},
                {"bhai", "भाई"}, {"mera", "मेरा"}, {"naam", "नाम"}, {"sab", "सब"}, {"log", "लोग"},
                {"chalo", "चलो"}, {"samajh", "समझ"}, {"pata", "पता"}, {"abhi", "अभी"}, {"ladka", "लड़का"},
                {"bharat", "भारत"}, {"hindi", "हिंदी"}, {"tha", "था"}, {"mujhe", "मुझे"}, {"kuch", "कुछ"},
                {"kaun", "कौन"}, {"yaar", "यार"}, {"haan", "हाँ"}, {"baat", "बात"}, {"dil", "दिल"}};
        StringBuilder wrong = new StringBuilder();
        for (String[] c : cases) {
            String got = top(c[0]);
            if (!c[1].equals(got)) wrong.append(c[0]).append(" -> ").append(t.candidates(c[0], 3)).append('\n');
        }
        assertEquals("", wrong.toString());
    }

    @Test
    public void unknownWordsAreWrittenByRule() {
        assertEquals("हिंदी", HindiTransliterator.fallback("hindi"));
        assertEquals("रहा", HindiTransliterator.fallback("raha"));
        assertEquals("घर", HindiTransliterator.fallback("ghar"));
        assertEquals("नमस्ते", HindiTransliterator.fallback("namaste"));
        assertEquals("आप", HindiTransliterator.fallback("aap"));
        assertEquals("क्या", HindiTransliterator.fallback("kya"));
    }

    @Test
    public void nothingForEmptyInput() {
        assertTrue(t.candidates("", 3).isEmpty());
    }
}
