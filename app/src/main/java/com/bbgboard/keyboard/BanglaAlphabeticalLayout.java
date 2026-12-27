package com.bbgboard.keyboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Gboard-style Bangla Alphabetical (অ আ ই ঈ / ক খ গ ঘ) keyboard layout with dynamic
 * vowel-to-matra (কার) switching on Row 1 and ঋ/ৃ on Row 5.
 * Five letter rows only: the view appends its own bottom bar row.
 * Precomposed letters, vowel signs, and conjuncts are written as explicit Unicode escapes
 * so their codepoint order never depends on file normalization.
 */
public final class BanglaAlphabeticalLayout {

    // Row 1 — Independent vowels (afterConsonant == false)
    private static final String[] ROW1_VOWELS = {
            "\u0985", // অ
            "\u0986", // আ
            "\u0987", // ই
            "\u0988", // ঈ
            "\u0989", // উ
            "\u098A", // ঊ
            "\u098F", // এ
            "\u0990", // ঐ
            "\u0993", // ও
            "\u0994"  // ঔ
    };

    // Row 1 — Dependent matras (afterConsonant == true); first key stays অ with long-press ্.
    private static final String[] ROW1_MATRAS = {
            "\u0985", // অ (long-press ্)
            "\u09BE", // া
            "\u09BF", // ি
            "\u09C0", // ী
            "\u09C1", // ু
            "\u09C2", // ূ
            "\u09C7", // ে
            "\u09C8", // ৈ
            "\u09CB", // ো
            "\u09CC"  // ৌ
    };

    // Row 2 — ক খ গ ঘ ঙ চ ছ জ ঝ ঞ
    private static final String[] ROW2 = {
            "\u0995", "\u0996", "\u0997", "\u0998", "\u0999",
            "\u099A", "\u099B", "\u099C", "\u099D", "\u099E"
    };

    // Row 3 — ট ঠ ড ঢ ণ ত থ দ ধ ন
    private static final String[] ROW3 = {
            "\u099F", "\u09A0", "\u09A1", "\u09A2", "\u09A3",
            "\u09A4", "\u09A5", "\u09A6", "\u09A7", "\u09A8"
    };

    // Row 4 — প ফ ব ভ ম য র ল শ ষ
    private static final String[] ROW4 = {
            "\u09AA", "\u09AB", "\u09AC", "\u09AD", "\u09AE",
            "\u09AF", "\u09B0", "\u09B2", "\u09B6", "\u09B7"
    };

    // Row 5 leading consonants & khanda-ta — স হ ড় ঢ় য় ৎ
    private static final String[] ROW5_HEAD = {
            "\u09B8", // স
            "\u09B9", // হ
            "\u09DC", // ড়
            "\u09DD", // ঢ়
            "\u09DF", // য়
            "\u09CE"  // ৎ
    };

    private static final String HASANTA = "\u09CD";          // ্
    private static final String YA_PHALA = "\u09CD\u09AF";   // ্য
    private static final String RA_PHALA = "\u09CD\u09B0";   // ্র
    private static final String REPH = "\u09B0\u09CD";       // র্
    private static final String BA_PHALA = "\u09CD\u09AC";   // ্ব
    private static final String RI = "\u098B";               // ঋ
    private static final String RI_MATRA = "\u09C3";         // ৃ
    private static final String ANUSVARA = "\u0982";         // ং
    private static final String VISARGA = "\u0983";          // ঃ
    private static final String CHANDRABINDU = "\u0981";     // ঁ
    private static final String TAKA = "\u09F3";             // ৳

    private static final List<List<BlackBerryKeyboardView.KeyDef>> VOWEL_ROWS = buildRows(false);
    private static final List<List<BlackBerryKeyboardView.KeyDef>> MATRA_ROWS = buildRows(true);

    private BanglaAlphabeticalLayout() {
    }

