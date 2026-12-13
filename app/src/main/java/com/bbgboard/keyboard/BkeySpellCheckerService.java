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
            return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO
                    | SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS, new String[]{fix});
        }
    }
}
