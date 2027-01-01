package com.bbgboard.keyboard;

/** Decides whether the space the keyboard added after an accepted suggestion can be removed. */
final class SpaceBeforePunct {
    private SpaceBeforePunct() {}

    /** French keeps a space before its question mark. */
    static boolean isMark(String typed, boolean french) {
        if (french && "?".equals(typed)) return false;
        return ".".equals(typed) || ",".equals(typed) || "?".equals(typed) || "\u061F".equals(typed);
    }

    /** True only when the text before the cursor ends with exactly the accepted word and one space. */
    static boolean canRemove(CharSequence before, String word) {
        if (before == null || word == null || word.isEmpty()) return false;
        String b = before.toString();
        if (!b.endsWith(word + " ")) return false;
        return !b.endsWith(word + "  ");
    }
}
