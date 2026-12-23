package com.bbgboard.keyboard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SpaceBeforePunctTest {

    @Test
    public void marksArePeriodCommaAndQuestionMark() {
        assertTrue(SpaceBeforePunct.isMark("."));
        assertTrue(SpaceBeforePunct.isMark(","));
        assertTrue(SpaceBeforePunct.isMark("?"));
        assertTrue(SpaceBeforePunct.isMark("\u061F"));
        assertFalse(SpaceBeforePunct.isMark("!"));
        assertFalse(SpaceBeforePunct.isMark(" "));
        assertFalse(SpaceBeforePunct.isMark("a"));
        assertFalse(SpaceBeforePunct.isMark(null));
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
