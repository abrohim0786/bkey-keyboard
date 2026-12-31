package com.bbgboard.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

public class PredictionEngine {

    private final SharedPreferences prefs;
    private final KeyboardPreferences keyboardPrefs;
    private final Map<String, Integer> learnedWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> learnedBigrams = new HashMap<>();

    private final Map<String, Map<String, Integer>> learnedTrigrams = new HashMap<>();
    /** The day each pair above typed only once was typed (see forgetOldOneOffPairs). */
    private final Map<String, Map<String, Integer>> learnedBigramDay = new HashMap<>();
    private final Map<String, Map<String, Integer>> learnedTrigramDay = new HashMap<>();

    private final Map<String, Integer> baseArWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseArBigrams = new HashMap<>();
    private final Map<String, Integer> baseEnWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseEnBigrams = new HashMap<>();
    // English (India): merges dict_en.txt foundation with dict_en_in.txt Indian English + Hinglish + Benglish + Pan-India Roman.
    private final Map<String, Integer> baseEnInWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseEnInBigrams = new HashMap<>();
    private final Map<String, Integer> baseEsWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseEsBigrams = new HashMap<>();
    private final Map<String, Integer> baseFrWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseFrBigrams = new HashMap<>();
    private final Map<String, Integer> baseHiWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseHiBigrams = new HashMap<>();
    private final Map<String, Integer> baseBnWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseBnBigrams = new HashMap<>();

    private final java.util.TreeMap<String, List<String>> baseArByFold = new java.util.TreeMap<>();
    private final java.util.TreeMap<String, List<String>> baseEnByFold = new java.util.TreeMap<>();
    private final java.util.TreeMap<String, List<String>> baseEnInByFold = new java.util.TreeMap<>();
    // English words with an apostrophe, keyed on the word without it ("dont" -> "don't"), so the
    // bar can offer the right form of a contraction typed without its apostrophe.
    private final Map<String, List<String>> baseEnByNoApostrophe = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseEsByFold = new java.util.TreeMap<>();
    private final java.util.TreeMap<String, List<String>> baseFrByFold = new java.util.TreeMap<>();
    private final java.util.TreeMap<String, List<String>> baseHiByFold = new java.util.TreeMap<>();
    private final java.util.TreeMap<String, List<String>> baseBnByFold = new java.util.TreeMap<>();
    private final Map<String, Integer> baseUrWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseUrBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseUrByFold = new java.util.TreeMap<>();
    private final Map<String, Integer> baseIdWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseIdBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseIdByFold = new java.util.TreeMap<>();
    // Portuguese: Portugal and Brazil are two languages, each with its own word list.
    private final Map<String, Integer> basePtWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> basePtBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> basePtByFold = new java.util.TreeMap<>();
    private final Map<String, Integer> basePtBrWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> basePtBrBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> basePtBrByFold = new java.util.TreeMap<>();
    private final Map<String, Integer> baseRuWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseRuBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseRuByFold = new java.util.TreeMap<>();
    // German: nouns are stored with their capital (Haus), other words in lower case.
    private final Map<String, Integer> baseDeWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseDeBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseDeByFold = new java.util.TreeMap<>();
    // Persian: Arabic script like Arabic and Urdu, kept apart from both by its own word list,
    // learned-word tag and certain-typo list. Words keep their half-space (می‌خواهم); fold() drops
    // it, so a word typed without it still finds the dictionary form.
    private final Map<String, Integer> baseFaWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseFaBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseFaByFold = new java.util.TreeMap<>();
    // Turkish: Latin letters with ç ğ ı ö ş ü, kept apart from every other language by its own
    // word list, learned-word tag and certain-typo list. Place names keep their capital (İstanbul).
    private final Map<String, Integer> baseTrWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseTrBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseTrByFold = new java.util.TreeMap<>();
    // Filipino: Latin letters (and ñ), kept apart from English by its own word list, tag and
    // known-word set. Many Filipinos mix in English, so its words are never silently replaced.
    private final Map<String, Integer> baseFilWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseFilBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseFilByFold = new java.util.TreeMap<>();
    // Italian: Latin letters with à è é ì ò ù, kept apart from every other language by its own
    // word list, learned-word tag and certain-typo list.
    private final Map<String, Integer> baseItWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseItBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseItByFold = new java.util.TreeMap<>();
    // Malay: plain Latin letters, kept apart from Indonesian and every other language by its own
    // word list and learned-word tag.
    private final Map<String, Integer> baseMsWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseMsBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseMsByFold = new java.util.TreeMap<>();
    // Polish: Latin letters with ą ć ę ł ń ó ś ź ż, kept apart from every other language by its own
    // word list, learned-word tag and certain-typo list.
    private final Map<String, Integer> basePlWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> basePlBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> basePlByFold = new java.util.TreeMap<>();
    // Dutch: Latin letters with é è ë ï ü, kept apart from every other language by its own word
    // list, learned-word tag and certain-typo list.
    private final Map<String, Integer> baseNlWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseNlBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseNlByFold = new java.util.TreeMap<>();
    // Romanian: Latin letters with ă â î ș ț, kept apart from every other language by its own
    // word list, learned-word tag and certain-typo list.
    private final Map<String, Integer> baseRoWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseRoBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseRoByFold = new java.util.TreeMap<>();
    // Czech: Latin letters with á č ď é ě í ň ó ř š ť ú ů ý ž, kept apart from every other
    // language by its own word list, learned-word tag and certain-typo list.
    private final Map<String, Integer> baseCsWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseCsBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseCsByFold = new java.util.TreeMap<>();
    // Catalan: Latin letters with à è é í ï ò ó ú ü ç and the l·l middle dot, kept apart from
    // Spanish and every other language by its own word list, learned-word tag and certain-typo list.
    private final Map<String, Integer> baseCaWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseCaBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseCaByFold = new java.util.TreeMap<>();
    // Swedish: Latin letters with å ä ö (and é), kept apart from every other language by its own
    // word list, learned-word tag and certain-typo list.
    private final Map<String, Integer> baseSvWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseSvBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseSvByFold = new java.util.TreeMap<>();
    // Hungarian: Latin letters with á é í ó ö ő ú ü ű, kept apart from every other language by its
    // own word list, learned-word tag and certain-typo list.
    private final Map<String, Integer> baseHuWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseHuBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseHuByFold = new java.util.TreeMap<>();
    // Swahili: plain Latin letters, kept apart from every other language by its own word list,
    // learned-word tag and certain-typo list.
    private final Map<String, Integer> baseSwWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseSwBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseSwByFold = new java.util.TreeMap<>();
    // Hinglish (Hindi in Latin letters): kept apart from English and Hindi by its own word list,
    // pairs and tag.
    private final Map<String, Integer> baseHiLatnWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseHiLatnBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseHiLatnByFold = new java.util.TreeMap<>();
    // Ukrainian: Cyrillic with і ї є ґ and the apostrophe (п'ять), kept apart from Russian and every
    // other language by its own word list, learned-word tag and certain-typo list.
    private final Map<String, Integer> baseUkWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseUkBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseUkByFold = new java.util.TreeMap<>();
    // Greek: its own alphabet with the tonos (ά έ ή ί ό ύ ώ), kept apart from every other language by
    // its own word list, learned-word tag and certain-typo list.
    private final Map<String, Integer> baseElWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseElBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseElByFold = new java.util.TreeMap<>();
    // Greek words keyed by their form without the tonos (and σ for a final ς), so "καλημερα" finds "καλημέρα".
    private final java.util.TreeMap<String, List<String>> baseElByBare = new java.util.TreeMap<>();
    // Vietnamese: a word is often two or more syllables written apart ("cảm ơn"). The list holds
    // both; the single syllables are the words here and the longer ones feed the next-word pairs.
    private final Map<String, Integer> baseViWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> baseViBigrams = new HashMap<>();
    private final java.util.TreeMap<String, List<String>> baseViByFold = new java.util.TreeMap<>();
    // Syllables keyed without any mark ("tieng") and without the tone only ("tiêng"), to find
    // "tiếng" before its marks or its tone are typed.
    private final java.util.TreeMap<String, List<String>> baseViByBare = new java.util.TreeMap<>();
    private final java.util.TreeMap<String, List<String>> baseViByToneless = new java.util.TreeMap<>();
    private final java.util.TreeMap<String, List<String>> learnedByFold = new java.util.TreeMap<>();
    // Spanish and French only: accented dictionary words keyed by their form without accents
    // (ñ is kept as its own letter), so "despues" or "garcon" can find "después" / "garçon".
    private final java.util.TreeMap<String, List<String>> baseEsByBare = new java.util.TreeMap<>();
    private final java.util.TreeMap<String, List<String>> baseFrByBare = new java.util.TreeMap<>();
    // German: umlaut words keyed by their form without umlauts, so typing "fur" also offers "für"
    // as a suggestion (German is never silently auto-corrected this way).
    private final java.util.TreeMap<String, List<String>> baseDeByBare = new java.util.TreeMap<>();
    // Turkish: words keyed by their form without ç ğ ı ö ş ü, so typing "simdi" also offers
    // "şimdi" as a suggestion (never put in silently: "su" and "şu" are both words).
    private final java.util.TreeMap<String, List<String>> baseTrByBare = new java.util.TreeMap<>();
    // Italian: accented words keyed by their form without accents, so typing "citta" also offers
    // "città" as a suggestion (never put in silently: "e" and "è" are both words).
    private final java.util.TreeMap<String, List<String>> baseItByBare = new java.util.TreeMap<>();
    // Polish: words keyed by their form without ą ć ę ł ń ó ś ź ż, so typing "zolty" also offers
    // "żółty" as a suggestion (never put in silently: "laska" and "łaska" are both words).
    private final java.util.TreeMap<String, List<String>> basePlByBare = new java.util.TreeMap<>();
    // Dutch: accented words keyed by their form without accents, so typing "ideeen" also offers
    // "ideeën" as a suggestion (never put in silently: "een" and "één" are both words).
    private final java.util.TreeMap<String, List<String>> baseNlByBare = new java.util.TreeMap<>();
    // Romanian: words keyed by their form without ă â î ș ț, so typing "stiu" also offers "știu"
    // as a suggestion. Only the checked list in RomanianTypos is ever put in silently.
    private final java.util.TreeMap<String, List<String>> baseRoByBare = new java.util.TreeMap<>();
    // Czech: words keyed by their form without háček and čárka, so typing "dekuji" also offers
    // "děkuji" as a suggestion. Only the checked list in CzechTypos is ever put in silently.
    private final java.util.TreeMap<String, List<String>> baseCsByBare = new java.util.TreeMap<>();
    // Catalan: words keyed by their form without accents and middle dot, so typing "tambe" also
    // offers "també" and "collegi" offers "col·legi" as suggestions. Only the checked list in
    // CatalanTypos is ever put in silently.
    private final java.util.TreeMap<String, List<String>> baseCaByBare = new java.util.TreeMap<>();
    // Swedish: words keyed by their form without å ä ö é, so typing "varfor" also offers "varför"
    // as a suggestion. Only the checked list in SwedishTypos is ever put in silently.
    private final java.util.TreeMap<String, List<String>> baseSvByBare = new java.util.TreeMap<>();
    // Hungarian: words keyed by their form without marks, so typing "koszonom" also offers
    // "köszönöm" as a suggestion. Only the checked list in HungarianTypos is ever put in silently.
    private final java.util.TreeMap<String, List<String>> baseHuByBare = new java.util.TreeMap<>();

    // Which Latin-script language is active right now (everything above is keyed on isArabic
    // vs not-Arabic; this picks which non-Arabic dataset "not Arabic" actually means).
    private volatile boolean latinIsSpanish = false;
    // Hindi (Devanagari) is not Latin and not Arabic: it rides the same "not Arabic" branch as
    // English/Spanish, with its own dictionary, learned-word tag, typo map and default words.
    private volatile boolean latinIsHindi = false;
    private volatile boolean latinIsFrench = false;
    // Urdu is written in Arabic script but is its own language: it rides the "not Arabic" branch
    // with its own dictionary and learned-word tag, like Hindi, so Arabic and Urdu words never mix.
    private volatile boolean latinIsUrdu = false;
    // Indonesian: Latin letters like English, kept apart by its own dictionary and learned-word tag.
    private volatile boolean latinIsIndonesian = false;
    // Portuguese (Portugal) and Portuguese (Brazil): Latin letters, each kept apart from every
    // other language (and from each other) by its own word list and learned-word tag.
    private volatile boolean latinIsPortugal = false;
    private volatile boolean latinIsBrazil = false;
    // Bangla (Bengali script) rides the same "not Arabic" branch as Hindi, with its own
    // dictionary, learned-word tag and default words. Its own script keeps it apart from Latin.
    private volatile boolean latinIsBangla = false;
    // Russian (Cyrillic) rides the same branch, with its own dictionary, learned-word tag and
    // certain-typo list. Its own script keeps its words apart from every other language.
    private volatile boolean latinIsRussian = false;
    // German: Latin letters, kept apart from every other language by its own word list,
    // learned-word tag and certain-typo list.
    private volatile boolean latinIsGerman = false;
    // Persian rides the same "not Arabic" branch as Urdu, with its own dictionary and tag.
    private volatile boolean latinIsFarsi = false;
    // Turkish: Latin letters, with its own word list, tag, certain-typo list and i/ı casing.
    private volatile boolean latinIsTurkish = false;
    // Filipino: Latin letters, with its own word list and tag; no silent corrections.
    private volatile boolean latinIsFilipino = false;
    // Italian: Latin letters, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsItalian = false;
    // Malay: Latin letters, with its own word list and tag.
    private volatile boolean latinIsMalay = false;
    // Polish: Latin letters, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsPolish = false;
    // Dutch: Latin letters, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsDutch = false;
    // Romanian: Latin letters, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsRomanian = false;
    // Czech: Latin letters, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsCzech = false;
    // Catalan: Latin letters, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsCatalan = false;
    // Swedish: Latin letters, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsSwedish = false;
    // Hungarian: Latin letters, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsHungarian = false;
    // Swahili: Latin letters, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsSwahili = false;
    // Ukrainian (Cyrillic), with its own word list, tag and certain-typo list.
    private volatile boolean latinIsUkrainian = false;
    // English (India): English foundation + multi-Indian-language Roman auto-detection.
    private volatile boolean latinIsEnIn = false;
    // Greek, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsGreek = false;
    // Vietnamese, with its own word list, tag and certain-typo list.
    private volatile boolean latinIsVietnamese = false;
    // Hinglish: spellings vary on purpose, so it is corrected only for a plain key slip.
    private volatile boolean latinIsHinglish = false;

    public void setActiveLatinLanguage(String languageCode) {
        activeLangCode = languageCode;
        // A language that was not loaded at start (turned on later) loads in the background now.
        if (ready && languageCode != null && !loadedLangs.contains(languageCode)) {
            final String lang = languageCode;
            Thread t = new Thread(() -> loadLanguage(lang), "bkey-dict-load");
            t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            t.start();
        }
        latinIsFrench = KeyboardPreferences.LANG_FR.equals(languageCode);
        latinIsSpanish = KeyboardPreferences.LANG_ES.equals(languageCode);
        latinIsHindi = KeyboardPreferences.LANG_HI.equals(languageCode);
        latinIsUrdu = KeyboardPreferences.LANG_UR.equals(languageCode);
        latinIsIndonesian = KeyboardPreferences.LANG_ID.equals(languageCode);
        latinIsPortugal = KeyboardPreferences.LANG_PT.equals(languageCode);
        latinIsBrazil = KeyboardPreferences.LANG_PT_BR.equals(languageCode);
        latinIsBangla = KeyboardPreferences.LANG_BN.equals(languageCode);
        latinIsRussian = KeyboardPreferences.LANG_RU.equals(languageCode);
        latinIsGerman = KeyboardPreferences.LANG_DE.equals(languageCode);
        latinIsFarsi = KeyboardPreferences.LANG_FA.equals(languageCode);
        latinIsTurkish = KeyboardPreferences.LANG_TR.equals(languageCode);
        latinIsFilipino = KeyboardPreferences.LANG_FIL.equals(languageCode);
        latinIsItalian = KeyboardPreferences.LANG_IT.equals(languageCode);
        latinIsMalay = KeyboardPreferences.LANG_MS.equals(languageCode);
        latinIsPolish = KeyboardPreferences.LANG_PL.equals(languageCode);
        latinIsDutch = KeyboardPreferences.LANG_NL.equals(languageCode);
        latinIsRomanian = KeyboardPreferences.LANG_RO.equals(languageCode);
        latinIsCzech = KeyboardPreferences.LANG_CS.equals(languageCode);
        latinIsCatalan = KeyboardPreferences.LANG_CA.equals(languageCode);
        latinIsSwedish = KeyboardPreferences.LANG_SV.equals(languageCode);
        latinIsHungarian = KeyboardPreferences.LANG_HU.equals(languageCode);
        latinIsSwahili = KeyboardPreferences.LANG_SW.equals(languageCode);
        latinIsUkrainian = KeyboardPreferences.LANG_UK.equals(languageCode);
        latinIsEnIn = KeyboardPreferences.LANG_EN_IN.equals(languageCode);
        latinIsGreek = KeyboardPreferences.LANG_EL.equals(languageCode);
        latinIsVietnamese = KeyboardPreferences.LANG_VI.equals(languageCode);
        latinIsHinglish = KeyboardPreferences.LANG_HI_LATN.equals(languageCode);
    }

    /** The language code of the active non-Arabic language (en / en_in / es / hi). */
    private String activeLatinTag() {
        return latinIsHindi ? KeyboardPreferences.LANG_HI
                : latinIsBangla ? KeyboardPreferences.LANG_BN
                : latinIsRussian ? KeyboardPreferences.LANG_RU
                : latinIsGerman ? KeyboardPreferences.LANG_DE
                : latinIsFarsi ? KeyboardPreferences.LANG_FA
                : latinIsTurkish ? KeyboardPreferences.LANG_TR
                : latinIsFilipino ? KeyboardPreferences.LANG_FIL
                : latinIsItalian ? KeyboardPreferences.LANG_IT
                : latinIsMalay ? KeyboardPreferences.LANG_MS
                : latinIsPolish ? KeyboardPreferences.LANG_PL
                : latinIsDutch ? KeyboardPreferences.LANG_NL
                : latinIsRomanian ? KeyboardPreferences.LANG_RO
                : latinIsCzech ? KeyboardPreferences.LANG_CS
                : latinIsCatalan ? KeyboardPreferences.LANG_CA
                : latinIsSwedish ? KeyboardPreferences.LANG_SV
                : latinIsHungarian ? KeyboardPreferences.LANG_HU
                : latinIsSwahili ? KeyboardPreferences.LANG_SW
                : latinIsUkrainian ? KeyboardPreferences.LANG_UK
                : latinIsGreek ? KeyboardPreferences.LANG_EL
                : latinIsVietnamese ? KeyboardPreferences.LANG_VI
                : latinIsHinglish ? KeyboardPreferences.LANG_HI_LATN
                : latinIsUrdu ? KeyboardPreferences.LANG_UR
                : latinIsFrench ? KeyboardPreferences.LANG_FR
                : latinIsIndonesian ? KeyboardPreferences.LANG_ID
                : latinIsPortugal ? KeyboardPreferences.LANG_PT
                : latinIsBrazil ? KeyboardPreferences.LANG_PT_BR
                : latinIsEnIn ? KeyboardPreferences.LANG_EN_IN
                : (latinIsSpanish ? KeyboardPreferences.LANG_ES : KeyboardPreferences.LANG_EN);
    }

    private Map<String, Integer> currentLatinWords() { return latinIsHindi ? baseHiWords : latinIsBangla ? baseBnWords : latinIsRussian ? baseRuWords : latinIsGerman ? baseDeWords : latinIsFarsi ? baseFaWords : latinIsTurkish ? baseTrWords : latinIsFilipino ? baseFilWords : latinIsItalian ? baseItWords : latinIsMalay ? baseMsWords : latinIsPolish ? basePlWords : latinIsDutch ? baseNlWords : latinIsRomanian ? baseRoWords : latinIsCzech ? baseCsWords : latinIsCatalan ? baseCaWords : latinIsSwedish ? baseSvWords : latinIsHungarian ? baseHuWords : latinIsSwahili ? baseSwWords : latinIsUkrainian ? baseUkWords : latinIsGreek ? baseElWords : latinIsVietnamese ? baseViWords : latinIsHinglish ? baseHiLatnWords : latinIsUrdu ? baseUrWords : latinIsFrench ? baseFrWords : latinIsIndonesian ? baseIdWords : latinIsPortugal ? basePtWords : latinIsBrazil ? basePtBrWords : latinIsEnIn ? baseEnInWords : (latinIsSpanish ? baseEsWords : baseEnWords); }
    private Map<String, Map<String, Integer>> currentLatinBigrams() { return latinIsHindi ? baseHiBigrams : latinIsBangla ? baseBnBigrams : latinIsRussian ? baseRuBigrams : latinIsGerman ? baseDeBigrams : latinIsFarsi ? baseFaBigrams : latinIsTurkish ? baseTrBigrams : latinIsFilipino ? baseFilBigrams : latinIsItalian ? baseItBigrams : latinIsMalay ? baseMsBigrams : latinIsPolish ? basePlBigrams : latinIsDutch ? baseNlBigrams : latinIsRomanian ? baseRoBigrams : latinIsCzech ? baseCsBigrams : latinIsCatalan ? baseCaBigrams : latinIsSwedish ? baseSvBigrams : latinIsHungarian ? baseHuBigrams : latinIsSwahili ? baseSwBigrams : latinIsUkrainian ? baseUkBigrams : latinIsGreek ? baseElBigrams : latinIsVietnamese ? baseViBigrams : latinIsHinglish ? baseHiLatnBigrams : latinIsUrdu ? baseUrBigrams : latinIsFrench ? baseFrBigrams : latinIsIndonesian ? baseIdBigrams : latinIsPortugal ? basePtBigrams : latinIsBrazil ? basePtBrBigrams : latinIsEnIn ? baseEnInBigrams : (latinIsSpanish ? baseEsBigrams : baseEnBigrams); }
    private java.util.TreeMap<String, List<String>> currentLatinByFold() { return latinIsHindi ? baseHiByFold : latinIsBangla ? baseBnByFold : latinIsRussian ? baseRuByFold : latinIsGerman ? baseDeByFold : latinIsFarsi ? baseFaByFold : latinIsTurkish ? baseTrByFold : latinIsFilipino ? baseFilByFold : latinIsItalian ? baseItByFold : latinIsMalay ? baseMsByFold : latinIsPolish ? basePlByFold : latinIsDutch ? baseNlByFold : latinIsRomanian ? baseRoByFold : latinIsCzech ? baseCsByFold : latinIsCatalan ? baseCaByFold : latinIsSwedish ? baseSvByFold : latinIsHungarian ? baseHuByFold : latinIsSwahili ? baseSwByFold : latinIsUkrainian ? baseUkByFold : latinIsGreek ? baseElByFold : latinIsVietnamese ? baseViByFold : latinIsHinglish ? baseHiLatnByFold : latinIsUrdu ? baseUrByFold : latinIsFrench ? baseFrByFold : latinIsIndonesian ? baseIdByFold : latinIsPortugal ? basePtByFold : latinIsBrazil ? basePtBrByFold : latinIsEnIn ? baseEnInByFold : (latinIsSpanish ? baseEsByFold : baseEnByFold); }

    /**
     * Returns a lightweight merged dictionary snapshot (base + personal learned words) for the
     * currently active Latin language so {@link BkeyGlideDecoder} can decode offline in &lt;15ms.
     */
    public synchronized Map<String, Integer> snapshotLatinWordWeights() {
        Map<String, Integer> base = currentLatinWords();
        if (base == null || base.isEmpty()) base = baseEnWords;
        Map<String, Integer> merged = new HashMap<>(base.size() + 64);
        merged.putAll(base);
        if (!personalOff()) {
            for (Map.Entry<String, Integer> e : learnedWords.entrySet()) {
                String w = e.getKey();
                if (w != null && isTrustedWord(w) && learnedAllowed(w, false)) {
                    Integer val = e.getValue();
                    int boost = (val != null ? val : 1) * 40 + 200;
                    Integer existing = merged.get(w);
                    if (existing == null || boost > existing) {
                        merged.put(w, boost);
                    }
                }
            }
        }
        return merged;
    }

    // learnedWords/learnedBigrams/learnedByFold below are shared across every language --
    // that's fine between Arabic and Latin (different Unicode ranges keep them apart
    // naturally), but English and Spanish share the same letters, so a word learned under
    // one would otherwise show up as a suggestion under the other. This tags each learned
    // Latin word with which one it was learned under, so suggestions can filter by it.
    // Untagged (anything learned before Spanish existed, or not yet re-typed since) defaults
    // to English -- the only Latin language that could have written it.
    private final Map<String, String> learnedWordLatinTag = new HashMap<>();
    // How each saved word's first letter is typed mid-sentence: {lower, upper} (see LearnedCase).
    private final Map<String, int[]> learnedWordCase = new HashMap<>();
    /** The day (since 1970) each learned word was last typed, so old one-off words fade away. */
    private final Map<String, Integer> learnedWordDay = new HashMap<>();
    /** As LatinIME's user history: a word typed only once, or twice, and not again for this many days is forgotten. */
    private static final int FORGET_ONCE_AFTER_DAYS = 14;   // typed once: not suggested yet
    private static final int FORGET_TWICE_AFTER_DAYS = 30;

    private static int today() {
        return (int) (System.currentTimeMillis() / 86400000L);
    }

    // A word can be learned in more than one language (e.g. "hotel" in English and Spanish, or a
    // word shared by Arabic and Urdu), so the tag is a comma-separated list of language codes
    // ("es,fr"; "ur,ar"). No tag = learned before tags existed: Latin means English, Arabic
    // script means Arabic.
    private static boolean tagHas(String tag, String code) {
        return tag != null && ("," + tag + ",").contains("," + code + ",");
    }

    // Set during learnTrainingSentence(): a word that is already saved keeps its languages.
    private boolean keepKnownTags = false;

    private void tagLatinWord(String word, boolean isArabic, boolean wasKnown) {
        if (keepKnownTags && wasKnown) return;
        String code = isArabic ? KeyboardPreferences.LANG_AR : activeLatinTag();
        String existing = learnedWordLatinTag.get(word);
        if (existing == null) {
            int sc = scriptOf(word);
            // An untagged word typed in Arabic mode stays untagged (untagged Arabic script = Arabic).
            if (isArabic && sc != SC_LATIN) return;
            if (wasKnown) {
                // Already saved without a tag (learned before tags existed): Latin = English, Arabic script = Arabic.
                existing = sc == SC_LATIN ? KeyboardPreferences.LANG_EN
                        : sc == SC_ARABIC ? KeyboardPreferences.LANG_AR : "";
            } else {
                existing = "";
            }
        }
        if (!tagHas(existing, code)) existing = existing.isEmpty() ? code : existing + "," + code;
        learnedWordLatinTag.put(word, existing);
    }

    /** Learned Arabic-script word that may be offered in Arabic mode (hides Urdu-only words). */
    private boolean arabicTagOk(String word) {
        String tag = learnedWordLatinTag.get(word);
        return tag == null || tagHas(tag, KeyboardPreferences.LANG_AR);
    }

    /** Learned words that may be offered in the current mode: Arabic mode keeps out words learned
     *  while typing Urdu (same script, other language); the other modes go by latinWordAllowed. */
    // Writing system of a word, so learned words and word pairs from one language never show up
    // while another one is active (Arabic/Urdu script, Devanagari, Bengali, Latin).
    private static final int SC_NEUTRAL = 0, SC_LATIN = 1, SC_ARABIC = 2, SC_DEVA = 3, SC_BANGLA = 4, SC_CYRILLIC = 5, SC_GREEK = 6;

