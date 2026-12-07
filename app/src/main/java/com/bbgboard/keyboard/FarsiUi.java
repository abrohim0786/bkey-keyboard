package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Persian text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class FarsiUi {
    private FarsiUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "اسکرین‌شات کپی شد — اینجا جای‌گذاری کنید");
        TEXT.put("Delete", "حذف");
        TEXT.put("Screenshot", "اسکرین‌شات");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved",
                "حالت ناشناس روشن است\nکلیپ‌بورد پنهان است و چیز جدیدی ذخیره نمی‌شود");
        TEXT.put("Nothing copied yet", "هنوز چیزی کپی نشده است");
        TEXT.put("Unpin", "برداشتن سنجاق");
        TEXT.put("Pin", "سنجاق کردن");
        TEXT.put("Expand", "باز کردن");
        TEXT.put("Collapse", "بستن");
        TEXT.put("Powered by KLIPY", "ارائه‌شده توسط KLIPY");
        TEXT.put("Search KLIPY...", "جست‌وجو در KLIPY...");
        TEXT.put("Undo", "واگرد");
        TEXT.put("No recent emojis yet", "هنوز ایموجی اخیری وجود ندارد");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  برای حذف هر ایموجی، آن را لمس کنید و نگه دارید");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  برای حذف هر GIF، آن را لمس کنید و نگه دارید");
        TEXT.put("Loading...", "در حال بارگذاری...");
        TEXT.put("Couldn't load: ", "بارگذاری نشد: ");
        TEXT.put("No results", "نتیجه‌ای پیدا نشد");
        TEXT.put("Recently used", "اخیراً استفاده‌شده");
        TEXT.put("Search results", "نتایج جست‌وجو");
        TEXT.put("Trending now", "پرطرفدارها");
        TEXT.put("This app doesn't allow sending GIFs here", "این برنامه اجازهٔ ارسال GIF را در اینجا نمی‌دهد");
        TEXT.put("This app doesn't allow sending screenshots here", "این برنامه اجازهٔ ارسال اسکرین‌شات را در اینجا نمی‌دهد");
        TEXT.put("Couldn't load GIF", "GIF بارگذاری نشد");
        TEXT.put("Microphone permission is needed", "اجازهٔ دسترسی به میکروفون لازم است");
        TEXT.put("No internet connection for voice typing", "برای تایپ صوتی اتصال اینترنت وجود ندارد");
        TEXT.put("Voice typing failed", "تایپ صوتی انجام نشد");
        TEXT.put("Voice typing isn't available on this device", "تایپ صوتی در این دستگاه در دسترس نیست");
        TEXT.put("GIF copied — paste it here", "GIF کپی شد — اینجا جای‌گذاری کنید");
        TEXT.put("Text editing", "ویرایش متن");
        TEXT.put("Select", "انتخاب");
        TEXT.put("Select all", "انتخاب همه");
        TEXT.put("Copy", "کپی");
        TEXT.put("Paste", "جای‌گذاری");
    }

    /** Persian for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String fa = TEXT.get(english);
        return fa != null ? fa : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "اخیراً استفاده‌شده",
        "شکلک‌ها و احساسات",
        "افراد و بدن",
        "طبیعت، مناسبت‌ها و اسلام",
        "حیوانات",
        "غذا و نوشیدنی",
        "سفر و مکان‌ها",
        "نمادها و پرچم‌ها"
    };
}
