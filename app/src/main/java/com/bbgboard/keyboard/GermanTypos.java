package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain German misspellings (never right on their own), each with its standard spelling.
 * Every pair was checked twice. First with Hunspell: the misspelling is rejected by the
 * LibreOffice de_DE, de_AT and de_CH dictionaries (so Austrian and Swiss spellings such as
 * "ausser" are never changed) and by en_US, and is not a word in any of the keyboard's
 * dictionaries; the correction is accepted by de_DE and is in dict_de.txt. Then again with a
 * second spell-checker engine (spylls) on the same dictionaries, and the misspelling must really
 * occur in German text (wordfreq). Colloquial forms people write on purpose are left out.
 */
final class GermanTypos {
    private GermanTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "standart", "Standard", "seperat", "separat", "wiederstand", "Widerstand",
            "wiederspruch", "Widerspruch", "nähmlich", "nämlich", "rhytmus", "Rhythmus",
            "rythmus", "Rhythmus", "vieleicht", "vielleicht", "vielleich", "vielleicht",
            "garnicht", "gar nicht", "garkein", "gar kein", "garkeine", "gar keine", "entgültig", "endgültig",
            "entgültige", "endgültige", "addresse", "Adresse", "agressiv", "aggressiv",
            "athmosphäre", "Atmosphäre", "reperatur", "Reparatur", "maschiene", "Maschine",
            "interressant", "interessant", "intressant", "interessant", "interresse", "Interesse",
            "zuende", "zu Ende", "gallerie", "Galerie", "detailiert", "detailliert", "ingeneur", "Ingenieur",
            "komission", "Kommission", "bischen", "bisschen", "bißchen", "bisschen", "daß", "dass",
            "muß", "muss", "mußt", "musst", "läßt", "lässt", "wußte", "wusste", "wußtest", "wusstest",
            "schluß", "Schluss", "kuß", "Kuss", "fluß", "Fluss", "haß", "Hass",
            "mißverständnis", "Missverständnis", "vorraus", "voraus", "vorraussetzung", "Voraussetzung",
            "vorraussichtlich", "voraussichtlich", "terasse", "Terrasse", "tolleranz", "Toleranz",
            "atrappe", "Attrappe", "lizens", "Lizenz", "paralell", "parallel", "konkurenz", "Konkurrenz",
            "ergebniss", "Ergebnis", "erlebniss", "Erlebnis", "geheimniss", "Geheimnis",
            "zeugniss", "Zeugnis", "kenntniss", "Kenntnis", "gefängniss", "Gefängnis",
            "vorallem", "vor allem", "bescheit", "Bescheid", "weinachten", "Weihnachten", "fahrad", "Fahrrad",
            "geburstag", "Geburtstag", "ziehmlich", "ziemlich", "warscheinlich", "wahrscheinlich",
            "tschüß", "tschüss", "orginal", "original", "kaffe", "Kaffee", "mayonaise", "Mayonnaise",
            "psychater", "Psychiater", "pupertät", "Pubertät", "diskusion", "Diskussion", "dannach", "danach",
            "nirgens", "nirgends", "komunikation", "Kommunikation", "eigendlich", "eigentlich",
            "entlich", "endlich", "gröhlen", "grölen", "rückgrad", "Rückgrat", "ausversehen", "aus Versehen",
            "zumindestens", "zumindest", "vorrausgesetzt", "vorausgesetzt", "wohlmöglich", "womöglich"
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
