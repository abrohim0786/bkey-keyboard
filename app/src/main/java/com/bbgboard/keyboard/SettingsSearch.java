package com.bbgboard.keyboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Settings search, the way Android's own Settings app does it: a fixed index of the option
 * titles on each settings page (titles only, never the grey lines under them), matched as the
 * user types. Picking a result opens its page and highlights the option (MainActivity).
 * Each title is the same tr(ar, en) pair the page shows, so the other settings languages come
 * from SettingsText as usual; SettingsSearchTest checks every pair against MainActivity.
 */
final class SettingsSearch {
    private SettingsSearch() {}

    static final int LANGUAGE = 1, THEME = 2, PREFERENCES = 3, CORRECTIONS = 4, OTP = 5,
            GESTURES = 6, SOUND = 7, EMOJI = 8, CLIPBOARD = 9, SHORTCUTS = 10, STATS = 11,
            ABOUT = 12, BACKUP = 13, SUPPORT = 14, SIZE = 15;

    /** Which builds show an option: all, bkey Plus only, the Google Play build only, or every
     *  build but Google Play. */
    static final int ALL = 0, PLUS = 1, PLAY = 2, NOT_PLAY = 3, WITH_GIF = 4;

    interface Tr { String tr(String ar, String en); }

    static final class Entry {
        final int screen;
        /** The title as the page writes it (a slider label keeps its ": "). */
        final String ar, en;
        /** The folded section the option sits in, or null. */
        final String foldAr, foldEn;
        final int build;
        /** True for a page itself (a row on the main settings list). */
        final boolean page;

        Entry(int screen, String ar, String en, String foldAr, String foldEn, int build, boolean page) {
            this.screen = screen;
            this.ar = ar;
            this.en = en;
            this.foldAr = foldAr;
            this.foldEn = foldEn;
            this.build = build;
            this.page = page;
        }
    }

    static final List<Entry> ENTRIES = new ArrayList<>();

    private static void page(int screen, String ar, String en, int build) {
        ENTRIES.add(new Entry(screen, ar, en, null, null, build, true));
    }

    private static void opt(int screen, String ar, String en) {
        ENTRIES.add(new Entry(screen, ar, en, null, null, ALL, false));
    }

    private static void opt(int screen, String ar, String en, int build) {
        ENTRIES.add(new Entry(screen, ar, en, null, null, build, false));
    }

    private static void folded(int screen, String foldAr, String foldEn, String ar, String en) {
        ENTRIES.add(new Entry(screen, ar, en, foldAr, foldEn, ALL, false));
    }

