package com.bbgboard.keyboard;

/**
 * The last 90 characters before the cursor, kept between keystrokes so typing does not wait on
 * the app to send them again. After a plain commit at the cursor the committed text is added to
 * what is known; the app's next cursor report confirms it (the cursor is where it should be) or
 * the text is dropped and read again. Plain Java, so it is tested on its own.
 */
final class TypingTextCache {
    static final int SIZE = 90;
    static final long MAX_AGE_MS = 1500L;

    private String text = null;
    private long time = 0L;
    private int selStart = -1, selEnd = -1, candidatesStart = -1;
    private int expected = -1;

    /** The known text, or null when it must be read from the app. */
    String get(long now) {
        return text != null && now - time < MAX_AGE_MS ? text : null;
    }

    /** Text just read from the app. */
    void put(String s, long now) {
        text = s;
        time = now;
    }

    void invalidate() {
        text = null;
        expected = -1;
    }

    /** A new text field: nothing is known; the cursor is where the app says. */
    void newField(int initialSelStart, int initialSelEnd) {
        invalidate();
        selStart = initialSelStart;
        selEnd = initialSelEnd;
        candidatesStart = -1;
    }

    /**
     * Text committed at the cursor. Kept only when nothing is selected or composing and the
     * known text is fresh; anything else drops it.
     */
    void onCommit(CharSequence committed, int newCursorPosition, boolean composing, long now) {
        int base = expected >= 0 ? expected : selEnd;
        if (text == null || committed == null || newCursorPosition != 1 || composing || candidatesStart >= 0
                || base < 0 || selStart != selEnd || now - time >= MAX_AGE_MS) {
            invalidate();
            return;
        }
        String all = text + committed.toString().replace('￼', ' ');
        text = all.length() > SIZE ? all.substring(all.length() - SIZE) : all;
        time = now;
        expected = base + committed.length();
    }

    /**
     * The app's cursor report: only where our last commit was expected keeps the text and
     * returns true; anything else (also a late report of an earlier commit) drops it.
     */
    boolean onSelection(int newSelStart, int newSelEnd, int newCandidatesStart) {
        boolean ours = expected >= 0 && newSelStart == expected && newSelEnd == expected
                && newCandidatesStart < 0 && text != null;
        selStart = newSelStart;
        selEnd = newSelEnd;
        candidatesStart = newCandidatesStart;
        if (ours) expected = -1;
        else invalidate();
        return ours;
    }
}
