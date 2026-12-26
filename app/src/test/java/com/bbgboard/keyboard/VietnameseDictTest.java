package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class VietnameseDictTest {

    private static Set<String> lines(File f) throws Exception {
        Set<String> out = new HashSet<>();
        for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
            if (!line.trim().isEmpty()) assertTrue(line, out.add(line.trim()));
        }
        return out;
    }

    private static Set<String> everyWord() throws Exception {
        Set<String> all = new HashSet<>();
        for (File f : new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_"))) {
            for (String w : lines(f)) all.add(w.toLowerCase());
        }
        return all;
    }

    @Test
    public void vietnameseListStaysWithinLimits() throws Exception {
        Set<String> vi = lines(new File("src/main/assets/dict_vi.txt"));
        assertEquals(20000, vi.size());
        for (String w : new String[]{"tôi", "không", "được", "người", "cảm ơn", "xin lỗi", "bây giờ", "gia đình",
                "Việt Nam", "Hà Nội", "hòa bình"}) assertTrue(w, vi.contains(w));
        String letters = "abcdeghiklmnopqrstuvxy" + "aáàảãạăắằẳẵặâấầẩẫậđeéèẻẽẹêếềểễệiíìỉĩịoóòỏõọôốồổỗộơớờởỡợuúùủũụưứừửữựyýỳỷỹỵ ";
        for (String w : vi) {
            for (int i = 0; i < w.length(); i++) assertTrue(w, letters.indexOf(Character.toLowerCase(w.charAt(i))) >= 0);
        }
        // Words typed without their marks are not in the list, and the vulgar ones are gone.
        for (String w : new String[]{"khong", "duoc", "nguoi", "cam on"}) assertFalse(w, vi.contains(w));
        for (String w : new String[]{"địt", "lồn", "cặc", "đụ", "đĩ"}) assertFalse(w, vi.contains(w));
    }

    @Test
    public void misspellingsAreNotWordsInAnyLanguageAndFixesAreVietnamese() throws Exception {
        assertEquals("người", VietnameseTypos.get("nguời"));
        assertEquals("việc", VietnameseTypos.get("viêc"));
        assertNull(VietnameseTypos.get("thât"));   // thật or thất
        assertNull(VietnameseTypos.get("nguoi"));
        Set<String> vi = lines(new File("src/main/assets/dict_vi.txt")), all = everyWord();
        for (Map.Entry<String, String> e : VietnameseTypos.all().entrySet()) {
            assertEquals(PredictionEngine.fold(e.getKey()), e.getKey());
            assertFalse(e.getKey() + " is a word in a dictionary", all.contains(e.getKey()));
            assertTrue(e.getValue() + " is not in the Vietnamese list", vi.contains(e.getValue()));
            assertEquals(VietnameseTelex.bare(e.getKey()), VietnameseTelex.bare(e.getValue()));
        }
    }

    @Test
    public void nextWordPairsHoldEverydayPhrasesAndNoInsults() throws Exception {
        Set<String> pairs = new HashSet<>();
        for (String row : lines(new File("src/main/assets/pairs_vi.txt"))) {
            String[] halves = row.split("\t"), next = halves[1].split(" ");
            for (int i = 0; i < next.length; i += 2) pairs.add(halves[0] + " " + next[i]);
        }
        for (String p : new String[]{"cảm ơn", "xin lỗi", "không phải", "việt Nam", "tiếng Anh"}) assertTrue(p, pairs.contains(p));
        for (String p : new String[]{"tự tử", "thằng chó", "đồ ngốc"}) assertFalse(p, pairs.contains(p));
    }
}
