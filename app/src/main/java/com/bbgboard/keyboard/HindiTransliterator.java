package com.bbgboard.keyboard;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Hindi typed with English letters ("abc → हिन्दी"): turns the roman spelling people use in chats
 * ("kaise ho", "accha", "nahi") into Hindi words.
 *
 * <p>Every word of dict_hi.txt is indexed by a loose key of how it is usually written in English
 * letters: long and short vowels are the same, the vowel "a" is ignored (so "khana", "khaana" and
 * "kahna" all find their words), a nasal may be typed or not, and w/v, f/ph, z/j are one letter.
 * The words that share the typed key are ranked by how close their usual roman spelling is to what
 * was typed and by how common they are. When no word fits, the letters are written out by rule
 * (n before a consonant is ं, a final "a" or "i" is ा or ी, T D N are ट ड ण).
 *
 * <p>Pure JVM: no Android imports, so it is tested directly.
 */
final class HindiTransliterator {

    private static volatile HindiTransliterator instance;
    private static volatile boolean loading = false;

    private final String[] words;
    private final String[] casual;
    private final Map<String, int[]> byKey;
    private final Map<String, int[]> byLooseKey;

    /** The loaded transliterator, or null while dict_hi.txt is still being read. */
    static HindiTransliterator get() {
        return instance;
    }

    /** Reads dict_hi.txt on a background thread, once. */
    static void loadAsync(final java.util.function.Supplier<InputStream> open) {
        if (instance != null || loading) return;
        loading = true;
        Thread t = new Thread(() -> {
            try (InputStream in = open.get()) {
                if (in != null) instance = fromStream(in);
            } catch (Exception e) {
                AppLogger.log("HindiTransliterator", "loadAsync()", e);
            } finally {
                loading = false;
            }
        }, "bkey-hindi-translit");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    static HindiTransliterator fromStream(InputStream in) throws java.io.IOException {
        List<String> list = new ArrayList<>(32768);
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (!line.isEmpty()) list.add(line.split("\\s+")[0]);
        }
        return new HindiTransliterator(list);
    }

    /** {@code wordsByFrequency}: most common first, as in dict_hi.txt. */
    HindiTransliterator(List<String> wordsByFrequency) {
        int n = wordsByFrequency.size();
        words = new String[n];
        casual = new String[n];
        Map<String, List<Integer>> k1 = new HashMap<>();
        Map<String, List<Integer>> k2 = new HashMap<>();
        for (int i = 0; i < n; i++) {
            String w = Normalizer.normalize(wordsByFrequency.get(i), Normalizer.Form.NFC);
            words[i] = w;
            String withNasal = casual(w, true);
            String noNasal = casual(w, false);
            casual[i] = withNasal;
            add(k1, key(withNasal, false), i);
            add(k1, key(noNasal, false), i);
            add(k2, key(withNasal, true), i);
            add(k2, key(noNasal, true), i);
        }
        byKey = freeze(k1);
        byLooseKey = freeze(k2);
    }

    private static void add(Map<String, List<Integer>> m, String k, int i) {
        if (k.isEmpty()) return;
        List<Integer> l = m.get(k);
        if (l == null) { l = new ArrayList<>(2); m.put(k, l); }
        if (l.isEmpty() || l.get(l.size() - 1) != i) l.add(i);
    }

    private static Map<String, int[]> freeze(Map<String, List<Integer>> m) {
        Map<String, int[]> out = new HashMap<>(m.size() * 2);
        for (Map.Entry<String, List<Integer>> e : m.entrySet()) {
            List<Integer> l = e.getValue();
            int[] a = new int[l.size()];
            for (int i = 0; i < a.length; i++) a[i] = l.get(i);
            out.put(e.getKey(), a);
        }
        return out;
    }

