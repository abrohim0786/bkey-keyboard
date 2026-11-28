package com.bbgboard.keyboard;

/**
 * Pure selection-decision logic for Bangla composing, kept free of Android so it can be
 * unit-tested on the JVM. {@link BlackBerryImeService#onUpdateSelection} performs exactly
 * the action this helper returns.
 */
final class BanglaComposerSelection {

    enum Action {
        NONE,
        FINISH,
        RESET
    }

    private BanglaComposerSelection() {
    }

    /**
     * Decides what to do with an active Bangla composing buffer when the selection changes.
     *
     * @param composing         whether a Bangla word is currently composing
     * @param candidatesStart   composing-region start reported by the framework, or -1
     * @param candidatesEnd     composing-region end reported by the framework, or -1
     * @param newSelStart       new selection start
     * @param newSelEnd         new selection end
     * @param composingLength   length of the composing text on screen
     * @param textBeforeCursor  text immediately before the cursor, or null if unavailable
     * @param lastRendered      the last Bangla string shown as composing text
     */
    static Action decide(boolean composing, int candidatesStart, int candidatesEnd,
                         int newSelStart, int newSelEnd, int composingLength,
                         CharSequence textBeforeCursor, String lastRendered) {
        if (!composing) {
            return Action.NONE;
        }

        boolean regionReported = candidatesStart >= 0 && candidatesEnd >= 0;
        if (regionReported
                && (candidatesEnd - candidatesStart) == composingLength
                && (newSelStart < candidatesStart || newSelEnd > candidatesEnd)) {
            return Action.FINISH;
        }

        boolean regionGone = candidatesStart < 0 || candidatesEnd < 0;
        if (regionGone) {
            boolean textMatches = textBeforeCursor != null
                    && lastRendered.equals(textBeforeCursor.toString());
            if (!textMatches) {
                return Action.RESET;
            }
        }

        return Action.NONE;
    }
}
