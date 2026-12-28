package com.bbgboard.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class ClipboardRepository {

    public static class ClipEntry {
        public final String text;
        public boolean pinned;
        public long time;

        public ClipEntry(String text, boolean pinned) {
            this(text, pinned, System.currentTimeMillis());
        }

        public ClipEntry(String text, boolean pinned, long time) {
            this.text = text;
            this.pinned = pinned;
            this.time = time;
        }
    }

    private static final String KEY_PLAIN = "clips_v1";
    private static final String KEY_ENC = "clips_v2_enc";
    private static final String KS_ALIAS = "bkey_clip_key";
    private static final long HOUR_MS = 60L * 60L * 1000L;
    static final int MAX_UNPINNED_ITEMS = 100;

    private final SharedPreferences prefs;
    private final KeyboardPreferences keyboardPrefs;
    private final List<ClipEntry> items = new ArrayList<>();
    private static final List<ClipEntry> memoryFallbackItems = new ArrayList<>();
    private static volatile boolean memoryFallbackActive = false;

    private static volatile SecretKey cachedKey;

    public ClipboardRepository(Context context) {
        this.prefs = context.getSharedPreferences("bb_keyboard_clipboard_prefs", Context.MODE_PRIVATE);
        this.keyboardPrefs = new KeyboardPreferences(context);

        load();

        if (prefs.contains(KEY_PLAIN)) {
            save();
        }
    }

    public synchronized List<ClipEntry> getClips() {
        load();
        if (pruneOld()) save();
        List<ClipEntry> sorted = new ArrayList<>(items);
        Collections.sort(sorted, (a, b) -> Boolean.compare(b.pinned, a.pinned));
        return sorted;
    }

    /** Pure helper for pruning expired unpinned clips and trimming unpinned count to maxUnpinned. */
    static boolean pruneExpired(List<ClipEntry> list, int retentionHours, long nowMs) {
        if (list == null || retentionHours <= 0) return false;
        long limit = nowMs - retentionHours * HOUR_MS;
        boolean changed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            ClipEntry e = list.get(i);
            if (!e.pinned && e.time < limit) {
                list.remove(i);
                changed = true;
            }
        }
        return changed;
    }

    static boolean trimUnpinnedToCap(List<ClipEntry> list, int maxUnpinned) {
        if (list == null || maxUnpinned < 0) return false;
        int unpinnedCount = 0;
        for (ClipEntry e : list) {
            if (!e.pinned) unpinnedCount++;
        }
        boolean changed = false;
        for (int i = list.size() - 1; i >= 0 && unpinnedCount > maxUnpinned; i--) {
            if (!list.get(i).pinned) {
                list.remove(i);
                unpinnedCount--;
                changed = true;
            }
        }
        return changed;
    }

    private boolean pruneOld() {
        return pruneExpired(items, keyboardPrefs.getClipRetentionHours(), System.currentTimeMillis());
    }

    public synchronized void addClip(String rawText, boolean pinned) {
        if (rawText == null) return;
        String clean = rawText.trim();
        if (clean.isEmpty()) return;
        load();

        int existingIndex = -1;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).text.equals(clean)) {
                existingIndex = i;
                break;
            }
        }

        if (existingIndex != -1) {
            ClipEntry existing = items.remove(existingIndex);
            existing.time = System.currentTimeMillis();
            items.add(0, existing);
        } else {
            items.add(0, new ClipEntry(clean, pinned));
        }
        pruneOld();
        trimUnpinnedToCap(items, MAX_UNPINNED_ITEMS);
        save();
    }

    public synchronized void togglePin(String text) {
        load();
        for (ClipEntry item : items) {
            if (item.text.equals(text)) {
                item.pinned = !item.pinned;
                save();
                return;
            }
        }
    }

    /** Pins (or unpins) every clip whose text is in the set, in one save. */
    public synchronized void setPinned(java.util.Collection<String> texts, boolean pinned) {
        load();
        for (ClipEntry item : items) {
            if (texts.contains(item.text)) item.pinned = pinned;
        }
        save();
    }

    public synchronized void removeClip(String text) {
        load();
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).text.equals(text)) {
                items.remove(i);
            }
        }
        save();
    }

    public synchronized List<ClipEntry> removeClips(java.util.Collection<String> texts) {
        List<ClipEntry> removed = new ArrayList<>();
        if (texts == null || texts.isEmpty()) return removed;
        load();
        for (int i = items.size() - 1; i >= 0; i--) {
            ClipEntry e = items.get(i);
            if (texts.contains(e.text)) {
                removed.add(0, new ClipEntry(e.text, e.pinned, e.time));
                items.remove(i);
            }
        }
        if (!removed.isEmpty()) save();
        return removed;
    }

    public synchronized List<ClipEntry> clearUnpinned() {
        List<ClipEntry> removed = new ArrayList<>();
        load();
        for (int i = items.size() - 1; i >= 0; i--) {
            ClipEntry e = items.get(i);
            if (!e.pinned) {
                removed.add(0, new ClipEntry(e.text, false, e.time));
                items.remove(i);
            }
        }
        if (!removed.isEmpty()) save();
        return removed;
    }

    public synchronized List<ClipEntry> clearAll() {
        List<ClipEntry> removed = new ArrayList<>();
        load();
        for (ClipEntry e : items) {
            removed.add(new ClipEntry(e.text, e.pinned, e.time));
        }
        if (!items.isEmpty()) {
            items.clear();
            save();
        }
        return removed;
    }

    public synchronized void setPinnedBatch(java.util.Collection<String> texts, boolean pinned) {
        if (texts == null || texts.isEmpty()) return;
        load();
        boolean changed = false;
        for (ClipEntry item : items) {
            if (texts.contains(item.text) && item.pinned != pinned) {
                item.pinned = pinned;
                changed = true;
            }
        }
        if (changed) save();
    }

    public synchronized void restoreClips(List<ClipEntry> entries) {
        if (entries == null || entries.isEmpty()) return;
        load();
        for (int i = entries.size() - 1; i >= 0; i--) {
            ClipEntry e = entries.get(i);
            if (e == null || e.text == null || e.text.trim().isEmpty()) continue;
            boolean exists = false;
            for (ClipEntry cur : items) {
                if (cur.text.equals(e.text)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                items.add(0, new ClipEntry(e.text, e.pinned, e.time));
            }
        }
        save();
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (ClipEntry item : items) {
                JSONObject o = new JSONObject();
                o.put("text", item.text);
                o.put("pinned", item.pinned);
                o.put("time", item.time);
                arr.put(o);
            }
            String json = arr.toString();
            String enc = encrypt(json);
            if (enc == null) {
                synchronized (memoryFallbackItems) {
                    memoryFallbackItems.clear();
                    for (ClipEntry item : items) {
                        memoryFallbackItems.add(new ClipEntry(item.text, item.pinned, item.time));
                    }
                    memoryFallbackActive = true;
                }
                AppLogger.log("ClipboardRepository", "save() encryption failed; keeping clipboard in memory only", null);
                return;
            }
            SharedPreferences.Editor ed = prefs.edit();
            ed.putString(KEY_ENC, enc);
            ed.remove(KEY_PLAIN);
            ed.apply();
            synchronized (memoryFallbackItems) {
                memoryFallbackItems.clear();
                memoryFallbackActive = false;
            }
        } catch (Exception e) {
            AppLogger.log("ClipboardRepository", "save()", e);
        }
    }

    private void load() {
        if (memoryFallbackActive) {
            synchronized (memoryFallbackItems) {
                items.clear();
                for (ClipEntry item : memoryFallbackItems) {
                    items.add(new ClipEntry(item.text, item.pinned, item.time));
                }
            }
            return;
        }
        try {
            String json = null;
            String enc = prefs.getString(KEY_ENC, null);
            if (enc != null && !enc.isEmpty()) {
                json = decrypt(enc);
            }
            if (json == null) {
                json = prefs.getString(KEY_PLAIN, null);
            }
            if (json == null || json.isEmpty()) return;
            JSONArray arr = new JSONArray(json);
            long migrated = System.currentTimeMillis();
            items.clear();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String t = o.optString("text", "");
                if (!t.isEmpty()) {

                    items.add(new ClipEntry(t, o.optBoolean("pinned", false), o.optLong("time", migrated)));
                }
            }
        } catch (Exception e) {
            AppLogger.log("ClipboardRepository", "load()", e);
        }
    }

    private static SecretKey getKey() throws Exception {
        SecretKey k = cachedKey;
        if (k != null) return k;
        synchronized (ClipboardRepository.class) {
            if (cachedKey != null) return cachedKey;
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            if (!ks.containsAlias(KS_ALIAS)) {
                KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
                kg.init(new KeyGenParameterSpec.Builder(KS_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build());
                cachedKey = kg.generateKey();
            } else {
                cachedKey = (SecretKey) ks.getKey(KS_ALIAS, null);
            }
            return cachedKey;
        }
    }

    private static String encrypt(String plain) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, getKey());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(plain.getBytes("UTF-8"));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }

    private static String decrypt(String b64) {
        try {
            byte[] all = Base64.decode(b64, Base64.NO_WRAP);
            if (all.length < 13) return null;
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, getKey(), new GCMParameterSpec(128, all, 0, 12));
            return new String(c.doFinal(all, 12, all.length - 12), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }
}
