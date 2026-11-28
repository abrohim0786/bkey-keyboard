package com.bbgboard.keyboard;

/** Splits a token like "French,indoi" (no space after the comma) into "French" and "indoi". */
final class WordSplit {
    private WordSplit() {}

    private static boolean isSoft(char c) {
        return c == ',' || c == ';' || c == ':' || c == '،' || c == '؛';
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
        if (!Character.isLetter(token.charAt(end - 1)) || !Character.isLetter(token.charAt(start))) return null;
        return new String[]{token.substring(0, end), token.substring(start)};
    }
}
