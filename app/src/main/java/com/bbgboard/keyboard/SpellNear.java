package com.bbgboard.keyboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Small helpers for bkey's spell checker, kept free of Android so they can be tested:
 * a second, close word next to the certain fix, and a word typed twice in a row.
 */
final class SpellNear {
    private SpellNear() {}

    /**
     * The most common dictionary word one edit away from what was typed (a letter added, left
     * out, changed or two letters swapped), other than the certain fix; null when there is none.
     * rank: word (lower case) to its place in the frequency list, smaller is more common.
     */
    static String nearWord(String typedLower, String fixLower, Map<String, Integer> rank, String alphabet) {
        if (typedLower == null || typedLower.length() < 3 || rank == null || rank.isEmpty()) return null;
        String best = null;
        int bestRank = Integer.MAX_VALUE;
        for (String c : edits(typedLower, alphabet)) {
            if (c.equals(typedLower) || c.equalsIgnoreCase(fixLower)) continue;
            Integer r = rank.get(c);
            if (r != null && r < bestRank) {
                bestRank = r;
                best = c;
            }
        }
        return best;
    }

    private static Set<String> edits(String w, String alphabet) {
        Set<String> out = new HashSet<>();
        int n = w.length();
        for (int i = 0; i < n; i++) out.add(w.substring(0, i) + w.substring(i + 1));
        for (int i = 0; i + 1 < n; i++) out.add(w.substring(0, i) + w.charAt(i + 1) + w.charAt(i) + w.substring(i + 2));
        for (int i = 0; i < alphabet.length(); i++) {
            char a = alphabet.charAt(i);
            for (int j = 0; j < n; j++) out.add(w.substring(0, j) + a + w.substring(j + 1));
            for (int j = 0; j <= n; j++) out.add(w.substring(0, j) + a + w.substring(j));
        }
        return out;
    }

    /** The letters of a word list, for {@link #nearWord}. */
    static String alphabetOf(Iterable<String> words) {
        StringBuilder sb = new StringBuilder();
        Set<Character> seen = new HashSet<>();
        for (String w : words) {
            for (int i = 0; i < w.length(); i++) {
                char c = w.charAt(i);
                if (Character.isLetter(c) && seen.add(c)) sb.append(c);
            }
        }
        return sb.toString();
    }

    // Words often said twice on purpose ("very very", "bye bye", "no no").
    private static final Set<String> TWICE_OK = new HashSet<>(Arrays.asList(
            "had", "that", "very", "so", "no", "yes", "bye", "ha", "haha", "hah", "he", "hi", "ho", "la",
            "now", "go", "come", "well", "too", "really", "more", "many", "much", "again", "never", "ever",
            "please", "wait", "hey", "oh", "ok", "okay", "yeah", "yay", "run", "knock", "tick", "tock",
            "chop", "boo", "choo", "bla", "blah", "aye", "hehe", "lol", "mm", "hmm", "uh", "um", "far",
            "muy", "ya", "si", "sí", "bueno", "très", "non", "oui", "bon", "muito", "não", "sim", "já",
            "sehr", "nein", "ja", "molto", "sì", "nee", "zeer", "nie", "tak", "bardzo", "ne", "ano",
            "очень", "нет", "да", "дуже", "ні", "так", "foarte", "nu", "da", "is", "can"));

    /**
     * A word typed twice in a row with only spaces between ("the the"): {start, end} of the two
     * words together, so the pair can be replaced by one. Latin and Cyrillic words only, at
     * least two letters, and never a word that is said twice on purpose.
     */
    static List<int[]> repeats(String text) {
        List<int[]> out = new ArrayList<>();
        if (text == null) return out;
        int prevStart = -1, prevEnd = -1;
        String prev = null;
        int i = 0, n = text.length();
        while (i < n) {
            if (!Character.isLetter(text.charAt(i))) { i++; continue; }
            int s = i;
            while (i < n && (Character.isLetter(text.charAt(i)) || text.charAt(i) == '\'' || text.charAt(i) == '’')) i++;
            String w = text.substring(s, i);
            if (prev != null && onlySpaces(text, prevEnd, s) && w.equalsIgnoreCase(prev)
                    && w.length() >= 2 && latinOrCyrillic(w) && !TWICE_OK.contains(w.toLowerCase(Locale.ROOT))) {
                out.add(new int[]{prevStart, i});
                prev = null;   // "the the the": one mark is enough
                continue;
            }
            prev = w;
            prevStart = s;
            prevEnd = i;
        }
        return out;
    }

    private static boolean onlySpaces(String t, int from, int to) {
        if (to <= from) return false;
        for (int i = from; i < to; i++) if (t.charAt(i) != ' ') return false;
        return true;
    }

    private static boolean latinOrCyrillic(String w) {
        for (int i = 0; i < w.length(); i++) {
            Character.UnicodeScript sc = Character.UnicodeScript.of(w.charAt(i));
            if (sc != Character.UnicodeScript.LATIN && sc != Character.UnicodeScript.CYRILLIC
                    && sc != Character.UnicodeScript.COMMON && sc != Character.UnicodeScript.INHERITED) return false;
        }
        return true;
    }
}
