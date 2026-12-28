package com.bbgboard.keyboard;

import android.content.ComponentName;
import android.content.Context;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Turns on the keyboard subtypes (res/xml/method.xml) of the languages enabled in bkey, as Gboard
 * does, so the phone's keyboard settings list those languages under bkey, and keeps the one
 * checked in Android's keyboard picker the same as the language bkey types in.
 */
final class ImeSubtypes {
    private ImeSubtypes() {}

    /** Called by the running keyboard, so it only applies once bkey is turned on and picked. */
    static void sync(Context ctx, List<String> languages) {
        // Choosing which subtypes are on is only open to the keyboard itself from Android 14.
        if (Build.VERSION.SDK_INT < 34 || languages == null || languages.isEmpty()) return;
        try {
            InputMethodManager imm = (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm == null) return;
            InputMethodInfo imi = enabledInfo(ctx, imm);
            if (imi == null) return;
            List<Integer> wanted = new ArrayList<>();
            for (int i = 0; i < imi.getSubtypeCount(); i++) {
                InputMethodSubtype st = imi.getSubtypeAt(i);
                if (languages.contains(bkeyCode(st))) wanted.add(st.hashCode());
            }
            if (wanted.isEmpty()) return;
            Set<Integer> current = new HashSet<>();
            for (InputMethodSubtype st : imm.getEnabledInputMethodSubtypeList(imi, false)) current.add(st.hashCode());
            if (current.equals(new HashSet<>(wanted))) return;
            int[] hashes = new int[wanted.size()];
            for (int i = 0; i < hashes.length; i++) hashes[i] = wanted.get(i);
            imm.setExplicitlyEnabledInputMethodSubtypes(imi.getId(), hashes);
        } catch (Exception e) {
            AppLogger.log("ImeSubtypes", "sync()", e);
        }
    }

    /** Marks the language bkey types in as current, so Android's keyboard picker shows it checked. */
    static void select(InputMethodService ime, String code) {
        if (Build.VERSION.SDK_INT < 34 || code == null) return;
        try {
            InputMethodManager imm = (InputMethodManager) ime.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm == null) return;
            InputMethodInfo imi = enabledInfo(ime, imm);
            if (imi == null) return;
            InputMethodSubtype current = imm.getCurrentInputMethodSubtype();
            if (current != null && code.equals(bkeyCode(current))) return;
            for (int i = 0; i < imi.getSubtypeCount(); i++) {
                InputMethodSubtype st = imi.getSubtypeAt(i);
                if (code.equals(bkeyCode(st))) {
                    ime.switchInputMethod(imi.getId(), st);
                    return;
                }
            }
        } catch (Exception e) {
            AppLogger.log("ImeSubtypes", "select()", e);
        }
    }

    private static InputMethodInfo enabledInfo(Context ctx, InputMethodManager imm) {
        String imeId = new ComponentName(ctx, BlackBerryImeService.class).flattenToShortString();
        for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
            if (imeId.equals(info.getId())) return info;
        }
        return null;
    }

    // en-US -> en, en-IN -> en_in, pt-PT -> pt, pt-BR -> pt_br, hi-Latn -> hi_latn, in -> id (bkey's own language codes).
    static String bkeyCode(InputMethodSubtype st) {
        String tag = st.getLanguageTag();
        if ("pt-BR".equalsIgnoreCase(tag)) return KeyboardPreferences.LANG_PT_BR;
        if ("en-IN".equalsIgnoreCase(tag)) return KeyboardPreferences.LANG_EN_IN;
        if ("hi-Latn".equalsIgnoreCase(tag)) return KeyboardPreferences.LANG_HI_LATN;
        int dash = tag.indexOf('-');
        String base = dash < 0 ? tag : tag.substring(0, dash);
        if ("in".equalsIgnoreCase(base) || base.regionMatches(true, 0, "in_", 0, 3)) {
            return KeyboardPreferences.LANG_ID;
        }
        return base;
    }
}
