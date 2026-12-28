package com.bbgboard.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.service.textservice.SpellCheckerService;
import android.view.textservice.SuggestionsInfo;
import android.view.textservice.TextInfo;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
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
    private SharedPreferences learnedPrefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener learnedPrefsListener = (sp, key) -> {
        if ("words_v1".equals(key)) reloadLearnedWords();
    };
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
        reloadUserWords();
        try {
            learnedPrefs = getApplicationContext().getSharedPreferences("bb_keyboard_learned_prefs", Context.MODE_PRIVATE);
            learnedPrefs.registerOnSharedPreferenceChangeListener(learnedPrefsListener);
        } catch (Exception e) {
            learnedPrefs = null;
        }
        reloadLearnedWords();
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
        if (learnedPrefs != null) {
            try {
                learnedPrefs.unregisterOnSharedPreferenceChangeListener(learnedPrefsListener);
            } catch (Exception ignored) {
                // Already gone.
            }
            learnedPrefs = null;
        }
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

    private void reloadLearnedWords() {
        if (userDictExecutor.isShutdown()) return;
        final Context ctx = getApplicationContext();
        try {
            userDictExecutor.execute(() -> {
                List<String> taught = learnedWords(ctx);
                java.util.Set<String> lower = new java.util.HashSet<>(taught.size() * 2 + 1);
                for (String w : taught) {
                    if (w != null) lower.add(w.toLowerCase(java.util.Locale.ROOT));
                }
                learned = lower;
                SureMisspellings s = lists;
                if (s != null) s.removeRealWords(taught);
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // Shutting down.
        }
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
        // on; a word the user taught is never marked.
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
        List<String> taught = learnedWords(ctx);
        s.removeRealWords(taught);
        java.util.Set<String> lower = new java.util.HashSet<>();
        for (String w : taught) lower.add(w.toLowerCase(java.util.Locale.ROOT));
        learned = lower;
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

    private static List<String> learnedWords(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            SharedPreferences sp = ctx.getSharedPreferences("bb_keyboard_learned_prefs", Context.MODE_PRIVATE);
            String w = sp.getString("words_v1", null);
            if (w == null || w.isEmpty()) return out;
            JSONObject obj = new JSONObject(w);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) out.add(keys.next());
        } catch (Exception e) {
            AppLogger.log("BkeySpellChecker", "learnedWords()", e);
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

    /** Words the user taught the keyboard (lower case): never marked. */
    private static volatile java.util.Set<String> learned = java.util.Collections.emptySet();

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

    /**
     * A word that no turned-on language knows, one letter away from a common word of one of
     * them: that word first, then other close words (up to max); or two common words typed
     * without the space: both, first. Empty for a known word, a word the user taught, a capitalised
     * word (a name or on purpose), or a word with digits or symbols (links, emails).
     */
    @SuppressWarnings("unchecked")
    private List<String> nearNonWord(String typed, List<String> langs, int max) {
        List<String> none = java.util.Collections.emptyList();
        try {
            if (langs == null || typed.length() < 3 || typed.length() >= 25 || !SureMisspellings.isPlainWord(typed)) return none;
            if (!typed.equals(typed.toLowerCase(java.util.Locale.ROOT))) return none;
            if (userWords.contains(typed) || learned.contains(typed)) return none;
            String split = null;
            List<String> best = null, others = new ArrayList<>();
            int bestRank = NEAR_MAX_RANK;
            for (String lang : langs) {
                Object[] d = foldedDict(getApplicationContext(), lang);
                Map<String, Integer> rank = (Map<String, Integer>) d[0];
                if (rank.isEmpty()) continue;
                String t = spellFold(typed, lang);
                if (rank.containsKey(t) || knownWithClitic(t, rank)) return none;   // a real word of a language that is on
                if (!FULL_DICTS.contains(lang)) continue;
                // Two common words without the space between them ("thisis"): the two words,
                // once no turned-on language knows the letters as one word.
                if (split == null && !arabicScript(lang)) {
                    String[] two = SpellNear.missingSpace(t, rank, SPLIT_MAX_RANK,
                            KeyboardPreferences.LANG_EN.equals(lang) || KeyboardPreferences.LANG_EN_IN.equals(lang));
                    if (two != null) {
                        Map<String, String> forms = (Map<String, String>) d[2];
                        String a = forms.get(two[0]), b = forms.get(two[1]);
                        split = (a != null ? a : two[0]) + " " + (b != null ? b : two[1]);
                    }
                }
                // English and Spanish are typed on QWERTY: a slip onto a neighbouring key wins.
                boolean qwerty = KeyboardPreferences.LANG_EN.equals(lang) || KeyboardPreferences.LANG_EN_IN.equals(lang)
                        || KeyboardPreferences.LANG_ES.equals(lang);
                // The close words of this language, best first, each among its common words.
                List<String> words = new ArrayList<>();
                int firstRank = Integer.MAX_VALUE;
                for (String w : SpellNear.nearWords(t, rank, (String) d[1], qwerty, max)) {
                    Integer r = rank.get(w);
                    String form = ((Map<String, String>) d[2]).get(w);
                    boolean ok = r != null && r < NEAR_MAX_RANK && form != null;
                    // Whether a word is marked is decided by the closest word alone, as before.
                    if (words.isEmpty() && firstRank == Integer.MAX_VALUE && !ok) break;
                    if (!ok) continue;
                    if (words.isEmpty()) firstRank = r;
                    words.add(form);
                }
                if (words.isEmpty()) continue;
                if (firstRank < bestRank) {
                    if (best != null) others.addAll(best);
                    best = words;
                    bestRank = firstRank;
                } else {
                    others.addAll(words);
                }
            }
            // The split or the best language's closest word first (the word marked as before),
            // then the other close words, up to max.
            List<String> out = new ArrayList<>();
            if (split != null) out.add(split);
            if (best != null) for (String w : best) if (w != null && !out.contains(w)) out.add(w);
            for (String w : others) if (w != null && !out.contains(w)) out.add(w);
            return out.size() > max ? out.subList(0, max) : out;
        } catch (Exception e) {
            return none;
        }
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

    /** A language's words by their folded form: {rank, letters, folded form → word}. */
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
        Object[] d = new Object[]{rank, SpellNear.alphabetOf(rank.keySet()), word};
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
                    if (userWords.contains(lower) || learned.contains(lower)) fix = null;
                }
            } catch (Exception e) {
                fix = null;
            }
            if (fix == null) {
                // As LatinIME does: a word in none of the dictionaries, one letter away from a
                // common word, is marked with that word.
                List<String> near = s == null || text == null ? java.util.Collections.emptyList()
                        : nearNonWord(text.trim(), enabled, Math.max(1, Math.min(MAX_CHOICES, suggestionsLimit)));
                if (!near.isEmpty()) {
                    return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO
                            | SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS, near.toArray(new String[0]));
                }
                return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY, new String[0]);
            }
            // The certain fix first, then one close word of the same language, if there is one.
            String near = suggestionsLimit > 1 && s != null
                    ? closeWord(text.trim(), fix, s.langFor(text, enabled)) : null;
            String[] out = near == null || near.equalsIgnoreCase(fix) ? new String[]{fix} : new String[]{fix, near};
            return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO
                    | SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS, out);
        }

        /** Each word as above, plus a word typed twice in a row ("the the" → "the"). */
        @Override
        public android.view.textservice.SentenceSuggestionsInfo[] onGetSentenceSuggestionsMultiple(
                TextInfo[] textInfos, int suggestionsLimit) {
            android.view.textservice.SentenceSuggestionsInfo[] base =
                    super.onGetSentenceSuggestionsMultiple(textInfos, suggestionsLimit);
            if (base == null || textInfos == null || !repeatsOk()) return base;
            for (int i = 0; i < base.length && i < textInfos.length; i++) {
                try {
                    base[i] = withRepeats(base[i], textInfos[i]);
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
