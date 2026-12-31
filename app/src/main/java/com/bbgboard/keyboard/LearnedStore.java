package com.bbgboard.keyboard;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Where the learned words are kept: a small database, one row per word, so a save writes only the
 * words that changed. The keyboard, the settings screen and the spell checker share it.
 */
final class LearnedStore extends SQLiteOpenHelper {

    /** The preferences file that held the words up to version 348; its lists move here once. */
    static final String OLD_PREFS = "bb_keyboard_learned_prefs";
    private static final String[] OLD_KEYS = {"words_v1", "bigrams_v1", "trigrams_v1", "word_lang_v1", "word_case_v1", "word_day_v1"};
    private static final String WORDS = "words", NEXT = "next_words", NEXT_AFTER_TWO = "next_words_after_two";

    /** Learned data, whole or only the rows that changed (a null value: the row is gone). */
    static final class Data {
        final Map<String, Integer> words = new HashMap<>();
        final Map<String, String> languages = new HashMap<>();
        final Map<String, int[]> cases = new HashMap<>();
        final Map<String, Integer> days = new HashMap<>();
        final Map<String, Map<String, Integer>> next = new HashMap<>();
        final Map<String, Map<String, Integer>> nextAfterTwo = new HashMap<>();
        /** The day each pair typed only once was typed, by the same keys. */
        final Map<String, Map<String, Integer>> nextDays = new HashMap<>();
        final Map<String, Map<String, Integer>> nextAfterTwoDays = new HashMap<>();
        /** The whole data: rows that are not in it are removed. */
        boolean whole = false;
        /** The {@link #revision} this data was read at. */
        int revision;
    }

    private static LearnedStore instance;
    private static String instancePath;

    static synchronized LearnedStore of(Context context) {
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        String path = app.getDatabasePath("learned.db").getPath();
        if (instance == null || !path.equals(instancePath)) {
            instance = new LearnedStore(app);
            instancePath = path;
        }
        return instance;
    }

    private final SharedPreferences oldPrefs;
    private volatile int revision = 1;

