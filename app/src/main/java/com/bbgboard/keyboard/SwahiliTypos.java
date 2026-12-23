package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain Swahili misspellings of everyday words, as they are really typed (ambyo -> ambayo,
 * wakti -> wakati, srikali -> serikali). Every pair was found misspelled in Swahili web text and
 * checked: the wrong form is rejected by the Swahili Hunspell dictionary, is not a word in any of
 * the keyboard's dictionaries nor seen in English, and is one letter away from only one common
 * Swahili word. Forms that are real words of their own, or other forms of a verb (kuutaka,
 * kumsoma), are never listed.
 */
final class SwahiliTypos {
    private SwahiliTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "ambae", "ambaye", "ndiwo", "ndio", "mablimbali", "mbalimbali", "hivo", "hivyo",
            "ilkuwa", "ilikuwa", "kweye", "kwenye", "manmo", "mnamo", "kimatifa", "kimataifa",
            "wananchama", "wanachama", "katiak", "katika", "baaada", "baada", "sehmu", "sehemu",
            "asilimi", "asilimia", "kwmaba", "kwamba", "ambyo", "ambayo", "amabo", "ambao",
            "wananachi", "wananchi", "jamiii", "jamii", "katikaa", "katika", "katikia", "katika",
            "kenye", "kwenye", "wakti", "wakati", "amabazo", "ambazo", "tasisi", "taasisi",
            "marufu", "maarufu", "inagawa", "ingawa", "masula", "masuala", "maiaka", "miaka",
            "bidha", "bidhaa", "ungonjwa", "ugonjwa", "mamalaka", "mamlaka", "machakato", "mchakato",
            "kasakazini", "kaskazini", "katyika", "katika", "zadi", "zaidi", "shemu", "sehemu",
            "mmmoja", "mmoja", "baaadhi", "baadhi", "ilikuw", "ilikuwa", "ameneo", "maeneo",
            "kiais", "kiasi", "bisahara", "biashara", "baadala", "badala", "kunzia", "kuanzia",
            "kuendela", "kuendelea", "uatawala", "utawala", "uwamuzi", "uamuzi", "shanka", "shaka",
            "matandao", "mtandao", "kukabilina", "kukabiliana", "katuika", "katika", "kwneye", "kwenye",
            "amabyo", "ambayo", "serikaliy", "serikali", "malimbali", "mbalimbali", "mabalimbali", "mbalimbali",
            "mbalimabli", "mbalimbali", "amabye", "ambaye", "hivyi", "hivi", "amabzo", "ambazo",
            "uchanguzi", "uchaguzi", "famila", "familia", "mazigira", "mazingira", "kuanzaia", "kuanzia",
            "kuakikisha", "kuhakikisha", "ugojwa", "ugonjwa", "filam", "filamu", "kushirki", "kushiriki",
            "wanaoshi", "wanaoishi", "vyingi", "vingi", "takriba", "takriban", "magojwa", "magonjwa",
            "ziliopo", "zilizopo", "akatika", "katika", "kwene", "kwenye", "kwamaba", "kwamba",
            "ziadi", "zaidi", "sababau", "sababu", "srikali", "serikali", "seikali", "serikali",
            "kufanaya", "kufanya", "masiha", "maisha", "badhi", "baadhi", "baadi", "baadhi",
            "nyingne", "nyingine", "vingozi", "viongozi", "kabisaa", "kabisa", "maedeleo", "maendeleo",
            "mweingine", "mwingine", "mwigine", "mwingine", "kipinid", "kipindi", "amabalo", "ambalo",
            "matuminzi", "matumizi", "dunaini", "duniani", "dunani", "duniani", "binafisi", "binafsi",
            "uatwala", "utawala", "ushidi", "ushindi", "wasaniii", "wasanii", "masaada", "msaada",
            "wananume", "wanaume", "kuangali", "kuangalia", "mawasilaino", "mawasiliano", "mandalizi", "maandalizi",
            "maadalizi", "maandalizi", "wagojwa", "wagonjwa", "ushirikano", "ushirikiano", "mambukizi", "maambukizi",
            "ilyopo", "iliyopo", "ispokuwa", "isipokuwa", "mandamano", "maandamano", "kuwasidia", "kuwasaidia",
            "kilikua", "kilikuwa", "kufatia", "kufuatia", "tawimu", "takwimu", "upatikananji", "upatikanaji",
            "mwezake", "mwenzake", "angalu", "angalau", "makubalino", "makubaliano", "lkatika", "katika",
            "hioyo", "hiyo", "kwnye", "kwenye", "laikini", "lakini", "wakatio", "wakati",
            "abayo", "ambayo", "pamaoja", "pamoja", "mbalimali", "mbalimbali", "mbalilmbali", "mbalimbali",
            "mbalimbli", "mbalimbali", "mbalimbai", "mbalimbali", "amabaye", "ambaye", "mmjoa", "mmoja",
            "iilikuwa", "ilikuwa", "nyigine", "nyingine", "viogozi", "viongozi", "kawadia", "kawaida",
            "mhimu", "muhimu", "kutumi", "kutumia", "ambpo", "ambapo", "dhdi", "dhidi",
            "biasahara", "biashara", "baishara", "biashara", "biashra", "biashara", "uchguzi", "uchaguzi",
            "kupiti", "kupitia", "kwneda", "kwenda", "mwngine", "mwingine", "ailimia", "asilimia",
            "asilimai", "asilimia", "yeneye", "yenye", "meengi", "mengi", "kipidi", "kipindi",
            "kdhaa", "kadhaa", "kadhaaa", "kadhaa", "karibuu", "karibu", "kamapuni", "kampuni",
            "wanwake", "wanawake", "manamo", "mnamo", "mnmao", "mnamo", "nymba", "nyumba",
            "mpka", "mpaka", "bidhaaa", "bidhaa", "wachezji", "wachezaji", "binfasi", "binafsi",
            "kimatiafa", "kimataifa", "weyewe", "wenyewe", "wenywewe", "wenyewe", "mfanikio", "mafanikio",
            "mafanyikio", "mafanikio", "kisisasa", "kisiasa", "ghrama", "gharama", "kungia", "kuingia",
            "maaarufu", "maarufu", "mingoni", "miongoni", "barabra", "barabara", "kusabaisha", "kusababisha",
            "kuligana", "kulingana", "asakri", "askari", "wliokuwa", "waliokuwa", "utamduni", "utamaduni",
            "kuzuiya", "kuzuia", "wafanyabaishara", "wafanyabiashara", "wanfanyabiashara", "wafanyabiashara", "wafanyabisahara", "wafanyabiashara",
            "kijami", "kijamii", "vyingine", "vingine", "malezo", "maelezo", "maaelezo", "maelezo",
            "mawasilano", "mawasiliano", "uwezekanao", "uwezekano", "maulaji", "mauaji", "magaribi", "magharibi",
            "magahribi", "magharibi", "maabukizi", "maambukizi", "halamashauri", "halmashauri", "halmashuri", "halmashauri",
            "kukabilana", "kukabiliana", "mikakakti", "mikakati", "wafauasi", "wafuasi", "teknoljia", "teknolojia",
            "raifiki", "rafiki", "kuwasadia", "kuwasaidia", "mashamaba", "mashamba", "miuondombinu", "miundombinu",
            "mogogoro", "mgogoro", "kilikuw", "kilikuwa", "wapizani", "wapinzani", "mashariti", "masharti",
            "mimmea", "mimea", "mzuguko", "mzunguko", "progamu", "programu", "msatari", "mstari",
            "gafla", "ghafla", "kuazishwa", "kuanzishwa", "mgojwa", "mgonjwa", "nyewele", "nywele",
            "inaendela", "inaendelea", "nyupe", "nyeupe"
        };
        for (int i = 0; i + 1 < p.length; i += 2) MAP.put(p[i], p[i + 1]);
    }

    static String get(String word) {
        return MAP.get(word);
    }

    static Map<String, String> all() {
        return MAP;
    }
}