    static {
        page(LANGUAGE, "اللغة", "Language", ALL);
        page(THEME, "المظهر", "Appearance", ALL);
        page(SIZE, "الحجم والمقاسات", "Size & height", ALL);
        page(PREFERENCES, "التفضيلات", "Preferences", ALL);
        page(CORRECTIONS, "التصحيح والاقتراحات", "Corrections & suggestions", ALL);
        page(GESTURES, "إيماءات السحب والأنميشن", "Swipe gestures & animation", ALL);
        page(SOUND, "الصوت والاهتزاز", "Sound & vibration", ALL);
        page(EMOJI, "الإيموجي والرموز", "Emojis & symbols", ALL);
        page(CLIPBOARD, "الحافظة الذكية", "Smart clipboard", ALL);
        page(SHORTCUTS, "اختصارات الكلمات", "Word shortcuts", ALL);
        page(STATS, "إحصائيات الكتابة", "Typing stats", ALL);
        page(ABOUT, "حول التطبيق والنسخ الاحتياطي", "About & backup", ALL);
        page(SUPPORT, "ادعم bkey", "Support bkey", PLAY);

        opt(LANGUAGE, "إضافة لغة", "Add language");
        opt(LANGUAGE, "التبديل بسحب زر المسافة", "Switch by swiping the space bar");

        opt(THEME, "لون السمة", "Theme color");
        opt(THEME, "شكل أزرار الكيبورد", "Key shape");
        opt(THEME, "لون زر الإدخال", "Enter key color");
        opt(THEME, "خط الحروف", "Letter font");
        opt(SIZE, "ارتفاع الكيبورد العام", "Overall keyboard height");
        opt(SIZE, "مساحة تحت الكيبورد", "Space below keyboard");
        opt(SIZE, "ارتفاع صف الاقتراحات العلوي", "Suggestion bar height");
        opt(SIZE, "حجم الحروف داخل المربعات", "Key letter size");
        opt(SIZE, "حجم خط الاقتراحات", "Suggestion text size");

        opt(PREFERENCES, "أحرف كبيرة تلقائياً بداية كل جملة", "Auto-capitalize sentences");
        opt(PREFERENCES, "نقطة بضغط المسافة مرتين", "Double-tap space for period");
        opt(PREFERENCES, "مسافة تلقائية بعد ؟ و !", "Auto-space after ? and !");
        opt(PREFERENCES, "حذف المسافة قبل . ، ؟", "Auto-remove space before . , ?");
        opt(PREFERENCES, "مفتاح الفاصلة", "Comma key");
        opt(PREFERENCES, "زر التراجع بعد المسح", "Undo after deleting");
        opt(PREFERENCES, "الرجوع للحروف بعد الفاصلة العليا", "Auto-switch after apostrophe");
        opt(PREFERENCES, "حروف إنجليزية كابيتال", "Uppercase English keys");
        opt(PREFERENCES, "صف الأرقام أعلى الحروف", "Number row");
        opt(PREFERENCES, "صف الأرقام لكلمات المرور", "Number row for passwords");
        opt(PREFERENCES, "تلميحات الرموز", "Symbol hints");
        opt(PREFERENCES, "رموز بالضغط المطوّل", "Symbols on long-press");
        opt(PREFERENCES, "مدة الضغط المطوّل", "Long-press delay");
        opt(PREFERENCES, "أرقام عربية هندية (١٢٣)", "Arabic-Indic digits (١٢٣)");
        folded(PREFERENCES, "وضع التخفي", "Incognito mode", "وضع التخفي", "Incognito mode");
        folded(PREFERENCES, "وضع التخفي", "Incognito mode",
                "إخفاء كلماتي المتعلَّمة في التخفي", "Hide learned words in incognito");
        opt(PREFERENCES, "وضع اليد الواحدة", "One-handed mode");
        opt(PREFERENCES, "تقسيم الكيبورد على الشاشات الكبيرة", "Split keyboard on large screens");

        opt(CORRECTIONS, "حفظ الكلمات الجديدة تلقائياً", "Save new words automatically");
        opt(CORRECTIONS, "توقع الكلمة التالية تلقائياً", "Predict the next word automatically");
        opt(CORRECTIONS, "الكلمات فوق الحروف", "Words above the letters");
        opt(CORRECTIONS, "اقتراح رمز التحقق (OTP)", "Verification code (OTP) suggestions", PLUS);
        opt(CORRECTIONS, "تصحيح تلقائي صامت عند المسافة", "Silent auto-correct on space");
        opt(CORRECTIONS, "تصحيح أقوى", "Stronger correction");
        opt(CORRECTIONS, "المدقق الإملائي من bkey", "bkey spell checker");
        opt(CORRECTIONS, "زر الكتابة بالصوت (المايك)", "Voice typing button (mic)");
        opt(CORRECTIONS, "الكلمات المتعلمة", "Learned words");
        opt(OTP, "اقتراح رمز التحقق",
                "Verification code suggestions", PLUS);

        opt(GESTURES, "أنميشن طيران الكلمة", "Flying-word animation");
        opt(GESTURES, "أنميشن ارتداد الزر عند الضغط", "Key bounce animation on press");
        opt(GESTURES, "بوب أب معاينة الحرف عند اللمس", "Popup on key press");
        opt(GESTURES, "حجم البوب أب", "Popup size");
        opt(GESTURES, "السحب الأفقي لمسح كلمة كاملة", "Horizontal swipe to delete a whole word");
        opt(GESTURES, "تسريع السحب للمسح", "Faster swipe-delete");
        opt(GESTURES, "اتجاه السحب للمسح", "Swipe-to-delete direction");
        opt(GESTURES, "السحب الأفقي للتحديد", "Horizontal swipe to select");
        opt(GESTURES, "ماذا تحدد السحبة", "What the swipe selects");
        opt(GESTURES, "السحب للأسفل للنسخ واللصق", "Swipe down to copy/paste");
        opt(GESTURES, "السحب للأسفل لقائمة الرموز", "Swipe down for the symbols layout");
        opt(GESTURES, "اسحب المسافة مع الضغط لتحريك المؤشر", "Hold and drag space to move the cursor");

        opt(SOUND, "تفعيل الصوت", "Enable sound");
        opt(SOUND, "قوة ومستوى الصوت: ", "Sound volume: ");
        opt(SOUND, "مستوى صوت السحب والمسح: ", "Swipe/delete sound level: ");
        opt(SOUND, "تفعيل الاهتزاز عند اللمس", "Enable vibration on touch");
        opt(SOUND, "قوة الاهتزاز: ", "Vibration strength: ");
        opt(SOUND, "نغمة الكتابة", "Typing tone");
        opt(SOUND, "نغمة السحب والمسح", "Swipe/delete tone");

        opt(EMOJI, "حجم الإيموجي في القائمة", "Emoji size in the list");
        opt(EMOJI, "مسح قسم «مستخدم حديثاً»", "Clear \"Recently used\" section");
        opt(EMOJI, "إظهار تبويب GIF في نافذة الإيموجي", "Show the GIF tab in the emoji panel", WITH_GIF);
        opt(EMOJI, "إظهار تبويب الملصقات في نافذة الإيموجي", "Show the stickers tab in the emoji panel");

        opt(CLIPBOARD, "حفظ آخر لقطة شاشة في الحافظة", "Save last screenshot to clipboard", PLUS);
        opt(CLIPBOARD, "إظهار آخر نص منسوخ في الاقتراحات", "Show last copied text in suggestions");
        opt(CLIPBOARD, "زر الاتصال للأرقام المنسوخة", "Call button for copied numbers");
        opt(CLIPBOARD, "زر البريد للإيميلات المنسوخة", "Mail button for copied emails");

        opt(SHORTCUTS, "توسيع الاختصار تلقائياً فور ضغط المسافة", "Auto-expand shortcut on space");

        opt(ABOUT, "تحديث التطبيق", "Update the app", PLUS);
        opt(ABOUT, "تضمين النسخ التجريبية", "Include pre-releases", PLUS);
        opt(ABOUT, "الكود المصدري", "Source code");
        opt(ABOUT, "سياسة الخصوصية", "Privacy policy", NOT_PLAY);
        opt(ABOUT, "قيّم التطبيق", "Rate the app", PLAY);
        opt(ABOUT, "النسخ الاحتياطي والاستعادة", "Backup & restore");
        opt(ABOUT, "سجل الأخطاء", "Error log");
        opt(BACKUP, "حفظ نسخة احتياطية", "Back up now");
        opt(BACKUP, "استعادة من ملف", "Restore from a file");
    }

