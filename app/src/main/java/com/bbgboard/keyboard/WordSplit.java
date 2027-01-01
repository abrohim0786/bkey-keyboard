package com.bbgboard.keyboard;

/**
 * Finds the word in what is typed between two spaces: "French,indoi" (no space after the comma) is
 * "French" and "indoi", and the word of "(wat" is "wat".
 */
final class WordSplit {
    private WordSplit() {}

    /** Brackets and quotes that open before a word and are not part of it. */
    private static final String BRACKETS = "([{<«‹“„";
    private static final String OPENING = BRACKETS + "\"'‘¿¡";

    private static boolean isSoft(char c) {
        return c == ',' || c == ';' || c == ':' || c == '،' || c == '؛' || BRACKETS.indexOf(c) >= 0;
    }

    /** Where the word of the token starts: after its opening or sentence marks when a letter follows them, or
     *  when there is nothing else; otherwise 0 ("(5", "<3"). A word in single quotes keeps both:
     *  the one that closes it looks like an apostrophe. */
    static int wordStart(String token) {
        int n = token.length(), i = 0;
        boolean quoted = n > 1 && isSingleQuote(token.charAt(n - 1));
        while (i < n && (isOpening(token.charAt(i)) || FinishedWord.isMark(token.charAt(i))) && !(quoted && isSingleQuote(token.charAt(i)))) i++;
        return i == n || Character.isLetter(token.charAt(i)) || isSingleQuote(token.charAt(i)) ? i : 0;
    }

    private static boolean isSingleQuote(char c) {
        return c == '\'' || c == '‘' || c == '’';
    }

    /** A letter, or a vowel sign after it (Bangla, Hindi, Arabic). */
    static boolean endsWord(char c) {
        int t = Character.getType(c);
        return Character.isLetter(c) || t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK;
    }

    static boolean isOpening(char c) {
        return OPENING.indexOf(c) >= 0;
    }

    /** What two spaces may turn into a period after, as in LatinIME: a word, a number, a closing
     *  quote or bracket, a sign or an emoji, but never another punctuation mark. */
    static boolean takesPeriod(int c) {
        int t = Character.getType(c);
        return Character.isLetterOrDigit(c) || t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK
                || t == Character.OTHER_SYMBOL || t == Character.MODIFIER_SYMBOL || t == Character.CURRENCY_SYMBOL
                || "'\")]}>+%’”»".indexOf(c) >= 0;
    }

    /** Returns {head, tail} when the token is letters + separator + letters, otherwise null. */
    static String[] splitAtSoftPunct(String token) {
        if (token == null || token.length() < 3) return null;
        if (token.indexOf('@') >= 0 || token.contains("://") || token.contains("www.")) return null;
        for (int i = 0; i < token.length(); i++) {
            if (Character.isDigit(token.charAt(i))) return null;
        }
        int cut = -1;
        for (int i = token.length() - 1; i >= 1; i--) {
            if (isSoft(token.charAt(i))) { cut = i; break; }
        }
        if (cut < 1) return null;
        int end = cut;
        while (end > 0 && isSoft(token.charAt(end - 1))) end--;
        int start = cut + 1;
        if (end <= 0 || start >= token.length()) return null;
        if (!endsWord(token.charAt(end - 1)) || !Character.isLetter(token.charAt(start))) return null;
        return new String[]{token.substring(0, end), token.substring(start)};
    }

    /**
     * Returns {head, tail} for a dot between two words with no space ("look.keyboa"), otherwise
     * null. Addresses, paths, numbers and abbreviations (e.g, U.S, z.B) stay whole.
     */
    static String[] splitAtDot(String token) {
        int cut = token == null ? -1 : token.lastIndexOf('.');
        if (cut < 1 || cut == token.length() - 1 || token.regionMatches(true, 0, "www.", 0, 4)) return null;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c != '.' && c != '-' && !endsWord(c) && !isSingleQuote(c)) return null;
        }
        int end = cut;
        while (end > 0 && token.charAt(end - 1) == '.') end--;
        if (end == 0 || !endsWord(token.charAt(end - 1)) || !Character.isLetter(token.charAt(cut + 1))) return null;
        int before = end - (token.lastIndexOf('.', end - 1) + 1);
        if (before == 1 && token.length() - cut - 1 <= 2) return null;
        return new String[]{token.substring(0, end), token.substring(cut + 1)};
    }

    /** The last three words of the text, the last one first; "" for each one missing. Read from the
     *  end, as this runs on every key. */
    static String[] lastThree(String text) {
        String[] out = {"", "", ""};
        int start = 0, end = text.length();
        while (end > 0 && text.charAt(end - 1) <= ' ') end--;
        while (start < end && text.charAt(start) <= ' ') start++;
        for (int n = 0; n < 3 && end > start; n++) {
            int from = end;
            while (from > start && !isSpace(text.charAt(from - 1))) from--;
            out[n] = text.substring(from, end);
            end = from;
            while (end > start && isSpace(text.charAt(end - 1))) end--;
        }
        return out;
    }

    private static boolean isSpace(char c) {
        return c == ' ' || (c >= '\t' && c <= '\r');
    }
}
