package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain Persian misspellings (never right on their own), each with its standard spelling: mostly
 * a letter swapped for another one that sounds the same (ز ذ ض ظ, س ص ث, ت ط, ه ح, غ ق, the silent
 * و of خوا). Every pair was checked twice. First automatically: the misspelling is rejected by the
 * Lilak Persian Hunspell dictionary, is not a word in any of the keyboard's dictionaries (Arabic and
 * Urdu included) and is rare in Persian text (wordfreq); the correction is accepted by Lilak and is
 * in dict_fa.txt. Then by reading each pair again: anything that could be a real Arabic or Persian
 * word, a name, or a spelling people write on purpose (colloquial forms, accepted variants such as
 * اطاق or سوال) was left out.
 */
final class FarsiTypos {
    private FarsiTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "خاهش", "خواهش", "خاهر", "خواهر", "اطفاق", "اتفاق", "ضمینه", "زمینه",
            "ظمینه", "زمینه", "ذحمت", "زحمت", "ضحمت", "زحمت", "ظحمت", "زحمت",
            "مضخرف", "مزخرف", "صلام", "سلام", "ضهر", "ظهر", "غاشق", "قاشق",
            "مسعول", "مسئول", "مسعله", "مسئله", "تسادف", "تصادف", "سندلی", "صندلی",
            "صهبت", "صحبت", "زهن", "ذهن", "مسلا", "مثلا", "حوسله", "حوصله",
            "هوصله", "حوصله", "تعتیل", "تعطیل", "تولانی", "طولانی", "اتلاعات", "اطلاعات",
            "تبیعی", "طبیعی", "علاغه", "علاقه", "الاقه", "علاقه", "قلط", "غلط",
            "غبول", "قبول", "تغریبا", "تقریبا", "خاستگاری", "خواستگاری", "فحمیدم", "فهمیدم",
            "محربان", "مهربان", "ذیبا", "زیبا", "باهال", "باحال", "زعیف", "ضعیف",
            "قزاوت", "قضاوت", "ارذش", "ارزش", "انتزار", "انتظار", "لزت", "لذت",
            "اتماد", "اعتماد", "گزشته", "گذشته", "گزاشتن", "گذاشتن", "گزاشتم", "گذاشتم",
            "پزیرفتن", "پذیرفتن", "خابیدم", "خوابیدم", "امزا", "امضا", "عزرخواهی", "عذرخواهی",
            "عذرخاهی", "عذرخواهی", "خشحال", "خوشحال", "اسطلاح", "اصطلاح", "استراهت", "استراحت",
            "دغیقا", "دقیقا", "ساات", "ساعت"
        };
        for (int i = 0; i + 1 < p.length; i += 2) MAP.put(p[i], p[i + 1]);
    }

    /** The standard spelling for a certain misspelling, or null. */
    static String get(String word) {
        return MAP.get(word);
    }

    static Map<String, String> all() {
        return MAP;
    }
}
