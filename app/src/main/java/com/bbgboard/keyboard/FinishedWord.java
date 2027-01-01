package com.bbgboard.keyboard;

/**
 * A token like "hello." or "مرحبا،" (a word with sentence punctuation right after it and no space
 * yet) is a finished word, not a word still being typed.
 */
final class FinishedWord {
    private FinishedWord() {}

    private static final String MARKS = ".,!?\u061F\u060C\u061B\u06D4\u0964";

    static boolean isMark(char c) {
        return MARKS.indexOf(c) >= 0;
    }

    /** The word without its trailing marks, or null when the token is not a finished word. */
    static String wordOf(String token) {
        if (token == null || token.length() < 2) return null;
        if (token.indexOf('@') >= 0 || token.contains("://") || token.startsWith("www.")) return null;
        int end = token.length();
        while (end > 0 && isMark(token.charAt(end - 1))) end--;
        if (end == token.length() || end == 0) return null;
        if (!WordSplit.endsWord(token.charAt(end - 1))) return null;
        return token.substring(0, end);
    }

    /** True when the token ends a sentence (. ! ? ؟ ۔ ।) right after a letter. */
    static boolean endsSentence(String token) {
        if (wordOf(token) == null) return false;
        return isSentenceEnd(token.charAt(token.length() - 1));
    }

    static boolean isSentenceEnd(char c) {
        return c == '.' || c == '!' || c == '?' || c == '\u061F' || c == '\u06D4' || c == '\u0964';
    }
}
