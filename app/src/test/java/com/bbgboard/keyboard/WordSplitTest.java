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
        for (String t : new String[]{".", "?", "!word", "?word", ".com", "؟كيف"}) assertEquals(t, 1, WordSplit.wordStart(t));
        assertEquals(0, WordSplit.wordStart(".5"));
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

    @Test
    public void splitsWordsAroundADot() {
        assertArrayEquals(new String[]{"look", "keyboa"}, WordSplit.splitAtDot("look.keyboa"));
        assertArrayEquals(new String[]{"look", "k"}, WordSplit.splitAtDot("look.k"));
        assertArrayEquals(new String[]{"hello", "how"}, WordSplit.splitAtDot("hello...how"));
        assertArrayEquals(new String[]{"yes", "don't"}, WordSplit.splitAtDot("yes.don't"));
        assertArrayEquals(new String[]{"مرحبا", "كيف"}, WordSplit.splitAtDot("مرحبا.كيف"));
        assertArrayEquals(new String[]{"J", "Smith"}, WordSplit.splitAtDot("J.Smith"));
    }

    @Test
    public void dotInAddressesNumbersAndAbbreviationsDoesNotSplit() {
        for (String t : new String[]{"e.g", "i.e", "U.S", "U.S.A", "a.m", "z.B", "т.е", "3.5", "v1.2", "1.go", "look.", ".look",
                "...look", "www.google.com", "https://x.com", "me@gmail.com", "github.com/snoop", "foo_bar.baz", "word", ".", "", null}) {
            assertNull(t, WordSplit.splitAtDot(t));
        }
    }

    /** The words read from the end are the same as splitting the whole text at its spaces. */
    @Test
    public void lastThreeWordsMatchSplittingTheWholeText() {
        String chars = "ab.,'(كي\u0301  \t\n\r\f\u000B\u00A0\u2003\u0001\uD83D\uDE00";
        java.util.Random rnd = new java.util.Random(7);
        for (int i = 0; i < 300000; i++) {
            StringBuilder sb = new StringBuilder();
            for (int n = rnd.nextInt(24); n > 0; n--) sb.append(chars.charAt(rnd.nextInt(chars.length())));
            String text = sb.toString();
            String[] parts = text.trim().split("\\s+");
            String[] want = {"", "", ""};
            for (int k = 0; k < 3 && k < parts.length; k++) want[k] = parts[parts.length - 1 - k];
            assertArrayEquals(text, want, WordSplit.lastThree(text));
        }
    }
}
