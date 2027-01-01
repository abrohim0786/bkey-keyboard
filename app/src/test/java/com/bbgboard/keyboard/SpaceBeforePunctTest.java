package com.bbgboard.keyboard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SpaceBeforePunctTest {

    @Test
    public void marksArePeriodCommaAndQuestionMark() {
        assertTrue(SpaceBeforePunct.isMark(".", false));
        assertTrue(SpaceBeforePunct.isMark(",", false));
        assertTrue(SpaceBeforePunct.isMark("?", false));
        assertTrue(SpaceBeforePunct.isMark("\u061F", false));
        for (String m : new String[]{"،", "۔", "।"}) assertTrue(m, SpaceBeforePunct.isMark(m, false));
        assertFalse(SpaceBeforePunct.isMark("", false));
        assertFalse(SpaceBeforePunct.isMark("!", false));
        assertFalse(SpaceBeforePunct.isMark(" ", false));
        assertFalse(SpaceBeforePunct.isMark("a", false));
        assertFalse(SpaceBeforePunct.isMark(null, false));
    }

    @Test
    public void frenchKeepsTheSpaceBeforeItsQuestionMarkOnly() {
        assertFalse(SpaceBeforePunct.isMark("?", true));
        assertTrue(SpaceBeforePunct.isMark(".", true));
        assertTrue(SpaceBeforePunct.isMark(",", true));
    }

    @Test
    public void removesOnlyTheSpaceAfterTheAcceptedWord() {
        assertTrue(SpaceBeforePunct.canRemove("hello world ", "world"));
        assertTrue(SpaceBeforePunct.canRemove("world ", "world"));
        assertTrue(SpaceBeforePunct.canRemove("مرحبا ", "مرحبا"));
    }

    @Test
    public void leavesEverythingElseAlone() {
        assertFalse(SpaceBeforePunct.canRemove("hello world", "world"));
        assertFalse(SpaceBeforePunct.canRemove("hello world  ", "world"));
        assertFalse(SpaceBeforePunct.canRemove("hello there ", "world"));
        assertFalse(SpaceBeforePunct.canRemove("", "world"));
        assertFalse(SpaceBeforePunct.canRemove(null, "world"));
        assertFalse(SpaceBeforePunct.canRemove("world ", ""));
        assertFalse(SpaceBeforePunct.canRemove("world ", null));
    }
}
