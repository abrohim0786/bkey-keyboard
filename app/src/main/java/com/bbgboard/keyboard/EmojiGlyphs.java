package com.bbgboard.keyboard;

import android.graphics.Paint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Which emoji this phone can draw: an older Android shows newer ones as empty boxes. */
final class EmojiGlyphs {
    private EmojiGlyphs() {}

    private static final Paint PAINT = new Paint();
    private static final Map<String, Boolean> KNOWN = new HashMap<>();

    /** The ones the phone draws, in the same order. */
    static List<String> shown(String[] emojis) {
        List<String> out = new ArrayList<>(emojis.length);
        for (String em : emojis) if (canDraw(em)) out.add(em);
        return out;
    }

    /** Asked with and without the "as emoji" mark, which some fonts leave out. */
    static boolean canDraw(String em) {
        Boolean known = KNOWN.get(em);
        if (known == null) {
            known = PAINT.hasGlyph(em) || PAINT.hasGlyph(em.replace("\uFE0F", ""));
            KNOWN.put(em, known);
        }
        return known;
    }
}
