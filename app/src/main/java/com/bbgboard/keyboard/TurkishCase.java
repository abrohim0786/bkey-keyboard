package com.bbgboard.keyboard;

import java.util.Locale;

/**
 * Turkish has two i letters: i ↔ İ and ı ↔ I. Java's default case rules give i ↔ I, so Turkish
 * words are cased here instead. Used only while Turkish is the active language.
 */
final class TurkishCase {
    private TurkishCase() {}

    static final Locale TR = new Locale("tr", "TR");

    /** The Turkish capital of a first letter (i → İ, ı → I, others as usual). */
    static String capitalizeFirst(String word) {
        if (word == null || word.isEmpty()) return word;
        int first = word.codePointAt(0);
        int n = Character.charCount(first);
        return new String(Character.toChars(first)).toUpperCase(TR) + word.substring(n);
    }

    /** The whole word in Turkish capitals. */
    static String upper(String word) {
        return word == null ? null : word.toUpperCase(TR);
    }

    /** The typed text with I written as ı and İ as i, so a word typed with a capital I or İ finds
     *  the same dictionary words as when it is typed in small letters. */
    static String lowerIs(String w) {
        if (w == null || (w.indexOf('I') < 0 && w.indexOf('İ') < 0)) return w;
        return w.replace('I', 'ı').replace('İ', 'i');
    }

    /**
     * Fixes the first letter after a first-letter case change made with the default rules
     * (LearnedCase): i → I becomes i → İ, and I → i becomes I → ı.
     */
    static String fixFirstLetter(String before, String after) {
        if (before == null || after == null || before.isEmpty() || after.isEmpty() || before.equals(after)) return after;
        char b = before.charAt(0), a = after.charAt(0);
        if (b == 'i' && a == 'I') return 'İ' + after.substring(1);
        if (b == 'I' && a == 'i') return 'ı' + after.substring(1);
        return after;
    }
}
