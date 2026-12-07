package com.bbgboard.keyboard;

/**
 * Display-time capital for a suggestion in the Latin languages. Only the shown/inserted text
 * changes; learned words are never rewritten.
 */
final class SuggestionCase {
    private SuggestionCase() {}

    /**
     * Gives the word a capital first letter when the user typed the first letter as a capital,
     * or when nothing is typed yet and the next letter would be capitalized (sentence start).
     * Words that already start with a capital, non-letters, emails and links are returned as is.
     */
    static String apply(String word, String typedPrefix, boolean sentenceStart) {
        return apply(word, typedPrefix, sentenceStart, false);
    }

    /** Same, with Turkish capitals (i → İ) when {@code turkish} is true. */
    static String apply(String word, String typedPrefix, boolean sentenceStart, boolean turkish) {
        if (word == null || word.isEmpty()) return word;
        if (word.indexOf('@') >= 0 || word.contains("://") || word.startsWith("www.")) return word;
        int first = word.codePointAt(0);
        if (!Character.isLowerCase(first)) return word;
        boolean capital;
        if (typedPrefix == null || typedPrefix.isEmpty()) {
            capital = sentenceStart;
        } else {
            capital = Character.isUpperCase(typedPrefix.codePointAt(0));
        }
        if (!capital) return word;
        if (turkish) return TurkishCase.capitalizeFirst(word);
        int n = Character.charCount(first);
        return new String(Character.toChars(Character.toTitleCase(first))) + word.substring(n);
    }
}
