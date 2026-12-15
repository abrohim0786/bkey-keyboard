package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for WritingToolsEngine (3-tier AI model config, Proofread, Professional, Friendly,
 * Concise, Rephrase, Emojify, Fix Punctuation, embedded Hinglish/Benglish question detection)
 * and Advanced Voice Typing transcript auto-punctuation.
 */
public class WritingToolsEngineTest {

    @Test
    public void geminiModelUsesSupportedGemini25FlashNotInvalidHydrogenModel() {
        assertEquals("gemini-2.5-flash", WritingToolsEngine.GEMINI_MODEL);
        assertEquals("gemini-2.5-flash-lite", WritingToolsEngine.GEMINI_FALLBACK_MODEL);
        assertNotEquals("gemini-4-hydrogen", WritingToolsEngine.GEMINI_MODEL);
    }

    @Test
    public void proofreadFixesCapitalizationContractionsTyposDuplicatesAndSpacing() {
        String out = WritingToolsEngine.processLocal(
                "i dont think  thats  becouse  of  you", WritingToolsEngine.ACTION_PROOFREAD);
        assertEquals("I don't think that's because of you.", out);

        String out2 = WritingToolsEngine.processLocal(
                "im sure ive seen it ,  and youre right", WritingToolsEngine.ACTION_PROOFREAD);
        assertEquals("I'm sure I've seen it, and you're right.", out2);

        String out3 = WritingToolsEngine.processLocal(
                "cant believe it didnt work.  wont happen again", WritingToolsEngine.ACTION_PROOFREAD);
        assertEquals("Can't believe it didn't work. Won't happen again.", out3);

        String out4 = WritingToolsEngine.processLocal(
                "this is is the the final check", WritingToolsEngine.ACTION_PROOFREAD);
        assertEquals("This is the final check.", out4);
    }

    @Test
    public void embeddedHinglishAndBenglishQuestionsReceiveQuestionMark() {
        assertEquals("Really the hogaya kya hua?",
                WritingToolsEngine.processLocal("Really the hogaya kya hua", WritingToolsEngine.ACTION_PROOFREAD));
        assertEquals("Tumi kemon acho?",
                WritingToolsEngine.processLocal("tumi kemon acho", WritingToolsEngine.ACTION_PROOFREAD));
        assertEquals("Sab theek ho?",
                WritingToolsEngine.processLocal("sab theek ho", WritingToolsEngine.ACTION_PROOFREAD));
        assertEquals("Are you coming na?",
                WritingToolsEngine.processLocal("are you coming na", WritingToolsEngine.ACTION_PROOFREAD));
        assertTrue(WritingToolsEngine.looksLikeHinglishOrBenglish("Really the hogaya kya hua"));
        assertTrue(WritingToolsEngine.looksLikeHinglishOrBenglish("tumi kemon acho"));
        assertFalse(WritingToolsEngine.looksLikeHinglishOrBenglish("Please send the quarterly report today."));
    }

    @Test
    public void professionalExpandsChatShorthandAndPolishesTone() {
        String out = WritingToolsEngine.processLocal(
                "hey pls send me ur info asap thx", WritingToolsEngine.ACTION_PROFESSIONAL);
        assertTrue(out.startsWith("Hello"));
        assertTrue(out.contains("please"));
        assertTrue(out.contains("your information"));
        assertTrue(out.contains("as soon as possible"));
        assertTrue(out.contains("thank you"));
        assertTrue(out.endsWith("."));

        String out2 = WritingToolsEngine.processLocal(
                "btw u gonna send the msg?", WritingToolsEngine.ACTION_PROFESSIONAL);
        assertEquals("By the way you going to send the message?", out2);
    }

    @Test
    public void conciseTrimsFillerPhrasesAndWords() {
        String out = WritingToolsEngine.processLocal(
                "basically in order to finish at this point in time we actually need to focus",
                WritingToolsEngine.ACTION_CONCISE);
        assertFalse(out.toLowerCase().contains("basically"));
        assertFalse(out.toLowerCase().contains("actually"));
        assertFalse(out.toLowerCase().contains("in order to"));
        assertFalse(out.toLowerCase().contains("at this point in time"));
        assertEquals("To finish now we need to focus.", out);

        String out2 = WritingToolsEngine.processLocal(
                "due to the fact that it is very very late", WritingToolsEngine.ACTION_CONCISE);
        assertEquals("Because it is very late.", out2);
    }

    @Test
    public void friendlyWarmsStiffOpeningsCleanly() {
        String out = WritingToolsEngine.processLocal(
                "dear sir, please be advised that the package arrived",
                WritingToolsEngine.ACTION_FRIENDLY);
        assertTrue(out.startsWith("Hi there,"));
        assertTrue(out.contains("just wanted to let you know that"));
        assertTrue(out.endsWith("."));

        assertEquals("Thanks so much!",
                WritingToolsEngine.processLocal("thank you", WritingToolsEngine.ACTION_FRIENDLY));
    }

