package com.bbgboard.keyboard;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What bkey's spell checker marks: only misspellings that are certain, from the checked lists the
 * keyboard already corrects with (each language's typo list and its neighbouring-key slips).
 * A word is never marked when it is a word in the dictionary of a language the user turned on, a
 * word the user taught the keyboard, or when its language is not turned on. Everything else counts
 * as right.
 */
final class SureMisspellings {

    /** wrong form (lower case) → fix */
    private final Map<String, String> fixes = new HashMap<>();
    /** wrong form → the languages whose lists give it */
    private final Map<String, Set<String>> langsOf = new HashMap<>();
    /** wrong form → the languages whose dictionaries have it as a real word */
    private final Map<String, Set<String>> realIn = new HashMap<>();

    /** Adds one language's pairs; a wrong form already added by another language is left out. */
    synchronized void add(String lang, Map<String, String> pairs) {
        if (pairs == null) return;
        for (Map.Entry<String, String> e : pairs.entrySet()) {
            String wrong = e.getKey() == null ? "" : e.getKey().toLowerCase(Locale.ROOT);
            String fix = e.getValue();
            if (wrong.length() < 3 || fix == null || fix.isEmpty() || !isPlainWord(wrong)) continue;
            if (fixes.containsKey(wrong)) {
                // Two lists disagree about the same form: not certain, so it is never marked.
                if (!fix.equalsIgnoreCase(fixes.get(wrong))) {
                    fixes.put(wrong, "");
                } else {
                    langsOf.get(wrong).add(lang);
                }
                continue;
            }
            if (fix.equalsIgnoreCase(wrong)) continue;
            fixes.put(wrong, fix);
            Set<String> ls = new HashSet<>();
            ls.add(lang);
            langsOf.put(wrong, ls);
        }
    }

    /** Drops every wrong form that is a word the user taught: never marked, whatever the language. */
    synchronized void removeRealWords(Collection<String> words) {
        if (words == null) return;
        for (String w : words) {
            if (w != null) fixes.remove(w.toLowerCase(Locale.ROOT));
        }
    }

    /** Notes the wrong forms that are real words in one language's dictionary (only those are kept). */
    synchronized void markRealWords(String lang, Collection<String> words) {
        if (words == null) return;
        for (String w : words) {
            if (w == null) continue;
            String lower = w.toLowerCase(Locale.ROOT);
            if (!fixes.containsKey(lower)) continue;
            Set<String> in = realIn.get(lower);
            if (in == null) realIn.put(lower, in = new HashSet<>());
            in.add(lang);
        }
    }

    synchronized int size() {
        int n = 0;
        for (String f : fixes.values()) if (!f.isEmpty()) n++;
        return n;
    }

    Set<String> wrongForms() {
        return fixes.keySet();
    }

    /**
     * The fix for a typed word, in the word's case, or null when the word is fine (or not
     * certain). enabled: the keyboard's languages; null means all.
     */
    synchronized String check(String typed, Collection<String> enabled) {
        if (typed == null) return null;
        String w = typed.trim();
        if (w.length() < 3 || !isPlainWord(w)) return null;
        // NASA, iPhone: typed like that on purpose.
        for (int i = 1; i < w.length(); i++) if (Character.isUpperCase(w.charAt(i))) return null;
        String lower = w.toLowerCase(Locale.ROOT);
        String fix = fixes.get(lower);
        if (fix == null || fix.isEmpty()) return null;
        // Only for a language that is turned on.
        if (enabled != null && !anyIn(langsOf.get(lower), enabled)) return null;
        // A real word in a language that is turned on (any language, when none are given).
        Set<String> in = realIn.get(lower);
        if (in != null && (enabled == null || anyIn(in, enabled))) return null;
        if (Character.isUpperCase(w.charAt(0)) && !fix.isEmpty()) {
            return fix.substring(0, 1).toUpperCase(Locale.ROOT) + fix.substring(1);
        }
        return fix;
    }

    /** The language whose list marks this word (one that is on), or null. */
    synchronized String langFor(String typed, Collection<String> enabled) {
        if (typed == null) return null;
        Set<String> langs = langsOf.get(typed.trim().toLowerCase(Locale.ROOT));
        if (langs == null) return null;
        for (String l : langs) if (enabled == null || enabled.contains(l)) return l;
        return null;
    }

    private static boolean anyIn(Set<String> langs, Collection<String> enabled) {
        if (langs == null) return false;
        for (String l : langs) if (enabled.contains(l)) return true;
        return false;
    }

    /** Letters only (with marks and an inner apostrophe): no digits, links or symbols. */
    static boolean isPlainWord(String w) {
        for (int i = 0; i < w.length(); ) {
            int cp = w.codePointAt(i);
            int type = Character.getType(cp);
            boolean ok = Character.isLetter(cp) || type == Character.NON_SPACING_MARK
                    || type == Character.COMBINING_SPACING_MARK
                    || ((cp == '\'' || cp == '’') && i > 0 && i < w.length() - 1);
            if (!ok) return false;
            i += Character.charCount(cp);
        }
        return true;
    }
}
