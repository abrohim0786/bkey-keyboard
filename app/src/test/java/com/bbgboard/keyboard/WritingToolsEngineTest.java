package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for WritingToolsEngine (Proofread, Professional, Friendly, Concise, Fix Punctuation)
 * and Advanced Voice Typing transcript auto-punctuation.
 */
public class WritingToolsEngineTest {

    @Test
    public void proofreadFixesCapitalizationContractionsTyposAndSpacing() {
        String out = WritingToolsEngine.processLocal(
                "i dont think  thats  becouse  of  you", WritingToolsEngine.ACTION_PROOFREAD);
        assertEquals("I don't think that's because of you.", out);

        String out2 = WritingToolsEngine.processLocal(
                "im sure ive seen it ,  and youre right", WritingToolsEngine.ACTION_PROOFREAD);
        assertEquals("I'm sure I've seen it, and you're right.", out2);

        String out3 = WritingToolsEngine.processLocal(
                "cant believe it didnt work.  wont happen again", WritingToolsEngine.ACTION_PROOFREAD);
        assertEquals("Can't believe it didn't work. Won't happen again.", out3);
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
        assertEquals("", VoiceInputController.formatVoiceTranscript(null, true));
        assertEquals("", VoiceInputController.formatVoiceTranscript("   ", true));
    }
}
