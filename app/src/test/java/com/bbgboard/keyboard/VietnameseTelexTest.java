package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class VietnameseTelexTest {

    private static String type(String keys) {
        String word = "";
        for (char c : keys.toCharArray()) word = VietnameseTelex.type(word, c);
        return word;
    }

    @Test
    public void everydayWords() {
        String[][] pairs = {{"tieengs", "tiếng"}, {"vieejt", "việt"}, {"xin", "xin"}, {"chaof", "chào"}, {"camr", "cảm"},
                {"own", "ơn"}, {"dduwowcj", "được"}, {"dduowcj", "được"}, {"nguowif", "người"}, {"nguwowif", "người"},
                {"khoong", "không"}, {"khongo", "không"}, {"nhw", "như"}, {"thuwowngf", "thường"}, {"toois", "tối"},
                {"hoaf", "hòa"}, {"hoafn", "hoàn"}, {"thuyr", "thủy"}, {"quys", "quý"}, {"gif", "gì"}, {"giaf", "già"},
                {"giuwax", "giữa"}, {"muaf", "mùa"}, {"muwa", "mưa"}, {"muaw", "mưa"}, {"thuowr", "thuở"}, {"dand", "đan"},
                {"ruouwj", "rượu"}, {"nghieeng", "nghiêng"}, {"khuyeen", "khuyên"}, {"Ddif", "Đì"}, {"DDI", "ĐI"},
                {"quoocs", "quốc"}, {"ngoaif", "ngoài"}, {"yeeu", "yêu"}, {"awn", "ăn"}, {"aan", "ân"}};
        for (String[] p : pairs) assertEquals(p[0], p[1], type(p[0]));
        assertEquals("xoong", type("xooong"));
    }

    @Test
    public void theSameKeyAgainTakesItBack() {
        String[][] pairs = {{"as", "á"}, {"ass", "as"}, {"aa", "â"}, {"aaa", "aa"}, {"dd", "đ"}, {"ddd", "dd"},
                {"ow", "ơ"}, {"oww", "ow"}, {"asz", "a"}, {"asf", "à"}};
        for (String[] p : pairs) assertEquals(p[0], p[1], type(p[0]));
    }

    @Test
    public void englishWordsAndLinksStayAsTyped() {
        for (String w : new String[]{"for", "class", "word", "www", "facebook", "windows", "email", "street", "free",
                "world", "work", "yes", "lies", "just", "wifi", "app"}) {
            assertEquals(w, w, type(w));
        }
    }

    /** Every syllable of the word list can be typed, with its tone typed last or right after its vowel. */
    @Test
    public void everyDictionarySyllableCanBeTyped() throws Exception {
        List<String> wrong = new ArrayList<>();
        int n = 0;
        for (String line : Files.readAllLines(new File("src/main/assets/dict_vi.txt").toPath(), StandardCharsets.UTF_8)) {
            for (String w : line.trim().toLowerCase().split(" ")) {
                n++;
                // oo as two letters (xoong) is typed with a third o.
                if (VietnameseTelex.toneless(w).contains("oo")) continue;
                StringBuilder last = new StringBuilder(), at = new StringBuilder();
                for (int i = 0; i < w.length(); i++) {
                    String c = String.valueOf(w.charAt(i));
                    String flat = VietnameseTelex.toneless(c);
                    String keys = "ăâêôơưđ".indexOf(flat) < 0 ? flat
                            : new String[]{"aw", "aa", "ee", "oo", "ow", "uw", "dd"}["ăâêôơưđ".indexOf(flat)];
                    last.append(keys);
                    at.append(keys);
                    int t = VietnameseTelex.tone(c);
                    if (t > 0) at.append("sfrxj".charAt(t - 1));
                }
                int t = VietnameseTelex.tone(w);
                if (t > 0) last.append("sfrxj".charAt(t - 1));
                if (!w.equals(type(last.toString()))) wrong.add(w + " " + last + " " + type(last.toString()));
                if (!w.equals(type(at.toString()))) wrong.add(w + " " + at + " " + type(at.toString()));
            }
        }
        assertTrue(n > 30000);
        assertTrue(wrong.size() + " " + wrong.subList(0, Math.min(40, wrong.size())), wrong.isEmpty());
    }
}
