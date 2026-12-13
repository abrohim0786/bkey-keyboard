package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain Czech misspellings: an everyday word (the 250 most used) typed without its háček or
 * čárka (dekuji -> děkuji, protoze -> protože, nevim -> nevím). Every pair was checked twice.
 * First automatically: the word without marks is rejected by the Czech Hunspell dictionary (also
 * with a capital), is not a word in any of the keyboard's dictionaries nor common in another
 * language, only one word of the Czech list gives it, and the form with marks is clearly the
 * common one. Forms that are real words of their own (byt / být, je / jé) are never changed.
 * Then by reading each pair again.
 */
final class CzechTypos {
    private CzechTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "kdyz", "když", "protoze", "protože", "vsechno", "všechno", "nevim", "nevím",
            "rict", "říct", "chces", "chceš", "poradku", "pořádku", "nekdo", "někdo",
            "vsichni", "všichni", "myslis", "myslíš", "ktery", "který", "ktere", "které",
            "delat", "dělat", "musime", "musíme", "nemuzu", "nemůžu", "vsechny", "všechny",
            "chtel", "chtěl", "udelat", "udělat", "budes", "budeš", "tvuj", "tvůj",
            "dalsi", "další", "pojd", "pojď", "kvuli", "kvůli", "muzes", "můžeš",
            "zivot", "život", "dekuji", "děkuji", "udelal", "udělal", "jeji", "její",
            "musis", "musíš", "rikal", "říkal", "vubec", "vůbec", "zpatky", "zpátky",
            "vedet", "vědět", "prvni", "první", "muzeme", "můžeme", "vypada", "vypadá",
            "vzdycky", "vždycky", "podivej", "podívej", "pryc", "pryč", "nekdy", "někdy",
            "promin", "promiň", "muzete", "můžete", "ktera", "která", "videt", "vidět",
            "penize", "peníze", "coze", "cože", "pockej", "počkej", "omlouvam", "omlouvám",
            "nejlepsi", "nejlepší", "posledni", "poslední", "rekni", "řekni", "vecer", "večer",
            "chtela", "chtěla", "nekoho", "někoho", "prisel", "přišel", "znamena", "znamená",
            "svuj", "svůj", "zadny", "žádný", "prominte", "promiňte", "najit", "najít",
            "jmeno", "jméno", "zitra", "zítra", "clovek", "člověk", "potrebuju", "potřebuju",
            "meho", "mého", "nemuzes", "nemůžeš", "dekuju", "děkuju", "sveho", "svého",
            "jaky", "jaký", "musite", "musíte", "rikam", "říkám", "doufam", "doufám",
            "stesti", "štěstí", "kteri", "kteří", "vzit", "vzít", "rikala", "říkala",
            "pojdme", "pojďme", "prilis", "příliš", "reknu", "řeknu", "libi", "líbí",
            "uvidime", "uvidíme", "slysel", "slyšel", "udelala", "udělala", "vsem", "všem",
            "nemuze", "nemůže", "podivejte", "podívejte", "pockat", "počkat", "nemas", "nemáš",
            "vcera", "včera", "vidis", "vidíš", "pojdte", "pojďte", "pozdeji", "později",
            "takovy", "takový", "zpet", "zpět", "chapu", "chápu", "zivota", "života",
            "vratit", "vrátit", "delam", "dělám", "cislo", "číslo", "jineho", "jiného",
            "nemuzeme", "nemůžeme", "vsech", "všech", "pozde", "pozdě", "skvely", "skvělý",
            "predtim", "předtím", "vzdyt", "vždyť", "pujdu", "půjdu", "prijde", "přijde",
            "zatim", "zatím", "dovnitr", "dovnitř", "duvod", "důvod", "udelam", "udělám",
            "svym", "svým", "prisla", "přišla", "ctyri", "čtyři", "zbran", "zbraň",
            "nekde", "někde", "driv", "dřív", "delal", "dělal", "zustat", "zůstat",
            "nechces", "nechceš", "tyden", "týden", "nasli", "našli", "jiny", "jiný",
            "nemame", "nemáme", "radsi", "radši", "hrat", "hrát", "nemyslim", "nemyslím",
            "rikas", "říkáš", "tezke", "těžké", "verit", "věřit", "nechtel", "nechtěl",
            "jediny", "jediný", "muzi", "muži", "zpusob", "způsob", "prijit", "přijít",
            "podivat", "podívat", "slecno", "slečno", "chtit", "chtít", "mluvis", "mluvíš",
            "takove", "takové", "delej", "dělej", "pritel", "přítel", "nemela", "neměla",
            "nyni", "nyní", "jidlo", "jídlo", "behem", "během", "nerekl", "neřekl",
            "rikat", "říkat", "pockejte", "počkejte", "jdes", "jdeš", "pripad", "případ",
            "chteji", "chtějí", "nejdriv", "nejdřív", "snazim", "snažím", "panove", "pánové",
            "odejit", "odejít", "zivote", "životě", "potrebovat", "potřebovat", "zdravim", "zdravím",
            "drz", "drž", "vypadas", "vypadáš", "rozumim", "rozumím", "nemuzete", "nemůžete",
            "takova", "taková", "rodice", "rodiče", "poprve", "poprvé", "zacit", "začít",
            "uvnitr", "uvnitř", "jine", "jiné", "jedina", "jediná", "zacal", "začal",
            "nevadi", "nevadí", "pribeh", "příběh", "svych", "svých", "zvlastni", "zvláštní",
            "potrebujes", "potřebuješ", "kapitane", "kapitáne", "vetsi", "větší", "nasla", "našla",
            "nemusis", "nemusíš", "znas", "znáš", "naseho", "našeho", "udelame", "uděláme",
            "vaseho", "vašeho", "prisli", "přišli", "radeji", "raději", "tveho", "tvého",
            "nejaka", "nějaká", "nejspis", "nejspíš", "zpravy", "zprávy", "krome", "kromě",
            "dulezite", "důležité", "nekolik", "několik", "udelali", "udělali", "vsude", "všude",
            "rikaji", "říkají", "alespon", "alespoň", "bezpeci", "bezpečí", "slysela", "slyšela",
            "vidite", "vidíte", "takoveho", "takového", "mrzi", "mrzí", "chteli", "chtěli",
            "navic", "navíc", "moznost", "možnost", "ceho", "čeho", "nedelej", "nedělej",
            "snazi", "snaží", "uverit", "uvěřit", "cemu", "čemu", "zavolam", "zavolám",
            "udelej", "udělej", "pamatujes", "pamatuješ", "tehle", "téhle", "penez", "peněz",
            "zalezi", "záleží", "nebudes", "nebudeš", "mluvi", "mluví", "slyset", "slyšet",
            "svem", "svém", "pujdeme", "půjdeme", "ceka", "čeká", "cekat", "čekat",
            "ktereho", "kterého", "druhe", "druhé", "spatny", "špatný", "pujde", "půjde",
            "vratil", "vrátil", "nemeli", "neměli", "tajemstvi", "tajemství", "zemrel", "zemřel",
            "skole", "škole", "delaji", "dělají", "nechapu", "nechápu", "snazil", "snažil",
            "vratim", "vrátím", "manzel", "manžel", "nerikej", "neříkej", "zpravu", "zprávu",
            "zustan", "zůstaň", "nasich", "našich", "bezte", "běžte", "zatimco", "zatímco",
            "sefe", "šéfe", "blizko", "blízko", "nahodou", "náhodou", "nekam", "někam",
            "nahore", "nahoře", "drzet", "držet"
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
