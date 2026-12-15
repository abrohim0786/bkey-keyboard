package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Lightweight, zero-allocation hot-path helper for English (India) multi-Indian-language Roman
 * auto-detection. Tracks the active regional Roman flavor (Hinglish, Benglish, West/North, South)
 * from the previous 1-2 committed words and provides instant next-word predictions and gentle
 * prefix boosts while keeping standard English seamlessly accessible for code-switching.
 */
final class IndianRomanContext {
    private IndianRomanContext() {}

    static final int FLAVOR_NONE = 0;
    static final int FLAVOR_HINGLISH = 1;
    static final int FLAVOR_BENGLISH = 2;
    static final int FLAVOR_WEST_NORTH = 3;
    static final int FLAVOR_SOUTH = 4;

    private static final Map<String, Integer> WORD_FLAVOR = new HashMap<>(512);
    private static final Map<String, String[]> NEXT_WORDS = new HashMap<>(128);

    static {
        addFlavor(FLAVOR_HINGLISH,
                "kya", "hai", "hain", "nahi", "nhi", "haan", "acha", "accha", "achha", "theek",
                "kaise", "kaisa", "kaisi", "kahan", "kaha", "kyun", "kyu", "kab", "aaj", "abhi",
                "phir", "fir", "bahut", "bohot", "thoda", "thodi", "zyada", "jyada", "bilkul",
                "pakka", "karo", "karna", "karke", "kiya", "raha", "rahe", "rahi", "mera", "meri",
                "mere", "tera", "teri", "tere", "tum", "tumhara", "tumhari", "aap", "aapka",
                "aapki", "hum", "hamara", "humara", "woh", "yeh", "iska", "uska", "chalo", "suno",
                "batao", "bhej", "bhejo", "milte", "hogaya", "hogayi", "gaya", "gayi", "samajh",
                "pata", "chahiye", "sab", "kuch", "koi", "wala", "wali", "wale", "pehle", "baad",
                "saath", "liye", "lekin", "aur", "bhi", "toh", "mein", "ghar", "kaam", "paisa",
                "paise", "dost", "pyaar", "pyar", "dil", "khana", "paani", "subah", "shaam",
                "raat", "bhai", "bhaiya", "yaar", "shukriya", "dhanyavaad", "zaroor", "zaroori",
                "assalamualaikum", "walaikum", "inshallah", "mashallah", "alhamdulillah", "ameen",
                "khuda", "hafiz", "janab", "jaldi", "wapas", "baat", "hoon", "nahin", "karunga",
                "karungi", "karenge", "bata", "bhejdo", "milenge", "badhiya", "badiya", "zabardast",
                "khush", "neend", "gussa", "baarish", "mausam", "salam", "salaam", "namaste");

        addFlavor(FLAVOR_BENGLISH,
                "ami", "tumi", "apni", "tui", "amra", "tomra", "amar", "tomar", "apnar", "amader",
                "tomader", "amake", "tomake", "apnake", "kemon", "kamon", "acho", "achen", "achis",
                "achi", "achhi", "bhalo", "valo", "kothay", "kothai", "kobe", "keno", "korcho",
                "korchi", "korbo", "korechi", "korte", "koro", "jabo", "jacchi", "jachi", "asbo",
                "aschi", "eso", "aso", "hobe", "hoyeche", "hoyni", "holo", "hocche", "cholo",
                "dada", "didi", "bondhu", "bari", "khabar", "kheyecho", "kheyechi", "khabo",
                "ekhon", "pore", "ajke", "aajke", "kalke", "onek", "ektu", "darun", "khub", "taka",
                "poisa", "bujhte", "bujhechi", "parchi", "parbo", "bolcho", "bolchi", "bolbo",
                "bolo", "shono", "shuno", "dekha", "pathao", "pathiyechi", "dhonnobad", "nomoshkar",
                "adda", "mishti", "sokal", "shokal", "dupur", "bikel", "sondha", "ghum", "ghumo",
                "thako", "theko", "asole", "ekdom", "ache", "lagche", "bhalobashi", "valobashi",
                "shuvo", "shubho", "pujo", "jol", "bhat", "khobor", "fatafati", "brishti", "biye");

        addFlavor(FLAVOR_WEST_NORTH,
                "kem", "cho", "chho", "majama", "saras", "aavjo", "su", "bhau", "tai", "kasa",
                "kashi", "ahes", "aahe", "bara", "chhan", "kuthay", "kuthe", "kay", "challay",
                "jevan", "jevlas", "maza", "majha", "tumhi", "aamhi", "paaji", "paji", "veere",
                "pind", "vadiya", "wadiya", "changa", "kiddan", "chaal", "sat", "sri", "akaal",
                "waheguru", "rab", "rakha", "tusi", "tuhada", "ghaint", "sohna", "chaha", "dhokla");

        addFlavor(FLAVOR_SOUTH,
                "macha", "machan", "machi", "anna", "akka", "mava", "bossu", "sari", "illa",
                "ille", "aama", "vanakkam", "nandri", "enna", "epdi", "eppadi", "irukka",
                "irukinga", "iruken", "panna", "pannu", "sollu", "vaanga", "ponga", "romba",
                "nalla", "semma", "saaptiya", "namaskaram", "cheta", "chechi", "adipoli", "pwoli",
                "entha", "sukham", "aano", "aanu", "sheri", "njan", "kazhicho", "baagunnara",
                "bagunnara", "bagunna", "ela", "unnaru", "unnav", "chestunnav", "chestunna",
                "cheppu", "tinnava", "avunu", "ledu", "chennagiddira", "chennagide", "hegidira",
                "maga", "saaku", "beku", "howdu", "oota", "maadu", "helu");

        // Benglish next-word predictions
        putNext("kemon", "acho", "lagche", "hobe");
        putNext("kamon", "acho", "lagche", "hobe");
        putNext("ami", "bhalo", "ekhon", "jabo");
        putNext("tumi", "kemon", "kothay", "ki");
        putNext("apni", "kemon", "kothay", "ki");
        putNext("tui", "kemon", "kothay", "ki");
        putNext("bhalo", "achi", "lagche", "thako");
        putNext("valo", "achi", "lagche", "thako");
        putNext("ki", "korcho", "khobor", "hobe");
        putNext("kothay", "acho", "jabo", "geche");
        putNext("amar", "bari", "mone", "sathe");
        putNext("tomar", "kemon", "bari", "sathe");
        putNext("ekhon", "bari", "kothay", "ki");
        putNext("shuvo", "sokal", "ratri", "noboborsho");
        putNext("shubho", "sokal", "ratri", "bijoya");
        putNext("pore", "kotha", "dekha", "korbo");
        putNext("kotha", "hobe", "bolchi", "bolo");
        putNext("dekha", "hobe", "korbo", "holo");
        putNext("khabar", "kheyecho", "khabo", "darun");
        putNext("bujhte", "parchi", "parlam", "parbo");
        putNext("cholo", "jai", "dekhi", "kotha");
        putNext("khub", "bhalo", "sundor", "darun");
        putNext("onek", "dhonnobad", "bhalo", "din");
        putNext("ekdom", "thik", "bhalo", "darun");
        putNext("thik", "ache", "hai", "hoon");

        // Hinglish / Roman Urdu next-word predictions
        putNext("kya", "kar", "hua", "haal");
        putNext("kaise", "ho", "hai", "karna");
        putNext("kaisa", "hai", "laga", "chal");
        putNext("kaisi", "ho", "hai", "lagi");
        putNext("theek", "hai", "hoon", "ache");
        putNext("sab", "theek", "kuch", "log");
        putNext("kahan", "ho", "hai", "gaye");
        putNext("kaha", "ho", "hai", "gaye");
        putNext("koi", "baat", "nahi", "problem");
        putNext("baat", "nahi", "hai", "kar");
        putNext("kuch", "nahi", "bhi", "toh");
        putNext("bahut", "accha", "badiya", "din");
        putNext("bohot", "accha", "badiya", "din");
        putNext("khana", "khaya", "khao", "banao");
        putNext("ghar", "pe", "pahunch", "ja");
        putNext("jaldi", "aao", "karo", "bhejo");
        putNext("chalo", "theek", "milte", "chal");
        putNext("abhi", "tak", "ghar", "aa");
        putNext("kal", "milte", "subah", "shaam");
        putNext("aaj", "kal", "raat", "subah");
        putNext("mera", "ghar", "naam", "phone");
        putNext("aap", "kaise", "kahan", "kya");
        putNext("tum", "kaise", "kahan", "kya");
        putNext("bhai", "kya", "kaise", "kahan");
        putNext("yaar", "kya", "kaise", "bhai");
        putNext("assalamualaikum", "bhai", "ji", "kaise");
        putNext("khuda", "hafiz", "khair", "kare");
        putNext("inshallah", "zaroor", "kal", "sab");
        putNext("shukriya", "bhai", "ji", "yaar");
        putNext("samajh", "gaya", "nahi", "aaya");
        putNext("pata", "nahi", "hai", "chala");

        // Gujarati, Marathi, Punjabi Roman next-word predictions
        putNext("kem", "cho", "chho", "che");
        putNext("su", "khabar", "che", "chale");
        putNext("majama", "cho", "chhu", "che");
        putNext("kasa", "ahes", "kay", "aahe");
        putNext("kashi", "ahes", "aahe", "ahe");
        putNext("kay", "challay", "karto", "bara");
        putNext("kiddan", "paaji", "veere", "haal");
        putNext("sat", "sri", "akaal", "nam");
        putNext("sri", "akaal", "akal", "ram");
        putNext("rab", "rakha", "mehar", "kare");

        // South Indian Roman next-word predictions
        putNext("epdi", "irukka", "irukinga", "iruku");
        putNext("eppadi", "irukka", "irukinga", "iruku");
        putNext("enna", "panna", "sollu", "machan");
        putNext("macha", "epdi", "enna", "vaa");
        putNext("entha", "sukham", "cheyyunnu", "vishesham");
        putNext("sukham", "aano", "aanu", "alle");
        putNext("ela", "unnaru", "unnav", "undi");
        putNext("em", "chestunnav", "cheppu", "ledu");
        putNext("hegidira", "maga", "guru", "anna");

        // Indian English everyday next-word predictions
        putNext("good", "morning", "night", "evening");
        putNext("thank", "you", "god", "so");
        putNext("happy", "birthday", "diwali", "holi");
        putNext("how", "are", "is", "much");
        putNext("please", "send", "call", "check");
        putNext("see", "you", "soon", "tomorrow");
        putNext("take", "care", "it", "time");
        putNext("let", "me", "us", "him");
        putNext("on", "the", "my", "time");
    }

