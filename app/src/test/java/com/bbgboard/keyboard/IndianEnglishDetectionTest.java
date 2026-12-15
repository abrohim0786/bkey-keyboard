package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

/**
 * Unit tests for English (India) (LANG_EN_IN) multi-Indian-language Roman dictionary,
 * regional flavor auto-detection, next-word continuations, autocorrect shield, and
 * Indian Roman emoji suggestions / keyword search.
 */
public class IndianEnglishDetectionTest {

    private static Set<String> loadDictWords(String assetName) throws Exception {
        Set<String> words = new HashSet<>();
        File file = new File("src/main/assets/" + assetName);
        assertTrue("Missing asset: " + assetName, file.isFile());
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int sp = line.indexOf(' ');
                String w = sp > 0 ? line.substring(0, sp) : line;
                if (!w.isEmpty()) words.add(w);
            }
        }
        return words;
    }

    @Test
    public void registrationAndLatinGrouping() {
        assertEquals("en_in", KeyboardPreferences.LANG_EN_IN);
        assertTrue(Arrays.asList(KeyboardPreferences.ALL_LANGUAGES).contains(KeyboardPreferences.LANG_EN_IN));
        assertTrue(Multilingual.isEligible(KeyboardPreferences.LANG_EN_IN));
    }

    @Test
    public void dictionaryCoversIndianEnglishHinglishBenglishAndPanIndia() throws Exception {
        Set<String> enIn = loadDictWords("dict_en_in.txt");
        assertTrue("Expected rich en_in dictionary", enIn.size() >= 1500);

        String[] indianEnglish = {"colour", "organise", "crore", "lakh", "prepone", "tiffin",
                "rupee", "aadhaar", "diwali", "holi", "biryani", "chai", "namaste", "jugaad"};
        String[] hinglish = {"kya", "hai", "hain", "nahi", "nhi", "haan", "accha", "theek",
                "kaise", "kahan", "kyun", "bhai", "yaar", "shukriya", "inshallah", "khuda", "hafiz"};
        String[] benglish = {"kemon", "acho", "tumi", "bhalo", "korchi", "jabo", "hobe",
                "bondhu", "dhonnobad", "nomoshkar", "ekhon", "kothay", "darun", "mishti"};
        String[] panIndia = {"macha", "vanakkam", "nandri", "epdi", "irukka", "kem", "majama",
                "kasa", "ahes", "paaji", "veere", "waheguru", "adipoli", "bagunnara", "chennagide"};

        for (String w : indianEnglish) assertTrue("Indian English missing: " + w, enIn.contains(w));
        for (String w : hinglish) assertTrue("Hinglish missing: " + w, enIn.contains(w));
        for (String w : benglish) assertTrue("Benglish missing: " + w, enIn.contains(w));
        for (String w : panIndia) assertTrue("Pan-India missing: " + w, enIn.contains(w));
    }

    @Test
    public void indianRomanWordsAreShieldedFromWrongEnglishAutocorrect() throws Exception {
        Set<String> enIn = loadDictWords("dict_en_in.txt");
        Set<String> enabled = new HashSet<>(Arrays.asList(
                KeyboardPreferences.LANG_EN, KeyboardPreferences.LANG_EN_IN));
        SureMisspellings sm = new SureMisspellings();
        sm.add(KeyboardPreferences.LANG_EN, EnglishTypos.all());
        sm.markRealWords(KeyboardPreferences.LANG_EN_IN, enIn);
        String[] shielded = {"kya", "bhai", "nahi", "theek", "yaar", "kemon", "acho", "tumi",
                "bhalo", "korchi", "macha", "kem", "kasa", "paaji", "chai", "namaste"};

        for (String w : shielded) {
            assertTrue("Should be in dict_en_in: " + w, enIn.contains(w));
            assertNull("SureMisspellings should not flag " + w + " when en_in is enabled",
                    sm.check(w, enabled));
            // Also verify EnglishTypos does not remap core Indian Roman words unexpectedly
            String typoFix = EnglishTypos.get(w);
            assertNull("EnglishTypos should not remap core Indian Roman word: " + w, typoFix);
        }
    }

    @Test
    public void detectsRegionalRomanFlavorsFromContext() {
        assertEquals(IndianRomanContext.FLAVOR_BENGLISH, IndianRomanContext.detectFlavor("kemon", null));
        assertEquals(IndianRomanContext.FLAVOR_BENGLISH, IndianRomanContext.detectFlavor("tumi", null));
        assertEquals(IndianRomanContext.FLAVOR_BENGLISH, IndianRomanContext.detectFlavor("unknown", "bhalo"));

        assertEquals(IndianRomanContext.FLAVOR_HINGLISH, IndianRomanContext.detectFlavor("kya", null));
        assertEquals(IndianRomanContext.FLAVOR_HINGLISH, IndianRomanContext.detectFlavor("kaise", null));
        assertEquals(IndianRomanContext.FLAVOR_HINGLISH, IndianRomanContext.detectFlavor("brother", "bhai"));

        assertEquals(IndianRomanContext.FLAVOR_WEST_NORTH, IndianRomanContext.detectFlavor("kem", null));
        assertEquals(IndianRomanContext.FLAVOR_WEST_NORTH, IndianRomanContext.detectFlavor("kasa", null));
        assertEquals(IndianRomanContext.FLAVOR_WEST_NORTH, IndianRomanContext.detectFlavor("paaji", null));

        assertEquals(IndianRomanContext.FLAVOR_SOUTH, IndianRomanContext.detectFlavor("macha", null));
        assertEquals(IndianRomanContext.FLAVOR_SOUTH, IndianRomanContext.detectFlavor("epdi", null));
        assertEquals(IndianRomanContext.FLAVOR_SOUTH, IndianRomanContext.detectFlavor("adipoli", null));

        assertEquals(IndianRomanContext.FLAVOR_NONE, IndianRomanContext.detectFlavor("meeting", "tomorrow"));
        assertEquals(IndianRomanContext.FLAVOR_NONE, IndianRomanContext.detectFlavor(null, null));
    }

    @Test
    public void providesNaturalNextWordContinuationsAcrossLanguages() {
        // Benglish
        String[] afterKemon = IndianRomanContext.nextWordsFor("kemon");
        assertNotNull(afterKemon);
        assertEquals("acho", afterKemon[0]);
        assertTrue(Arrays.asList(afterKemon).contains("lagche"));

        String[] afterBhalo = IndianRomanContext.nextWordsFor("bhalo");
        assertNotNull(afterBhalo);
        assertEquals("achi", afterBhalo[0]);

        // Hinglish
        String[] afterKya = IndianRomanContext.nextWordsFor("kya");
        assertNotNull(afterKya);
        assertEquals("kar", afterKya[0]);
        assertTrue(Arrays.asList(afterKya).contains("hua"));

        String[] afterKaise = IndianRomanContext.nextWordsFor("kaise");
        assertNotNull(afterKaise);
        assertEquals("ho", afterKaise[0]);

        // Gujarati / Marathi / South Indian
        assertEquals("cho", IndianRomanContext.nextWordsFor("kem")[0]);
        assertEquals("ahes", IndianRomanContext.nextWordsFor("kasa")[0]);
        assertEquals("irukka", IndianRomanContext.nextWordsFor("epdi")[0]);

        // Standard English still flows naturally
        String[] afterGood = IndianRomanContext.nextWordsFor("good");
        assertNotNull(afterGood);
        assertEquals("morning", afterGood[0]);
    }

    @Test
    public void flavorBoostPrioritizesMatchingRegionalWordsOnly() {
        assertTrue(IndianRomanContext.flavorBoost(IndianRomanContext.FLAVOR_BENGLISH, "bhalo") > 0);
        assertEquals(0, IndianRomanContext.flavorBoost(IndianRomanContext.FLAVOR_BENGLISH, "nahi"));
        assertTrue(IndianRomanContext.flavorBoost(IndianRomanContext.FLAVOR_HINGLISH, "nahi") > 0);
        assertEquals(0, IndianRomanContext.flavorBoost(IndianRomanContext.FLAVOR_HINGLISH, "meeting"));
        assertEquals(0, IndianRomanContext.flavorBoost(IndianRomanContext.FLAVOR_NONE, "bhalo"));
    }

    @Test
    public void emojiSuggestionsAndSearchSupportIndianRomanKeywords() throws Exception {
        // Direct word suggestions in en_in
        assertEquals("☕", EmojiSuggester.suggestFor("chai", KeyboardPreferences.LANG_EN_IN));
        assertEquals("🙏", EmojiSuggester.suggestFor("namaste", KeyboardPreferences.LANG_EN_IN));
        assertEquals("🍛", EmojiSuggester.suggestFor("biryani", KeyboardPreferences.LANG_EN_IN));
        assertEquals("🪔", EmojiSuggester.suggestFor("diwali", KeyboardPreferences.LANG_EN_IN));
        assertEquals("❤️", EmojiSuggester.suggestFor("bhalobashi", KeyboardPreferences.LANG_EN_IN));
        // Standard English fallback still works seamlessly
        assertEquals("❤️", EmojiSuggester.suggestFor("love", KeyboardPreferences.LANG_EN_IN));

        // Emoji keyword search via emoji_kw/en_in.txt
        EmojiSearch.Index index;
        try (FileInputStream in = new FileInputStream("src/main/assets/emoji_kw/en_in.txt")) {
            index = EmojiSearch.parse(in);
        }
        List<String> chaiRes = EmojiSearch.search(Collections.singletonList(index), "chai", null, null, 20);
        assertTrue("chai should match hot beverage emoji", chaiRes.contains("☕"));
        List<String> namasteRes = EmojiSearch.search(Collections.singletonList(index), "namaste", null, null, 20);
        assertTrue("namaste should match folded hands emoji", namasteRes.contains("🙏"));
        List<String> diwaliRes = EmojiSearch.search(Collections.singletonList(index), "diwali", null, null, 20);
        assertTrue("diwali should match diya lamp emoji", diwaliRes.contains("🪔"));
    }
}
