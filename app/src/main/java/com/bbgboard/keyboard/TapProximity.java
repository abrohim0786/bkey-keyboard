package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Where each letter of the word was touched, and where the letter keys are: LatinIME's
 * InputPointers and ProximityInfo. Corrections use it to prefer the letters the finger really
 * landed near (a tap on the edge of "g" next to "h"), for every layout and script. Taken on the
 * main thread as a small copy, read on the prediction thread.
 */
final class TapProximity {

    /** A key counts as near a tap when its edge is within this many key widths (LatinIME: 1.2). */
    static final float NEAR = 1.2f;

    /** The letter keys of one layout: each letter's key as {left, top, right, bottom}. */
    static final class Keys {
        final Map<String, float[]> rects;
        final float keyWidth;
        /** The space key, null when the layout has none. */
        final float[] space;

        private Keys(Map<String, float[]> rects, float keyWidth, float[] space) {
            this.rects = rects;
            this.keyWidth = keyWidth;
            this.space = space;
        }

        static Keys of(List<List<BlackBerryKeyboardView.KeyDef>> rows) {
            Map<String, float[]> rects = new HashMap<>();
            Map<Integer, Integer> widths = new HashMap<>();
            float[] space = null;
            for (List<BlackBerryKeyboardView.KeyDef> row : rows) {
                for (BlackBerryKeyboardView.KeyDef k : row) {
                    if (k.type == BlackBerryKeyboardView.KeyType.SPACE) {
                        space = new float[]{k.rect.left, k.rect.top, k.rect.right, k.rect.bottom};
                    }
                    if (k.type != BlackBerryKeyboardView.KeyType.CHAR || k.main == null || k.main.isEmpty()) continue;
                    String l = k.main.toLowerCase(Locale.ROOT);
                    if (!rects.containsKey(l)) rects.put(l, new float[]{k.rect.left, k.rect.top, k.rect.right, k.rect.bottom});
                    widths.merge(Math.round(k.rect.width()), 1, Integer::sum);
                }
            }
            // The most common letter-key width (LatinIME's mostCommonKeyWidth).
            int best = 0, bestCount = 0;
            for (Map.Entry<Integer, Integer> e : widths.entrySet()) {
                if (e.getValue() > bestCount) { best = e.getKey(); bestCount = e.getValue(); }
            }
            return new Keys(rects, best, space);
        }
    }

    /** The letters typed lately with their touch points; kept by the keyboard service. */
    static final class Trace {
        private static final int MAX = 48;
        private final StringBuilder letters = new StringBuilder();
        private final float[] xs = new float[MAX], ys = new float[MAX];
        /** A space was typed: the next letter starts a new word (the space's own correction still reads this one). */
        private boolean wordEnded;

        /** A typed text with its touch point (null when it did not come from a tap). */
        void add(String text, float[] point) {
            if (text == null) return;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (Character.isWhitespace(c)) { wordEnded = true; continue; }
                if (wordEnded) clear();
                if (letters.length() == MAX) {
                    letters.deleteCharAt(0);
                    System.arraycopy(xs, 1, xs, 0, MAX - 1);
                    System.arraycopy(ys, 1, ys, 0, MAX - 1);
                }
                int n = letters.length();
                letters.append(c);
                xs[n] = point != null ? point[0] : Float.NaN;
                ys[n] = point != null ? point[1] : Float.NaN;
            }
        }

        void removeLast() {
            if (wordEnded) wordEnded = false;   // the space went: back in the word
            else if (letters.length() > 0) letters.setLength(letters.length() - 1);
        }

        void clear() {
            letters.setLength(0);
            wordEnded = false;
        }

        /** The touch points of this word when it is what was typed last, else null. */
        TapProximity snapshot(String word, Keys keys) {
            if (word == null || keys == null || keys.keyWidth <= 0) return null;
            int n = word.length(), start = letters.length() - n;
            if (n == 0 || start < 0 || !letters.substring(start).equals(word)) return null;
            float[] x = new float[n], y = new float[n];
            System.arraycopy(xs, start, x, 0, n);
            System.arraycopy(ys, start, y, 0, n);
            return new TapProximity(word, x, y, keys, null);
        }
    }

    private final String word;
    private final float[] xs, ys;
    private final Keys keys;
    private final Map<String, float[]> folded;

    private TapProximity(String word, float[] xs, float[] ys, Keys keys, Map<String, float[]> folded) {
        this.word = word;
        this.xs = xs;
        this.ys = ys;
        this.keys = keys;
        this.folded = folded;
    }

    /** The typed word letter by letter in the words' folded form, or null if a letter does not fold to one. */
    String foldedWord(Function<String, String> fold) {
        StringBuilder sb = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            String f = fold.apply(String.valueOf(word.charAt(i)));
            if (f == null || f.length() != 1) return null;
            sb.append(f);
        }
        return sb.toString();
    }

    /** The same touches with the keys looked up by folded letter, as the words are compared. */
    TapProximity bind(Function<String, String> fold) {
        Map<String, float[]> m = new HashMap<>();
        for (Map.Entry<String, float[]> e : keys.rects.entrySet()) {
            String f = fold.apply(e.getKey());
            if (f != null && !m.containsKey(f)) m.put(f, e.getValue());
        }
        return new TapProximity(word, xs, ys, keys, m);
    }

    /**
     * How far the i-th touch was from the key of this (folded) letter, to its nearest edge, in key
     * widths: 0 on the key. NaN when the touch or the key is not known.
     */
    float distance(int i, char letter) {
        if (folded == null || i < 0 || i >= xs.length || Float.isNaN(xs[i])) return Float.NaN;
        float[] r = folded.get(String.valueOf(letter));
        if (r == null) return Float.NaN;
        float dx = Math.max(Math.max(r[0] - xs[i], 0f), xs[i] - r[2]);
        float dy = Math.max(Math.max(r[1] - ys[i], 0f), ys[i] - r[3]);
        return (float) Math.hypot(dx, dy) / keys.keyWidth;
    }

    /** Whether these are the touches of a word of this many letters. */
    boolean isFor(int letters) {
        return xs.length == letters;
    }

    /** Whether the i-th letter's key sits right above the space key and was touched in its bottom quarter. */
    boolean bySpace(int i) {
        float[] key = keys.rects.get(String.valueOf(word.charAt(i))), space = keys.space;
        if (key == null || space == null || Float.isNaN(xs[i])) return false;
        float height = key[3] - key[1];
        return space[1] - key[3] < height / 2 && xs[i] >= space[0] && xs[i] <= space[2]
                && ys[i] >= key[3] - height / 4;
    }
}