    private static void addFlavor(int flavor, String... words) {
        Integer f = flavor;
        for (String w : words) WORD_FLAVOR.put(w, f);
    }

    private static void putNext(String prev, String... next) {
        NEXT_WORDS.put(prev, next);
    }

    /** Detects the Indian Roman flavor from the previous 1-2 folded words (0 = none/English). */
    static int detectFlavor(String prevLower, String prev2Lower) {
        if (prevLower != null && !prevLower.isEmpty()) {
            Integer f = WORD_FLAVOR.get(prevLower);
            if (f != null) return f;
        }
        if (prev2Lower != null && !prev2Lower.isEmpty()) {
            Integer f = WORD_FLAVOR.get(prev2Lower);
            if (f != null) return f;
        }
        return FLAVOR_NONE;
    }

    /** Returns the flavor tag of a single folded word (0 if neutral/English). */
    static int wordFlavor(String wordLower) {
        if (wordLower == null || wordLower.isEmpty()) return FLAVOR_NONE;
        Integer f = WORD_FLAVOR.get(wordLower);
        return f != null ? f : FLAVOR_NONE;
    }

    /** Gentle score boost when a candidate matches the currently detected regional Roman flavor. */
    static int flavorBoost(int activeFlavor, String candidateLower) {
        if (activeFlavor == FLAVOR_NONE || candidateLower == null || candidateLower.isEmpty()) return 0;
        Integer f = WORD_FLAVOR.get(candidateLower);
        return (f != null && f == activeFlavor) ? 28 : 0;
    }

    /** Instant next-word continuations after space, or null if none registered for prevLower. */
    static String[] nextWordsFor(String prevLower) {
        if (prevLower == null || prevLower.isEmpty()) return null;
        return NEXT_WORDS.get(prevLower);
    }
}
