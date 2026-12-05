package com.bbgboard.keyboard;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

public class LearnedCaseTest {

    private static int[] countAll(String... typed) {
        int[] c = null;
        for (String t : typed) c = LearnedCase.count(c, t);
        return c;
    }

    @Test public void savedCapitalShownLowerWhenMostlyTypedLower() {
        // "Hello" saved from a sentence start, then typed "hello" mid-sentence.
        assertEquals("hello", LearnedCase.apply("Hello", countAll("hello", "hello", "Hello")));
    }

    @Test public void nameStaysCapitalWhenMostlyTypedCapital() {
        assertEquals("Ahmed", LearnedCase.apply("Ahmed", countAll("Ahmed", "Ahmed", "ahmed")));
        assertEquals("Ahmed", LearnedCase.apply("ahmed", countAll("Ahmed", "Ahmed")));
    }

    @Test public void noCountsOrTieKeepsSavedWord() {
        assertEquals("Hello", LearnedCase.apply("Hello", null));
        assertEquals("Hello", LearnedCase.apply("Hello", countAll("hello", "Hello")));
        assertEquals("hello", LearnedCase.apply("hello", countAll("hello", "Hello")));
    }

    @Test public void allCapsTypingNotCounted() {
        assertNull(countAll("HELLO", "NASA"));
        assertArrayEquals(new int[]{1, 0}, countAll("hello", "HELLO"));
        // A single capital letter still counts ("I").
        assertArrayEquals(new int[]{0, 1}, countAll("I"));
    }

    @Test public void allCapsAndInnerCapitalWordsKeptAsSaved() {
        assertEquals("NASA", LearnedCase.apply("NASA", countAll("nasa", "nasa")));
        assertEquals("iPhone", LearnedCase.apply("iPhone", countAll("IPhone", "IPhone")));
        assertEquals("McDonald", LearnedCase.apply("McDonald", countAll("mcDonald", "mcdonald")));
    }

    @Test public void caselessScriptsAndEmailsUntouched() {
        assertNull(countAll("مرحبا", "नमस्ते", "a@b.com", "https://x.com", "123"));
        assertEquals("مرحبا", LearnedCase.apply("مرحبا", new int[]{0, 5}));
        assertEquals("a@b.com", LearnedCase.apply("a@b.com", new int[]{0, 5}));
    }

    @Test public void russianAndAccentedLetters() {
        assertEquals("привет", LearnedCase.apply("Привет", countAll("привет", "привет")));
        assertEquals("Москва", LearnedCase.apply("москва", countAll("Москва", "Москва")));
        assertEquals("école", LearnedCase.apply("École", countAll("école")));
    }

    @Test public void countsHalveAtCap() {
        int[] c = new int[]{LearnedCase.MAX_COUNT - 1, 10};
        c = LearnedCase.count(c, "hello");
        assertArrayEquals(new int[]{LearnedCase.MAX_COUNT / 2, 5}, c);
    }

    @Test public void sentenceStartDetection() {
        assertTrue(LearnedCase.startsSentence("Hello ", "Hello"));
        assertTrue(LearnedCase.startsSentence("Hi there. Hello ", "Hello"));
        assertTrue(LearnedCase.startsSentence("Wow! Hello", "Hello"));
        assertTrue(LearnedCase.startsSentence("Why? \u201CHello ", "Hello"));
        assertTrue(LearnedCase.startsSentence("line one\nHello ", "Hello"));
        assertTrue(LearnedCase.startsSentence("Wait\u2026 Hello ", "Hello"));
        assertFalse(LearnedCase.startsSentence("I said hello ", "hello"));
        assertFalse(LearnedCase.startsSentence("I met Ahmed, ", "Ahmed"));
        assertFalse(LearnedCase.startsSentence("call (Ahmed) ", "Ahmed"));
        // Not found, not the last word, or part of a longer word: unknown, so not counted.
        assertTrue(LearnedCase.startsSentence("I said hi ", "hello"));
        assertTrue(LearnedCase.startsSentence("I said hello there ", "hello"));
        assertTrue(LearnedCase.startsSentence("I said othello ", "hello"));
        assertTrue(LearnedCase.startsSentence(null, "hello"));
    }
}
