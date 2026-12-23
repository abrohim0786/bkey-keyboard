package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain Catalan misspellings: an everyday word (from the 3,000 most used) typed without its
 * accent, ç or middle dot (tambe -> també, perque -> perquè, pellicula -> pel·lícula). Every pair
 * was checked: the form without marks is rejected by the Catalan Hunspell dictionary (also with a
 * capital), is not a word in any of the keyboard's dictionaries nor common in another language
 * (so Spanish "facil" or Portuguese "aqui" are never changed), and the Catalan list holds no other
 * common word with the same letters. Forms that are real words of their own (mes / més,
 * que / què, esta / està) are never changed.
 */
final class CatalanTypos {
    private CatalanTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "perque", "perquè", "tambe", "també", "despres", "després", "algu", "algú", "voste", "vostè",
            "ningu", "ningú", "germa", "germà", "dema", "demà", "comencar", "començar",
            "hauriem", "hauríem", "habitacio", "habitació", "haura", "haurà", "pellicula", "pel·lícula",
            "aco", "açò", "gairebe", "gairebé", "felic", "feliç", "coneixer", "conèixer",
            "podriem", "podríem", "assassi", "assassí", "dolars", "dòlars", "anire", "aniré",
            "faras", "faràs", "informacio", "informació", "atencio", "atenció", "anira", "anirà",
            "comenca", "comença", "seguent", "següent", "hauras", "hauràs", "relacio", "relació",
            "situacio", "situació", "deixare", "deixaré", "reunio", "reunió",
            "collaboracio", "col·laboració", "pogues", "pogués", "maleida", "maleïda", "carrec", "càrrec",
            "vostes", "vostès", "perillos", "perillós", "decisio", "decisió", "questio", "qüestió",
            "investigacio", "investigació", "missio", "missió", "esperanca", "esperança",
            "posicio", "posició", "estupid", "estúpid", "opcio", "opció", "tindra", "tindrà",
            "princep", "príncep", "collectiu", "col·lectiu", "difusio", "difusió", "veuras", "veuràs",
            "haviem", "havíem", "teniem", "teníem", "estavem", "estàvem", "erem", "érem",
            "sapiga", "sàpiga", "vindra", "vindrà", "comencat", "començat", "opinio", "opinió",
            "enlla", "enllà", "repressio", "repressió", "tindras", "tindràs", "colleccio", "col·lecció",
            "ultims", "últims", "confianca", "confiança", "desapareixer", "desaparèixer", "desti", "destí",
            "operacio", "operació", "amenaca", "amenaça", "neixer", "néixer", "direccio", "direcció",
            "canco", "cançó", "esglesia", "església", "proteccio", "protecció", "perdua", "pèrdua",
            "venjanca", "venjança", "depen", "depèn", "sapigues", "sàpigues", "intencio", "intenció",
            "proposit", "propòsit", "eleccio", "elecció", "comu", "comú", "tornaras", "tornaràs",
            "creixer", "créixer", "bracos", "braços", "comencament", "començament", "camio", "camió",
            "aniras", "aniràs", "obviament", "òbviament", "adreca", "adreça",
            "installacions", "instal·lacions", "meravellos", "meravellós", "sospitos", "sospitós",
            "trobare", "trobaré", "trucare", "trucaré", "accio", "acció", "solucio", "solució",
            "orgullos", "orgullós", "intelligencia", "intel·ligència", "pressio", "pressió",
            "haurieu", "hauríeu", "milio", "milió", "promes", "promès", "ridicul", "ridícul",
            "sensacio", "sensació", "explosio", "explosió", "tripulacio", "tripulació",
            "comencant", "començant", "apareixer", "aparèixer", "gracios", "graciós", "visio", "visió",
            "connexio", "connexió", "estacio", "estació", "collaborar", "col·laborar",
            "illusio", "il·lusió", "traduccio", "traducció", "jardi", "jardí", "televisio", "televisió",
            "guardies", "guàrdies", "declaracio", "declaració", "agafare", "agafaré", "veura", "veurà",
            "cientific", "científic", "installar", "instal·lar", "collectiva", "col·lectiva",
            "cameres", "càmeres", "poderos", "poderós", "ultimament", "últimament", "voldra", "voldrà",
            "malediccio", "maledicció", "passadis", "passadís", "traicio", "traïció", "nuvia", "núvia",
            "felicos", "feliços", "rapidament", "ràpidament", "rebellio", "rebel·lió", "dolca", "dolça",
            "volgues", "volgués", "llico", "lliçó", "convencut", "convençut", "facilment", "fàcilment",
            "cancons", "cançons", "carrecs", "càrrecs", "explicacio", "explicació", "sorpren", "sorprèn",
            "ereu", "éreu", "proxim", "pròxim", "capacos", "capaços", "consequencies", "conseqüències",
            "fastic", "fàstic", "versio", "versió", "ajudare", "ajudaré", "necessitare", "necessitaré",
            "fastigos", "fastigós", "moriras", "moriràs", "amoinis", "amoïnis", "dificils", "difícils",
            "propies", "pròpies", "divisio", "divisió", "dimensio", "dimensió", "trobaras", "trobaràs",
            "ocea", "oceà", "llanca", "llança", "collaboradors", "col·laboradors", "comenco", "començo",
            "deixaras", "deixaràs", "destruccio", "destrucció", "cientifics", "científics",
            "reputacio", "reputació", "podrieu", "podríeu", "collectius", "col·lectius",
            "invitacio", "invitació", "identificacio", "identificació", "vindras", "vindràs",
            "titol", "títol", "destruit", "destruït", "podiem", "podíem", "anavem", "anàvem",
            "illustracio", "il·lustració", "sollicitar", "sol·licitar", "reconeixer", "reconèixer",
            "recepcio", "recepció", "practicament", "pràcticament", "esforc", "esforç",
            "ensenyare", "ensenyaré", "ocasio", "ocasió", "voliem", "volíem", "agrait", "agraït",
            "compassio", "compassió", "impressio", "impressió", "caldra", "caldrà", "sessio", "sessió",
            "seccio", "secció", "llagrimes", "llàgrimes", "installacio", "instal·lació",
            "ambdos", "ambdós", "basicament", "bàsicament", "asseguranca", "assegurança", "vidua", "vídua",
            "reaccio", "reacció"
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
