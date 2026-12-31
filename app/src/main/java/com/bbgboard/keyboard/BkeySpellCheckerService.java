package com.bbgboard.keyboard;

import android.content.Context;
import android.service.textservice.SpellCheckerService;
import android.view.textservice.SuggestionsInfo;
import android.view.textservice.TextInfo;


import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * bkey's spell checker (chosen by the user in the phone's settings). Very careful on purpose: it
 * underlines only misspellings that are certain (see SureMisspellings) and treats every other
 * word as right, so a real word is never marked. Works offline from the keyboard's own lists.
 */
public class BkeySpellCheckerService extends SpellCheckerService {

    private static volatile SureMisspellings lists;
    private static volatile boolean loading;
    /** Words the user added to the phone's dictionary ("Add to dictionary"): never marked. */
    private static volatile java.util.Set<String> userWords = java.util.Collections.emptySet();
    private android.database.ContentObserver userDictObserver;
    private final android.os.Handler userDictHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable reloadUserWordsRunnable = this::reloadUserWords;
    private final java.util.concurrent.ExecutorService userDictExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "bkey-spell-userdict");
                t.setDaemon(true);
                t.setPriority(Thread.NORM_PRIORITY - 1);
                t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
                return t;
            });

    @Override
    public void onCreate() {
        super.onCreate();
        learned = null;
        reloadUserWords();
        try {
            userDictObserver = new android.database.ContentObserver(userDictHandler) {
                @Override
                public void onChange(boolean selfChange) {
                    userDictHandler.removeCallbacks(reloadUserWordsRunnable);
                    userDictHandler.postDelayed(reloadUserWordsRunnable, 250L);
                }
            };
            getContentResolver().registerContentObserver(android.provider.UserDictionary.Words.CONTENT_URI, true, userDictObserver);
        } catch (Exception e) {
            userDictObserver = null;
        }
    }

    @Override
    public void onDestroy() {
        userDictHandler.removeCallbacks(reloadUserWordsRunnable);
        if (userDictObserver != null) {
            try {
                getContentResolver().unregisterContentObserver(userDictObserver);
            } catch (Exception ignored) {
                // Already gone.
            }
            userDictObserver = null;
        }
        userDictExecutor.shutdownNow();
        super.onDestroy();
    }

    private void reloadUserWords() {
        if (userDictExecutor.isShutdown()) return;
        final Context ctx = getApplicationContext();
        try {
            userDictExecutor.execute(() -> {
                java.util.Set<String> out = new java.util.HashSet<>();
                try (android.database.Cursor c = ctx.getContentResolver().query(android.provider.UserDictionary.Words.CONTENT_URI,
                        new String[]{android.provider.UserDictionary.Words.WORD}, null, null, null)) {
                    if (c != null) {
                        while (c.moveToNext()) {
                            String w = c.getString(0);
                            if (w != null) out.add(w.trim().toLowerCase(java.util.Locale.ROOT));
                        }
                    }
                } catch (Exception e) {
                    // No access to the phone's dictionary: nothing extra to skip.
                }
                userWords = out;
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // Shutting down.
        }
    }

    @Override
    public Session createSession() {
        startLoading(getApplicationContext());
        return new BkeySession();
    }

    /**
     * Loads the lists ahead of time, but only when bkey is the phone's chosen spell checker, so
     * the first words typed are checked too. Anyone not using it pays nothing.
     */
    static void warmUpIfSelected(Context ctx) {
        try {
            String chosen = null;
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                android.view.textservice.TextServicesManager tsm =
                        ctx.getSystemService(android.view.textservice.TextServicesManager.class);
                android.view.textservice.SpellCheckerInfo info = tsm == null ? null : tsm.getCurrentSpellCheckerInfo();
                if (info != null && tsm.isSpellCheckerEnabled()) chosen = info.getPackageName();
            } else {
                chosen = android.provider.Settings.Secure.getString(ctx.getContentResolver(), "selected_spell_checker");
            }
            if (chosen != null && chosen.startsWith(ctx.getPackageName())) startLoading(ctx);
        } catch (Throwable ignored) {
            // Unknown: it loads when the spell checker is first used, as before.
        }
    }

    private static void startLoading(final Context ctx) {
        if (lists != null || loading) return;
        loading = true;
        Thread t = new Thread(() -> {
            try {
                lists = load(ctx);
            } catch (Throwable e) {
                AppLogger.log("BkeySpellChecker", "load()", e);
            } finally {
                loading = false;
            }
        }, "bkey-spell-load");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    private static SureMisspellings load(Context ctx) throws Exception {
        SureMisspellings s = new SureMisspellings();
        s.add(KeyboardPreferences.LANG_EN, EnglishTypos.all());
        // Indian English (LANG_EN_IN) shares English typos while dict_en_in.txt below marks all
        // Indian English / Hinglish / Benglish words as valid so they are never underlined.
        s.add(KeyboardPreferences.LANG_EN_IN, EnglishTypos.all());
        s.add(KeyboardPreferences.LANG_DE, GermanTypos.all());
        s.add(KeyboardPreferences.LANG_IT, ItalianTypos.all());
        s.add(KeyboardPreferences.LANG_PL, PolishTypos.all());
        s.add(KeyboardPreferences.LANG_NL, DutchTypos.all());
        s.add(KeyboardPreferences.LANG_RO, RomanianTypos.all());
        s.add(KeyboardPreferences.LANG_CS, CzechTypos.all());
        s.add(KeyboardPreferences.LANG_CA, CatalanTypos.all());
        s.add(KeyboardPreferences.LANG_SV, SwedishTypos.all());
        s.add(KeyboardPreferences.LANG_HU, HungarianTypos.all());
        s.add(KeyboardPreferences.LANG_SW, SwahiliTypos.all());
        s.add(KeyboardPreferences.LANG_TR, TurkishTypos.all());
        s.add(KeyboardPreferences.LANG_ID, IndonesianTypos.all());
        s.add(KeyboardPreferences.LANG_MS, MalayTypos.all());
        s.add(KeyboardPreferences.LANG_FIL, FilipinoTypos.all());
        s.add(KeyboardPreferences.LANG_RU, RussianTypos.all());
        s.add(KeyboardPreferences.LANG_UK, UkrainianTypos.all());
        s.add(KeyboardPreferences.LANG_EL, GreekTypos.all());
        s.add(KeyboardPreferences.LANG_VI, VietnameseTypos.all());
        s.add(KeyboardPreferences.LANG_PT, PortugueseTypos.all(false));
        s.add(KeyboardPreferences.LANG_PT_BR, PortugueseTypos.all(true));
        s.add(KeyboardPreferences.LANG_FA, FarsiTypos.all());
        s.add(KeyboardPreferences.LANG_BN, BanglaTypos.all());
        // The keyboard's own certain fixes (the ones it auto-corrects with).
        for (String lang : PredictionEngine.SURE_TYPO_LANGS) s.add(lang, PredictionEngine.sureTypos(lang));
        for (String lang : KeyboardPreferences.ALL_LANGUAGES) {
            s.add(lang, readPairs(ctx, "keytypos_" + lang + ".txt"));
        }
        // A form that is a real word in a language's dictionary is not marked while that language is
        // on (nor a word the user taught: see timesTyped).
        String[] files = ctx.getAssets().list("");
        if (files != null) {
            for (String f : files) {
                if (f.startsWith("dict_") && f.endsWith(".txt")) {
                    String code = f.substring(5, f.length() - 4);
                    List<String> words = readWords(ctx, f);
                    s.markRealWords(code, words);
                    if (KeyboardPreferences.LANG_EN.equals(code)) {
                        s.markRealWords(KeyboardPreferences.LANG_EN_IN, words);
                    }
                } else if (f.startsWith("extra_") && f.endsWith(".txt")) {
                    String code = f.substring(6, f.length() - 4);
                    List<String> words = readWords(ctx, f);
                    s.markRealWords(code, words);
                    if (KeyboardPreferences.LANG_EN.equals(code)) {
                        s.markRealWords(KeyboardPreferences.LANG_EN_IN, words);
                    }
                }
            }
        }
        return s;
    }

    private static Map<String, String> readPairs(Context ctx, String asset) {
        Map<String, String> out = new java.util.HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open(asset), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab > 0) out.put(line.substring(0, tab), line.substring(tab + 1).trim());
            }
        } catch (Exception ignored) {
            // This language has no slip list.
        }
        return out;
    }

    private static boolean hasAsset(Context ctx, String asset) {
        try {
            ctx.getAssets().open(asset).close();
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static List<String> readWords(Context ctx, String asset) {
        List<String> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open(asset), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                int sp = line.indexOf(' ');
                if (sp <= 0) {
                    if (seen.add(line.toLowerCase(java.util.Locale.ROOT))) out.add(line);
                    continue;
                }
                String[] parts = line.split("\\s+");
                if (parts.length > 1 && isAllAsciiDigits(parts[1])) {
                    if (seen.add(parts[0].toLowerCase(java.util.Locale.ROOT))) out.add(parts[0]);
                } else {
                    // Multi-word dictionary entry (e.g., Vietnamese phrases in dict_vi.txt): keep each unique token.
                    for (String tok : parts) {
                        if (!tok.isEmpty() && seen.add(tok.toLowerCase(java.util.Locale.ROOT))) out.add(tok);
                    }
                }
            }
        } catch (Exception e) {
            AppLogger.log("BkeySpellChecker", "readWords " + asset, e);
        }
        return out;
    }

    private static boolean isAllAsciiDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    /** Maps legacy Android Indonesian locale code ("in") to KeyboardPreferences.LANG_ID ("id"). */
    static String normalizeSpellLocale(String locale) {
        if (locale == null) return null;
        String trimmed = locale.trim();
        if (trimmed.equalsIgnoreCase("in")
                || trimmed.regionMatches(true, 0, "in_", 0, 3)
                || trimmed.regionMatches(true, 0, "in-", 0, 3)) {
            return KeyboardPreferences.LANG_ID;
        }
        return trimmed;
    }

    /** The words the keyboard learned (lower case) and how often each was typed. */
    private static volatile Map<String, Integer> learned;
    /** The {@link LearnedStore#revision} they were read at: read again when it has moved on. */
    private static volatile int learnedRevision;

    private static int timesTyped(Context ctx, String lower) {
        LearnedStore store = LearnedStore.of(ctx);
        Map<String, Integer> m = learned;
        if (m == null || learnedRevision != store.revision()) {
            m = new java.util.HashMap<>();
            try {
                learnedRevision = store.revision();
                for (Map.Entry<String, Integer> e : store.wordCounts().entrySet()) {
                    m.merge(e.getKey().toLowerCase(java.util.Locale.ROOT), e.getValue(), Integer::sum);
                }
            } catch (Exception e) {
                AppLogger.log("BkeySpellChecker", "timesTyped()", e);
            }
            learned = m;
        }
        Integer c = m.get(lower);
        return c == null ? 0 : c;
    }

    /** The bundled next words of each language: word before → {word after → weight}, folded. */
    private static final Map<String, Map<String, Map<String, Integer>>> bundledPairs = new java.util.concurrent.ConcurrentHashMap<>();
    /** A learned pair counts as much as the strongest bundled one, and more each time it is typed. */
    private static final int LEARNED_PAIR_WEIGHT = 60;

    /** How usual a word is after the one before it; 0 when the two are not known together. */
    private static int pairWeight(Context ctx, String before, String word, String lang) {
        String b = PredictionEngine.fold(before), w = PredictionEngine.fold(word);
        Map<String, Map<String, Integer>> pairs = bundledPairs.computeIfAbsent(lang, l -> readNextWords(ctx, l));
        Map<String, Integer> next = pairs.get(b);
        Integer weight = next == null ? null : next.get(w);
        int out = weight == null ? 0 : weight;
        // What the user usually types after that word, as the keyboard learned it.
        for (Map.Entry<String, Integer> e : LearnedStore.of(ctx).nextWords(b).entrySet()) {
            if (PredictionEngine.fold(e.getKey()).equals(w)) out = Math.max(out, LEARNED_PAIR_WEIGHT + e.getValue());
        }
        return out;
    }

    private static Map<String, Map<String, Integer>> readNextWords(Context ctx, String lang) {
        Map<String, Map<String, Integer>> out = new java.util.HashMap<>();
        for (Map.Entry<String, String> e : readPairs(ctx, "pairs_" + lang + ".txt").entrySet()) {
            String[] next = e.getValue().split(" ");
            Map<String, Integer> m = new java.util.HashMap<>();
            for (int i = 0; i + 1 < next.length; i += 2) {
                try {
                    m.put(PredictionEngine.fold(next[i]), Integer.parseInt(next[i + 1]));
                } catch (NumberFormatException ignored) {
                    // Not a "word weight" pair.
                }
            }
            out.put(PredictionEngine.fold(e.getKey()), m);
        }
        return out;
    }

    // One dictionary per language, loaded only when a misspelling of that language needs a
    // second, close word; at most three kept.
    private static final Map<String, Object[]> nearDicts = new java.util.LinkedHashMap<String, Object[]>(4, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Object[]> eldest) {
            return size() > 4;
        }
    };

    private static Object[] nearDict(Context ctx, String lang) {
        synchronized (nearDicts) {
            Object[] d = nearDicts.get(lang);
            if (d != null) return d;
        }
        List<String> words = readWords(ctx, "dict_" + lang + ".txt");
        Map<String, Integer> rank = new java.util.HashMap<>(words.size() * 2);
        for (int i = 0; i < words.size(); i++) {
            String w = words.get(i).toLowerCase(java.util.Locale.ROOT);
            if (!rank.containsKey(w)) rank.put(w, i);
        }
        Object[] d = new Object[]{rank, SpellNear.alphabetOf(rank.keySet())};
        synchronized (nearDicts) {
            nearDicts.put(lang, d);
        }
        return d;
    }

    /**
     * Languages whose dictionaries are full enough to call a missing word a mistake: the ones the
     * keyboard also auto-corrects to a close word (the others only use their checked lists).
     */
    private static final List<String> FULL_DICTS = java.util.Arrays.asList(KeyboardPreferences.LANG_EN,
            KeyboardPreferences.LANG_EN_IN, KeyboardPreferences.LANG_ES, KeyboardPreferences.LANG_FR,
            KeyboardPreferences.LANG_AR);
    /** The close word must be among a language's most common words. */
    private static final int NEAR_MAX_RANK = 20000;
    /** Each word of a split must be among a language's 2000 most common words. */
    private static final int SPLIT_MAX_RANK = 2000;
    /** Choices offered for a marked word, as LatinIME's spell checker offers up to three. */
    private static final int MAX_CHOICES = 3;
    /** Close words weighed by the word before them, before the best MAX_CHOICES are kept. */
    private static final int CLOSE_WORDS = 8;
    /**
     * A word that opens a sentence may be a name ("Saud", "Rivera"): it is marked only from this
     * length, and next to a word this common.
     */
    private static final int CAPITAL_MIN_LENGTH = 5, CAPITAL_MAX_RANK = 12000;
    /** Typed this often, a word is the user's own, as in the keyboard's suggestions. */
    private static final int TAUGHT_SURELY = 3;
    /** Typed twice is enough, unless the word is one letter from one of these common words. */
    private static final int TAUGHT_NEAR_RANK = 1500;

    /**
     * A word that no turned-on language knows, one letter away from a common word of one of
     * them: that word first, then other close words (up to max); or two common words typed
     * without the space: both, first; or a long word two letters from one common word. Empty for a
     * known word, a word the user taught, a capitalised word (a name or on purpose), or a word with
     * digits or symbols (links, emails). before: the word before it, when known; the close words
     * usual after that word come first. opening: written with a capital at the start of a sentence.
     */
    private List<String> nearNonWord(String typed, List<String> langs, int max, String before, boolean opening) {
        List<String> none = java.util.Collections.emptyList();
        try {
            if (langs == null || typed.length() < 3 || typed.length() >= 25 || !SureMisspellings.isPlainWord(typed)) return none;
            if (!typed.equals(typed.toLowerCase(java.util.Locale.ROOT))) return none;
            if (opening && typed.length() < CAPITAL_MIN_LENGTH) return none;
            if (userWords.contains(typed)) return none;
            int typedTimes = timesTyped(getApplicationContext(), typed);
            if (typedTimes >= TAUGHT_SURELY) return none;
            String key = langs + " " + typed;
            CloseWords near = closeWords.get(key);
            if (near == null) closeWords.put(key, near = findCloseWords(typed, langs));
            if (near.known) return none;
            if (opening && Math.min(near.bestRank, near.twoAwayRank) >= CAPITAL_MAX_RANK) return none;
            String split = opening ? null : near.split;
            if (typedTimes == 2 && split == null && near.bestRank >= TAUGHT_NEAR_RANK) return none;
            // The split or the best language's closest word first (the word marked as before),
            // then the other close words, up to max.
            List<String> out = new ArrayList<>(near.langOf.keySet());
            if (out.isEmpty() && split == null && near.twoAway != null) out.add(near.twoAway);
            // "open the dor" -> "door": what usually follows the word before comes first.
            if (before != null && out.size() > 1) {
                Map<String, Integer> usual = new java.util.HashMap<>();
                for (String w : out) usual.put(w, pairWeight(getApplicationContext(), before, w, near.langOf.get(w)));
                out.sort((a, b) -> Integer.compare(usual.get(b), usual.get(a)));
            }
            if (split != null) {
                out.remove(split);
                out.add(0, split);
            }
            return out.size() > max ? out.subList(0, max) : out;
        } catch (Exception e) {
            return none;
        }
    }

    /** What the dictionaries say about a typed word, whatever is around it. */
    private static final class CloseWords {
        /** A word of a language that is on: nothing else is filled in. */
        boolean known;
        /** Two words typed without the space, or null. */
        String split;
        /** The close words, best first, each with its language. */
        final Map<String, String> langOf = new java.util.LinkedHashMap<>();
        int bestRank = NEAR_MAX_RANK;
        /** A common word two letters away, when there is no closer one. */
        String twoAway;
        int twoAwayRank = Integer.MAX_VALUE;
    }

    /**
     * The words looked up last: a text field asks about the whole sentence again after each
     * change, and the search for close words is the slow part.
     */
    private static final android.util.LruCache<String, CloseWords> closeWords = new android.util.LruCache<>(200);

    @SuppressWarnings("unchecked")
    private CloseWords findCloseWords(String typed, List<String> langs) {
        CloseWords out = new CloseWords();
        for (String lang : langs) {
            Map<String, Integer> rank = (Map<String, Integer>) foldedDict(getApplicationContext(), lang)[0];
            String t = spellFold(typed, lang);
            if (rank.containsKey(t) || knownWithClitic(t, rank)
                    || (KeyboardPreferences.LANG_AR.equals(lang) && knownInSpokenArabic(t, rank))) {
                out.known = true;
                return out;
            }
        }
        Map<String, String> others = new java.util.LinkedHashMap<>();
        for (String lang : langs) {
            if (!FULL_DICTS.contains(lang)) continue;
            Object[] d = foldedDict(getApplicationContext(), lang);
            Map<String, Integer> rank = (Map<String, Integer>) d[0];
            Map<String, String> forms = (Map<String, String>) d[2];
            if (rank.isEmpty()) continue;
            String t = spellFold(typed, lang);
            // Two common words without the space between them ("thisis"): the two words.
            if (out.split == null && !arabicScript(lang)) {
                String[] two = SpellNear.missingSpace(t, rank, SPLIT_MAX_RANK,
                        KeyboardPreferences.LANG_EN.equals(lang) || KeyboardPreferences.LANG_EN_IN.equals(lang));
                if (two != null) {
                    String a = forms.get(two[0]), b = forms.get(two[1]);
                    out.split = (a != null ? a : two[0]) + " " + (b != null ? b : two[1]);
                }
            }
            // A slip onto a neighbouring key wins (English and Spanish on QWERTY, and Arabic).
            boolean onKeys = KeyboardPreferences.LANG_EN.equals(lang) || KeyboardPreferences.LANG_EN_IN.equals(lang)
                    || KeyboardPreferences.LANG_ES.equals(lang) || KeyboardPreferences.LANG_AR.equals(lang);
            // The close words of this language, best first, each among its common words.
            List<String> words = new ArrayList<>();
            int firstRank = Integer.MAX_VALUE;
            for (String w : SpellNear.nearWords(t, rank, (String) d[1], onKeys, CLOSE_WORDS)) {
                Integer r = rank.get(w);
                String form = forms.get(w);
                boolean ok = r != null && form != null && (r < NEAR_MAX_RANK || SpellNear.dadForZah(t, w));
                // Whether a word is marked is decided by the closest word alone, as before.
                if (words.isEmpty() && !ok) break;
                if (!ok) continue;
                if (words.isEmpty()) firstRank = r;
                words.add(form);
            }
            if (words.isEmpty()) {
                String two = SpellNear.twoEditsAway(t, (Map<Character, List<String>>) d[3], rank);
                if (two != null && rank.get(two) < out.twoAwayRank) {
                    out.twoAway = forms.get(two);
                    out.twoAwayRank = rank.get(two);
                }
                continue;
            }
            // The language with the most common closest word goes first.
            if (firstRank < out.bestRank) {
                Map<String, String> before = new java.util.LinkedHashMap<>(out.langOf);
                out.langOf.clear();
                for (String w : words) out.langOf.put(w, lang);
                before.forEach(others::putIfAbsent);
                out.bestRank = firstRank;
            } else {
                for (String w : words) others.putIfAbsent(w, lang);
            }
        }
        others.forEach(out.langOf::putIfAbsent);
        return out;
    }

    /**
     * app's (a possessive) or l'homme, qu'il (an elision): known when the word inside is, since
     * dictionaries list the word and not each form with an apostrophe.
     */
    static boolean knownWithClitic(String w, Map<String, Integer> rank) {
        int a = w.indexOf('\'');
        if (a <= 0 || a != w.lastIndexOf('\'')) return false;
        if (a == w.length() - 2 && w.charAt(a + 1) == 's') return rank.containsKey(w.substring(0, a));
        return a <= 2 && rank.containsKey(w.substring(a + 1));
    }

    /** ... to me, to you, to him: written joined to the word before it in spoken Arabic. */
    private static final String[] ARABIC_TO_SOMEONE = {"لي", "لك", "له", "لها", "لهم", "لنا", "لكم"};

    /**
     * Spoken Arabic joins to a common word what the dictionary's written Arabic does not: ب, ح or ه
     * before a present verb (بتكون, حيقول) and "to someone" after a word (اكدلي). Known when the
     * common word inside is. w: folded, as the dictionary's words are.
     */
    static boolean knownInSpokenArabic(String w, Map<String, Integer> rank) {
        if (w.length() >= 5 && "بحه".indexOf(w.charAt(0)) >= 0 && "يتنا".indexOf(w.charAt(1)) >= 0
                && rank.getOrDefault(w.substring(1), NEAR_MAX_RANK) < NEAR_MAX_RANK) return true;
        for (String end : ARABIC_TO_SOMEONE) {
            int stem = w.length() - end.length();
            if (stem >= 3 && w.endsWith(end)
                    && rank.getOrDefault(w.substring(0, stem), NEAR_MAX_RANK) < NEAR_MAX_RANK) return true;
        }
        return false;
    }

    /** As LatinIME does: the typographic apostrophe (’) is checked as the plain one ('). */
    static String plainApostrophes(String w) {
        return w == null ? null : w.replace('\u2019', '\'');
    }

    private static boolean arabicScript(String lang) {
        return KeyboardPreferences.LANG_AR.equals(lang) || KeyboardPreferences.LANG_FA.equals(lang)
                || KeyboardPreferences.LANG_UR.equals(lang);
    }

    /**
     * A word as the dictionary check compares it: lower case; in Arabic script the keyboard's own
     * folding (hamza forms, ى/ي) and ة written as ه, the usual ways the same word is written.
     */
    static String spellFold(String w, String lang) {
        if (!arabicScript(lang)) return w.toLowerCase(java.util.Locale.ROOT);
        return PredictionEngine.fold(w).replace('\u0629', '\u0647');
    }

    /** A language's words by their folded form: {rank, letters, folded form → word, longer words by first letter}. */
    private static Object[] foldedDict(Context ctx, String lang) {
        String key = lang + "#folded";
        synchronized (nearDicts) {
            Object[] d = nearDicts.get(key);
            if (d != null) return d;
        }
        List<String> words = readWords(ctx, "dict_" + lang + ".txt");
        if (KeyboardPreferences.LANG_EN_IN.equals(lang)) {
            words = new ArrayList<>(words);
            words.addAll(readWords(ctx, "dict_en.txt"));
            if (hasAsset(ctx, "extra_en.txt")) words.addAll(readWords(ctx, "extra_en.txt"));
        } else if (!words.isEmpty() && hasAsset(ctx, "extra_" + lang + ".txt")) {
            // The language's extra common words count as known too, after the main list.
            words.addAll(readWords(ctx, "extra_" + lang + ".txt"));
        }
        Map<String, Integer> rank = new java.util.HashMap<>(words.size() * 2);
        Map<String, String> word = new java.util.HashMap<>(words.size() * 2);
        for (int i = 0; i < words.size(); i++) {
            String f = spellFold(words.get(i), lang);
            if (!rank.containsKey(f)) { rank.put(f, i); word.put(f, words.get(i)); }
        }
        Object[] d = new Object[]{rank, SpellNear.alphabetOf(rank.keySet()), word, SpellNear.longByFirstLetter(rank)};
        synchronized (nearDicts) {
            nearDicts.put(key, d);
        }
        return d;
    }

    @SuppressWarnings("unchecked")
    private String closeWord(String typed, String fix, String lang) {
        try {
            if (lang == null) return null;
            Object[] d = nearDict(getApplicationContext(), lang);
            String near = SpellNear.nearWord(typed.toLowerCase(java.util.Locale.ROOT),
                    fix.toLowerCase(java.util.Locale.ROOT), (Map<String, Integer>) d[0], (String) d[1]);
            if (near == null) return null;
            if (!typed.isEmpty() && Character.isUpperCase(typed.charAt(0))) {
                near = near.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + near.substring(1);
            }
            return near;
        } catch (Exception e) {
            return null;
        }
    }

    private final class BkeySession extends Session {
        private List<String> enabled;

        @Override
        public void onCreate() {
            try {
                List<String> raw = new KeyboardPreferences(BkeySpellCheckerService.this).getEnabledLanguages();
                if (raw == null) {
                    enabled = null;
                } else {
                    List<String> norm = new ArrayList<>(raw.size());
                    for (String l : raw) {
                        String nl = normalizeSpellLocale(l);
                        if (nl != null && !norm.contains(nl)) norm.add(nl);
                    }
                    enabled = norm;
                    try {
                        String sessionLocale = normalizeSpellLocale(getLocale());
                        if (sessionLocale != null && KeyboardPreferences.LANG_ID.equals(sessionLocale)
                                && !norm.contains(KeyboardPreferences.LANG_ID)) {
                            norm.add(KeyboardPreferences.LANG_ID);
                        }
                    } catch (Exception ignored) {
                        // Unattached IPC adapter (e.g., unit tests): keep enabled languages intact.
                    }
                }
            } catch (Exception e) {
                enabled = null;
            }
        }

        @Override
        public SuggestionsInfo onGetSuggestions(TextInfo textInfo, int suggestionsLimit) {
            SureMisspellings s = lists;
            String text = textInfo == null ? null : plainApostrophes(textInfo.getText());
            String fix = null;
            try {
                if (s != null && text != null) fix = s.check(text, enabled);
                if (fix != null) {
                    String lower = text.trim().toLowerCase(java.util.Locale.ROOT);
                    if (userWords.contains(lower) || timesTyped(getApplicationContext(), lower) >= TAUGHT_SURELY) fix = null;
                }
            } catch (Exception e) {
                fix = null;
            }
            if (fix == null) {
                // As LatinIME does: a word in none of the dictionaries, one letter away from a
                // common word, is marked with that word.
                List<String> near = s == null || text == null ? java.util.Collections.emptyList()
                        : nearNonWord(text.trim(), enabled, choices(suggestionsLimit), null, false);
                if (!near.isEmpty()) return typo(near);
                return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY, new String[0]);
            }
            // The certain fix first, then one close word of the same language, if there is one.
            String near = suggestionsLimit > 1 && s != null
                    ? closeWord(text.trim(), fix, s.langFor(text, enabled)) : null;
            String[] out = near == null || near.equalsIgnoreCase(fix) ? new String[]{fix} : new String[]{fix, near};
            return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO
                    | SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS, out);
        }

        private int choices(int suggestionsLimit) {
            return Math.max(1, Math.min(MAX_CHOICES, suggestionsLimit));
        }

        private SuggestionsInfo typo(List<String> words) {
            return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO
                    | SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS, words.toArray(new String[0]));
        }

        /**
         * What only the sentence can tell: a word with a capital because it opens the sentence is
         * checked too ("Wondow is" → "Window"), and the choices of a marked word follow the word
         * before it.
         */
        private android.view.textservice.SentenceSuggestionsInfo withSentence(
                android.view.textservice.SentenceSuggestionsInfo in, TextInfo ti, int limit) {
            if (in == null || ti == null || lists == null) return in;
            String text = plainApostrophes(ti.getText());
            int n = in.getSuggestionsCount();
            SuggestionsInfo[] infos = new SuggestionsInfo[n];
            int[] offs = new int[n], lens = new int[n];
            boolean changed = false;
            for (int j = 0; j < n; j++) {
                infos[j] = in.getSuggestionsInfoAt(j);
                offs[j] = in.getOffsetAt(j);
                lens[j] = in.getLengthAt(j);
                if (infos[j] == null || lens[j] < 3 || offs[j] < 0 || offs[j] + lens[j] > text.length()) continue;
                String word = text.substring(offs[j], offs[j] + lens[j]);
                String lower = word.toLowerCase(java.util.Locale.ROOT);
                boolean marked = (infos[j].getSuggestionsAttributes() & SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0;
                List<String> words = null;
                if (marked && infos[j].getSuggestionsCount() > 0 && word.equals(lower)) {
                    String before = SpellNear.wordBefore(text, offs[j]);
                    if (before != null && lists.check(word, enabled) == null) {
                        words = nearNonWord(word, enabled, choices(limit), before, false);
                    }
                } else if (!marked && Character.isUpperCase(word.charAt(0)) && word.substring(1).equals(lower.substring(1))
                        && SpellNear.opensSentence(text, offs[j])) {
                    words = new ArrayList<>();
                    for (String w : nearNonWord(lower, enabled, choices(limit), null, true)) {
                        words.add(w.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + w.substring(1));
                    }
                }
                if (words == null || words.isEmpty()) continue;
                SuggestionsInfo si = typo(words);
                si.setCookieAndSequence(infos[j].getCookie(), infos[j].getSequence());
                infos[j] = si;
                changed = true;
            }
            return changed ? new android.view.textservice.SentenceSuggestionsInfo(infos, offs, lens) : in;
        }

        /** Each word as above, then what the sentence adds, and a word typed twice in a row ("the the" → "the"). */
        @Override
        public android.view.textservice.SentenceSuggestionsInfo[] onGetSentenceSuggestionsMultiple(
                TextInfo[] textInfos, int suggestionsLimit) {
            android.view.textservice.SentenceSuggestionsInfo[] base =
                    super.onGetSentenceSuggestionsMultiple(textInfos, suggestionsLimit);
            if (base == null || textInfos == null) return base;
            boolean repeats = repeatsOk();
            for (int i = 0; i < base.length && i < textInfos.length; i++) {
                try {
                    base[i] = withSentence(base[i], textInfos[i], suggestionsLimit);
                    if (repeats) base[i] = withRepeats(base[i], textInfos[i]);
                } catch (Exception e) {
                    // Keep the word results as they are.
                }
            }
            return base;
        }

        // Languages that repeat words on purpose (Indonesian "anak-anak" typed "anak anak",
        // Malay, Filipino, Turkish "yavaş yavaş", Swahili "pole pole", Hinglish "dhire dhire"): with one of them on,
        // repeats are left alone.
        private boolean repeatsOk() {
            if (enabled == null) return false;
            for (String l : new String[]{KeyboardPreferences.LANG_ID, KeyboardPreferences.LANG_MS,
                    KeyboardPreferences.LANG_FIL, KeyboardPreferences.LANG_TR, KeyboardPreferences.LANG_SW,
                    KeyboardPreferences.LANG_HI_LATN}) {
                if (enabled.contains(l)) return false;
            }
            return true;
        }

        private android.view.textservice.SentenceSuggestionsInfo withRepeats(
                android.view.textservice.SentenceSuggestionsInfo in, TextInfo ti) {
            if (in == null || ti == null) return in;
            String text = ti.getText();
            List<int[]> reps = SpellNear.repeats(text);
            if (reps.isEmpty()) return in;
            int n = in.getSuggestionsCount();
            List<SuggestionsInfo> infos = new ArrayList<>();
            List<Integer> offs = new ArrayList<>(), lens = new ArrayList<>();
            for (int j = 0; j < n; j++) {
                int o = in.getOffsetAt(j), l = in.getLengthAt(j);
                boolean inside = false;
                for (int[] r : reps) if (o >= r[0] && o + l <= r[1]) inside = true;
                // A misspelled word inside the pair keeps its own mark, and the pair is not marked.
                if (inside && (in.getSuggestionsInfoAt(j).getSuggestionsAttributes()
                        & SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0) return in;
                if (inside) continue;
                infos.add(in.getSuggestionsInfoAt(j));
                offs.add(o);
                lens.add(l);
            }
            for (int[] r : reps) {
                String pair = text.substring(r[0], r[1]);
                String one = pair.substring(0, pair.indexOf(' '));
                SuggestionsInfo si = new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO
                        | SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS, new String[]{one});
                si.setCookieAndSequence(ti.getCookie(), ti.getSequence());
                infos.add(si);
                offs.add(r[0]);
                lens.add(r[1] - r[0]);
            }
            int[] oa = new int[offs.size()], la = new int[lens.size()];
            for (int j = 0; j < oa.length; j++) { oa[j] = offs.get(j); la[j] = lens.get(j); }
            return new android.view.textservice.SentenceSuggestionsInfo(
                    infos.toArray(new SuggestionsInfo[0]), oa, la);
        }
    }
}
