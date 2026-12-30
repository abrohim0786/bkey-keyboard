package com.bbgboard.keyboard;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class WordSplitTest {

    @Test
    public void splitsLettersAroundComma() {
        assertArrayEquals(new String[]{"French", "indoi"}, WordSplit.splitAtSoftPunct("French,indoi"));
        assertArrayEquals(new String[]{"a", "bc"}, WordSplit.splitAtSoftPunct("a;bc"));
        assertArrayEquals(new String[]{"مرحبا", "كيف"},
                WordSplit.splitAtSoftPunct("مرحبا،كيف"));
    }

    @Test
    public void usesLastSeparator() {
        assertArrayEquals(new String[]{"a,b", "c"}, WordSplit.splitAtSoftPunct("a,b,c"));
    }

    @Test
    public void openingMarksAreNotPartOfTheWord() {
        assertArrayEquals(new String[]{"word", "in"}, WordSplit.splitAtSoftPunct("word(in"));
        assertArrayEquals(new String[]{"ভা", "ভা"}, WordSplit.splitAtSoftPunct("ভা(ভা"));
        assertEquals(1, WordSplit.wordStart("(word"));
        assertEquals(2, WordSplit.wordStart("(\"ভাল"));
        assertEquals(1, WordSplit.wordStart("("));
        assertEquals(1, WordSplit.wordStart("'tis"));
        assertEquals(0, WordSplit.wordStart("'word'"));
        assertEquals(1, WordSplit.wordStart("('word'"));
        assertEquals(0, WordSplit.wordStart("word"));
        assertEquals(0, WordSplit.wordStart("(5"));
        assertEquals(0, WordSplit.wordStart("<3"));
        assertEquals(0, WordSplit.wordStart(""));
    }

    @Test
    public void leavesOtherTokensAlone() {
        assertNull(WordSplit.splitAtSoftPunct("word"));
        assertNull(WordSplit.splitAtSoftPunct("word,"));
        assertNull(WordSplit.splitAtSoftPunct(",word"));
        assertNull(WordSplit.splitAtSoftPunct("1,000"));
        assertNull(WordSplit.splitAtSoftPunct("12:30"));
        assertNull(WordSplit.splitAtSoftPunct("a1,b"));
        assertNull(WordSplit.splitAtSoftPunct("me@mail.com,x"));
        assertNull(WordSplit.splitAtSoftPunct("http://x.com"));
        assertNull(WordSplit.splitAtSoftPunct("don't"));
        assertNull(WordSplit.splitAtSoftPunct("e.g"));
        assertNull(WordSplit.splitAtSoftPunct(":)"));
        assertNull(WordSplit.splitAtSoftPunct(null));
    }
}