    /** Up to {@code max} Hindi words for the roman spelling, best first; empty when none fits. */
    List<String> candidates(String roman, int max) {
        if (roman == null || roman.isEmpty()) return Collections.emptyList();
        String typed = roman.toLowerCase(Locale.ROOT);
        int[] pool = byKey.get(key(typed, false));
        if (pool == null) pool = byLooseKey.get(key(typed, true));
        if (pool == null) return Collections.emptyList();
        // Score: closeness of the word's usual roman spelling, then how common it is.
        LinkedHashMap<String, Double> best = new LinkedHashMap<>();
        for (int i : pool) {
            double sc = similarity(typed, casual[i]) * 3.0 - Math.log(i + 2) * 0.35;
            Double old = best.get(words[i]);
            if (old == null || sc > old) best.put(words[i], sc);
        }
        List<Map.Entry<String, Double>> sorted = new ArrayList<>(best.entrySet());
        Collections.sort(sorted, (a, b) -> Double.compare(b.getValue(), a.getValue()));
        List<String> out = new ArrayList<>(max);
        for (int i = 0; i < sorted.size() && out.size() < max; i++) out.add(sorted.get(i).getKey());
        return out;
    }

    /** 2 * common letters / total letters, in order (longest common subsequence). */
    static double similarity(String a, String b) {
        int n = a.length(), m = b.length();
        if (n == 0 || m == 0) return 0;
        int[] prev = new int[m + 1], cur = new int[m + 1];
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                cur[j] = a.charAt(i - 1) == b.charAt(j - 1) ? prev[j - 1] + 1 : Math.max(prev[j], cur[j - 1]);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return 2.0 * prev[m] / (n + m);
    }

    // ---- How a Hindi word is usually written in English letters ----

    private static final char VIRAMA = '्';
    private static final char NUKTA = '़';
    private static final Map<Character, String> CONS = new HashMap<>();
    private static final Map<Character, String> NUKTA_CONS = new HashMap<>();
    private static final Map<Character, String> SIGN = new HashMap<>();
    private static final Map<Character, String> INDEP = new HashMap<>();
    static {
        String[] c = {"क", "k", "ख", "kh", "ग", "g", "घ", "gh", "ङ", "n", "च", "ch", "छ", "chh", "ज", "j",
                "झ", "jh", "ञ", "n", "ट", "t", "ठ", "th", "ड", "d", "ढ", "dh", "ण", "n", "त", "t", "थ", "th",
                "द", "d", "ध", "dh", "न", "n", "प", "p", "फ", "ph", "ब", "b", "भ", "bh", "म", "m", "य", "y",
                "र", "r", "ल", "l", "व", "v", "श", "sh", "ष", "sh", "स", "s", "ह", "h", "ळ", "l",
                // Precomposed nukta letters: क़ ख़ ग़ ज़ ड़ ढ़ फ़ य़
                "क़", "q", "ख़", "kh", "ग़", "g", "ज़", "z", "ड़", "d", "ढ़", "dh",
                "फ़", "f", "य़", "y"};
        for (int i = 0; i + 1 < c.length; i += 2) CONS.put(c[i].charAt(0), c[i + 1]);
        String[] nk = {"क", "q", "ख", "kh", "ग", "g", "ज", "z", "ड", "d", "ढ", "dh", "फ", "f", "य", "y"};
        for (int i = 0; i + 1 < nk.length; i += 2) NUKTA_CONS.put(nk[i].charAt(0), nk[i + 1]);
        String[] s = {"ा", "aa", "ि", "i", "ी", "ee", "ु", "u", "ू", "oo", "े", "e", "ै", "ai", "ो", "o",
                "ौ", "au", "ृ", "ri", "ॅ", "e", "ॉ", "o"};
        for (int i = 0; i + 1 < s.length; i += 2) SIGN.put(s[i].charAt(0), s[i + 1]);
        String[] v = {"अ", "a", "आ", "aa", "इ", "i", "ई", "ee", "उ", "u", "ऊ", "oo", "ए", "e", "ऐ", "ai",
                "ओ", "o", "औ", "au", "ऋ", "ri", "ऑ", "o", "ऍ", "e"};
        for (int i = 0; i + 1 < v.length; i += 2) INDEP.put(v[i].charAt(0), v[i + 1]);
    }

