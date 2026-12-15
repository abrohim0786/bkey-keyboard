package com.bbgboard.keyboard;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link BkeyVoiceCleaner}: filler stripping, stutter collapse, spoken
 * self-corrections ("no wait", "I mean", "scratch that"), capitalization, smart punctuation,
 * and verbatim bypass.
 */
public class BkeyVoiceCleanerTest {

    @Test
    public void stripsHesitationFillersAndStutters() {
        assertEquals("I want coffee.",
                BkeyVoiceCleaner.clean("um i i want uh coffee", true, false));
        assertEquals("Let's meet tomorrow.",
                BkeyVoiceCleaner.clean("erm, hmm let's meet meet tomorrow", true, false));
    }

    @Test
    public void resolvesSpokenSelfCorrections() {
        assertEquals("I want pasta.",
                BkeyVoiceCleaner.clean("i want pizza no wait pasta", true, false));
        assertEquals("Meet at 6 pm.",
                BkeyVoiceCleaner.clean("meet at 5 pm no wait 6 pm", true, false));
        assertEquals("Call Sarah.",
                BkeyVoiceCleaner.clean("call Alex I mean Sarah", true, false));
        assertEquals("Let's wait until 5.",
                BkeyVoiceCleaner.clean("let's go now no wait let's wait until 5", true, false));
    }

    @Test
    public void verbatimPreservesFillersStuttersAndSelfCorrections() {
        String out = BkeyVoiceCleaner.clean("um i i want pizza no wait pasta", true, true);
        assertTrue(out.toLowerCase().contains("um"));
        assertTrue(out.contains("I I"));
        assertTrue(out.contains("no wait"));
    }

    @Test
    public void capitalizesSentencesStandaloneIAndQuestions() {
        assertEquals("Where are you going?",
                BkeyVoiceCleaner.clean("where are you going", true, false));
        assertEquals("Tum kahan ja rahe ho kya?",
                BkeyVoiceCleaner.clean("tum kahan ja rahe ho kya", true, false));
        assertEquals("I'm ready.",
                BkeyVoiceCleaner.clean("i'm ready", true, false));
        // Does not duplicate existing terminal punctuation.
        assertEquals("Hello world!",
                BkeyVoiceCleaner.clean("hello world!", true, false));
    }
}
