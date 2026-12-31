package com.bbgboard.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class KeyboardPreferences {

    public static final long OTP_VALIDITY_MS = 60 * 1000L;

    public static final int THEME_BLACKBERRY_DARK = 0;
    public static final int THEME_GBOARD_WHITE = 1;
    public static final int THEME_MIDNIGHT_SLATE = 2;
    public static final int THEME_FOREST_GREEN = 3;
    /** Follows Android's day/night: white by day, Matte black at night. */
    public static final int THEME_AUTO = 4;
    /** Navy to plum gradient with see-through keys. */
    public static final int THEME_GRADIENT = 5;
    /** Deep obsidian AMOLED shell with animated Neo RGB LED lighting and reactive tap waves. */
    public static final int THEME_NEO_RGB_LED = 6;

    public static final int RGB_MODE_WAVE = 0;
    public static final int RGB_MODE_TAP_REACTIVE = 1;
    public static final int RGB_MODE_BREATHING = 2;
    public static final int RGB_MODE_DIAGONAL = 3;
    public static final int RGB_MODE_STATIC = 4;

    public static final int RGB_PALETTE_RAINBOW = 0;
    public static final int RGB_PALETTE_CYBER_NEO = 1;
    public static final int RGB_PALETTE_HYPER_PLASMA = 2;
    public static final int RGB_PALETTE_SINGLE = 3;
    public static final int DEFAULT_RGB_SINGLE_COLOR = 0xFF00F0FF;
    /** Material You: colors from the system palette (Android 12+), light or dark with the system. */
    public static final int THEME_DYNAMIC = 7;
    /** Light grey to slate gradient with white keys and soft shadows. */
    public static final int THEME_SILVER = 8;
    /** Dark navy keys with a crisp neon blue rim. */
    public static final int THEME_NEO = 9;

    public static final int STYLE_BLACKBERRY_FRETS = 0;
    public static final int STYLE_GBOARD_ROUNDED = 1;
    public static final int STYLE_MODERN_PILL = 2;
    public static final int STYLE_GBOARD_MATERIAL = 3;
    public static final int STYLE_GBOARD_BORDERLESS = 4;
    public static final int STYLE_GBOARD_SOFT_ROUND = 5;
    public static final int STYLE_OUTLINED = 6;
    public static final int STYLE_KEYCAP_3D = 7;
    public static final int STYLE_SOFT_RAISED = 8;
    public static final int STYLE_CIRCLES = 9;
    public static final int STYLE_GLASS = 10;
    public static final int STYLE_M3_BELKA_ROUNDED = 11;

    public static final int SOUND_PROFILE_BB_CLASSIC = 0;
    public static final int SOUND_PROFILE_BB_Q10_SOFT = 1;
    public static final int SOUND_PROFILE_GBOARD_POP = 2;
    public static final int SOUND_PROFILE_MECHANICAL = 3;
    public static final int SOUND_PROFILE_IOS_TICK = 4;
    public static final int SOUND_PROFILE_SYSTEM = 5;
    public static final int SOUND_PROFILE_CREAMY_THOCK = 11;
    public static final int SOUND_PROFILE_BLUE_CLICKY = 12;
    public static final int SOUND_PROFILE_SILENT_TACTILE = 13;
    public static final int SOUND_PROFILE_TYPEWRITER = 14;
    public static final int SOUND_PROFILE_CLICKY = 15;
    public static final int SOUND_PROFILE_CLICKY_DEEP = 16;

    // Kept only so getEnabledLanguages() can migrate anyone still on the old binary setting.
    private static final int LANGUAGE_MODE_BOTH = 0;
    private static final int LANGUAGE_MODE_ARABIC_ONLY = 1;
    private static final int LANGUAGE_MODE_ENGLISH_ONLY = 2;

    public static final String LANG_AR = "ar";
    public static final String LANG_EN = "en";
    public static final String LANG_EN_IN = "en_in";
    public static final String LANG_ES = "es";
    public static final String LANG_HI = "hi";
    public static final String LANG_FR = "fr";
    public static final String LANG_UR = "ur";
    public static final String LANG_ID = "id";
    public static final String LANG_BN = "bn";
    // Portuguese: Portugal and Brazil are two separate languages (own word lists, own learned words).
    public static final String LANG_PT = "pt";
    public static final String LANG_PT_BR = "pt_br";
    public static final String LANG_RU = "ru";
    public static final String LANG_DE = "de";
    public static final String LANG_FA = "fa";
    public static final String LANG_TR = "tr";
    public static final String LANG_FIL = "fil";
    public static final String LANG_IT = "it";
    public static final String LANG_MS = "ms";
    public static final String LANG_PL = "pl";
    public static final String LANG_NL = "nl";
    public static final String LANG_UK = "uk";
    public static final String LANG_RO = "ro";
    public static final String LANG_CS = "cs";
    public static final String LANG_CA = "ca";
    public static final String LANG_SV = "sv";
    public static final String LANG_HU = "hu";
    public static final String LANG_SW = "sw";
    public static final String LANG_EL = "el";
    public static final String LANG_VI = "vi";
    /** Hinglish: Hindi written in Latin letters (hi-Latn). */
    public static final String LANG_HI_LATN = "hi_latn";
    // Every language the keyboard knows how to type in, in the order they're offered in settings.
    public static final String[] ALL_LANGUAGES = {LANG_AR, LANG_EN, LANG_EN_IN, LANG_ES, LANG_HI, LANG_FR, LANG_UR, LANG_ID, LANG_BN, LANG_PT, LANG_PT_BR, LANG_RU, LANG_DE, LANG_FA, LANG_TR, LANG_FIL, LANG_IT, LANG_MS, LANG_PL, LANG_NL, LANG_UK, LANG_RO, LANG_CS, LANG_CA, LANG_SV, LANG_SW, LANG_EL, LANG_VI, LANG_HI_LATN, LANG_HU};

    public static final int SWIPE_SOUND_BB_AIR_FLICK = 0;
    public static final int SWIPE_SOUND_VELVET_BRUSH = 1;
    public static final int SWIPE_SOUND_MICRO_THOCK = 2;
    public static final int SWIPE_SOUND_PAPER_SWIPE = 3;
    public static final int SWIPE_SOUND_SOFT_WHOOSH = 4;
    public static final int SWIPE_SOUND_SILENT = 5;

    private static final String PREFS_NAME = "bb_keyboard_settings_v7";
    private final SharedPreferences prefs;

    private Context appCtx;

    public KeyboardPreferences(Context context) {
        this.appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        removeDefaultShortcutsOnce();
        turnSoundsOffOnce();
    }

    /** One time after this update: every keyboard sound turns off for everyone until the person turns it on. */
    private void turnSoundsOffOnce() {
        if (prefs.contains("sounds_off_once_v1")) return;
        prefs.edit().putBoolean("sound_enabled", false).putBoolean("swipe_sound_enabled", false)
                .putBoolean("sounds_off_once_v1", true).apply();
    }

    private void removeDefaultShortcutsOnce() {
        if (prefs.contains("default_shortcuts_removed_v7")) return;
        Map<String, String> oldDefaults = new LinkedHashMap<>();
        oldDefaults.put("سع", "السلام عليكم ورحمة الله وبركاته");
        oldDefaults.put("جخ", "جزاك الله خيراً");
        oldDefaults.put("اشل", "إن شاء الله");
        oldDefaults.put("مشل", "ما شاء الله تبارك الله");
        oldDefaults.put("يعاف", "يعطيك العافية");
        oldDefaults.put("صلعم", "اللهم صل وسلم على نبينا محمد");
        Map<String, String> current = getShortcuts();
        boolean changed = false;
        for (Map.Entry<String, String> e : oldDefaults.entrySet()) {
            String currentVal = current.get(e.getKey());
            if (currentVal != null && currentVal.equals(e.getValue())) {
                current.remove(e.getKey());
                changed = true;
            }
        }
        if (changed) saveShortcutsMap(current);
        prefs.edit().putBoolean("default_shortcuts_removed_v7", true).apply();
    }

    // Undo card after deleting. New key so it starts on for everyone (the old "undo_after_delete" key may hold false).
    public boolean isUndoAfterDeleteEnabled() {
        return prefs.getBoolean("undo_card_enabled", true);
    }

    public void setUndoAfterDeleteEnabled(boolean enabled) {
        prefs.edit().putBoolean("undo_card_enabled", enabled).apply();
    }

    public boolean isKeyPreviewPopupEnabled() {
        return prefs.getBoolean("key_preview_popup_enabled", true);
    }

    public void setKeyPreviewPopupEnabled(boolean enabled) {
        prefs.edit().putBoolean("key_preview_popup_enabled", enabled).apply();
    }

    /** The key popup's size: 0 = large, 1 = small. */
    public int getKeyPreviewSize() {
        return prefs.getInt("key_preview_size", 0);
    }

    public void setKeyPreviewSize(int size) {
        prefs.edit().putInt("key_preview_size", size).apply();
    }

    public boolean isOtpSuggestEnabled() {
        return prefs.getBoolean("otp_suggest_enabled", false);
    }

    public void setOtpSuggestEnabled(boolean enabled) {
        prefs.edit().putBoolean("otp_suggest_enabled", enabled).apply();
    }

    public boolean isWhatsAppOtpSuggestEnabled() {
        return prefs.getBoolean("whatsapp_otp_suggest_enabled", false);
    }

    public void setWhatsAppOtpSuggestEnabled(boolean enabled) {
        prefs.edit().putBoolean("whatsapp_otp_suggest_enabled", enabled).apply();
    }

    public boolean isPendingReturnToOtpScreen() {
        return prefs.getBoolean("pending_return_to_otp_screen", false);
    }

    public void setPendingReturnToOtpScreen(boolean value) {
        prefs.edit().putBoolean("pending_return_to_otp_screen", value).apply();
    }

    /**
     * Set before opening an Android settings screen so the user can switch an access off
     * ("otp" = notification access, "photos" = photos access); read once on return. Saved with
     * commit() because Android may restart the app when a permission is taken away.
     */
    public String takePendingAccessOffCheck() {
        String v = prefs.getString("pending_access_off_check", null);
        if (v != null) prefs.edit().remove("pending_access_off_check").commit();
        return v;
    }

    public void setPendingAccessOffCheck(String which) {
        prefs.edit().putString("pending_access_off_check", which).commit();
    }

    // Pending OTP codes stay strictly in RAM (never persisted in plaintext on disk).
    private static volatile String pendingWaOtpCode;
    private static volatile long pendingWaOtpTime;

    private void scrubLegacyPendingOtpKeys() {
        if (prefs.contains("pending_wa_otp_code") || prefs.contains("pending_wa_otp_time")) {
            prefs.edit().remove("pending_wa_otp_code").remove("pending_wa_otp_time").apply();
        }
    }

    public void setPendingWhatsAppOtp(String code) {
        pendingWaOtpCode = code;
        pendingWaOtpTime = code == null ? 0L : System.currentTimeMillis();
        scrubLegacyPendingOtpKeys();
    }

    public String getPendingWhatsAppOtp() {
        scrubLegacyPendingOtpKeys();
        String code = pendingWaOtpCode;
        if (code == null) return null;
        long time = pendingWaOtpTime;
        if (System.currentTimeMillis() - time > OTP_VALIDITY_MS) {
            clearPendingWhatsAppOtp();
            return null;
        }
        return code;
    }

    /** Wall-clock time the pending code arrived, 0 if none. */
    public long getPendingWhatsAppOtpTime() {
        return pendingWaOtpCode == null ? 0L : pendingWaOtpTime;
    }

    public void clearPendingWhatsAppOtp() {
        pendingWaOtpCode = null;
        pendingWaOtpTime = 0L;
        scrubLegacyPendingOtpKeys();
    }

    public List<String> getRecentEmojis() {
        List<String> list = new ArrayList<>();
        try {
            String raw = prefs.getString("recent_emojis_v7", null);
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    String em = arr.optString(i, "");
                    if (!em.isEmpty()) list.add(em);
                }
            }
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "getRecentEmojis()", e);
        }
        return list;
    }

    public void recordUsedEmoji(String emoji) {
        if (emoji == null || emoji.isEmpty()) return;
        List<String> current = new ArrayList<>(getRecentEmojis());
        current.remove(emoji);
        current.add(0, emoji);
        while (current.size() > 32) {
            current.remove(current.size() - 1);
        }
        try {
            JSONArray arr = new JSONArray();
            for (String e : current) arr.put(e);

            // Track persistent usage frequency for "Frequently used emojis" mode (top 80 entries).
            Map<String, Integer> freq = loadEmojiFrequencyMap();
            int nextCount = (freq.containsKey(emoji) ? freq.get(emoji) : 0) + 1;
            freq.put(emoji, nextCount);
            if (freq.size() > 80) {
                List<Map.Entry<String, Integer>> sorted = new ArrayList<>(freq.entrySet());
                sorted.sort((a, b) -> {
                    int cmp = Integer.compare(b.getValue(), a.getValue());
                    if (cmp != 0) return cmp;
                    int ia = current.indexOf(a.getKey());
                    int ib = current.indexOf(b.getKey());
                    if (ia < 0) ia = Integer.MAX_VALUE;
                    if (ib < 0) ib = Integer.MAX_VALUE;
                    return Integer.compare(ia, ib);
                });
                freq = new java.util.LinkedHashMap<>();
                for (int i = 0; i < Math.min(80, sorted.size()); i++) {
                    freq.put(sorted.get(i).getKey(), sorted.get(i).getValue());
                }
            }
            JSONObject freqObj = new JSONObject();
            for (Map.Entry<String, Integer> entry : freq.entrySet()) {
                freqObj.put(entry.getKey(), entry.getValue());
            }

            prefs.edit()
                    .putString("recent_emojis_v7", arr.toString())
                    .putString("emoji_freq_v1", freqObj.toString())
                    .apply();
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "recordUsedEmoji()", e);
        }
    }

    private Map<String, Integer> loadEmojiFrequencyMap() {
        Map<String, Integer> map = new java.util.LinkedHashMap<>();
        try {
            String raw = prefs.getString("emoji_freq_v1", null);
            if (raw != null && !raw.isEmpty()) {
                JSONObject obj = new JSONObject(raw);
                java.util.Iterator<String> keys = obj.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    int c = obj.optInt(k, 0);
                    if (k != null && !k.isEmpty() && c > 0) {
                        map.put(k, c);
                    }
                }
            }
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "loadEmojiFrequencyMap()", e);
        }
        return map;
    }

    public List<String> getFrequentEmojis(int limit) {
        int cap = Math.max(1, limit);
        List<String> recents = getRecentEmojis();
        Map<String, Integer> freq = loadEmojiFrequencyMap();
        if (freq.isEmpty()) {
            return recents.size() > cap ? new ArrayList<>(recents.subList(0, cap)) : recents;
        }
        // Include any recent emojis not yet counted in emoji_freq_v1 with count 1 so switching
        // to Frequent mode immediately populates existing history cleanly.
        for (String em : recents) {
            if (!freq.containsKey(em)) freq.put(em, 1);
        }
        final Map<String, Integer> recencyRank = new java.util.HashMap<>();
        for (int i = 0; i < recents.size(); i++) {
            recencyRank.put(recents.get(i), i);
        }
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(freq.entrySet());
        entries.sort((a, b) -> {
            int cmp = Integer.compare(b.getValue(), a.getValue());
            if (cmp != 0) return cmp;
            int ra = recencyRank.containsKey(a.getKey()) ? recencyRank.get(a.getKey()) : Integer.MAX_VALUE;
            int rb = recencyRank.containsKey(b.getKey()) ? recencyRank.get(b.getKey()) : Integer.MAX_VALUE;
            return Integer.compare(ra, rb);
        });
        List<String> out = new ArrayList<>(Math.min(cap, entries.size()));
        for (int i = 0; i < Math.min(cap, entries.size()); i++) {
            out.add(entries.get(i).getKey());
        }
        return out;
    }

    public List<String> getDisplayRecentEmojis() {
        return isFrequentlyUsedEmojisEnabled() ? getFrequentEmojis(32) : getRecentEmojis();
    }

    /** The longest text a sticker the user makes can have (in characters). */
    public static final int MY_STICKER_MAX_CHARS = 25;
    /** Stickers made while the limit was 30 characters are kept. */
    private static final int MY_STICKER_KEPT_MAX_CHARS = 30;
    private static final int MY_STICKERS_MAX = 60;

    /** Stickers the user wrote, newest first, as {words, color index}. Only the text is kept. */
    public List<String[]> getMyStickers() {
        List<String[]> list = new ArrayList<>();
        try {
            String raw = prefs.getString("my_stickers_v1", null);
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String t = cleanMyStickerText(o.optString("t", ""), MY_STICKER_KEPT_MAX_CHARS);
                    if (t != null) list.add(new String[]{t, String.valueOf(o.optInt("i", 0))});
                }
            }
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "getMyStickers()", e);
        }
        return list;
    }

    /** Adds a sticker the user wrote at the top; false if the text is empty or too long. */
    public boolean addMySticker(String words, int color) {
        String t = cleanMyStickerText(words, MY_STICKER_MAX_CHARS);
        if (t == null) return false;
        List<String[]> current = getMyStickers();
        removeSticker(current, t, color);
        current.add(0, new String[]{t, String.valueOf(color)});
        while (current.size() > MY_STICKERS_MAX) current.remove(current.size() - 1);
        saveStickers("my_stickers_v1", current);
        return true;
    }

    public void removeMySticker(String words, int color) {
        List<String[]> current = getMyStickers();
        removeSticker(current, words, color);
        saveStickers("my_stickers_v1", current);
    }

    /** One line of text, trimmed, 1 to max characters; null if it isn't. */
    static String cleanMyStickerText(String words, int max) {
        if (words == null) return null;
        String t = words.replace('\n', ' ').replace('\r', ' ').trim();
        if (t.isEmpty() || t.codePointCount(0, t.length()) > max) return null;
        return t;
    }

    /** Word stickers sent, newest first, as {words, index in their language's list}. */
    public List<String[]> getRecentStickers() {
        List<String[]> list = new ArrayList<>();
        try {
            String raw = prefs.getString("recent_stickers_v1", null);
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String t = o.optString("t", "");
                    if (!t.isEmpty()) list.add(new String[]{t, String.valueOf(o.optInt("i", 0))});
                }
            }
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "getRecentStickers()", e);
        }
        return list;
    }

    public void recordUsedSticker(String words, int index) {
        if (words == null || words.isEmpty()) return;
        List<String[]> current = getRecentStickers();
        removeSticker(current, words, index);
        current.add(0, new String[]{words, String.valueOf(index)});
        while (current.size() > 12) current.remove(current.size() - 1);
        saveRecentStickers(current);
    }

    public void removeRecentSticker(String words, int index) {
        List<String[]> current = getRecentStickers();
        removeSticker(current, words, index);
        saveRecentStickers(current);
    }

    private static void removeSticker(List<String[]> list, String words, int index) {
        String i = String.valueOf(index);
        for (int k = list.size() - 1; k >= 0; k--) {
            if (list.get(k)[0].equals(words) && list.get(k)[1].equals(i)) list.remove(k);
        }
    }

    private void saveRecentStickers(List<String[]> list) {
        saveStickers("recent_stickers_v1", list);
    }

    private void saveStickers(String key, List<String[]> list) {
        try {
            JSONArray arr = new JSONArray();
            for (String[] s : list) {
                JSONObject o = new JSONObject();
                o.put("t", s[0]);
                o.put("i", Integer.parseInt(s[1]));
                arr.put(o);
            }
            prefs.edit().putString(key, arr.toString()).apply();
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "saveStickers(" + key + ")", e);
        }
    }

    /** Text faces from the :-) tab, newest first. */
    public List<String> getRecentKaomoji() {
        List<String> list = new ArrayList<>();
        try {
            String raw = prefs.getString("recent_kaomoji_v1", null);
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    String k = arr.optString(i, "");
                    if (!k.isEmpty()) list.add(k);
                }
            }
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "getRecentKaomoji()", e);
        }
        return list;
    }

    public void recordUsedKaomoji(String face) {
        if (face == null || face.isEmpty()) return;
        List<String> current = new ArrayList<>(getRecentKaomoji());
        current.remove(face);
        current.add(0, face);
        while (current.size() > 24) current.remove(current.size() - 1);
        saveRecentKaomoji(current);
    }

    public void removeRecentKaomoji(String face) {
        List<String> current = new ArrayList<>(getRecentKaomoji());
        if (current.remove(face)) saveRecentKaomoji(current);
    }

    private void saveRecentKaomoji(List<String> list) {
        try {
            JSONArray arr = new JSONArray();
            for (String k : list) arr.put(k);
            prefs.edit().putString("recent_kaomoji_v1", arr.toString()).apply();
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "saveRecentKaomoji()", e);
        }
    }

    public List<String[]> getRecentGifs() {
        List<String[]> list = new ArrayList<>();
        try {
            String raw = prefs.getString("recent_gifs_v1", null);
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String preview = o.optString("p", "");
                    String full = o.optString("f", "");
                    // The preview's width and height ("0" for GIFs saved before sizes were kept).
                    if (!preview.isEmpty() && !full.isEmpty()) list.add(new String[]{preview, full,
                            String.valueOf(o.optInt("w", 0)), String.valueOf(o.optInt("h", 0))});
                }
            }
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "getRecentGifs()", e);
        }
        return list;
    }

    public void recordUsedGif(String previewUrl, String fullUrl, int width, int height) {
        if (previewUrl == null || previewUrl.isEmpty() || fullUrl == null || fullUrl.isEmpty()) return;
        List<String[]> current = new ArrayList<>(getRecentGifs());
        for (int i = current.size() - 1; i >= 0; i--) {
            if (fullUrl.equals(current.get(i)[1])) current.remove(i);
        }
        current.add(0, new String[]{previewUrl, fullUrl, String.valueOf(width), String.valueOf(height)});
        while (current.size() > 16) {
            current.remove(current.size() - 1);
        }
        saveRecentGifs(current);
    }

    public void removeRecentGif(String fullUrl) {
        if (fullUrl == null || fullUrl.isEmpty()) return;
        List<String[]> current = new ArrayList<>(getRecentGifs());
        for (int i = current.size() - 1; i >= 0; i--) {
            if (fullUrl.equals(current.get(i)[1])) current.remove(i);
        }
        saveRecentGifs(current);
    }

    private void saveRecentGifs(List<String[]> list) {
        try {
            JSONArray arr = new JSONArray();
            for (String[] g : list) {
                JSONObject o = new JSONObject();
                o.put("p", g[0]);
                o.put("f", g[1]);
                if (g.length > 3) {
                    o.put("w", Integer.parseInt(g[2]));
                    o.put("h", Integer.parseInt(g[3]));
                }
                arr.put(o);
            }
            prefs.edit().putString("recent_gifs_v1", arr.toString()).apply();
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "saveRecentGifs()", e);
        }
    }

    /** KLIPY stickers sent lately, newest first: {preview, webp, png, gif} (a missing file is ""). */
    public List<String[]> getRecentKlipyStickers() {
        List<String[]> list = new ArrayList<>();
        try {
            String raw = prefs.getString("recent_klipy_stickers_v1", null);
            if (raw != null && !raw.isEmpty()) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null || o.optString("p", "").isEmpty()) continue;
                    list.add(new String[]{o.optString("p", ""), o.optString("w", ""), o.optString("n", ""), o.optString("g", "")});
                }
            }
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "getRecentKlipyStickers()", e);
        }
        return list;
    }

    public void recordUsedKlipySticker(String preview, String webp, String png, String gif) {
        if (preview == null || preview.isEmpty()) return;
        List<String[]> current = new ArrayList<>(getRecentKlipyStickers());
        for (int i = current.size() - 1; i >= 0; i--) {
            if (preview.equals(current.get(i)[0])) current.remove(i);
        }
        current.add(0, new String[]{preview, webp == null ? "" : webp, png == null ? "" : png, gif == null ? "" : gif});
        while (current.size() > 16) current.remove(current.size() - 1);
        saveRecentKlipyStickers(current);
    }

    public void removeRecentKlipySticker(String preview) {
        List<String[]> current = new ArrayList<>(getRecentKlipyStickers());
        for (int i = current.size() - 1; i >= 0; i--) {
            if (current.get(i)[0].equals(preview)) current.remove(i);
        }
        saveRecentKlipyStickers(current);
    }

    private void saveRecentKlipyStickers(List<String[]> list) {
        try {
            JSONArray arr = new JSONArray();
            for (String[] s : list) {
                JSONObject o = new JSONObject();
                o.put("p", s[0]);
                o.put("w", s[1]);
                o.put("n", s[2]);
                o.put("g", s[3]);
                arr.put(o);
            }
            prefs.edit().putString("recent_klipy_stickers_v1", arr.toString()).apply();
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "saveRecentKlipyStickers()", e);
        }
    }

    public int getSuggestionTextLevel() {
        return Math.max(0, Math.min(5, prefs.getInt("suggestion_text_level", 2)));
    }

    public void setSuggestionTextLevel(int level) {
        prefs.edit().putInt("suggestion_text_level", Math.max(0, Math.min(5, level))).apply();
    }

    /** Key letter size shown as 100%. */
    public static final float DEFAULT_KEY_FONT_SCALE = 1.0609f;
    public static final int MAX_KEY_FONT_PERCENT = 127;
    public static final float MAX_KEY_FONT_SCALE = DEFAULT_KEY_FONT_SCALE * MAX_KEY_FONT_PERCENT / 100f;
    /** Earlier defaults (each was shown as 100%): those users stay on the default. */
    private static final float[] OLD_DEFAULT_KEY_FONT_SCALES = {1.0f, 1.02f, 1.03f};

    public float getKeyFontScale() {
        float v = prefs.getFloat("key_font_scale", DEFAULT_KEY_FONT_SCALE);
        for (float old : OLD_DEFAULT_KEY_FONT_SCALES) {
            if (Math.abs(v - old) < 0.0001f) return DEFAULT_KEY_FONT_SCALE;
        }
        // Values saved before there was a largest size are shown at the largest.
        return Math.min(v, MAX_KEY_FONT_SCALE);
    }

    public void setKeyFontScale(float scale) {
        float clamped = Math.max(0.50f, Math.min(MAX_KEY_FONT_SCALE, scale));
        prefs.edit().putFloat("key_font_scale", clamped).apply();
    }

    /** The real default size. Settings shows it as 100%, so the slider maps shown % = scale / this. */
    public static final float DEFAULT_KEYBOARD_SCALE = 1.1341f;

    /** Whether 100% is the height made for each screen (new installs) or one height for all. */
    public boolean isHeightByScreen() {
        return prefs.getBoolean("height_by_screen", false);
    }

    public float getKeyboardScale() {
        float v = prefs.getFloat("keyboard_scale", DEFAULT_KEYBOARD_SCALE);
        // 1.04 was the old default (shown as 100%): keep those users on the default, now 1.1341.
        return Math.abs(v - 1.04f) < 0.0005f ? DEFAULT_KEYBOARD_SCALE : v;
    }

    public void setKeyboardScale(float scale) {
        float clamped = Math.max(0.70f, Math.min(1.45f, scale));
        prefs.edit().putFloat("keyboard_scale", clamped).apply();
    }

    /** The size picked with the toolbar's resize for one screen and way of holding it
     *  ("" is the phone upright, the one settings shows), as Gboard keeps one per orientation.
     *  Until it is resized there, the upright size. */
    public float getKeyboardScale(String mode) {
        if (mode.isEmpty()) return getKeyboardScale();
        return prefs.getFloat("keyboard_scale" + mode, getKeyboardScale());
    }

    public void setKeyboardScale(String mode, float scale) {
        if (mode.isEmpty()) {
            setKeyboardScale(scale);
            return;
        }
        prefs.edit().putFloat("keyboard_scale" + mode, Math.max(0.5f, Math.min(1.45f, scale))).apply();
    }

    /** The most empty space that can be added under the keyboard: about 6 mm. */
    public static final int MAX_BOTTOM_SPACE_DP = 40;

    /** Empty space under the keyboard that raises it from the bottom of the screen. */
    public int getBottomSpaceDp() {
        return Math.max(0, Math.min(MAX_BOTTOM_SPACE_DP, prefs.getInt("bottom_space_dp", 0)));
    }

    public void setBottomSpaceDp(int dp) {
        prefs.edit().putInt("bottom_space_dp", Math.max(0, Math.min(MAX_BOTTOM_SPACE_DP, dp))).apply();
    }

    /** Suggestion bar height shown as 100%. */
    public static final float DEFAULT_SUGGESTION_BAR_SCALE = 1.02f;

    public float getSuggestionBarScale() {
        float v = prefs.getFloat("suggestion_bar_scale", DEFAULT_SUGGESTION_BAR_SCALE);
        // 1.0 was the old default (shown as 100%): keep those users on the default, now 1.02.
        return Math.abs(v - 1.0f) < 0.0005f ? DEFAULT_SUGGESTION_BAR_SCALE : v;
    }

    public void setSuggestionBarScale(float scale) {
        float clamped = Math.max(0.70f, Math.min(1.25f, scale));
        prefs.edit().putFloat("suggestion_bar_scale", clamped).apply();
    }

    /** Words picked via swipe-up on a suggestion (a plain counter, no text is stored). */
    public int getFlickWordCount() {
        return prefs.getInt("stat_flick_words", 0);
    }

    public void incrementFlickWordCount() {
        prefs.edit().putInt("stat_flick_words", prefs.getInt("stat_flick_words", 0) + 1).apply();
    }

    /** Plain numeric counters for the typing stats page (no text is ever stored). */
    public int getStat(String key) {
        synchronized (pendingStats) {
            return statPlus(key, pendingStats.getOrDefault(key, 0));
        }
    }

    // Counts wait here and are saved together once typing pauses, like the learned words, so a
    // space never waits on them. One list for the whole app: the stats page adds it to the saved counts.
    private static final Map<String, Integer> pendingStats = new HashMap<>();
    private static final long STATS_SAVE_DELAY_MS = 8000L, STATS_SAVE_MAX_WAIT_MS = 60000L;
    private final Handler statsHandler = new Handler(Looper.getMainLooper());
    private final Runnable statsSave = this::savePendingStats;
    private long firstPendingStatAt = 0L;

    public void addStat(String key, int delta) {
        if (delta <= 0) return;
        long now = SystemClock.uptimeMillis();
        synchronized (pendingStats) {
            if (pendingStats.isEmpty()) firstPendingStatAt = now;
            pendingStats.merge(key, delta, Integer::sum);
        }
        statsHandler.removeCallbacks(statsSave);
        statsHandler.postDelayed(statsSave,
                Math.max(0L, Math.min(STATS_SAVE_DELAY_MS, firstPendingStatAt + STATS_SAVE_MAX_WAIT_MS - now)));
    }

    /** Saves the waiting counts now: typing paused, or the keyboard is closing. */
    public void savePendingStats() {
        statsHandler.removeCallbacks(statsSave);
        synchronized (pendingStats) {
            if (pendingStats.isEmpty()) return;
            SharedPreferences.Editor e = prefs.edit();
            for (Map.Entry<String, Integer> s : pendingStats.entrySet()) e.putInt(s.getKey(), statPlus(s.getKey(), s.getValue()));
            e.apply();
            pendingStats.clear();
        }
    }

    private int statPlus(String key, int delta) {
        return (int) Math.min((long) prefs.getInt(key, 0) + delta, 2_000_000_000L);
    }

    /** Zeroes the typing stats page: every counter and the typo list. Learned words are kept. */
    public void resetTypingStats() {
        synchronized (pendingStats) {
            pendingStats.clear();
        }
        SharedPreferences.Editor e = prefs.edit();
        for (String k : prefs.getAll().keySet()) {
            if (k.startsWith("stat_")) e.remove(k);
        }
        e.remove(KEY_TYPO_COUNTS);
        e.apply();
    }

    /** One finished word, typed, corrected or picked from the bar, credited to a language. */
    public void recordWord(String langCode) {
        addStat("stat_words_total", 1);
        if (langCode != null) addStat("stat_lang_" + langCode, 1);
    }

    /** The theme the user picked, ignoring "follow system". */
    public int getRawThemeMode() {
        return prefs.getInt("theme_mode", THEME_GBOARD_WHITE);
    }

    public boolean isThemeAuto() {
        return getRawThemeMode() == THEME_AUTO;
    }

    /** Themes that change with the system (day/night, wallpaper colors). */
    public boolean themeFollowsSystem() {
        int raw = getRawThemeMode();
        return raw == THEME_AUTO || raw == THEME_DYNAMIC;
    }

    boolean systemIsNight() {
        return isNight(appCtx);
    }

    static boolean isNight(Context c) {
        try {
            int ui = c.getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            return ui == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        } catch (Exception e) {
            return false;
        }
    }

    public static final int AUTO_TRIGGER_SYSTEM = 0;
    public static final int AUTO_TRIGGER_SCHEDULE = 1;

    public int getAutoDayTheme() {
        int t = prefs.getInt("auto_day_theme", THEME_GBOARD_WHITE);
        return (t == THEME_AUTO) ? THEME_GBOARD_WHITE : t;
    }

    public void setAutoDayTheme(int theme) {
        int safe = (theme == THEME_AUTO) ? THEME_GBOARD_WHITE : theme;
        prefs.edit().putInt("auto_day_theme", safe).apply();
    }

    public int getAutoNightTheme() {
        int t = prefs.getInt("auto_night_theme", THEME_NEO_RGB_LED);
        return (t == THEME_AUTO) ? THEME_NEO_RGB_LED : t;
    }

    public void setAutoNightTheme(int theme) {
        int safe = (theme == THEME_AUTO) ? THEME_NEO_RGB_LED : theme;
        prefs.edit().putInt("auto_night_theme", safe).apply();
    }

    public int getAutoTriggerMode() {
        int m = prefs.getInt("auto_trigger_mode", AUTO_TRIGGER_SYSTEM);
        return m == AUTO_TRIGGER_SCHEDULE ? AUTO_TRIGGER_SCHEDULE : AUTO_TRIGGER_SYSTEM;
    }

    public void setAutoTriggerMode(int mode) {
        prefs.edit().putInt("auto_trigger_mode",
                mode == AUTO_TRIGGER_SCHEDULE ? AUTO_TRIGGER_SCHEDULE : AUTO_TRIGGER_SYSTEM).apply();
    }

    /** Minutes from midnight (0..1439) when scheduled Night mode begins (default 19:00 = 1140). */
    public int getAutoNightStartMinutes() {
        int m = prefs.getInt("auto_night_start_minutes", 19 * 60);
        return Math.max(0, Math.min(1439, m));
    }

    public void setAutoNightStartMinutes(int minutes) {
        prefs.edit().putInt("auto_night_start_minutes", Math.max(0, Math.min(1439, minutes))).apply();
    }

    /** Minutes from midnight (0..1439) when scheduled Night mode ends / Day begins (default 07:00 = 420). */
    public int getAutoNightEndMinutes() {
        int m = prefs.getInt("auto_night_end_minutes", 7 * 60);
        return Math.max(0, Math.min(1439, m));
    }

    public void setAutoNightEndMinutes(int minutes) {
        prefs.edit().putInt("auto_night_end_minutes", Math.max(0, Math.min(1439, minutes))).apply();
    }

    public static boolean isScheduleNight(int nowMinutes, int startMinutes, int endMinutes) {
        if (startMinutes == endMinutes) return false;
        if (startMinutes < endMinutes) {
            return nowMinutes >= startMinutes && nowMinutes < endMinutes;
        }
        return nowMinutes >= startMinutes || nowMinutes < endMinutes;
    }

    public boolean isAutoNightActive() {
        if (getAutoTriggerMode() == AUTO_TRIGGER_SCHEDULE) {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            int nowMinutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE);
            return isScheduleNight(nowMinutes, getAutoNightStartMinutes(), getAutoNightEndMinutes());
        }
        return systemIsNight();
    }

    /** Effective theme: "Auto" resolves to user-chosen Day or Night theme via System Dark Mode or Schedule. */
    public int getThemeMode() {
        int raw = getRawThemeMode();
        // Dynamic colors need Android 12; older phones get the Auto theme instead.
        if (raw == THEME_DYNAMIC && DynamicTheme.available()) return raw;
        if (raw != THEME_AUTO && raw != THEME_DYNAMIC) return raw;
        return isAutoNightActive() ? getAutoNightTheme() : getAutoDayTheme();
    }

    public void setThemeMode(int mode) {
        prefs.edit().putInt("theme_mode", mode).apply();
    }

    // ── Custom Photo Background (Batch 2) ─────────────────────────────────────

    public boolean isCustomBgEnabled() {
        return prefs.getBoolean("custom_bg_enabled", false);
    }

    public void setCustomBgEnabled(boolean enabled) {
        prefs.edit().putBoolean("custom_bg_enabled", enabled).apply();
    }

    /** Dark overlay percentage over the background photo (0..85, default 40). */
    public int getCustomBgDim() {
        return Math.max(0, Math.min(85, prefs.getInt("custom_bg_dim", 40)));
    }

    public void setCustomBgDim(int dimPct) {
        prefs.edit().putInt("custom_bg_dim", Math.max(0, Math.min(85, dimPct))).apply();
        bumpCustomBgVersion();
    }

    /** Background blur radius in px (0..25, default 0). */
    public int getCustomBgBlur() {
        return Math.max(0, Math.min(25, prefs.getInt("custom_bg_blur", 0)));
    }

    public void setCustomBgBlur(int blurPx) {
        prefs.edit().putInt("custom_bg_blur", Math.max(0, Math.min(25, blurPx))).apply();
        bumpCustomBgVersion();
    }

    /** Keycap opacity percentage when a custom photo is active (25..100, default 75). */
    public int getCustomBgKeyAlpha() {
        return Math.max(25, Math.min(100, prefs.getInt("custom_bg_key_alpha", 75)));
    }

    public void setCustomBgKeyAlpha(int alphaPct) {
        prefs.edit().putInt("custom_bg_key_alpha", Math.max(25, Math.min(100, alphaPct))).apply();
    }

    public long getCustomBgVersion() {
        return prefs.getLong("custom_bg_version", 0L);
    }

    public void bumpCustomBgVersion() {
        prefs.edit().putLong("custom_bg_version", prefs.getLong("custom_bg_version", 0L) + 1L).apply();
    }

    /** Neo RGB LED mode: 0 = wave, 1 = tap wave only, 2 = breathing, 3 = diagonal, 4 = static. */
    public int getRgbLedMode() {
        int mode = prefs.getInt("rgb_led_mode", RGB_MODE_WAVE);
        return (mode >= RGB_MODE_WAVE && mode <= RGB_MODE_STATIC) ? mode : RGB_MODE_WAVE;
    }

    public void setRgbLedMode(int mode) {
        int clamped = (mode >= RGB_MODE_WAVE && mode <= RGB_MODE_STATIC) ? mode : RGB_MODE_WAVE;
        prefs.edit().putInt("rgb_led_mode", clamped).apply();
    }

    /** Neo RGB LED color palette: 0 = Neo Rainbow, 1 = Cyber Neo, 2 = Hyper Plasma, 3 = Single Neon. */
    public int getRgbLedPalette() {
        int pal = prefs.getInt("rgb_led_palette", RGB_PALETTE_RAINBOW);
        return (pal >= RGB_PALETTE_RAINBOW && pal <= RGB_PALETTE_SINGLE) ? pal : RGB_PALETTE_RAINBOW;
    }

    public void setRgbLedPalette(int palette) {
        int clamped = (palette >= RGB_PALETTE_RAINBOW && palette <= RGB_PALETTE_SINGLE) ? palette : RGB_PALETTE_RAINBOW;
        prefs.edit().putInt("rgb_led_palette", clamped).apply();
    }

    /** Single-color Neo RGB accent (ARGB, default Electric Cyan #00F0FF). */
    public int getRgbSingleColor() {
        return prefs.getInt("rgb_single_color", DEFAULT_RGB_SINGLE_COLOR);
    }

    public void setRgbSingleColor(int color) {
        prefs.edit().putInt("rgb_single_color", color | 0xFF000000).apply();
    }

    /** Neo RGB animation speed percent (50..250, default 100 = 1.0x). */
    public int getRgbLedSpeed() {
        int speed = prefs.getInt("rgb_led_speed", 100);
        return Math.max(50, Math.min(250, speed));
    }

    public void setRgbLedSpeed(int speed) {
        int clamped = Math.max(50, Math.min(250, speed));
        prefs.edit().putInt("rgb_led_speed", clamped).apply();
    }

    /** Neo RGB glow brightness percent (30..100, default 100). */
    public int getRgbLedBrightness() {
        int brightness = prefs.getInt("rgb_led_brightness", 100);
        return Math.max(30, Math.min(100, brightness));
    }

    public void setRgbLedBrightness(int brightness) {
        int clamped = Math.max(30, Math.min(100, brightness));
        prefs.edit().putInt("rgb_led_brightness", clamped).apply();
    }

    /** Whether key taps spawn expanding Neo RGB ripple waves. */
    public boolean isRgbTapWaveEnabled() {
        return prefs.getBoolean("rgb_tap_wave", true);
    }

    public void setRgbTapWaveEnabled(boolean enabled) {
        prefs.edit().putBoolean("rgb_tap_wave", enabled).apply();
    }

    /** Whether dragging/swiping renders a tapering Neo RGB light trail. */
    public boolean isRgbSwipeTrailEnabled() {
        return prefs.getBoolean("rgb_swipe_trail", true);
    }

    public void setRgbSwipeTrailEnabled(boolean enabled) {
        prefs.edit().putBoolean("rgb_swipe_trail", enabled).apply();
    }

    /** Whether continuous RGB animations auto-pause into Static Neo in Power Saver or <15% battery. */
    public boolean isRgbAutoBatterySaverEnabled() {
        return prefs.getBoolean("rgb_auto_battery_saver", true);
    }

    public void setRgbAutoBatterySaverEnabled(boolean enabled) {
        prefs.edit().putBoolean("rgb_auto_battery_saver", enabled).apply();
    }

    public void registerChangeListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.registerOnSharedPreferenceChangeListener(listener);
    }

    public void unregisterChangeListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
    }

    public int getKeyboardStyle() {
        int style = prefs.getInt("keyboard_style", STYLE_GBOARD_MATERIAL);
        return style == STYLE_GBOARD_SOFT_ROUND ? STYLE_MODERN_PILL : style;
    }

    public int getEnterColor() {
        int c = prefs.getInt("enter_color", 0);
        return c == 0xFF2563EB ? 0xFF8AB4F8 : c;
    }

    public void setEnterColor(int color) {
        prefs.edit().putInt("enter_color", color).apply();
    }

    // The floating ABC/Delete capsule color used to be user-pickable here (stored as
    // "floating_capsule_color"/a fixed-85%-then-28% opacity), but its black default was
    // nearly invisible on the dark themes, so it's now fixed per theme directly in
    // BlackBerryImeService.floatingPillC() instead of read from a preference.

    /** "lite" or "full" -- whichever build was last known to be installed, so MainActivity can
     *  tell when the user has switched builds (bkey sideloaded over Plus or vice versa) and
     *  show a one-time reassurance that their settings/data were kept, not lost. Null the very
     *  first time the app ever runs. */
    public String getLastKnownFlavor() {
        return prefs.getString("last_known_flavor", null);
    }

    public void setLastKnownFlavor(String flavor) {
        prefs.edit().putString("last_known_flavor", flavor).apply();
    }

    public void setKeyboardStyle(int style) {
        prefs.edit().putInt("keyboard_style", style).apply();
    }

    public static final int FONT_SYSTEM_DEFAULT = 0;
    public static final int FONT_TAJAWAL = 1;
    public static final int FONT_ALMARAI = 2;
    public static final int FONT_SYSTEM_DEFAULT_BOLD = 3;
    public static final int FONT_TAJAWAL_REGULAR = 4;
    public static final int FONT_ALMARAI_REGULAR = 5;
    public static final int FONT_INTER = 6;
    public static final int FONT_POPPINS = 7;
    public static final int FONT_OPEN_SANS = 8;
    public static final int FONT_LATO = 9;

    public int getKeyFont() {
        return prefs.getInt("key_font", FONT_SYSTEM_DEFAULT);
    }

    public void setKeyFont(int font) {
        prefs.edit().putInt("key_font", font).apply();
    }

    public boolean isAutoCapitalizeSentences() {
        return prefs.getBoolean("auto_cap_sentences", true);
    }

    public void setAutoCapitalizeSentences(boolean enabled) {
        prefs.edit().putBoolean("auto_cap_sentences", enabled).apply();
    }

    public boolean isAlwaysShowUppercaseKeycapsEn() {
        return prefs.getBoolean("always_uppercase_keycaps_en", true);
    }

    public void setAlwaysShowUppercaseKeycapsEn(boolean enabled) {
        prefs.edit().putBoolean("always_uppercase_keycaps_en", enabled).apply();
    }

    public boolean isDoubleSpacePeriod() {
        return prefs.getBoolean("double_space_period", true);
    }

    public void setDoubleSpacePeriod(boolean enabled) {
        prefs.edit().putBoolean("double_space_period", enabled).apply();
    }

    public boolean isAutoSwitchAfterApostrophe() {
        return prefs.getBoolean("auto_switch_after_apostrophe", false);
    }

    public void setAutoSwitchAfterApostrophe(boolean enabled) {
        prefs.edit().putBoolean("auto_switch_after_apostrophe", enabled).apply();
    }

    public boolean isAutoSpaceAfterPunctuation() {
        return prefs.getBoolean("auto_space_after_punct", false);
    }

    public void setAutoSpaceAfterPunctuation(boolean enabled) {
        prefs.edit().putBoolean("auto_space_after_punct", enabled).apply();
    }

    public boolean isRemoveSpaceBeforePunct() {
        return prefs.getBoolean("remove_space_before_punct", false);
    }

    public void setRemoveSpaceBeforePunct(boolean enabled) {
        prefs.edit().putBoolean("remove_space_before_punct", enabled).apply();
    }

    public boolean isShowNumberHints() {
        return prefs.getBoolean("show_number_hints", true);
    }

    public void setShowNumberHints(boolean enabled) {
        prefs.edit().putBoolean("show_number_hints", enabled).apply();
    }

    static final int DEFAULT_LONG_PRESS_DELAY_MS = 260;
    static final int MIN_LONG_PRESS_DELAY_MS = 200;
    static final int MAX_LONG_PRESS_DELAY_MS = 700;

    public int getLongPressDelayMs() {
        return prefs.getInt("long_press_delay_ms", DEFAULT_LONG_PRESS_DELAY_MS);
    }

    public void setLongPressDelayMs(int delayMs) {
        int clamped = Math.max(MIN_LONG_PRESS_DELAY_MS, Math.min(MAX_LONG_PRESS_DELAY_MS, delayMs));
        prefs.edit().putInt("long_press_delay_ms", clamped).apply();
    }

    public boolean isSoundEnabled() {
        return prefs.getBoolean("sound_enabled", true);
    }

    public void setSoundEnabled(boolean enabled) {
        prefs.edit().putBoolean("sound_enabled", enabled).apply();
    }


    public static final int SOUND_PROFILE_ORIGINAL_RECORDED = 10;

    public int getSoundProfile() {
        return prefs.getInt("sound_profile", SOUND_PROFILE_ORIGINAL_RECORDED);
    }

    public void setSoundProfile(int profile) {
        prefs.edit().putInt("sound_profile", profile).apply();
    }

    public boolean isSwipeSoundEnabled() {
        return prefs.getBoolean("swipe_sound_enabled", true);
    }

    public void setSwipeSoundEnabled(boolean enabled) {
        prefs.edit().putBoolean("swipe_sound_enabled", enabled).apply();
    }

    public static final int SWIPE_SOUND_ORIGINAL_RECORDED = 10;

    public int getSwipeSoundProfile() {
        return prefs.getInt("swipe_sound_profile", SWIPE_SOUND_ORIGINAL_RECORDED);
    }

    public void setSwipeSoundProfile(int profile) {
        prefs.edit().putInt("swipe_sound_profile", profile).apply();
    }

    public int getSoundVolume() {
        return prefs.getInt("sound_volume", 20);
    }

    /** True once the person has set the typing-sound volume; until then the System sound uses Android's own volume. */
    public boolean hasCustomSoundVolume() {
        return prefs.contains("sound_volume");
    }

    public void setSoundVolume(int volume) {
        int clamped = Math.max(0, Math.min(100, volume));
        prefs.edit().putInt("sound_volume", clamped).apply();
    }

    public int getSwipeSoundVolume() {
        return prefs.getInt("swipe_sound_volume", 40);
    }

    public void setSwipeSoundVolume(int volume) {
        int clamped = Math.max(0, Math.min(100, volume));
        prefs.edit().putInt("swipe_sound_volume", clamped).apply();
    }

    private static final int DEFAULT_VIBRATION_MS = 0;   // the phone's own key vibration

    /** 0 = system default haptic, when chosen on the slider; otherwise a buzz length in ms (1..50). */
    public int getVibrationMs() {
        int v = prefs.getInt("vibration_ms", DEFAULT_VIBRATION_MS);
        return v <= 0 ? 0 : Math.max(1, Math.min(50, v));
    }

    public void setVibrationMs(int ms) {
        prefs.edit().putInt("vibration_ms", ms <= 0 ? 0 : Math.max(1, Math.min(45, ms))).apply();
    }

    /** Haptic amplitude intensity percentage (10..100, default 75 -> VibrationEffect amplitude on API 26+). */
    public int getHapticIntensity() {
        return Math.max(10, Math.min(100, prefs.getInt("haptic_intensity_pct", 75)));
    }

    public void setHapticIntensity(int pct) {
        prefs.edit().putInt("haptic_intensity_pct", Math.max(10, Math.min(100, pct))).apply();
    }

    public boolean isVibrationEnabled() {
        return prefs.getBoolean("vibration_enabled", true);
    }

    public void setVibrationEnabled(boolean enabled) {
        prefs.edit().putBoolean("vibration_enabled", enabled).apply();
    }

    /** Plus only: the in-app updater also offers pre-releases (off unless the user turns it on). */
    public boolean isIncludePrereleases() {
        return prefs.getBoolean("include_prereleases", false);
    }

    public void setIncludePrereleases(boolean enabled) {
        prefs.edit().putBoolean("include_prereleases", enabled).apply();
    }

    public boolean isSwipeUpAnimationEnabled() {
        return prefs.getBoolean("swipe_up_anim_enabled", true);
    }

    public void setSwipeUpAnimationEnabled(boolean enabled) {
        prefs.edit().putBoolean("swipe_up_anim_enabled", enabled).apply();
    }

    public int getSwipeDeleteDirection() {
        return prefs.getInt("swipe_delete_direction", 0);
    }

    public void setSwipeDeleteDirection(int dir) {
        prefs.edit().putInt("swipe_delete_direction", dir == 1 ? 1 : 0).apply();
    }

    public boolean isSwipeSelectAllEnabled() {
        return prefs.getBoolean("swipe_select_all_enabled", true);
    }

    public void setSwipeSelectAllEnabled(boolean enabled) {
        prefs.edit().putBoolean("swipe_select_all_enabled", enabled).apply();
    }

    /** What the select swipe selects: 0 = all text, 1 = the current paragraph. */
    public int getSwipeSelectMode() {
        return prefs.getInt("swipe_select_mode", 0);
    }

    public void setSwipeSelectMode(int mode) {
        prefs.edit().putInt("swipe_select_mode", mode).apply();
    }

    public static final int SWIPE_DOWN_SYMBOLS = 0;
    public static final int SWIPE_DOWN_HIDE_KEYBOARD = 1;
    public static final int SWIPE_DOWN_COPY_PASTE = 2;

    /**
     * What swiping down on the keyboard does:
     * 0 = Symbols (?123 / ABC toggle — default), 1 = Hide keyboard, 2 = Copy / Paste.
     * Performs a one-time migration from legacy boolean preferences if unset.
     */
    public int getSwipeDownMode() {
        if (prefs.contains("swipe_down_mode")) {
            int m = prefs.getInt("swipe_down_mode", SWIPE_DOWN_SYMBOLS);
            return (m >= SWIPE_DOWN_SYMBOLS && m <= SWIPE_DOWN_COPY_PASTE) ? m : SWIPE_DOWN_SYMBOLS;
        }
        int migrated = SWIPE_DOWN_SYMBOLS;
        if (!prefs.getBoolean("swipe_down_symbols_enabled", false)
                && prefs.contains("swipe_down_copy_paste_enabled")
                && prefs.getBoolean("swipe_down_copy_paste_enabled", false)) {
            migrated = SWIPE_DOWN_COPY_PASTE;
        }
        prefs.edit().putInt("swipe_down_mode", migrated).apply();
        return migrated;
    }

    public void setSwipeDownMode(int mode) {
        int clamped = (mode >= SWIPE_DOWN_SYMBOLS && mode <= SWIPE_DOWN_COPY_PASTE)
                ? mode : SWIPE_DOWN_SYMBOLS;
        prefs.edit()
                .putInt("swipe_down_mode", clamped)
                .putBoolean("swipe_down_symbols_enabled", clamped == SWIPE_DOWN_SYMBOLS)
                .putBoolean("swipe_down_copy_paste_enabled", clamped == SWIPE_DOWN_COPY_PASTE)
                .apply();
    }

    public boolean isSwipeDownCopyPasteEnabled() {
        return getSwipeDownMode() == SWIPE_DOWN_COPY_PASTE;
    }

    public boolean isSwipeDownSymbolsEnabled() {
        return getSwipeDownMode() == SWIPE_DOWN_SYMBOLS;
    }

    public boolean isSwipeDownHideKeyboardEnabled() {
        return getSwipeDownMode() == SWIPE_DOWN_HIDE_KEYBOARD;
    }

    public void setSwipeDownSymbolsEnabled(boolean enabled) {
        setSwipeDownMode(enabled ? SWIPE_DOWN_SYMBOLS : SWIPE_DOWN_COPY_PASTE);
    }

    public void setSwipeDownCopyPasteEnabled(boolean enabled) {
        setSwipeDownMode(enabled ? SWIPE_DOWN_COPY_PASTE : SWIPE_DOWN_SYMBOLS);
    }

    /** Toolbar icons slide down and hide when suggestions show, and come back after. On by default. */
    public boolean isToolbarAnimationEnabled() {
        return prefs.getBoolean("toolbar_anim_enabled", true);
    }

    public void setToolbarAnimationEnabled(boolean enabled) {
        prefs.edit().putBoolean("toolbar_anim_enabled", enabled).apply();
    }

    public boolean isKeyBounceAnimationEnabled() {
        return prefs.getBoolean("key_bounce_anim_enabled", false);
    }

    public void setKeyBounceAnimationEnabled(boolean enabled) {
        prefs.edit().putBoolean("key_bounce_anim_enabled", enabled).apply();
    }

    /** Emoji size level 1..10 (shown to the user). Level 5 is the default (30 sp). */
    public static final int EMOJI_LEVEL_DEFAULT = 6;

    public static float emojiSpForLevel(int level) {
        int l = Math.max(1, Math.min(10, level));
        return l <= 5 ? 20f + (l - 1) * 2.5f : 30f + (l - 5);
    }

    public int getEmojiSizeLevel() {
        if (prefs.contains("emoji_size_level")) {
            return Math.max(1, Math.min(10, prefs.getInt("emoji_size_level", EMOJI_LEVEL_DEFAULT)));
        }
        if (prefs.contains("emoji_size_sp")) {
            // Someone who picked a size before levels existed: keep the closest one.
            int old = prefs.getInt("emoji_size_sp", 23);
            int best = EMOJI_LEVEL_DEFAULT;
            float bestDiff = Float.MAX_VALUE;
            for (int l = 1; l <= 10; l++) {
                float d = Math.abs(emojiSpForLevel(l) - old);
                if (d < bestDiff) { bestDiff = d; best = l; }
            }
            return best;
        }
        return EMOJI_LEVEL_DEFAULT;
    }

    public void setEmojiSizeLevel(int level) {
        prefs.edit().putInt("emoji_size_level", Math.max(1, Math.min(10, level))).apply();
    }

    public float getEmojiSizeSp() {
        return emojiSpForLevel(getEmojiSizeLevel());
    }

    public void clearRecentEmojis() {
        prefs.edit()
                .putString("recent_emojis_v7", "[]")
                .remove("emoji_freq_v1")
                .apply();
    }

    /** The skin tone last picked from an emoji's long-press (0 = default yellow); emoji search uses it. */
    public int getEmojiSkinTone() {
        return prefs.getInt("emoji_skin_tone", 0);
    }

    public void setEmojiSkinTone(int tone) {
        prefs.edit().putInt("emoji_skin_tone", tone).apply();
    }


    public void removeRecentEmoji(String emoji) {
        List<String> current = new ArrayList<>(getRecentEmojis());
        current.remove(emoji);
        try {
            JSONArray arr = new JSONArray();
            for (String e : current) arr.put(e);
            Map<String, Integer> freq = loadEmojiFrequencyMap();
            freq.remove(emoji);
            JSONObject freqObj = new JSONObject();
            for (Map.Entry<String, Integer> entry : freq.entrySet()) {
                freqObj.put(entry.getKey(), entry.getValue());
            }
            prefs.edit()
                    .putString("recent_emojis_v7", arr.toString())
                    .putString("emoji_freq_v1", freqObj.toString())
                    .apply();
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "removeRecentEmoji()", e);
        }
    }

    /** True once, the first time asked after this version is installed: the picture cache is to be emptied. */
    public boolean takeImageCacheReset() {
        if (prefs.getBoolean("image_cache_reset_v1", false)) return false;
        prefs.edit().putBoolean("image_cache_reset_v1", true).apply();
        return true;
    }

    public boolean isNumberRowForPasswords() {
        return prefs.getBoolean("number_row_for_passwords", true);
    }

    public void setNumberRowForPasswords(boolean enabled) {
        prefs.edit().putBoolean("number_row_for_passwords", enabled).apply();
    }

    /** Typing in two languages: the one pair, stored as "a,b", or "" when off. */
    public String getMultilingualPair() {
        return prefs.getString("multilingual_pair", "");
    }

    public void setMultilingualPair(String a, String b) {
        String v = (a == null || b == null || a.equals(b)) ? "" : a + "," + b;
        prefs.edit().putString("multilingual_pair", v).apply();
    }

    /** The second language typed together with this one, or null. */
    public String multilingualPartner(String code) {
        return Multilingual.partnerOf(getMultilingualPair(), code, getEnabledLanguages());
    }

    /** Words above the letters (BlackBerry style): off by default. While on, the bar shows no words. */
    public boolean isWordsOnKeysEnabled() {
        return prefs.getBoolean("words_on_keys", false);
    }

    public void setWordsOnKeysEnabled(boolean enabled) {
        prefs.edit().putBoolean("words_on_keys", enabled).apply();
    }

    public boolean isNumberRowEnabled() {
        return prefs.getBoolean("number_row_enabled", false);
    }

    public void setNumberRowEnabled(boolean enabled) {
        prefs.edit().putBoolean("number_row_enabled", enabled).apply();
    }

    /** Symbols page: each key's first long-press symbol shown small in its corner. */
    /** The long-press of a Latin letter starts with a symbol. */
    public boolean isLetterSymbolsEnabled() {
        return prefs.getBoolean("letter_symbols", false);
    }

    public void setLetterSymbolsEnabled(boolean enabled) {
        prefs.edit().putBoolean("letter_symbols", enabled).apply();
    }

    public boolean isSymbolHintsEnabled() {
        return prefs.getBoolean("symbol_hints", false);
    }

    public void setSymbolHintsEnabled(boolean enabled) {
        prefs.edit().putBoolean("symbol_hints", enabled).apply();
    }

    public boolean isArabicIndicDigits() {
        return prefs.getBoolean("arabic_indic_digits", false);
    }

    public void setArabicIndicDigits(boolean enabled) {
        prefs.edit().putBoolean("arabic_indic_digits", enabled).apply();
    }

    public boolean isScreenshotClipEnabled() {
        // bkey (lite) build never requests photos/storage access, so this
        // stays off there even if the pref was left on from before an update
        // (the setting UI for it is hidden in that build too).
        boolean on = prefs.getBoolean("screenshot_clip_enabled", false);
        if (!BuildConfig.OTP_FEATURES_ENABLED) {
            // Switching to the standard build and back to Plus must not leave it "on".
            if (on) prefs.edit().putBoolean("screenshot_clip_enabled", false).apply();
            return false;
        }
        // The photos permission is gone (e.g. after the standard build replaced Plus): the switch
        // must read off so turning it on asks for the permission again.
        if (on && !ScreenshotClip.hasPermission(appCtx)) {
            prefs.edit().putBoolean("screenshot_clip_enabled", false).apply();
            return false;
        }
        return on;
    }

    public void setScreenshotClipEnabled(boolean enabled) {
        prefs.edit().putBoolean("screenshot_clip_enabled", enabled).apply();
    }

    /**
     * The languages the keyboard can type in, in the order they should be cycled through
     * (tap the language key, or swipe the space bar). Always at least one.
     *
     * Reads the new ordered-list setting once it exists; the very first time, it migrates
     * whatever the old two-language on/off setting had (Arabic+English only -- Spanish was
     * never selectable under that scheme, so it never appears from a migration).
     */
    public List<String> getEnabledLanguages() {
        String stored = prefs.getString("enabled_languages", null);
        if (stored == null) {
            int mode = prefs.getInt("language_mode", LANGUAGE_MODE_BOTH);
            if (mode == LANGUAGE_MODE_ARABIC_ONLY) return Arrays.asList(LANG_AR);
            if (mode == LANGUAGE_MODE_ENGLISH_ONLY) return Arrays.asList(LANG_EN);
            return Arrays.asList(LANG_AR, LANG_EN);
        }
        List<String> out = new ArrayList<>();
        for (String code : stored.split(",")) {
            String c = code.trim();
            if (!c.isEmpty() && !out.contains(c)) out.add(c);
        }
        if (out.isEmpty()) out.add(LANG_AR);
        return out;
    }

    /**
     * On a fresh install, turns on the keyboard languages that match the device's own language
     * list (same order). Runs once, never touches an existing user's choice or an upgrade.
     */
    public void autoSetupLanguagesOnFirstRun(Context ctx) {
        if (prefs.getBoolean("languages_auto_done", false)) return;
        prefs.edit().putBoolean("languages_auto_done", true).apply();
        try {
            if (prefs.contains("enabled_languages") || prefs.contains("language_mode")) return;
            android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (pi.firstInstallTime != pi.lastUpdateTime) return;
            // Fresh install: blue Enter key (voice typing stays on, its default).
            if (!prefs.contains("enter_color")) prefs.edit().putInt("enter_color", 0xFF8AB4F8).apply();
            // Fresh install: English keycaps follow Shift instead of always showing capitals.
            if (!prefs.contains("always_uppercase_keycaps_en")) prefs.edit().putBoolean("always_uppercase_keycaps_en", false).apply();
            // Fresh install: old clipboard items are deleted after 1 hour (upgrades keep 7 days).
            if (!prefs.contains("clip_retention_hours") && !prefs.contains("clip_retention_days")) prefs.edit().putInt("clip_retention_hours", 1).apply();
            // Fresh install: key taps use the phone's own system click (upgrades keep their sound).
            if (!prefs.contains("sound_profile")) prefs.edit().putInt("sound_profile", SOUND_PROFILE_SYSTEM).apply();
            // Fresh install: the keyboard's height suits the screen (upgrades keep the height they are used to).
            prefs.edit().putBoolean("height_by_screen", true).apply();
            // Fresh install: suggestion text starts at +3 (upgrades keep theirs).
            if (!prefs.contains("suggestion_text_level")) prefs.edit().putInt("suggestion_text_level", 3).apply();
            // Fresh install: every keyboard sound starts off until the person turns it on (upgrades keep theirs).
            prefs.edit().putBoolean("sound_enabled", false).putBoolean("swipe_sound_enabled", false).apply();
            android.os.LocaleList locales = android.content.res.Resources.getSystem().getConfiguration().getLocales();
            List<String> supported = Arrays.asList(ALL_LANGUAGES);
            List<String> out = new ArrayList<>();
            for (int i = 0; i < locales.size(); i++) {
                String code = locales.get(i).getLanguage();
                // Android may report Indonesian with its old code "in".
                if ("in".equals(code)) code = LANG_ID;
                // Filipino: some phones report the old Tagalog code.
                if ("tl".equals(code)) code = LANG_FIL;
                // Portuguese: Brazil gets Brazilian Portuguese, every other country Portugal's.
                if (LANG_PT.equals(code) && "BR".equalsIgnoreCase(locales.get(i).getCountry())) code = LANG_PT_BR;
                // English (India): India gets English (India) with multi-Indian Roman auto-detection.
                if (LANG_EN.equals(code) && "IN".equalsIgnoreCase(locales.get(i).getCountry())) code = LANG_EN_IN;
                if (LANG_HI.equals(code) && "Latn".equalsIgnoreCase(locales.get(i).getScript())) code = LANG_HI_LATN;
                if (supported.contains(code) && !out.contains(code)) out.add(code);
            }
            if (!out.isEmpty()) setEnabledLanguages(out);
        } catch (Exception ignored) {
        }
    }

    public void setEnabledLanguages(List<String> codes) {
        List<String> clean = new ArrayList<>();
        if (codes != null) {
            for (String c : codes) if (c != null && !clean.contains(c)) clean.add(c);
        }
        if (clean.isEmpty()) clean.add(LANG_AR);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < clean.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(clean.get(i));
        }
        prefs.edit().putString("enabled_languages", sb.toString()).apply();
    }

    public boolean isVoiceButtonEnabled() {
        return prefs.getBoolean("voice_button_enabled", true);
    }

    public void setVoiceButtonEnabled(boolean enabled) {
        prefs.edit().putBoolean("voice_button_enabled", enabled).apply();
    }

    /** Plus only: whether the emoji panel shows its GIF tab. */
    public boolean isGifTabEnabled() {
        return prefs.getBoolean("gif_tab_enabled", true);
    }

    public void setGifTabEnabled(boolean enabled) {
        prefs.edit().putBoolean("gif_tab_enabled", enabled).apply();
    }

    public boolean isStickerTabEnabled() {
        return prefs.getBoolean("sticker_tab_enabled", true);
    }

    public void setStickerTabEnabled(boolean enabled) {
        prefs.edit().putBoolean("sticker_tab_enabled", enabled).apply();
    }

    public boolean isClipChipEnabled() {
        // Needs no special permission (just the system clipboard listener),
        // so unlike screenshot-to-clipboard this works the same in both the
        // bkey (lite) and Plus (full) builds.
        return prefs.getBoolean("clip_chip_enabled", true);
    }

    public void setClipChipEnabled(boolean enabled) {
        prefs.edit().putBoolean("clip_chip_enabled", enabled).apply();
    }

    public boolean isClipPhoneButtonEnabled() {
        return prefs.getBoolean("clip_phone_button", true);
    }

    public void setClipPhoneButtonEnabled(boolean enabled) {
        prefs.edit().putBoolean("clip_phone_button", enabled).apply();
    }

    public boolean isClipMailButtonEnabled() {
        return prefs.getBoolean("clip_mail_button", true);
    }

    public void setClipMailButtonEnabled(boolean enabled) {
        prefs.edit().putBoolean("clip_mail_button", enabled).apply();
    }

    public static final int CLIP_RETENTION_NEVER = -1;

    public int getClipRetentionHours() {
        if (prefs.contains("clipboard_retention_hours")) {
            int h = prefs.getInt("clipboard_retention_hours", 24);
            return h <= 0 ? CLIP_RETENTION_NEVER : h;
        }
        if (prefs.contains("clip_retention_hours")) {
            int h = prefs.getInt("clip_retention_hours", 24);
            return h <= 0 ? CLIP_RETENTION_NEVER : h;
        }
        if (prefs.contains("clip_retention_days")) {
            int d = prefs.getInt("clip_retention_days", 1);
            return d <= 0 ? CLIP_RETENTION_NEVER : d * 24;
        }
        return 24;
    }

    public void setClipRetentionHours(int hours) {
        int normalized = hours <= 0 ? CLIP_RETENTION_NEVER : hours;
        prefs.edit().putInt("clipboard_retention_hours", normalized).apply();
    }

    public boolean isIncognitoMode() {
        return prefs.getBoolean("incognito_mode", false);
    }

    public void setIncognitoMode(boolean enabled) {
        prefs.edit().putBoolean("incognito_mode", enabled).apply();
    }

    /** While incognito is on, also hide the words the keyboard learned earlier (base dictionary only). */
    public boolean isHideLearnedInIncognito() {
        return prefs.getBoolean("incognito_hide_learned", true);
    }

    public void setHideLearnedInIncognito(boolean enabled) {
        prefs.edit().putBoolean("incognito_hide_learned", enabled).apply();
    }

    /** Dark/light mode for the app's own settings screens (not the keyboard's color theme). */
    /** Settings in dark: the moon button's choice, or the phone's dark theme until it's used. */
    public boolean isAppDarkMode() {
        if (!prefs.contains("app_dark_mode")) return systemIsNight();
        return prefs.getBoolean("app_dark_mode", false);
    }

    public void setAppDarkMode(boolean enabled) {
        prefs.edit().putBoolean("app_dark_mode", enabled).apply();
    }

    public int getOneHandedMode() {
        return prefs.getInt("one_handed_mode", 0);
    }

    public void setOneHandedMode(int mode) {
        prefs.edit().putInt("one_handed_mode", Math.max(0, Math.min(2, mode))).apply();
    }

    public static final int FR_LAYOUT_AZERTY = 0;
    public static final int FR_LAYOUT_QWERTY = 1;

    /** French key layout. Until the user picks one: AZERTY, or QWERTY when the phone is set to
     *  Canadian French (QWERTY is the norm there). */
    public int getFrenchLayout() {
        if (prefs.contains("french_layout")) return prefs.getInt("french_layout", FR_LAYOUT_AZERTY);
        try {
            android.os.LocaleList locales = android.content.res.Resources.getSystem().getConfiguration().getLocales();
            for (int i = 0; i < locales.size(); i++) {
                java.util.Locale l = locales.get(i);
                if ("fr".equals(l.getLanguage())) {
                    return "CA".equals(l.getCountry()) ? FR_LAYOUT_QWERTY : FR_LAYOUT_AZERTY;
                }
            }
        } catch (Exception ignored) {}
        return FR_LAYOUT_AZERTY;
    }

    public void setFrenchLayout(int layout) {
        prefs.edit().putInt("french_layout", layout == FR_LAYOUT_QWERTY ? FR_LAYOUT_QWERTY : FR_LAYOUT_AZERTY).apply();
    }

    public boolean isFrenchAzerty() {
        return getFrenchLayout() == FR_LAYOUT_AZERTY;
    }

    public static final int NL_LAYOUT_QWERTY = 0;
    public static final int NL_LAYOUT_AZERTY = 1;

    /** Dutch key layout. Until the user picks one: QWERTY (the norm in the Netherlands), or AZERTY
     *  when the phone is set to Belgian Dutch (AZERTY is the norm there). */
    public int getDutchLayout() {
        if (prefs.contains("dutch_layout")) return prefs.getInt("dutch_layout", NL_LAYOUT_QWERTY);
        try {
            android.os.LocaleList locales = android.content.res.Resources.getSystem().getConfiguration().getLocales();
            for (int i = 0; i < locales.size(); i++) {
                java.util.Locale l = locales.get(i);
                if ("nl".equals(l.getLanguage())) {
                    return "BE".equals(l.getCountry()) ? NL_LAYOUT_AZERTY : NL_LAYOUT_QWERTY;
                }
            }
        } catch (Exception ignored) {}
        return NL_LAYOUT_QWERTY;
    }

    public void setDutchLayout(int layout) {
        prefs.edit().putInt("dutch_layout", layout == NL_LAYOUT_AZERTY ? NL_LAYOUT_AZERTY : NL_LAYOUT_QWERTY).apply();
    }

    public boolean isDutchAzerty() {
        return getDutchLayout() == NL_LAYOUT_AZERTY;
    }

    /** Bangla key layout: 0 = phonetic (default), 1 = BSTI Mobile (BDS 1738:2018), 2 = Probhat, 3 = Alphabetical (অআই). */
    public static final int BANGLA_LAYOUT_ALPHABETICAL = 3;

    public int getBanglaLayout() {
        return prefs.getInt("bangla_layout", 0);
    }

    public void setBanglaLayout(int mode) {
        prefs.edit().putInt("bangla_layout", mode).apply();
    }

    /** Hindi key layout: 0 = Hindi typed with English letters, "abc → हिन्दी" (default, as on
     *  Gboard), 1 = InScript. */
    public int getHindiLayout() {
        return prefs.getInt("hindi_layout", 0);
    }

    public void setHindiLayout(int mode) {
        prefs.edit().putInt("hindi_layout", mode == 1 ? 1 : 0).apply();
    }

    /** Urdu key layout: 0 = phonetic (default), 1 = alphabetical in four rows, as on Gboard. */
    public int getUrduLayout() {
        return prefs.getInt("urdu_layout", 0);
    }

    public void setUrduLayout(int mode) {
        prefs.edit().putInt("urdu_layout", mode == 1 ? 1 : 0).apply();
    }

    /** Czech: 0 = QWERTZ (default, as on Gboard), 1 = QWERTY. */
    public int getCzechLayout() {
        return prefs.getInt("czech_layout", 0);
    }

    public void setCzechLayout(int mode) {
        prefs.edit().putInt("czech_layout", mode == 1 ? 1 : 0).apply();
    }

    /** Hungarian: 0 = QWERTZ (default), 1 = QWERTY. */
    public int getHungarianLayout() {
        return prefs.getInt("hungarian_layout", 0);
    }

    public void setHungarianLayout(int mode) {
        prefs.edit().putInt("hungarian_layout", mode == 1 ? 1 : 0).apply();
    }

    /** Turkish: 0 = QWERTY (default, as on Gboard), 1 = Türkçe-Q. */
    public int getTurkishLayout() {
        return prefs.getInt("turkish_layout", 0);
    }

    public void setTurkishLayout(int mode) {
        prefs.edit().putInt("turkish_layout", mode == 1 ? 1 : 0).apply();
    }

    /** 0 = automatic (wide screens), 1 = always split, 2 = never split. */
    public int getSplitKeyboardMode() {
        return prefs.getInt("split_keyboard_mode", 0);
    }

    public void setSplitKeyboardMode(int mode) {
        prefs.edit().putInt("split_keyboard_mode", Math.max(0, Math.min(2, mode))).apply();
    }

    public boolean isSwipeDeleteWordEnabled() {
        return prefs.getBoolean("swipe_delete_word_enabled", true);
    }

    public void setSwipeDeleteWordEnabled(boolean enabled) {
        prefs.edit().putBoolean("swipe_delete_word_enabled", enabled).apply();
    }

    // Buttons that can sit in the clipboard panel's top bar (1 to 4 of them, in this order).

    /** The tools shown in the suggestion bar while it has no words (StripTools ids, in order).
     *  Empty when the user removed them all. */
    public List<String> getStripTools(boolean gifAvailable) {
        if (!prefs.contains("strip_tools")) return new ArrayList<>(StripTools.DEFAULT_BAR);
        String raw = prefs.getString("strip_tools", "");
        List<String> ids = new ArrayList<>();
        for (String t : raw.split(",")) if (!t.trim().isEmpty()) ids.add(t.trim());
        return StripTools.clean(ids, gifAvailable);
    }

    public void setStripTools(List<String> tools) {
        StringBuilder sb = new StringBuilder();
        for (String t : tools) {
            if (sb.length() > 0) sb.append(',');
            sb.append(t);
        }
        prefs.edit().putString("strip_tools", sb.toString()).apply();
    }

    /** Every tool in the user's order for the tools panel (StripTools ids). */
    public List<String> getToolsOrder(boolean gifAvailable) {
        List<String> ids = new ArrayList<>();
        for (String t : prefs.getString("tools_order", "").split(",")) if (!t.trim().isEmpty()) ids.add(t.trim());
        return StripTools.ordered(ids, gifAvailable);
    }

    public void setToolsOrder(List<String> tools) {
        prefs.edit().putString("tools_order", android.text.TextUtils.join(",", tools)).apply();
    }

    /** Quick swipes to delete in a row start removing two words, then three. Off by default. */
    public boolean isFastSwipeDelete() {
        return prefs.getBoolean("fast_swipe_delete", false);
    }

    public void setFastSwipeDelete(boolean enabled) {
        prefs.edit().putBoolean("fast_swipe_delete", enabled).apply();
    }

    public boolean isHideEmojiKey() {
        return prefs.getBoolean("hide_emoji_key", false);
    }

    public void setHideEmojiKey(boolean hide) {
        prefs.edit().putBoolean("hide_emoji_key", hide).apply();
    }

    public boolean isSpaceSwipeLangEnabled() {
        return prefs.getBoolean("space_swipe_lang_enabled", true);
    }

    public void setSpaceSwipeLangEnabled(boolean enabled) {
        prefs.edit().putBoolean("space_swipe_lang_enabled", enabled).apply();
    }

    public boolean isShowLanguageSwitchKey() {
        return prefs.getBoolean("show_language_switch_key", true);
    }

    public void setShowLanguageSwitchKey(boolean show) {
        prefs.edit().putBoolean("show_language_switch_key", show).apply();
    }

    public boolean isSpaceCursorDragEnabled() {
        return prefs.getBoolean("space_cursor_drag_enabled", true);
    }

    public void setSpaceCursorDragEnabled(boolean enabled) {
        prefs.edit().putBoolean("space_cursor_drag_enabled", enabled).apply();
    }

    public boolean isAutoCorrectEnabled() {
        return prefs.getBoolean("auto_correct_enabled", false);
    }

    public void setAutoCorrectEnabled(boolean enabled) {
        prefs.edit().putBoolean("auto_correct_enabled", enabled).apply();
    }

    // Words the user reversed with Backspace right after an auto-correction. They are never
    // auto-corrected again (stored lowercase, on this device only, capped so it can't grow forever).
    private static final String KEY_AUTOCORRECT_EXCEPTIONS = "autocorrect_exceptions";
    private static final int MAX_AUTOCORRECT_EXCEPTIONS = 500;

    public boolean isAutoCorrectException(String word) {
        if (word == null || word.isEmpty()) return false;
        java.util.Set<String> set = prefs.getStringSet(KEY_AUTOCORRECT_EXCEPTIONS, null);
        return set != null && set.contains(word.toLowerCase(java.util.Locale.ROOT));
    }

    public void addAutoCorrectException(String word) {
        if (word == null || word.isEmpty()) return;
        java.util.Set<String> old = prefs.getStringSet(KEY_AUTOCORRECT_EXCEPTIONS, null);
        java.util.Set<String> set = old == null ? new java.util.HashSet<>() : new java.util.HashSet<>(old);
        if (set.size() >= MAX_AUTOCORRECT_EXCEPTIONS) return;
        set.add(word.toLowerCase(java.util.Locale.ROOT));
        prefs.edit().putStringSet(KEY_AUTOCORRECT_EXCEPTIONS, set).apply();
    }

    // How many times the user reversed the auto-correction of a word. At 2 the word is never
    // auto-corrected again (a single accidental Backspace shouldn't switch the correction off).
    private static final String KEY_AUTOCORRECT_UNDOS = "autocorrect_undo_counts";
    public static final int AUTOCORRECT_UNDOS_TO_STOP = 2;

    public int bumpAutoCorrectUndo(String word) {
        if (word == null || word.isEmpty()) return 0;
        return bumpCountSet(KEY_AUTOCORRECT_UNDOS, word.toLowerCase(java.util.Locale.ROOT), 1, 500);
    }

    public void resetAutoCorrectUndo(String word) {
        if (word == null || word.isEmpty()) return;
        String w = word.toLowerCase(java.util.Locale.ROOT);
        java.util.Set<String> set = prefs.getStringSet(KEY_AUTOCORRECT_UNDOS, null);
        if (set == null) return;
        for (String s : set) {
            if (s.startsWith(w + "|")) { bumpCountSet(KEY_AUTOCORRECT_UNDOS, w, -1000, 500); return; }
        }
    }

    // Words the user mistyped that got auto-corrected (on this device only, never in incognito).
    private static final String KEY_TYPO_COUNTS = "typo_counts";

    public void addTypo(String word, int delta) {
        if (word == null || word.isEmpty()) return;
        bumpCountSet(KEY_TYPO_COUNTS, word.toLowerCase(java.util.Locale.ROOT), delta, 300);
    }

    /** Most frequent mistyped words, as {word, count}, highest first. */
    public java.util.List<String[]> getTopTypos(int limit) {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        java.util.Set<String> set = prefs.getStringSet(KEY_TYPO_COUNTS, null);
        if (set == null) return out;
        for (String s : set) {
            int i = s.lastIndexOf('|');
            if (i <= 0) continue;
            try {
                int n = Integer.parseInt(s.substring(i + 1));
                if (n > 0) out.add(new String[]{s.substring(0, i), String.valueOf(n)});
            } catch (NumberFormatException ignored) {}
        }
        java.util.Collections.sort(out, (a, b) -> Integer.parseInt(b[1]) - Integer.parseInt(a[1]));
        return out.size() > limit ? new java.util.ArrayList<>(out.subList(0, limit)) : out;
    }

    private int bumpCountSet(String key, String word, int delta, int cap) {
        java.util.Set<String> old = prefs.getStringSet(key, null);
        java.util.Set<String> set = new java.util.HashSet<>();
        int count = 0;
        if (old != null) {
            for (String s : old) {
                int i = s.lastIndexOf('|');
                if (i > 0 && s.substring(0, i).equals(word)) {
                    try { count = Integer.parseInt(s.substring(i + 1)); } catch (NumberFormatException ignored) {}
                } else {
                    set.add(s);
                }
            }
        }
        count = Math.max(0, count + delta);
        if (count > 0 && (set.size() < cap)) set.add(word + "|" + count);
        prefs.edit().putStringSet(key, set).apply();
        return count;
    }

    public void clearAutoCorrectExceptions() {
        prefs.edit().remove(KEY_AUTOCORRECT_EXCEPTIONS).remove(KEY_AUTOCORRECT_UNDOS).apply();
    }

    // Sub-option of silent auto-correct: false (default) only corrects when the best candidate
    // clearly beats the runner-up; true also corrects when it is a close call.
    public boolean isAutoCorrectStrong() {
        return prefs.getBoolean("auto_correct_strong", false);
    }

    public void setAutoCorrectStrong(boolean strong) {
        prefs.edit().putBoolean("auto_correct_strong", strong).apply();
    }

    public boolean isAutoLearnEnabled() {
        return prefs.getBoolean("auto_learn_enabled", true);
    }

    public void setAutoLearnEnabled(boolean enabled) {
        prefs.edit().putBoolean("auto_learn_enabled", enabled).apply();
    }

    public boolean isNextWordPredictionEnabled() {
        return prefs.getBoolean("next_word_prediction_enabled", true);
    }

    public void setNextWordPredictionEnabled(boolean enabled) {
        prefs.edit().putBoolean("next_word_prediction_enabled", enabled).apply();
    }

    /** Language the keyboard is typing in right now; written by the keyboard so the settings
     *  screen (a separate prediction engine) knows it. */
    public void setCurrentKeyboardLanguage(String code) {
        if (code == null || code.equals(prefs.getString("current_keyboard_lang", null))) return;
        prefs.edit().putString("current_keyboard_lang", code).apply();
    }

    public String getCurrentKeyboardLanguage() {
        return prefs.getString("current_keyboard_lang", null);
    }

    public boolean isAutoExpandShortcuts() {
        return prefs.getBoolean("auto_expand_shortcuts", true);
    }

    public void setAutoExpandShortcuts(boolean enabled) {
        prefs.edit().putBoolean("auto_expand_shortcuts", enabled).apply();
    }

    public Map<String, String> getShortcuts() {
        Map<String, String> map = new LinkedHashMap<>();
        try {
            String raw = prefs.getString("shortcuts_json_v7", "{}");
            JSONObject obj = new JSONObject(raw);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                String v = obj.optString(k, "");
                if (!k.isEmpty() && !v.isEmpty()) {
                    map.put(k, v);
                }
            }
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "getShortcuts()", e);
        }
        return map;
    }

    public void addShortcut(String shortcutKey, String fullPhrase) {
        if (shortcutKey == null || fullPhrase == null) return;
        String k = shortcutKey.trim();
        String v = fullPhrase.trim();
        if (k.isEmpty() || v.isEmpty()) return;
        Map<String, String> map = getShortcuts();
        map.put(k, v);
        saveShortcutsMap(map);
    }

    public void removeShortcut(String shortcutKey) {
        Map<String, String> map = getShortcuts();
        map.remove(shortcutKey);
        saveShortcutsMap(map);
    }

    // A shortcut's phrase can hold these; they are filled in with the current date/time each
    // time the shortcut is used. Only the ready-made shortcuts put them there.
    public static final String TOKEN_TIME = "{time}";
    public static final String TOKEN_DATE = "{date}";
    public static final String TOKEN_DATETIME = "{datetime}";

    private String fillShortcutTokens(String phrase) {
        if (phrase == null || phrase.indexOf('{') < 0) return phrase;
        try {
            java.util.Date now = new java.util.Date();
            String time = android.text.format.DateFormat.getTimeFormat(appCtx).format(now);
            String date = android.text.format.DateFormat.getDateFormat(appCtx).format(now);
            return phrase.replace(TOKEN_DATETIME, date + " " + time)
                    .replace(TOKEN_TIME, time)
                    .replace(TOKEN_DATE, date);
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "fillShortcutTokens()", e);
            return phrase;
        }
    }

    public String findShortcutExpansion(String typedWord) {
        return fillShortcutTokens(findShortcutExpansionRaw(typedWord));
    }

    private String findShortcutExpansionRaw(String typedWord) {
        if (typedWord == null || typedWord.isEmpty()) return null;
        Map<String, String> map = getShortcuts();
        String typed = typedWord.trim();
        // An exact match always wins (so "Omw" and "omw" can still be two different shortcuts).
        String exact = map.get(typed);
        if (exact != null) return exact;
        // Otherwise ignore the letter case: with auto-capitalization on, "omw" at the start of a
        // sentence is typed as "Omw" and used to miss the shortcut saved as "omw".
        for (Map.Entry<String, String> e : map.entrySet()) {
            if (e.getKey().equalsIgnoreCase(typed)) {
                String full = e.getValue();
                // Typed with a capital first letter -> the expansion starts with a capital too.
                if (!full.isEmpty() && Character.isUpperCase(typed.charAt(0))) {
                    full = full.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + full.substring(1);
                }
                return full;
            }
        }
        return null;
    }

    private void saveShortcutsMap(Map<String, String> map) {
        try {
            JSONObject obj = new JSONObject();
            for (Map.Entry<String, String> e : map.entrySet()) {
                obj.put(e.getKey(), e.getValue());
            }
            prefs.edit().putString("shortcuts_json_v7", obj.toString()).apply();
        } catch (Exception e) {
            AppLogger.log("KeyboardPreferences", "saveShortcutsMap()", e);
        }
    }

    // Keyed by language code (LANG_AR/LANG_EN/LANG_ES/LANG_HI/LANG_FR) rather than a bare Arabic/not-Arabic
    // boolean -- English and Spanish each need their own dismissed-default-words set, since
    // they're both "not Arabic" but otherwise unrelated languages.
    public java.util.Set<String> getDismissedDefaultWords(String languageCode) {
        String key = "dismissed_defaults_" + languageCode;
        String raw = prefs.getString(key, "");
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        if (!raw.isEmpty()) {
            for (String w : raw.split("\u0001")) {
                if (!w.isEmpty()) out.add(w);
            }
        }
        return out;
    }

    public void dismissDefaultWord(String languageCode, String word) {
        if (word == null || word.isEmpty()) return;
        java.util.Set<String> cur = getDismissedDefaultWords(languageCode);
        cur.add(word);
        String key = "dismissed_defaults_" + languageCode;
        prefs.edit().putString(key, String.join("\u0001", cur)).apply();
    }

    // ── Advanced settings ────────────────────────────────────────────────────

    public boolean isAdvancedVoiceTypingEnabled() {
        return prefs.getBoolean("advanced_voice_typing_enabled", true);
    }

    public void setAdvancedVoiceTypingEnabled(boolean enabled) {
        prefs.edit().putBoolean("advanced_voice_typing_enabled", enabled).apply();
    }

    public boolean isVoiceVerbatimEnabled() {
        return prefs.getBoolean("voice_verbatim_enabled", false);
    }

    public void setVoiceVerbatimEnabled(boolean enabled) {
        prefs.edit().putBoolean("voice_verbatim_enabled", enabled).apply();
    }

    public boolean isRoundedKeysBelkaEnabled() {
        return getKeyboardStyle() == STYLE_M3_BELKA_ROUNDED;
    }

    public void setRoundedKeysBelkaEnabled(boolean enabled) {
        int current = getKeyboardStyle();
        if (enabled) {
            SharedPreferences.Editor ed = prefs.edit();
            if (current != STYLE_M3_BELKA_ROUNDED) {
                ed.putInt("prev_keyboard_style_before_belka", current);
            }
            ed.putInt("keyboard_style", STYLE_M3_BELKA_ROUNDED).apply();
        } else {
            int prev = prefs.getInt("prev_keyboard_style_before_belka", STYLE_GBOARD_MATERIAL);
            if (prev == STYLE_M3_BELKA_ROUNDED) prev = STYLE_GBOARD_MATERIAL;
            prefs.edit().putInt("keyboard_style", prev).apply();
        }
    }

    public boolean isFrequentlyUsedEmojisEnabled() {
        return prefs.getBoolean("frequently_used_emojis_enabled", false);
    }

    public void setFrequentlyUsedEmojisEnabled(boolean enabled) {
        prefs.edit().putBoolean("frequently_used_emojis_enabled", enabled).apply();
    }

    public boolean isQuickEmojiStripEnabled() {
        return prefs.getBoolean("quick_emoji_strip_enabled", true);
    }

    public void setQuickEmojiStripEnabled(boolean enabled) {
        prefs.edit().putBoolean("quick_emoji_strip_enabled", enabled).apply();
    }

    public boolean isClipboardHistoryEnabled() {
        return prefs.getBoolean("clipboard_history_enabled", true);
    }

    public void setClipboardHistoryEnabled(boolean enabled) {
        prefs.edit().putBoolean("clipboard_history_enabled", enabled).apply();
    }

    public boolean isFloatingKeyboardEnabled() {
        return prefs.getBoolean("floating_keyboard_enabled", false);
    }

    public void setFloatingKeyboardEnabled(boolean enabled) {
        prefs.edit().putBoolean("floating_keyboard_enabled", enabled).apply();
    }

    public int getFloatingOffsetX() {
        return prefs.getInt("floating_offset_x", 0);
    }

    public void setFloatingOffsetX(int px) {
        prefs.edit().putInt("floating_offset_x", px).apply();
    }

    public int getFloatingOffsetY() {
        return prefs.getInt("floating_offset_y", 0);
    }

    public void setFloatingOffsetY(int px) {
        prefs.edit().putInt("floating_offset_y", px).apply();
    }

    public String getTranslateSourceLang() {
        String s = prefs.getString("translate_source_lang", "en");
        return (s == null || s.isEmpty()) ? "en" : s;
    }

    public void setTranslateSourceLang(String code) {
        prefs.edit().putString("translate_source_lang", code == null ? "en" : code).apply();
    }

    public String getTranslateTargetLang() {
        String s = prefs.getString("translate_target_lang", "hi");
        return (s == null || s.isEmpty()) ? "hi" : s;
    }

    public void setTranslateTargetLang(String code) {
        prefs.edit().putString("translate_target_lang", code == null ? "hi" : code).apply();
    }

    public boolean isGlideTypingEnabled() {
        return prefs.getBoolean("glide_typing_enabled", true);
    }

    public void setGlideTypingEnabled(boolean enabled) {
        prefs.edit().putBoolean("glide_typing_enabled", enabled).apply();
    }

    public boolean isAppAwareSmartKeysEnabled() {
        return prefs.getBoolean("app_aware_smart_keys_enabled", true);
    }

    public void setAppAwareSmartKeysEnabled(boolean enabled) {
        prefs.edit().putBoolean("app_aware_smart_keys_enabled", enabled).apply();
    }

    public int getUnicodeFontStyle() {
        return BkeyUnicodeFonts.clampStyle(prefs.getInt("unicode_font_style", BkeyUnicodeFonts.STYLE_NORMAL));
    }

    public void setUnicodeFontStyle(int style) {
        prefs.edit().putInt("unicode_font_style", BkeyUnicodeFonts.clampStyle(style)).apply();
    }

    public List<String> getRecentKaomojis() {
        return getRecentKaomoji();
    }

    // ── Visual FX Studio (Turbo RGB, Gyro Glass, Particles, Music-Sync) ──────

    public static final int TURBO_RGB_CHILL = 1;
    public static final int TURBO_RGB_BALANCED = 2;
    public static final int TURBO_RGB_OVERDRIVE = 3;

    public static final int FX_PARTICLE_OFF = 0;
    public static final int FX_PARTICLE_NEON_SPARKS = 1;
    public static final int FX_PARTICLE_CYBER_CONFETTI = 2;
    public static final int FX_PARTICLE_SNOW_GLOW = 3;
    public static final int FX_PARTICLE_FIRE_EMBERS = 4;
    public static final int FX_PARTICLE_SAKURA_PETALS = 5;
    public static final int FX_PARTICLE_LIQUID_RIPPLE = 6;

    public static final int FX_MUSIC_STYLE_SPECTRUM = 0;
    public static final int FX_MUSIC_STYLE_BASS_PULSE = 1;
    public static final int FX_MUSIC_STYLE_FULL_KEY_WAVE = 2;

    public boolean isFxTurboRgbEnabled() {
        return prefs.getBoolean("fx_turbo_rgb_enabled", true);
    }

    public void setFxTurboRgbEnabled(boolean enabled) {
        prefs.edit().putBoolean("fx_turbo_rgb_enabled", enabled).apply();
    }

    /** 1 = Chill, 2 = Balanced (default), 3 = Overdrive. */
    public int getFxTurboRgbSensitivity() {
        int v = prefs.getInt("fx_turbo_rgb_sensitivity", TURBO_RGB_BALANCED);
        return Math.max(TURBO_RGB_CHILL, Math.min(TURBO_RGB_OVERDRIVE, v));
    }

    public void setFxTurboRgbSensitivity(int level) {
        int clamped = Math.max(TURBO_RGB_CHILL, Math.min(TURBO_RGB_OVERDRIVE, level));
        prefs.edit().putInt("fx_turbo_rgb_sensitivity", clamped).apply();
    }

    public boolean isFxGyroParallaxEnabled() {
        return prefs.getBoolean("fx_gyro_parallax_enabled", false);
    }

    public void setFxGyroParallaxEnabled(boolean enabled) {
        prefs.edit().putBoolean("fx_gyro_parallax_enabled", enabled).apply();
    }

    public boolean isFxLiquidGlassKeysEnabled() {
        return prefs.getBoolean("fx_liquid_glass_keys_enabled", false);
    }

    public void setFxLiquidGlassKeysEnabled(boolean enabled) {
        prefs.edit().putBoolean("fx_liquid_glass_keys_enabled", enabled).apply();
    }

    /** 0..100 (default 65). */
    public int getFxGyroIntensity() {
        return Math.max(0, Math.min(100, prefs.getInt("fx_gyro_intensity", 65)));
    }

    public void setFxGyroIntensity(int intensity) {
        prefs.edit().putInt("fx_gyro_intensity", Math.max(0, Math.min(100, intensity))).apply();
    }

    /** 0 = Off, 1..6 = Particle FX preset. */
    public int getFxParticleStyle() {
        int v = prefs.getInt("fx_particle_style", FX_PARTICLE_OFF);
        return Math.max(FX_PARTICLE_OFF, Math.min(FX_PARTICLE_LIQUID_RIPPLE, v));
    }

    public void setFxParticleStyle(int style) {
        int clamped = Math.max(FX_PARTICLE_OFF, Math.min(FX_PARTICLE_LIQUID_RIPPLE, style));
        prefs.edit().putInt("fx_particle_style", clamped).apply();
    }

    /** 0..100 (default 70). */
    public int getFxParticleIntensity() {
        return Math.max(0, Math.min(100, prefs.getInt("fx_particle_intensity", 70)));
    }

    public void setFxParticleIntensity(int intensity) {
        prefs.edit().putInt("fx_particle_intensity", Math.max(0, Math.min(100, intensity))).apply();
    }

    public boolean isFxMusicSyncEnabled() {
        return prefs.getBoolean("fx_music_sync_enabled", false);
    }

    public void setFxMusicSyncEnabled(boolean enabled) {
        prefs.edit().putBoolean("fx_music_sync_enabled", enabled).apply();
    }

    /** 0 = Spectrum Columns, 1 = Bass Pulse Border, 2 = Full Key Wave. */
    public int getFxMusicSyncStyle() {
        int v = prefs.getInt("fx_music_sync_style", FX_MUSIC_STYLE_SPECTRUM);
        return Math.max(FX_MUSIC_STYLE_SPECTRUM, Math.min(FX_MUSIC_STYLE_FULL_KEY_WAVE, v));
    }

    public void setFxMusicSyncStyle(int style) {
        int clamped = Math.max(FX_MUSIC_STYLE_SPECTRUM, Math.min(FX_MUSIC_STYLE_FULL_KEY_WAVE, style));
        prefs.edit().putInt("fx_music_sync_style", clamped).apply();
    }

    /** 0..100 (default 75). */
    public int getFxMusicSyncSensitivity() {
        return Math.max(0, Math.min(100, prefs.getInt("fx_music_sync_sensitivity", 75)));
    }

    public void setFxMusicSyncSensitivity(int sensitivity) {
        prefs.edit().putInt("fx_music_sync_sensitivity", Math.max(0, Math.min(100, sensitivity))).apply();
    }

    public void resetAdvancedSettings() {
        SharedPreferences.Editor ed = prefs.edit();
        ed.putBoolean("app_aware_smart_keys_enabled", true);
        ed.putBoolean("advanced_voice_typing_enabled", true);
        ed.putBoolean("voice_verbatim_enabled", false);
        ed.putBoolean("frequently_used_emojis_enabled", false);
        ed.putBoolean("quick_emoji_strip_enabled", true);
        if (getKeyboardStyle() == STYLE_M3_BELKA_ROUNDED) {
            int prev = prefs.getInt("prev_keyboard_style_before_belka", STYLE_GBOARD_MATERIAL);
            if (prev == STYLE_M3_BELKA_ROUNDED) prev = STYLE_GBOARD_MATERIAL;
            ed.putInt("keyboard_style", prev);
        }
        ed.apply();
    }
}