    private static final int C = 1, S = 2, V = 3, N = 4, X = 5;

    /**
     * The usual roman spelling of a Hindi word, with Hindi schwa deletion: the inherent "a" is
     * dropped at the end of a word and between a vowel and a consonant that has its own vowel
     * ("kahna" for कहना, "samajh" for समझ, "ladka" for लड़का).
     */
    static String casual(String w, boolean withNasal) {
        int len = w.length();
        int[] type = new int[len];
        String[] lat = new String[len];
        int n = 0;
        for (int i = 0; i < len; i++) {
            char ch = w.charAt(i);
            String cons = CONS.get(ch);
            if (cons != null) {
                if (i + 1 < len && w.charAt(i + 1) == NUKTA) {
                    String nk = NUKTA_CONS.get(ch);
                    if (nk != null) cons = nk;
                    i++;
                }
                type[n] = C; lat[n++] = cons;
            } else if (ch == VIRAMA) {
                type[n] = X; lat[n++] = "";
            } else if (SIGN.containsKey(ch)) {
                type[n] = S; lat[n++] = SIGN.get(ch);
            } else if (INDEP.containsKey(ch)) {
                type[n] = V; lat[n++] = INDEP.get(ch);
            } else if (ch == 'ं' || ch == 'ँ') {
                type[n] = N; lat[n++] = "n";
            } else if (ch == 'ः') {
                type[n] = N; lat[n++] = "h";
            }
        }
        boolean[] keep = new boolean[n];
        for (int j = n - 1; j >= 0; j--) {
            if (type[j] != C) continue;
            int next = j + 1 < n ? type[j + 1] : 0;
            if (next == S || next == X || next == 0) { keep[j] = false; continue; }
            keep[j] = true;
            if (next == N || j == 0) continue;
            int prev = type[j - 1];
            if (prev == X) continue;
            if (next == C) {
                int after = j + 2 < n ? type[j + 2] : 0;
                boolean nextHasVowel = after == S || after == V || after == N || (after == C && keep[j + 1]);
                if (nextHasVowel) keep[j] = false;
            }
        }
        StringBuilder sb = new StringBuilder(len * 2);
        for (int j = 0; j < n; j++) {
            if (type[j] == C) {
                sb.append(lat[j]);
                if (keep[j]) sb.append('a');
            } else if (type[j] == S || type[j] == V) {
                sb.append(lat[j]);
            } else if (type[j] == N && withNasal) {
                sb.append(lat[j]);
            }
        }
        return sb.toString().replace("aa", "a").replace("ee", "i").replace("oo", "u");
    }

