package com.bbgboard.keyboard;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Words above the letters (optional, as on the BlackBerry keyboards): each suggested word sits
 * small over the key of its next letter, and a flick up from that key types it. Kept apart from
 * the suggestion bar and from the picture of the keys: the words are drawn on top of the keys
 * every frame, so changing them never makes the keys be drawn again.
 */
final class KeyWordOverlay {

    /** Where each word goes: for word i, the folded letter of its key, or null when it has none. */
    static String[] place(List<String> words, String prefix, Function<String, String> fold) {
        String[] out = new String[words == null ? 0 : words.size()];
        if (words == null) return out;
        String p = prefix == null ? "" : prefix;
        String pf = foldAll(p, fold);
        List<String> used = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            String w = words.get(i);
            if (w == null || w.isEmpty() || w.indexOf(' ') >= 0) continue;
            int cp = nextLetterAt(w, p.length());
            if (cp < 0) continue;
            // The word must continue what is typed (a completion), not replace it.
            if (!foldAll(w.substring(0, Math.min(w.length(), p.length())), fold).equals(pf)) continue;
            String letter = fold.apply(new String(Character.toChars(cp)));
            if (letter == null || letter.isEmpty() || used.contains(letter)) continue;
            used.add(letter);
            out[i] = letter;
        }
        return out;
    }

    /** At most this many words sit on the keys at once, as on the BlackBerry keyboards. */
    static final int MAX_WORDS = 5;

    /**
     * Like {@link #place}, for the keys: the three slots come first (the best, in the middle
     * slot, before the other two), then the next-best words fill in only while fewer than
     * {@link #MAX_WORDS} found a key of their own. A word already among them is not used twice.
     */
    static String[] placeForKeys(List<String> words, int slots, String prefix, Function<String, String> fold) {
        return placeForKeys(words, slots, prefix, fold, null);
    }

    /**
     * As above; adjacent (when given) says whether two letters sit on keys side by side in the
     * same row. Two words never go on neighbouring keys, where their labels would run into
     * each other: the later word waits for a key further away.
     */
    static String[] placeForKeys(List<String> words, int slots, String prefix, Function<String, String> fold,
                                 java.util.function.BiPredicate<String, String> adjacent) {
        return placeForKeys(words, slots, prefix, fold, adjacent, null);
    }

    /** As above; wordOfLetter (when given) is filled with the word tried on each letter. */
    static String[] placeForKeys(List<String> words, int slots, String prefix, Function<String, String> fold,
                                 java.util.function.BiPredicate<String, String> adjacent,
                                 Map<String, String> wordOfLetter) {
        String[] out = new String[words == null ? 0 : words.size()];
        if (words == null) return out;
        String p = prefix == null ? "" : prefix;
        String pf = foldAll(p, fold);
        List<String> usedLetters = new ArrayList<>();
        List<String> usedWords = new ArrayList<>();
        List<Integer> order = new ArrayList<>();
        if (slots >= 2) order.add(1);
        for (int i = 0; i < words.size(); i++) if (!(slots >= 2 && i == 1)) order.add(i);
        int placed = 0;
        for (int i : order) {
            if (placed >= MAX_WORDS) break;
            String w = words.get(i);
            if (w == null || w.isEmpty() || w.indexOf(' ') >= 0) continue;
            String wf = foldAll(w, fold);
            if (usedWords.contains(wf)) continue;
            if (i < slots) usedWords.add(wf);
            int cp = nextLetterAt(w, p.length());
            if (cp < 0) continue;
            if (!foldAll(w.substring(0, Math.min(w.length(), p.length())), fold).equals(pf)) continue;
            String letter = fold.apply(new String(Character.toChars(cp)));
            if (letter == null || letter.isEmpty() || usedLetters.contains(letter)) continue;
            if (wordOfLetter != null) wordOfLetter.put(letter, w);
            if (adjacent != null) {
                boolean nextTo = false;
                for (String u : usedLetters) if (adjacent.test(u, letter)) { nextTo = true; break; }
                if (nextTo) continue;
            }
            usedLetters.add(letter);
            if (i >= slots) usedWords.add(wf);
            out[i] = letter;
            placed++;
        }
        return out;
    }

    private static int nextLetterAt(String w, int index) {
        if (index >= w.length()) return -1;
        int cp = w.codePointAt(index);
        return Character.isLetter(cp) ? cp : -1;
    }

    private static String foldAll(String s, Function<String, String> fold) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            String f = fold.apply(new String(Character.toChars(cp)));
            sb.append(f == null ? "" : f);
            i += Character.charCount(cp);
        }
        return sb.toString();
    }

    // ---- What is shown now ----
    private final Map<BlackBerryKeyboardView.KeyDef, String> wordOnKey = new IdentityHashMap<>();
    private final Map<BlackBerryKeyboardView.KeyDef, Integer> indexOnKey = new IdentityHashMap<>();
    private final Map<String, String> fittedCache = new HashMap<>();
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** The BlackBerry keyboard's colours: the rest of the word beige, the typed part white. */
    static final int WORD_COLOR = 0xFFD1CEC4;
    static final int TYPED_COLOR = 0xFFFFFFFF;
    /** The same on light themes: grey words, the typed part black. */
    static final int WORD_COLOR_LIGHT = 0xFF6E6A62;
    static final int TYPED_COLOR_LIGHT = 0xFF000000;
    private boolean lightTheme = false;

    void setLightTheme(boolean light) {
        lightTheme = light;
    }

    /** True for dark text (a light theme). */
    static boolean isDark(int color) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000 < 128;
    }
    /** The typed part of each word, drawn again over the word in its own colour. */
    final Paint typedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** How many chars of the words are already typed (every word on a key starts with them). */
    private int typedLen = 0;

    private BlackBerryKeyboardView.KeyDef dragKey = null;
    private float dragLiftPx = 0f;

    void setDragState(BlackBerryKeyboardView.KeyDef key, float liftPx) {
        this.dragKey = key;
        this.dragLiftPx = Math.max(0f, liftPx);
    }

    void clearDragState() {
        this.dragKey = null;
        this.dragLiftPx = 0f;
    }

    boolean isEmpty() {
        return wordOnKey.isEmpty();
    }

    void clear() {
        wordOnKey.clear();
        indexOnKey.clear();
        clearDragState();
    }

    /** Whether two words, each on its key, would be too close to show together. */
    interface Clash {
        boolean test(BlackBerryKeyboardView.KeyDef k1, String w1, BlackBerryKeyboardView.KeyDef k2, String w2);
    }

    /** Left and right of a word's label as {@link #draw} places it. */
    float[] labelSpan(BlackBerryKeyboardView.KeyDef k, String word, int viewWidth, float pad) {
        String shown = fitted(word, k.rect.width() * 2.4f);
        float w = paint.measureText(shown);
        float left = Math.max(pad, Math.min(viewWidth - pad - w, k.rect.centerX() - w / 2f));
        return new float[]{left, left + w};
    }

    /**
     * The key whose word is nearest to a point, as the BlackBerry keyboard picks a word: only
     * words whose label (from 55% of its height) is above the point count, measured from the
     * point to the label, and none further than reach. Null when none.
     */
    private float labelHeight() {
        return Math.max(paint.descent() - paint.ascent(), Math.max(12f, paint.getTextSize() * 1.15f));
    }

    /**
     * Returns the key whose floating word label directly contains (x, y), picking the closest
     * center when labels sit near each other (or null when no label is directly hit).
     */
    BlackBerryKeyboardView.KeyDef hitLabel(float x, float y, int viewWidth, float pad) {
        BlackBerryKeyboardView.KeyDef best = null;
        float bestDist = Float.MAX_VALUE;
        float h = labelHeight();
        for (Map.Entry<BlackBerryKeyboardView.KeyDef, String> e : wordOnKey.entrySet()) {
            BlackBerryKeyboardView.KeyDef k = e.getKey();
            float[] span = labelSpan(k, e.getValue(), viewWidth, pad);
            float labelTop = k.rect.top - h * 0.85f;
            float labelBottom = k.rect.top + h * 0.85f;
            if (x < span[0] - pad || x > span[1] + pad || y < labelTop || y > labelBottom) continue;
            float cx = (span[0] + span[1]) / 2f;
            float d = (float) Math.hypot(x - cx, y - k.rect.top);
            if (d < bestDist) { bestDist = d; best = k; }
        }
        return best;
    }

    BlackBerryKeyboardView.KeyDef nearestAbove(float x, float y, float reach, int viewWidth, float pad) {
        BlackBerryKeyboardView.KeyDef best = null;
        float bestDist = reach + 1f;
        float h = labelHeight();
        for (Map.Entry<BlackBerryKeyboardView.KeyDef, String> e : wordOnKey.entrySet()) {
            BlackBerryKeyboardView.KeyDef k = e.getKey();
            float[] span = labelSpan(k, e.getValue(), viewWidth, pad);
            float labelTop = k.rect.top - h * 0.65f;
            float labelBottom = k.rect.top + h * 0.65f;
            if (labelTop - h * 0.35f > y) continue;
            float nx = Math.max(span[0], Math.min(x, span[1]));
            float ny = Math.max(labelTop, Math.min(y, labelBottom));
            float d = (float) Math.hypot(x - nx, y - ny);
            if (d < bestDist) { bestDist = d; best = k; }
        }
        return best;
    }

    /** Puts the words on the letter keys of the given rows (words never on keys side by side). */
    void set(List<String> words, int slots, String prefix, Function<String, String> fold,
             List<List<BlackBerryKeyboardView.KeyDef>> rows) {
        set(words, slots, prefix, fold, rows, null);
    }

    /**
     * Puts the words on the letter keys of the given rows. With clash given, a word waits for
     * a key further away only when its label would come too close to one already placed;
     * without it, words never go on keys side by side in a row.
     */
    void set(List<String> words, int slots, String prefix, Function<String, String> fold,
             List<List<BlackBerryKeyboardView.KeyDef>> rows, Clash clash) {
        clear();
        typedLen = prefix == null ? 0 : prefix.length();
        if (words == null || words.isEmpty() || fold == null) return;
        // Where each letter's key is (row, position), to keep words off neighbouring keys.
        final Map<String, int[]> pos = new java.util.HashMap<>();
        for (int r = 0; r < rows.size(); r++) {
            List<BlackBerryKeyboardView.KeyDef> row = rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                BlackBerryKeyboardView.KeyDef k = row.get(c);
                if (k.type != BlackBerryKeyboardView.KeyType.CHAR || k.main == null || k.main.isEmpty()) continue;
                String l = fold.apply(k.main);
                if (l != null && !pos.containsKey(l)) pos.put(l, new int[]{r, c});
            }
        }
        final Map<String, String> wordOfLetter = new HashMap<>();
        java.util.function.BiPredicate<String, String> near;
        if (clash != null) {
            // Each letter's key, looked up once (the check runs for many pairs per keystroke).
            final Map<String, BlackBerryKeyboardView.KeyDef> keyOf = new HashMap<>();
            for (List<BlackBerryKeyboardView.KeyDef> row : rows) {
                for (BlackBerryKeyboardView.KeyDef k : row) {
                    if (k.type != BlackBerryKeyboardView.KeyType.CHAR || k.main == null || k.main.isEmpty()) continue;
                    String l = fold.apply(k.main);
                    if (!keyOf.containsKey(l)) keyOf.put(l, k);
                }
            }
            near = (a, b) -> {
                BlackBerryKeyboardView.KeyDef ka = keyOf.get(a), kb = keyOf.get(b);
                String wa = wordOfLetter.get(a), wb = wordOfLetter.get(b);
                return ka != null && kb != null && wa != null && wb != null && clash.test(ka, wa, kb, wb);
            };
        } else {
            near = (a, b) -> {
                int[] pa = pos.get(a), pb = pos.get(b);
                return pa != null && pb != null && pa[0] == pb[0] && Math.abs(pa[1] - pb[1]) == 1;
            };
        }
        String[] letters = placeForKeys(words, slots, prefix, fold, near, wordOfLetter);
        for (int i = 0; i < letters.length; i++) {
            if (letters[i] == null) continue;
            BlackBerryKeyboardView.KeyDef k = findKey(rows, letters[i], fold);
            if (k != null && !wordOnKey.containsKey(k)) {
                wordOnKey.put(k, words.get(i));
                indexOnKey.put(k, i);
            }
        }
    }

    private static BlackBerryKeyboardView.KeyDef findKey(List<List<BlackBerryKeyboardView.KeyDef>> rows,
                                                          String letter, Function<String, String> fold) {
        for (List<BlackBerryKeyboardView.KeyDef> row : rows) {
            for (BlackBerryKeyboardView.KeyDef k : row) {
                if (k.type != BlackBerryKeyboardView.KeyType.CHAR || k.main == null || k.main.isEmpty()) continue;
                if (letter.equals(fold.apply(k.main))) return k;
            }
        }
        return null;
    }

    /** The word shown on this key, or null. */
    String wordFor(BlackBerryKeyboardView.KeyDef k) {
        return k == null ? null : wordOnKey.get(k);
    }

    /** The suggestion index of the word on this key, or -1. */
    int indexFor(BlackBerryKeyboardView.KeyDef k) {
        Integer i = k == null ? null : indexOnKey.get(k);
        return i == null ? -1 : i;
    }

    /** Draws the words over the keys: centred on the key, sitting on its top edge. */
    void draw(Canvas canvas, int viewWidth, float pad) {
        if (wordOnKey.isEmpty()) return;
        int baseColor = paint.getColor();
        for (Map.Entry<BlackBerryKeyboardView.KeyDef, String> e : wordOnKey.entrySet()) {
            BlackBerryKeyboardView.KeyDef k = e.getKey();
            String shown = fitted(e.getValue(), k.rect.width() * 2.4f);
            float w = paint.measureText(shown);
            float cx = k.rect.centerX();
            float left = Math.max(pad, Math.min(viewWidth - pad - w, cx - w / 2f));
            boolean dragging = (k == dragKey && dragLiftPx > 0f);
            float baseline = k.rect.top - (paint.ascent() + paint.descent()) / 2f - (dragging ? dragLiftPx : 0f);
            if (dragging) {
                paint.setColor(lightTheme ? TYPED_COLOR_LIGHT : TYPED_COLOR);
            }
            canvas.drawText(shown, left, baseline, paint);
            drawTypedPart(canvas, shown, e.getValue(), left, w, baseline);
            if (dragging) {
                paint.setColor(baseColor);
            }
        }
    }

    /**
     * Draws the typed part of the word again in white, over the same text. The whole word is
     * drawn and only the typed part's width is shown (a clip), so joined letters (Arabic,
     * Bangla, Hindi) keep their shapes instead of being cut into two words.
     */
    private void drawTypedPart(Canvas canvas, String shown, String word, float left, float w, float baseline) {
        int n = typedPart(shown, word, typedLen);
        if (n <= 0) return;
        boolean rtl = isRtl(shown);
        float adv = Math.abs(paint.getRunAdvance(shown, 0, shown.length(), 0, shown.length(), rtl, n));
        if (adv <= 0f) return;
        typedPaint.set(paint);
        typedPaint.clearShadowLayer();   // the word under it already drew the shadow
        typedPaint.setColor(lightTheme ? TYPED_COLOR_LIGHT : TYPED_COLOR);
        float top = baseline + paint.ascent() - 2f, bottom = baseline + paint.descent() + 2f;
        int save = canvas.save();
        if (rtl) canvas.clipRect(left + w - adv, top, left + w, bottom);
        else canvas.clipRect(left, top, left + adv, bottom);
        canvas.drawText(shown, left, baseline, typedPaint);
        canvas.restoreToCount(save);
    }

    /** Chars of the shown text to colour: the typed part, but never the "…" of a cut word. */
    static int typedPart(String shown, String word, int typed) {
        if (typed <= 0 || shown == null || word == null) return 0;
        int n = Math.min(typed, word.length());
        if (!shown.equals(word)) n = Math.min(n, Math.max(0, shown.length() - 1));   // cut: ends with …
        if (n > 0 && n < shown.length() && Character.isLowSurrogate(shown.charAt(n))) n--;
        return n;
    }

    static boolean isRtl(String s) {
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            byte d = Character.getDirectionality(cp);
            if (d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return true;
            if (d == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return false;
            i += Character.charCount(cp);
        }
        return false;
    }

    private String fitted(String word, float maxW) {
        String key = word + '|' + Math.round(maxW) + '|' + Math.round(paint.getTextSize() * 10f);
        String f = fittedCache.get(key);
        if (f != null) return f;
        f = word;
        if (paint.measureText(f) > maxW) {
            while (f.length() > 2 && paint.measureText(f + "…") > maxW) f = f.substring(0, f.length() - 1);
            f = f + "…";
        }
        if (fittedCache.size() > 300) fittedCache.clear();
        fittedCache.put(key, f);
        return f;
    }
}