    /** The page a result sits on, shown under its title. */
    static String screenTitle(int screen, Tr t) {
        switch (screen) {
            case LANGUAGE: return t.tr("اللغة", "Language");
            case THEME: return t.tr("المظهر", "Appearance");
            case SIZE: return t.tr("الحجم والمقاسات", "Size & height");
            case PREFERENCES: return t.tr("التفضيلات", "Preferences");
            case CORRECTIONS: return t.tr("التصحيح والاقتراحات", "Corrections & suggestions");
            case OTP: return t.tr("اقتراح رمز التحقق (OTP)", "Verification code (OTP) suggestions");
            case GESTURES: return t.tr("إيماءات السحب والأنميشن", "Swipe gestures & animation");
            case SOUND: return t.tr("الصوت والاهتزاز", "Sound & vibration");
            case EMOJI: return t.tr("الإيموجي والرموز", "Emojis & symbols");
            case CLIPBOARD: return t.tr("الحافظة الذكية", "Smart clipboard");
            case SHORTCUTS: return t.tr("اختصارات الكلمات", "Word shortcuts");
            case STATS: return t.tr("إحصائيات الكتابة", "Typing stats");
            case ABOUT: return t.tr("حول التطبيق والنسخ الاحتياطي", "About & backup");
            case BACKUP: return t.tr("النسخ الاحتياطي والاستعادة", "Backup & restore");
            case SUPPORT: return t.tr("ادعم bkey", "Support bkey");
            default: return "";
        }
    }

    /** The title as a result shows it: a slider label's trailing ": " dropped. */
    static String shownTitle(String raw) {
        int end = raw.length();
        while (end > 0 && (raw.charAt(end - 1) == ':' || Character.isWhitespace(raw.charAt(end - 1)))) end--;
        return raw.substring(0, end);
    }

    private static String norm(String s) {
        return PredictionEngine.stripLatinAccents(PredictionEngine.fold(s.trim()));
    }

    /**
     * Options whose title has every word of the query in it, best first: the title starts with
     * the query, then a word of it does, then anywhere; ties keep the settings' own order.
     */
    static List<Entry> search(String query, Tr t, boolean plus, boolean play) {
        List<Entry> out = new ArrayList<>();
        String q = norm(query == null ? "" : query);
        if (q.isEmpty()) return out;
        String[] words = q.split("\\s+");
        final List<int[]> ranked = new ArrayList<>();
        for (int i = 0; i < ENTRIES.size(); i++) {
            Entry e = ENTRIES.get(i);
            if (e.build == PLUS && !plus) continue;
            if (e.build == PLAY && !play) continue;
            if (e.build == NOT_PLAY && play) continue;
            if (e.build == WITH_GIF && !plus && !play) continue;
            String title = norm(shownTitle(t.tr(e.ar, e.en)));
            boolean all = true;
            for (String w : words) {
                if (!title.contains(w)) { all = false; break; }
            }
            if (!all) continue;
            int score;
            if (title.startsWith(q)) score = 3;
            else if (title.startsWith(words[0]) || title.contains(" " + words[0])) score = 2;
            else score = 1;
            ranked.add(new int[]{score, i});
        }
        Collections.sort(ranked, (a, b) -> a[0] != b[0] ? b[0] - a[0] : a[1] - b[1]);
        for (int[] r : ranked) out.add(ENTRIES.get(r[1]));
        return out;
    }
}