    /** Loose key shared by all the ways a word is typed in English letters. */
    static String key(String roman, boolean dropH) {
        String r = roman.toLowerCase(Locale.ROOT);
        r = r.replace('w', 'v').replace("ph", "f").replace('z', 'j').replace('q', 'k').replace("x", "ks");
        r = r.replaceAll("c+h+", "ch");
        r = r.replaceAll("(ch|kh|gh|jh|th|dh|bh|sh)\\1+", "$1");
        r = r.replaceAll("([kgjtdpbs])\\1h", "$1h");
        r = r.replace("ee", "i").replace("ii", "i").replace("oo", "u").replace("uu", "u");
        r = r.replace("ai", "E").replace("ei", "E").replace("ae", "E")
                .replace("au", "O").replace("ou", "O").replace("aw", "O");
        r = r.replace('e', 'E').replace('o', 'O');
        StringBuilder sb = new StringBuilder(r.length() + 1);
        int i = 0;
        if (r.startsWith("a")) {
            sb.append('A');
            while (i < r.length() && r.charAt(i) == 'a') i++;
        }
        for (; i < r.length(); i++) {
            char ch = r.charAt(i);
            if (ch == 'a') continue;
            if (dropH && ch == 'h') continue;
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) == ch) continue;
            sb.append(ch);
        }
        return sb.toString();
    }

    // ---- Writing letters out by rule, for words not in the list ----

    private static final String[][] F_CONS = {
            {"ksh", "क्ष"}, {"chh", "छ"}, {"Sh", "ष"}, {"Th", "ठ"}, {"Dh", "ढ"},
            {"kh", "ख"}, {"gh", "घ"}, {"ch", "च"}, {"jh", "झ"}, {"th", "थ"}, {"dh", "ध"}, {"ph", "फ"},
            {"bh", "भ"}, {"sh", "श"}, {"gy", "ज्ञ"},
            {"k", "क"}, {"g", "ग"}, {"c", "च"}, {"j", "ज"}, {"T", "ट"}, {"D", "ड"}, {"N", "ण"},
            {"t", "त"}, {"d", "द"}, {"n", "न"}, {"p", "प"}, {"f", "फ़"}, {"b", "ब"}, {"m", "म"},
            {"y", "य"}, {"r", "र"}, {"l", "ल"}, {"v", "व"}, {"w", "व"}, {"s", "स"}, {"h", "ह"},
            {"z", "ज़"}, {"q", "क़"}, {"x", "क्स"}};
    // {roman, independent letter, sign after a consonant}
    private static final String[][] F_VOW = {
            {"aa", "आ", "ा"}, {"ai", "ऐ", "ै"}, {"au", "औ", "ौ"}, {"ee", "ई", "ी"}, {"ii", "ई", "ी"},
            {"oo", "ऊ", "ू"}, {"uu", "ऊ", "ू"}, {"A", "आ", "ा"}, {"I", "ई", "ी"}, {"U", "ऊ", "ू"},
            {"a", "अ", ""}, {"i", "इ", "ि"}, {"u", "उ", "ु"}, {"e", "ए", "े"}, {"o", "ओ", "ो"},
            {"E", "ए", "े"}, {"O", "ओ", "ो"}};

    /** The roman letters written out in Devanagari by rule. */
    static String fallback(String roman) {
        StringBuilder out = new StringBuilder();
        boolean afterConsonant = false;   // last output is a consonant still waiting for its vowel
        int i = 0, n = roman.length();
        while (i < n) {
            String[] v = match(F_VOW, roman, i);
            if (v != null) {
                // A final short "a" or "i" is how chats write ा and ी (raha रहा, hindi हिंदी).
                boolean last = i + 1 == n && afterConsonant && out.length() > 1;
                String sign = last && "a".equals(v[0]) ? "ा" : last && "i".equals(v[0]) ? "ी" : v[2];
                if (afterConsonant) out.append(sign);
                else out.append(v[1]);
                afterConsonant = false;
                i += v[0].length();
                continue;
            }
            String[] c = match(F_CONS, roman, i);
            if (c == null) {
                out.append(roman.charAt(i));
                afterConsonant = false;
                i++;
                continue;
            }
            int end = i + c[0].length();
            boolean nextIsConsonant = end < n && match(F_VOW, roman, end) == null && match(F_CONS, roman, end) != null;
            if ("n".equals(c[0]) && nextIsConsonant && (afterConsonant || out.length() > 0)) {
                // n before a consonant: the nasal sign (हिंदी, संग).
                out.append('ं');
                afterConsonant = false;
                i = end;
                continue;
            }
            if (afterConsonant) out.append(VIRAMA);
            out.append(c[1]);
            afterConsonant = true;
            i = end;
        }
        return out.toString();
    }

    private static String[] match(String[][] table, String s, int at) {
        for (String[] e : table) {
            if (s.startsWith(e[0], at)) return e;
        }
        return null;
    }
}
