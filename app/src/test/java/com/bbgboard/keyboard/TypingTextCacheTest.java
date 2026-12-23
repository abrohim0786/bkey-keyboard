package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

public class TypingTextCacheTest {

    /** A field holding "hi " with the cursor at its end, text read once from the app. */
    private TypingTextCache ready() {
        TypingTextCache c = new TypingTextCache();
        c.newField(3, 3);
        c.put("hi ", 0);
        return c;
    }

    @Test
    public void typingKeepsTheTextWithoutAskingAgain() {
        TypingTextCache c = ready();
        c.onCommit("a", 1, false, 10);
        assertEquals("hi a", c.get(10));
        c.onSelection(4, 4, -1);          // the app confirms
        assertEquals("hi a", c.get(20));
        c.onCommit("b", 1, false, 30);
        c.onSelection(5, 5, -1);
        assertEquals("hi ab", c.get(40));
    }

    @Test
    public void fastTypingBeforeTheAppAnswers() {
        TypingTextCache c = ready();
        c.onCommit("a", 1, false, 10);
        c.onCommit("b", 1, false, 12);    // second letter before the first report
        assertEquals("hi ab", c.get(12));
        c.onSelection(4, 4, -1);          // late report of the first letter: not where expected
        assertNull(c.get(14));            // dropped and read again: never wrong
    }

    @Test
    public void aStrayReportDuringFastTypingDropsTheText() {
        TypingTextCache c = ready();
        c.onCommit("a", 1, false, 10);
        c.onCommit("b", 1, false, 12);
        assertFalse(c.onSelection(2, 2, -1));  // not one of ours
        assertNull(c.get(14));
        c.put("hi", 15);                       // read again
        assertFalse(c.onSelection(5, 5, -1));  // the old expectations are gone too
    }

    @Test
    public void tapElsewhereDropsTheText() {
        TypingTextCache c = ready();
        c.onCommit("a", 1, false, 10);
        c.onSelection(1, 1, -1);          // cursor moved by the user
        assertNull(c.get(20));
    }

    @Test
    public void selectionOrComposingIsNeverGuessed() {
        TypingTextCache c = ready();
        c.onSelection(0, 2, -1);          // text selected (also drops the text)
        c.put("", 20);
        c.onCommit("x", 1, false, 30);    // replaces the selection: unknown result
        assertNull(c.get(30));

        TypingTextCache d = ready();
        d.onCommit("x", 1, true, 10);     // a composing language (Hindi, Bangla)
        assertNull(d.get(10));

        TypingTextCache e = ready();
        e.onSelection(3, 3, 1);           // the app reports a composing region
        e.put("hi ", 20);
        e.onCommit("x", 1, false, 30);
        assertNull(e.get(30));
    }

    @Test
    public void newFieldForgetsTheOldOne() {
        TypingTextCache c = ready();
        c.newField(0, 0);
        assertNull(c.get(10));
    }

    @Test
    public void oldTextIsReadAgain() {
        TypingTextCache c = ready();
        assertNull(c.get(TypingTextCache.MAX_AGE_MS + 1));
        c.onCommit("a", 1, false, TypingTextCache.MAX_AGE_MS + 1);
        assertNull(c.get(TypingTextCache.MAX_AGE_MS + 1));
    }

    @Test
    public void keepsOnlyTheLastCharacters() {
        TypingTextCache c = new TypingTextCache();
        c.newField(89, 89);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 89; i++) sb.append('a');
        c.put(sb.toString(), 0);
        c.onCommit("xyz", 1, false, 5);
        String t = c.get(5);
        assertEquals(TypingTextCache.SIZE, t.length());
        assertEquals("xyz", t.substring(t.length() - 3));
    }

    @Test
    public void emojiCountsAsTwoChars() {
        TypingTextCache c = ready();
        c.onCommit("😀", 1, false, 10);
        c.onSelection(5, 5, -1);
        assertEquals("hi 😀", c.get(20));
    }
}
