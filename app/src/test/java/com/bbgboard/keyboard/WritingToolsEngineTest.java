package com.bbgboard.keyboard;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link WritingToolsEngine}: Gemini 2.5 Flash model configuration & header auth,
 * 4-tier badges, LanguageTool endpoint, multilingual/Hinglish/Benglish prompts,
 * right-to-left offset replacement, offline proofreading/rewriting, and instant grammar chips.
 */
public class WritingToolsEngineTest {

    @Test
    public void usesOfficialGemini25FlashModelsAndTierBadges() {
        assertEquals("gemini-2.5-flash", WritingToolsEngine.PRIMARY_GEMINI_MODEL);
        assertEquals("gemini-2.5-flash-lite", WritingToolsEngine.FALLBACK_GEMINI_MODEL);
        String url = WritingToolsEngine.geminiEndpointUrl(WritingToolsEngine.PRIMARY_GEMINI_MODEL);
        assertTrue(url.startsWith("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"));
        assertFalse("API key must never be embedded in URL query string", url.contains("key="));

        assertEquals("Gemini AI", WritingToolsEngine.BADGE_GEMINI_AI);
        assertEquals("On-device AI", WritingToolsEngine.BADGE_ON_DEVICE);
        assertEquals("LanguageTool", WritingToolsEngine.BADGE_LANGUAGETOOL);
        assertEquals("Basic Offline", WritingToolsEngine.BADGE_BASIC_OFFLINE);
        assertEquals("https://api.languagetool.org/v2/check", WritingToolsEngine.LANGUAGETOOL_URL);
    }

    @Test
    public void promptsSupportHinglishBenglishAndAllSevenModes() {
        String proofreadPrompt = WritingToolsEngine.promptForAction(WritingToolsEngine.ACTION_PROOFREAD);
        assertTrue(proofreadPrompt.contains("Hinglish"));
        assertTrue(proofreadPrompt.contains("Benglish"));
        assertEquals("Proofread", WritingToolsEngine.labelForAction(WritingToolsEngine.ACTION_PROOFREAD));
        assertEquals("Rephrase", WritingToolsEngine.labelForAction(WritingToolsEngine.ACTION_REPHRASE));
        assertEquals("Professional", WritingToolsEngine.labelForAction(WritingToolsEngine.ACTION_PROFESSIONAL));
        assertEquals("Casual", WritingToolsEngine.labelForAction(WritingToolsEngine.ACTION_FRIENDLY));
        assertEquals("Concise", WritingToolsEngine.labelForAction(WritingToolsEngine.ACTION_SHORTEN));
        assertEquals("Emojify", WritingToolsEngine.labelForAction(WritingToolsEngine.ACTION_EMOJIFY));
        assertEquals("Elaborate", WritingToolsEngine.labelForAction(WritingToolsEngine.ACTION_ELABORATE));
    }

    @Test
    public void parsesMultiSuggestionOutputs() {
        String raw = "Option one.\n---\nOption two.\n---\nOption three.\n---\nOption four.";
        List<String> out = WritingToolsEngine.splitGeminiVariations(raw);
        assertEquals(3, out.size());
        assertEquals("Option one.", out.get(0));
        assertEquals("Option two.", out.get(1));
        assertEquals("Option three.", out.get(2));
    }

    @Test
    public void appliesLanguageToolMatchesRightToLeftWithoutShiftingOffsets() {
        String original = "i recieve teh message";
        List<int[]> spans = Arrays.asList(
                new int[]{0, 1},
                new int[]{2, 7},
                new int[]{10, 3}
        );
        List<String> reps = Arrays.asList("I", "receive", "the");
        String fixed = WritingToolsEngine.applyRightToLeftReplacements(original, spans, reps);
        assertEquals("I receive the message", fixed);
    }

    @Test
    public void offlineEngineProofreadsRewritesAndExtractsGrammarChips() {
        List<String> proof = WritingToolsEngine.runOffline("i dont recieve teh file", WritingToolsEngine.ACTION_PROOFREAD);
        assertFalse(proof.isEmpty());
        assertEquals("I don't receive the file.", proof.get(0));

        List<String> formal = WritingToolsEngine.runOffline("hey thx for the help", WritingToolsEngine.ACTION_PROFESSIONAL);
        assertFalse(formal.isEmpty());
        assertTrue(formal.get(0).contains("Hello"));
        assertTrue(formal.get(0).contains("Thank you"));

        List<String> emojis = WritingToolsEngine.runOffline("Thank you so much", WritingToolsEngine.ACTION_EMOJIFY);
        assertFalse(emojis.isEmpty());
        assertTrue(emojis.get(0).contains("🙏"));

        List<WritingToolsEngine.GrammarChip> chips = WritingToolsEngine.extractGrammarChips("i will recieve it ");
        assertNotNull(chips);
        assertFalse(chips.isEmpty());
        assertEquals("recieve", chips.get(0).wrong);
        assertEquals("receive", chips.get(0).fix);
    }

    @Test
    public void buildsMultilingualSmartReplyPrompt() {
        String prompt = WritingToolsEngine.smartReplyPrompt("Kal milte hai kya?", "en_in");
        assertTrue(prompt.contains("Casual"));
        assertTrue(prompt.contains("Polite"));
        assertTrue(prompt.contains("Quick"));
        assertTrue(prompt.contains("Hinglish"));
        assertTrue(prompt.contains("Benglish"));
        assertTrue(prompt.contains("Kal milte hai kya?"));
        assertTrue(prompt.contains("---"));
    }
}