    private static int scriptOf(String w) {
        if (w == null) return SC_NEUTRAL;
        // A saved email address belongs to the user, not to a language.
        if (w.indexOf('@') > 0 && looksLikeEmail(w)) return SC_NEUTRAL;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            if ((c >= 0x0600 && c <= 0x06FF) || (c >= 0x0750 && c <= 0x077F)
                    || (c >= 0xFB50 && c <= 0xFDFF) || (c >= 0xFE70 && c <= 0xFEFF)) return SC_ARABIC;
            if (c >= 0x0900 && c <= 0x097F) return SC_DEVA;
            // Bengali must be tested before isLetter: otherwise it would fall into SC_LATIN.
            if (c >= 0x0980 && c <= 0x09FF) return SC_BANGLA;
            // Cyrillic too, so Russian and Latin-letter words never mix.
            if (c >= 0x0400 && c <= 0x04FF) return SC_CYRILLIC;
            // Greek as well, so Greek and Latin-letter words never mix.
            if ((c >= 0x0370 && c <= 0x03FF) || (c >= 0x1F00 && c <= 0x1FFF)) return SC_GREEK;
            if (Character.isLetter(c)) return SC_LATIN;
        }
        return SC_NEUTRAL;
    }

    private int expectedScript(boolean isArabic) {
        if (isArabic || latinIsUrdu || latinIsFarsi) return SC_ARABIC;
        if (latinIsHindi) return SC_DEVA;
        if (latinIsBangla) return SC_BANGLA;
        if (latinIsRussian || latinIsUkrainian) return SC_CYRILLIC;
        if (latinIsGreek) return SC_GREEK;
        return SC_LATIN;
    }

    private boolean scriptOk(String word, boolean isArabic) {
        int s = scriptOf(word);
        return s == SC_NEUTRAL || s == expectedScript(isArabic);
    }

    private boolean learnedAllowed(String word, boolean isArabic) {
        if (!scriptOk(word, isArabic)) return false;
        if (isArabic) return arabicTagOk(word);
        return latinWordAllowed(word);
    }

    private boolean latinWordAllowed(String word) {
        if (!scriptOk(word, false)) return false;
        if (looksLikeEmail(word)) return true;
        String tag = learnedWordLatinTag.get(word);
        String active = activeLatinTag();
        // Untagged words predate Spanish/Hindi/French and could only have been English.
        return tag == null ? KeyboardPreferences.LANG_EN.equals(active) : tagHas(tag, active);
    }

    // Only the languages the user has turned on keep their dictionary in memory.
    private final java.util.Set<String> loadedLangs = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private volatile String activeLangCode;

    // Words the user added to the phone's own dictionary (e.g. "Add to dictionary" in the spell
    // checker): never auto-corrected, and offered as completions in their language.
    private volatile List<String[]> phoneWords = Collections.emptyList();   // {word, folded, lang or ""}
    private volatile java.util.Set<String> phoneFolded = Collections.emptySet();

    /** entries: {word, locale} pairs from the phone's dictionary (locale may be null for all). */
    /**
     * The phone's personal dictionary, as {word, locale, shortcut} rows. As on LatinIME, a word
     * with a shortcut is offered when the shortcut is typed; as a plain word it follows the same
     * rule as learning, so a link or a number saved there isn't suggested for its first letters.
     */
    public void setPhoneDictionary(List<String[]> entries) {
        List<String[]> words = new ArrayList<>();
        java.util.Set<String> folded = new java.util.HashSet<>();
        Map<String, String> shortcuts = new HashMap<>();
        if (entries != null) {
            for (String[] e : entries) {
                if (e == null || e[0] == null) continue;
                String w = e[0].trim();
                String sc = e.length > 2 && e[2] != null ? e[2].trim() : "";
                if (!w.isEmpty() && !sc.isEmpty() && !shortcuts.containsKey(fold(sc))) shortcuts.put(fold(sc), w);
                if (w.isEmpty() || w.indexOf(' ') >= 0 || !isLearnable(w)) continue;
                String f = fold(w);
                String loc = e.length > 1 && e[1] != null ? e[1].toLowerCase(Locale.ROOT) : "";
                int cut = loc.indexOf('_');
                words.add(new String[]{w, f, cut > 0 ? loc.substring(0, cut) : loc});
                folded.add(f);
            }
        }
        synchronized (this) {
            phoneWords = words;
            phoneFolded = folded;
            phoneShortcuts = shortcuts;
            offeredByLanguage.clear();
        }
    }

    private volatile Map<String, String> phoneShortcuts = Collections.emptyMap();

    /** The phone's dictionary word saved under this shortcut, or null. */
    private String phoneShortcutTarget(String typed) {
        if (typed == null || typed.isEmpty() || phoneShortcuts.isEmpty() || personalOff()) return null;
        return phoneShortcuts.get(fold(typed));
    }

    private boolean isPhoneWord(String w) {
        return w != null && !phoneFolded.isEmpty() && phoneFolded.contains(fold(w));
    }
    private Context appContext;
    /**
     * The word indexes that count as known words in every language. The other languages count only
     * while they are active, so turning one on never stops another language's typo from being fixed
     * just because it is a word there.
     */
    private final List<java.util.TreeMap<String, List<String>>> knownAlways = Arrays.asList(
            baseArByFold, baseEnByFold, baseEsByFold, baseFrByFold, baseHiByFold, baseBnByFold, baseUrByFold, baseRuByFold);
    /** Every language's word index, each filled only once its language is on. */
    private final List<java.util.TreeMap<String, List<String>>> knownInAnyLanguage = Arrays.asList(
            baseArByFold, baseEnByFold, baseEsByFold, baseFrByFold, baseHiByFold, baseBnByFold, baseUrByFold, baseRuByFold,
            baseIdByFold, basePtByFold, basePtBrByFold, baseDeByFold, baseFaByFold, baseTrByFold, baseFilByFold,
            baseItByFold, baseMsByFold, basePlByFold, baseUkByFold, baseNlByFold, baseRoByFold, baseCsByFold,
            baseCaByFold, baseSvByFold, baseHuByFold, baseSwByFold, baseViByFold, baseHiLatnByFold, baseEnInByFold, baseElByFold);

    private static boolean inAny(List<java.util.TreeMap<String, List<String>>> indexes, String folded) {
        for (java.util.TreeMap<String, List<String>> index : indexes) {
            if (!index.isEmpty() && index.containsKey(folded)) return true;
        }
        return false;
    }

    private volatile boolean learningAllowed = true;
    private LearnedStore store;
    /** The store's revision that the learned words here match; a higher one means someone else saved. */
    private volatile int seenRevision = 0;
    // What changed since the last save (word before → next words): only these rows are written.
    private final java.util.Set<String> changedWords = new java.util.HashSet<>();
    private final java.util.Set<String> changedNext = new java.util.HashSet<>();
    private final java.util.Set<String> changedNextAfterTwo = new java.util.HashSet<>();
    private boolean changedAll = false;
    private int snapshotSeq = 0;
    private int savedSeq = 0;   // guarded by the store

    private volatile boolean ready = false;
    private volatile Runnable onReadyListener;

    private static final ExecutorService SAVE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-learned-save");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private static final int BASE_TOP_K = 14;
    private static final int VI_SAME_LETTERS_BONUS = 5;
    private static final Pattern EMAIL_EDGE_PUNCT = Pattern.compile("^[،.؟!؛:\\\",()।॥]+|[،.؟!؛:\\\",()।॥]+$");
    private static final Pattern ALL_PUNCT = Pattern.compile("[،.؟!؛:\\\",()।॥¿¡«»۔]");
    private final android.os.Handler saveHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean saveScheduled = false;
    private final Runnable saveRunnable = this::performScheduledSave;

    public PredictionEngine(Context context, KeyboardPreferences keyboardPrefs) {
        this(context, keyboardPrefs, false);
    }

    public PredictionEngine(Context context, KeyboardPreferences keyboardPrefs, boolean asyncInit) {
        this.prefs = context.getSharedPreferences(LearnedStore.OLD_PREFS, Context.MODE_PRIVATE);
        this.keyboardPrefs = keyboardPrefs;
        final Context appCtx = context.getApplicationContext();
        // The one-time retag of old words runs only in the keyboard's engine, which starts on a
        // background thread; the settings screen's engine starts on the main thread and skips it.
        Runnable init = () -> initialize(appCtx, asyncInit);
        if (asyncInit) {
            Thread t = new Thread(init, "bkey-engine-init");
            t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            t.start();
        } else {
            init.run();
        }
    }

    private void initialize(Context context, boolean runRetag) {
        initBaseDictionaries();
        appContext = context;
        for (String lang : keyboardPrefs.getEnabledLanguages()) loadLanguage(lang);
        String act = activeLangCode;
        if (act != null) loadLanguage(act);
        synchronized (this) {
            store = LearnedStore.of(context);
            loadLearned();
            cleanupOldLearnedDataOnce();
            if (runRetag) retagLegacyWordsOnce(context);
        }
        ready = true;
        Runnable l = onReadyListener;
        if (l != null) l.run();
    }

    /** Loads one language's bundled dictionary and fold index (once). The heavy work happens on a
     *  private copy and is swapped in under the engine lock, so suggestions never see half a list. */
    // Per language: a slip onto a neighbouring key in one of its 100 most common everyday words
    // (5+ letters), mapped to that word. Only for languages without "close word" correction.
    // Each slip was kept only if it is not a word in any of the keyboard's dictionaries or in the
    // language's Hunspell dictionary, is never seen as a word in wordfreq, and is not one letter
    // away from any other word of the language (assets/keytypos_xx.txt).
    private final java.util.concurrent.ConcurrentHashMap<String, Map<String, String>> keySlips =
            new java.util.concurrent.ConcurrentHashMap<>();

    private void loadKeySlips(String lang) {
        if (appContext == null || keySlips.containsKey(lang)) return;
        Map<String, String> m = new HashMap<>();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(
                appContext.getAssets().open("keytypos_" + lang + ".txt"), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab > 0) m.put(fold(line.substring(0, tab)), line.substring(tab + 1).trim());
            }
        } catch (java.io.IOException e) {
            // No list for this language.
        }
        keySlips.put(lang, m);
    }

    private void loadLanguage(String lang) {
        if (appContext == null || lang == null) return;
        String asset; Map<String, Integer> words; Map<String, Map<String, Integer>> pairs; java.util.TreeMap<String, List<String>> idx;
        if (KeyboardPreferences.LANG_AR.equals(lang)) { asset = "dict_ar.txt"; words = baseArWords; pairs = baseArBigrams; idx = baseArByFold; }
        else if (KeyboardPreferences.LANG_EN.equals(lang)) { asset = "dict_en.txt"; words = baseEnWords; pairs = baseEnBigrams; idx = baseEnByFold; }
        else if (KeyboardPreferences.LANG_EN_IN.equals(lang)) { asset = "dict_en_in.txt"; words = baseEnInWords; pairs = baseEnInBigrams; idx = baseEnInByFold; }
        else if (KeyboardPreferences.LANG_ES.equals(lang)) { asset = "dict_es.txt"; words = baseEsWords; pairs = baseEsBigrams; idx = baseEsByFold; }
        else if (KeyboardPreferences.LANG_HI.equals(lang)) { asset = "dict_hi.txt"; words = baseHiWords; pairs = baseHiBigrams; idx = baseHiByFold; }
        else if (KeyboardPreferences.LANG_BN.equals(lang)) { asset = "dict_bn.txt"; words = baseBnWords; pairs = baseBnBigrams; idx = baseBnByFold; }
        else if (KeyboardPreferences.LANG_FR.equals(lang)) { asset = "dict_fr.txt"; words = baseFrWords; pairs = baseFrBigrams; idx = baseFrByFold; }
        else if (KeyboardPreferences.LANG_UR.equals(lang)) { asset = "dict_ur.txt"; words = baseUrWords; pairs = baseUrBigrams; idx = baseUrByFold; }
        else if (KeyboardPreferences.LANG_ID.equals(lang)) { asset = "dict_id.txt"; words = baseIdWords; pairs = baseIdBigrams; idx = baseIdByFold; }
        else if (KeyboardPreferences.LANG_PT.equals(lang)) { asset = "dict_pt.txt"; words = basePtWords; pairs = basePtBigrams; idx = basePtByFold; }
        else if (KeyboardPreferences.LANG_PT_BR.equals(lang)) { asset = "dict_pt_br.txt"; words = basePtBrWords; pairs = basePtBrBigrams; idx = basePtBrByFold; }
        else if (KeyboardPreferences.LANG_RU.equals(lang)) { asset = "dict_ru.txt"; words = baseRuWords; pairs = baseRuBigrams; idx = baseRuByFold; }
        else if (KeyboardPreferences.LANG_DE.equals(lang)) { asset = "dict_de.txt"; words = baseDeWords; pairs = baseDeBigrams; idx = baseDeByFold; }
        else if (KeyboardPreferences.LANG_FA.equals(lang)) { asset = "dict_fa.txt"; words = baseFaWords; pairs = baseFaBigrams; idx = baseFaByFold; }
        else if (KeyboardPreferences.LANG_TR.equals(lang)) { asset = "dict_tr.txt"; words = baseTrWords; pairs = baseTrBigrams; idx = baseTrByFold; }
        else if (KeyboardPreferences.LANG_FIL.equals(lang)) { asset = "dict_fil.txt"; words = baseFilWords; pairs = baseFilBigrams; idx = baseFilByFold; }
        else if (KeyboardPreferences.LANG_IT.equals(lang)) { asset = "dict_it.txt"; words = baseItWords; pairs = baseItBigrams; idx = baseItByFold; }
        else if (KeyboardPreferences.LANG_MS.equals(lang)) { asset = "dict_ms.txt"; words = baseMsWords; pairs = baseMsBigrams; idx = baseMsByFold; }
        else if (KeyboardPreferences.LANG_PL.equals(lang)) { asset = "dict_pl.txt"; words = basePlWords; pairs = basePlBigrams; idx = basePlByFold; }
        else if (KeyboardPreferences.LANG_NL.equals(lang)) { asset = "dict_nl.txt"; words = baseNlWords; pairs = baseNlBigrams; idx = baseNlByFold; }
        else if (KeyboardPreferences.LANG_RO.equals(lang)) { asset = "dict_ro.txt"; words = baseRoWords; pairs = baseRoBigrams; idx = baseRoByFold; }
        else if (KeyboardPreferences.LANG_CS.equals(lang)) { asset = "dict_cs.txt"; words = baseCsWords; pairs = baseCsBigrams; idx = baseCsByFold; }
        else if (KeyboardPreferences.LANG_CA.equals(lang)) { asset = "dict_ca.txt"; words = baseCaWords; pairs = baseCaBigrams; idx = baseCaByFold; }
        else if (KeyboardPreferences.LANG_SV.equals(lang)) { asset = "dict_sv.txt"; words = baseSvWords; pairs = baseSvBigrams; idx = baseSvByFold; }
        else if (KeyboardPreferences.LANG_HU.equals(lang)) { asset = "dict_hu.txt"; words = baseHuWords; pairs = baseHuBigrams; idx = baseHuByFold; }
        else if (KeyboardPreferences.LANG_SW.equals(lang)) { asset = "dict_sw.txt"; words = baseSwWords; pairs = baseSwBigrams; idx = baseSwByFold; }
        else if (KeyboardPreferences.LANG_UK.equals(lang)) { asset = "dict_uk.txt"; words = baseUkWords; pairs = baseUkBigrams; idx = baseUkByFold; }
        else if (KeyboardPreferences.LANG_EL.equals(lang)) { asset = "dict_el.txt"; words = baseElWords; pairs = baseElBigrams; idx = baseElByFold; }
        else if (KeyboardPreferences.LANG_VI.equals(lang)) { asset = "dict_vi.txt"; words = baseViWords; pairs = baseViBigrams; idx = baseViByFold; }
        else if (KeyboardPreferences.LANG_HI_LATN.equals(lang)) { asset = "dict_hi_latn.txt"; words = baseHiLatnWords; pairs = baseHiLatnBigrams; idx = baseHiLatnByFold; }
        else return;
        if (!loadedLangs.add(lang)) return;
        loadKeySlips(lang);
        try {
            Map<String, Integer> copy;
            synchronized (this) { copy = new HashMap<>(words); }
            if (KeyboardPreferences.LANG_EN_IN.equals(lang)) {
                // Zero-duplication dual-layer load: full English base + Indian English & multi-Indian Roman overlay.
                loadBundledDictionary(appContext, "dict_en.txt", copy, 60, 20);
                loadBundledDictionaryOverlay(appContext, asset, copy, 58, 26);
            } else {
                loadBundledDictionary(appContext, asset, copy, 60, 20);
            }
            loadExtraWords(lang);
            if (KeyboardPreferences.LANG_VI.equals(lang)) moveVietnamesePhrases(copy);
            loadPairs(KeyboardPreferences.LANG_EN_IN.equals(lang) ? KeyboardPreferences.LANG_EN : lang, pairs);
            if (KeyboardPreferences.LANG_UK.equals(lang)) {
                // Ukrainian words are written with the letter apostrophe ʼ (U+02BC), the one the
                // ʼ key types: м'ясо becomes мʼясо. Matching treats ' ’ ʼ alike either way.
                Map<String, Integer> uk = new HashMap<>(copy.size() * 2);
                for (Map.Entry<String, Integer> e : copy.entrySet()) {
                    uk.put(e.getKey().replace('\'', '\u02BC').replace('\u2019', '\u02BC'), e.getValue());
                }
                copy = uk;
            }
            java.util.TreeMap<String, List<String>> tmpIdx = new java.util.TreeMap<>();
            buildFoldIndex(copy, tmpIdx);
            java.util.TreeMap<String, List<String>> bareIdx = KeyboardPreferences.LANG_ES.equals(lang) ? baseEsByBare
                    : KeyboardPreferences.LANG_FR.equals(lang) ? baseFrByBare
                    : KeyboardPreferences.LANG_DE.equals(lang) ? baseDeByBare
                    : KeyboardPreferences.LANG_TR.equals(lang) ? baseTrByBare
                    : KeyboardPreferences.LANG_IT.equals(lang) ? baseItByBare
                    : KeyboardPreferences.LANG_PL.equals(lang) ? basePlByBare
                    : KeyboardPreferences.LANG_NL.equals(lang) ? baseNlByBare
                    : KeyboardPreferences.LANG_RO.equals(lang) ? baseRoByBare
                    : KeyboardPreferences.LANG_CS.equals(lang) ? baseCsByBare
                    : KeyboardPreferences.LANG_CA.equals(lang) ? baseCaByBare
                    : KeyboardPreferences.LANG_SV.equals(lang) ? baseSvByBare
                    : KeyboardPreferences.LANG_HU.equals(lang) ? baseHuByBare
                    : KeyboardPreferences.LANG_EL.equals(lang) ? baseElByBare
                    : KeyboardPreferences.LANG_VI.equals(lang) ? baseViByBare : null;
            final boolean turkishBare = KeyboardPreferences.LANG_TR.equals(lang);
            final boolean polishBare = KeyboardPreferences.LANG_PL.equals(lang);
            final boolean romanianBare = KeyboardPreferences.LANG_RO.equals(lang);
            final boolean czechBare = KeyboardPreferences.LANG_CS.equals(lang);
            final boolean catalanBare = KeyboardPreferences.LANG_CA.equals(lang);
            final boolean swedishBare = KeyboardPreferences.LANG_SV.equals(lang);
            final boolean hungarianBare = KeyboardPreferences.LANG_HU.equals(lang);
            final boolean greekBare = KeyboardPreferences.LANG_EL.equals(lang);
            final boolean vietnameseBare = KeyboardPreferences.LANG_VI.equals(lang);
            java.util.TreeMap<String, List<String>> tmpBare = new java.util.TreeMap<>();
            if (bareIdx != null) {
                for (Map.Entry<String, List<String>> e : tmpIdx.entrySet()) {
                    String bare = turkishBare ? stripTurkishLetters(e.getKey())
                            : polishBare ? stripPolishLetters(e.getKey())
                            : romanianBare ? stripRomanianLetters(e.getKey())
                            : czechBare ? stripCzechLetters(e.getKey())
                            : catalanBare ? stripCatalanLetters(e.getKey())
                            : swedishBare ? stripSwedishLetters(e.getKey())
                            : hungarianBare ? stripHungarianLetters(e.getKey())
                            : greekBare ? stripGreekAccents(e.getKey())
                            : vietnameseBare ? VietnameseTelex.bare(e.getKey()) : stripLatinAccents(e.getKey());
                    if (bare.equals(e.getKey())) continue;
                    List<String> l = tmpBare.get(bare);
                    if (l == null) { l = new ArrayList<>(); tmpBare.put(bare, l); }
                    l.addAll(e.getValue());
                }
            }
            Map<String, List<String>> tmpNoApos = new HashMap<>();
            if (KeyboardPreferences.LANG_EN.equals(lang)) {
                for (Map.Entry<String, List<String>> e : tmpIdx.entrySet()) {
                    String k = e.getKey();
                    if (k.indexOf('\'') < 0 && k.indexOf('\u2019') < 0) continue;
                    String bare = k.replace("'", "").replace("\u2019", "");
                    if (bare.isEmpty()) continue;
                    List<String> l = tmpNoApos.get(bare);
                    if (l == null) { l = new ArrayList<>(); tmpNoApos.put(bare, l); }
                    l.addAll(e.getValue());
                }
            }
            java.util.TreeMap<String, List<String>> tmpToneless = new java.util.TreeMap<>();
            if (vietnameseBare) {
                for (Map.Entry<String, List<String>> e : tmpIdx.entrySet()) {
                    String key = VietnameseTelex.toneless(e.getKey());
                    List<String> l = tmpToneless.get(key);
                    if (l == null) { l = new ArrayList<>(); tmpToneless.put(key, l); }
                    l.addAll(e.getValue());
                }
            }
            packLists(tmpBare);
            packLists(tmpNoApos);
            packLists(tmpToneless);
            LengthIndex tmpLen = new LengthIndex(tmpIdx.keySet());
            synchronized (this) {
                if (vietnameseBare) {
                    baseViByToneless.clear();
                    baseViByToneless.putAll(tmpToneless);
                }
                if (KeyboardPreferences.LANG_EN.equals(lang)) {
                    baseEnByNoApostrophe.clear();
                    baseEnByNoApostrophe.putAll(tmpNoApos);
                }
                offeredByLanguage.clear();
                words.putAll(copy);
                idx.clear();
                idx.putAll(tmpIdx);
                lengthIndex.put(idx, tmpLen);
                if (bareIdx != null) {
                    bareIdx.clear();
                    bareIdx.putAll(tmpBare);
                }
            }
        } catch (Throwable t) {
            loadedLangs.remove(lang);
            AppLogger.log("PredictionEngine", "loadLanguage(" + lang + ")", t instanceof Exception ? (Exception) t : new Exception(t));
        }
    }

    public void setOnReadyListener(Runnable listener) {
        this.onReadyListener = listener;
        if (ready && listener != null) listener.run();
    }

    /** Per language: more common words (folded) that the main list lacks; see loadExtraWords. */
    private final Map<String, java.util.Set<String>> extraKnown = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * More common words of the language (extra_xx.txt, from the Leipzig corpora, see
     * DICTIONARY_CREDITS.md) that the main list lacks. Used only so auto-correct never changes
     * them: they are never suggested and never offered as a correction.
     */
    private void loadExtraWords(String lang) {
        String fileLang = KeyboardPreferences.LANG_EN_IN.equals(lang) ? KeyboardPreferences.LANG_EN
                : KeyboardPreferences.LANG_PT_BR.equals(lang) ? KeyboardPreferences.LANG_PT
                : lang;
        String asset = "extra_" + fileLang + ".txt";
        try {
            appContext.getAssets().open(asset).close();
        } catch (java.io.IOException e) {
            return;   // none for this language
        }
        java.util.Set<String> words = readFoldedDictionary(appContext, asset);
        if (words != null) extraKnown.put(lang, words);
    }

    /** Whether the word is one of the active language's extra common words. */
    private boolean isExtraWord(String w, boolean isArabic) {
        String lang = isArabic
                ? ((KeyboardPreferences.LANG_FA.equals(activeLangCode) || KeyboardPreferences.LANG_UR.equals(activeLangCode))
                        ? activeLangCode : KeyboardPreferences.LANG_AR)
                : activeLangCode;
        java.util.Set<String> set = extraKnown.get(lang);
        if (set == null || w == null) return false;
        return set.contains(fold(latinIsTurkish && !isArabic ? TurkishCase.lowerIs(w) : w));
    }

    /** Takes the words of several syllables out of the list and keeps them as next-word pairs. */
    private void moveVietnamesePhrases(Map<String, Integer> words) {
        List<Map.Entry<String, Integer>> phrases = new ArrayList<>();
        for (java.util.Iterator<Map.Entry<String, Integer>> it = words.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Integer> e = it.next();
            if (e.getKey().indexOf(' ') < 0) continue;
            phrases.add(new java.util.AbstractMap.SimpleEntry<>(e.getKey(), e.getValue()));
            it.remove();
        }
        synchronized (this) {
            for (Map.Entry<String, Integer> e : phrases) {
                String[] syllables = e.getKey().split(" ");
                for (int i = 0; i + 1 < syllables.length; i++) {
                    String prev = fold(syllables[i]);
                    Map<String, Integer> next = baseViBigrams.get(prev);
                    if (next == null) { next = new HashMap<>(); baseViBigrams.put(prev, next); }
                    // Below the counted pairs of pairs_vi.txt, which know how often two words meet.
                    int weight = e.getValue() / 3;
                    Integer had = next.get(syllables[i + 1]);
                    if (had == null || had < weight) next.put(syllables[i + 1], weight);
                }
            }
        }
    }

    /** Reads pairs_xx.txt: a word, a tab, then the words that most often follow it, each with its weight. */
    private void loadPairs(String lang, Map<String, Map<String, Integer>> target) {
        try (java.io.BufferedReader r = new java.io.BufferedReader(
                new java.io.InputStreamReader(appContext.getAssets().open("pairs_" + lang + ".txt"), "UTF-8"), 32 * 1024)) {
            Map<String, Map<String, Integer>> read = new HashMap<>();
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab < 0) continue;
                String[] next = line.substring(tab + 1).split(" ");
                String prev = fold(line.substring(0, tab));
                Map<String, Integer> weights = read.get(prev);   // Arabic أن and إن share one entry
                if (weights == null) { weights = new HashMap<>(); read.put(prev, weights); }
                for (int i = 0; i + 1 < next.length; i += 2) weights.put(next[i], Integer.parseInt(next[i + 1]));
            }
            synchronized (this) {
                for (Map.Entry<String, Map<String, Integer>> e : read.entrySet()) {
                    Map<String, Integer> had = target.get(e.getKey());
                    if (had == null) target.put(e.getKey(), e.getValue());
                    else had.putAll(e.getValue());
                }
            }
        } catch (java.io.IOException ignored) {
            // The pairs written in this class are still there.
        }
    }

    private void loadBundledDictionary(Context context, String assetName, Map<String, Integer> target, int maxWeight, int minWeight) {
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(context.getAssets().open(assetName), "UTF-8"), 32 * 1024);
            List<String> words = new ArrayList<>(32768);
            String line;
            while ((line = r.readLine()) != null) {
                String w = line.trim();
                if (!w.isEmpty()) words.add(w);
            }
            r.close();

            double denom = Math.log(1.0 + Math.max(words.size(), 2));
            for (int i = 0; i < words.size(); i++) {
                String w = words.get(i);
                if (target.containsKey(w)) continue;
                int weight = (int) Math.round(maxWeight - (maxWeight - minWeight) * (Math.log(1.0 + i) / denom));
                target.put(w, Math.max(minWeight, weight));
            }
        } catch (Exception e) {
            AppLogger.log("PredictionEngine", "loadBundledDictionary()", e);
        }
    }

    /** Merges an overlay word list on top of an already-loaded base dictionary, keeping the higher weight. */
    private void loadBundledDictionaryOverlay(Context context, String assetName, Map<String, Integer> target, int maxWeight, int minWeight) {
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(context.getAssets().open(assetName), "UTF-8"), 16 * 1024);
            List<String> words = new ArrayList<>(4096);
            String line;
            while ((line = r.readLine()) != null) {
                String w = line.trim();
                if (!w.isEmpty()) words.add(w);
            }
            r.close();

            double denom = Math.log(1.0 + Math.max(words.size(), 2));
            for (int i = 0; i < words.size(); i++) {
                String w = words.get(i);
                int weight = Math.max(minWeight, (int) Math.round(maxWeight - (maxWeight - minWeight) * (Math.log(1.0 + i) / denom)));
                Integer prev = target.get(w);
                if (prev == null || weight > prev) {
                    target.put(w, weight);
                }
            }
        } catch (Exception e) {
            AppLogger.log("PredictionEngine", "loadBundledDictionaryOverlay()", e);
        }
    }

    private static java.util.Set<String> readFoldedDictionary(Context context, String asset) {
        java.util.Set<String> out = new java.util.HashSet<>();
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(context.getAssets().open(asset), "UTF-8"), 32 * 1024);
            String line;
            while ((line = r.readLine()) != null) {
                String w = line.trim();
                if (!w.isEmpty()) out.add(fold(w));
            }
            r.close();
        } catch (Exception e) {
            AppLogger.log("PredictionEngine", "readFoldedDictionary(" + asset + ")", e);
            return null;
        }
        return out;
    }

    /** One-time: Latin words learned before language tags existed were all treated as English.
     *  A word that is in the Spanish or French dictionary but not in the English one gets its real
     *  language, so it stops showing up while English is active. */
    private void retagLegacyWordsOnce(Context context) {
        if (prefs.getBoolean("retag_v1_done", false)) return;
        try {
            java.util.Set<String> en = readFoldedDictionary(context, "dict_en.txt");
            java.util.Set<String> es = readFoldedDictionary(context, "dict_es.txt");
            java.util.Set<String> fr = readFoldedDictionary(context, "dict_fr.txt");
            if (en == null || es == null || fr == null) return;
            boolean changed = false;
            for (String w : learnedWords.keySet()) {
                if (learnedWordLatinTag.containsKey(w)) continue;
                if (scriptOf(w) != SC_LATIN || looksLikeEmail(w)) continue;
                String f = fold(w);
                if (en.contains(f)) continue;
                boolean inEs = es.contains(f), inFr = fr.contains(f);
                if (!inEs && !inFr) continue;
                learnedWordLatinTag.put(w, inEs && inFr ? KeyboardPreferences.LANG_ES + "," + KeyboardPreferences.LANG_FR
                        : inEs ? KeyboardPreferences.LANG_ES : KeyboardPreferences.LANG_FR);
                changed = true;
            }
            if (changed) saveAllLearned();
            prefs.edit().putBoolean("retag_v1_done", true).apply();
        } catch (Exception e) {
            AppLogger.log("PredictionEngine", "retagLegacyWordsOnce()", e);
        }
    }

    private void cleanupOldLearnedDataOnce() {
        if (prefs.getBoolean("cleanup_v17_done", false)) return;
        try {
            Iterator<String> wi = learnedWords.keySet().iterator();
            while (wi.hasNext()) {
                if (!isLearnable(wi.next())) wi.remove();
            }
            Iterator<Map.Entry<String, Map<String, Integer>>> bi = learnedBigrams.entrySet().iterator();
            while (bi.hasNext()) {
                Map.Entry<String, Map<String, Integer>> e = bi.next();
                if (!isLearnable(e.getKey())) { bi.remove(); continue; }
                Iterator<String> ni = e.getValue().keySet().iterator();
                while (ni.hasNext()) {
                    if (!isLearnable(ni.next())) ni.remove();
                }
                if (e.getValue().isEmpty()) bi.remove();
            }
            rebuildLearnedIndex();
            saveAllLearned();
        } catch (Exception e) {
            AppLogger.log("PredictionEngine", "cleanupOldLearnedDataOnce()", e);
        }
        prefs.edit().putBoolean("cleanup_v17_done", true).apply();
    }

    /** Incognito + "hide learned words": suggestions come from the base dictionary only. */
    private boolean personalOff() {
        return keyboardPrefs != null && keyboardPrefs.isIncognitoMode() && keyboardPrefs.isHideLearnedInIncognito();
    }

    private boolean isTrustedWord(String w) {
        if (looksLikeEmail(w)) return true;
        if (inAny(knownAlways, fold(w))) return true;
        if (currentLatinByFold().containsKey(latinIsTurkish ? fold(TurkishCase.lowerIs(w)) : fold(w))) return true;
        if (isPhoneWord(w)) return true;
        Integer c = learnedWords.get(w);
        if (c == null || c < SURE_AFTER) return false;
        // A new word one letter away from a very common word is usually a slip: it needs a
        // third typing before it is trusted.
        return c >= 3 || !looksLikeSlipOfCommon(w);
    }

    /**
     * Whether each learned word may be offered, by language: worked out once and
     * not at every letter. A word's answer is dropped when it is typed again, and all of them when
     * the word lists change.
     */
    private final Map<String, Map<String, Boolean>> offeredByLanguage = new HashMap<>();

    private Map<String, Boolean> offeredIn(boolean isArabic) {
        return offeredByLanguage.computeIfAbsent(isArabic + activeLatinTag(), k -> new HashMap<>());
    }

    private boolean mayOffer(Map<String, Boolean> offered, String w, boolean isArabic) {
        Boolean known = offered.get(w);
        if (known == null) {
            known = isTrustedWord(w) && learnedAllowed(w, isArabic);
            offered.put(w, known);
        }
        return known;
    }

    /** Typed this often, a learned word is sure: it is suggested, and saved in a backup. */
    private static final int SURE_AFTER = 2;

    /** Learned words found to be one letter from a very common word, by language (cached). */
    private final Map<String, Boolean> slipOfCommon = new HashMap<>();
    /** The weight of about the 1,500 most common words of a list (weights run 60 down to 20). */
    private static final int COMMON_WORD_WEIGHT = 33;

    private boolean looksLikeSlipOfCommon(String w) {
        boolean arabic = !w.isEmpty() && w.charAt(0) >= 0x0600 && w.charAt(0) <= 0x06FF;
        Map<String, Integer> base = arabic ? baseArWords : currentLatinWords();
        String cacheKey = System.identityHashCode(base) + ":" + w;
        Boolean known = slipOfCommon.get(cacheKey);
        if (known != null) return known;
        boolean slip = false;
        String lw = w.toLowerCase(Locale.ROOT);
        java.util.Set<Character> letters = new java.util.HashSet<>();
        for (int i = 0; i < lw.length(); i++) letters.add(lw.charAt(i));
        // Swapped neighbours and a dropped letter.
        for (int i = 0; i < lw.length() && !slip; i++) {
            if (i + 1 < lw.length()) {
                char[] t = lw.toCharArray();
                char x = t[i]; t[i] = t[i + 1]; t[i + 1] = x;
                slip = isCommonWord(base, new String(t), lw);
            }
            if (!slip) slip = isCommonWord(base, lw.substring(0, i) + lw.substring(i + 1), lw);
        }
        // One letter changed or added, with the letters of the word's script.
        String alphabet = arabic ? "ابتثجحخدذرزسشصضطظعغفقكلمنهويىةءأإآؤئ" : alphabetOf(base);
        for (int i = 0; i <= lw.length() && !slip; i++) {
            for (int a = 0; a < alphabet.length() && !slip; a++) {
                char ch = alphabet.charAt(a);
                if (i < lw.length() && ch != lw.charAt(i)) {
                    slip = isCommonWord(base, lw.substring(0, i) + ch + lw.substring(i + 1), lw);
                }
                if (!slip) slip = isCommonWord(base, lw.substring(0, i) + ch + lw.substring(i), lw);
            }
        }
        if (slipOfCommon.size() > 4000) slipOfCommon.clear();
        slipOfCommon.put(cacheKey, slip);
        return slip;
    }

    private static boolean isCommonWord(Map<String, Integer> base, String candidate, String word) {
        if (candidate.length() < 2 || candidate.equals(word)) return false;
        Integer weight = base.get(candidate);
        return weight != null && weight >= COMMON_WORD_WEIGHT;
    }

    /** The lower-case letters used by a word list (cached per list). */
    private final Map<Map<String, Integer>, String> listAlphabet = new java.util.IdentityHashMap<>();

    private String alphabetOf(Map<String, Integer> base) {
        String a = listAlphabet.get(base);
        if (a != null) return a;
        java.util.TreeSet<Character> set = new java.util.TreeSet<>();
        int n = 0;
        for (String k : base.keySet()) {
            for (int i = 0; i < k.length(); i++) {
                char c = Character.toLowerCase(k.charAt(i));
                if (Character.isLetter(c)) set.add(c);
            }
            if (++n > 3000) break;
        }
        StringBuilder sb = new StringBuilder();
        for (char c : set) sb.append(c);
        a = sb.toString();
        if (!base.isEmpty()) listAlphabet.put(base, a);
        return a;
    }

    public void setLearningAllowed(boolean allowed) {
        this.learningAllowed = allowed;
    }

    public boolean isLearningAllowed() {
        return learningAllowed;
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, String> FOLD_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    static String fold(String w) {
        if (w == null) return "";
        String cached = FOLD_CACHE.get(w);
        if (cached != null) return cached;
        String result = foldUncached(w);
        if (FOLD_CACHE.size() > 20000) FOLD_CACHE.clear();
        FOLD_CACHE.put(w, result);
        return result;
    }

    private static String foldUncached(String w) {
        StringBuilder sb = new StringBuilder(w.length());
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            if ((c >= 0x064B && c <= 0x065F) || c == 0x0670 || c == 0x0640) continue;
            // Devanagari: nukta, zero-width joiners and the chandrabindu/anusvara split are
            // spelling variants of the same word, so they fold together for matching.
            if (c == 0x093C || c == 0x200C || c == 0x200D) continue;
            if (c == 0x0901) { sb.append((char) 0x0902); continue; }
            // Bengali: the BSTI keys type the one-character forms of য়/ড়/ঢ়, the phonetic keys
            // and the dictionary use letter + nukta. Fold both to letter + nukta so they match.
            if (c == 0x09DC) { sb.append((char) 0x09A1).append((char) 0x09BC); continue; }
            if (c == 0x09DD) { sb.append((char) 0x09A2).append((char) 0x09BC); continue; }
            if (c == 0x09DF) { sb.append((char) 0x09AF).append((char) 0x09BC); continue; }
            switch (c) {
                case 'أ': case 'إ': case 'آ': case 'ٱ': sb.append('ا'); break;
                case 'ى': case 'ئ': sb.append('ي'); break;
                case 'ؤ': sb.append('و'); break;
                // Russian: ё is often typed as е, so both find the same words.
                case 'ё': case 'Ё': sb.append('е'); break;
                // The Ukrainian letter apostrophe (мʼясо) matches a plain ' too.
                case '\u02BC': sb.append('\''); break;
                default: sb.append(Character.toLowerCase(c));
            }
        }
        // Most words fold to themselves: the same string is kept, not a copy of it.
        String folded = sb.toString();
        return folded.equals(w) ? w : folded;
    }

    /** Latin accents dropped (á→a, ç→c, œ stays); ñ is a letter of its own and is kept. */
    static String stripLatinAccents(String w) {
        StringBuilder sb = null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            char r;
            switch (c) {
                case 'á': case 'à': case 'â': case 'ä': case 'ã': r = 'a'; break;
                case 'é': case 'è': case 'ê': case 'ë': r = 'e'; break;
                case 'í': case 'ì': case 'î': case 'ï': r = 'i'; break;
                case 'ó': case 'ò': case 'ô': case 'ö': case 'õ': r = 'o'; break;
                case 'ú': case 'ù': case 'û': case 'ü': r = 'u'; break;
                case 'ç': r = 'c'; break;
                case 'ÿ': r = 'y'; break;
                default: r = c;
            }
            if (r != c && sb == null) { sb = new StringBuilder(w.length()); sb.append(w, 0, i); }
            if (sb != null) sb.append(r);
        }
        return sb == null ? w : sb.toString();
    }

    /** Turkish letters written as the plain ones (ç→c, ğ→g, ı→i, ö→o, ş→s, ü→u, â→a, î→i, û→u). */
    static String stripTurkishLetters(String w) {
        StringBuilder sb = null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            char r;
            switch (c) {
                case 'ç': r = 'c'; break;
                case 'ğ': r = 'g'; break;
                case 'ı': r = 'i'; break;
                case 'ö': r = 'o'; break;
                case 'ş': r = 's'; break;
                case 'ü': r = 'u'; break;
                case 'â': r = 'a'; break;
                case 'î': r = 'i'; break;
                case 'û': r = 'u'; break;
                default: r = c;
            }
            if (r != c && sb == null) { sb = new StringBuilder(w.length()); sb.append(w, 0, i); }
            if (sb != null) sb.append(r);
        }
        return sb == null ? w : sb.toString();
    }

    /** Polish letters written as the plain ones (ą→a, ć→c, ę→e, ł→l, ń→n, ó→o, ś→s, ź→z, ż→z). */
    static String stripPolishLetters(String w) {
        StringBuilder sb = null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            char r;
            switch (c) {
                case 'ą': r = 'a'; break;
                case 'ć': r = 'c'; break;
                case 'ę': r = 'e'; break;
                case 'ł': r = 'l'; break;
                case 'ń': r = 'n'; break;
                case 'ó': r = 'o'; break;
                case 'ś': r = 's'; break;
                case 'ź': case 'ż': r = 'z'; break;
                default: r = c;
            }
            if (r != c && sb == null) { sb = new StringBuilder(w.length()); sb.append(w, 0, i); }
            if (sb != null) sb.append(r);
        }
        return sb == null ? w : sb.toString();
    }

    /** Romanian letters without their marks (ă â → a, î → i, ș ş → s, ț ţ → t). */
    static String stripRomanianLetters(String w) {
        StringBuilder sb = null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            char r;
            switch (c) {
                case 'ă': case 'â': r = 'a'; break;
                case 'î': r = 'i'; break;
                case 'ș': case 'ş': r = 's'; break;
                case 'ț': case 'ţ': r = 't'; break;
                default: r = c;
            }
            if (r != c && sb == null) { sb = new StringBuilder(w.length()); sb.append(w, 0, i); }
            if (sb != null) sb.append(r);
        }
        return sb == null ? w : sb.toString();
    }

    /** Czech letters without their marks (á → a, č → c, ď → d, é ě → e, í → i, ň → n, ó → o, ř → r,
     *  š → s, ť → t, ú ů → u, ý → y, ž → z). */
    static String stripCzechLetters(String w) {
        StringBuilder sb = null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            char r;
            switch (c) {
                case 'á': r = 'a'; break;
                case 'č': r = 'c'; break;
                case 'ď': r = 'd'; break;
                case 'é': case 'ě': r = 'e'; break;
                case 'í': r = 'i'; break;
                case 'ň': r = 'n'; break;
                case 'ó': r = 'o'; break;
                case 'ř': r = 'r'; break;
                case 'š': r = 's'; break;
                case 'ť': r = 't'; break;
                case 'ú': case 'ů': r = 'u'; break;
                case 'ý': r = 'y'; break;
                case 'ž': r = 'z'; break;
                default: r = c;
            }
            if (r != c && sb == null) { sb = new StringBuilder(w.length()); sb.append(w, 0, i); }
            if (sb != null) sb.append(r);
        }
        return sb == null ? w : sb.toString();
    }

    /** Catalan letters without their marks (à → a, è é → e, í ï → i, ò ó → o, ú ü → u, ç → c),
     *  and the middle dot of l·l left out (col·legi → collegi). */
    static String stripCatalanLetters(String w) {
        StringBuilder sb = null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            char r;
            switch (c) {
                case 'à': r = 'a'; break;
                case 'è': case 'é': r = 'e'; break;
                case 'í': case 'ï': r = 'i'; break;
                case 'ò': case 'ó': r = 'o'; break;
                case 'ú': case 'ü': r = 'u'; break;
                case 'ç': r = 'c'; break;
                case '·': r = 0; break;
                default: r = c;
            }
            if (r != c && sb == null) { sb = new StringBuilder(w.length()); sb.append(w, 0, i); }
            if (sb != null && r != 0) sb.append(r);
        }
        return sb == null ? w : sb.toString();
    }

    /** Swedish letters without their marks (å ä → a, ö → o, é → e). */
    /** Greek without the tonos and dialytika (ά→α, ϊ→ι, ΐ→ι), and a final ς as σ. */
    static String stripGreekAccents(String w) {
        StringBuilder sb = null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            char r;
            switch (c) {
                case 'ά': r = 'α'; break;
                case 'έ': r = 'ε'; break;
                case 'ή': r = 'η'; break;
                case 'ί': case 'ϊ': case 'ΐ': r = 'ι'; break;
                case 'ό': r = 'ο'; break;
                case 'ύ': case 'ϋ': case 'ΰ': r = 'υ'; break;
                case 'ώ': r = 'ω'; break;
                case 'ς': r = 'σ'; break;
                default: r = c;
            }
            if (r != c && sb == null) { sb = new StringBuilder(w.length()); sb.append(w, 0, i); }
            if (sb != null) sb.append(r);
        }
        return sb == null ? w : sb.toString();
    }

    /** Hungarian letters without their marks (á → a, é → e, í → i, ó ö ő → o, ú ü ű → u). */
    static String stripHungarianLetters(String w) {
        StringBuilder sb = null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            char r;
            switch (c) {
                case 'á': r = 'a'; break;
                case 'é': r = 'e'; break;
                case 'í': r = 'i'; break;
                case 'ó': case 'ö': case 'ő': r = 'o'; break;
                case 'ú': case 'ü': case 'ű': r = 'u'; break;
                default: r = c;
            }
            if (r != c && sb == null) { sb = new StringBuilder(w.length()); sb.append(w, 0, i); }
            if (sb != null) sb.append(r);
        }
        return sb == null ? w : sb.toString();
    }

    static String stripSwedishLetters(String w) {
        StringBuilder sb = null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            char r;
            switch (c) {
                case 'å': case 'ä': r = 'a'; break;
                case 'ö': r = 'o'; break;
                case 'é': r = 'e'; break;
                default: r = c;
            }
            if (r != c && sb == null) { sb = new StringBuilder(w.length()); sb.append(w, 0, i); }
            if (sb != null) sb.append(r);
        }
        return sb == null ? w : sb.toString();
    }

    /** Same as stripLatinAccents, or the Turkish/Polish version while that language is active. */
    private String bareForm(String w) {
        return latinIsTurkish ? stripTurkishLetters(w) : latinIsPolish ? stripPolishLetters(w)
                : latinIsRomanian ? stripRomanianLetters(w)
                : latinIsCzech ? stripCzechLetters(w)
                : latinIsCatalan ? stripCatalanLetters(w)
                : latinIsSwedish ? stripSwedishLetters(w)
                : latinIsHungarian ? stripHungarianLetters(w)
                : latinIsGreek ? stripGreekAccents(w)
                : latinIsVietnamese ? VietnameseTelex.bare(w) : stripLatinAccents(w);
    }

    /** fold() of typed text; in Turkish a typed I is ı and İ is i first. */
    private String foldTyped(String w) {
        return fold(latinIsTurkish ? TurkishCase.lowerIs(w) : w);
    }

    private java.util.TreeMap<String, List<String>> currentBareIndex() {
        if (latinIsTurkish) return baseTrByBare;
        if (latinIsItalian) return baseItByBare;
        if (latinIsPolish) return basePlByBare;
        if (latinIsDutch) return baseNlByBare;
        if (latinIsRomanian) return baseRoByBare;
        if (latinIsCzech) return baseCsByBare;
        if (latinIsCatalan) return baseCaByBare;
        if (latinIsSwedish) return baseSvByBare;
        if (latinIsHungarian) return baseHuByBare;
        if (latinIsGreek) return baseElByBare;
        if (latinIsVietnamese) return baseViByBare;
        if (latinIsSpanish) return baseEsByBare;
        if (latinIsGerman) return baseDeByBare;
        if (latinIsFrench && !latinIsHindi && !latinIsUrdu && !latinIsBangla && !latinIsIndonesian) return baseFrByBare;
        return null;
    }

    /** A word typed without its accents ("despues") whose only accented form is clear. */
    private String accentRestoration(String wordLower) {
        java.util.TreeMap<String, List<String>> bare = currentBareIndex();
        if (bare == null || !stripLatinAccents(wordLower).equals(wordLower)) return null;
        // German umlauts, Turkish letters, Italian and Dutch accents are only offered as suggestions, never put in silently.
        if (latinIsGerman || latinIsTurkish || latinIsItalian || latinIsPolish || latinIsDutch || latinIsRomanian || latinIsCzech || latinIsCatalan || latinIsSwedish || latinIsHungarian || latinIsGreek || latinIsVietnamese) return null;
        // Unaccented forms that are real words of their own ("acabare", "abonne") are never changed.
        if (latinIsSpanish ? AccentExceptions.isRealSpanish(wordLower) : AccentExceptions.isRealFrench(wordLower)) return null;
        List<String> forms = bare.get(wordLower);
        if (forms == null || forms.isEmpty()) return null;
        Map<String, Integer> baseWords = currentLatinWords();
        String best = null;
        int bestCnt = 0, secondCnt = 0;
        for (String w : forms) {
            Integer c = baseWords.get(w);
            if (c == null) continue;
            if (c > bestCnt) { secondCnt = bestCnt; bestCnt = c; best = w; }
            else if (c > secondCnt) secondCnt = c;
        }
        if (best == null) return null;
        return secondCnt == 0 || bestCnt >= 2 * secondCnt ? best : null;
    }

    private static boolean isLearnable(String w) {
        if (w == null) return false;
        if (looksLikeEmail(w)) return true;
        int len = w.length();
        if (len < 2 || len > 24) return false;
        for (int i = 0; i < len; i++) {
            char c = w.charAt(i);
            if (Character.isDigit(c)) return false;
            if (c == '@' || c == '/' || c == '\\' || c == ':' || c == '_' || c == '#' || c == '=' || c == '+' || c == '*') return false;
            if (c >= 0x0660 && c <= 0x0669) return false;
        }
        return true;
    }

    private String findExistingKey(String word) {
        if (learnedWords.containsKey(word)) return word;
        String f = fold(word);
        List<String> candidates = learnedByFold.get(f);
        if (candidates != null && !candidates.isEmpty()) return candidates.get(0);
        return null;
    }

    private void buildFoldIndex(Map<String, Integer> words, java.util.TreeMap<String, List<String>> index) {
        index.clear();
        for (String w : words.keySet()) {
            String f = foldUncached(w);
            List<String> list = index.get(f);
            if (list == null) {
                list = new ArrayList<>(2);
                index.put(f, list);
            }
            list.add(w);
        }
        packLists(index);
    }

    /** Most keys of a bundled index have one word: no spare room is kept in their lists. */
    private static void packLists(Map<String, List<String>> index) {
        for (Map.Entry<String, List<String>> e : index.entrySet()) {
            List<String> l = e.getValue();
            if (l.size() == 1) e.setValue(Collections.singletonList(l.get(0)));
            else ((ArrayList<String>) l).trimToSize();
        }
    }

    private void rebuildLearnedIndex() {
        offeredByLanguage.clear();
        learnedByFold.clear();
        for (String w : learnedWords.keySet()) {
            String f = fold(w);
            List<String> list = learnedByFold.get(f);
            if (list == null) {
                list = new ArrayList<>(1);
                learnedByFold.put(f, list);
            }
            list.add(w);
        }
    }

    private void initBaseDictionaries() {
        addArWord("السلام", 120); addArWord("عليكم", 115); addArWord("ورحمة", 100);
        addArWord("الله", 150); addArWord("وبركاته", 95); addArWord("بسم", 110);
        addArWord("الرحمن", 105); addArWord("الرحيم", 105); addArWord("الحمد", 100);
        addArWord("لله", 100); addArWord("مرحبا", 90); addArWord("أهلا", 88);
        addArWord("وسهلا", 85); addArWord("صباح", 95); addArWord("الخير", 98);
        addArWord("النور", 90); addArWord("مساء", 92); addArWord("الورد", 80);
        addArWord("كيف", 95); addArWord("حالك", 90); addArWord("الأحوال", 80);
        addArWord("أخبارك", 88); addArWord("إن", 110); addArWord("ان", 105);
        addArWord("شاء", 105); addArWord("ما", 95); addArWord("تبارك", 85);
        addArWord("جزاك", 88); addArWord("خيرا", 85); addArWord("شكرا", 95);
        addArWord("لك", 90); addArWord("جزيلا", 85); addArWord("يعطيك", 92);
        addArWord("العافية", 92); addArWord("كيبورد", 85);
        addArWord("بلاك", 80); addArWord("بيري", 80); addArWord("اليوم", 88);
        addArWord("غدا", 82); addArWord("أنا", 95); addArWord("أنت", 85);
        addArWord("نحن", 80); addArWord("هذا", 92); addArWord("هذه", 88);
        addArWord("الذي", 82); addArWord("في", 110); addArWord("من", 110);
        addArWord("على", 105); addArWord("إلى", 100); addArWord("عن", 85);
        addArWord("مع", 90); addArWord("كل", 88); addArWord("عام", 85);
        addArWord("وأنتم", 84); addArWord("بخير", 90); addArWord("تمام", 88);
        addArWord("طيب", 85); addArWord("حياك", 86); addArWord("بشرني", 78);
        addArWord("عنك", 82); addArWord("الآن", 84); addArWord("بعد", 82);
        addArWord("ممتاز", 84); addArWord("رائع", 80); addArWord("جدا", 85);
        addArWord("اللهم", 92); addArWord("صل", 88); addArWord("وسلم", 88);
        addArWord("محمد", 95);

        addArBigram("السلام", "عليكم", 95); addArBigram("السلام", "الداخلي", 25); addArBigram("السلام", "في", 15);
        addArBigram("عليكم", "ورحمة", 90); addArBigram("عليكم", "جميعا", 45); addArBigram("عليكم", "كيف", 35);
        addArBigram("ورحمة", "الله", 98); addArBigram("ورحمة", "ربك", 25); addArBigram("ورحمة", "واسعة", 15);
        addArBigram("الله", "وبركاته", 85); addArBigram("الله", "يعطيك", 70);
        addArBigram("بسم", "الله", 98); addArBigram("بسم", "ربك", 20);
        addArBigram("الرحمن", "الرحيم", 98); addArBigram("الرحمن", "على", 20);
        addArBigram("الحمد", "لله", 98); addArBigram("الحمد", "رب", 35);
        addArBigram("لله", "رب", 85); addArBigram("لله", "على", 60); addArBigram("لله", "دائما", 45);
        addArBigram("صباح", "الخير", 95); addArBigram("صباح", "النور", 80); addArBigram("صباح", "الورد", 70);
        addArBigram("مساء", "الخير", 95); addArBigram("مساء", "النور", 80); addArBigram("مساء", "الورد", 65);
        addArBigram("كيف", "حالك", 95); addArBigram("كيف", "أخبارك", 80); addArBigram("كيف", "الأمور", 65);
        addArBigram("حالك", "اليوم", 75); addArBigram("حالك", "يا", 65); addArBigram("حالك", "إن", 50);
        addArBigram("ان", "شاء", 95); addArBigram("ان", "كان", 45); addArBigram("ان", "الله", 40);
        addArBigram("إن", "شاء", 95); addArBigram("إن", "كان", 45); addArBigram("إن", "الله", 40);
        addArBigram("شاء", "الله", 99); addArBigram("شاء", "ربك", 30); addArBigram("شاء", "القدر", 20);
        addArBigram("ما", "شاء", 92); addArBigram("ما", "هو", 45); addArBigram("ما", "رأيك", 40);
        addArBigram("جزاك", "الله", 96); addArBigram("جزاك", "ربي", 45); addArBigram("جزاك", "خيرا", 40);
        addArBigram("يعطيك", "العافية", 96); addArBigram("يعطيك", "ألف", 60); addArBigram("يعطيك", "الصحة", 55);
        addArBigram("شكرا", "لك", 92); addArBigram("شكرا", "جزيلا", 85); addArBigram("شكرا", "على", 70);
        addArBigram("حياك", "الله", 95); addArBigram("حياك", "يا", 65); addArBigram("حياك", "في", 40);
        addArBigram("كل", "عام", 90); addArBigram("كل", "شيء", 65); addArBigram("كل", "يوم", 55);
        addArBigram("عام", "وأنتم", 90); addArBigram("عام", "وأنت", 85); addArBigram("عام", "جديد", 40);
        addArBigram("وأنتم", "بخير", 95); addArBigram("وأنتم", "بصحة", 60);
        addArBigram("اللهم", "صل", 92); addArBigram("اللهم", "آمين", 75); addArBigram("اللهم", "لك", 60);
        addArBigram("صل", "وسلم", 92); addArBigram("صل", "على", 80);

        // In small letters, as in dict_en.txt: "The" beside "the" would compete as a second word.
        addEnWord("I", 115); addEnWord("on", 95);
        addEnWord("hello", 90); addEnWord("how", 88); addEnWord("are", 85);
        addEnWord("you", 95); addEnWord("good", 85); addEnWord("morning", 82);
        addEnWord("thank", 90); addEnWord("thanks", 85); addEnWord("please", 85);
        addEnWord("keyboard", 80); addEnWord("BlackBerry", 85); addEnWord("to", 100);
        addEnWord("the", 120); addEnWord("and", 105); addEnWord("for", 95);
        addEnWord("with", 88); addEnWord("this", 90); addEnWord("that", 85);

        addEnBigram("the", "best", 70); addEnBigram("the", "next", 65); addEnBigram("the", "same", 60);
        addEnBigram("i", "am", 85); addEnBigram("i", "want", 80); addEnBigram("i", "have", 75);
        addEnBigram("on", "the", 85); addEnBigram("on", "my", 70); addEnBigram("on", "time", 60);
        addEnBigram("how", "are", 92); addEnBigram("how", "is", 75); addEnBigram("how", "about", 60);
        addEnBigram("are", "you", 95); addEnBigram("are", "we", 60); addEnBigram("are", "they", 55);
        addEnBigram("thank", "you", 98); addEnBigram("thank", "god", 60);
        addEnBigram("good", "morning", 95); addEnBigram("good", "night", 95); addEnBigram("good", "luck", 90);
        addEnBigram("see", "you", 92); addEnBigram("talk", "to", 80); addEnBigram("let", "me", 88);
        addEnBigram("me", "know", 90); addEnBigram("what", "are", 85); addEnBigram("where", "are", 88);
        addEnBigram("happy", "birthday", 98); addEnBigram("happy", "new", 85); addEnBigram("new", "year", 90);
        addEnBigram("merry", "Christmas", 95); addEnBigram("no", "problem", 90); addEnBigram("no", "worries", 85);
        addEnBigram("of", "course", 92); addEnBigram("i", "love", 85); addEnBigram("love", "you", 95);
        addEnBigram("miss", "you", 92); addEnBigram("take", "care", 92); addEnBigram("be", "safe", 80);
        addEnBigram("my", "way", 85); addEnBigram("call", "me", 88); addEnBigram("text", "me", 80);
        addEnBigram("have", "a", 85); addEnBigram("nice", "day", 85); addEnBigram("good", "job", 85);
        addEnBigram("thanks", "for", 88); addEnBigram("sounds", "good", 90); addEnBigram("what", "time", 85);
        addEnBigram("excuse", "me", 88); addEnBigram("right", "now", 85); addEnBigram("at", "home", 80);

        addHiWord("नमस्ते", 110); addHiWord("धन्यवाद", 105); addHiWord("शुक्रिया", 90);
        addHiWord("कृपया", 95); addHiWord("आप", 100); addHiWord("मैं", 100); addHiWord("हम", 90);
        addHiWord("कैसे", 95); addHiWord("हैं", 100); addHiWord("हूँ", 95); addHiWord("ठीक", 95);
        addHiWord("शुभ", 90); addHiWord("सुप्रभात", 90); addHiWord("शुभकामनाएँ", 88);
        addHiBigram("नमस्ते", "दोस्त", 60); addHiBigram("आप", "कैसे", 95); addHiBigram("कैसे", "हैं", 95);
        addHiBigram("कैसे", "हो", 90); addHiBigram("आप", "कहाँ", 70); addHiBigram("मैं", "ठीक", 85);
        addHiBigram("ठीक", "हूँ", 95); addHiBigram("ठीक", "है", 90); addHiBigram("शुभ", "रात्रि", 85);
        addHiBigram("शुभ", "प्रभात", 85); addHiBigram("शुभ", "दिन", 80); addHiBigram("शुभ", "संध्या", 70);
        addHiBigram("बहुत", "बहुत", 60); addHiBigram("बहुत", "धन्यवाद", 90); addHiBigram("बहुत", "अच्छा", 85);
        addHiBigram("क्या", "हाल", 85); addHiBigram("क्या", "आप", 70); addHiBigram("क्या", "हुआ", 70);
        addHiBigram("आपका", "नाम", 85); addHiBigram("मेरा", "नाम", 90); addHiBigram("मुझे", "पता", 80);
        addHiBigram("मुझे", "नहीं", 75); addHiBigram("जन्मदिन", "की", 90); addHiBigram("की", "हार्दिक", 60);
        addHiBigram("हार्दिक", "शुभकामनाएँ", 95); addHiBigram("हार्दिक", "बधाई", 90);
        addHiBigram("आपका", "स्वागत", 90); addHiBigram("बहुत", "सुंदर", 85); addHiBigram("कोई", "बात", 90);
        addHiBigram("बात", "नहीं", 92); addHiBigram("मैं", "अभी", 80); addHiBigram("अभी", "आता", 85);
        addHiBigram("रहा", "हूँ", 88); addHiBigram("घर", "पर", 80); addHiBigram("जल्दी", "मिलते", 85);
        addHiBigram("फिर", "मिलेंगे", 88); addHiBigram("अपना", "ध्यान", 88); addHiBigram("ध्यान", "रखना", 92);
        addHiBigram("नया", "साल", 85); addHiBigram("साल", "मुबारक", 85); addHiBigram("ईद", "मुबारक", 92);
        addHiBigram("आता", "हूँ", 88); addHiBigram("खाना", "खा", 80); addHiBigram("क्या", "कर", 85);
        addHiBigram("कर", "रहे", 88); addHiBigram("रहे", "हो", 85); addHiBigram("तुमसे", "प्यार", 90);
        addHiBigram("प्यार", "करता", 90); addHiBigram("मैं", "तुमसे", 85); addHiBigram("हाँ", "जी", 80);
        addUrBigrams();
        addFaBigrams();
        addTrBigrams();
        addFilBigrams();
        addItBigrams();
        addMsBigrams();
        addPlBigrams();
        addNlBigrams();
        addRoBigrams();
        addCsBigrams();
        addCaBigrams();
        addSvBigrams();
        addSwBigrams();
        addEsBigrams();
        addFrBigrams();
        addDeBigrams();
        addRuBigrams();
        addPtBigrams();
        addPtBrBigrams();
        addIdBigrams();
        addElBigrams();
        addViBigrams();
        addUkBigrams();
        addBnBigrams();
    }

    // Urdu next-word seeds: everyday phrases, then the most common pairs of the Makhzan corpus.
    private static final String[] UR_BIGRAMS = {
            "السلام","علیکم","98", "وعلیکم","السلام","98", "آپ","کیسے","95", "آپ","کیسی","80", "کیسے","ہیں","95",
            "کیسی","ہیں","90", "میں","ٹھیک","85", "ٹھیک","ہوں","95", "ٹھیک","ہے","92", "بہت","شکریہ","95",
            "بہت","اچھا","85", "خدا","حافظ","98", "اللہ","حافظ","95", "جزاک","اللہ","98", "صبح","بخیر","95",
            "شب","بخیر","95", "کیا","حال","88", "حال","ہے","85", "سالگرہ","مبارک","98", "عید","مبارک","98",
            "ان","شاء","70", "شاء","اللہ","98", "ماشاء","اللہ","98", "آپ","کا","70", "کوئی","بات","80", "بات","نہیں","85",
            "کے","لیے","88", "کے","ساتھ","85", "کے","بعد","84", "ہے","کہ","90", "ہے","اور","85", "ہے","جو","81",
            "میں","سے","80", "میں","اس","80", "میں","بھی","80", "کی","طرف","81", "کی","وجہ","80", "کی","ہے","79",
            "سے","زیادہ","78", "سے","بھی","78", "سے","پہلے","78", "اور","اس","84", "اور","ان","81", "اور","وہ","77",
            "اس","کے","86", "اس","کی","84", "اس","کا","83", "کو","بھی","79", "کو","اس","78", "کو","ایک","76",
            "کا","کہنا","79", "کا","ایک","78", "کا","یہ","77", "ہیں","کہ","82", "ہیں","اور","82", "ہیں","جو","77",
            "نے","کہا","81", "نے","اس","80", "نے","اپنے","78", "نہیں","ہے","81", "نہیں","کیا","77", "نہیں","ہو","76",
            "کہ","وہ","82", "کہ","اس","81", "کہ","یہ","80", "ایک","دوسرے","75", "ایک","ہی","74", "ایک","اور","74",
            "یہ","ہے","81", "یہ","بات","77", "یہ","بھی","77", "پر","بھی","75", "پر","اس","73", "پر","ایک","73",
            "کیا","ہے","82", "کیا","گیا","81", "کیا","جا","77", "کر","دیا","82", "کر","کے","81", "کر","دی","77",
            "ہو","گیا","78", "ہو","گا","77", "ہو","کر","76", "وہ","اس","76", "وہ","اپنے","74", "وہ","بھی","73",
            "بھی","اس","76", "بھی","نہیں","75", "بھی","ہے","75", "ان","کے","85", "ان","کی","84", "ان","کا","81",
            "تو","اس","79", "تو","وہ","76", "تو","یہ","76", "تھا","کہ","82", "تھا","اور","76", "تھا","جس","71",
            "تم","نے","68", "تم","سے","66", "ہم","نے","77", "ہم","اس","71", "ہم","ان","68", "ہوں","گے","75",
            "ہوں","کہ","72", "ہوں","تو","70", "کرنے","کے","80", "کرنے","کی","79", "کرنے","کا","77", "گیا","ہے","82",
            "گیا","تھا","76", "گیا","کہ","74", "جو","اس","74", "جو","ان","72", "جو","کہ","71", "لیے","کہ","73",
            "لیے","اس","72", "لیے","ایک","72", "مجھے","اس","66", "ساتھ","ساتھ","74", "ساتھ","ہی","70", "ساتھ","اس","69",
            "اپنے","اپنے","69", "اپنے","گھر","67", "اپنے","اندر","66", "ہی","نہیں","75", "ہی","میں","72", "ہی","کی","71",
            "گا","کہ","73", "گا","اور","72", "گا","تو","68", "رہے","ہیں","81", "رہے","کہ","74", "رہے","گا","70",
            "کچھ","نہیں","71", "کچھ","بھی","68", "کچھ","اور","66", "لیکن","اس","75", "لیکن","یہ","72", "لیکن","ان","71",
            "دیا","گیا","79", "دیا","ہے","79", "دیا","تھا","73", "رہا","ہے","80", "رہا","تھا","74", "رہا","ہوں","70",
            "کسی","بھی","75", "کسی","کو","73", "کسی","نے","70", "سب","سے","79", "سب","کچھ","71", "سب","کو","69",
            "طرح","کے","72", "طرح","کی","72", "طرح","سے","68", "نہ","ہو","76", "نہ","صرف","74", "نہ","ہی","72",
            "اسے","ایک","66", "بات","کی","74", "بات","کا","72", "بات","ہے","72", "اب","تک","72", "اب","بھی","70",
            "اب","یہ","68", "تھے","اور","75", "تھے","کہ","72", "تھے","جو","67", "یا","اس","71", "یا","پھر","71",
            "یا","نہیں","69", "یہاں","تک","71", "یہاں","یہ","66", "جس","میں","79", "جس","کے","78", "جس","کی","77",
            "صرف","ایک","71", "صرف","اس","68", "صرف","یہ","68", "گے","اور","72", "گے","تو","70", "گے","کہ","70",
            "تک","کہ","71", "تک","محدود","70", "تک","اس","68", "کرتے","ہیں","81", "کرتے","تھے","73", "کرتے","رہے","68",
            "کہا","کہ","81", "کہا","ہے","74", "کہا","گیا","73", "بہت","سے","74", "بہت","سی","70", "بہت","زیادہ","69",
            "جا","سکتا","78", "جا","رہا","76", "جا","سکتی","74", "اپنی","کتاب","68", "اپنی","جگہ","67",
            "اپنی","زندگی","67", "جب","کہ","76", "جب","تک","73", "جب","وہ","71", "سکتا","ہے","80", "سکتا","تھا","69",
            "سکتا","کہ","66", "زیادہ","تر","70", "زیادہ","سے","68", "زیادہ","ہے","66", "بعد","میں","73", "بعد","اس","69",
            "بعد","بھی","69", "اگر","وہ","71", "اگر","یہ","70", "اگر","اس","70", "اللہ","علیہ","80", "اللہ","کے","75",
            "اللہ","کی","74", "سکتے","ہیں","77", "سکتے","تھے","67", "دو","ہزار","67", "تھی","کہ","74", "تھی","اور","73",
            "تھی","جس","68", "کرنا","ہے","72", "کرنا","چاہیے","70", "کرنا","چاہتے","68", "پھر","اس","71", "پھر","بھی","68",
            "پھر","یہ","68", "وقت","کے","70", "وقت","تک","69", "وقت","میں","68", "طور","پر","83", "ہوا","ہے","77",
            "ہوا","کہ","73", "ہوا","تھا","72", "ہر","شخص","69", "ہر","ایک","68", "ہر","چیز","67", "بارے","میں","80",
            "حاصل","کر","72", "حاصل","ہے","71", "حاصل","کرنے","71", "کریں","گے","76", "کریں","اور","69", "کریں","تو","68",
            "کام","کرنے","70", "کام","کر","69", "کام","ہے","66", "پاکستان","کے","77", "پاکستان","میں","76",
            "پاکستان","کی","75", "والے","افراد","66", "والے","اس","66", "والے","ایک","66", "پہلے","ہی","70",
            "پہلے","سے","69", "ہونے","والے","76", "ہونے","کے","75", "ہونے","کی","74", "طرف","سے","77", "طرف","اشارہ","66",
            "ہوتا","ہے","82", "ہوتا","تھا","68", "ہوتا","تو","68", "جاتا","ہے","82", "جاتا","تھا","69", "ہمارے","ہاں","69",
            "ہمارے","لیے","67", "کرتا","ہے","79", "کرتا","ہوں","69", "کرتا","تھا","68", "لے","کر","76", "لے","لیا","66",
            "ضرورت","ہے","73", "ضرورت","نہیں","69", "لوگوں","کو","75", "لوگوں","کے","74", "لوگوں","کی","73",
            "تمام","تر","68", "اسی","طرح","78", "اسی","لیے","70", "اسی","کے","67", "دے","کر","73", "دے","دیا","71",
            "دے","دی","70", "نام","سے","73", "نام","پر","72", "نام","ہے","68", "وہاں","سے","67", "دی","ہے","74",
            "دی","جاتی","70", "دی","تھی","69", "کیوں","نہیں","71", "کیوں","نہ","69", "کیوں","کہ","67", "انہوں","نے","80",
            "گی","اور","70", "گی","کہ","66", "گی","تو","66", "صاحب","نے","74", "صاحب","کے","73", "صاحب","کی","71",
            "دنیا","میں","76", "دنیا","کے","74", "دنیا","کی","72", "کبھی","بھی","66", "لوگ","اس","67", "لوگ","ہیں","66",
            "وجہ","سے","80", "وجہ","ہے","72", "وجہ","یہ","69", "رہی","ہے","78", "رہی","ہیں","73", "رہی","تھی","71"
    };

    // Persian next-word seeds: everyday phrases, then the most common pairs of the Persian
    // Universal Dependencies treebanks (PerDT, Seraji) whose two words are both in dict_fa.txt.
    private static final String[] FA_BIGRAMS = {
            "سلام","علیکم","95", "خیلی","ممنون","95", "خیلی","خوب","88", "خیلی","خوشحال","85", "صبح","بخیر","98",
            "شب","بخیر","98", "روز","بخیر","95", "تولدت","مبارک","98", "خدا","حافظ","98", "دوستت","دارم","98",
            "دست","شما","80", "حال","شما","85", "چطور","هستی","90", "چطور","هستید","88", "ممنون","از","85",
            "به","امید","70", "سال","نو","90", "نوروز","مبارک","98", "شب","یلدا","85", "خسته","نباشید","95",
            "چه","خبر","92", "کجا","هستی","88", "الان","کجایی","85", "مرسی","عزیزم","85", "خواهش","می‌کنم","98",
            "خوش","آمدید","92", "موفق","باشید","95", "موفق","باشی","90", "را","به","82", "را","در","79",
            "را","از","76", "که","در","82", "که","به","79", "که","از","76", "کرده","است","82",
            "کرده","بود","79", "کرده","بودند","76", "در","این","82", "در","آن","79", "در","مورد","76",
            "است","که","82", "است","در","79", "است","به","76", "خود","را","82", "خود","به","79",
            "خود","در","76", "از","این","82", "از","آن","79", "از","یک","76", "خواهد","کرد","82",
            "خواهد","شد","79", "خواهد","داد","76", "به","این","82", "به","عنوان","79", "به","طور","76",
            "این","که","82", "این","است","79", "این","کار","76", "آن","را","82", "آن","که","79",
            "آن","است","76", "خواهند","کرد","82", "خواهند","داد","79", "خواهند","زد","76", "شده","است","82",
            "شده","بود","79", "شده","که","76", "او","را","82", "او","در","79", "او","به","76",
            "بود","که","82", "بود","به","79", "بود","در","76", "با","این","82", "با","هم","79",
            "با","آن","76", "بر","اساس","82", "بر","روی","79", "بر","این","76", "پس","از","82",
            "پس","این","79", "پس","به","76", "ما","را","82", "ما","در","79", "ما","به","76",
            "یکی","از","82", "یکی","دو","79", "یکی","را","76", "خواهم","کرد","82", "خواهم","داد","79",
            "خواهم","زد","76", "بعد","از","82", "بعد","هم","79", "بعد","در","76", "بیش","از","82",
            "بیش","نبود","79", "بیش","نبوده","76", "داشته","باشد","82", "داشته","است","79", "داشته","باشند","76",
            "شما","را","82", "شما","در","79", "شما","به","76", "هم","به","82", "هم","در","79",
            "هم","از","76", "خواهیم","کرد","82", "خواهیم","داد","79", "خواهیم","داشت","76", "ایران","را","82",
            "ایران","در","79", "ایران","به","76", "هر","چه","82", "هر","دو","79", "هر","روز","76",
            "باید","در","82", "باید","به","79", "باید","از","76", "کرد","که","82", "کرد","تا","79",
            "کرد","به","76", "داده","است","82", "داده","بود","79", "داده","شد","76", "کسی","که","82",
            "کسی","را","79", "کسی","است","76", "من","در","82", "من","از","79", "من","به","76",
            "پیدا","می‌کند","82", "پیدا","کرده","79", "پیدا","کرد","76", "نیز","در","82", "نیز","به","79",
            "نیز","از","76", "مردم","را","82", "مردم","به","79", "مردم","در","76", "نسبت","به","82",
            "نسبت","داده","79", "نسبت","می‌دهند","76", "کسانی","که","82", "کسانی","را","79", "کسانی","هستند","76",
            "قبل","از","82", "قبل","به","79", "قبل","با","76", "تا","به","82", "تا","از","79",
            "تا","در","76", "برای","این","82", "برای","خود","79", "برای","آن","76", "یک","بار","82",
            "یک","از","79", "یک","روز","76", "سال","پیش","82", "سال","گذشته","79", "سال","جاری","76",
            "ممکن","است","82", "ممکن","بود","79", "ممکن","نیست","76", "پیش","از","82", "پیش","در","79",
            "پیش","به","76", "اگر","به","82", "اگر","در","79", "اگر","کسی","76", "تو","را","82",
            "تو","در","79", "تو","از","76", "استفاده","از","82", "استفاده","کنند","79", "استفاده","کرد","76",
            "امام","حسین","82", "امام","زمان","79", "امام","را","76", "بسیاری","از","82", "بسیاری","را","79",
            "بسیاری","در","76", "کشور","را","82", "کشور","در","79", "کشور","به","76", "حالی","که","82",
            "حالی","است","79", "حالی","به","76", "چه","کسی","82", "چه","در","79", "چه","کسانی","76",
            "زده","بود","82", "زده","است","79", "زده","باشد","76", "اسلامی","ایران","82", "اسلامی","را","79",
            "اسلامی","در","76", "بار","دیگر","82", "بار","در","79", "بار","به","76", "بوده","است","82",
            "بوده","که","79", "بوده","باشد","76", "شد","که","82", "شد","تا","79", "شد","در","76"
    };

    // Turkish next-word seeds: everyday phrases only.
    private static final String[] TR_BIGRAMS = {
            "iyi","günler","95", "iyi","akşamlar","95", "iyi","geceler","95",
            "teşekkür","ederim","98", "teşekkür","ederiz","90", "çok","teşekkürler","92", "çok","teşekkür","90",
            "çok","güzel","85", "çok","iyi","82", "hoş","geldin","95", "hoş","geldiniz","92", "hoşça","kal","95",
            "geçmiş","olsun","98", "kolay","gelsin","98", "doğum","günün","92", "mutlu","yıllar","90",
            "ne","zaman","80", "ne","oldu","80", "ne","kadar","78", "nasıl","gidiyor","85", "bir","şey","85",
            "her","şey","85", "hiçbir","şey","88", "seni","seviyorum","95", "görüşmek","üzere","98",
            "afiyet","olsun","98", "kendine","iyi","90", "iyi","bak","80", "rica","ederim","95", "sağ","ol","92",
            "tamam","mı","70", "var","mı","70", "değil","mi","72",
            "ben","de","85", "sen","de","80", "çok","özledim","88", "seni","özledim","90", "yeni","yılın","85",
            "kutlu","olsun","88", "bayramın","kutlu","85", "bir","dakika","85", "biraz","sonra","85",
            "eve","geliyorum","80", "ne","yapıyorsun","92", "haber","ver","85", "beni","ara","88", "sorun","yok","90",
            "hayırlı","olsun","88", "iyi","şanslar","90", "iyi","yolculuklar","88"
    };

    // Filipino next-word seeds: everyday phrases only.
    private static final String[] FIL_BIGRAMS = {
            "salamat","po","95", "maraming","salamat","98", "magandang","umaga","95", "magandang","gabi","92",
            "magandang","hapon","90", "mahal","kita","95", "ingat","ka","90", "ano","ba","80", "kumusta","ka","92",
            "sige","po","85", "oo","naman","80", "wala","pa","75", "hindi","ko","78", "nasaan","ka","85",
            "gusto","ko","82", "saan","ka","82", "kain","na","80", "pasensya","na","92",
            "walang","anuman","95",
            "salamat","sa","85", "sa","iyo","85", "ingat","kayo","85", "kumusta","po","85", "kumusta","na","85",
            "anong","oras","85", "papunta","na","88", "na","ako","85", "nandito","na","85", "sige","na","80",
            "tayo","na","85", "kain","tayo","80", "magandang","tanghali","85", "maligayang","kaarawan","95",
            "maligayang","pasko","92", "ayos","lang","88", "bagong","taon","92", "uwi","na","80", "na","kita","85",
            "ingat","lagi","80", "hindi","pa","80", "ginagawa","mo","88", "anong","ginagawa","85", "bahala","na","85",
            "ingat","po","85", "lang","ako","75", "kita","tayo","85", "tayo","mamaya","80", "ano","na","75",
            "ikaw","na","75", "ako","na","75"
    };

    // Bangla next-word seeds: everyday phrases only, so a word shows after the space from the start.
    private static final String[] BN_BIGRAMS = {
            "আমি","ভালো","90", "ভালো","আছি","92", "আমিও","ভালো","90", "খুব","ভালো","85",
            "কেমন","আছেন","92", "তুমি","কেমন","88", "আপনি","কেমন","88",
            "শুভ","সকাল","95", "শুভ","রাত্রি","90", "শুভ","জন্মদিন","92", "শুভ","নববর্ষ","88",
            "ধন্যবাদ","আপনাকে","90", "অনেক","ধন্যবাদ","95", "তোমাকে","ভালোবাসি","95",
            "আল্লাহ","হাফেজ","95", "ঠিক","আছে","95", "সমস্যা","নেই","90", "দেখা","হবে","88",
            "আমার","নাম","80", "নাম","কি","75",
            "কি","করছেন","88", "কোথায়","আছেন","88", "আমি","আসছি","85", "একটু","পরে","85", "পরে","কথা","85",
            "কথা","হবে","85", "ভালো","থেকো","90", "ভালো","থাকবেন","85", "কি","খবর","88", "শুভ","কামনা","88",
            "অনেক","অনেক","85", "অনেক","ভালোবাসা","85", "ক্ষমা","করবেন","80", "কোনো","সমস্যা","80",
            "বাসায়","আছি","80", "আমি","বাসায়","80", "রাস্তায়","আছি","80", "আমি","রাস্তায়","75",
            "চিন্তা","করো","85", "করো","না","85", "সবাই","ভালো","80", "ভালো","লাগলো","80", "আবার","দেখা","80",
            "জন্মদিনের","শুভেচ্ছা","92", "শুভেচ্ছা","রইল","80", "খুব","সুন্দর","85", "একটু","অপেক্ষা","80",
            "অপেক্ষা","করুন","85", "তুমি","কোথায়","85", "আমি","জানি","80"
    };

    private void addBnBigrams() {
        for (int i = 0; i + 2 < BN_BIGRAMS.length; i += 3) {
            String prev = fold(BN_BIGRAMS[i]);
            Map<String, Integer> m = baseBnBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseBnBigrams.put(prev, m); }
            if (!m.containsKey(BN_BIGRAMS[i + 1])) m.put(BN_BIGRAMS[i + 1], Integer.parseInt(BN_BIGRAMS[i + 2]));
        }
    }

    // Italian next-word seeds: everyday phrases only.
    private static final String[] IT_BIGRAMS = {
            "buona","giornata","95", "buona","notte","95", "buona","sera","92", "buon","compleanno","95",
            "buon","appetito","95", "buon","Natale","90", "grazie","mille","98", "grazie","tante","88",
            "ti","voglio","88", "voglio","bene","90", "ti","amo","92", "come","stai","95", "a","dopo","88",
            "a","domani","90", "a","presto","90", "va","bene","95", "di","niente","85", "per","favore","95",
            "non","lo","80", "non","so","85", "un","po'","90", "che","cosa","80", "tutto","bene","88",
            "in","bocca","85", "bocca","al","88", "al","lupo","92", "ci","vediamo","92", "mi","dispiace","90",
            "fa","niente","80", "buon","lavoro","88",
            "buon","viaggio","88", "buona","fortuna","88", "buone","feste","85", "buon","anno","88", "come","va","92",
            "sto","bene","90", "dove","sei","90", "che","fai","88", "a","casa","80", "sto","arrivando","85",
            "nessun","problema","90", "di","nuovo","80", "un","bacio","85", "un","abbraccio","85",
            "ci","sentiamo","88", "sentiamo","dopo","80", "mi","manchi","90", "molto","bene","85", "grazie","a","75",
            "sono","a","75"
    };

    // Malay next-word seeds: everyday phrases only.
    private static final String[] MS_BIGRAMS = {
            "terima","kasih","98", "selamat","pagi","95", "selamat","malam","95", "selamat","datang","90",
            "selamat","hari","88", "hari","jadi","88", "apa","khabar","95", "khabar","baik","88",
            "saya","sayang","80", "sayang","awak","85", "jumpa","lagi","92", "sama","sama","90",
            "tak","apa","88", "boleh","tak","85", "tidak","apa","80", "jaga","diri","90",
            "minta","maaf","95", "insya","Allah","95", "selamat","jalan","85", "kat","mana","85",
            "macam","mana","88", "pukul","berapa","85", "berapa","harga","80", "jom","makan","88",
            "selamat","tinggal","88", "selamat","petang","88", "hari","raya","92", "maaf","zahir","85",
            "zahir","batin","90", "kasih","banyak","85", "saya","cinta","80", "cinta","awak","85", "rindu","awak","88",
            "awak","di","80", "di","mana","88", "dalam","perjalanan","85", "sekejap","lagi","85",
            "tunggu","sekejap","85", "tak","tahu","85", "tak","ada","80", "ada","apa","80", "buat","apa","85",
            "dah","makan","85", "semoga","berjaya","90", "cepat","sembuh","88", "nanti","malam","80",
            "esok","pagi","80", "jumpa","esok","85", "tak","boleh","75", "selamat","tahun","85"
    };

    // Polish next-word seeds: everyday phrases only.
    private static final String[] PL_BIGRAMS = {
            "dzień","dobry","98", "dobry","wieczór","92", "dziękuję","bardzo","95",
            "bardzo","dziękuję","90", "wszystkiego","najlepszego","98", "na","razie","92", "do","zobaczenia","95",
            "co","słychać","95", "nie","wiem","90", "w","porządku","92", "kocham","cię","95", "jak","się","90",
            "się","masz","92", "wesołych","świąt","95", "szczęśliwego","nowego","92", "nowego","roku","95",
            "przepraszam","bardzo","80", "nie","ma","80", "ma","sprawy","85", "proszę","bardzo","88",
            "dobrej","nocy","92", "miłego","dnia","95", "miłego","wieczoru","90",
            "na","pewno","88", "nie","martw","85", "martw","się","92", "trzymaj","się","92", "o","której","85",
            "która","godzina","88", "ile","kosztuje","85", "po","prostu","85", "z","powrotem","85",
            "co","robisz","90", "gdzie","jesteś","90", "jestem","w","80", "w","domu","85", "w","drodze","85",
            "zaraz","będę","88", "do","jutra","92", "dobrze","dziękuję","85", "u","mnie","80",
            "wszystko","dobrze","88", "nie","szkodzi","85", "szczęśliwej","podróży","85", "dobranoc","kochanie","80",
            "tęsknię","za","85", "za","tobą","88", "na","zdrowie","88", "mam","nadzieję","88", "nic","nie","75"
    };

    // Dutch next-word seeds: everyday phrases only.
    private static final String[] NL_BIGRAMS = {
            "goede","morgen","95", "goedemorgen","allemaal","80", "goed","zo","85", "dank","je","98",
            "je","wel","90", "dank","u","90", "hoe","gaat","95", "gaat","het","95", "het","goed","85",
            "tot","zo","92", "tot","straks","92", "tot","morgen","92", "fijne","dag","95",
            "fijn","weekend","95", "prettig","weekend","88", "welterusten","schat","70", "ik","hou","85",
            "hou","van","95", "van","je","80", "gefeliciteerd","met","95", "met","je","85",
            "fijne","feestdagen","92", "vrolijk","kerstfeest","95", "gelukkig","nieuwjaar","95",
            "geen","probleem","92", "geen","idee","88", "weet","ik","80", "ik","weet","80",
            "niet","meer","70", "wat","doe","80", "doe","je","85", "waar","ben","85", "ben","je","85",
            "hoe","laat","88", "eet","smakelijk","92", "veel","succes","95", "veel","plezier","95",
            "beterschap","en","60", "succes","morgen","70", "even","kijken","85", "maakt","niet","90",
            "niet","uit","90", "in","ieder","80", "ieder","geval","95", "op","tijd","80",
            "slaap","lekker","92", "tot","ziens","92", "fijne","avond","88", "ik","kom","80", "kom","eraan","85"
    };

    // Ukrainian next-word seeds: everyday phrases only.
    private static final String[] UK_BIGRAMS = {
            "доброго","ранку","95", "добрий","день","95", "добрий","вечір","95", "на","добраніч","80",
            "дуже","дякую","95", "будь","ласка","98", "як","справи","95", "все","добре","90",
            "до","зустрічі","92", "до","побачення","90", "з","днем","95", "днем","народження","98",
            "з","новим","88", "новим","роком","95", "я","тебе","88", "тебе","люблю","92",
            "немає","проблем","88", "не","знаю","85", "що","робиш","85", "де","ти","85",
            "гарного","дня","95", "слава","Україні","95", "героям","слава","95",
            "добре","дякую","85", "вибач","будь","80", "на","жаль","90", "без","проблем","88",
            "що","ти","80", "як","ти","88", "я","вдома","80", "на","роботі","80", "вже","їду","85",
            "скоро","буду","88", "дякую","за","85", "все","буде","88", "буде","добре","90", "бережи","себе","90",
            "гарних","вихідних","88", "з","святом","88", "веселих","свят","88", "щасливої","дороги","85",
            "сумую","за","85", "за","тобою","88", "напиши","мені","85", "подзвони","мені","90",
            "нічого","страшного","85", "що","сталося","85", "до","завтра","92", "гарного","вечора","85",
            "ти","де","75"
    };

    // Romanian next-word seeds: everyday phrases only.
    private static final String[] RO_BIGRAMS = {
            "bună","ziua","98", "bună","dimineața","95", "bună","seara","95", "noapte","bună","95",
            "ce","faci","95", "ce","mai","88", "mai","faci","85", "mulțumesc","mult","95",
            "mulțumesc","frumos","90", "cu","plăcere","92", "te","rog","95", "vă","rog","92",
            "la","mulți","95", "mulți","ani","98", "te","iubesc","95", "pe","curând","92",
            "pe","mâine","90", "ne","vedem","92", "o","zi","85", "zi","bună","88", "nicio","problemă","92",
            "sărbători","fericite","95", "crăciun","fericit","95", "an","nou","92", "poftă","bună","95",
            "multă","baftă","90", "succes","mâine","70", "sunt","bine","85", "e","bine","80",
            "nu","știu","88", "nu","mai","80", "unde","ești","88", "cum","ești","85", "îmi","pare","92",
            "pare","rău","95", "nu","contează","80", "imediat","vin","80", "vin","acum","75",
            "pe","drum","85", "sunt","pe","75", "ajung","imediat","80", "dor","de","85", "de","tine","88",
            "ai","grijă","90", "grijă","de","85", "drum","bun","92", "o","seară","80", "seară","bună","85",
            "mult","noroc","85", "la","revedere","92"
    };

    // Czech next-word seeds: everyday phrases only.
    private static final String[] CS_BIGRAMS = {
            "dobrý","den","98", "dobré","ráno","95", "dobrý","večer","95", "dobrou","noc","95",
            "jak","se","92", "se","máš","90", "jak","jsi","80", "děkuji","moc","92", "děkuju","moc","92",
            "moc","děkuji","90", "není","zač","95", "prosím","tě","85", "mám","tě","88", "tě","rád","90",
            "tě","ráda","88", "všechno","nejlepší","95", "veselé","vánoce","95", "šťastný","nový","95",
            "nový","rok","95", "dobrou","chuť","95", "hodně","štěstí","95", "brzy","se","85",
            "uvidíme","se","92", "zatím","ahoj","80", "nevím","co","80", "kde","jsi","88",
            "co","děláš","90", "to","je","85", "je","mi","80", "mi","líto","95", "nic","se","80",
            "nestalo","se","70", "za","chvíli","85", "na","shledanou","90", "v","pořádku","92",
            "jsem","doma","75", "jdu","domů","80",
            "jsem","na","75", "na","cestě","85", "budu","tam","85", "za","hodinu","80", "mám","se","85",
            "se","dobře","85", "mi","chybíš","90", "šťastnou","cestu","88", "dobrý","nápad","75", "to","nevadí","85",
            "díky","moc","90", "ozvi","se","88", "zavolej","mi","88"
    };

    // Catalan next-word seeds: everyday phrases only.
    private static final String[] CA_BIGRAMS = {
            "bon","dia","98", "bona","nit","95", "bona","tarda","95", "com","estàs","92",
            "com","va","88", "molt","bé","90", "moltes","gràcies","98", "de","res","90",
            "si","us","85", "us","plau","95", "fins","ara","88", "fins","demà","92", "fins","aviat","88",
            "bon","viatge","80", "què","fas","90", "on","ets","88", "no","ho","80", "ho","sé","90",
            "ho","sento","92", "em","sap","80", "sap","greu","95", "per","què","80",
            "a","reveure","88", "bon","profit","92", "feliç","aniversari","95", "bones","festes","92",
            "bon","Nadal","90", "bon","any","85", "molta","sort","92", "una","abraçada","85",
            "estic","bé","80", "a","casa","80", "et","trobo","70", "trobo","a","60", "a","faltar","85",
            "bon","cap","88", "cap","de","85", "de","setmana","85", "fins","després","85", "estic","a","80",
            "de","camí","80", "on","estàs","88", "què","tal","92", "cap","problema","88", "no","passa","85",
            "passa","res","85", "ens","veiem","90", "bona","sort","88", "molt","bona","75", "a","punt","75"
    };

    // Greek next-word seeds: everyday phrases only.
    private static final String[] EL_BIGRAMS = {
            "καλή","σου","90", "καλή","νύχτα","95", "καλό","βράδυ","95", "καλό","μεσημέρι","85", "καλή","τύχη","90",
            "χρόνια","πολλά","98", "σε","αγαπώ","92", "τι","κάνεις","95", "τι","κάνετε","88",
            "πού","είσαι","92", "τα","λέμε","95", "εντάξει","τότε","70", "ευχαριστώ","πολύ","98", "πολύ","ωραία","88",
            "να","προσέχεις","85", "περαστικά","σου","88", "καλώς","ήρθες","95",
            "καλώς","ορίσατε","88", "έρχομαι","τώρα","85", "θα","σε","80", "σε","παίρνω","85", "μου","λείπεις","90",
            "με","συγχωρείς","88", "δεν","πειράζει","92", "κανένα","πρόβλημα","92", "καλή","χρονιά","90", "όλα","καλά","92",
            "τι","γίνεται","92", "πώς","είσαι","92", "είμαι","καλά","90", "καλά","είμαι","85", "εσύ","τι","80",
            "θα","έρθω","85", "σε","λίγο","90", "είμαι","σπίτι","80", "στο","σπίτι","85", "στο","δρόμο","85",
            "καλό","ταξίδι","92", "καλή","επιτυχία","92", "καλή","εβδομάδα","90", "καλό","σαββατοκύριακο","90",
            "καλά","Χριστούγεννα","90", "μου","έλειψες","85", "πάρε","με","88", "στείλε","μου","85", "να","είσαι","80",
            "είσαι","καλά","85", "ευχαριστώ","για","80", "για","όλα","80", "καλησπέρα","σας","80"
    };

    // Vietnamese next-word seeds: everyday phrases that are not one word in the list.
    private static final String[] VI_BIGRAMS = {
            "xin","chào","95", "cảm","ơn","98", "chào","bạn","90", "chào","buổi","88", "buổi","sáng","92", "buổi","tối","88",
            "chúc","ngủ","90", "ngủ","ngon","95", "chúc","mừng","92", "mừng","sinh","85", "sinh","nhật","95", "bạn","khỏe","88",
            "khỏe","không","88", "không","sao","92", "không","có","85", "tôi","là","85", "tôi","không","82", "anh","yêu","88",
            "yêu","em","95", "em","yêu","85", "nhớ","em","85", "đang","làm","88", "làm","gì","92", "ở","đâu","92",
            "đi","đâu","85", "ăn","cơm","88", "rất","vui","88", "được","rồi","90", "xong","rồi","85", "hẹn","gặp","92",
            "gặp","lại","92", "một","chút","80", "bao","giờ","85", "bao","nhiêu","92", "năm","mới","88", "có","thể","92"
    };

    private void addViBigrams() {
        for (int i = 0; i + 2 < VI_BIGRAMS.length; i += 3) {
            String prev = fold(VI_BIGRAMS[i]);
            Map<String, Integer> m = baseViBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseViBigrams.put(prev, m); }
            m.put(VI_BIGRAMS[i + 1], Integer.parseInt(VI_BIGRAMS[i + 2]));
        }
    }

    private void addElBigrams() {
        for (int i = 0; i + 2 < EL_BIGRAMS.length; i += 3) {
            String prev = fold(EL_BIGRAMS[i]);
            Map<String, Integer> m = baseElBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseElBigrams.put(prev, m); }
            m.put(EL_BIGRAMS[i + 1], Integer.parseInt(EL_BIGRAMS[i + 2]));
        }
    }

    // Swedish next-word seeds: everyday phrases only.
    private static final String[] SV_BIGRAMS = {
            "god","morgon","98", "god","natt","95", "god","jul","92", "gott","nytt","92", "nytt","år","95",
            "hur","mår","95", "mår","du","95", "tack","så","95", "så","mycket","90", "vi","ses","95",
            "ses","imorgon","85", "ha","det","88", "det","bra","85", "jag","älskar","85", "älskar","dig","98",
            "grattis","på","95", "på","födelsedagen","90", "ingen","fara","92", "ursäkta","mig","92",
            "vad","gör","90", "gör","du","90", "var","är","85", "är","du","85", "jag","vet","85",
            "vet","inte","90", "trevlig","helg","95", "bra","dag","80", "glad","påsk","90",
            "lycka","till","98", "hej","då","92", "välkommen","hem","85", "tack","för","85",
            "förlåt","mig","80", "kram","på","80", "på","dig","80", "hörs","senare","80",
            "god","kväll","90", "ha","en","85", "en","bra","80", "trevlig","kväll","85", "jag","är","85",
            "är","hemma","80", "på","väg","90", "kommer","snart","85", "saknar","dig","90", "jag","saknar","85",
            "ring","mig","88", "ta","hand","85", "hand","om","85", "ingen","aning","85"
    };

    // Swahili next-word seeds: everyday phrases only.
    private static final String[] SW_BIGRAMS = {
            "habari","yako","95", "habari","za","90", "za","asubuhi","90", "asante","sana","98", "pole","sana","92",
            "sawa","sawa","80", "lala","salama","95", "safari","njema","92", "siku","njema","90", "usiku","mwema","92",
            "karibu","sana","90", "nakupenda","sana","92", "ninakupenda","sana","90", "tutaonana","kesho","88",
            "hakuna","matata","90", "mungu","akubariki","85", "heri","ya","85", "ya","kuzaliwa","88",
            "uko","wapi","90", "unafanya","nini","88", "niko","njiani","85", "nipo","nyumbani","80",
            "kwa","nini","80", "si","mbaya","80", "hongera","sana","92", "jambo","rafiki","70",
            "habari","gani","92", "nzuri","sana","85", "asante","kwa","85", "karibu","tena","85",
            "tutaonana","baadaye","88", "niko","nyumbani","85", "nipo","kazini","80", "uko","salama","85",
            "mimi","ni","80", "ni","mzima","80", "kesho","asubuhi","80", "ya","mwaka","85", "mwaka","mpya","92",
            "sikukuu","njema","88", "pole","kwa","80", "kwa","kazi","75", "nakupenda","pia","85", "jioni","njema","85",
            "mchana","mwema","85", "chakula","cha","80", "cha","jioni","75", "safari","salama","85",
            "nimefika","salama","85", "bado","sijui","75"
    };

    /** Adds {prev, next, weight} triples to a language's next-word seeds. */
    private void seedBigrams(Map<String, Map<String, Integer>> target, String[] triples) {
        for (int i = 0; i + 2 < triples.length; i += 3) {
            String prev = fold(triples[i]);
            Map<String, Integer> m = target.get(prev);
            if (m == null) { m = new HashMap<>(); target.put(prev, m); }
            m.put(triples[i + 1], Integer.parseInt(triples[i + 2]));
        }
    }

    // Spanish next-word seeds: everyday phrases only.
    private static final String[] ES_BIGRAMS = {
            "buenos","días","95", "buenas","noches","95", "buenas","tardes","92", "muchas","gracias","98",
            "gracias","por","85", "por","favor","98", "de","nada","95", "qué","tal","92", "cómo","estás","95",
            "estoy","bien","90", "muy","bien","92", "te","quiero","92", "te","amo","88", "lo","siento","92",
            "hasta","luego","92", "hasta","mañana","90", "feliz","cumpleaños","95", "feliz","Navidad","90",
            "buen","viaje","85", "no","sé","85", "no","pasa","75", "pasa","nada","80", "qué","pasa","85",
            "dónde","estás","90", "voy","a","85", "vamos","a","85", "nos","vemos","92", "ten","cuidado","85",
            "mucho","gusto","88", "un","beso","85", "un","abrazo","85", "me","gusta","85", "tengo","que","85",
            "creo","que","85", "todo","bien","88", "está","bien","90", "de","acuerdo","90", "sin","problema","85",
            "en","casa","80", "ahora","mismo","85", "más","tarde","85", "otra","vez","88", "buena","suerte","92",
            "te","extraño","88", "feliz","año","85", "año","nuevo","90", "qué","haces","85", "fin","de","80",
            "cada","día","80", "claro","que","80"
    };

    private void addEsBigrams() {
        seedBigrams(baseEsBigrams, ES_BIGRAMS);
    }

    // French next-word seeds: everyday phrases only.
    private static final String[] FR_BIGRAMS = {
            "bonne","nuit","95", "bonne","journée","95", "bonne","soirée","92", "bon","anniversaire","95",
            "bonne","année","90", "merci","beaucoup","98", "merci","pour","85", "de","rien","92", "ça","va","95",
            "comment","ça","90", "comment","allez","85", "allez","vous","85", "je","suis","90", "à","bientôt","95",
            "à","demain","92", "à","plus","80", "bonne","chance","90", "pas","de","80", "de","problème","75",
            "va","bien","88", "très","bien","92", "ne","sais","80", "sais","pas","85", "il","y","80", "y","a","85",
            "se","voit","80", "la","maison","80", "en","retard","75", "je","vais","85", "vais","bien","85",
            "bon","courage","90", "bon","appétit","88", "bonne","fête","80", "joyeux","Noël","92",
            "joyeux","anniversaire","92", "excuse","moi","88", "excusez","moi","85", "plus","tard","85",
            "de","suite","80", "pas","mal","80", "avec","plaisir","85", "gros","bisous","85", "et","toi","88",
            "et","vous","80", "il","fait","75", "fait","beau","75", "pour","toi","75", "on","se","75",
            "tout","va","80", "je","ne","80"
    };

    private void addFrBigrams() {
        seedBigrams(baseFrBigrams, FR_BIGRAMS);
    }

    // German next-word seeds: everyday phrases only.
    private static final String[] DE_BIGRAMS = {
            "guten","Morgen","95", "guten","Tag","92", "guten","Abend","92", "gute","Nacht","95", "vielen","Dank","98",
            "danke","schön","92", "danke","sehr","85", "bitte","schön","85", "wie","geht","92", "geht","es","88",
            "mir","geht","80", "geht","gut","85", "alles","gut","92", "alles","klar","92", "bis","bald","95",
            "bis","morgen","92", "bis","später","90", "schönes","Wochenende","92", "alles","Gute","92",
            "herzlichen","Glückwunsch","95", "frohe","Weihnachten","92", "neues","Jahr","90", "ich","bin","90",
            "ich","habe","88", "ich","liebe","85", "liebe","dich","90", "hab","dich","85", "dich","lieb","85",
            "kein","Problem","92", "keine","Ahnung","88", "tut","mir","90", "mir","leid","92", "wo","bist","92",
            "bist","du","92", "was","machst","88", "machst","du","90", "gute","Besserung","90", "viel","Glück","92",
            "viel","Spaß","90", "na","klar","85", "weiß","nicht","85", "zu","Hause","88", "nach","Hause","90",
            "gleich","da","85", "bis","dann","88", "pass","auf","88", "auf","dich","80", "gern","geschehen","85",
            "ich","weiß","80", "es","geht","80"
    };

    private void addDeBigrams() {
        seedBigrams(baseDeBigrams, DE_BIGRAMS);
    }

    // Russian next-word seeds: everyday phrases only.
    private static final String[] RU_BIGRAMS = {
            "доброе","утро","95", "добрый","день","92", "добрый","вечер","92", "спокойной","ночи","95",
            "большое","спасибо","98", "спасибо","большое","90", "как","дела","98", "у","меня","85",
            "всё","хорошо","92", "очень","хорошо","88", "я","тебя","90", "тебя","люблю","95", "люблю","тебя","92",
            "с","днём","90", "днём","рождения","98", "с","новым","90", "новым","годом","98", "до","встречи","92",
            "до","завтра","92", "не","знаю","88", "я","не","80", "где","ты","92", "что","делаешь","90",
            "как","ты","90", "ничего","страшного","88", "без","проблем","90", "извини","пожалуйста","85",
            "спасибо","за","85", "скоро","буду","88", "я","дома","80", "на","работе","80", "уже","еду","85",
            "хорошего","дня","92", "береги","себя","90", "приятного","аппетита","92", "всего","хорошего","90",
            "с","праздником","88", "очень","рад","80", "тебя","видеть","80", "что","случилось","85", "в","смысле","75",
            "напиши","мне","85", "позвони","мне","90", "ты","где","80", "удачи","тебе","80", "рад","тебя","75",
            "я","скучаю","85", "скучаю","по","85", "по","тебе","85", "всё","в","70"
    };

    private void addRuBigrams() {
        seedBigrams(baseRuBigrams, RU_BIGRAMS);
    }

    // Portuguese (Portugal) next-word seeds: everyday phrases only.
    private static final String[] PT_BIGRAMS = {
            "bom","dia","98", "boa","tarde","95", "boa","noite","98", "muito","obrigado","95", "muito","obrigada","92",
            "obrigado","por","85", "por","favor","98", "de","nada","95", "tudo","bem","98", "tudo","bom","90",
            "como","estás","90", "estás","bem","85", "estou","bem","88", "muito","bem","90", "até","logo","92",
            "até","amanhã","92", "até","já","88", "feliz","aniversário","95", "feliz","Natal","92", "feliz","ano","85",
            "ano","novo","92", "boa","sorte","92", "boa","viagem","88", "sem","problema","88", "com","certeza","92",
            "não","sei","88", "eu","não","80", "onde","estás","88", "está","bem","85", "o","que","75",
            "que","foi","75", "estou","a","80", "a","chegar","85", "um","abraço","88", "um","beijinho","88",
            "fica","bem","85", "tem","um","80", "um","ótimo","80", "ótimo","dia","85", "de","novo","85",
            "agora","mesmo","85", "mais","tarde","85", "tenho","saudades","85", "com","saudades","80",
            "bom","fim","80", "fim","de","80", "de","semana","80", "então","e","70", "e","tu","85", "amo","te","80"
    };

    private void addPtBigrams() {
        seedBigrams(basePtBigrams, PT_BIGRAMS);
    }

    // Portuguese (Brazil) next-word seeds: everyday phrases only.
    private static final String[] PTBR_BIGRAMS = {
            "bom","dia","98", "boa","tarde","95", "boa","noite","98", "muito","obrigado","95", "muito","obrigada","92",
            "obrigado","por","85", "por","favor","98", "de","nada","95", "tudo","bem","98", "tudo","bom","90",
            "como","vai","88", "como","você","85", "te","amo","95", "eu","te","85", "estou","bem","88",
            "muito","bem","90", "até","logo","92", "até","amanhã","92", "até","mais","88", "feliz","aniversário","95",
            "feliz","Natal","92", "feliz","ano","85", "ano","novo","92", "boa","sorte","92", "boa","viagem","88",
            "sem","problema","88", "com","certeza","92", "não","sei","88", "eu","não","80", "onde","você","85",
            "você","está","85", "está","bem","85", "o","que","75", "que","foi","75", "estou","chegando","85",
            "um","abraço","88", "um","beijo","88", "fica","bem","85", "se","cuida","90", "tenha","um","80",
            "um","ótimo","80", "ótimo","dia","85", "de","novo","85", "agora","mesmo","85", "mais","tarde","85",
            "me","liga","88", "saudade","de","80", "estou","com","80", "com","saudade","85", "beijo","grande","80"
    };

    private void addPtBrBigrams() {
        seedBigrams(basePtBrBigrams, PTBR_BIGRAMS);
    }

    // Indonesian next-word seeds: everyday phrases only.
    private static final String[] ID_BIGRAMS = {
            "selamat","pagi","98", "selamat","siang","92", "selamat","sore","92", "selamat","malam","95",
            "selamat","ulang","90", "ulang","tahun","98", "terima","kasih","98", "kasih","banyak","88",
            "sama","sama","85", "apa","kabar","98", "kabar","baik","92", "aku","sayang","85", "sayang","kamu","92",
            "aku","cinta","85", "cinta","kamu","90", "hati","hati","88", "sampai","jumpa","92", "sampai","nanti","85",
            "jumpa","lagi","88", "tidak","apa","85", "apa","apa","85", "tidak","tahu","85", "di","mana","90",
            "kamu","di","85", "lagi","apa","85", "sedang","apa","80", "sudah","makan","85", "selamat","datang","92",
            "semoga","sukses","90", "cepat","sembuh","92", "semoga","cepat","80", "hari","ini","85",
            "besok","pagi","80", "mohon","maaf","92", "maaf","ya","85", "tunggu","sebentar","88",
            "dalam","perjalanan","85", "sebentar","lagi","88", "nanti","malam","85", "selamat","tahun","85",
            "tahun","baru","92", "jaga","diri","88", "ada","apa","85", "bagaimana","kabar","85",
            "selamat","tidur","85", "baik","baik","80", "aku","lagi","80", "lagi","di","75", "di","rumah","85",
            "sampai","ketemu","85"
    };

    private void addIdBigrams() {
        seedBigrams(baseIdBigrams, ID_BIGRAMS);
    }

    private void addSwBigrams() {
        for (int i = 0; i + 2 < SW_BIGRAMS.length; i += 3) {
            String prev = fold(SW_BIGRAMS[i]);
            Map<String, Integer> m = baseSwBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseSwBigrams.put(prev, m); }
            m.put(SW_BIGRAMS[i + 1], Integer.parseInt(SW_BIGRAMS[i + 2]));
        }
    }

    private void addSvBigrams() {
        for (int i = 0; i + 2 < SV_BIGRAMS.length; i += 3) {
            String prev = fold(SV_BIGRAMS[i]);
            Map<String, Integer> m = baseSvBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseSvBigrams.put(prev, m); }
            m.put(SV_BIGRAMS[i + 1], Integer.parseInt(SV_BIGRAMS[i + 2]));
        }
    }

    private void addCaBigrams() {
        for (int i = 0; i + 2 < CA_BIGRAMS.length; i += 3) {
            String prev = fold(CA_BIGRAMS[i]);
            Map<String, Integer> m = baseCaBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseCaBigrams.put(prev, m); }
            m.put(CA_BIGRAMS[i + 1], Integer.parseInt(CA_BIGRAMS[i + 2]));
        }
    }

    private void addCsBigrams() {
        for (int i = 0; i + 2 < CS_BIGRAMS.length; i += 3) {
            String prev = fold(CS_BIGRAMS[i]);
            Map<String, Integer> m = baseCsBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseCsBigrams.put(prev, m); }
            m.put(CS_BIGRAMS[i + 1], Integer.parseInt(CS_BIGRAMS[i + 2]));
        }
    }

    private void addRoBigrams() {
        for (int i = 0; i + 2 < RO_BIGRAMS.length; i += 3) {
            String prev = fold(RO_BIGRAMS[i]);
            Map<String, Integer> m = baseRoBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseRoBigrams.put(prev, m); }
            m.put(RO_BIGRAMS[i + 1], Integer.parseInt(RO_BIGRAMS[i + 2]));
        }
    }

    private void addUkBigrams() {
        for (int i = 0; i + 2 < UK_BIGRAMS.length; i += 3) {
            String prev = fold(UK_BIGRAMS[i]);
            Map<String, Integer> m = baseUkBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseUkBigrams.put(prev, m); }
            m.put(UK_BIGRAMS[i + 1], Integer.parseInt(UK_BIGRAMS[i + 2]));
        }
    }

    private void addNlBigrams() {
        for (int i = 0; i + 2 < NL_BIGRAMS.length; i += 3) {
            String prev = fold(NL_BIGRAMS[i]);
            Map<String, Integer> m = baseNlBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseNlBigrams.put(prev, m); }
            m.put(NL_BIGRAMS[i + 1], Integer.parseInt(NL_BIGRAMS[i + 2]));
        }
    }

    private void addPlBigrams() {
        for (int i = 0; i + 2 < PL_BIGRAMS.length; i += 3) {
            String prev = fold(PL_BIGRAMS[i]);
            Map<String, Integer> m = basePlBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); basePlBigrams.put(prev, m); }
            m.put(PL_BIGRAMS[i + 1], Integer.parseInt(PL_BIGRAMS[i + 2]));
        }
    }

    private void addMsBigrams() {
        for (int i = 0; i + 2 < MS_BIGRAMS.length; i += 3) {
            String prev = fold(MS_BIGRAMS[i]);
            Map<String, Integer> m = baseMsBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseMsBigrams.put(prev, m); }
            m.put(MS_BIGRAMS[i + 1], Integer.parseInt(MS_BIGRAMS[i + 2]));
        }
    }

    private void addItBigrams() {
        for (int i = 0; i + 2 < IT_BIGRAMS.length; i += 3) {
            String prev = fold(IT_BIGRAMS[i]);
            Map<String, Integer> m = baseItBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseItBigrams.put(prev, m); }
            m.put(IT_BIGRAMS[i + 1], Integer.parseInt(IT_BIGRAMS[i + 2]));
        }
    }

    private void addFilBigrams() {
        for (int i = 0; i + 2 < FIL_BIGRAMS.length; i += 3) {
            String prev = fold(FIL_BIGRAMS[i]);
            Map<String, Integer> m = baseFilBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseFilBigrams.put(prev, m); }
            m.put(FIL_BIGRAMS[i + 1], Integer.parseInt(FIL_BIGRAMS[i + 2]));
        }
    }

    private void addTrBigrams() {
        for (int i = 0; i + 2 < TR_BIGRAMS.length; i += 3) {
            String prev = fold(TR_BIGRAMS[i]);
            Map<String, Integer> m = baseTrBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseTrBigrams.put(prev, m); }
            m.put(TR_BIGRAMS[i + 1], Integer.parseInt(TR_BIGRAMS[i + 2]));
        }
    }

    private void addFaBigrams() {
        for (int i = 0; i + 2 < FA_BIGRAMS.length; i += 3) {
            String prev = fold(FA_BIGRAMS[i]);
            Map<String, Integer> m = baseFaBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseFaBigrams.put(prev, m); }
            m.put(FA_BIGRAMS[i + 1], Integer.parseInt(FA_BIGRAMS[i + 2]));
        }
    }

    private void addUrBigrams() {
        for (int i = 0; i + 2 < UR_BIGRAMS.length; i += 3) {
            String prev = fold(UR_BIGRAMS[i]);
            Map<String, Integer> m = baseUrBigrams.get(prev);
            if (m == null) { m = new HashMap<>(); baseUrBigrams.put(prev, m); }
            m.put(UR_BIGRAMS[i + 1], Integer.parseInt(UR_BIGRAMS[i + 2]));
        }
    }

    private void addHiWord(String w, int weight) { baseHiWords.put(w, weight); }

    private void addHiBigram(String prev, String next, int weight) {
        prev = fold(prev);
        Map<String, Integer> m = baseHiBigrams.get(prev);
        if (m == null) { m = new HashMap<>(); baseHiBigrams.put(prev, m); }
        m.put(next, weight);
    }

    private void addArWord(String w, int weight) { baseArWords.put(w, weight); }
    private void addEnWord(String w, int weight) { baseEnWords.put(w, weight); }

    private void addArBigram(String prev, String next, int weight) {
        prev = fold(prev);
        Map<String, Integer> m = baseArBigrams.get(prev);
        if (m == null) { m = new HashMap<>(); baseArBigrams.put(prev, m); }
        m.put(next, weight);
    }

    private void addEnBigram(String prev, String next, int weight) {
        prev = fold(prev);
        Map<String, Integer> m = baseEnBigrams.get(prev);
        if (m == null) { m = new HashMap<>(); baseEnBigrams.put(prev, m); }
        m.put(next, weight);
    }

    private String normalize(String word) {
        if (word == null) return "";
        String t = word.trim();

        if (t.indexOf('@') > 0) {
            return EMAIL_EDGE_PUNCT.matcher(t).replaceAll("");
        }
        return ALL_PUNCT.matcher(t).replaceAll("");
    }

    private static final java.util.Set<String> COMMON_TLDS = new java.util.HashSet<>(Arrays.asList(
            "com", "net", "org", "edu", "gov", "mil", "int", "info", "biz", "name", "pro",
            "io", "co", "me", "app", "dev", "xyz", "online", "site", "tech", "cloud", "ai", "store", "shop"));
    private static final java.util.Set<String> TYPO_DOMAINS = new java.util.HashSet<>(Arrays.asList(
            "gmial.com", "gmai.com", "gmail.con", "gmail.cm", "gmail.co", "gmail.om", "gmaill.com", "gamil.com",
            "gnail.com", "gmal.com", "gmail.vom", "gmail.xom", "hotmial.com", "hotmal.com", "hotmail.con",
            "hotmail.cm", "yaho.com", "yahooo.com", "yahoo.con", "outlok.com", "outllook.com", "outlook.con",
            "iclod.com", "icoud.com", "icloud.con"));

    static boolean looksLikeEmail(String w) {
        if (w == null || w.length() > 64 || w.indexOf('@') < 1) return false;
        if (!w.matches("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")) return false;
        int at = w.indexOf('@');
        String local = w.substring(0, at);
        String domain = w.substring(at + 1).toLowerCase(Locale.ROOT);
        if (local.startsWith(".") || local.endsWith(".") || local.contains("..")) return false;
        if (domain.startsWith(".") || domain.startsWith("-") || domain.contains("..") || domain.contains(".-") || domain.contains("-.")) return false;
        if (TYPO_DOMAINS.contains(domain)) return false;
        String tld = domain.substring(domain.lastIndexOf('.') + 1);
        return tld.length() == 2 || COMMON_TLDS.contains(tld);
    }

    public synchronized void reloadFromStorage() {
        if (!ready) return;
        loadLearned();
    }

    public void learnWordAndTransition(String currentWordRaw, String previousWordRaw, boolean isArabic) {
        learnWordAndTransition(currentWordRaw, previousWordRaw, "", isArabic);
    }

    public void learnWordAndTransition(String currentWordRaw, String previousWordRaw, String previousWord2Raw, boolean isArabic) {
        learnWordAndTransition(currentWordRaw, previousWordRaw, previousWord2Raw, isArabic, true);
    }

    /** {@code sentenceStart}: the word began a sentence (or its case is unknown), so its first
     *  letter isn't counted toward how the word is usually written. */
    public void learnWordAndTransition(String currentWordRaw, String previousWordRaw, String previousWord2Raw,
                                       boolean isArabic, boolean sentenceStart) {
        learnWordAndTransition(currentWordRaw, previousWordRaw, previousWord2Raw, isArabic, sentenceStart, false);
    }

    /** {@code manual}: typed in the word-training box, so it is saved even when automatic
     *  learning is off (never in incognito mode). */
    public synchronized boolean learnWordAndTransition(String currentWordRaw, String previousWordRaw, String previousWord2Raw,
                                                    boolean isArabic, boolean sentenceStart, boolean manual) {
        if (!ready) return false;
        if (!learningAllowed || (!manual && !keyboardPrefs.isAutoLearnEnabled()) || keyboardPrefs.isIncognitoMode()) return false;
        String curr = normalize(currentWordRaw);
        if (!isLearnable(curr)) return false;
        // Never store a word under a language whose writing system it isn't in.
        if (!scriptOk(curr, isArabic)) return false;
        // Urdu-only letters never belong to an untagged Arabic word.
        if (isArabic && hasUrduOnlyLetters(curr)) return false;

        String existing = findExistingKey(curr);
        String key = existing != null ? existing : curr;
        boolean wasKnown = learnedWords.containsKey(key);
        int oldCount = wasKnown ? learnedWords.get(key) : 0;
        learnedWords.put(key, oldCount + 1);
        learnedWordDay.put(key, today());
        changedWords.add(key);
        for (Map<String, Boolean> offered : offeredByLanguage.values()) offered.remove(key);
        tagLatinWord(key, isArabic, wasKnown);
        if (!sentenceStart && !isArabic) {
            int[] c = LearnedCase.count(learnedWordCase.get(key), curr);
            if (c != null) learnedWordCase.put(key, c);
        }
        if (existing == null) {

            String kf = fold(key);
            List<String> list = learnedByFold.get(kf);
            if (list == null) {
                list = new ArrayList<>(1);
                learnedByFold.put(kf, list);
            }
            list.add(key);
        }

        String prev = normalize(previousWordRaw);
        if (isLearnable(prev)) {
            String prevKey = fold(prev);
            Map<String, Integer> transitions = learnedBigrams.get(prevKey);
            if (transitions == null) {
                transitions = new HashMap<>();
                learnedBigrams.put(prevKey, transitions);
            }
            String nextKey = key;
            for (String k : transitions.keySet()) {
                if (fold(k).equals(fold(curr))) { nextKey = k; break; }
            }
            int oldTrans = transitions.containsKey(nextKey) ? transitions.get(nextKey) : 0;
            transitions.put(nextKey, oldTrans + 1);
            if (oldTrans == 0) setDay(learnedBigramDay, prevKey, nextKey, today());
            pruneTransitions(transitions);
            changedNext.add(prevKey);

            String prev2 = normalize(previousWord2Raw);
            if (isLearnable(prev2)) {
                String triKey = fold(prev2) + "\u001F" + prevKey;
                Map<String, Integer> triTransitions = learnedTrigrams.get(triKey);
                if (triTransitions == null) {
                    if (learnedTrigrams.size() >= 1500) evictWeakestTrigram();
                    triTransitions = new HashMap<>();
                    learnedTrigrams.put(triKey, triTransitions);
                }
                String triNextKey = key;
                for (String k : triTransitions.keySet()) {
                    if (fold(k).equals(fold(curr))) { triNextKey = k; break; }
                }
                int oldTri = triTransitions.containsKey(triNextKey) ? triTransitions.get(triNextKey) : 0;
                triTransitions.put(triNextKey, oldTri + 1);
                if (oldTri == 0) setDay(learnedTrigramDay, triKey, triNextKey, today());
                pruneTransitions(triTransitions);
                changedNextAfterTwo.add(triKey);
            }
        }
        pruneWords();
        pruneBigrams();
        scheduleSave();
        return true;
    }

    private static void setDay(Map<String, Map<String, Integer>> days, String before, String word, int day) {
        Map<String, Integer> row = days.get(before);
        if (row == null) {
            row = new HashMap<>();
            days.put(before, row);
        }
        row.put(word, day);
    }

    private void evictWeakestTrigram() {
        String weakestKey = null;
        int weakestTotal = Integer.MAX_VALUE;
        for (Map.Entry<String, Map<String, Integer>> e : learnedTrigrams.entrySet()) {
            int total = 0;
            for (int v : e.getValue().values()) total += v;
            if (total < weakestTotal) {
                weakestTotal = total;
                weakestKey = e.getKey();
            }
        }
        if (weakestKey == null) return;
        learnedTrigrams.remove(weakestKey);
        changedNextAfterTwo.add(weakestKey);
    }

    private void pruneTransitions(Map<String, Integer> t) {
        if (t.size() <= 32) return;
        String minKey = null; int min = Integer.MAX_VALUE;
        for (Map.Entry<String, Integer> e : t.entrySet()) {
            if (e.getValue() < min) { min = e.getValue(); minKey = e.getKey(); }
        }
        if (minKey != null) t.remove(minKey);
    }

    // Up to 10,000 learned words (as docs/FEATURES.md says); past that the least-used are dropped,
    // down to 9,000, so the trim runs rarely.
    private static final int MAX_LEARNED_WORDS = 10000;
    private static final int TRIM_LEARNED_WORDS_TO = 9000;
    // Words that have learned next words. Without a limit this list only ever grew, making the
    // saved data (rewritten on every save) bigger over months. The weakest are dropped first.
    private static final int MAX_BIGRAM_WORDS = 12000;
    private static final int TRIM_BIGRAM_WORDS_TO = 9000;

    private void pruneBigrams() {
        if (learnedBigrams.size() <= MAX_BIGRAM_WORDS) return;
        final Map<String, Integer> totals = new HashMap<>();
        for (Map.Entry<String, Map<String, Integer>> e : learnedBigrams.entrySet()) {
            int total = 0;
            for (int v : e.getValue().values()) total += v;
            totals.put(e.getKey(), total);
        }
        List<String> keys = new ArrayList<>(totals.keySet());
        Collections.sort(keys, (x, y) -> Integer.compare(totals.get(y), totals.get(x)));
        for (int i = TRIM_BIGRAM_WORDS_TO; i < keys.size(); i++) {
            learnedBigrams.remove(keys.get(i));
            changedNext.add(keys.get(i));
        }
    }

    private void pruneWords() {
        if (learnedWords.size() <= MAX_LEARNED_WORDS) return;
        List<Map.Entry<String, Integer>> list = new ArrayList<>(learnedWords.entrySet());
        // The most typed stay; among words typed as often, the ones typed last.
        Collections.sort(list, (x, y) -> {
            int c = Integer.compare(y.getValue(), x.getValue());
            return c != 0 ? c : Integer.compare(learnedWordDay.getOrDefault(y.getKey(), 0), learnedWordDay.getOrDefault(x.getKey(), 0));
        });
        Map<String, Integer> keep = new HashMap<>();
        for (int i = 0; i < TRIM_LEARNED_WORDS_TO && i < list.size(); i++) keep.put(list.get(i).getKey(), list.get(i).getValue());
        for (int i = TRIM_LEARNED_WORDS_TO; i < list.size(); i++) changedWords.add(list.get(i).getKey());
        learnedWords.clear();
        learnedWords.putAll(keep);
        learnedWordLatinTag.keySet().retainAll(keep.keySet());
        learnedWordCase.keySet().retainAll(keep.keySet());
        learnedWordDay.keySet().retainAll(keep.keySet());
        rebuildLearnedIndex();
    }

    private static boolean hasUrduOnlyLetters(String t) {
        for (int i = 0; i < t.length(); i++) {
            if ("\u0679\u0688\u0691\u06BA\u06D2\u06BE\u06C1\u06AF\u0686\u067E\u06A9\u06CC\u0698".indexOf(t.charAt(i)) >= 0) return true;
        }
        return false;
    }

    /** Training sentence typed in the settings screen (no keyboard mode there): each word is
     *  learned under the language its writing system belongs to, and only if that language is
     *  the active one, so Arabic and Urdu (same script) and the Latin languages never mix.
     *  Saved even with automatic learning off. Returns how many words were saved. */
    public synchronized int learnFullSentence(String sentence) {
        if (sentence == null || !ready) return 0;
        boolean urduSentence = hasUrduOnlyLetters(sentence);
        // Persian shares those letters (پ چ ژ ک گ ی), so a Persian sentence is learned while Persian is active.
        if (urduSentence && !latinIsUrdu && !latinIsFarsi) return 0;
        String[] rawTokens = sentence.trim().split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (String r : rawTokens) {
            String n = normalize(r);
            if (!n.isEmpty()) tokens.add(n);
        }
        int saved = 0;
        for (int i = 0; i < tokens.size(); i++) {
            String curr = tokens.get(i);
            String prev = i > 0 ? tokens.get(i - 1) : "";
            boolean arabicScript = scriptOf(curr) == SC_ARABIC;
            if (learnWordAndTransition(curr, prev, "", arabicScript && !urduSentence && !latinIsFarsi, true, true)) saved++;
        }
        return saved;
    }

    /** Save button of the settings training field. bkey already learned each word as it was typed,
     *  in the language it was typed in, so saved words are only reinforced and keep their languages;
     *  a word not saved yet (the last one, with no space after it) is learned under langCode, the
     *  language the keyboard was typing in. Saved even with automatic learning off. Returns how
     *  many words were saved. */
    public synchronized int learnTrainingSentence(String sentence, String langCode) {
        if (sentence == null || !ready || langCode == null) return 0;
        String before = activeLangCode;
        setActiveLatinLanguage(langCode);
        boolean arabic = KeyboardPreferences.LANG_AR.equals(langCode);
        String[] rawTokens = sentence.trim().split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (String r : rawTokens) {
            String n = normalize(r);
            if (!n.isEmpty()) tokens.add(n);
        }
        int saved = 0;
        keepKnownTags = true;
        try {
            for (int i = 0; i < tokens.size(); i++) {
                String prev = i > 0 ? tokens.get(i - 1) : "";
                String prev2 = i > 1 ? tokens.get(i - 2) : "";
                if (learnWordAndTransition(tokens.get(i), prev, prev2, arabic, true, true)) saved++;
            }
        } finally {
            keepKnownTags = false;
            setActiveLatinLanguage(before);
        }
        return saved;
    }

    public synchronized void learnFullSentence(String sentence, boolean arabicMode) {
        if (sentence == null || !ready) return;
        String[] rawTokens = sentence.trim().split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (String r : rawTokens) {
            String n = normalize(r);
            if (!n.isEmpty()) tokens.add(n);
        }
        for (int i = 0; i < tokens.size(); i++) {
            String curr = tokens.get(i);
            String prev = i > 0 ? tokens.get(i - 1) : "";
            // Learn under the language that is actually active; words in another writing system
            // are skipped (learnWordAndTransition also refuses them).
            learnWordAndTransition(curr, prev, arabicMode);
        }
    }

    public List<String> getThreeSuggestions(String currentPrefixRaw, String lastCompletedWordRaw, boolean isArabic) {
        return getThreeSuggestions(currentPrefixRaw, lastCompletedWordRaw, "", isArabic);
    }

    // The next-best words after the three slots (best first), from the last getThreeSuggestions
    // call: only "words above the letters" uses them, to fill a key when two of the three
    // share the same next letter.
    private List<String> lastExtras = Collections.emptyList();
    private static final int MAX_EXTRAS = 14;

    /** A saved email address shows once this many characters are typed. */
    private static final int EMAIL_AFTER_CHARS = 5;

    /** The field asks for an email address. */
    private volatile boolean emailField = false;

    public void setEmailField(boolean email) {
        emailField = email;
    }

    private void keepExtras(List<String> ranked) {
        lastExtras = ranked == null ? Collections.<String>emptyList()
                : new ArrayList<>(ranked.subList(0, Math.min(MAX_EXTRAS, ranked.size())));
    }

    /** The touches of the word being suggested for, while the bar is worked out; null when not known. */
    private TapProximity barTaps = null;

    /** The same, knowing where each letter was touched (for a letter hit instead of the space). */
    public synchronized List<List<String>> getSuggestionsWithExtras(String currentPrefixRaw, String lastCompletedWordRaw,
                                                                    String lastCompletedWord2Raw, boolean isArabic, TapProximity touches) {
        barTaps = touches;
        try {
            return getSuggestionsWithExtras(currentPrefixRaw, lastCompletedWordRaw, lastCompletedWord2Raw, isArabic);
        } finally {
            barTaps = null;
        }
    }

    /** The three slots and, after them, the next-best words: [slots, extras]. */
    public synchronized List<List<String>> getSuggestionsWithExtras(String currentPrefixRaw, String lastCompletedWordRaw,
                                                                    String lastCompletedWord2Raw, boolean isArabic) {
        List<String> three = getThreeSuggestions(currentPrefixRaw, lastCompletedWordRaw, lastCompletedWord2Raw, isArabic);
        return Arrays.asList(three, new ArrayList<>(lastExtras));
    }

    public synchronized List<String> getThreeSuggestions(String currentPrefixRaw, String lastCompletedWordRaw, String lastCompletedWord2Raw, boolean isArabic) {
        lastExtras = Collections.emptyList();
        List<String> a = singleLanguageSuggestions(currentPrefixRaw, lastCompletedWordRaw, lastCompletedWord2Raw, isArabic);
        final String partner = usablePartner(isArabic);
        if (partner == null) return a;
        final List<String> extrasA = lastExtras;
        final String before = activeLangCode;
        final String prev = normalize(lastCompletedWordRaw);
        final String prev2 = normalize(lastCompletedWord2Raw);
        int aOwn = ownLevel(prev), aOwn2 = ownLevel(prev2);
        boolean aNext = hasNextWords(prev);
        List<String> b;
        int bOwn, bOwn2;
        boolean bNext;
        setActiveLatinLanguage(partner);
        try {
            b = singleLanguageSuggestions(currentPrefixRaw, lastCompletedWordRaw, lastCompletedWord2Raw, false);
            bOwn = ownLevel(prev);
            bOwn2 = ownLevel(prev2);
            bNext = hasNextWords(prev);
        } finally {
            setActiveLatinLanguage(before);
        }
        // Which language the previous word belongs to: the one that knows it better. A word of both
        // ("the", "main") goes with the word before it; at the start of a sentence, with the
        // language that has next words for it. A word of neither list counts for both.
        boolean aKnowsPrev = !prev.isEmpty() && aOwn >= bOwn;
        boolean bKnowsPrev = !prev.isEmpty() && bOwn >= aOwn;
        if (aOwn == bOwn && aOwn > 0) {
            if (aOwn2 != bOwn2) { aKnowsPrev = aOwn2 > bOwn2; bKnowsPrev = !aKnowsPrev; }
            else if (prev2.isEmpty() && bNext && !aNext) aKnowsPrev = false;
        }
        List<String> both = new ArrayList<>(extrasA);
        both.addAll(lastExtras);
        keepExtras(both);
        return Multilingual.mergeSlots(a, b, normalize(currentPrefixRaw), aKnowsPrev, bKnowsPrev);
    }

    // ---- Typing in two languages (optional) ----
    // The second language of the pair: its words are suggested too, and a word of it is never
    // auto-corrected. Only between two Latin-script languages; null when off.
    private volatile String partnerLang;

    public void setPartnerLanguage(String code) {
        partnerLang = code;
        if (ready && code != null && !loadedLangs.contains(code)) {
            final String lang = code;
            Thread t = new Thread(() -> loadLanguage(lang), "bkey-dict-load");
            t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            t.start();
        }
    }

    /** The partner language when it can be used right now, else null. */
    private String usablePartner(boolean isArabic) {
        String partner = partnerLang;
        String act = activeLangCode;
        if (partner == null || isArabic || act == null || partner.equals(act)) return null;
        if (!Multilingual.isEligible(partner) || !Multilingual.isEligible(act)) return null;
        if (!loadedLangs.contains(partner)) return null;
        return partner;
    }

    /**
     * How well the active language knows a word: 2 in its main list, 1 only among its extra words,
     * 0 not at all (isTrustedWord cannot tell: some languages count as known in every other).
     */
    private int ownLevel(String w) {
        if (w.isEmpty()) return 0;
        return currentLatinByFold().containsKey(foldTyped(w)) ? 2 : isExtraWord(w, false) ? 1 : 0;
    }

    private boolean hasNextWords(String prev) {
        return !prev.isEmpty() && currentLatinBigrams().containsKey(fold(prev));
    }

    /** True when the word is a known word of the partner language (it must not be auto-corrected). */
    private boolean knownInPartner(String word) {
        final String partner = usablePartner(false);
        if (partner == null || word == null || word.isEmpty()) return false;
        final String before = activeLangCode;
        setActiveLatinLanguage(partner);
        try {
            return isTrustedWord(word) || isExtraWord(word, false);
        } finally {
            setActiveLatinLanguage(before);
        }
    }

    /** The words of the second language near the typed one, most likely first; empty when it is off. */
    private List<NearMiss> partnerNearMisses(String wordLower) {
        final String partner = usablePartner(false);
        if (partner == null) return Collections.emptyList();
        final String before = activeLangCode;
        setActiveLatinLanguage(partner);
        try {
            return nearMisses(wordLower);
        } finally {
            setActiveLatinLanguage(before);
        }
    }

    private List<String> singleLanguageSuggestions(String currentPrefixRaw, String lastCompletedWordRaw, String lastCompletedWord2Raw, boolean isArabic) {
        if (!ready) return placeholderSlots(isArabic);
        if (store.revision() > seenRevision) loadLearned();   // saved elsewhere (the settings screen)
        String prefix = normalize(currentPrefixRaw);
        String lastWord = normalize(lastCompletedWordRaw);
        // A pasted link, a number or a run of symbols is not a word to complete or to offer back
        // as a suggestion (it would also let a swipe replace it). Saved shortcuts still work.
        // Checked on the raw text: normalize() strips the ":" and "." that give a link away.
        if (!prefix.isEmpty() && looksLikeLinkOrHasNoLetters(currentPrefixRaw == null ? "" : currentPrefixRaw.trim())
                && (keyboardPrefs == null || keyboardPrefs.findShortcutExpansion(prefix) == null)) {
            return Arrays.asList("", "", "");
        }
        if (!isArabic && (latinIsFrench || latinIsItalian || latinIsCatalan) && !noSlotPadding) {
            // "l'hom" -> "l'homme" (Italian "l'acq" -> "l'acqua", Catalan "d'aqu" -> "d'aquí"): when
            // no word starts with the whole thing, suggest for the word after the apostrophe and
            // keep the elision in front.
            String[] el = latinIsItalian ? splitItalianElision(prefix)
                    : latinIsCatalan ? splitCatalanElision(prefix) : splitFrenchElision(prefix);
            if (el != null && !el[1].isEmpty() && !hasWordStartingWith(fold(prefix.replace('\u2019', '\'')))) {
                List<String> inner;
                noSlotPadding = true;
                try {
                    inner = getThreeSuggestions(el[1], lastCompletedWordRaw, lastCompletedWord2Raw, false);
                } finally {
                    noSlotPadding = false;
                }
                List<String> out = new ArrayList<>(inner.size());
                for (String sug : inner) out.add(sug == null || sug.isEmpty() ? "" : el[0] + sug);
                return out;
            }
        }
        Map<String, Integer> baseWords = isArabic ? baseArWords : currentLatinWords();
        Map<String, Map<String, Integer>> baseBigrams = isArabic ? baseArBigrams : currentLatinBigrams();

        final Map<String, Integer> scored = new HashMap<>();

        if (!prefix.isEmpty()) {
            String prefixLower = isArabic ? fold(prefix) : foldTyped(prefix);

            String exactShortcutExpansion = keyboardPrefs.findShortcutExpansion(prefix);
            if (exactShortcutExpansion != null && !exactShortcutExpansion.isEmpty()) {
                scored.put(exactShortcutExpansion, 999999);
            }

            if (!lastWord.isEmpty()) {
                String prevKey = fold(lastWord);
                Map<String, Integer> lNext = personalOff() ? null : learnedBigrams.get(prevKey);
                if (lNext == null && !personalOff()) lNext = learnedBigrams.get(lastWord);
                if (lNext != null) {
                    for (Map.Entry<String, Integer> e : lNext.entrySet()) {
                        String nw = e.getKey();
                        if (fold(nw).startsWith(prefixLower) && !nw.equals(prefix) && isTrustedWord(nw)
                                && learnedAllowed(nw, isArabic)
                                && !(prefixLower.length() < 3 && nw.indexOf('@') >= 0)) {
                            int cur = scored.containsKey(nw) ? scored.get(nw) : 0;
                            scored.put(nw, cur + e.getValue() * 60 + 250);
                        }
                    }
                }
                Map<String, Integer> bNext = baseBigrams.get(prevKey);
                if (bNext != null) {
                    for (Map.Entry<String, Integer> e : bNext.entrySet()) {
                        String nw = e.getKey();
                        if ((fold(nw).startsWith(prefixLower) || (latinIsVietnamese && !isArabic && vietnameseStart(nw, prefixLower)))
                                && !nw.equals(prefix)) {
                            int cur = scored.containsKey(nw) ? scored.get(nw) : 0;
                            scored.put(nw, cur + e.getValue() * 3);
                        }
                    }
                }
            }

            String prefixUpperBound = prefixLower + "￿";
            final Map<String, Boolean> offered = offeredIn(isArabic);
            for (List<String> candidates : (personalOff() ? java.util.Collections.<List<String>>emptyList() : learnedByFold.subMap(prefixLower, prefixUpperBound).values())) {
                for (String w : candidates) {
                    if (!mayOffer(offered, w, isArabic)) continue;
                    if (prefixLower.length() < EMAIL_AFTER_CHARS && w.indexOf('@') >= 0) continue;
                    Integer cnt = learnedWords.get(w);
                    if (cnt == null) continue;
                    int cur = scored.containsKey(w) ? scored.get(w) : 0;
                    scored.put(w, cur + cnt * 40 + 200);
                }
            }

            if (!personalOff()) {
                // The phone's dictionary words of this language (or of every language).
                String lang = isArabic ? KeyboardPreferences.LANG_AR : activeLangCode;
                String lang2 = lang == null ? "" : (lang.indexOf('_') > 0 ? lang.substring(0, lang.indexOf('_')) : lang);
                for (String[] pw : phoneWords) {
                    if (!pw[2].isEmpty() && !pw[2].equals(lang2)) continue;
                    if (!pw[1].startsWith(prefixLower) || pw[0].equals(prefix)) continue;
                    int cur = scored.containsKey(pw[0]) ? scored.get(pw[0]) : 0;
                    scored.put(pw[0], cur + 240);
                }
            }

            java.util.TreeMap<String, List<String>> baseByFold = isArabic ? baseArByFold : currentLatinByFold();
            addTopBaseCandidates(baseByFold.subMap(prefixLower, prefixUpperBound).values(), baseWords, scored);
            if (!isArabic && latinIsEnIn) {
                String prevFold = lastWord.isEmpty() ? "" : fold(lastWord);
                String prev2Fold = normalize(lastCompletedWord2Raw);
                if (!prev2Fold.isEmpty()) prev2Fold = fold(prev2Fold);
                String[] ctxNext = IndianRomanContext.nextWordsFor(prevFold);
                if (ctxNext != null) {
                    for (int ci = 0; ci < ctxNext.length; ci++) {
                        String nw = ctxNext[ci];
                        if (nw.startsWith(prefixLower) && !nw.equals(prefix)) {
                            int cur = scored.containsKey(nw) ? scored.get(nw) : 0;
                            scored.put(nw, cur + 180 - ci * 15);
                        }
                    }
                }
                int activeFlavor = IndianRomanContext.detectFlavor(prevFold, prev2Fold);
                if (activeFlavor != IndianRomanContext.FLAVOR_NONE && !scored.isEmpty()) {
                    for (Map.Entry<String, Integer> e : scored.entrySet()) {
                        int boost = IndianRomanContext.flavorBoost(activeFlavor, fold(e.getKey()));
                        if (boost > 0) e.setValue(e.getValue() + boost);
                    }
                }
            }
            java.util.TreeMap<String, List<String>> bareIdx = isArabic ? null : currentBareIndex();
            if (bareIdx != null && bareForm(prefixLower).equals(prefixLower)) {
                // Accented words reached by typing without the accents; the ones the line above
                // already saw (same start as typed) are skipped so they are not counted twice.
                List<List<String>> extra = new ArrayList<>();
                for (List<String> forms : bareIdx.subMap(prefixLower, prefixUpperBound).values()) {
                    List<String> keep = null;
                    for (String w : forms) {
                        if (fold(w).startsWith(prefixLower)) continue;
                        if (keep == null) keep = new ArrayList<>();
                        keep.add(w);
                    }
                    if (keep != null) extra.add(keep);
                }
                if (!extra.isEmpty()) addTopBaseCandidates(extra, baseWords, scored);
            } else if (latinIsVietnamese && !isArabic) {
                // Some marks typed, the tone not yet or on the vowel before ("tiê", "tí" for "tiếng").
                String start = VietnameseTelex.toneless(prefixLower);
                List<List<String>> extra = new ArrayList<>();
                for (List<String> forms : baseViByToneless.subMap(start, start + "\uFFFF").values()) {
                    List<String> keep = new ArrayList<>();
                    for (String w : forms) {
                        String folded = fold(w);
                        if (!folded.startsWith(prefixLower) && vietnameseStart(folded, prefixLower)) keep.add(w);
                    }
                    if (!keep.isEmpty()) extra.add(keep);
                }
                if (!extra.isEmpty()) addTopBaseCandidates(extra, baseWords, scored);
            }

            boolean onlyLacksMarks = false;
            if (latinIsVietnamese && !isArabic) {
                // The word may be complete and only lack its marks: "to" for "tớ" before "tối".
                for (Map.Entry<String, Integer> e : scored.entrySet()) {
                    if (e.getKey().length() != prefixLower.length()) continue;
                    e.setValue(e.getValue() + VI_SAME_LETTERS_BONUS);
                    onlyLacksMarks = true;
                }
            }

            boolean hadCompletions = !scored.isEmpty();
            if (!hadCompletions && !isArabic && exactShortcutExpansion == null && prefixLower.length() >= 5) {
                String compound = WordSplit.splitCompoundWord(prefix, w -> {
                    Integer baseScore = baseWords.get(w);
                    if (baseScore != null && baseScore > 0) return baseScore;
                    if (!personalOff()) {
                        List<String> learnedForms = learnedByFold.get(w);
                        if (learnedForms != null) {
                            for (String lf : learnedForms) {
                                Integer lc = learnedWords.get(lf);
                                if (lc != null && lc > 0 && isTrustedWord(lf)) {
                                    return lc * 40 + 300;
                                }
                            }
                        }
                    }
                    return 0;
                });
                if (compound != null && !compound.equalsIgnoreCase(prefix)) {
                    scored.put(compound, 500000);
                }
            }
            if (scored.isEmpty() && prefixLower.length() >= 3) {
                if (!personalOff()) collectNearMissCandidates(prefixLower, learnedByFold, learnedWords, scored, 30, !isArabic);
                if (scored.isEmpty()) {
                    collectNearMissCandidates(prefixLower, baseByFold, baseWords, scored, 1);
                }
            }

            if (scored.isEmpty() && prefixLower.length() >= 3) collectNearWords(prefixLower, isArabic, scored);

            List<String> sorted = sortKeysByScoreDesc(scored);
            keepExtras(sorted);

            // "snoop" is a word of its own: a saved address that starts with it waits at the side,
            // and takes the middle once the letters are no word ("snoopt") or in an email field.
            String sideEmail = null;
            if (!emailField && !sorted.isEmpty() && sorted.get(0).indexOf('@') > 0 && baseWords.containsKey(prefixLower)) {
                sideEmail = sorted.get(0);
                List<String> words = new ArrayList<>();
                for (String w : sorted) if (w.indexOf('@') < 0) words.add(w);
                sorted = words;
            }

            List<String> ordered = new ArrayList<>();
            String prefixFolded = isArabic ? fold(prefix) : foldTyped(prefix);
            if (!sorted.isEmpty()) ordered.add(sorted.get(0));

            if (hadCompletions && !onlyLacksMarks) {
                String fix = findInlineFix(prefix, prefixLower, isArabic);
                if (fix != null && (ordered.isEmpty() || !fold(fix).equals(fold(ordered.get(0))))) {
                    ordered.add(fix);
                }
            }
            boolean prefixIsTop = !sorted.isEmpty() && fold(sorted.get(0)).equals(prefixFolded);
            if (!prefixIsTop) ordered.add(prefix);
            // One word in two shapes ("Keyboard" as the user writes it, "keyboard") takes one slot.
            java.util.Set<String> shown = new java.util.HashSet<>();
            for (String w : ordered) shown.add(fold(w));
            for (int i = 1; i < sorted.size() && ordered.size() < 3; i++) {
                String w = sorted.get(i);
                if (!fold(w).equals(prefixFolded) && shown.add(fold(w))) ordered.add(w);
            }
            if (ordered.isEmpty()) ordered.add(prefix);
            if (!hadCompletions) {
                // "thisis" -> "this is": offered right after the word as typed, never put in on its own.
                String split = isArabic ? null : missingSpaceSplit(prefixLower);
                if (split == null) split = letterForSpaceSplit(prefixLower, isArabic);
                if (split != null) {
                    int at = ordered.indexOf(prefix);
                    ordered.add(Math.min(at < 0 ? 1 : at + 1, ordered.size()), split);
                }
            }
            if (!isArabic && currentLatinWords() == baseEnWords) {
                // A contraction typed without its apostrophe: "dont" -> "don't" goes in the middle
                // when the fix is a certain one (the same list space corrects with). A word that
                // can be meant as typed ("ill", "well", "its") keeps its place and the contraction
                // sits beside it ("I'll", "we'll"), and so does a top word the user taught.
                // Only the bar changes: space still corrects exactly as before.
                String contraction = contractionFor(prefixLower);
                if (contraction != null && !ordered.contains(contraction)) {
                    boolean certain = !EN_NOT_SURE.contains(prefixLower)
                            && contraction.equalsIgnoreCase(COMMON_EN_TYPOS.get(prefixLower));
                    boolean learnedTop = !ordered.isEmpty() && learnedWords.containsKey(ordered.get(0));
                    boolean keepTop = learnedTop || (!certain && isTrustedWord(prefix));
                    ordered.add(keepTop ? Math.min(1, ordered.size()) : 0, contraction);
                }
            }
            // A shortcut from the phone's dictionary offers its word next to the top one. It's
            // only a suggestion: findAutoCorrection never picks it, so space keeps what was typed.
            String target = phoneShortcutTarget(prefix);
            if (target != null && !ordered.contains(target)) ordered.add(Math.min(1, ordered.size()), target);
            if (sideEmail != null) ordered.add(Math.min(2, ordered.size()), sideEmail);
            return formatToThreeSlots(ordered, isArabic);
        } else if (!lastWord.isEmpty() && keyboardPrefs.isNextWordPredictionEnabled()) {
            String prevKey = fold(lastWord);
            String lastWord2 = normalize(lastCompletedWord2Raw);

            Map<String, Integer> bNext = baseBigrams.get(prevKey);
            Map<String, Integer> lNext = personalOff() ? null : learnedBigrams.get(prevKey);
            if (lNext == null && !personalOff()) lNext = learnedBigrams.get(lastWord);

            String bestTrigramWord = null;
            if (!lastWord2.isEmpty()) {
                String triKey = fold(lastWord2) + "\u001F" + prevKey;
                Map<String, Integer> triNext = personalOff() ? null : learnedTrigrams.get(triKey);
                if (triNext != null) {
                    int bestCount = -1;
                    for (Map.Entry<String, Integer> e : triNext.entrySet()) {
                        String nw = e.getKey();
                        if (!isTrustedWord(nw)) continue;
                        if (!learnedAllowed(nw, isArabic)) continue;
                        if (e.getValue() < SURE_AFTER && !isSureNext(nw, lNext, bNext)) continue;
                        int cur = scored.containsKey(nw) ? scored.get(nw) : 0;
                        scored.put(nw, cur + e.getValue() * 80 + 400);
                        if (e.getValue() > bestCount) {
                            bestCount = e.getValue();
                            bestTrigramWord = nw;
                        }
                    }
                }
            }

            if (lNext != null) {
                for (Map.Entry<String, Integer> e : lNext.entrySet()) {
                    String nw = e.getKey();
                    if (!isTrustedWord(nw)) continue;
                    if (!learnedAllowed(nw, isArabic)) continue;
                    if (!isSureNext(nw, lNext, bNext)) continue;
                    int cur = scored.containsKey(nw) ? scored.get(nw) : 0;
                    scored.put(nw, cur + e.getValue() * 40 + 200);
                }
            }
            if (bNext != null) {
                for (Map.Entry<String, Integer> e : bNext.entrySet()) {
                    String nw = e.getKey();
                    int cur = scored.containsKey(nw) ? scored.get(nw) : 0;
                    scored.put(nw, cur + e.getValue());
                }
            }
            if (!isArabic && latinIsEnIn) {
                String[] ctxNext = IndianRomanContext.nextWordsFor(prevKey);
                if (ctxNext != null) {
                    for (int ci = 0; ci < ctxNext.length; ci++) {
                        String nw = ctxNext[ci];
                        int cur = scored.containsKey(nw) ? scored.get(nw) : 0;
                        scored.put(nw, cur + 160 - ci * 20);
                    }
                }
            }

            if (bestTrigramWord != null) {
                Map<String, Integer> chain = learnedBigrams.get(fold(bestTrigramWord));
                if (chain != null && !chain.isEmpty()) {
                    String chainBestWord = null; int chainBestCount = -1;
                    for (Map.Entry<String, Integer> e : chain.entrySet()) {
                        if (e.getValue() > chainBestCount) { chainBestCount = e.getValue(); chainBestWord = e.getKey(); }
                    }
                    if (chainBestWord != null && chainBestCount >= 3 && isTrustedWord(chainBestWord)
                            && learnedAllowed(chainBestWord, isArabic)) {
                        String phrase = bestTrigramWord + " " + chainBestWord;
                        scored.put(phrase, 100000);
                    }
                }
            }

            List<String> sorted = sortKeysByScoreDesc(scored);
            keepExtras(sorted);
            return formatToThreeSlots(sorted, isArabic);
        }

        return formatToThreeSlots(Collections.<String>emptyList(), isArabic);
    }

    /** Whether a word may be offered after the one before it: typed there twice (once is often
     *  chance), or once where the bundled list has it too. */
    private static boolean isSureNext(String word, Map<String, Integer> learned, Map<String, Integer> bundled) {
        if (bundled != null && bundled.containsKey(word)) return true;
        Integer c = learned == null ? null : learned.get(word);
        return c != null && c >= SURE_AFTER;
    }

    /** Whether a Vietnamese word can still come from what is typed: the same letters, the marks and
     *  the tone typed so far matching and the ones not typed yet left open. */
    private static boolean vietnameseStart(String word, String typed) {
        String w = fold(word);
        if (w.length() < typed.length()) return false;
        int tone = VietnameseTelex.tone(typed);
        if (tone > 0 && tone != VietnameseTelex.tone(w)) return false;
        String wt = VietnameseTelex.toneless(w), tt = VietnameseTelex.toneless(typed);
        for (int i = 0; i < tt.length(); i++) {
            char a = tt.charAt(i), b = wt.charAt(i);
            if (a != b && a != VietnameseTelex.bare(b)) return false;
        }
        return true;
    }

    private void addTopBaseCandidates(Collection<List<String>> groups, Map<String, Integer> baseWords, Map<String, Integer> scored) {
        PriorityQueue<Map.Entry<String, Integer>> heap = new PriorityQueue<>(BASE_TOP_K + 1,
                (a, b) -> Integer.compare(a.getValue(), b.getValue()));
        for (List<String> candidates : groups) {
            for (String w : candidates) {
                Integer cnt = baseWords.get(w);
                if (cnt == null) continue;
                Integer existing = scored.get(w);
                int total = (existing != null ? existing : 0) + cnt;
                if (heap.size() < BASE_TOP_K) {
                    heap.add(new java.util.AbstractMap.SimpleEntry<>(w, total));
                } else if (total > heap.peek().getValue()) {
                    heap.poll();
                    heap.add(new java.util.AbstractMap.SimpleEntry<>(w, total));
                }
            }
        }
        for (Map.Entry<String, Integer> e : heap) scored.put(e.getKey(), e.getValue());
    }

    /** Tokens the user typed on purpose in a non-standard form: NASA, iPhone, @mentions, #tags,
     *  anything with digits or underscores. A single leading capital ("Teh" at a sentence start)
     *  is normal and does not protect the word. */
    static boolean isProtectedToken(String word) {
        if (word == null || word.isEmpty()) return false;
        char first = word.charAt(0);
        if (first == '#' || first == '@') return true;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (Character.isDigit(c) || c == '_') return true;
            if (i > 0 && Character.isUpperCase(c)) return true;
        }
        return false;
    }

    /** http(s)://..., www.... , or text with no letter at all (digits, symbols, emoji). */
    static boolean looksLikeLinkOrHasNoLetters(String w) {
        if (w == null || w.isEmpty()) return false;
        String lower = w.toLowerCase(Locale.ROOT);
        if (lower.contains("://") || lower.startsWith("www.")) return true;
        for (int i = 0; i < w.length(); ) {
            int cp = w.codePointAt(i);
            if (Character.isLetter(cp)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    public synchronized String findAutoCorrection(String wordRaw, boolean isArabic) {
        return findAutoCorrection(wordRaw, isArabic, false);
    }

    private static final Pattern FR_ELISION =
            Pattern.compile("^(?i)(jusqu|lorsqu|puisqu|quoiqu|quelqu|aujourd|qu|c|j|l|d|n|m|t|s)(['\u2019])(.*)$");

    /** French elision ("l'homme", "j'ai"): the part up to and including the apostrophe, and the
     *  word after it. Null when the word has no elision in front. */
    private static String[] splitFrenchElision(String w) {
        if (w == null) return null;
        java.util.regex.Matcher m = FR_ELISION.matcher(w);
        if (!m.matches()) return null;
        return new String[]{m.group(1) + m.group(2), m.group(3)};
    }

    private static final Pattern IT_ELISION =
            Pattern.compile("^(?i)(dell|dall|nell|sull|coll|all|quell|quest|nessun|qualcos|nient|anch|quand|gliel|bell|sant|com|cos|dov|dev|un|l|c|d|m|t|s|v|n)(['\u2019])(.*)$");

    /** Italian elision ("l'acqua", "dell'anno", "c'è"): the part up to and including the
     *  apostrophe, and the word after it. Null when the word has no elision in front. */
    private static String[] splitItalianElision(String w) {
        if (w == null) return null;
        java.util.regex.Matcher m = IT_ELISION.matcher(w);
        if (!m.matches()) return null;
        return new String[]{m.group(1) + m.group(2), m.group(3)};
    }

    private static final Pattern CA_ELISION =
            Pattern.compile("^(?i)(l|d|s|m|t|n)(['\u2019])(.*)$");

    /** Catalan apostrophe in front ("l'home", "d'aquí", "m'agrada"): the part up to and including
     *  the apostrophe, and the word after it. Null when the word has none in front. */
    private static String[] splitCatalanElision(String w) {
        if (w == null) return null;
        java.util.regex.Matcher m = CA_ELISION.matcher(w);
        if (!m.matches()) return null;
        return new String[]{m.group(1) + m.group(2), m.group(3)};
    }

    /** True when some dictionary or learned word starts with this folded prefix. */
    /**
     * The letters (folded) that can come right after the typed prefix in a dictionary word or a
     * learned word of the active language. Used for touches on the edge between two letter keys.
     * Null when the prefix is empty or is not a plain word (link, number, apostrophe...).
     */
    public synchronized java.util.Set<String> possibleNextLetters(String prefixRaw, boolean isArabic) {
        if (!ready || prefixRaw == null) return null;
        String raw = prefixRaw.trim();
        String p = normalize(raw);
        if (p.isEmpty() || p.length() != raw.length() || looksLikeLinkOrHasNoLetters(p)) return null;
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (!Character.isLetter(c) && Character.getType(c) != Character.NON_SPACING_MARK
                    && Character.getType(c) != Character.COMBINING_SPACING_MARK) return null;
        }
        String f = isArabic ? fold(p) : foldTyped(p);
        java.util.Set<String> out = new java.util.HashSet<>();
        collectNextLetters(isArabic ? baseArByFold : currentLatinByFold(), f, out);
        if (!personalOff()) collectNextLetters(learnedByFold, f, out);
        final String partner = usablePartner(isArabic);
        if (partner != null) {
            // Letters that continue a word of the second language count too.
            final String before = activeLangCode;
            setActiveLatinLanguage(partner);
            try {
                collectNextLetters(currentLatinByFold(), foldTyped(p), out);
            } finally {
                setActiveLatinLanguage(before);
            }
        }
        return out;
    }

    /** One typed letter folded the same way as the words in possibleNextLetters. */
    public String foldLetter(String letter, boolean isArabic) {
        return isArabic ? fold(letter) : foldTyped(letter);
    }

    private static void collectNextLetters(java.util.TreeMap<String, List<String>> m, String f, java.util.Set<String> out) {
        String k = m.ceilingKey(f);
        int guard = 0;
        while (k != null && k.startsWith(f) && guard++ < 400) {
            if (k.length() > f.length()) {
                int cp = k.codePointAt(f.length());
                out.add(new String(Character.toChars(cp)));
                k = m.ceilingKey(f + new String(Character.toChars(cp + 1)));
            } else {
                k = m.higherKey(k);
            }
        }
    }

    private boolean hasWordStartingWith(String foldedPrefix) {
        String k = currentLatinByFold().ceilingKey(foldedPrefix);
        if (k != null && k.startsWith(foldedPrefix)) return true;
        String l = learnedByFold.ceilingKey(foldedPrefix);
        return l != null && l.startsWith(foldedPrefix);
    }

    /** strong = also correct close calls (best candidate not clearly ahead of the runner-up). */
    /** Touches of the word being corrected (null when unknown), in the words' folded form. */
    private TapProximity taps;
    private String tapsWord;

    /**
     * As below, using where each letter was touched (LatinIME's proximity): a word one letter
     * away counts as a slip only when the finger landed near that letter's key, and the nearer
     * it landed the higher it ranks.
     */
    public synchronized String findAutoCorrection(String wordRaw, boolean isArabic, boolean strong, TapProximity touches) {
        return findAutoCorrection(wordRaw, isArabic, strong, touches, null);
    }

    /** The word before the one being corrected, for the call in progress (null when unknown). */
    private String correctionPrev;

    /**
     * As above, also weighing the word before it (LatinIME's PrevWordsInfo): among near
     * candidates, one the user often types after that word ranks higher ("letter form" ->
     * "from" when "letter from" is something they write).
     */
    public synchronized String findAutoCorrection(String wordRaw, boolean isArabic, boolean strong, TapProximity touches, String prevWordRaw) {
        correctionPrev = prevWordRaw == null || prevWordRaw.isEmpty() || personalOff() ? null : normalize(prevWordRaw);
        try {
            return findAutoCorrectionWithTaps(wordRaw, isArabic, strong, touches);
        } finally {
            correctionPrev = null;
        }
    }

    private String findAutoCorrectionWithTaps(String wordRaw, boolean isArabic, boolean strong, TapProximity touches) {
        taps = null;
        tapsWord = null;
        if (touches != null) {
            java.util.function.Function<String, String> f = l -> isArabic ? fold(l) : foldTyped(l);
            String w = touches.foldedWord(f);
            if (w != null) { taps = touches.bind(f); tapsWord = w; }
        }
        try {
            return findAutoCorrection(wordRaw, isArabic, strong);
        } finally {
            taps = null;
            tapsWord = null;
        }
    }

    public synchronized String findAutoCorrection(String wordRaw, boolean isArabic, boolean strong) {
        if (!ready) return null;
        if (isProtectedToken(wordRaw)) return null;
        String word = normalize(wordRaw);
        if (word.length() < 3) return null;
        // A word the user added to the phone's dictionary is never changed.
        if (isPhoneWord(word)) return null;
        // Typing in two languages: a real word of the second language is never changed.
        if (!isArabic && knownInPartner(word)) return null;
        if (!isArabic && (latinIsFrench || latinIsItalian || latinIsCatalan)) {
            // "c'est", "l'homme": a known word is left alone; otherwise only the word after the
            // apostrophe is corrected, and the elision in front is kept as typed.
            String[] el = latinIsItalian ? splitItalianElision(word)
                    : latinIsCatalan ? splitCatalanElision(word) : splitFrenchElision(word);
            if (el != null) {
                if (isTrustedWord(word.replace('\u2019', '\'')) || isTrustedWord(word)) return null;
                if (isExtraWord(word.replace('\u2019', '\''), false) || isExtraWord(word, false)) return null;
                if (el[1].length() < 3) return null;
                String inner = findAutoCorrection(el[1], false, strong);
                return inner == null ? null : el[0] + inner;
            }
        }
        String wordLower = isArabic ? fold(word) : foldTyped(word);
        String sure = isArabic ? COMMON_AR_TYPOS.get(wordLower)
                : latinIsUrdu ? COMMON_UR_TYPOS.get(wordLower)
                : (latinIsHindi ? COMMON_HI_TYPOS.get(wordLower)
                : latinIsFrench ? COMMON_FR_TYPOS.get(wordLower)
                : latinIsSpanish ? COMMON_ES_TYPOS.get(wordLower)
                : latinIsBangla ? BanglaTypos.get(wordLower)
                : latinIsRussian ? RussianTypos.get(wordLower)
                // German has its own certain-typo list: English fixes must never touch its words.
                : latinIsGerman ? GermanTypos.get(wordLower)
                // Persian has its own certain-typo list; the Arabic and English ones never apply.
                : latinIsFarsi ? FarsiTypos.get(wordLower)
                // Turkish has its own certain-typo list: English fixes must never touch its words.
                : latinIsTurkish ? TurkishTypos.get(wordLower)
                // Filipino: a short list of certain slips only (spellings vary on purpose: "kasi/kase",
                // "ngayon/ngaun"), and English fixes never apply.
                : latinIsFilipino ? FilipinoTypos.get(wordLower)
                // Italian has its own certain-typo list: English fixes must never touch its words.
                : latinIsItalian ? ItalianTypos.get(wordLower)
                // Malay has its own certain-typo list: English fixes must never touch its words.
                : latinIsMalay ? MalayTypos.get(wordLower)
                // Polish has its own certain-typo list: English fixes must never touch its words.
                : latinIsPolish ? PolishTypos.get(wordLower)
                // Dutch has its own certain-typo list: English fixes must never touch its words.
                : latinIsDutch ? DutchTypos.get(wordLower)
                // Romanian: only a checked word typed without its diacritics ("stiu" -> "știu").
                : latinIsRomanian ? RomanianTypos.get(wordLower)
                // Czech: only a checked word typed without its diacritics ("dekuji" -> "děkuji").
                : latinIsCzech ? CzechTypos.get(wordLower)
                // Catalan: only a checked word typed without its accent ("tambe" -> "també").
                : latinIsCatalan ? CatalanTypos.get(wordLower)
                // Swedish: only a checked word typed without its å ä ö ("varfor" -> "varför").
                : latinIsSwedish ? SwedishTypos.get(wordLower)
                // Hungarian: checked misspellings ("muszály" -> "muszáj") and words typed without their marks.
                : latinIsHungarian ? HungarianTypos.get(wordLower)
                // Swahili: only checked misspellings of everyday words ("ambyo" -> "ambayo").
                : latinIsSwahili ? SwahiliTypos.get(wordLower)
                // Ukrainian has its own certain-typo list: English fixes must never touch its words.
                : latinIsUkrainian ? UkrainianTypos.get(wordLower)
                // Greek: only a checked everyday word typed without its tonos ("ευχαριστω" -> "ευχαριστώ").
                : latinIsGreek ? GreekTypos.get(wordLower)
                // Vietnamese: only a misplaced or missing mark that leaves one word ("nguời" -> "người").
                : latinIsVietnamese ? VietnameseTypos.get(wordLower)
                // Hinglish has no fixed spelling, so no list; English fixes must never touch its words.
                : latinIsHinglish ? null
                // Indonesian has its own certain-typo list: English fixes must never touch its words.
                : latinIsIndonesian ? IndonesianTypos.get(wordLower)
                // Portuguese: only a word typed without its accents ("nao" -> "não"); English fixes never apply.
                : (latinIsPortugal || latinIsBrazil) ? PortugueseTypos.get(wordLower, latinIsBrazil)
                : latinIsEnIn ? (baseEnInByFold.containsKey(wordLower) || EN_NOT_SURE.contains(wordLower) ? null : COMMON_EN_TYPOS.get(wordLower))
                : (EN_NOT_SURE.contains(wordLower) ? null : COMMON_EN_TYPOS.get(wordLower)));
        if (sure != null) return isArabic ? sure : latinIsTurkish ? matchCaseTurkish(word, sure) : matchCase(word, sure);
        if (isTrustedWord(word)) return null;
        // A common word of the language that the main list lacks is not a mistake.
        if (isExtraWord(word, isArabic)) return null;
        if (!isArabic) {
            // A slip onto a neighbouring key in one of the language's everyday words.
            Map<String, String> slips = keySlips.get(activeLatinTag());
            String slip = slips != null ? slips.get(wordLower) : null;
            if (slip != null) return latinIsTurkish ? matchCaseTurkish(word, slip) : matchCase(word, slip);
        }
        // Hindi, Urdu, Bangla, Indonesian, English (India), Hinglish, Hungarian, etc.: never silently swap
        // an unlisted word for a "close" one. Only verified typo/slip lists above apply; everything
        // else stays a suggestion.
        if ((latinIsHindi || latinIsUrdu || latinIsBangla || latinIsIndonesian || latinIsPortugal || latinIsBrazil || latinIsEnIn || latinIsRussian || latinIsGerman || latinIsFarsi || latinIsTurkish || latinIsFilipino || latinIsItalian || latinIsMalay || latinIsPolish || latinIsDutch || latinIsUkrainian || latinIsRomanian || latinIsCzech || latinIsCatalan || latinIsSwedish || latinIsHungarian || latinIsSwahili || latinIsGreek || latinIsVietnamese || latinIsHinglish) && !isArabic) {
            // Hindi, Urdu, Bangla, and English (India) regional words: do not swap silently.
            if (latinIsHindi || latinIsUrdu || latinIsBangla || latinIsEnIn) return null;
            String slip = plainSlip(wordLower);
            return slip == null ? null : latinIsTurkish ? matchCaseTurkish(word, slip) : matchCase(word, slip);
        }
        if (!isArabic) {
            // Spanish/French typed without accents ("despues", "garcon"): a real word is never
            // touched (checked above); only a clear accented form is used.
            String accented = accentRestoration(wordLower);
            if (accented != null) return matchCase(word, accented);
        }
        if (!isArabic && !latinIsSpanish && !latinIsHindi && !latinIsFrench && !latinIsIndonesian && !latinIsEnIn && !latinIsRussian && !latinIsGerman && !latinIsFarsi && !latinIsTurkish && !latinIsFilipino && !latinIsItalian && !latinIsMalay && !latinIsPolish && !latinIsDutch && !latinIsUkrainian && !latinIsRomanian && !latinIsCzech && !latinIsCatalan && !latinIsSwedish && !latinIsHungarian && !latinIsSwahili && !latinIsGreek && !latinIsVietnamese && !latinIsHinglish) {
            String fixed = COMMON_EN_TYPOS.get(wordLower);
            if (fixed != null) return matchCase(word, fixed);
        }
        // Weighing by likelihood needs to know where each letter was touched: without the
        // touches (Arabic, a hardware keyboard, a word edited later) the stricter count rule
        // decides.
        // Two words typed without the space ("thisis"): offered as a suggestion, never swapped
        // for a near word ("thesis").
        Object[] split = isArabic ? null : bestMissingSpaceSplit(wordLower);
        if (split != null && (isArabic || taps == null || !wordLower.equals(tapsWord))) return null;
        final List<NearMiss> second = isArabic ? Collections.<NearMiss>emptyList() : partnerNearMisses(wordLower);
        if (isArabic || taps == null || !wordLower.equals(tapsWord)) {
            // Just as near a common word of the second language: which was meant is not known.
            if (!second.isEmpty() && second.get(0).dist == 1 && second.get(0).prior >= COMMON_PRIOR) return null;
            return countNearCorrection(wordLower, isArabic, strong);
        }
        List<NearMiss> ranked = nearMisses(wordLower);
        // Typing in two languages: the words of both compete for the slip, as LatinIME weighs its
        // dictionaries together.
        ranked.removeIf(m -> second.stream().anyMatch(o -> o.word.equalsIgnoreCase(m.word) && o.p >= m.p));
        ranked.addAll(second);
        ranked.sort((x, y) -> Double.compare(y.p, x.p));
        if (ranked.isEmpty()) return null;
        String top = ranked.get(0).word;
        // Into the second language only for a plain slip of one letter.
        if (second.contains(ranked.get(0)) && !(ranked.get(0).dist == 1 && ranked.get(0).slipLikely)) return null;
        // ...unless the touches show a plain one-letter slip that is clearly more likely than the
        // two words ("goid" is "good", not "go id"), as LatinIME weighs a missing space like any
        // other edit. Otherwise the split stays a suggestion and nothing is changed.
        if (split != null && !(ranked.get(0).dist == 1 && ranked.get(0).slipLikely
                && ranked.get(0).p > (Double) split[1])) return null;
        // 3-letter words are too ambiguous for silent correction: only fix a letter swap or a
        // slip onto a neighbouring key (Latin QWERTY); everything else stays a suggestion.
        if (wordLower.length() == 3) {
            String tf = fold(top);
            if (isAdjacentSwap(wordLower, tf)) return top;
            if (!isArabic && isNeighborKeySlip(wordLower, tf)) return top;
            return null;
        }
        if (ranked.size() == 1 || strong) return top;
        // Letter-swap typos ("hte") are always clear. Otherwise, as LatinIME and SwiftKey do,
        // the word is changed only when the winner holds most of the likelihood among all the
        // near words; an ambiguous word is left alone and its candidates stay in the bar.
        if (isAdjacentSwap(wordLower, fold(top))) return top;
        // A letter changed for one far from where the finger landed is rarely a slip (often a
        // real word the dictionary lacks), so it needs a much clearer winner (LatinIME).
        double needed = ranked.get(0).slipLikely ? AUTOCORRECT_CONFIDENCE : FAR_KEY_CONFIDENCE;
        return confidence(ranked) >= needed ? top : null;
    }

    /**
     * The strict rule: a word is changed only when one candidate is clearly ahead by count.
     * Used for Arabic, where many everyday dialect words are missing from the dictionary and sit
     * one letter from a standard word ("عشان", "مافي"), and whenever the touches are unknown.
     * Learned words and dictionary words are compared together.
     */
    private String countNearCorrection(String wordLower, boolean isArabic, boolean strong) {
        // Each pool keeps its own scale (learned words from 30 up, dictionary words from 1 up);
        // a word in both takes its higher score.
        Map<String, Integer> candidates = new HashMap<>();
        Map<String, Integer> offset = new HashMap<>();
        collectNearMissCandidates(wordLower, isArabic ? baseArByFold : currentLatinByFold(),
                isArabic ? baseArWords : currentLatinWords(), candidates, 1);
        for (String w : candidates.keySet()) offset.put(w, 1);
        if (!personalOff()) {
            Map<String, Integer> learned = new HashMap<>();
            collectNearMissCandidates(wordLower, learnedByFold, learnedWords, learned, 30, !isArabic);
            for (Map.Entry<String, Integer> e : learned.entrySet()) {
                Integer b = candidates.get(e.getKey());
                if (b == null || e.getValue() > b) {
                    candidates.put(e.getKey(), e.getValue());
                    offset.put(e.getKey(), 30);
                }
            }
        }
        if (candidates.isEmpty()) return null;
        weighByPreviousWord(candidates, offset);
        List<String> ranked = sortKeysByScoreDesc(candidates);
        String top = ranked.get(0);
        // 3-letter words are too ambiguous for silent correction: only fix a letter swap or a
        // slip onto a neighbouring key (Latin QWERTY); everything else stays a suggestion.
        if (wordLower.length() == 3) {
            String tf = fold(top);
            if (isAdjacentSwap(wordLower, tf)) return top;
            return !isArabic && isNeighborKeySlip(wordLower, tf) ? top : null;
        }
        if (ranked.size() == 1 || strong) return top;
        if (isAdjacentSwap(wordLower, fold(top))) return top;
        String second = ranked.get(1);
        int topScore = candidates.get(top), secondScore = candidates.get(second);
        boolean topClose = topScore >= DIST1, secondClose = secondScore >= DIST1;
        if (topClose && !secondClose) return top;
        int topCnt = Math.max(topScore - (topClose ? DIST1 : 0) - offset.get(top), 1);
        int secondCnt = Math.max(secondScore - (secondClose ? DIST1 : 0) - offset.get(second), 1);
        return topCnt >= 2 * secondCnt ? top : null;
    }

    private static final int DIST1 = 100000;

    /**
     * A candidate the user has typed after the previous word gets its count multiplied by how
     * often (x2 once, up to x5), so context picks between near candidates. The distance band
     * of each score is kept, so a closer candidate still beats a farther one.
     */
    private void weighByPreviousWord(Map<String, Integer> candidates, Map<String, Integer> offsets) {
        Map<String, Integer> next = previousWordFollowers();
        if (next == null || next.isEmpty()) return;
        for (Map.Entry<String, Integer> e : candidates.entrySet()) {
            Integer seen = next.get(e.getKey());
            if (seen == null) seen = next.get(normalize(e.getKey()));
            if (seen == null || seen <= 0) continue;
            int score = e.getValue();
            int offset = (score >= DIST1 ? DIST1 : 0) + offsets.get(e.getKey());
            int cnt = Math.max(score - offset, 1);
            e.setValue(offset + (int) Math.min(99999L, (long) cnt * (1 + Math.min(seen, 4))));
        }
    }

    /** What the user has typed after the word before the one being corrected (null if nothing). */
    private Map<String, Integer> previousWordFollowers() {
        if (correctionPrev == null) return null;
        Map<String, Integer> next = learnedBigrams.get(fold(correctionPrev));
        return next != null ? next : learnedBigrams.get(correctionPrev);
    }

    /**
     * Languages whose word lists are too small for corrections by likelihood alone: a word is
     * changed only for a plain slip, to one of the language's common words, with no other near
     * word in contention. A plain slip is a letter pressed twice, two letters swapped, or a single
     * letter whose touch landed at the edge of the intended key's neighbour.
     */
    private String plainSlip(String wordLower) {
        if (wordLower.length() < 4) return null;
        List<NearMiss> ranked = nearMisses(wordLower);
        if (ranked.isEmpty()) return null;
        NearMiss top = ranked.get(0);
        if (top.dist != 1 || top.prior < COMMON_PRIOR) return null;
        String meant = fold(top.word);
        if (!isLetterOrderSlip(wordLower, meant)) {
            // Hindi, Urdu and Bangla: their lists lack too many words for a changed letter.
            if (latinIsHindi || latinIsUrdu || latinIsBangla) return null;
            if (taps == null || !wordLower.equals(tapsWord) || !isOneLetterChanged(wordLower, meant)) return null;
            float d = tapSlip(wordLower, meant);
            if (Float.isNaN(d) || d > EDGE_SLIP) return null;
        }
        return confidence(ranked) >= CAREFUL_CONFIDENCE ? top.word : null;
    }

    /** A letter pressed twice or two letters swapped, in a language where that is never a spelling. */
    private boolean isLetterOrderSlip(String typed, String word) {
        // Vietnamese types its marks with double letters, Hinglish has no fixed spelling, and
        // Filipino doubles the first letters of its verbs ("uusap") and mixes in English.
        if (latinIsVietnamese || latinIsHinglish || latinIsFilipino) return false;
        if (isAdjacentSwap(typed, word)) return true;
        if (!isLetterTypedTwice(typed, word)) return false;
        // Persian endings double the last letter ("\u062E\u0648\u062F\u0645\u0645"), Swahili verbs double a vowel ("kuuangalia").
        if (latinIsFarsi) return typed.charAt(typed.length() - 1) != typed.charAt(typed.length() - 2);
        return !latinIsSwahili || !typed.matches(".*(aa|ee|ii|oo|uu).*") || word.matches(".*(aa|ee|ii|oo|uu).*");
    }

    /** Whether typed is word with one of its letters pressed twice ("helllo", "tabble"). */
    private static boolean isLetterTypedTwice(String typed, String word) {
        if (typed.length() != word.length() + 1) return false;
        int i = 0;
        while (i < word.length() && typed.charAt(i) == word.charAt(i)) i++;
        return i > 0 && typed.charAt(i) == typed.charAt(i - 1) && typed.substring(i + 1).equals(word.substring(i));
    }

    /** The touch was within this many key widths of the intended key (the near half of its neighbour). */
    private static final float EDGE_SLIP = 0.45f;
    /** About the language's 3000 most common words. */
    private static final double COMMON_PRIOR = 1.0 / 3000;
    private static final double CAREFUL_CONFIDENCE = 0.8;

    /**
     * The near words for the suggestion bar, scored so they sort in the same order auto-correct
     * weighs them: learned and dictionary words together.
     */
    private void collectNearWords(String typedFolded, boolean isArabic, Map<String, Integer> scored) {
        if (isArabic) {
            if (!personalOff()) collectNearMissCandidates(typedFolded, learnedByFold, learnedWords, scored, 30, false);
            collectNearMissCandidates(typedFolded, baseArByFold, baseArWords, scored, 1);
            return;
        }
        List<NearMiss> ranked = nearMisses(typedFolded);
        for (int i = 0; i < ranked.size(); i++) scored.put(ranked.get(i).word, ranked.size() - i);
    }

    /** Each half of a split word must be about one of the language's 2000 most common words. */
    private static final double SPLIT_MIN_PRIOR = 1.0 / 2000;

    /**
     * Letters typed without the space between two words ("thisis", "iam"): the two words, as
     * LatinIME suggests them. Both must be common words; the most likely split wins. Null when
     * the letters are a word themselves or no such split exists.
     */
    private String missingSpaceSplit(String typedFolded) {
        Object[] best = bestMissingSpaceSplit(typedFolded);
        return best == null ? null : (String) best[0];
    }

    /** The missing-space split and its likelihood (the two words' priors multiplied), or null. */
    private Object[] bestMissingSpaceSplit(String typedFolded) {
        if (typedFolded.length() < 3 || typedFolded.length() > 24) return null;
        // Composed scripts, and languages that join words into one on purpose (Haustür).
        if (latinIsHindi || latinIsUrdu || latinIsBangla || latinIsGerman || latinIsDutch || latinIsSwedish || latinIsHungarian) return null;
        java.util.TreeMap<String, List<String>> byFold = currentLatinByFold();
        if (byFold.containsKey(typedFolded) || learnedByFold.containsKey(typedFolded)) return null;
        for (int i = 0; i < typedFolded.length(); i++) {
            if (!Character.isLetter(typedFolded.charAt(i))) return null;
        }
        Map<String, Integer> words = currentLatinWords();
        double logSize = Math.log(Math.max(2, words.size()));
        String best = null;
        double bestP = 0;
        for (int i = 1; i < typedFolded.length(); i++) {
            String a = typedFolded.substring(0, i), b = typedFolded.substring(i);
            if (!splitPartOk(a) || !splitPartOk(b)) continue;
            String wa = commonForm(a, byFold, words, logSize), wb = commonForm(b, byFold, words, logSize);
            if (wa == null || wb == null) continue;
            double p = dictionaryPrior(words.get(wa), logSize) * dictionaryPrior(words.get(wb), logSize);
            if (p > bestP) {
                bestP = p;
                best = wa + " " + wb;
            }
        }
        return best == null ? null : new Object[]{best, bestP};
    }

    /**
     * A letter hit instead of the space ("thankbyou"), as LatinIME's space substitution: the two
     * common words around a letter touched in the bottom quarter of its key, right above the space key. Only a
     * suggestion. Null when the touches are not known or no letter was touched there.
     */
    private String letterForSpaceSplit(String typedFolded, boolean isArabic) {
        int n = typedFolded.length();
        if (barTaps == null || n < 5 || n > 24 || !barTaps.isFor(n)) return null;
        // Composed scripts: what is typed is not letter by letter what was touched.
        if (!isArabic && (latinIsHindi || latinIsUrdu || latinIsBangla || latinIsVietnamese)) return null;
        java.util.TreeMap<String, List<String>> byFold = isArabic ? baseArByFold : currentLatinByFold();
        if (byFold.containsKey(typedFolded) || learnedByFold.containsKey(typedFolded)
                || isExtraWord(typedFolded, isArabic)) return null;
        Map<String, Integer> words = isArabic ? baseArWords : currentLatinWords();
        double logSize = Math.log(Math.max(2, words.size()));
        String best = null;
        double bestP = 0;
        for (int i = 1; i < n - 1; i++) {
            if (!barTaps.bySpace(i)) continue;
            String a = typedFolded.substring(0, i), b = typedFolded.substring(i + 1);
            if (!splitPartOk(a) || !splitPartOk(b)) continue;
            String wa = commonForm(a, byFold, words, logSize), wb = commonForm(b, byFold, words, logSize);
            if (wa == null || wb == null) continue;
            double p = dictionaryPrior(words.get(wa), logSize) * dictionaryPrior(words.get(wb), logSize);
            if (p > bestP) {
                bestP = p;
                best = wa + " " + wb;
            }
        }
        return best;
    }

    /** Two letters at least, except English "a" and "I". */
    private boolean splitPartOk(String part) {
        if (part.length() >= 2) return true;
        return KeyboardPreferences.LANG_EN.equals(activeLatinTag()) && (part.equals("a") || part.equals("i"));
    }

    /** The most common dictionary form of a folded word, when it is common enough. */
    private static String commonForm(String folded, java.util.TreeMap<String, List<String>> byFold,
                                     Map<String, Integer> words, double logSize) {
        List<String> forms = byFold.get(folded);
        if (forms == null) return null;
        String best = null;
        int bestWeight = 0;
        for (String w : forms) {
            Integer weight = words.get(w);
            if (weight != null && weight > bestWeight && w.indexOf('\'') < 0) {
                bestWeight = weight;
                best = w;
            }
        }
        return best != null && dictionaryPrior(bestWeight, logSize) >= SPLIT_MIN_PRIOR ? best : null;
    }

    /** Share of the likelihood the winner must hold to be put in silently (SwiftKey's default level). */
    private static final double AUTOCORRECT_CONFIDENCE = 0.65;
    /** The same when the winner needs a letter changed for one far from the touch. */
    private static final double FAR_KEY_CONFIDENCE = 0.9;
    /** A two-letter mistake is far less likely than a one-letter one (noisy-channel weight). */
    private static final double TWO_EDITS = 0.02;
    /** A letter changed for one on a key far from the touch. */
    private static final double FAR_KEY = 0.1;

    // Letters often swapped by sound rather than by a slip of the finger ("grasias").
    private static final String[] SOUND_ALIKE = {"sc", "sz", "cz", "bv", "iy", "jg", "ck", "kq"};

    /** One letter changed for another that sounds the same in the word. */
    private static boolean soundAlikeChange(String a, String b) {
        for (int i = 0; i < a.length(); i++) {
            char x = a.charAt(i), y = b.charAt(i);
            if (x == y) continue;
            for (String pair : SOUND_ALIKE) {
                if ((pair.charAt(0) == x && pair.charAt(1) == y) || (pair.charAt(0) == y && pair.charAt(1) == x)) return true;
            }
            return false;
        }
        return false;
    }

    /** Same length, exactly one letter different. */
    private static boolean isOneLetterChanged(String a, String b) {
        if (a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length() && diff < 2; i++) if (a.charAt(i) != b.charAt(i)) diff++;
        return diff == 1;
    }

    /** A word near the one typed, with how likely it is that it was meant. */
    private static final class NearMiss {
        final String word;
        int dist;
        double prior;
        long boost = 1000L;
        double p;
        /** False for one letter changed for a key not near the one touched, or not known to be near. */
        boolean slipLikely = true;

        NearMiss(String word, int dist) {
            this.word = word;
            this.dist = dist;
        }
    }

    /** The winner's share of the likelihood of all the near words. */
    private static double confidence(List<NearMiss> ranked) {
        double sum = 0;
        for (NearMiss m : ranked) sum += m.p;
        return sum <= 0 ? 0 : ranked.get(0).p / sum;
    }

    /**
     * The words near the typed one (folded), most likely first, from the dictionary and the
     * learned words together. Each is weighed as LatinIME does: how common the word is, times
     * how likely the slip is (one or two letters, near the key the finger landed on), times how
     * often it follows the word before.
     */
    private List<NearMiss> nearMisses(String typedFolded) {
        final Map<String, NearMiss> found = new HashMap<>();
        if (!personalOff()) {
            collectNearMissImpl(typedFolded, learnedByFold, learnedWords, 1, (w, dist, cnt, boost) -> {
                NearMiss m = nearMissOf(found, w, dist, boost);
                m.prior = Math.max(m.prior, learnedPrior(cnt));
            });
        }
        Map<String, Integer> baseWords = currentLatinWords();
        final double logSize = Math.log(Math.max(2, baseWords.size()));
        collectNearMissImpl(typedFolded, currentLatinByFold(), baseWords, 0, (w, dist, cnt, boost) -> {
            NearMiss m = nearMissOf(found, w, dist, boost);
            m.prior = Math.max(m.prior, dictionaryPrior(cnt, logSize));
        });
        if (found.isEmpty()) return new ArrayList<>();
        Map<String, Integer> next = previousWordFollowers();
        List<NearMiss> out = new ArrayList<>(found.values());
        for (NearMiss m : out) {
            boolean neighbour = m.boost > 1000L;
            if (m.dist == 1 && !neighbour && isOneLetterChanged(typedFolded, fold(m.word))
                    && !soundAlikeChange(typedFolded, fold(m.word))) {
                // Far from the key touched: x0.1, LatinIME's proximity weighting.
                m.slipLikely = false;
                m.prior *= FAR_KEY;
            }
            if (m.dist == 2 || (m.dist == 1 && fold(m.word).length() < typedFolded.length())) {
                // A two-letter change, or a letter typed too many: each changed letter, and each
                // extra letter, counts as a slip only when its touch landed near the key it
                // stands for (LatinIME's proximity, for every kind of edit).
                double t = tapEditLikelihood(typedFolded, fold(m.word));
                if (t < 1.0) {
                    m.slipLikely = false;
                    m.prior *= t;
                }
            }
            m.p = m.prior * (m.dist == 1 ? 1.0 : TWO_EDITS) * (m.boost / 1000.0);
            Integer seen = next == null ? null : next.get(m.word);
            if (seen == null && next != null) seen = next.get(normalize(m.word));
            // A word the user often types after the previous one: x2 once, up to x5.
            if (seen != null && seen > 0) m.p *= 1 + Math.min(seen, 4);
        }
        out.sort((x, y) -> {
            int c = Double.compare(y.p, x.p);
            return c != 0 ? c : x.word.compareTo(y.word);
        });
        return out;
    }

    /**
     * How likely the touches make it that the typed word was meant as the candidate: the best
     * letter-by-letter alignment of the two, where a changed letter whose touch was far from the
     * candidate letter's key, or an extra typed letter whose touch was far from the keys of the
     * letters beside it, counts x0.1 (FAR_KEY); everything else counts 1. 1 when the touches are
     * not known for this word.
     */
    private double tapEditLikelihood(String typed, String cand) {
        if (taps == null || !typed.equals(tapsWord)) return 1.0;
        int n = typed.length(), k = cand.length();
        // Among the alignments with the fewest edits (the edit distance), the fewest far touches:
        // cost = edits * 16 + far touches, so fewer edits always wins.
        int inf = 1 << 20;
        int[][] cost = new int[n + 1][k + 1];
        for (int[] row : cost) java.util.Arrays.fill(row, inf);
        cost[0][0] = 0;
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= k; j++) {
                int cur = cost[i][j];
                if (cur >= inf) continue;
                if (i < n && j < k) {
                    char a = typed.charAt(i), b = cand.charAt(j);
                    // the same letter, or one changed for another
                    int c = a == b ? 0 : 16 + (nearTouch(i, b) || soundAlike(a, b) ? 0 : 1);
                    if (cur + c < cost[i + 1][j + 1]) cost[i + 1][j + 1] = cur + c;
                    // two letters swapped
                    if (i + 1 < n && j + 1 < k && a != b && a == cand.charAt(j + 1) && typed.charAt(i + 1) == b
                            && cur + 16 < cost[i + 2][j + 2]) cost[i + 2][j + 2] = cur + 16;
                }
                // a letter the candidate has, missing from what was typed
                if (j < k && cur + 16 < cost[i][j + 1]) cost[i][j + 1] = cur + 16;
                // a letter typed too many: a slip when it landed near a letter beside it
                if (i < n) {
                    boolean near = (j > 0 && nearTouch(i, cand.charAt(j - 1))) || (j < k && nearTouch(i, cand.charAt(j)));
                    int c = 16 + (near ? 0 : 1);
                    if (cur + c < cost[i + 1][j]) cost[i + 1][j] = cur + c;
                }
            }
        }
        int c = cost[n][k];
        if (c >= inf) return 1.0;
        return Math.pow(FAR_KEY, Math.min(c % 16, 2));
    }

    /** The i-th touch landed near this letter's key (unknown counts as near). */
    private boolean nearTouch(int i, char letter) {
        float d = taps.distance(i, letter);
        return Float.isNaN(d) || d <= TapProximity.NEAR;
    }

    private static boolean soundAlike(char x, char y) {
        for (String pair : SOUND_ALIKE) {
            if ((pair.charAt(0) == x && pair.charAt(1) == y) || (pair.charAt(0) == y && pair.charAt(1) == x)) return true;
        }
        return false;
    }

    private static NearMiss nearMissOf(Map<String, NearMiss> found, String w, int dist, long boost) {
        NearMiss m = found.get(w);
        if (m == null) {
            m = new NearMiss(w, dist);
            found.put(w, m);
        }
        m.dist = Math.min(m.dist, dist);
        m.boost = Math.max(m.boost, boost);
        return m;
    }

    /**
     * How common a dictionary word is, from its weight. Weights are spread over the list by the
     * log of the word's place (60 for the first, 20 for the last), so this gives back the
     * word's place-based frequency (Zipf): 1 for the most common word, 1/size for the last.
     */
    private static double dictionaryPrior(int weight, double logSize) {
        return Math.exp((Math.min(weight, 60) - 60) / 40.0 * logSize);
    }

    /** A learned word: typed once counts like a word in the top thousand, more often higher. */
    private static double learnedPrior(int count) {
        return Math.min(Math.max(count, 1), 50) / 1000.0;
    }

    private static final String[] QWERTY_ROWS = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private static final String[] AZERTY_ROWS = {"azertyuiop", "qsdfghjklm", "wxcvbn"};
    private static final String[] SPANISH_ROWS = {"qwertyuiop", "asdfghjklñ", "zxcvbnm"};

    private boolean keysAdjacent(char a, char b) {
        String[] layout = (keyboardPrefs != null && ((latinIsFrench && keyboardPrefs.isFrenchAzerty())
                || (latinIsDutch && keyboardPrefs.isDutchAzerty())))
                ? AZERTY_ROWS : latinIsSpanish ? SPANISH_ROWS : QWERTY_ROWS;
        int ra = -1, ca = -1, rb = -1, cb = -1;
        for (int r = 0; r < layout.length; r++) {
            int i = layout[r].indexOf(a);
            if (i >= 0) { ra = r; ca = i; }
            int j = layout[r].indexOf(b);
            if (j >= 0) { rb = r; cb = j; }
        }
        if (ra < 0 || rb < 0 || a == b) return false;
        return Math.abs(ra - rb) <= 1 && Math.abs(ca - cb) <= 1;
    }

    /** Same length, exactly one differing letter, and the two letters sit on neighbouring keys. */
    private boolean isNeighborKeySlip(String a, String b) {
        float d = tapSlip(a, b);
        if (!Float.isNaN(d)) return d <= TapProximity.NEAR;
        if (a.length() != b.length()) return false;
        int diff = -1;
        for (int i = 0; i < a.length(); i++) {
            if (a.charAt(i) != b.charAt(i)) {
                if (diff >= 0) return false;
                diff = i;
            }
        }
        return diff >= 0 && keysAdjacent(a.charAt(diff), b.charAt(diff));
    }

    /**
     * For the word being corrected: when b differs from it by one letter, how far the touch of
     * that letter was from b's key (key widths). NaN when the touches are not known.
     */
    private float tapSlip(String a, String b) {
        if (taps == null || !a.equals(tapsWord) || a.length() != b.length()) return Float.NaN;
        int diff = -1;
        for (int i = 0; i < a.length(); i++) {
            if (a.charAt(i) != b.charAt(i)) {
                if (diff >= 0) return Float.NaN;
                diff = i;
            }
        }
        return diff < 0 ? Float.NaN : taps.distance(diff, b.charAt(diff));
    }

    /** matchCase with Turkish capitals (i → İ). */
    private static String matchCaseTurkish(String typed, String fixed) {
        if (typed.length() > 1 && typed.equals(TurkishCase.upper(typed))) return TurkishCase.upper(fixed);
        if (Character.isUpperCase(typed.charAt(0))) return TurkishCase.capitalizeFirst(fixed);
        return fixed;
    }

    private static String matchCase(String typed, String fixed) {
        if (typed.length() > 1 && typed.equals(typed.toUpperCase(Locale.ROOT))) return fixed.toUpperCase(Locale.ROOT);
        if (Character.isUpperCase(typed.charAt(0))) return Character.toUpperCase(fixed.charAt(0)) + fixed.substring(1);
        return fixed;
    }

    /** Only certain, unambiguous English slips. Never a real word on the left side. */
    private static final Map<String, String> COMMON_EN_TYPOS = new HashMap<>();
    static {
        String[] p = {
            "teh","the", "hte","the", "taht","that", "thsi","this", "tihs","this", "nad","and", "adn","and",
            "wiht","with", "waht","what", "jsut","just",
            "becuase","because", "becasue","because", "beacuse","because", "recieve","receive",
            "recieved","received", "definately","definitely", "definitly","definitely",
            "seperate","separate", "occured","occurred", "occurence","occurrence",
            "untill","until", "wich","which", "whihc","which", "thier","their", "freind","friend",
            "frist","first", "firts","first", "togehter","together", "tommorow","tomorrow",
            "tomorow","tomorrow", "tommorrow","tomorrow", "alot","a lot", "doesnt","doesn't",
            "dont","don't", "cant","can't", "wont","won't", "didnt","didn't", "isnt","isn't",
            "wasnt","wasn't", "couldnt","couldn't", "wouldnt","wouldn't", "shouldnt","shouldn't",
            "youre","you're", "thats","that's", "whats","what's",
            "adress","address", "begining","beginning", "beleive","believe", "calender","calendar",
            "comming","coming", "diffrent","different", "enviroment","environment",
            "goverment","government", "happend","happened", "knowlege","knowledge",
            "mispell","misspell", "neccessary","necessary", "noticable","noticeable",
            "reciept","receipt", "refered","referred", "succesful","successful",
            "tounge","tongue", "wierd","weird", "yuo","you", "yoru","your", "ahve","have", "hvae","have",
            "coudl","could", "woudl","would", "shoudl","should", "peice","piece", "thnak","thank",
            "thansk","thanks", "pleae","please", "plase","please", "realy","really",
            "reallly","really", "abuot","about", "aobut","about"
        };
        for (int i = 0; i + 1 < p.length; i += 2) {
            COMMON_EN_TYPOS.put(p[i], p[i + 1]);
        }
    }

    /**
     * More certain misspellings. Every entry is a spelling that is never right on its own. The
     * Spanish and Arabic maps are keyed on the folded form (Arabic hamza/ya variants merged).
     * They are checked before the "known word" shortcut because the frequency dictionaries also
     * contain some of these spellings (typos that show up in real text).
     */
    private static final Map<String, String> COMMON_ES_TYPOS = new HashMap<>();
    private static final Map<String, String> COMMON_AR_TYPOS = new HashMap<>();
    private static final Map<String, String> COMMON_HI_TYPOS = new HashMap<>();
    private static final Map<String, String> COMMON_FR_TYPOS = new HashMap<>();
    // Urdu: only spellings that are never right (ھ starting a word instead of ہ, and a few
    // well-known misspellings). Everything else stays a suggestion, as with Hindi.
    private static final Map<String, String> COMMON_UR_TYPOS = new HashMap<>();
    static {
        String[] ur = {
            "ھیں","ہیں", "ھوں","ہوں", "ھوا","ہوا", "ھاں","ہاں", "ھمیں","ہمیں", "ھمارا","ہمارا", "ھماری","ہماری",
            "ھمارے","ہمارے", "ھوگا","ہوگا", "ھوگی","ہوگی", "ھوتا","ہوتا", "ھوتی","ہوتی", "ھوتے","ہوتے", "ھوئے","ہوئے",
            "ھوئی","ہوئی", "ھونا","ہونا", "ھونے","ہونے", "ھاتھ","ہاتھ", "ھمیشہ","ہمیشہ", "ھزار","ہزار", "ھجرت","ہجرت",
            "ھندوستان","ہندوستان", "بلکل","بالکل", "ذیادہ","زیادہ", "شکریا","شکریہ", "غلتی","غلطی", "زروری","ضروری",
            "زرور","ضرور", "مھربانی","مہربانی", "صحیع","صحیح", "کیونکے","کیونکہ", "حالانکے","حالانکہ",
            "ھے","ہے", "ھم","ہم", "ھو","ہو", "ھر","ہر", "ھی","ہی", "ھوگئے","ہوگئے", "ھوگیا","ہوگیا", "ھفتہ","ہفتہ", "ھمت","ہمت", "ھوش","ہوش", "مضبوت","مضبوط", "غلت","غلط", "حظرت","حضرت"
        };
        for (int i = 0; i + 1 < ur.length; i += 2) COMMON_UR_TYPOS.put(foldUncached(ur[i]), ur[i + 1]);
    }
    // Real words that sit in the English map: they only use the old trusted-word path.
    /** Languages with a certain-typo list kept here (the spell checker reads them too). */
    static final String[] SURE_TYPO_LANGS = {
            KeyboardPreferences.LANG_EN, KeyboardPreferences.LANG_ES, KeyboardPreferences.LANG_FR,
            KeyboardPreferences.LANG_HI, KeyboardPreferences.LANG_UR, KeyboardPreferences.LANG_AR};

    /** The certain fixes for one language, keyed on the wrong form; empty for other languages. */
    static Map<String, String> sureTypos(String lang) {
        Map<String, String> src = KeyboardPreferences.LANG_EN.equals(lang) ? COMMON_EN_TYPOS
                : KeyboardPreferences.LANG_ES.equals(lang) ? COMMON_ES_TYPOS
                : KeyboardPreferences.LANG_FR.equals(lang) ? COMMON_FR_TYPOS
                : KeyboardPreferences.LANG_HI.equals(lang) ? COMMON_HI_TYPOS
                : KeyboardPreferences.LANG_UR.equals(lang) ? COMMON_UR_TYPOS
                : KeyboardPreferences.LANG_AR.equals(lang) ? COMMON_AR_TYPOS : null;
        if (src == null) return Collections.emptyMap();
        Map<String, String> out = new HashMap<>(src);
        if (src == COMMON_EN_TYPOS) for (String w : EN_NOT_SURE) out.remove(w);
        return out;
    }

    private static final java.util.Set<String> EN_NOT_SURE = new java.util.HashSet<>(Arrays.asList("cant", "wont"));
    static {
        String[] en = {
            "absense","absence", "accomodate","accommodate", "accomodation","accommodation", "acheive","achieve", "acheived","achieved", "achievment","achievement",
            "acknowlege","acknowledge", "acquaintence","acquaintance", "aggresive","aggressive", "aparent","apparent", "apparantly","apparently",
            "appearence","appearance", "arguement","argument", "assasinate","assassinate", "athiest","atheist", "basicly","basically", "beautifull","beautiful",
            "belive","believe", "beleived","believed", "buisness","business", "bussiness","business", "catagory","category", "cemetary","cemetery",
            "changable","changeable", "collegue","colleague", "commited","committed", "comitted","committed", "comittee","committee", "committe","committee",
            "concious","conscious", "congradulations","congratulations", "conveniant","convenient", "definate","definite", "definatly","definitely", "definitley","definitely",
            "desparate","desperate", "dissapoint","disappoint", "dissapointed","disappointed", "disapear","disappear", "dissapear","disappear", "embarass","embarrass",
            "embarassed","embarrassed", "embarassing","embarrassing", "equiptment","equipment", "excercise","exercise", "existance","existence", "experiance","experience",
            "familar","familiar", "finaly","finally", "foriegn","foreign", "gaurd","guard", "garantee","guarantee", "guarentee","guarantee",
            "grammer","grammar", "harrass","harass", "hieght","height", "heigth","height", "immediatly","immediately", "imediately","immediately",
            "independant","independent", "intresting","interesting", "intersting","interesting", "interupt","interrupt", "lenght","length", "liason","liaison",
            "libary","library", "lisence","license", "maintainance","maintenance", "millenium","millennium", "minature","miniature", "mischevious","mischievous",
            "neccesary","necessary", "necesary","necessary", "neice","niece", "ocasion","occasion", "occassion","occasion", "occurance","occurrence",
            "occuring","occurring", "oppurtunity","opportunity", "oportunity","opportunity", "parliment","parliament", "posession","possession",
            "possesion","possession", "prefered","preferred", "presance","presence", "privelege","privilege", "probaly","probably", "professer","professor",
            "pronounciation","pronunciation", "publically","publicly", "questionaire","questionnaire", "recomend","recommend", "reccomend","recommend", "relevent","relevant",
            "religous","religious", "remeber","remember", "resistence","resistance", "responsability","responsibility", "restaraunt","restaurant", "resturant","restaurant",
            "rythm","rhythm", "scedule","schedule", "shedule","schedule", "sentance","sentence", "similiar","similar", "sincerly","sincerely",
            "speach","speech", "strenght","strength", "succesfully","successfully", "suprise","surprise", "surprize","surprise", "suprised","surprised",
            "tendancy","tendency", "threshhold","threshold", "truely","truly", "unforseen","unforeseen", "unfortunatly","unfortunately", "usefull","useful",
            "vaccum","vacuum", "vegtable","vegetable", "vehical","vehicle", "visable","visible", "writting","writing", "writen","written",
            "yesturday","yesterday", "becomming","becoming", "begginning","beginning", "beggining","beginning", "runing","running", "geting","getting",
            "stoped","stopped", "tryed","tried", "ofcourse","of course", "infact","in fact", "aswell","as well", "eachother","each other",
            "alittle","a little", "atleast","at least", "alrady","already", "allready","already", "recieving","receiving", "freinds","friends",
            "hapen","happen", "diferent","different", "elligible","eligible", "sucess","success", "succes","success", "sucessful","successful",
            "wouldve","would've", "couldve","could've", "shouldve","should've", "theyre","they're", "theyve","they've", "weve","we've",
            "youve","you've", "youll","you'll", "theyll","they'll", "hasnt","hasn't", "havent","haven't", "hadnt","hadn't",
            "arent","aren't", "werent","weren't", "theres","there's", "wheres","where's", "heres","here's", "reciving","receiving",
            "recieves","receives", "beleive","believe", "beleives","believes", "calender","calendar", "wierdo","weirdo", "accross","across",
            "agressively","aggressively", "alchohol","alcohol", "apparant","apparent", "bizzare","bizarre",
            "cieling","ceiling", "compatability","compatibility", "completly","completely", "concensus","consensus", "critisism","criticism", "decison","decision",
            "disatisfied","dissatisfied", "ecstacy","ecstasy", "enterance","entrance", "entrepeneur","entrepreneur", "exagerate","exaggerate", "facinating","fascinating",
            "febuary","february", "flourescent","fluorescent", "gratefull","grateful", "greatful","grateful", "happyness","happiness", "humerous","humorous",
            "hygeine","hygiene", "ignorence","ignorance", "incidently","incidentally", "indispensible","indispensable", "intellegent","intelligent", "jewlery","jewelry",
            "knowlegable","knowledgeable", "labratory","laboratory", "largly","largely", "lazyness","laziness", "mathmatics","mathematics", "medcine","medicine",
            "medeval","medieval", "mysterous","mysterious", "naturaly","naturally", "nieghbor","neighbor", "noticably","noticeably", "ocurred","occurred",
            "ocurrence","occurrence", "offical","official", "paralell","parallel", "pasttime","pastime", "peculier","peculiar", "percieve","perceive",
            "perseverence","perseverance", "playwrite","playwright", "politican","politician", "potatos","potatoes", "practicly","practically",
            "presense","presence", "proffesional","professional", "promiss","promise", "propably","probably", "quantaty","quantity", "reccommend","recommend",
            "refrence","reference", "religon","religion", "repitition","repetition", "resemblence","resemblance", "sandwhich","sandwich", "seige","siege",
            "sieze","seize", "sence","sense", "shcool","school", "skillfull","skillful", "sophmore","sophomore", "souvenier","souvenir",
            "spagetti","spaghetti", "stategy","strategy", "straigth","straight", "stubborness","stubbornness",
            "sufficent","sufficient", "suposed","supposed", "supposably","supposedly", "temperture","temperature", "temprature","temperature", "tounament","tournament",
            "tradgedy","tragedy", "transfered","transferred", "tyrany","tyranny", "unecessary","unnecessary", "unnecesary","unnecessary", "valueable","valuable",
            "volonteer","volunteer", "wensday","wednesday", "wendesday","wednesday", "wellcome","welcome", "wilfull","willful",
            "withold","withhold"
        };
        for (int i = 0; i + 1 < en.length; i += 2) {
            if (!COMMON_EN_TYPOS.containsKey(en[i])) COMMON_EN_TYPOS.put(en[i], en[i + 1]);
        }
        for (Map.Entry<String, String> e : EnglishTypos.all().entrySet()) {
            if (!COMMON_EN_TYPOS.containsKey(e.getKey())) COMMON_EN_TYPOS.put(e.getKey(), e.getValue());
        }
        String[] es = {
            "tambien","también", "ademas","además", "despues","después", "aqui","aquí", "alli","allí", "ahi","ahí",
            "asi","así", "adios","adiós", "quizas","quizás", "ultimamente","últimamente", "facil","fácil", "dificil","difícil",
            "rapido","rápido", "util","útil", "inutil","inútil", "movil","móvil", "pelicula","película", "espanol","español",
            "manana","mañana", "senor","señor", "senora","señora", "companero","compañero", "cumpleanos","cumpleaños", "pequeno","pequeño",
            "diseno","diseño", "dueno","dueño", "extrano","extraño", "pequena","pequeña", "espana","españa", "informacion","información",
            "atencion","atención", "educacion","educación", "situacion","situación", "relacion","relación", "organizacion","organización", "comunicacion","comunicación",
            "cancion","canción", "corazon","corazón", "razon","razón", "conversacion","conversación", "direccion","dirección", "habitacion","habitación",
            "reunion","reunión", "aplicacion","aplicación", "funcion","función", "nacion","nación", "estacion","estación", "invitacion","invitación",
            "pasion","pasión", "presion","presión", "excepcion","excepción", "operacion","operación", "produccion","producción", "construccion","construcción",
            "solucion","solución", "tradicion","tradición", "jamas","jamás", "ojala","ojalá", "porfavor","por favor", "aveces","a veces",
            "apesar","a pesar", "osea","o sea", "atravez","a través", "haiga","haya", "bamos","vamos", "estubo","estuvo",
            "estubieron","estuvieron", "exelente","excelente", "perdon","perdón", "compania","compañía", "tecnologia","tecnología", "psicologia","psicología",
            "biologia","biología", "energia","energía", "economia","economía", "alegria","alegría", "categoria","categoría", "ingenieria","ingeniería",
            "filosofia","filosofía", "geografia","geografía", "fotografia","fotografía", "biografia","biografía", "telefono","teléfono", "numeros","números",
            "todavia","todavía", "dia","día", "sabado","sábado", "miercoles","miércoles", "electrico","eléctrico", "musico","músico",
            "basico","básico", "clasico","clásico", "historico","histórico", "politico","político", "economico","económico", "tipico","típico",
            "unico","único",
            // Common, certain slips (rejected by the Spanish Hunspell dictionary, frequent in real text).
            "fué","fue", "dió","dio", "vió","vio", "fuí","fui", "guión","guion", "hechar","echar",
            "llendo","yendo", "hize","hice", "hiba","iba", "preveer","prever", "exepto","excepto",
            "dijistes","dijiste", "fuistes","fuiste", "hicistes","hiciste", "dijieron","dijeron",
            "derrepente","de repente", "porsupuesto","por supuesto", "nisiquiera","ni siquiera"
        };
        for (int i = 0; i + 1 < es.length; i += 2) {
            COMMON_ES_TYPOS.put(foldUncached(es[i]), es[i + 1]);
        }
        String[] fr = {
            "tres","très", "deja","déjà", "apres","après", "etre","être", "etait","était", "etaient","étaient",
            "ete","été", "ecole","école", "eleve","élève", "equipe","équipe", "etude","étude", "etudes","études",
            "etat","état", "etranger","étranger", "elle-meme","elle-même", "lui-meme","lui-même", "aujourdhui","aujourd'hui", "aujourd'hui","aujourd'hui",
            "quelquun","quelqu'un", "jusquau","jusqu'au", "pourqoui","pourquoi", "pourquio","pourquoi", "bonjoure","bonjour", "bonjuor","bonjour",
            "merci beaucoup","merci beaucoup", "beacoup","beaucoup", "beaucou","beaucoup", "baucoup","beaucoup", "vraiement","vraiment", "vraimant","vraiment",
            "evidement","évidemment", "evidemment","évidemment", "completement","complètement", "probleme","problème", "problemes","problèmes",
            "systeme","système", "theatre","théâtre", "arret","arrêt", "fenetre","fenêtre", "tete","tête", "fete","fête",
            "interet","intérêt", "hopital","hôpital", "role","rôle", "plutot","plutôt", "bientot","bientôt",
            "ca va","ça va", "francais","français", "francaise","française", "garcon","garçon", "lecon","leçon", "facon","façon",
            "recu","reçu", "decu","déçu", "ca","ça", "voila","voilà", "colere","colère", "mere","mère",
            "pere","père", "frere","frère", "soeur","sœur", "coeur","cœur", "oeuvre","œuvre", "oeil","œil",
            "soeurs","sœurs", "coeurs","cœurs", "oeuvres","œuvres", "oeuf","œuf", "oeufs","œufs", "voeu","vœu", "voeux","vœux",
            "noeud","nœud", "boeuf","bœuf", "cest","c'est", "jai","j'ai", "quil","qu'il", "daccord","d'accord", "cetait","c'était",
            "jetais","j'étais", "jaime","j'aime", "sil","s'il", "nest","n'est", "jusqua","jusqu'à",
            "developpement","développement", "dévelopement","développement", "developper","développer", "telephone","téléphone", "numero","numéro",
            "societe","société", "securite","sécurité", "qualite","qualité", "realite","réalité", "liberte","liberté", "verite","vérité",
            "identite","identité", "activite","activité", "universite","université", "difficulte","difficulté", "possibilite","possibilité", "generalement","généralement",
            "reponse","réponse", "repondre","répondre", "message recu","message reçu", "desole","désolé", "desolee","désolée", 
            "mauvaie","mauvaise", "diférent","différent", "diferent","différent", "different","différent", "interessant","intéressant",
            "interessante","intéressante", "ecouter","écouter", "ecrire","écrire", "ecrit","écrit", "eviter","éviter",
            "presenter","présenter", "preferer","préférer", "prefere","préféré", "premiere","première", "derniere","dernière", "entiere","entière",
            "maniere","manière", "matiere","matière", "lumiere","lumière", "riviere","rivière", "frontiere","frontière", "grace","grâce",
            "ame","âme", "gout","goût", "diner","dîner", "ile","île", "maitre","maître",
            "connaitre","connaître", "paraitre","paraître", "naitre","naître", "reussir","réussir", "reussi","réussi", "reveil","réveil",
            "reunion","réunion", "region","région", "decision","décision", "decider","décider", 
            "demain matin","demain matin", "mecontent","mécontent", "medecin","médecin", "medicament","médicament", "memoire","mémoire", "menage","ménage",
            "cinema","cinéma", "bebe","bébé", "cafe","café", "ecran","écran", "energie","énergie",
            "annee","année", "annees","années", "journee","journée", "soiree","soirée", "idee","idée", "idees","idées",
            "arrivee","arrivée", "entree","entrée", "denree","denrée", "armee","armée", "musee","musée", "lycee","lycée",
            // Common, certain slips (rejected by the French Hunspell dictionary, frequent in real text).
            "aprés","après", "trés","très", "malgrès","malgré", "parmis","parmi", "appeller","appeler", "rappeller","rappeler",
            "apeller","appeler", "dailleurs","d'ailleurs", "biensur","bien sûr", "acceuil","accueil", "addresse","adresse",
            "personellement","personnellement", "professionel","professionnel", "notament","notamment", "bizzare","bizarre",
            "apparament","apparemment", "fesait","faisait", "fesais","faisais"
        };
        for (int i = 0; i + 1 < fr.length; i += 2) {
            if (!fr[i].equals(fr[i + 1]) && fr[i].indexOf(' ') < 0) COMMON_FR_TYPOS.put(foldUncached(fr[i]), fr[i + 1]);
        }
        String[] hi = {
            "कृप्या","कृपया", "परिक्षा","परीक्षा", "बिमार","बीमार", "उज्जवल","उज्ज्वल", "अत्याधिक","अत्यधिक",
            "आर्शीवाद","आशीर्वाद", "आशिर्वाद","आशीर्वाद", "श्रीमति","श्रीमती", "पूर्ती","पूर्ति", "निरिक्षण","निरीक्षण",
            "प्रतिक्षा","प्रतीक्षा", "सुचना","सूचना", "शुभकामनाए","शुभकामनाएँ", "धन्यवाद्","धन्यवाद", "ब्रम्हा","ब्रह्मा",
            "अतिथी","अतिथि", "प्रार्थाना","प्रार्थना", "कार्यकृम","कार्यक्रम",
            "अनुकुल","अनुकूल", "पुज्य","पूज्य", "प्रतिकुल","प्रतिकूल", "सुर्य","सूर्य",
            "पुरुस्कार","पुरस्कार", "पुरष्कार","पुरस्कार", "उन्नती","उन्नति", "पुष्टी","पुष्टि",
            "परस्थिति","परिस्थिति", "अद्वितिय","अद्वितीय", "मंत्रीमंडल","मंत्रिमंडल", "समीति","समिति",
            "शिघ्र","शीघ्र", "शक्ती","शक्ति", "नमष्कार","नमस्कार", "प्रसंशा","प्रशंसा",
            "कल्यान","कल्याण", "रसायण","रसायन", "रामायन","रामायण", "उत्कृष्ठ","उत्कृष्ट",
            "घनिष्ट","घनिष्ठ", "अध्यन","अध्ययन", "अप्रसंगिक","अप्रासंगिक", "सप्ताहिक","साप्ताहिक",
            "सम्राज्य","साम्राज्य", "संसारिक","सांसारिक", "स्मर्ण","स्मरण", "पैत्रिक","पैतृक",
            "बुद्धवार","बुधवार", "इतिहासिक","ऐतिहासिक", "सामिग्री","सामग्री", "रचियता","रचयिता", "परिस्थिती","परिस्थिति", "कोशिष","कोशिश"
        };
        for (int i = 0; i + 1 < hi.length; i += 2) {
            COMMON_HI_TYPOS.put(foldUncached(hi[i]), hi[i + 1]);
        }
        String[] ar = {
            "لاكن","لكن", "هاذا","هذا", "هاذه","هذه", "ذالك","ذلك", "كذالك","كذلك", "اولائك","أولئك",
            "اولاءك","أولئك", "اللذي","الذي", "اللتي","التي", "ماشاءالله","ما شاء الله", "انشاءالله","إن شاء الله", "مسؤل","مسؤول",
            "المسؤل","المسؤول", "اللة","الله", "لاكنه","لكنه", "لاكنها","لكنها", "هاكذا","هكذا", "هاذين","هذين",
            "لاكني","لكني", "لاكنني","لكنني", "هاذان","هذان", "لذالك","لذلك", "بذالك","بذلك", "وذالك","وذلك",
            "انشالله","إن شاء الله", "ماشالله","ما شاء الله", "هاؤلاء","هؤلاء",
            "ايضن","أيضًا", "اهلن","أهلًا", "لاكنهم","لكنهم", "لاكنك","لكنك", "لاكننا","لكننا", "مشاءالله","ما شاء الله", "ماشاالله","ما شاء الله", "انشاالله","إن شاء الله", "ضروف","ظروف", "انتضر","انتظر", "انتضار","انتظار",
            "وهاذا","وهذا", "فهاذا","فهذا", "وهاذه","وهذه", "بهاذه","بهذه", "لهاذه","لهذه", "بهاذا","بهذا",
            "لهاذا","لهذا", "مسؤلية","مسؤولية", "المسؤلية","المسؤولية", "مسؤلين","مسؤولين", "المسؤلين","المسؤولين", "انتضرك","انتظرك",
            "بانتضار","بانتظار", "انتضرني","انتظرني", "عضيم","عظيم", "العضيم","العظيم", "عضيمة","عظيمة", "ضلام","ظلام",
            "الضلام","الظلام", "نضيفة","نظيفة", "حافض","حافظ", "محافضة","محافظة", "ملاحضة","ملاحظة", "عضمة","عظمة",
            "لحضة","لحظة", "ضهر","ظهر", "الضهر","الظهر", "مأخرا","مؤخرا", "ولاكن","ولكن"
        };
        for (int i = 0; i + 1 < ar.length; i += 2) {
            COMMON_AR_TYPOS.put(foldUncached(ar[i]), ar[i + 1]);
        }
    }

    /** The English contraction typed without its apostrophe ("dont" -> "don't"), or null. */
    private String contractionFor(String typedLower) {
        if (typedLower == null || typedLower.length() < 2) return null;
        for (int i = 0; i < typedLower.length(); i++) {
            if (!Character.isLetter(typedLower.charAt(i))) return null;
        }
        List<String> forms = baseEnByNoApostrophe.get(typedLower);
        if (forms == null || forms.isEmpty()) return null;
        String best = null;
        int bestCnt = -1;
        for (String w : forms) {
            Integer c = baseEnWords.get(w);
            int n = c == null ? 0 : c;
            if (n > bestCnt) { bestCnt = n; best = w; }
        }
        return best;
    }

    private String findInlineFix(String prefix, String prefixLower, boolean isArabic) {
        if (prefixLower.length() < 3 || isProtectedToken(prefix) || isTrustedWord(prefix)) return null;
        Map<String, Integer> cand = new HashMap<>();
        collectNearWords(prefixLower, isArabic, cand);
        for (java.util.Iterator<String> it = cand.keySet().iterator(); it.hasNext(); ) {
            String w = it.next();
            String wf = fold(w);
            boolean drop = wf.startsWith(prefixLower)
                    || (prefixLower.length() == 3 && !isAdjacentSwap(prefixLower, wf));
            if (drop) it.remove();
        }
        if (cand.isEmpty()) return null;
        return sortKeysByScoreDesc(cand).get(0);
    }

    private static boolean isAdjacentSwap(String a, String b) {
        if (a.length() != b.length()) return false;
        int i = 0, n = a.length();
        while (i < n && a.charAt(i) == b.charAt(i)) i++;
        if (i >= n - 1) return false;
        if (a.charAt(i) != b.charAt(i + 1) || a.charAt(i + 1) != b.charAt(i)) return false;
        return a.regionMatches(i + 2, b, i + 2, n - i - 2);
    }

    private void collectNearMissCandidates(String prefixLower, java.util.TreeMap<String, List<String>> byFold,
                                            Map<String, Integer> wordCounts, Map<String, Integer> scored, int baseScore) {
        collectNearMissImpl(prefixLower, byFold, wordCounts, 0, scoreSink(scored, baseScore));
    }

    // filterLatin restricts to the active Latin sub-language (English vs Spanish) -- only
    // meaningful for the learned-words map, since that's the one shared between them; base
    // dictionary lookups already pass the right language-specific map and are never tagged.
    private void collectNearMissCandidates(String prefixLower, java.util.TreeMap<String, List<String>> byFold,
                                            Map<String, Integer> wordCounts, Map<String, Integer> scored, int baseScore,
                                            boolean filterLatin) {
        collectNearMissImpl(prefixLower, byFold, wordCounts, filterLatin ? 1 : 2, scoreSink(scored, baseScore));
    }

    /** Receives each near word found: its edit distance, its count, and the key-slip boost (x1000). */
    private interface NearMissSink {
        void add(String word, int dist, int count, long boost);
    }

    /** The suggestion bar's score: distance band, then count (raised for a neighbouring-key slip). */
    private static NearMissSink scoreSink(Map<String, Integer> scored, int baseScore) {
        return (w, dist, cnt, boost) -> {
            int cur = scored.containsKey(w) ? scored.get(w) : 0;
            int c = boost == 1000L ? cnt : (int) Math.min(99999L, cnt * boost / 1000L);
            scored.put(w, cur + baseScore + (dist == 1 ? 100000 : 0) + Math.min(c, 99999));
        };
    }

    // mode 0 = base dictionary of the active language (no filtering needed), 1 = learned words
    // while a Latin/Hindi/Urdu language is active, 2 = learned words while Arabic is active.
    private void collectNearMissImpl(String prefixLower, java.util.TreeMap<String, List<String>> byFold,
                                            Map<String, Integer> wordCounts, int mode, NearMissSink sink) {
        final int plen = prefixLower.length();
        final int maxDist = plen >= 5 ? 2 : 1;
        // A bundled dictionary keeps its keys grouped by length, so only keys of a close length
        // are checked instead of the whole list. Same keys, same scores: the result does not
        // depend on the order they are visited in. Learned words (a short list) are scanned.
        LengthIndex li = lengthIndex.get(byFold);
        final long typed = lettersOf(prefixLower);
        if (li != null && li.count == byFold.size()) {
            for (int len = Math.max(1, plen - maxDist); len <= plen + maxDist && len < li.byLength.size(); len++) {
                List<String> keys = li.byLength.get(len);
                long[] letters = li.letters.get(len);
                for (int i = 0; i < letters.length; i++) {
                    if (tooManyOwnLetters(typed, letters[i], maxDist)) continue;
                    String key = keys.get(i);
                    List<String> words = byFold.get(key);
                    if (words != null) nearMissKey(prefixLower, plen, maxDist, key, words, wordCounts, mode, sink);
                }
            }
            return;
        }
        for (Map.Entry<String, List<String>> entry : byFold.entrySet()) {
            String key = entry.getKey();
            if (Math.abs(key.length() - plen) > maxDist || tooManyOwnLetters(typed, lettersOf(key), maxDist)) continue;
            nearMissKey(prefixLower, plen, maxDist, key, entry.getValue(), wordCounts, mode, sink);
        }
    }

    /**
     * An edit brings in at most one new letter and drops at most one, so a word with more letters
     * of its own than the edits allowed can't be near: it is skipped before the full comparison.
     */
    private static boolean tooManyOwnLetters(long typed, long word, int edits) {
        return Long.bitCount(typed & ~word) > edits || Long.bitCount(word & ~typed) > edits;
    }

    private void nearMissKey(String prefixLower, int plen, int maxDist, String key, List<String> words,
                             Map<String, Integer> wordCounts, int mode, NearMissSink sink) {
        int lenDiff = Math.abs(key.length() - plen);
        if (lenDiff > maxDist) return;
        int dist;
        if (maxDist == 2 && key.charAt(0) != prefixLower.charAt(0)) {
            // A different first letter is only ever accepted at distance 1, so the cheaper
            // distance-1 check gives the same result for most of the dictionary.
            if (lenDiff > 1) return;
            dist = editDistance(prefixLower, key, 1);
            if (dist != 1) return;
        } else {
            dist = editDistance(prefixLower, key, maxDist);
            if (dist < 1 || dist > maxDist) return;
            if (dist == 2 && key.charAt(0) != prefixLower.charAt(0)) return;
        }
        // With the touches known, the slip is judged by where the finger landed, in any script.
        final float tapDist = dist == 1 ? tapSlip(prefixLower, key) : Float.NaN;
        final boolean neighborSlip = Float.isNaN(tapDist)
                ? dist == 1 && mode != 2 && isNeighborKeySlip(prefixLower, key)
                : tapDist <= TapProximity.NEAR;
        // x1.3 by the key table; by touch, from x1.6 on the key's edge down to x1 at the limit.
        final long boost = Float.isNaN(tapDist) ? 1300L : 1000L + (long) (600f * (1f - tapDist / TapProximity.NEAR));
        for (String w : words) {
            Integer cnt = wordCounts.get(w);
            if (cnt == null) continue;
            if (!isTrustedWord(w)) continue;
            if (mode == 1 && !latinWordAllowed(w)) continue;
            if (mode == 2 && (!scriptOk(w, true) || !arabicTagOk(w))) continue;
            // A slip onto a neighbouring key ("tge" -> "the") is the most common way a word goes
            // wrong, so such a word is ranked a little higher (x1.3) than an equally common word
            // that differs by a letter far away on the keyboard.
            sink.add(w, dist, cnt, neighborSlip ? boost : 1000L);
        }
    }

    /** Which letters a word has, one bit each (letters that share a bit only make it less strict). */
    static long lettersOf(String w) {
        long bits = 0;
        for (int i = 0; i < w.length(); i++) bits |= 1L << (w.charAt(i) & 63);
        return bits;
    }

    /** Keys of one bundled dictionary's fold index, grouped by length (built once per load). */
    private static final class LengthIndex {
        final List<List<String>> byLength;
        /** The letters of each key (lettersOf), in the same places as byLength. */
        final List<long[]> letters = new ArrayList<>();
        final int count;

        LengthIndex(java.util.Collection<String> keys) {
            List<List<String>> lists = new ArrayList<>();
            for (String k : keys) {
                int len = k.length();
                while (lists.size() <= len) lists.add(new ArrayList<String>());
                lists.get(len).add(k);
            }
            byLength = lists;
            count = keys.size();
            for (List<String> l : lists) {
                long[] bits = new long[l.size()];
                for (int i = 0; i < bits.length; i++) bits[i] = lettersOf(l.get(i));
                letters.add(bits);
            }
        }
    }

    private final java.util.IdentityHashMap<java.util.TreeMap<String, List<String>>, LengthIndex> lengthIndex =
            new java.util.IdentityHashMap<>();

    private static int editDistance(String a, String b, int max) {
        int la = a.length(), lb = b.length();
        if (Math.abs(la - lb) > max) return max + 1;
        int[] prev2 = new int[lb + 1];
        int[] prev = new int[lb + 1];
        int[] cur = new int[lb + 1];
        for (int j = 0; j <= lb; j++) prev[j] = j;
        for (int i = 1; i <= la; i++) {
            cur[0] = i;
            int rowMin = cur[0];
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= lb; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                if (i > 1 && j > 1 && ca == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    v = Math.min(v, prev2[j - 2] + 1);
                }
                cur[j] = v;
                if (v < rowMin) rowMin = v;
            }
            if (rowMin > max) return max + 1;
            int[] t = prev2; prev2 = prev; prev = cur; cur = t;
        }
        return prev[lb];
    }

    private List<String> sortKeysByScoreDesc(final Map<String, Integer> scored) {
        List<Map.Entry<String, Integer>> byScore = new ArrayList<>(scored.entrySet());
        Collections.sort(byScore, (a, b) -> {
            int c = Integer.compare(b.getValue(), a.getValue());
            if (c != 0) return c;
            c = Integer.compare(a.getKey().length(), b.getKey().length());
            return c != 0 ? c : a.getKey().compareTo(b.getKey());
        });
        List<String> keys = new ArrayList<>(byScore.size());
        for (Map.Entry<String, Integer> e : byScore) keys.add(e.getKey());
        return keys;
    }

    private List<String> getTopLearnedWords(boolean isArabic, int limit) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(learnedWords.entrySet());
        Collections.sort(list, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : list) {
            if (out.size() >= limit) break;
            String w = e.getKey();
            if (e.getValue() < 2 || w.indexOf('@') >= 0) continue;
            if (!scriptOk(w, isArabic)) continue;
            if (!learnedAllowed(w, isArabic)) continue;
            out.add(w);
        }
        return out;
    }

    private final java.util.IdentityHashMap<Map<String, Integer>, Object[]> topBaseCache = new java.util.IdentityHashMap<>();

    /** The most common words of the active language's dictionary, most common first. */
    private List<String> getTopBaseWords(boolean isArabic, int limit) {
        Map<String, Integer> base = isArabic ? baseArWords : currentLatinWords();
        if (base == null || base.isEmpty()) return Collections.emptyList();
        Object[] c = topBaseCache.get(base);
        if (c == null || (Integer) c[0] != base.size()) {
            List<Map.Entry<String, Integer>> list = new ArrayList<>(base.entrySet());
            Collections.sort(list, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            List<String> top = new ArrayList<>();
            for (Map.Entry<String, Integer> e : list) {
                if (top.size() >= 16) break;
                String w = e.getKey();
                if (w.indexOf(' ') >= 0 || !scriptOk(w, isArabic)) continue;
                top.add(w);
            }
            c = new Object[]{base.size(), top};
            topBaseCache.put(base, c);
        }
        @SuppressWarnings("unchecked")
        List<String> top = (List<String>) c[1];
        return top.subList(0, Math.min(limit, top.size()));
    }

    private List<String> activeDefaultWords(boolean isArabic) {
        List<String> all = isArabic
                ? Arrays.asList("السلام", "بسم", "مرحبا", "إن", "صباح", "الحمد")
                : latinIsHindi
                    ? Arrays.asList("मैं", "आप", "नमस्ते", "धन्यवाद", "क्या", "ठीक")
                : latinIsBangla
                    ? Arrays.asList("আমি", "আপনি", "নমস্কার", "ধন্যবাদ", "কি", "ঠিক")
                : latinIsRussian
                    ? Arrays.asList("Я", "Привет", "Спасибо", "Как", "Это", "Да")
                : latinIsGerman
                    ? Arrays.asList("Ich", "Hallo", "Danke", "Das", "Ja", "Wie")
                : latinIsUrdu
                    ? Arrays.asList("میں", "آپ", "السلام", "شکریہ", "کیا", "ٹھیک")
                : latinIsFarsi
                    ? Arrays.asList("سلام", "من", "ممنون", "خیلی", "این", "مرسی")
                : latinIsTurkish
                    ? Arrays.asList("Merhaba", "Ben", "Bu", "Evet", "Teşekkürler", "Nasılsın")
                : latinIsFilipino
                    ? Arrays.asList("Ako", "Salamat", "Oo", "Kumusta", "Sige", "Ano")
                : latinIsItalian
                    ? Arrays.asList("Ciao", "Io", "Grazie", "Sì", "Come", "Buongiorno")
                : latinIsMalay
                    ? Arrays.asList("Saya", "Terima", "Ya", "Hai", "Baik", "Apa")
                : latinIsPolish
                    ? Arrays.asList("Cześć", "Ja", "Dziękuję", "Tak", "Jak", "Dzień")
                : latinIsDutch
                    ? Arrays.asList("Hoi", "Ik", "Dank", "Ja", "Hoe", "Goedemorgen")
                : latinIsRomanian
                    ? Arrays.asList("Bună", "Eu", "Mulțumesc", "Da", "Ce", "Salut")
                : latinIsCzech
                    ? Arrays.asList("Ahoj", "Já", "Děkuji", "Ano", "Jak", "Dobrý")
                : latinIsCatalan
                    ? Arrays.asList("Hola", "Jo", "Gràcies", "Sí", "Com", "Bon")
                : latinIsSwedish
                    ? Arrays.asList("Hej", "Jag", "Tack", "Ja", "Hur", "God")
                : latinIsHungarian
                    ? Arrays.asList("Szia", "Én", "Köszönöm", "Igen", "Hogy", "Jó")
                : latinIsSwahili
                    ? Arrays.asList("Habari", "Mimi", "Asante", "Ndiyo", "Sawa", "Karibu")
                : latinIsUkrainian
                    ? Arrays.asList("Привіт", "Я", "Дякую", "Так", "Як", "Добрий")
                : latinIsGreek
                    ? Arrays.asList("Γεια", "Εγώ", "Ευχαριστώ", "Ναι", "Τι", "Καλημέρα")
                : latinIsHinglish
                    ? Arrays.asList("Main", "Haan", "Kya", "Theek", "Aap", "Namaste")
                : latinIsVietnamese
                    ? Arrays.asList("Xin", "Tôi", "Cảm", "Vâng", "Bạn", "Chào")
                : latinIsFrench
                    ? Arrays.asList("Le", "Je", "Et", "Bonjour", "Merci", "Salut")
                : latinIsIndonesian
                    ? Arrays.asList("Saya", "Aku", "Ini", "Halo", "Terima", "Selamat")
                : latinIsPortugal
                    ? Arrays.asList("Eu", "Olá", "Obrigado", "Bom", "Sim", "Como")
                : latinIsBrazil
                    ? Arrays.asList("Eu", "Oi", "Obrigado", "Bom", "Você", "Tudo")
                : latinIsSpanish
                    ? Arrays.asList("El", "Yo", "En", "Hola", "Gracias", "Bueno")
                : latinIsEnIn
                    ? Arrays.asList("I", "The", "Hello", "Kya", "Good", "Thanks")
                    : Arrays.asList("The", "I", "On", "Hello", "Thanks", "Good");
        String defaultsLangCode = isArabic ? KeyboardPreferences.LANG_AR : activeLatinTag();
        java.util.Set<String> dismissed = keyboardPrefs.getDismissedDefaultWords(defaultsLangCode);
        if (dismissed.isEmpty()) return all;
        List<String> out = new ArrayList<>();
        for (String w : all) if (!dismissed.contains(w)) out.add(w);
        return out;
    }

    public boolean isDefaultPlaceholderWord(String word, boolean isArabic) {
        if (word == null) return false;
        for (String d : activeDefaultWords(isArabic)) {
            if (d.equals(word)) return true;
        }
        return false;
    }

    /** Set while suggesting for the word after a French or Italian elision: no unrelated learned words. */
    private boolean noSlotPadding = false;

    private List<String> placeholderSlots(boolean isArabic) {
        return Arrays.asList("", "", "");
    }

    private List<String> formatToThreeSlots(List<String> candidates, boolean isArabic) {
        List<String> combined = new ArrayList<>();
        java.util.Set<String> seenFolded = new java.util.HashSet<>();
        for (String c : candidates) {
            if (seenFolded.add(fold(c))) combined.add(c);
        }

        // Empty slots are filled with the language's most common words (the, and, to ...), not
        // with the user's most-typed words, which showed up where they made no sense.
        for (String t : (noSlotPadding ? java.util.Collections.<String>emptyList() : getTopBaseWords(isArabic, 8))) {
            if (combined.size() >= 3) break;
            if (seenFolded.add(fold(t))) combined.add(t);
        }

        String primaryCenter = combined.size() > 0 ? combined.get(0) : "";
        String leftSlot = combined.size() > 1 ? combined.get(1) : "";
        String rightSlot = combined.size() > 2 ? combined.get(2) : "";
        return Arrays.asList(leftSlot, primaryCenter, rightSlot);
    }

    /**
     * The learned words the settings show: sure ones (a word typed once may be a slip) that are the
     * user's own. An everyday word of a language that is on is learned too, to be suggested sooner,
     * but it is not a new word.
     */
    private boolean isShownWord(String word, int count) {
        if (count < SURE_AFTER) return false;
        String f = fold(word);
        // "اجازه" is the dictionary's "إجازة", as people write it.
        String withTa = f.endsWith("\u0647") ? f.substring(0, f.length() - 1) + "\u0629" : f;
        return !inAny(knownInAnyLanguage, f) && !inAny(knownInAnyLanguage, withTa);
    }

    public synchronized int getLearnedWordCount() {
        reloadFromStorage();
        int n = 0;
        for (Map.Entry<String, Integer> e : learnedWords.entrySet()) if (isShownWord(e.getKey(), e.getValue())) n++;
        return n;
    }

    public synchronized List<Map.Entry<String, Integer>> getLearnedWordsSorted() {
        reloadFromStorage();
        List<Map.Entry<String, Integer>> list = new ArrayList<>(learnedWords.entrySet());
        Collections.sort(list, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return list;
    }

    public synchronized List<String> getLearnedBigramsFormatted() {
        reloadFromStorage();
        List<String> result = new ArrayList<>();
        for (Map.Entry<String, Map<String, Integer>> e : learnedBigrams.entrySet()) {
            String prev = e.getKey();
            Map<String, Integer> nextMap = e.getValue();
            if (nextMap == null || nextMap.isEmpty()) continue;
            List<Map.Entry<String, Integer>> sortedNext = new ArrayList<>(nextMap.entrySet());
            Collections.sort(sortedNext, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(4, sortedNext.size()); i++) {
                if (i > 0) sb.append(" ، ");
                sb.append(sortedNext.get(i).getKey()).append(" (×").append(sortedNext.get(i).getValue()).append(")");
            }
            result.add(prev + "  ⬅  " + sb.toString());
        }
        return result;
    }

    public static class LearnedEntry {
        public final String word;
        public final int count;
        public final String nextSummary;
        LearnedEntry(String word, int count, String nextSummary) {
            this.word = word;
            this.count = count;
            this.nextSummary = nextSummary;
        }
    }

    /** The words of {@link #isShownWord}, most typed first. */
    public synchronized List<LearnedEntry> getLearnedEntries() {
        loadLearned();
        List<LearnedEntry> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : learnedWords.entrySet()) {
            if (!isShownWord(e.getKey(), e.getValue())) continue;
            Map<String, Integer> nexts = learnedBigrams.get(fold(e.getKey()));
            if (nexts == null) nexts = learnedBigrams.get(e.getKey());
            String summary = "";
            if (nexts != null && !nexts.isEmpty()) {
                List<Map.Entry<String, Integer>> sn = new ArrayList<>(nexts.entrySet());
                sn.removeIf(n -> n.getValue() < SURE_AFTER);   // only the ones it offers
                Collections.sort(sn, (x, y) -> Integer.compare(y.getValue(), x.getValue()));
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Math.min(3, sn.size()); i++) {
                    if (i > 0) sb.append(" ، ");
                    sb.append(sn.get(i).getKey());
                }
                summary = sb.toString();
            }
            out.add(new LearnedEntry(e.getKey(), e.getValue(), summary));
        }
        Collections.sort(out, (x, y) -> Integer.compare(y.count, x.count));
        return out;
    }

    /** A suggestion with its first letter in the case the saved word is usually typed with
     *  mid-sentence; unchanged for words with no saved case yet. */
    public synchronized String preferredCase(String word) {
        if (word == null || word.isEmpty() || learnedWordCase.isEmpty()) return word;
        String key = learnedWords.containsKey(word) ? word : findExistingKey(word);
        if (key == null) return word;
        String cased = LearnedCase.apply(word, learnedWordCase.get(key));
        return latinIsTurkish ? TurkishCase.fixFirstLetter(word, cased) : cased;
    }

    /**
     * As LatinIME's user history decays: a word typed only once and not used for
     * FORGET_ONCE_AFTER_DAYS days, or twice and FORGET_TWICE_AFTER_DAYS, is dropped (often a slip). Words without a day yet start from today.
     */
    private void forgetOldOneOffWords() {
        int now = today();
        boolean removed = false;
        Iterator<Map.Entry<String, Integer>> it = learnedWords.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Integer> e = it.next();
            Integer day = learnedWordDay.get(e.getKey());
            if (day == null) {
                learnedWordDay.put(e.getKey(), now);
                changedWords.add(e.getKey());
            } else if (e.getValue() <= 2
                    && now - day > (e.getValue() <= 1 ? FORGET_ONCE_AFTER_DAYS : FORGET_TWICE_AFTER_DAYS)) {
                learnedWordLatinTag.remove(e.getKey());
                learnedWordCase.remove(e.getKey());
                learnedWordDay.remove(e.getKey());
                changedWords.add(e.getKey());
                it.remove();
                removed = true;
            }
        }
        if (removed) scheduleSave();
    }

    /** The same for a word learned after another: typed there only once and not again for
     *  FORGET_ONCE_AFTER_DAYS days, the pair is dropped. The words themselves stay. */
    private void forgetOldOneOffPairs(Map<String, Map<String, Integer>> pairs, Map<String, Map<String, Integer>> days,
                                      java.util.Set<String> changed) {
        int now = today();
        boolean removed = false;
        Iterator<Map.Entry<String, Map<String, Integer>>> rows = pairs.entrySet().iterator();
        while (rows.hasNext()) {
            Map.Entry<String, Map<String, Integer>> row = rows.next();
            String before = row.getKey();
            Map<String, Integer> rowDays = days.get(before);
            Iterator<Map.Entry<String, Integer>> it = row.getValue().entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Integer> e = it.next();
                if (e.getValue() > 1) continue;
                Integer day = rowDays == null ? null : rowDays.get(e.getKey());
                if (day == null) {
                    // Learned before days were kept: counted from today.
                    setDay(days, before, e.getKey(), now);
                    rowDays = days.get(before);
                    changed.add(before);
                } else if (now - day > FORGET_ONCE_AFTER_DAYS) {
                    it.remove();
                    rowDays.remove(e.getKey());
                    changed.add(before);
                    removed = true;
                }
            }
            if (row.getValue().isEmpty()) {
                rows.remove();
                days.remove(before);
            }
        }
        if (removed) scheduleSave();
    }

    /** One use less of a word after the one (or two) before it. */
    private void unlearnPair(Map<String, Map<String, Integer>> pairs, Map<String, Map<String, Integer>> days,
                             java.util.Set<String> changed, String before, String wordFolded) {
        Map<String, Integer> row = pairs.get(before);
        if (row == null) return;
        for (String k : new ArrayList<>(row.keySet())) {
            if (!fold(k).equals(wordFolded)) continue;
            int t = row.get(k) - 1;
            if (t <= 0) row.remove(k); else row.put(k, t);
            if (t == 1) setDay(days, before, k, today());
        }
        if (row.isEmpty()) {
            pairs.remove(before);
            days.remove(before);
        }
        changed.add(before);
    }

    /**
     * As LatinIME unlearns a word being deleted: the word just learned was deleted right away,
     * so it counts once less (and goes when it reaches zero), with its links to the words before.
     */
    public synchronized void unlearnWord(String wordRaw, String previousWordRaw, String previousWord2Raw) {
        if (!ready) return;
        String key = findExistingKey(normalize(wordRaw));
        if (key == null) return;
        Integer c = learnedWords.get(key);
        if (c == null) return;
        changedWords.add(key);
        if (c <= 1) {
            learnedWords.remove(key);
            learnedWordLatinTag.remove(key);
            learnedWordCase.remove(key);
            learnedWordDay.remove(key);
            rebuildLearnedIndex();
        } else {
            learnedWords.put(key, c - 1);
        }
        String prev = normalize(previousWordRaw);
        if (isLearnable(prev)) {
            unlearnPair(learnedBigrams, learnedBigramDay, changedNext, fold(prev), fold(key));
            String prev2 = normalize(previousWord2Raw);
            if (isLearnable(prev2)) {
                unlearnPair(learnedTrigrams, learnedTrigramDay, changedNextAfterTwo, fold(prev2) + "\u001F" + fold(prev), fold(key));
            }
        }
        slipOfCommon.clear();
        for (Map<String, Boolean> offered : offeredByLanguage.values()) offered.remove(key);
        scheduleSave();
    }

    public synchronized void removeLearnedWord(String word) {
        String f = fold(word);
        learnedWords.remove(word);
        learnedWordLatinTag.remove(word);
        learnedWordCase.remove(word);
        learnedWordDay.remove(word);
        learnedBigrams.remove(f);
        learnedBigrams.remove(word);
        changedWords.add(word);
        changedNext.add(f);
        changedNext.add(word);
        for (Map.Entry<String, Map<String, Integer>> e : learnedBigrams.entrySet()) {
            Iterator<String> it = e.getValue().keySet().iterator();
            while (it.hasNext()) {
                String k = it.next();
                if (k.equals(word) || fold(k).equals(f)) {
                    it.remove();
                    changedNext.add(e.getKey());
                }
            }
        }
        rebuildLearnedIndex();
        saveLearned();
    }

    /** What the keyboard surely learned (words, next-word links, language tags) as JSON, for backup. */
    public synchronized JSONObject exportBackup() {
        loadLearned();
        JSONObject out = new JSONObject();
        try {
            JSONObject words = new JSONObject();
            for (Map.Entry<String, Integer> e : learnedWords.entrySet()) {
                if (e.getValue() >= SURE_AFTER) words.put(e.getKey(), e.getValue());
            }
            JSONObject tags = new JSONObject();
            for (Map.Entry<String, String> e : learnedWordLatinTag.entrySet()) {
                if (words.has(e.getKey())) tags.put(e.getKey(), e.getValue());
            }
            out.put("words", words);
            out.put("bigrams", bigramsToJson(learnedBigrams));
            out.put("trigrams", bigramsToJson(learnedTrigrams));
            out.put("tags", tags);
        } catch (Exception e) {
            AppLogger.log("PredictionEngine", "exportBackup()", e);
        }
        return out;
    }

    private static final int BACKUP_MAX_WORDS = 20000;
    private static final int BACKUP_MAX_KEY = 64;
    private static final int BACKUP_MAX_NEXT = 64;

    private static int clampCount(int v) {
        return Math.max(1, Math.min(99999, v));
    }

    private static boolean okKey(String k) {
        return k != null && !k.isEmpty() && k.length() <= BACKUP_MAX_KEY;
    }

    private void mergeNested(JSONObject src, Map<String, Map<String, Integer>> dst) {
        if (src == null) return;
        Iterator<String> keys = src.keys();
        int outer = 0;
        while (keys.hasNext() && outer++ < BACKUP_MAX_WORDS) {
            String k = keys.next();
            JSONObject inner = src.optJSONObject(k);
            if (!okKey(k) || inner == null) continue;
            Map<String, Integer> map = dst.get(k);
            if (map == null) { map = new HashMap<>(); dst.put(k, map); }
            Iterator<String> nk = inner.keys();
            int n = 0;
            while (nk.hasNext() && n++ < BACKUP_MAX_NEXT) {
                String w = nk.next();
                if (!okKey(w) || !isLearnable(w)) continue;
                int c = clampCount(inner.optInt(w, 1));
                Integer old = map.get(w);
                map.put(w, old == null ? c : Math.max(old, c));
            }
        }
    }

    /**
     * Merges a backup into what is already learned (never deletes anything; for a word in both,
     * the higher count wins). Input is validated and size-limited. Returns words in the backup.
     */
    public synchronized int importBackup(JSONObject backup) {
        if (backup == null) return 0;
        loadLearned();
        int seen = 0, shown = 0;
        JSONObject words = backup.optJSONObject("words");
        if (words != null) {
            Iterator<String> keys = words.keys();
            while (keys.hasNext() && seen < BACKUP_MAX_WORDS) {
                String k = keys.next();
                // Same rule as typing: links, numbers and symbols are never learned words.
                if (!okKey(k) || !isLearnable(k)) continue;
                int c = clampCount(words.optInt(k, 1));
                Integer old = learnedWords.get(k);
                learnedWords.put(k, old == null ? c : Math.max(old, c));
                seen++;
                if (isShownWord(k, c)) shown++;
            }
        }
        mergeNested(backup.optJSONObject("bigrams"), learnedBigrams);
        mergeNested(backup.optJSONObject("trigrams"), learnedTrigrams);
        JSONObject tags = backup.optJSONObject("tags");
        if (tags != null) {
            Iterator<String> keys = tags.keys();
            int n = 0;
            while (keys.hasNext() && n++ < BACKUP_MAX_WORDS) {
                String k = keys.next();
                String v = tags.optString(k, null);
                if (okKey(k) && v != null && v.length() <= 24 && !learnedWordLatinTag.containsKey(k)) learnedWordLatinTag.put(k, v);
            }
        }
        saveAllLearned();
        loadLearned();
        return shown;
    }

    public synchronized void clearAllLearnedData() {
        learnedWords.clear();
        learnedWordLatinTag.clear();
        learnedWordCase.clear();
        learnedBigrams.clear();
        learnedTrigrams.clear();
        learnedBigramDay.clear();
        learnedTrigramDay.clear();
        learnedByFold.clear();
        learnedWordDay.clear();
        saveHandler.removeCallbacks(saveRunnable);
        saveScheduled = false;
        prefs.edit().clear().apply();
        saveAllLearned();
    }

    /** Saves every learned word, after a change that touched the whole list. */
    private void saveAllLearned() {
        changedAll = true;
        saveLearned();
    }

    private void saveLearned() {
        writeChanges(takeChanges(), snapshotSeq);
    }

    /** A copy of what changed since the last save, or null when nothing did. */
    private LearnedStore.Data takeChanges() {
        if (!changedAll && changedWords.isEmpty() && changedNext.isEmpty() && changedNextAfterTwo.isEmpty()) return null;
        LearnedStore.Data d = new LearnedStore.Data();
        d.whole = changedAll;
        for (String w : changedAll ? learnedWords.keySet() : changedWords) {
            d.words.put(w, learnedWords.get(w));
            String languages = learnedWordLatinTag.get(w);
            if (languages != null) d.languages.put(w, languages);
            int[] letterCase = learnedWordCase.get(w);
            if (letterCase != null) d.cases.put(w, letterCase.clone());
            Integer day = learnedWordDay.get(w);
            if (day != null) d.days.put(w, day);
        }
        copyRows(learnedBigrams, learnedBigramDay, changedNext, d.next, d.nextDays);
        copyRows(learnedTrigrams, learnedTrigramDay, changedNextAfterTwo, d.nextAfterTwo, d.nextAfterTwoDays);
        clearChanges();
        snapshotSeq++;
        return d;
    }

    private void copyRows(Map<String, Map<String, Integer>> from, Map<String, Map<String, Integer>> days, java.util.Set<String> changed,
                          Map<String, Map<String, Integer>> to, Map<String, Map<String, Integer>> toDays) {
        for (String k : changedAll ? from.keySet() : changed) {
            Map<String, Integer> row = from.get(k), rowDays = days.get(k);
            to.put(k, row == null ? null : new HashMap<>(row));
            if (row == null || rowDays == null) continue;
            // Only a pair typed once needs its day.
            rowDays.keySet().removeIf(w -> { Integer c = row.get(w); return c == null || c > 1; });
            if (rowDays.isEmpty()) days.remove(k); else toDays.put(k, new HashMap<>(rowDays));
        }
    }

    private void clearChanges() {
        changedAll = false;
        changedWords.clear();
        changedNext.clear();
        changedNextAfterTwo.clear();
    }

    private void writeChanges(LearnedStore.Data d, int seq) {
        if (d == null) return;
        boolean late, saved = false;
        synchronized (store) {
            late = seq < savedSeq;   // a newer copy was written first: these rows are saved again from it
            if (!late) {
                boolean upToDate = store.revision() == seenRevision;
                if (upToDate) seenRevision++;   // our own save is nothing new to us
                saved = store.save(d);
                if (saved) savedSeq = seq;
                else if (upToDate) seenRevision--;
            }
        }
        if (saved) return;
        synchronized (this) {
            changedAll |= d.whole;
            changedWords.addAll(d.words.keySet());
            changedNext.addAll(d.next.keySet());
            changedNextAfterTwo.addAll(d.nextAfterTwo.keySet());
            if (late) scheduleSave();
        }
    }

    // The keyboard saves what it learned once typing pauses (not after every word): each save
    // costs battery, and hiding the keyboard flushes it anyway. Settings keep
    // the short delay so an edit there reaches the keyboard right away.
    private volatile boolean idleSave = false;
    private long firstPendingSaveAt = 0L;
    private static final long SAVE_DELAY_MS = 900L;
    private static final long IDLE_SAVE_DELAY_MS = 8000L;
    private static final long IDLE_SAVE_MAX_WAIT_MS = 60000L;

    /** Used by the keyboard service: save after 8 s without typing (at most a minute late). */
    public void setIdleSave(boolean on) {
        idleSave = on;
    }

    private void scheduleSave() {
        long now = android.os.SystemClock.uptimeMillis();
        if (!idleSave) {
            if (saveScheduled) return;
            saveScheduled = true;
            saveHandler.postDelayed(saveRunnable, SAVE_DELAY_MS);
            return;
        }
        if (!saveScheduled) {
            saveScheduled = true;
            firstPendingSaveAt = now;
        } else if (now - firstPendingSaveAt >= IDLE_SAVE_MAX_WAIT_MS) {
            return; // already waiting long enough: let the pending save run
        }
        saveHandler.removeCallbacks(saveRunnable);
        long wait = Math.min(IDLE_SAVE_DELAY_MS, Math.max(0L, firstPendingSaveAt + IDLE_SAVE_MAX_WAIT_MS - now));
        saveHandler.postDelayed(saveRunnable, wait);
    }

    private void performScheduledSave() {
        saveScheduled = false;
        saveLearnedAsync();
    }

    private void saveLearnedAsync() {
        SAVE_EXECUTOR.execute(() -> {
            LearnedStore.Data d;
            int seq;
            synchronized (PredictionEngine.this) {
                d = takeChanges();
                seq = snapshotSeq;
            }
            writeChanges(d, seq);
        });
    }

    private JSONObject bigramsToJson(Map<String, Map<String, Integer>> bigrams) throws org.json.JSONException {
        JSONObject json = new JSONObject();
        for (Map.Entry<String, Map<String, Integer>> e : bigrams.entrySet()) {
            JSONObject inner = new JSONObject();
            for (Map.Entry<String, Integer> ne : e.getValue().entrySet()) {
                inner.put(ne.getKey(), ne.getValue());
            }
            json.put(e.getKey(), inner);
        }
        return json;
    }

    public synchronized void flushPendingSave() {
        if (!saveScheduled) return;
        saveHandler.removeCallbacks(saveRunnable);
        saveScheduled = false;
        saveLearnedAsync();
    }

    public synchronized void flushPendingSaveBlocking() {
        if (!saveScheduled) return;
        saveHandler.removeCallbacks(saveRunnable);
        saveScheduled = false;
        saveLearned();
    }

    private void loadLearned() {
        try {
            learnedWords.clear();
            learnedBigrams.clear();
            learnedTrigrams.clear();
            learnedBigramDay.clear();
            learnedTrigramDay.clear();
            learnedWordLatinTag.clear();
            learnedWordCase.clear();
            learnedWordDay.clear();
            clearChanges();
            LearnedStore.Data d = store.load();
            seenRevision = d.revision;
            learnedWords.putAll(d.words);
            learnedBigrams.putAll(d.next);
            learnedTrigrams.putAll(d.nextAfterTwo);
            learnedBigramDay.putAll(d.nextDays);
            learnedTrigramDay.putAll(d.nextAfterTwoDays);
            learnedWordLatinTag.putAll(d.languages);
            learnedWordCase.putAll(d.cases);
            learnedWordDay.putAll(d.days);
            forgetOldOneOffWords();
            forgetOldOneOffPairs(learnedBigrams, learnedBigramDay, changedNext);
            forgetOldOneOffPairs(learnedTrigrams, learnedTrigramDay, changedNextAfterTwo);
        } catch (Exception e) {
            AppLogger.log("PredictionEngine", "loadLearned()", e);
        }
        rebuildLearnedIndex();
    }
}
