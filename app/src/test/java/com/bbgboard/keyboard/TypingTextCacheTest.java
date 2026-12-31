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

    @Test
    public void deletingKeepsTheTextWithoutAskingAgain() {
        TypingTextCache c = ready();
        c.onDelete(1, 0, false, 10);
        assertEquals("hi", c.get(10));
        assertTrue(c.onSelection(2, 2, -1));
        c.onDelete(1, 0, false, 20);
        c.onCommit("o", 1, false, 22);    // a letter right after, before the app answers
        assertEquals("ho", c.get(22));
        assertTrue(c.onSelection(2, 2, -1));
    }

    @Test
    public void aDeleteTheAppDidOtherwiseDropsTheText() {
        TypingTextCache c = ready();
        c.onDelete(1, 0, false, 10);
        assertFalse(c.onSelection(1, 1, -1));   // it took two characters away
        assertNull(c.get(12));
    }

    @Test
    public void deletesThatCannotBeKnownAreReadAgain() {
        TypingTextCache a = ready();
        a.onDelete(3, 0, false, 10);      // nothing left: the app says what is there
        assertNull(a.get(10));
        TypingTextCache b = ready();
        b.onDelete(1, 1, false, 10);      // after the cursor too
        assertNull(b.get(10));
        TypingTextCache d = ready();
        d.onDelete(1, 0, true, 10);       // composing
        assertNull(d.get(10));
        TypingTextCache e = ready();
        e.onSelection(0, 2, -1);
        e.put("", 20);
        e.onDelete(1, 0, false, 30);      // a selection
        assertNull(e.get(30));
    }

    @Test
    public void aLongTextIsReadAgainBeforeTheKnownPartRunsShort() {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < TypingTextCache.SIZE; i++) s.append('x');
        TypingTextCache c = new TypingTextCache();
        c.newField(500, 500);
        c.put(s.toString(), 0);
        int kept = 0;
        while (c.get(1) != null) { c.onDelete(1, 0, false, 1); kept++; }
        assertEquals(TypingTextCache.SIZE - TypingTextCache.MIN_AFTER_DELETE + 1, kept);
    }

    @Test
    public void nothingSelectedOnlyWhenTheAppSaidSo() {
        TypingTextCache c = ready();
        assertFalse(c.nothingSelected(1));       // no cursor report yet
        c.onSelection(3, 3, -1);
        assertFalse(c.nothingSelected(2));       // text not known
        c.put("hi ", 3);
        assertTrue(c.nothingSelected(4));
        assertFalse(c.nothingSelected(4 + TypingTextCache.MAX_AGE_MS));
        c.onSelection(0, 3, -1);
        c.put("", 5);
        assertFalse(c.nothingSelected(6));
        c.newField(0, 0);
        c.put("", 7);
        assertFalse(c.nothingSelected(8));
    }
}