    @Test
    public void rephraseEmojifyAndAllLocalActionsReturnCleanNonEmptyResults() {
        String rephrased = WritingToolsEngine.processLocal(
                "make sure we talk about a lot of things right now", WritingToolsEngine.ACTION_REPHRASE);
        assertEquals("Ensure we discuss plenty of things at the moment.", rephrased);

        String emojified = WritingToolsEngine.processLocal(
                "thank you so much for your help", WritingToolsEngine.ACTION_EMOJIFY);
        assertTrue(emojified.startsWith("Thank you so much for your help."));
        assertTrue(emojified.contains("🙏"));

        int[] allActions = {
                WritingToolsEngine.ACTION_PROOFREAD,
                WritingToolsEngine.ACTION_PROFESSIONAL,
                WritingToolsEngine.ACTION_FRIENDLY,
                WritingToolsEngine.ACTION_SHORTEN,
                WritingToolsEngine.ACTION_REPHRASE,
                WritingToolsEngine.ACTION_EMOJIFY,
                WritingToolsEngine.ACTION_ELABORATE,
                WritingToolsEngine.ACTION_FIX_PUNCTUATION
        };
        for (int action : allActions) {
            String res = WritingToolsEngine.processLocal("i need to send this message today", action);
            assertFalse("Action " + action + " returned empty", res.trim().isEmpty());
            assertTrue("Action " + action + " should start capitalized", Character.isUpperCase(res.charAt(0)));
        }

        // Elaborate enriches brief inputs naturally
        String elaborated = WritingToolsEngine.processLocal("thanks", WritingToolsEngine.ACTION_ELABORATE);
        assertTrue(elaborated.length() > "thanks".length());

        // Emoji detection prevents double-emojifying
        assertTrue(WritingToolsEngine.containsEmoji("Hello there 😊"));
        assertFalse(WritingToolsEngine.containsEmoji("Hello there"));
        assertEquals("Your text works better without adding emojis", WritingToolsEngine.MSG_NO_EMOJI_NEEDED);
        assertEquals("Hello there 😊", WritingToolsEngine.processLocal("Hello there 😊", WritingToolsEngine.ACTION_EMOJIFY));
    }

    @Test
    public void compoundWordSplitHandlesNamesEnglishHinglishBenglishAndDictionaryPairs() {
        WordSplit.WordChecker dict = word -> {
            String w = word.toLowerCase();
            return ("hello".equals(w) || "world".equals(w) || "rohim".equals(w) || "khan".equals(w)
                    || "good".equals(w) || "morning".equals(w) || "something".equals(w)) ? 100 : 0;
        };

        assertEquals("Rohim Khan", WordSplit.splitCompoundWord("Rohimkhan", dict));
        assertEquals("good morning", WordSplit.splitCompoundWord("goodmorning", dict));
        assertEquals("Good morning", WordSplit.splitCompoundWord("Goodmorning", dict));
        assertEquals("kemon acho", WordSplit.splitCompoundWord("kemonacho", dict));
        assertEquals("kya hua", WordSplit.splitCompoundWord("kyahua", dict));
        assertEquals("hello world", WordSplit.splitCompoundWord("helloworld", dict));
        // Already a known single dictionary word -> do not split
        assertEquals(null, WordSplit.splitCompoundWord("something", dict));
    }

    @Test
    public void fixPunctuationNormalizesSpacingAndSentenceCase() {
        String out = WritingToolsEngine.processLocal(
                "hello ,world!how are u doing", WritingToolsEngine.ACTION_FIX_PUNCTUATION);
        assertEquals("Hello, world! How are u doing?", out);
    }

    @Test
    public void voiceTranscriptFormattingHandlesQuestionsStatementsAndNoDuplicates() {
        // Statements at sentence start
        assertEquals("Meeting is at 5 pm.",
                VoiceInputController.formatVoiceTranscript("meeting is at 5 pm", true));

        // Mid-sentence continuation keeps lowercase start unless after terminal punctuation
        assertEquals("and then we left.",
                VoiceInputController.formatVoiceTranscript("and then we left", false));

        // Clear English question phrases get '?'
        assertEquals("How are you doing today?",
                VoiceInputController.formatVoiceTranscript("how are you doing today", true));
        assertEquals("Can you send the file?",
                VoiceInputController.formatVoiceTranscript("can you send the file", true));

        // Indian Roman question phrases (Hinglish / Benglish) get '?'
        assertEquals("Kya haal hai bhai?",
                VoiceInputController.formatVoiceTranscript("kya haal hai bhai", true));
        assertEquals("Kemon acho tumi?",
                VoiceInputController.formatVoiceTranscript("kemon acho tumi", true));
        assertEquals("Really the hogaya kya hua?",
                VoiceInputController.formatVoiceTranscript("really the hogaya kya hua", true));

        // Never duplicates punctuation already inserted by the device speech engine
        assertEquals("Where are you?",
                VoiceInputController.formatVoiceTranscript("where are you?", true));
        assertEquals("Sounds great!",
                VoiceInputController.formatVoiceTranscript("sounds great!", true));
        assertEquals("See you soon.",
                VoiceInputController.formatVoiceTranscript("See you soon.", true));
    }

    @Test
    public void emptyInputsReturnEmptySafely() {
        assertEquals("", WritingToolsEngine.processLocal("", WritingToolsEngine.ACTION_PROOFREAD));
        assertEquals("", WritingToolsEngine.processLocal("   ", WritingToolsEngine.ACTION_CONCISE));
        assertEquals("", WritingToolsEngine.processLocal("   ", WritingToolsEngine.ACTION_REPHRASE));
        assertEquals("", WritingToolsEngine.processLocal("   ", WritingToolsEngine.ACTION_EMOJIFY));
        assertEquals("", WritingToolsEngine.processLocal("   ", WritingToolsEngine.ACTION_ELABORATE));
        assertEquals("", VoiceInputController.formatVoiceTranscript(null, true));
        assertEquals("", VoiceInputController.formatVoiceTranscript("   ", true));
    }
}
