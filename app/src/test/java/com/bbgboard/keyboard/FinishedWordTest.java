package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FinishedWordTest {

    @Test
    public void wordWithTrailingMarkIsFinished() {
        assertEquals("hello", FinishedWord.wordOf("hello."));
        assertEquals("hello", FinishedWord.wordOf("hello,"));
        assertEquals("hello", FinishedWord.wordOf("hello..."));
        assertEquals("hello", FinishedWord.wordOf("hello?!"));
        assertEquals("नमस्ते", FinishedWord.wordOf("नमस्ते?"));
        assertEquals("\u0647\u0644\u0627", FinishedWord.wordOf("\u0647\u0644\u0627."));
        assertEquals("\u0647\u0644\u0627", FinishedWord.wordOf("\u0647\u0644\u0627\u060C"));
        assertEquals("\u0915\u092E\u0932", FinishedWord.wordOf("\u0915\u092E\u0932\u0964"));
    }

    @Test
    public void wordStillBeingTypedIsNot() {
        assertNull(FinishedWord.wordOf("hello"));
        assertNull(FinishedWord.wordOf("h"));
        assertNull(FinishedWord.wordOf("."));
        assertNull(FinishedWord.wordOf("..."));
        assertNull(FinishedWord.wordOf("12."));
        assertNull(FinishedWord.wordOf("hello;"));
        assertNull(FinishedWord.wordOf("me@mail."));
        assertNull(FinishedWord.wordOf("www.google."));
        assertNull(FinishedWord.wordOf("http://x."));
        assertNull(FinishedWord.wordOf(null));
    }

    @Test
    public void sentenceEnd() {
        assertTrue(FinishedWord.endsSentence("hello."));
        assertTrue(FinishedWord.endsSentence("hello?"));
        assertFalse(FinishedWord.endsSentence("hello,"));
        assertFalse(FinishedWord.endsSentence("hello"));
        assertFalse(FinishedWord.endsSentence("me@mail."));
    }
}