    private LearnedStore(Context app) {
        super(app, "learned.db", null, 2);
        oldPrefs = app.getSharedPreferences(OLD_PREFS, Context.MODE_PRIVATE);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + WORDS + " (word TEXT PRIMARY KEY, count INTEGER NOT NULL, languages TEXT,"
                + " small INTEGER, capital INTEGER, day INTEGER) WITHOUT ROWID");
        db.execSQL("CREATE TABLE " + NEXT + " (before TEXT PRIMARY KEY, words TEXT NOT NULL, days TEXT) WITHOUT ROWID");
        db.execSQL("CREATE TABLE " + NEXT_AFTER_TWO + " (before TEXT PRIMARY KEY, words TEXT NOT NULL, days TEXT) WITHOUT ROWID");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        if (from >= 2) return;
        for (String table : new String[]{NEXT, NEXT_AFTER_TWO}) db.execSQL("ALTER TABLE " + table + " ADD COLUMN days TEXT");
    }

    /** Changes with every save, so a reader knows when what it holds is out of date. */
    int revision() {
        return revision;
    }

    /** Everything that is saved. */
    synchronized Data load() {
        Data old = moveOldPrefs();
        if (old != null) return old;
        Data d = new Data();
        d.whole = true;
        d.revision = revision;
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(WORDS, new String[]{"word", "count", "languages", "small", "capital", "day"},
                null, null, null, null, null)) {
            while (c.moveToNext()) {
                String w = c.getString(0);
                d.words.put(w, c.getInt(1));
                if (!c.isNull(2)) d.languages.put(w, c.getString(2));
                if (!c.isNull(3)) d.cases.put(w, new int[]{c.getInt(3), c.getInt(4)});
                if (!c.isNull(5)) d.days.put(w, c.getInt(5));
            }
        }
        readNext(db, NEXT, d.next, d.nextDays);
        readNext(db, NEXT_AFTER_TWO, d.nextAfterTwo, d.nextAfterTwoDays);
        return d;
    }

    private static void readNext(SQLiteDatabase db, String table, Map<String, Map<String, Integer>> out,
                                 Map<String, Map<String, Integer>> days) {
        try (Cursor c = db.query(table, new String[]{"before", "words", "days"}, null, null, null, null, null)) {
            while (c.moveToNext()) {
                try {
                    out.put(c.getString(0), counts(new JSONObject(c.getString(1))));
                    if (!c.isNull(2)) days.put(c.getString(0), counts(new JSONObject(c.getString(2))));
                } catch (JSONException e) {
                    AppLogger.log("LearnedStore", "readNext()", e);
                }
            }
        }
    }

    /** Every word and how often it was typed. */
    synchronized Map<String, Integer> wordCounts() {
        Data old = moveOldPrefs();
        if (old != null) return old.words;
        Map<String, Integer> out = new HashMap<>();
        try (Cursor c = getReadableDatabase().query(WORDS, new String[]{"word", "count"}, null, null, null, null, null)) {
            while (c.moveToNext()) out.put(c.getString(0), c.getInt(1));
        }
        return out;
    }

    /** The words that followed this one, with how often; empty when none. */
    synchronized Map<String, Integer> nextWords(String before) {
        moveOldPrefs();
        try (Cursor c = getReadableDatabase().query(NEXT, new String[]{"words"}, "before = ?", new String[]{before},
                null, null, null)) {
            return c.moveToFirst() ? counts(new JSONObject(c.getString(0))) : new HashMap<>();
        } catch (JSONException | RuntimeException e) {
            AppLogger.log("LearnedStore", "nextWords()", e);
            return new HashMap<>();
        }
    }

    /** Saves the rows in one step: all of them or, if it fails, none. Returns whether it worked. */
    synchronized boolean save(Data d) {
        SQLiteDatabase db;
        try {
            db = getWritableDatabase();
            db.beginTransaction();
        } catch (RuntimeException e) {
            AppLogger.log("LearnedStore", "save() open", e);
            return false;
        }
        try {
            if (d.whole) for (String table : new String[]{WORDS, NEXT, NEXT_AFTER_TWO}) db.delete(table, null, null);
            ContentValues row = new ContentValues();
            for (Map.Entry<String, Integer> e : d.words.entrySet()) {
                String w = e.getKey();
                if (e.getValue() == null) {
                    db.delete(WORDS, "word = ?", new String[]{w});
                    continue;
                }
                int[] letterCase = d.cases.get(w);
                row.clear();
                row.put("word", w);
                row.put("count", e.getValue());
                row.put("languages", d.languages.get(w));
                row.put("small", letterCase == null ? null : letterCase[0]);
                row.put("capital", letterCase == null ? null : letterCase[1]);
                row.put("day", d.days.get(w));
                db.insertWithOnConflict(WORDS, null, row, SQLiteDatabase.CONFLICT_REPLACE);
            }
            writeNext(db, NEXT, d.next, d.nextDays);
            writeNext(db, NEXT_AFTER_TWO, d.nextAfterTwo, d.nextAfterTwoDays);
            db.setTransactionSuccessful();
        } catch (RuntimeException e) {
            AppLogger.log("LearnedStore", "save()", e);
            return false;
        } finally {
            db.endTransaction();
        }
        revision++;
        return true;
    }

    private static void writeNext(SQLiteDatabase db, String table, Map<String, Map<String, Integer>> rows,
                                  Map<String, Map<String, Integer>> days) {
        ContentValues row = new ContentValues();
        for (Map.Entry<String, Map<String, Integer>> e : rows.entrySet()) {
            if (e.getValue() == null || e.getValue().isEmpty()) {
                db.delete(table, "before = ?", new String[]{e.getKey()});
                continue;
            }
            row.clear();
            row.put("before", e.getKey());
            row.put("words", new JSONObject(e.getValue()).toString());
            Map<String, Integer> d = days.get(e.getKey());
            row.put("days", d == null || d.isEmpty() ? null : new JSONObject(d).toString());
            db.insertWithOnConflict(table, null, row, SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    // ---- The lists of version 348 and earlier ----

    /**
     * Moves the lists of an earlier version here and returns them, or null when there are none.
     * They are taken out of the preferences only after they are safely saved here.
     */
    private Data moveOldPrefs() {
        boolean any = false;
        for (String k : OLD_KEYS) any |= oldPrefs.contains(k);
        if (!any) return null;
        Data d = new Data();
        d.whole = true;
        for (Map.Entry<String, Integer> e : counts(oldList("words_v1")).entrySet()) d.words.put(e.getKey(), e.getValue());
        readOldNext("bigrams_v1", d.next);
        readOldNext("trigrams_v1", d.nextAfterTwo);
        JSONObject languages = oldList("word_lang_v1"), cases = oldList("word_case_v1");
        for (Iterator<String> it = languages.keys(); it.hasNext(); ) {
            String w = it.next();
            if (d.words.containsKey(w)) d.languages.put(w, languages.optString(w));
        }
        for (Iterator<String> it = cases.keys(); it.hasNext(); ) {
            String w = it.next();
            String[] v = cases.optString(w, "").split(",");
            if (v.length != 2 || !d.words.containsKey(w)) continue;
            try {
                d.cases.put(w, new int[]{Integer.parseInt(v[0]), Integer.parseInt(v[1])});
            } catch (NumberFormatException ignored) {
                // Not a pair of counts.
            }
        }
        for (Map.Entry<String, Integer> e : counts(oldList("word_day_v1")).entrySet()) {
            if (d.words.containsKey(e.getKey())) d.days.put(e.getKey(), e.getValue());
        }
        if (save(d)) {
            SharedPreferences.Editor e = oldPrefs.edit();
            for (String k : OLD_KEYS) e.remove(k);
            e.commit();
        }
        d.revision = revision;
        return d;
    }

    private JSONObject oldList(String key) {
        String s = oldPrefs.getString(key, null);
        try {
            return s == null || s.isEmpty() ? new JSONObject() : new JSONObject(s);
        } catch (JSONException e) {
            AppLogger.log("LearnedStore", "oldList " + key, e);
            return new JSONObject();
        }
    }

    private void readOldNext(String key, Map<String, Map<String, Integer>> out) {
        JSONObject all = oldList(key);
        for (Iterator<String> it = all.keys(); it.hasNext(); ) {
            String before = it.next();
            JSONObject next = all.optJSONObject(before);
            if (next != null) out.put(before, counts(next));
        }
    }

    private static Map<String, Integer> counts(JSONObject o) {
        Map<String, Integer> out = new HashMap<>();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            out.put(k, o.optInt(k, 1));
        }
        return out;
    }
}
