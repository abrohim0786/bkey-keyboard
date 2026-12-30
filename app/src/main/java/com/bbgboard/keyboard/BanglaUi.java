package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Bangla text for the keyboard's own drawers (clipboard, emoji, GIF), keyed by the English
 * string the drawer code already carries. Anything missing falls back to the English text, so
 * a new drawer string is never blank in Bangla, just untranslated until it is added here.
 */
final class BanglaUi {
    private BanglaUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "স্ক্রিনশট কপি হয়েছে — এখানে পেস্ট করুন");
        TEXT.put("Delete", "মুছুন");
        TEXT.put("Screenshot", "স্ক্রিনশট");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved",
                "ইনকগনিটো মোড চালু আছে\nক্লিপবোর্ড লুকানো আছে এবং নতুন কিছু সংরক্ষণ করা হচ্ছে না");
        TEXT.put("Nothing copied yet", "এখনও কিছু কপি করা হয়নি");
        TEXT.put("Unpin", "আনপিন করুন");
        TEXT.put("Pin", "পিন করুন");
        TEXT.put("Expand", "প্রসারিত করুন");
        TEXT.put("Collapse", "সংকুচিত করুন");
        TEXT.put("Search KLIPY...", "KLIPY-তে খুঁজুন...");
        TEXT.put("Search emoji...", "ইমোজি খুঁজুন...");
        TEXT.put("No emoji found", "কোনো ইমোজি পাওয়া যায়নি");
        TEXT.put("Undo", "পূর্বাবস্থায় ফিরুন");
        TEXT.put("No recent emojis yet", "এখনও কোনো সাম্প্রতিক ইমোজি নেই");
        TEXT.put("No recent GIFs yet", "এখনও কোনো সাম্প্রতিক GIF নেই");
        TEXT.put("No recent kaomoji yet", "এখনও কোনো সাম্প্রতিক কাওমোজি নেই");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  যেকোনো ইমোজি মুছতে দীর্ঘক্ষণ চাপুন");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  যেকোনো GIF মুছতে দীর্ঘক্ষণ চাপুন");
        TEXT.put("Loading...", "লোড হচ্ছে...");
        TEXT.put("Couldn't load: ", "লোড করা যায়নি: ");
        TEXT.put("No results", "কোনো ফলাফল নেই");
        TEXT.put("Recently used", "সম্প্রতি ব্যবহৃত");
        TEXT.put("Search results", "অনুসন্ধানের ফলাফল");
        TEXT.put("Trending now", "এখন ট্রেন্ডিং");
        TEXT.put("This app doesn't allow sending GIFs here", "এই অ্যাপ এখানে GIF পাঠানোর অনুমতি দেয় না");
        TEXT.put("This app doesn't allow sending screenshots here", "এই অ্যাপ এখানে স্ক্রিনশট পাঠানোর অনুমতি দেয় না");
        TEXT.put("Couldn't load GIF", "GIF লোড করা যায়নি");
        TEXT.put("Couldn't load the sticker", "স্টিকার লোড করা যায়নি");
        TEXT.put("Microphone permission is needed", "মাইক্রোফোনের অনুমতি প্রয়োজন");
        TEXT.put("No internet connection for voice typing", "ভয়েস টাইপিংয়ের জন্য ইন্টারনেট সংযোগ নেই");
        TEXT.put("Listening… tap to pause", "শুনছি… থামাতে ট্যাপ করুন");
        TEXT.put("Paused. Tap to continue", "থামানো আছে। চালিয়ে যেতে ট্যাপ করুন");
        TEXT.put("Voice typing failed", "ভয়েস টাইপিং ব্যর্থ হয়েছে");
        TEXT.put("Voice typing isn't available on this device", "এই ডিভাইসে ভয়েস টাইপিং উপলব্ধ নয়");
        TEXT.put("GIF copied — paste it here", "GIF কপি হয়েছে — এখানে পেস্ট করুন");
        TEXT.put("Text editing", "টেক্সট সম্পাদনা");
        TEXT.put("Shortcuts", "শর্টকাট");
        TEXT.put("Incognito mode", "ছদ্মবেশী মোড");
        TEXT.put("Share", "শেয়ার");
        TEXT.put("Stickers", "স্টিকার");
        TEXT.put("My stickers", "আমার স্টিকার");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  মুছতে আপনার স্টিকারে দীর্ঘক্ষণ চাপুন");
        TEXT.put("New sticker", "নতুন স্টিকার");
        TEXT.put("Type your sticker's words...", "স্টিকারের কথা লিখুন...");
        TEXT.put("Tap to change color", "রং বদলাতে ট্যাপ করুন");
        TEXT.put("My sticker", "আমার স্টিকার");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  যেকোনো স্টিকার মুছতে দীর্ঘক্ষণ চাপুন");
        TEXT.put("All stickers", "সব স্টিকার");
        TEXT.put("This app doesn't allow sending stickers here", "এই অ্যাপে এখানে স্টিকার পাঠানো যায় না");
        TEXT.put("Preferences", "পছন্দসমূহ");
        TEXT.put("Settings", "সেটিংস");
        TEXT.put("Emoji", "ইমোজি");
        TEXT.put("Clipboard", "ক্লিপবোর্ড");
        TEXT.put("Classic", "ক্লাসিক");
        TEXT.put("Smiling", "হাসি");
        TEXT.put("Love", "ভালোবাসা");
        TEXT.put("Hugging", "জড়িয়ে ধরা");
        TEXT.put("Flexing", "শক্তি");
        TEXT.put("Animals", "প্রাণী");
        TEXT.put("Sad", "দুঃখ");
        TEXT.put("Angry", "রাগ");
        TEXT.put("Surprised", "অবাক");
        TEXT.put("Shrug", "কাঁধ ঝাঁকানো");
        TEXT.put("One-handed", "এক হাতে");
        TEXT.put("Resize", "আকার বদলান");
        TEXT.put("Themes", "থিম");
        TEXT.put("Languages", "ভাষা");
        TEXT.put("Tap + or − to pick the bar's tools", "বারের টুল বাছতে + বা − চাপুন");
        TEXT.put("The bar is full; remove a tool first", "বার ভরা; আগে একটি টুল সরান");
        TEXT.put("Select", "নির্বাচন করুন");
        TEXT.put("Select all", "সব নির্বাচন করুন");
        TEXT.put("Copy", "কপি করুন");
        TEXT.put("Paste", "পেস্ট করুন");
    }

    /** Bangla for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String en) {
        return TEXT.containsKey(en) ? TEXT.get(en) : en;
    }

    static final String[] EMOJI_CATEGORIES = {
        "সম্প্রতি ব্যবহৃত",
        "মুখ ও অনুভূতি",
        "মানুষ ও শরীর",
        "প্রকৃতি ও অনুষ্ঠান",
        "প্রাণী",
        "খাবার ও পানীয়",
        "ভ্রমণ ও স্থান",
        "চিহ্ন ও পতাকা"
    };
}