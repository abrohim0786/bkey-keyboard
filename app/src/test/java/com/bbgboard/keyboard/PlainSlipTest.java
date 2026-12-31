package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** A letter pressed twice or two letters swapped is fixed in the careful languages; real words never are. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PlainSlipTest {

    private static PredictionEngine engine(String lang) {
        KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        prefs.setEnabledLanguages(Arrays.asList(lang));
        PredictionEngine e = new PredictionEngine(RuntimeEnvironment.getApplication(), prefs);
        if (!lang.equals("ar")) e.setActiveLatinLanguage(lang);
        return e;
    }

    @Test
    public void doubledAndSwappedLettersAreFixed() {
        String[][] slips = {
                {"de", "nciht", "nicht"}, {"de", "unnd", "und"}, {"it", "moolto", "molto"},
                {"pl", "wszytsko", "wszystko"}, {"id", "terkahir", "terakhir"}, {"nl", "neit", "niet"},
                {"pt", "muuito", "muito"}, {"tr", "yalnış", "yanlış"}, {"sv", "männsikor", "människor"},
                {"ru", "монго", "много"}, {"uk", "данних", "даних"}, {"cs", "jeslti", "jestli"},
                {"fa", "تالش", null}, {"fa", "وزرات", "وزارت"}, {"ur", "ااور", "اور"},
                {"hi", "हैैं", "हैं"}, {"bn", "মানুুষ", "মানুষ"}, {"el", "ευατό", "εαυτό"},
                {"hu", "holnpa", "holnap"}, {"hu", "ottthon", "otthon"},
        };
        for (String[] s : slips) assertEquals(s[0] + " " + s[1], s[2], engine(s[0]).findAutoCorrection(s[1], false, false));
    }

    @Test
    public void realWordsNamesAndEnglishWordsStay() {
        String[][] words = {
                {"id", "seusai masukkan umrah boss"}, {"ms", "mencair seok boss"}, {"sw", "kuuangalia kuupima salaam"},
                {"fil", "uusap iiba team damit boss"}, {"fa", "خودمم کوتاهه پیشش اشتباهه"}, {"vi", "hoaa"},
                {"hi_latn", "naaam"}, {"nl", "latten edel better"}, {"bn", "ব্যাংকক"}, {"hi", "मसाज"}, {"ur", "دافع"},
                {"pt", "sito fiat"}, {"tr", "başak şükrü"}, {"de", "mall loos"},
                {"hu", "szál hall vannak megy meggy varr mar meg"},
        };
        for (String[] w : words) {
            PredictionEngine e = engine(w[0]);
            for (String one : w[1].split(" ")) assertNull(w[0] + " " + one, e.findAutoCorrection(one, false, false));
        }
    }

    @Test
    public void capitalCitiesAreSuggested() {
        String[][] cities = {
                {"ar", "الريا", "الرياض"}, {"ar", "أبوظ", "أبوظبي"}, {"id", "jakar", "Jakarta"}, {"pt", "lisb", "Lisboa"},
                {"pt", "luand", "Luanda"}, {"pt_br", "brasíl", "Brasília"}, {"ru", "москв", "Москва"}, {"ru", "минс", "Минск"},
                {"pl", "warsza", "Warszawa"}, {"ro", "chiși", "Chișinău"}, {"sv", "helsing", "Helsingfors"}, {"sw", "dodo", "Dodoma"},
                {"sw", "nairo", "Nairobi"}, {"el", "λευκωσ", "Λευκωσία"}, {"el", "αθήν", "Αθήνα"}, {"tr", "ankar", "Ankara"},
                {"cs", "prah", "Praha"}, {"fil", "Mayni", "Maynila"}, {"hi_latn", "delh", "delhi"}, {"fr", "bruxe", "Bruxelles"}, {"ca", "barcel", "Barcelona"},
                {"hu", "budap", "Budapest"}, {"hu", "magyaro", "Magyarország"},
        };
        for (String[] c : cities) {
            List<String> bar = engine(c[0]).getThreeSuggestions(c[1], "", "", c[0].equals("ar"));
            assertTrue(c[0] + " " + c[1] + " " + bar, bar.stream().anyMatch(w -> w != null && w.equalsIgnoreCase(c[2])));
        }
    }

    @Test
    public void addedWordsAreSuggested() {
        String[][] words = {
                {"fa", "داغو", "داغون"}, {"fa", "نمی‌دون", "نمی‌دونم"}, {"uk", "протистоя", "протистояння"},
                {"el", "δημοψήφι", "δημοψήφισμα"}, {"fil", "hangga'", "hangga't"}, {"fil", "uusapa", "uusapan"},
        };
        for (String[] w : words) {
            List<String> bar = engine(w[0]).getThreeSuggestions(w[1], "", "", false);
            assertTrue(w[0] + " " + w[1] + " " + bar, bar.contains(w[2]));
        }
    }

    @Test
    public void aWordTheUserWritesWithACapitalTakesOneSlot() {
        PredictionEngine e = engine("en");
        for (int i = 0; i < 5; i++) e.learnWordAndTransition("Keyboard", "say", "", false, false, true);
        List<String> bar = e.getThreeSuggestions("keyboar", "", "", false);
        assertTrue(bar.toString(), bar.contains("Keyboard") && bar.contains("keyboards") && !bar.contains("keyboard"));
        assertEquals("Keyboard", e.preferredCase("keyboard"));
    }
}
