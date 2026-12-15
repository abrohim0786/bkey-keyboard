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

    @Override
    public void onCreate() {
        super.onCreate();
        reloadUserWords();
        try {
            userDictObserver = new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    reloadUserWords();
                }
            };
            getContentResolver().registerContentObserver(android.provider.UserDictionary.Words.CONTENT_URI, true, userDictObserver);
        } catch (Exception e) {
            userDictObserver = null;
        }
    }

    @Override
    public void onDestroy() {
        if (userDictObserver != null) {
            try {
                getContentResolver().unregisterContentObserver(userDictObserver);
            } catch (Exception ignored) {
                // Already gone.
            }
        }
        super.onDestroy();
    }

    private void reloadUserWords() {
        final Context ctx = getApplicationContext();
        new Thread(() -> {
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
        }, "bkey-spell-userdict").start();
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
        s.add(KeyboardPreferences.LANG_TR, TurkishTypos.all());
        s.add(KeyboardPreferences.LANG_ID, IndonesianTypos.all());
        s.add(KeyboardPreferences.LANG_MS, MalayTypos.all());
        s.add(KeyboardPreferences.LANG_FIL, FilipinoTypos.all());
        s.add(KeyboardPreferences.LANG_RU, RussianTypos.all());
        s.add(KeyboardPreferences.LANG_UK, UkrainianTypos.all());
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
                    s.markRealWords(f.substring(5, f.length() - 4), readWords(ctx, f));
                }
            }
        }
        s.removeRealWords(learnedWords(ctx));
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

    private static List<String> readWords(Context ctx, String asset) {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open(asset), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                int sp = line.indexOf(' ');
                out.add(sp > 0 ? line.substring(0, sp) : line);
            }
        } catch (Exception e) {
            AppLogger.log("BkeySpellChecker", "readWords " + asset, e);
        }
        return out;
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
            return size() > 3;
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
                enabled = new KeyboardPreferences(BkeySpellCheckerService.this).getEnabledLanguages();
            } catch (Exception e) {
                enabled = null;
            }
        }

        @Override
        public SuggestionsInfo onGetSuggestions(TextInfo textInfo, int suggestionsLimit) {
            SureMisspellings s = lists;
            String fix = null;
            try {
                if (s != null && textInfo != null) fix = s.check(textInfo.getText(), enabled);
                if (fix != null && userWords.contains(textInfo.getText().trim().toLowerCase(java.util.Locale.ROOT))) fix = null;
            } catch (Exception e) {
                fix = null;
            }
            if (fix == null) {
                return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY, new String[0]);
            }
            // The certain fix first, then one close word of the same language, if there is one.
            String near = suggestionsLimit > 1 && s != null
                    ? closeWord(textInfo.getText().trim(), fix, s.langFor(textInfo.getText(), enabled)) : null;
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
        // Malay, Filipino, Turkish "yavaş yavaş"): with one of them on, repeats are left alone.
        private boolean repeatsOk() {
            if (enabled == null) return false;
            for (String l : new String[]{KeyboardPreferences.LANG_ID, KeyboardPreferences.LANG_MS,
                    KeyboardPreferences.LANG_FIL, KeyboardPreferences.LANG_TR}) {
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
