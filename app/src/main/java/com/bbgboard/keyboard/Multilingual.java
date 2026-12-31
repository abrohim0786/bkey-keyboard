package com.bbgboard.keyboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Typing in two languages at once (optional, like Gboard's multilingual typing): the suggestions
 * come from both, and a word of either is never auto-corrected. Only one pair, and only between
 * languages written in Latin letters (Arabic, Persian, Urdu, Hindi, Bangla, Russian and
 * Ukrainian have their own letters, so there is nothing to mix on one keyboard).
 */
final class Multilingual {
    private Multilingual() {}

    private static final Set<String> LATIN = new HashSet<>(Arrays.asList(
            KeyboardPreferences.LANG_EN, KeyboardPreferences.LANG_EN_IN, KeyboardPreferences.LANG_ES, KeyboardPreferences.LANG_FR,
            KeyboardPreferences.LANG_DE, KeyboardPreferences.LANG_IT, KeyboardPreferences.LANG_PT,
            KeyboardPreferences.LANG_PT_BR, KeyboardPreferences.LANG_NL, KeyboardPreferences.LANG_PL,
            KeyboardPreferences.LANG_RO, KeyboardPreferences.LANG_CS, KeyboardPreferences.LANG_CA, KeyboardPreferences.LANG_SV, KeyboardPreferences.LANG_HU, KeyboardPreferences.LANG_SW, KeyboardPreferences.LANG_ID,
            KeyboardPreferences.LANG_MS, KeyboardPreferences.LANG_FIL, KeyboardPreferences.LANG_TR,
            KeyboardPreferences.LANG_HI_LATN));

    static boolean isEligible(String code) {
        return code != null && LATIN.contains(code);
    }

    /** The other language of the pair for this one, or null (pair stored as "a,b"). */
    static String partnerOf(String pair, String code, List<String> enabled) {
        if (pair == null || code == null) return null;
        String[] p = pair.split(",");
        if (p.length != 2 || p[0].equals(p[1])) return null;
        String other = code.equals(p[0]) ? p[1] : code.equals(p[1]) ? p[0] : null;
        if (other == null || !isEligible(code) || !isEligible(other)) return null;
        if (enabled != null && (!enabled.contains(code) || !enabled.contains(other))) return null;
        return other;
    }

    /**
     * Merges two three-slot lists ([second, best, third]) into one in the same shape.
     * While a word is typed: the active language keeps its own order, and the second language's
     * words that continue what is typed take turns with it. The second language never adds a
     * correction, and with nothing of its own to add the active list is returned unchanged.
     * After a space: the language that knows the previous word gives the next words.
     */
    static List<String> mergeSlots(List<String> a, List<String> b, String prefix,
                                   boolean aKnowsPrev, boolean bKnowsPrev) {
        List<String> ra = ranked(a), rb = ranked(b);
        String p = prefix == null ? "" : prefix;
        List<String> order = new ArrayList<>();
        if (p.isEmpty()) {
            if (bKnowsPrev && !aKnowsPrev) {
                order.addAll(rb);
                order.addAll(ra);
            } else {
                order.addAll(ra);
                if (bKnowsPrev) order.addAll(rb);
            }
        } else {
            // The active language keeps its own order (its best stays first); the second
            // language's words that continue what is typed take turns with it.
            List<String> cb = new ArrayList<>();
            for (String w : rb) if (startsWith(w, p)) cb.add(w);
            if (cb.isEmpty()) return a == null ? Arrays.asList("", "", "") : a;
            for (int i = 0; i < Math.max(ra.size(), cb.size()); i++) {
                if (i < ra.size()) order.add(ra.get(i));
                if (i < cb.size()) order.add(cb.get(i));
            }
        }
        List<String> top = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String w : order) {
            if (w == null || w.isEmpty()) continue;
            if (seen.add(w.toLowerCase(Locale.ROOT))) top.add(w);
            if (top.size() == 3) break;
        }
        String best = top.size() > 0 ? top.get(0) : "";
        String second = top.size() > 1 ? top.get(1) : "";
        String third = top.size() > 2 ? top.get(2) : "";
        return Arrays.asList(second, best, third);
    }

    /** [second, best, third] → best first. */
    private static List<String> ranked(List<String> slots) {
        List<String> out = new ArrayList<>();
        if (slots == null) return out;
        int[] order = {1, 0, 2};
        for (int i : order) {
            if (i < slots.size() && slots.get(i) != null && !slots.get(i).isEmpty()) out.add(slots.get(i));
        }
        for (int i = 3; i < slots.size(); i++) {
            if (slots.get(i) != null && !slots.get(i).isEmpty()) out.add(slots.get(i));
        }
        return out;
    }

    /** Same start, ignoring case and accents ("esta" is continued by "está"). */
    private static boolean startsWith(String w, String p) {
        return bare(w).startsWith(bare(p));
    }

    private static String bare(String s) {
        String d = java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(d.length());
        for (int i = 0; i < d.length(); i++) {
            char c = d.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) continue;
            if (c == 'ł') sb.append('l');
            else if (c == 'ı') sb.append('i');
            else if (c == 'đ') sb.append('d');
            else if (c == 'ß') sb.append("ss");
            else sb.append(c);
        }
        return sb.toString();
    }
}
