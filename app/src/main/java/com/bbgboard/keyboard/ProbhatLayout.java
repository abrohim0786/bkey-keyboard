package com.bbgboard.keyboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Bangla Probhat keyboard. Typing follows the Unicode logical order (consonant, then its kar).
 * Three letter rows only: the view appends its own bottom row. Each key shows its Shift letter
 * small in the corner and on long-press. Letters are written as Unicode escapes so their
 * codepoint order does not depend on how this file was normalised.
 */
public final class ProbhatLayout {

    // দ ূ ী র ট এ ু ি ও প ে ো
    private static final String[] ROW1_BASE = {"দ", "ূ", "ী", "র", "ট", "এ",
            "ু", "ি", "ও", "প", "ে", "ো"};
    // ধ ঊ ঈ ড় ঠ ঐ উ ই ঔ ফ ৈ ৌ
    private static final String[] ROW1_SHIFT = {"ধ", "ঊ", "ঈ", "ড়", "ঠ", "ঐ",
            "উ", "ই", "ঔ", "ফ", "ৈ", "ৌ"};
    // া স ড ত গ হ জ ক ল
    private static final String[] ROW2_BASE = {"া", "স", "ড", "ত", "গ", "হ",
            "জ", "ক", "ল"};
    // অ ষ ঢ থ ঘ ঃ ঝ খ ং
    private static final String[] ROW2_SHIFT = {"অ", "ষ", "ঢ", "থ", "ঘ", "ঃ",
            "ঝ", "খ", "ং"};
    // য় শ চ আ ব ন ম ৃ ্
    private static final String[] ROW3_BASE = {"য়", "শ", "চ", "আ", "ব", "ন",
            "ম", "ৃ", "্"};
    // য ঢ় ছ ঋ ভ ণ ঙ ৃ ঁ
    private static final String[] ROW3_SHIFT = {"য", "ঢ়", "ছ", "ঋ", "ভ", "ণ",
            "ঙ", "ৃ", "ঁ"};

    private static final String YA_PHALA = "্য";
    private static final String KHANDA_TA = "ৎ";

    private static final List<List<BlackBerryKeyboardView.KeyDef>> BASE_ROWS = buildRows(false);
    private static final List<List<BlackBerryKeyboardView.KeyDef>> SHIFT_ROWS = buildRows(true);

    private ProbhatLayout() {
    }

    /** The three letter rows for the requested layer, ready to be drawn as-is. */
    public static List<List<BlackBerryKeyboardView.KeyDef>> rows(boolean shifted) {
        return shifted ? SHIFT_ROWS : BASE_ROWS;
    }

    private static List<List<BlackBerryKeyboardView.KeyDef>> buildRows(boolean shifted) {
        List<List<BlackBerryKeyboardView.KeyDef>> rows = new ArrayList<>(3);
        rows.add(row(ROW1_BASE, ROW1_SHIFT, shifted, false));
        rows.add(row(ROW2_BASE, ROW2_SHIFT, shifted, false));
        rows.add(row(ROW3_BASE, ROW3_SHIFT, shifted, true));
        return Collections.unmodifiableList(rows);
    }

    private static List<BlackBerryKeyboardView.KeyDef> row(String[] base, String[] shift, boolean shifted,
                                                           boolean withShiftKeys) {
        List<BlackBerryKeyboardView.KeyDef> row = new ArrayList<>(base.length + 2);
        if (withShiftKeys) {
            row.add(new BlackBerryKeyboardView.KeyDef("⬆", "",
                    Collections.<String>emptyList(), BlackBerryKeyboardView.KeyType.SHIFT, 1.35f));
        }
        for (int i = 0; i < base.length; i++) {
            String main = shifted ? shift[i] : base[i];
            List<String> alts = new ArrayList<>();
            String sub = "";
            if (!shifted && !shift[i].equals(base[i])) {
                sub = shift[i];
                alts.add(shift[i]);
            }
            // Shift layer extras, shown small in the corner: ঞ on ঐ, ৎ on উ.
            if (shifted && "\u0990".equals(main)) { sub = "\u099E"; alts.add("\u099E"); }
            if (shifted && "\u0989".equals(main)) { sub = KHANDA_TA; alts.add(KHANDA_TA); }
            if ("ত".equals(main)) alts.add(KHANDA_TA);                    // ত: ৎ
            if ("য়".equals(main) || "য".equals(main)) alts.add(YA_PHALA); // য় য: ্য
            row.add(new BlackBerryKeyboardView.KeyDef(main, sub, Collections.unmodifiableList(alts)));
        }
        if (withShiftKeys) {
            row.add(new BlackBerryKeyboardView.KeyDef("⌫", "",
                    Collections.<String>emptyList(), BlackBerryKeyboardView.KeyType.BACKSPACE, 1.35f));
        }
        return Collections.unmodifiableList(row);
    }
}
