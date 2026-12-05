package com.bbgboard.keyboard;

/**
 * Which way a saved word's first letter is usually typed in the middle of a sentence.
 * Counts are {lower, upper}; words typed at the start of a sentence are not counted,
 * since their capital comes from the sentence, not the word.
 */
final class LearnedCase {
    private LearnedCase() {}

    /** Counts are halved once either side reaches this, so recent use keeps counting. */
    static final int MAX_COUNT = 1000;

    /** Adds one typing of {@code typed} to {@code counts} (null = none yet). Returns the counts,
     *  or the same value unchanged when the word's case says nothing (all caps, no letter case). */
    static int[] count(int[] counts, String typed) {
        if (!countable(typed)) return counts;
        int first = typed.codePointAt(0);
        int[] c = counts != null ? counts : new int[2];
        if (Character.isUpperCase(first)) c[1]++;
        else if (Character.isLowerCase(first)) c[0]++;
        else return counts;
        if (c[0] >= MAX_COUNT || c[1] >= MAX_COUNT) {
            c[0] /= 2;
            c[1] /= 2;
        }
        return c;
    }

    /** The word with its first letter in the case used most, or as is when there's no clear winner. */
    static String apply(String word, int[] counts) {
        if (counts == null || counts[0] == counts[1] || !countable(word)) return word;
        int first = word.codePointAt(0);
        int n = Character.charCount(first);
        // Keep words with a capital past the first letter (iPhone, McDonald) as saved.
        for (int i = n; i < word.length(); ) {
            int cp = word.codePointAt(i);
            if (Character.isUpperCase(cp)) return word;
            i += Character.charCount(cp);
        }
        int want = counts[1] > counts[0] ? Character.toTitleCase(first) : Character.toLowerCase(first);
        if (want == first) return word;
        return new String(Character.toChars(want)) + word.substring(n);
    }

    /** A word whose first letter has upper/lower case and that isn't all caps, an email or a link. */
    private static boolean countable(String w) {
        if (w == null || w.isEmpty()) return false;
        if (w.indexOf('@') >= 0 || w.contains("://") || w.startsWith("www.")) return false;
        int first = w.codePointAt(0);
        if (!Character.isUpperCase(first) && !Character.isLowerCase(first)) return false;
        if (w.codePointCount(0, w.length()) > 1) {
            boolean anyLower = false;
            for (int i = 0; i < w.length(); ) {
                int cp = w.codePointAt(i);
                if (Character.isLowerCase(cp)) { anyLower = true; break; }
                i += Character.charCount(cp);
            }
            if (!anyLower) return false; // ALL CAPS (caps lock, NASA): says nothing about the first letter
        }
        return true;
    }

    /**
     * True when {@code word}, the last word of {@code before} (the text before the cursor), begins
     * a sentence: nothing before it, or a line break or . ! ? … before it. Also true when the word
     * isn't found at the end, so an unknown case is never counted.
     */
    static boolean startsSentence(String before, String word) {
        if (before == null || word == null || word.isEmpty()) return true;
        int idx = before.lastIndexOf(word);
        if (idx < 0) return true;
        if (idx > 0 && Character.isLetterOrDigit(before.charAt(idx - 1))) return true; // part of a longer word
        // Only the word just typed, at the end of the text (spaces/punctuation after it are fine).
        for (int j = idx + word.length(); j < before.length(); j++) {
            if (Character.isLetterOrDigit(before.charAt(j))) return true;
        }
        int i = idx - 1;
        while (i >= 0 && Character.isWhitespace(before.charAt(i)) && before.charAt(i) != '\n') i--;
        // Skip opening quotes/brackets right before the word ("“Hello", "(Hello").
        while (i >= 0 && "\"'\u201C\u2018\u00AB(\u00BF\u00A1".indexOf(before.charAt(i)) >= 0) i--;
        while (i >= 0 && Character.isWhitespace(before.charAt(i)) && before.charAt(i) != '\n') i--;
        if (i < 0) return true; // start of the field
        char c = before.charAt(i);
        return c == '\n' || c == '.' || c == '!' || c == '?' || c == '\u2026'
                || c == '\u061F' || c == '\u06D4' || c == '\u0964';
    }
}
