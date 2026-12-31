package com.bbgboard.keyboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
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

    private static final String[] QWERTY = {"qwertyuiop", "asdfghjklñ", "zxcvbnm"};
    // Letters often swapped by sound rather than by a slip of the finger.
    private static final String[] SOUND_ALIKE = {"sc", "sz", "cz", "bv", "iy", "jg", "ck", "kq",
            // Arabic letters written one for the other by ear.
            "ضظ", "ذز", "ذد", "دض", "ثس", "ثت", "سص", "تط", "قغ", "قك", "حه"};
    private static final String[] ARABIC_KEYS = {"ضصثقفغعهخحج", "شسيبلاتنمكط", "ذءؤرىةوزظد"};

    /**
     * As {@link #nearWord}, weighing where the letters sit on a QWERTY (or the Arabic) keyboard, as LatinIME
     * does: a letter changed for one on a key far away (not next to it, and not a letter that
     * sounds the same) counts as ten times less common, so "wondow" finds "window".
     */
    static String nearWordOnKeys(String typedLower, Map<String, Integer> rank, String alphabet) {
        List<String> words = nearWords(typedLower, rank, alphabet, true, 1);
        return words.isEmpty() ? null : words.get(0);
    }

    /**
     * The dictionary words one edit away, best first, at most max of them: by how common each is,
     * and with onKeys a change to a far key counting ten times less (see nearWordOnKeys). The
     * spell checker offers these as its choices, as LatinIME offers several.
     */
    static List<String> nearWords(String typedLower, Map<String, Integer> rank, String alphabet, boolean onKeys, int max) {
        List<String> out = new ArrayList<>();
        if (typedLower == null || typedLower.length() < 3 || rank == null || rank.isEmpty() || max <= 0) return out;
        List<long[]> scored = new ArrayList<>();
        List<String> words = new ArrayList<>();
        for (String c : edits(typedLower, alphabet)) {
            if (c.equals(typedLower)) continue;
            Integer r = rank.get(c);
            if (r == null) continue;
            long score = (long) (r + 1) * (dadForZah(typedLower, c) ? 1 : onKeys && farChange(typedLower, c) ? 100 : 10);
            scored.add(new long[]{score, words.size()});
            words.add(c);
        }
        scored.sort((a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0])
                : words.get((int) a[1]).compareTo(words.get((int) b[1])));
        for (int i = 0; i < scored.size() && out.size() < max; i++) out.add(words.get((int) scored.get(i)[1]));
        return out;
    }

    /** A word shorter than this is never matched to one two edits away: too many words are near it. */
    static final int TWO_EDITS_MIN_LENGTH = 8;
    /** The word two edits away must be this common, and the only one among this many words (or ten times as common). */
    static final int TWO_EDITS_MAX_RANK = 8000, TWO_EDITS_ONLY_AMONG = 20000, TWO_EDITS_CLEARLY = 10;

    /** The longer words of a list by first letter, where {@link #twoEditsAway} looks. */
    static Map<Character, List<String>> longByFirstLetter(Map<String, Integer> rank) {
        Map<Character, List<String>> out = new HashMap<>();
        for (Map.Entry<String, Integer> e : rank.entrySet()) {
            String w = e.getKey();
            if (e.getValue() >= TWO_EDITS_ONLY_AMONG || w.length() < TWO_EDITS_MIN_LENGTH - 2) continue;
            List<String> l = out.get(w.charAt(0));
            if (l == null) out.put(w.charAt(0), l = new ArrayList<>());
            l.add(w);
        }
        return out;
    }

    /**
     * The common word two edits from a long word ("beatifull" -> "beautiful"), starting with the
     * same letter; null when there is none, or another about as common so it isn't certain which was meant,
     * or when only the ending differs (another form of the word, not a mistake).
     */
    static String twoEditsAway(String typedLower, Map<Character, List<String>> longWords, Map<String, Integer> rank) {
        if (typedLower == null || typedLower.length() < TWO_EDITS_MIN_LENGTH) return null;
        List<String> words = longWords.get(typedLower.charAt(0));
        if (words == null) return null;
        String found = null;
        int best = Integer.MAX_VALUE, second = Integer.MAX_VALUE;
        for (String w : words) {
            if (Math.abs(w.length() - typedLower.length()) > 2 || !withinTwoEdits(typedLower, w)) continue;
            int r = rank.get(w);
            if (r < best) {
                second = best;
                best = r;
                found = w;
            } else {
                second = Math.min(second, r);
            }
        }
        if (found == null || best >= TWO_EDITS_MAX_RANK || (long) (best + 1) * TWO_EDITS_CLEARLY > second) return null;
        int shortest = Math.min(found.length(), typedLower.length()), same = 0;
        while (same < shortest && found.charAt(same) == typedLower.charAt(same)) same++;
        return same >= shortest - 2 ? null : found;
    }

    /** Whether b is at most two edits from a (a letter added, left out, changed, or two swapped). */
    static boolean withinTwoEdits(String a, String b) {
        int n = a.length(), m = b.length();
        int[] before = new int[m + 1], prev = new int[m + 1], cur = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            int least = i;
            for (int j = 1; j <= m; j++) {
                int d = prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                d = Math.min(d, Math.min(prev[j], cur[j - 1]) + 1);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d = Math.min(d, before[j - 2] + 1);
                }
                cur[j] = d;
                least = Math.min(least, d);
            }
            if (least > 2) return false;
            int[] t = before;
            before = prev;
            prev = cur;
            cur = t;
        }
        return prev[m] <= 2;
    }

    /** Whether the word at this place opens the text or a sentence. */
    static boolean opensSentence(String text, int at) {
        int i = at - 1;
        while (i >= 0 && (Character.isWhitespace(text.charAt(i)) || "\"'“‘«(¿¡".indexOf(text.charAt(i)) >= 0)) {
            if (text.charAt(i) == '\n') return true;
            i--;
        }
        return i < 0 || ".!?…".indexOf(text.charAt(i)) >= 0;
    }

    /** The word just before this place, with only spaces between, or null. */
    static String wordBefore(String text, int at) {
        int end = at;
        while (end > 0 && text.charAt(end - 1) == ' ') end--;
        int start = end;
        while (start > 0 && (Character.isLetter(text.charAt(start - 1)) || text.charAt(start - 1) == '\''
                || Character.getType(text.charAt(start - 1)) == Character.NON_SPACING_MARK)) start--;
        return end == at || start == end ? null : text.substring(start, end);
    }

    /** ض written for ظ or the other way round: the most usual spelling mistake in Arabic. */
    static boolean dadForZah(String a, String b) {
        if (a.length() != b.length()) return false;
        int swaps = 0;
        for (int i = 0; i < a.length(); i++) {
            char x = a.charAt(i), y = b.charAt(i);
            if (x == y) continue;
            if (!(x == 'ض' && y == 'ظ') && !(x == 'ظ' && y == 'ض')) return false;
            swaps++;
        }
        return swaps == 1;
    }

    /** One letter changed for a letter on a key that is not next to it (and doesn't sound the same). */
    static boolean farChange(String a, String b) {
        if (a.length() != b.length()) return false;
        int at = -1;
        for (int i = 0; i < a.length(); i++) {
            if (a.charAt(i) != b.charAt(i)) {
                if (at >= 0) return false;
                at = i;
            }
        }
        if (at < 0) return false;
        char x = a.charAt(at), y = b.charAt(at);
        for (String p : SOUND_ALIKE) {
            if ((p.charAt(0) == x && p.charAt(1) == y) || (p.charAt(0) == y && p.charAt(1) == x)) return false;
        }
        String[] rows = x >= 0x0600 && x <= 0x06FF ? ARABIC_KEYS : QWERTY;
        int rx = -1, cx = -1, ry = -1, cy = -1;
        for (int r = 0; r < rows.length; r++) {
            int i = rows[r].indexOf(x), j = rows[r].indexOf(y);
            if (i >= 0) { rx = r; cx = i; }
            if (j >= 0) { ry = r; cy = j; }
        }
        if (rx < 0 || ry < 0) return false;   // not on the key rows: not judged
        return Math.abs(rx - ry) > 1 || Math.abs(cx - cy) > 1;
    }

    /**
     * Two common words typed without the space between them ("thisis" -> {"this", "is"}): the
     * split whose two words are the most common, both ranked under maxRank. Each part has two
     * letters at least, except English "a" and "i". Null when there is none.
     */
    static String[] missingSpace(String typedLower, Map<String, Integer> rank, int maxRank, boolean english) {
        if (typedLower == null || typedLower.length() < 3 || typedLower.length() > 24 || rank == null) return null;
        String[] best = null;
        long bestScore = Long.MAX_VALUE;
        for (int i = 1; i < typedLower.length(); i++) {
            String a = typedLower.substring(0, i), b = typedLower.substring(i);
            if (!partOk(a, english) || !partOk(b, english)) continue;
            Integer ra = rank.get(a), rb = rank.get(b);
            if (ra == null || rb == null || ra >= maxRank || rb >= maxRank) continue;
            long score = (long) (ra + 1) * (rb + 1);
            if (score < bestScore) {
                bestScore = score;
                best = new String[]{a, b};
            }
        }
        return best;
    }

    private static boolean partOk(String p, boolean english) {
        return p.length() >= 2 || (english && (p.equals("a") || p.equals("i")));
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
