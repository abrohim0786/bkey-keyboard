package com.bbgboard.keyboard;

import android.view.inputmethod.InputConnection;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Hindi typed with English letters ("abc → हिन्दी"). The English letters of the word being typed
 * are kept in a buffer and the best Hindi word for them is shown as composing text, so backspace
 * edits the English letters. Space, punctuation or Enter keeps the Hindi word; a suggestion can
 * pick another Hindi word or keep the English letters as typed.
 */
public final class HindiComposer {

    private final Supplier<InputConnection> inputConnection;
    private final StringBuilder roman = new StringBuilder();
    private boolean composing = false;
    private String rendered = "";
    private List<String> candidates = new ArrayList<>();

    public HindiComposer(Supplier<InputConnection> ic) {
        this.inputConnection = ic;
    }

    /** Adds one English letter and shows the Hindi word. False, changing nothing, for anything else. */
    public boolean handleCharacter(String text) {
        if (text == null || text.length() != 1) return false;
        char c = text.charAt(0);
        if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'))) return false;
        InputConnection ic = connection();
        if (ic == null) return false;
        roman.append(c);
        render(ic);
        return true;
    }

    /** Removes the last English letter. False when no word is being typed. */
    public boolean handleBackspace() {
        if (roman.length() == 0) return false;
        InputConnection ic = connection();
        if (ic == null) return false;
        roman.deleteCharAt(roman.length() - 1);
        if (roman.length() == 0) {
            ic.setComposingText("", 1);
            ic.finishComposingText();
            clear();
        } else {
            render(ic);
        }
        return true;
    }

    /** Keeps the Hindi word on screen and forgets the buffer. */
    public void finish() {
        if (roman.length() == 0) {
            clear();
            return;
        }
        InputConnection ic = connection();
        clear();
        if (ic != null) ic.finishComposingText();
    }

    /** Replaces the word being typed with {@code word} (a Hindi choice or the English letters). */
    public void commit(String word) {
        InputConnection ic = connection();
        clear();
        if (ic == null) return;
        ic.setComposingText(word, 1);
        ic.finishComposingText();
    }

    /** Forgets the buffer without touching the text on screen. */
    public void reset() {
        clear();
    }

    public boolean isComposing() {
        return composing;
    }

    public int composingLength() {
        return rendered.length();
    }

    public String lastRendered() {
        return rendered;
    }

    /**
     * The three suggestion slots while a word is typed: the English letters as typed, the Hindi
     * word on screen (middle) and the next Hindi choice.
     */
    public List<String> barSuggestions() {
        List<String> bar = new ArrayList<>(3);
        String typed = roman.toString();
        String second = candidates.size() > 1 ? candidates.get(1) : "";
        bar.add(typed.equals(rendered) ? "" : typed);
        bar.add(rendered);
        bar.add(second.equals(rendered) ? "" : second);
        return bar;
    }

    private void render(InputConnection ic) {
        String typed = roman.toString();
        HindiTransliterator t = HindiTransliterator.get();
        List<String> found = t != null ? t.candidates(typed, 2) : new ArrayList<String>();
        candidates = new ArrayList<>(found);
        String best = found.isEmpty() ? HindiTransliterator.fallback(typed) : found.get(0);
        if (found.size() < 2) {
            String byRule = HindiTransliterator.fallback(typed);
            if (!byRule.equals(best)) candidates.add(byRule);
        }
        if (candidates.isEmpty()) candidates.add(best);
        ic.setComposingText(best, 1);
        rendered = best;
        composing = true;
    }

    private void clear() {
        roman.setLength(0);
        composing = false;
        rendered = "";
        candidates = new ArrayList<>();
    }

    private InputConnection connection() {
        return inputConnection != null ? inputConnection.get() : null;
    }
}
