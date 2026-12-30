package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Hinglish text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class HinglishUi {
    private HinglishUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Screenshot copy ho gaya — yahan paste karein");
        TEXT.put("Delete", "Delete karein");
        TEXT.put("Screenshot", "Screenshot");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Incognito mode chalu hai\nClipboard chhupa hai aur kuch naya save nahi ho raha");
        TEXT.put("Nothing copied yet", "Abhi tak kuch copy nahi hua");
        TEXT.put("Unpin", "Unpin karein");
        TEXT.put("Pin", "Pin karein");
        TEXT.put("Expand", "Poora dekhein");
        TEXT.put("Collapse", "Chhota karein");
        TEXT.put("Search KLIPY...", "KLIPY mein khojein...");
        TEXT.put("Search emoji...", "Emoji khojein...");
        TEXT.put("No emoji found", "Koi emoji nahi mila");
        TEXT.put("Undo", "Wapas laayein");
        TEXT.put("No recent emojis yet", "Abhi koi haal ka emoji nahi");
        TEXT.put("No recent GIFs yet", "Abhi koi haal ka GIF nahi");
        TEXT.put("No recent kaomoji yet", "Abhi koi haal ka kaomoji nahi");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Delete karne ke liye emoji ko dabaye rakhein");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Delete karne ke liye GIF ko dabaye rakhein");
        TEXT.put("Loading...", "Load ho raha hai...");
        TEXT.put("Couldn't load: ", "Load nahi hua: ");
        TEXT.put("No results", "Kuch nahi mila");
        TEXT.put("Recently used", "Haal hi mein use kiye");
        TEXT.put("Search results", "Khoj ke nateeje");
        TEXT.put("Trending now", "Abhi trending");
        TEXT.put("This app doesn't allow sending GIFs here", "Yeh app yahan GIF bhejne nahi deta");
        TEXT.put("This app doesn't allow sending screenshots here", "Yeh app yahan screenshot bhejne nahi deta");
        TEXT.put("Couldn't load GIF", "GIF load nahi hua");
        TEXT.put("Couldn't load the sticker", "Sticker load nahi hua");
        TEXT.put("Microphone permission is needed", "Microphone ki permission chahiye");
        TEXT.put("No internet connection for voice typing", "Voice typing ke liye internet nahi hai");
        TEXT.put("Listening… tap to pause", "Sun raha hai… rokne ke liye tap karein");
        TEXT.put("Paused. Tap to continue", "Ruka hua hai. Jaari rakhne ke liye tap karein");
        TEXT.put("Voice typing failed", "Voice typing nahi ho payi");
        TEXT.put("Voice typing isn't available on this device", "Is phone par voice typing nahi hai");
        TEXT.put("GIF copied — paste it here", "GIF copy ho gaya — yahan paste karein");
        TEXT.put("Text editing", "Text editing");
        TEXT.put("Settings", "Settings");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Clipboard");
        TEXT.put("Classic", "Classic");
        TEXT.put("Smiling", "Muskaan");
        TEXT.put("Love", "Pyaar");
        TEXT.put("Hugging", "Gale lagna");
        TEXT.put("Flexing", "Taqat");
        TEXT.put("Animals", "Jaanwar");
        TEXT.put("Sad", "Udaas");
        TEXT.put("Angry", "Gussa");
        TEXT.put("Surprised", "Hairaan");
        TEXT.put("Shrug", "Pata nahi");
        TEXT.put("One-handed", "Ek haath se");
        TEXT.put("Resize", "Size badlein");
        TEXT.put("Themes", "Themes");
        TEXT.put("Languages", "Bhashayein");
        TEXT.put("Preferences", "Preferences");
        TEXT.put("Shortcuts", "Shortcuts");
        TEXT.put("Incognito mode", "Incognito mode");
        TEXT.put("Share", "Share karein");
        TEXT.put("Stickers", "Stickers");
        TEXT.put("My stickers", "Mere stickers");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Delete karne ke liye apne sticker ko dabaye rakhein");
        TEXT.put("New sticker", "Naya sticker");
        TEXT.put("Type your sticker's words...", "Sticker ke shabd likhein...");
        TEXT.put("Tap to change color", "Rang badalne ke liye tap karein");
        TEXT.put("My sticker", "Mera sticker");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Delete karne ke liye sticker ko dabaye rakhein");
        TEXT.put("All stickers", "Saare stickers");
        TEXT.put("This app doesn't allow sending stickers here", "Yeh app yahan sticker bhejne nahi deta");
        TEXT.put("Tap + or − to pick the bar's tools", "Bar ke tools chunne ke liye + ya − dabayein");
        TEXT.put("The bar is full; remove a tool first", "Bar bhar gaya hai; pehle ek tool hatayein");
        TEXT.put("Select", "Chunein");
        TEXT.put("Select all", "Sab chunein");
        TEXT.put("Copy", "Copy karein");
        TEXT.put("Paste", "Paste karein");
    }

    /** Hinglish for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String hinglish = TEXT.get(english);
        return hinglish != null ? hinglish : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Haal hi mein use kiye",
        "Chehre aur emotions",
        "Log aur sharir",
        "Prakriti aur events",
        "Jaanwar",
        "Khana peena",
        "Travel aur jagah",
        "Symbols aur jhande"
    };
}
