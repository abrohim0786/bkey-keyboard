package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class EmojiSearchTest {

    private static EmojiSearch.Index load(String code) throws Exception {
        try (FileInputStream in = new FileInputStream("src/main/assets/emoji_kw/" + code + ".txt")) {
            return EmojiSearch.parse(in);
        }
    }

    private static List<String> search(String q, List<String> recents) throws Exception {
        return EmojiSearch.search(Arrays.asList(load("ar"), load("en")), q, null, recents, 40);
    }

    @Test
    public void everyTypingLanguageHasKeywords() throws Exception {
        String[] codes = {"ar", "en", "en_in", "es", "fr", "hi", "ur", "id", "bn", "pt", "pt_br",
                "ru", "de", "fa", "tr", "fil", "it", "ms", "pl", "nl", "uk", "ro", "cs", "ca", "sv", "sw", "el", "vi", "hu"};
        for (String c : codes) {
            assertTrue(c, new File("src/main/assets/emoji_kw/" + c + ".txt").isFile());
            assertTrue(c, load(c).emoji.length > 800);
        }
    }

    @Test
    public void findsByEnglishAndArabic() throws Exception {
        assertTrue(search("heart", null).contains("❤️"));
        assertTrue(search("cat", null).contains("🐱"));
        assertTrue(search("قلب", null).contains("❤️"));
        assertTrue(search("قطة", null).contains("🐱"));
    }

    @Test
    public void ignoresHamzaTaaMarbutaAndArticle() throws Exception {
        assertEquals(search("ابتسامة", null), search("ابتسامه", null));
        assertTrue(search("القلب", null).contains("❤️"));
    }

    @Test
    public void exactWordBeatsPrefix() throws Exception {
        List<String> r = search("cat", null);
        assertTrue(r.indexOf("🐱") < r.indexOf("🐛") || !r.contains("🐛"));
    }

    @Test
    public void recentEmojiComesFirstAmongEqualMatches() throws Exception {
        List<String> plain = search("smile", null);
        String last = plain.get(plain.size() - 1);
        List<String> boosted = search("smile", Collections.singletonList(last));
        assertTrue(boosted.indexOf(last) < plain.indexOf(last));
    }

    @Test
    public void extraWordListEmojiGoesFirstWithoutDuplicates() throws Exception {
        List<String> r = EmojiSearch.search(Arrays.asList(load("en")), "fire", "🔥", null, 40);
        assertEquals("🔥", r.get(0));
        assertEquals(r.size(), new ArrayList<>(new java.util.LinkedHashSet<>(r)).size());
    }

    @Test
    public void emptyAndUnknownQueriesGiveNothing() throws Exception {
        assertTrue(search("", null).isEmpty());
        assertTrue(search("zzqqxx", null).isEmpty());
        assertFalse(EmojiSearch.base("👍🏽").contains("🏽"));
    }
}
