package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Urdu text for the keyboard's own drawers (clipboard, emoji, GIF), keyed by the English
 * string the drawer code already carries. Anything missing falls back to the English text.
 */
final class UrduUi {
    private UrduUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "اسکرین شاٹ کاپی ہو گیا — یہاں پیسٹ کریں");
        TEXT.put("Delete", "حذف کریں");
        TEXT.put("Screenshot", "اسکرین شاٹ");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved",
                "انکوگنیٹو موڈ آن ہے\nکلپ بورڈ چھپا ہوا ہے اور کچھ نیا محفوظ نہیں ہو رہا");
        TEXT.put("Nothing copied yet", "ابھی تک کچھ کاپی نہیں ہوا");
        TEXT.put("Unpin", "ان پن کریں");
        TEXT.put("Pin", "پن کریں");
        TEXT.put("Expand", "پھیلائیں");
        TEXT.put("Collapse", "چھوٹا کریں");
        TEXT.put("Search KLIPY...", "KLIPY میں تلاش کریں...");
        TEXT.put("Search emoji...", "ایموجی تلاش کریں...");
        TEXT.put("No emoji found", "کوئی ایموجی نہیں ملا");
        TEXT.put("Undo", "واپس لائیں");
        TEXT.put("No recent emojis yet", "ابھی تک کوئی حالیہ ایموجی نہیں");
        TEXT.put("No recent GIFs yet", "ابھی تک کوئی حالیہ GIF نہیں");
        TEXT.put("No recent kaomoji yet", "ابھی تک کوئی حالیہ کاؤموجی نہیں");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  کسی بھی ایموجی کو حذف کرنے کے لیے دیر تک دبائیں");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  کسی بھی GIF کو حذف کرنے کے لیے دیر تک دبائیں");
        TEXT.put("Loading...", "لوڈ ہو رہا ہے...");
        TEXT.put("Couldn't load: ", "لوڈ نہیں ہو سکا: ");
        TEXT.put("No results", "کوئی نتیجہ نہیں");
        TEXT.put("Recently used", "حال ہی میں استعمال شدہ");
        TEXT.put("Search results", "تلاش کے نتائج");
        TEXT.put("Trending now", "ابھی مقبول");
        TEXT.put("This app doesn't allow sending GIFs here", "یہ ایپ یہاں GIF بھیجنے کی اجازت نہیں دیتی");
        TEXT.put("This app doesn't allow sending screenshots here", "یہ ایپ یہاں اسکرین شاٹ بھیجنے کی اجازت نہیں دیتی");
        TEXT.put("Couldn't load GIF", "GIF لوڈ نہیں ہو سکا");
        TEXT.put("Couldn't load the sticker", "اسٹیکر لوڈ نہیں ہو سکا");
        TEXT.put("Microphone permission is needed", "مائیکروفون کی اجازت درکار ہے");
        TEXT.put("No internet connection for voice typing", "وائس ٹائپنگ کے لیے انٹرنیٹ کنکشن نہیں ہے");
        TEXT.put("Listening… tap to pause", "سن رہا ہے… روکنے کے لیے تھپتھپائیں");
        TEXT.put("Paused. Tap to continue", "رکا ہوا ہے۔ جاری رکھنے کے لیے تھپتھپائیں");
        TEXT.put("Voice typing failed", "وائس ٹائپنگ نہیں ہو سکی");
        TEXT.put("Voice typing isn't available on this device", "اس ڈیوائس پر وائس ٹائپنگ دستیاب نہیں ہے");
        TEXT.put("GIF copied — paste it here", "GIF کاپی ہو گیا — یہاں پیسٹ کریں");
        TEXT.put("Text editing", "متن میں ترمیم");
        TEXT.put("Shortcuts", "شارٹ کٹس");
        TEXT.put("Incognito mode", "پوشیدہ موڈ");
        TEXT.put("Share", "شیئر کریں");
        TEXT.put("Stickers", "اسٹیکرز");
        TEXT.put("My stickers", "میرے اسٹیکرز");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  حذف کرنے کے لیے اپنے اسٹیکر کو دیر تک دبائیں");
        TEXT.put("New sticker", "نیا اسٹیکر");
        TEXT.put("Type your sticker's words...", "اسٹیکر کے الفاظ لکھیں...");
        TEXT.put("Tap to change color", "رنگ بدلنے کے لیے ٹیپ کریں");
        TEXT.put("My sticker", "میرا اسٹیکر");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  کسی بھی اسٹیکر کو حذف کرنے کے لیے دیر تک دبائیں");
        TEXT.put("All stickers", "تمام اسٹیکرز");
        TEXT.put("This app doesn't allow sending stickers here", "یہ ایپ یہاں اسٹیکر بھیجنے کی اجازت نہیں دیتی");
        TEXT.put("Preferences", "ترجیحات");
        TEXT.put("Settings", "ترتیبات");
        TEXT.put("Emoji", "ایموجی");
        TEXT.put("Clipboard", "کلپ بورڈ");
        TEXT.put("Classic", "کلاسک");
        TEXT.put("Smiling", "مسکراہٹ");
        TEXT.put("Love", "محبت");
        TEXT.put("Hugging", "گلے ملنا");
        TEXT.put("Flexing", "طاقت");
        TEXT.put("Animals", "جانور");
        TEXT.put("Sad", "اداس");
        TEXT.put("Angry", "غصہ");
        TEXT.put("Surprised", "حیران");
        TEXT.put("Shrug", "کندھے اچکانا");
        TEXT.put("One-handed", "ایک ہاتھ");
        TEXT.put("Resize", "سائز بدلیں");
        TEXT.put("Themes", "تھیمز");
        TEXT.put("Languages", "زبانیں");
        TEXT.put("Tap + or − to pick the bar's tools", "بار کے ٹول چننے کے لیے + یا − دبائیں");
        TEXT.put("The bar is full; remove a tool first", "بار بھرا ہوا ہے؛ پہلے ایک ٹول ہٹائیں");
        TEXT.put("Select", "منتخب کریں");
        TEXT.put("Select all", "سب منتخب کریں");
        TEXT.put("Copy", "کاپی کریں");
        TEXT.put("Paste", "پیسٹ کریں");
    }

    /** Urdu for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String ur = TEXT.get(english);
        return ur != null ? ur : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "حال ہی میں استعمال شدہ",
        "چہرے اور جذبات",
        "لوگ اور جسم",
        "فطرت اور تقریبات",
        "جانور",
        "کھانا اور مشروبات",
        "سفر اور مقامات",
        "علامات اور جھنڈے"
    };
}
