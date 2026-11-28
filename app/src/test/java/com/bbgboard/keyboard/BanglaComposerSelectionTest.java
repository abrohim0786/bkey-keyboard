package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BanglaComposerSelectionTest {

    @Test
    public void tapInsideEarlierTextFinishesComposingWord() {
        // Composing "কথা" (length 3) at 5..8; user taps at 2, outside the composing region.
        BanglaComposerSelection.Action action = BanglaComposerSelection.decide(
                true, 5, 8, 2, 2, 3, "ab", "কথা");
        assertEquals(BanglaComposerSelection.Action.FINISH, action);
    }

    @Test
    public void cursorOutsideRegionWithMismatchedTextStillFinishes() {
        // Finish wins over reset: region is reported and cursor is outside it, even if the
        // text before the new cursor does not match the rendered composing text.
        BanglaComposerSelection.Action action = BanglaComposerSelection.decide(
                true, 5, 8, 2, 2, 3, "x", "কথা");
        assertEquals(BanglaComposerSelection.Action.FINISH, action);
    }

    @Test
    public void externalClearResetsWhenRegionGoneAndTextEmpty() {
        BanglaComposerSelection.Action action = BanglaComposerSelection.decide(
                true, -1, -1, 0, 0, 3, "", "কথা");
        assertEquals(BanglaComposerSelection.Action.RESET, action);
    }

    @Test
    public void swipeDeleteResetsWhenRegionGoneAndTextChanged() {
        BanglaComposerSelection.Action action = BanglaComposerSelection.decide(
                true, -1, -1, 2, 2, 3, "ab", "কথা");
        assertEquals(BanglaComposerSelection.Action.RESET, action);
    }

    @Test
    public void staleCallbackWithDifferentRegionLengthDoesNothing() {
        // A late callback carrying the previous, longer composing range must not end the
        // word mid-typing.
        BanglaComposerSelection.Action action = BanglaComposerSelection.decide(
                true, 5, 9, 2, 2, 3, "ab", "কথা");
        assertEquals(BanglaComposerSelection.Action.NONE, action);
    }

    @Test
    public void normalTypingWithMatchingTextDoesNothing() {
        // Cursor at the end of the composing region and text before cursor matches.
        BanglaComposerSelection.Action action = BanglaComposerSelection.decide(
                true, 5, 8, 8, 8, 3, "কথা", "কথা");
        assertEquals(BanglaComposerSelection.Action.NONE, action);
    }

    @Test
    public void notComposingDoesNothing() {
        BanglaComposerSelection.Action action = BanglaComposerSelection.decide(
                false, -1, -1, 0, 0, 0, "", "");
        assertEquals(BanglaComposerSelection.Action.NONE, action);
    }
}
