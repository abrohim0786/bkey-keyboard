package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain Turkish misspellings (never right on their own), each with its standard spelling
 * (TDK): herkez → herkes, yanlız → yalnız, malesef → maalesef, orjinal → orijinal... Every pair
 * was checked twice. First automatically: the misspelling is rejected by the Turkish Hunspell
 * dictionary and is not a word in any of the keyboard's dictionaries; the correction is accepted
 * by Hunspell and is in dict_tr.txt. Then by reading each pair again: accepted variants and
 * spellings people write on purpose (ilerde, meyva, laboratuar, sarmısak) were left out.
 * A word typed without ç ğ ı ö ş ü ("simdi") is not listed: those only show as suggestions.
 */
final class TurkishTypos {
    private TurkishTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "herkez", "herkes", "herkeze", "herkese", "herkezin", "herkesin",
            "yanlız", "yalnız", "yanlızlık", "yalnızlık", "yalnış", "yanlış",
            "yalnışlık", "yanlışlık", "yalnişlik", "yanlışlık", "malesef", "maalesef",
            "orjinal", "orijinal", "traş", "tıraş", "klavuz", "kılavuz",
            "şarz", "şarj", "antreman", "antrenman", "entellektüel", "entelektüel",
            "süpriz", "sürpriz", "deyil", "değil", "rezarvasyon", "rezervasyon",
            "ünvan", "unvan", "sandoviç", "sandviç", "mütiş", "müthiş",
            "fotokobi", "fotokopi", "telivizyon", "televizyon", "proğram", "program",
            "şöför", "şoför", "cimnastik", "jimnastik", "dinazor", "dinozor"
        };
        for (int i = 0; i + 1 < p.length; i += 2) MAP.put(p[i], p[i + 1]);
    }

    /** The standard spelling for a certain misspelling, or null. */
    static String get(String word) {
        return MAP.get(word);
    }

    static Map<String, String> all() {
        return MAP;
    }
}