    /** The five letter rows for the requested vowel (false) or matra (true) layer. */
    public static List<List<BlackBerryKeyboardView.KeyDef>> rows(boolean afterConsonant) {
        return afterConsonant ? MATRA_ROWS : VOWEL_ROWS;
    }

    /**
     * True for Bengali consonants (ক–হ, ড়, ঢ়, য়) after which Row 1 switches from
     * independent vowels to dependent matras (কার) and ঋ switches to ৃ.
     */
    public static boolean isBanglaConsonant(char c) {
        return (c >= '\u0995' && c <= '\u09B9')
                || c == '\u09DC'
                || c == '\u09DD'
                || c == '\u09DF';
    }

    private static List<List<BlackBerryKeyboardView.KeyDef>> buildRows(boolean afterConsonant) {
        List<List<BlackBerryKeyboardView.KeyDef>> rows = new ArrayList<>(5);
        rows.add(buildVowelOrMatraRow(afterConsonant));
        rows.add(plainRow(ROW2));
        rows.add(plainRow(ROW3));
        rows.add(plainRow(ROW4));
        rows.add(buildRow5(afterConsonant));
        return Collections.unmodifiableList(rows);
    }

    private static List<BlackBerryKeyboardView.KeyDef> buildVowelOrMatraRow(boolean afterConsonant) {
        List<BlackBerryKeyboardView.KeyDef> row = new ArrayList<>(10);
        for (int i = 0; i < ROW1_VOWELS.length; i++) {
            String main = afterConsonant ? ROW1_MATRAS[i] : ROW1_VOWELS[i];
            if (i == 0) {
                row.add(new BlackBerryKeyboardView.KeyDef(main, "",
                        Collections.singletonList(HASANTA)));
            } else {
                String alt = afterConsonant ? ROW1_VOWELS[i] : ROW1_MATRAS[i];
                row.add(new BlackBerryKeyboardView.KeyDef(main, "",
                        Collections.singletonList(alt)));
            }
        }
        return Collections.unmodifiableList(row);
    }

    private static List<BlackBerryKeyboardView.KeyDef> plainRow(String[] letters) {
        List<BlackBerryKeyboardView.KeyDef> row = new ArrayList<>(letters.length);
        for (String s : letters) {
            row.add(new BlackBerryKeyboardView.KeyDef(s));
        }
        return Collections.unmodifiableList(row);
    }

    private static List<BlackBerryKeyboardView.KeyDef> buildRow5(boolean afterConsonant) {
        List<BlackBerryKeyboardView.KeyDef> row = new ArrayList<>(10);
        for (String s : ROW5_HEAD) {
            row.add(new BlackBerryKeyboardView.KeyDef(s));
        }
        // ্য (Jophola) with long-press conjunct forms: ্র, র্, ্ব
        row.add(new BlackBerryKeyboardView.KeyDef(YA_PHALA, "",
                Collections.unmodifiableList(Arrays.asList(RA_PHALA, REPH, BA_PHALA))));
        // ঋ <-> ৃ depending on whether a consonant immediately precedes the cursor
        String riMain = afterConsonant ? RI_MATRA : RI;
        String riAlt = afterConsonant ? RI : RI_MATRA;
        row.add(new BlackBerryKeyboardView.KeyDef(riMain, "",
                Collections.singletonList(riAlt)));
        // ্ (Hasanta/Virama) with long-press diacritics & currency symbol: ং, ঃ, ঁ, ৳
        row.add(new BlackBerryKeyboardView.KeyDef(HASANTA, "",
                Collections.unmodifiableList(Arrays.asList(ANUSVARA, VISARGA, CHANDRABINDU, TAKA))));
        row.add(new BlackBerryKeyboardView.KeyDef("⌫", "",
                Collections.<String>emptyList(), BlackBerryKeyboardView.KeyType.BACKSPACE, 1.15f));
        return Collections.unmodifiableList(row);
    }
}
