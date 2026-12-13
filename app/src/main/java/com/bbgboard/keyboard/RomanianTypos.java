package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain Romanian misspellings: an everyday word (the 250 most used) typed without its diacritics (stiu -> știu,
 * multumesc -> mulțumesc, niciodata -> niciodată). Every pair was checked twice. First
 * automatically: the word without diacritics is rejected by the Romanian Hunspell dictionary (also
 * with a capital), is not a word in any of the keyboard's dictionaries, only one word of the
 * Romanian list gives it, and the form with diacritics is clearly the common one. Forms that are
 * real words of their own (sa / să, fata / fată, plecam / plecăm) are never changed. Then by
 * reading each pair again.
 */
final class RomanianTypos {
    private RomanianTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "esti", "ești", "cand", "când", "stiu", "știu", "stii", "știi",
            "facut", "făcut", "poti", "poți", "multumesc", "mulțumesc", "vazut", "văzut",
            "decat", "decât", "niciodata", "niciodată", "inainte", "înainte", "toata", "toată",
            "intamplat", "întâmplat", "acasa", "acasă", "niste", "niște", "inapoi", "înapoi",
            "gasit", "găsit", "cateva", "câteva", "sunteti", "sunteți", "tatal", "tatăl",
            "adevarat", "adevărat", "noastra", "noastră", "stie", "știe", "tarziu", "târziu",
            "adica", "adică", "inceput", "început", "macar", "măcar", "aveti", "aveți",
            "inteleg", "înțeleg", "inteles", "înțeles", "asteapta", "așteaptă", "gandit", "gândit",
            "vorbesti", "vorbești", "simti", "simți", "intotdeauna", "întotdeauna", "incercat", "încercat",
            "vreodata", "vreodată", "puteti", "puteți", "baieti", "băieți", "usor", "ușor",
            "incredere", "încredere", "faceti", "faceți", "lasat", "lăsat", "gasi", "găsi",
            "langa", "lângă", "sotia", "soția", "veti", "veți", "odata", "odată",
            "pleaca", "pleacă", "curand", "curând", "intors", "întors", "incepe", "începe",
            "stiti", "știți", "stiam", "știam", "adevarul", "adevărul", "incearca", "încearcă",
            "iesi", "ieși", "ramane", "rămâne", "intoarce", "întoarce", "conteaza", "contează",
            "barbat", "bărbat", "astazi", "astăzi", "acelasi", "același", "incerc", "încerc",
            "intelegi", "înțelegi", "intorc", "întorc", "intreb", "întreb", "amandoi", "amândoi",
            "mainile", "mâinile", "gandesc", "gândesc", "vreti", "vreți", "fiindca", "fiindcă",
            "stiut", "știut", "jumatate", "jumătate", "sange", "sânge", "numarul", "numărul",
            "dragut", "drăguț", "gasesc", "găsesc", "gresit", "greșit", "reusit", "reușit",
            "totusi", "totuși", "sotul", "soțul", "vorbeste", "vorbește", "inauntru", "înăuntru",
            "sfarsit", "sfârșit", "aiba", "aibă", "pamant", "pământ", "astia", "ăștia",
            "arati", "arăți", "baiat", "băiat", "saptamani", "săptămâni", "incat", "încât",
            "razboi", "război", "gasim", "găsim", "inchisoare", "închisoare", "iesit", "ieșit",
            "intalnit", "întâlnit", "spuna", "spună", "placut", "plăcut", "haideti", "haideți",
            "astept", "aștept", "lasi", "lași", "omorat", "omorât", "voastra", "voastră",
            "intalnire", "întâlnire", "cheama", "cheamă", "amintesti", "amintești", "dumneavoastra", "dumneavoastră",
            "placea", "plăcea", "bineinteles", "bineînțeles", "intrebare", "întrebare", "atata", "atâta",
            "ceilalti", "ceilalți", "parintii", "părinții", "gandeam", "gândeam", "aceeasi", "aceeași",
            "intrebat", "întrebat", "cunosti", "cunoști", "intrebari", "întrebări", "invatat", "învățat",
            "gandesti", "gândești", "uiti", "uiți", "obtine", "obține", "simtit", "simțit",
            "pregatit", "pregătit", "mearga", "meargă", "incerci", "încerci", "baiatul", "băiatul",
            "tii", "ții", "urasc", "urăsc", "acesti", "acești", "inchis", "închis",
            "lucreaza", "lucrează", "multime", "mulțime", "veniti", "veniți", "castigat", "câștigat",
            "seful", "șeful", "priveste", "privește", "orasul", "orașul", "credeti", "credeți",
            "tatalui", "tatălui", "luati", "luați", "vedeti", "vedeți", "alaturi", "alături",
            "spuneti", "spuneți", "cuvant", "cuvânt", "raspunde", "răspunde", "raspuns", "răspuns",
            "fiti", "fiți", "incepem", "începem", "situatia", "situația", "informatii", "informații",
            "ajuti", "ajuți", "cealalta", "cealaltă", "atentie", "atenție", "vietii", "vieții",
            "incep", "încep", "gasesti", "găsești", "cazut", "căzut",
            "suparat", "supărat", "politist", "polițist", "scapat", "scăpat", "impuscat", "împușcat",
            "vorbeasca", "vorbească", "baietii", "băieții", "aseara", "aseară", "intorci", "întorci",
            "draguta", "drăguță", "intelege", "înțelege", "sfarsitul", "sfârșitul",
            "parea", "părea", "plecati", "plecați", "functioneaza", "funcționează", "incet", "încet",
            "aparut", "apărut", "cuvantul", "cuvântul", "mancat", "mâncat", "liniste", "liniște",
            "intample", "întâmple", "inchide", "închide", "felicitari", "felicitări", "sangele", "sângele",
            "traiesc", "trăiesc", "cumparat", "cumpărat", "minti", "minți", "sapte", "șapte",
            "cati", "câți", "nascut", "născut", "intoarcem", "întoarcem", "pacat", "păcat",
            "asteptati", "așteptați", "mergeti", "mergeți", "tanar", "tânăr", "stiai", "știai",
            "intalnim", "întâlnim", "deranjeaza", "deranjează", "doriti", "doriți", "intrebi", "întrebi",
            "altii", "alții", "nicaieri", "nicăieri", "iubesti", "iubești", "nimanui", "nimănui",
            "mintit", "mințit", "urmatorul", "următorul", "doresti", "dorești", "astepti", "aștepți",
            "capitanul", "căpitanul", "barbati", "bărbați", "capat", "capăt", "asteptat", "așteptat",
            "inceteaza", "încetează", "batut", "bătut", "intereseaza", "interesează", "iubeste", "iubește",
            "numar", "număr", "iata", "iată", "multumim", "mulțumim", "tinut", "ținut",
            "miscare", "mișcare", "opreste", "oprește", "incoace", "încoace", "ajunga", "ajungă",
            "urmeaza", "urmează", "facea", "făcea", "platesc", "plătesc", "rusine", "rușine",
            "lasati", "lăsați", "randul", "rândul", "parinte", "părinte", "numeste", "numește",
            "mananca", "mănâncă", "cateodata", "câteodată", "casatorit", "căsătorit", "intarziat", "întârziat",
            "presedinte", "președinte", "intalnesc", "întâlnesc", "sotie", "soție", "gandi", "gândi",
            "ofiter", "ofițer", "urmatoarea", "următoarea", "pamantul", "pământul", "asadar", "așadar",
            "razboiul", "războiul", "sef", "șef", "uitati", "uitați", "batran", "bătrân",
            "urmarit", "urmărit", "raspunsul", "răspunsul"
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
