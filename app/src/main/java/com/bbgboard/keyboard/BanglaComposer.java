package com.bbgboard.keyboard;

import android.view.inputmethod.InputConnection;

import java.util.function.Supplier;

/**
 * Live Latin-to-Bangla typing for Bangla mode.
 *
 * <p>Every consumed key goes into a roman buffer whose transliteration is shown as the
 * composing text, so the output updates on each key and backspace edits the roman word
 * rather than the Bangla letters. A word boundary ends the word with {@link #finish()};
 * {@link #reset()} drops the buffer without touching the text on screen.
 */
public final class BanglaComposer {

    /** The punctuation keys the phonetic engine reads. Any other non-letter ends a word. */
    private static final String PUNCTUATION_KEYS = ".,$^:%/\\`";

    private final Supplier<InputConnection> inputConnection;
    private final StringBuilder roman = new StringBuilder();
    private boolean composing = false;
    /** Length of the last text passed to setComposingText, for stale-selection detection. */
    private int renderedLength = 0;
    /** The last Bangla string shown as composing text, for stale-buffer detection. */
    private String renderedText = "";
    /** Fixed Bengali mode: keys are Bangla letters and the buffer holds Bangla text. */
    private boolean fixed = false;

    public BanglaComposer(Supplier<InputConnection> ic) {
        this.inputConnection = ic;
    }

    /** Switches between phonetic (false) and a fixed Bengali layout (true). */
    public void setFixedLayout(boolean on) {
        if (this.fixed != on) {
            finish(); // commit the buffer with the mode that built it
            this.fixed = on;
        }
    }

    /**
     * Appends one roman key and shows its Bangla. Returns false, and changes nothing, for
     * anything that is not a single ASCII letter, digit or phonetic punctuation key. In
     * fixed-layout mode, a 1-to-3 char Bengali sequence (including conjuncts like ্য, ্র, র্)
     * is appended as-is so it stays inside the composing word.
     */
    public boolean handleCharacter(String text) {
        if (text == null || text.isEmpty()) return false;
        if (fixed) {
            // Fixed layout: Bangla keys (and 1-3 char conjuncts / explicit joiners) are already the final output.
            if (text.length() > 3) return false;
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (!isBanglaLetter(ch) && ch != '\u200C' && ch != '\u200D') return false;
            }
            InputConnection ic = connection();
            if (ic == null) return false;
            roman.append(text);
            String rendered = roman.toString();
            ic.setComposingText(rendered, 1);
            renderedText = rendered;
            renderedLength = roman.length();
            composing = true;
            return true;
        }
        if (text.length() != 1) return false;
        char c = text.charAt(0);
        if (!isPhoneticKey(c)) return false;
        InputConnection ic = connection();
        if (ic == null) return false;
        roman.append(text.charAt(0));
        render(ic);
        return true;
    }

    /** Removes the last roman key and re-renders. False when no word is in progress. */
    public boolean handleBackspace() {
        if (roman.length() == 0) return false;
        InputConnection ic = connection();
        if (ic == null) return false;
        roman.deleteCharAt(roman.length() - 1);
        if (roman.length() == 0) {
            ic.setComposingText("", 1);
            ic.finishComposingText();
            composing = false;
            renderedLength = 0;
            renderedText = "";
        } else if (fixed) {
            String rendered = roman.toString();
            ic.setComposingText(rendered, 1);
            renderedText = rendered;
            renderedLength = roman.length();
        } else {
            render(ic);
        }
        return true;
    }

    /** Commits the word on screen and forgets the buffer. */
    public void finish() {
        if (roman.length() == 0) {
            composing = false;
            renderedLength = 0;
            renderedText = "";
            return;
        }
        InputConnection ic = connection();
        roman.setLength(0);
        composing = false;
        renderedLength = 0;
        renderedText = "";
        if (ic != null) ic.finishComposingText();
    }

    /** Forgets the buffer without touching the text on screen. */
    public void reset() {
        roman.setLength(0);
        composing = false;
        renderedLength = 0;
        renderedText = "";
    }

    /** Length of the composing text currently on screen, for validating selection callbacks. */
    public int composingLength() {
        return renderedLength;
    }

    /** The last Bangla string shown as composing text, for stale-buffer detection. */
    public String lastRendered() {
        return renderedText != null ? renderedText : "";
    }

    /** True while a word is being built, i.e. while backspace should edit the roman buffer. */
    public boolean isComposing() {
        return composing;
    }

    /** Last character in the active composing buffer, or 0 when empty. */
    public char lastChar() {
        return roman.length() > 0 ? roman.charAt(roman.length() - 1) : 0;
    }

    private void render(InputConnection ic) {
        String bangla = BanglaPhoneticEngine.transliterate(PhoneticCorrections.correct(roman.toString()));
        if (bangla == null || bangla.isEmpty()) {
            // The keys so far write nothing yet ("`"): keep the screen empty but the buffer
            // alive, so the next key can still finish the word.
            ic.setComposingText("", 1);
            ic.finishComposingText();
            renderedLength = 0;
            renderedText = "";
        } else {
            ic.setComposingText(bangla, 1);
            renderedLength = bangla.length();
            renderedText = bangla;
        }
        composing = true;
    }

    private InputConnection connection() {
        return inputConnection != null ? inputConnection.get() : null;
    }

    private static boolean isPhoneticKey(char c) {
        if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) return true;
        return PUNCTUATION_KEYS.indexOf(c) >= 0;
    }

    /** A single Bengali character, U+0980..U+09FF (letters, signs and Bengali digits). */
    private static boolean isBanglaLetter(char c) {
        return c >= 0x0980 && c <= 0x09FF;
    }
}
