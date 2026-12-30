package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Filipino text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class FilipinoUi {
    private FilipinoUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Nakopya ang screenshot — i-paste dito");
        TEXT.put("Delete", "Burahin");
        TEXT.put("Screenshot", "Screenshot");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Naka-on ang incognito mode\nNakatago ang clipboard at walang bagong nase-save");
        TEXT.put("Nothing copied yet", "Wala pang nakopya");
        TEXT.put("Unpin", "I-unpin");
        TEXT.put("Pin", "I-pin");
        TEXT.put("Expand", "Palakihin");
        TEXT.put("Collapse", "Paliitin");
        TEXT.put("Search KLIPY...", "Maghanap sa KLIPY...");
        TEXT.put("Search emoji...", "Maghanap ng emoji...");
        TEXT.put("No emoji found", "Walang nahanap na emoji");
        TEXT.put("Undo", "I-undo");
        TEXT.put("No recent emojis yet", "Wala pang kamakailang emoji");
        TEXT.put("No recent GIFs yet", "Wala pang kamakailang GIF");
        TEXT.put("No recent kaomoji yet", "Wala pang kamakailang kaomoji");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Pindutin nang matagal ang emoji para burahin");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Pindutin nang matagal ang GIF para burahin");
        TEXT.put("Loading...", "Naglo-load...");
        TEXT.put("Couldn't load: ", "Hindi ma-load: ");
        TEXT.put("No results", "Walang resulta");
        TEXT.put("Recently used", "Kamakailang ginamit");
        TEXT.put("Search results", "Mga resulta ng paghahanap");
        TEXT.put("Trending now", "Trending ngayon");
        TEXT.put("This app doesn't allow sending GIFs here", "Hindi pinapayagan ng app na ito ang pagpapadala ng GIF dito");
        TEXT.put("This app doesn't allow sending screenshots here", "Hindi pinapayagan ng app na ito ang pagpapadala ng screenshot dito");
        TEXT.put("Couldn't load GIF", "Hindi ma-load ang GIF");
        TEXT.put("Couldn't load the sticker", "Hindi ma-load ang sticker");
        TEXT.put("Microphone permission is needed", "Kailangan ang pahintulot sa mikropono");
        TEXT.put("No internet connection for voice typing", "Walang koneksyon sa internet para sa voice typing");
        TEXT.put("Listening… tap to pause", "Nakikinig… i-tap para i-pause");
        TEXT.put("Paused. Tap to continue", "Naka-pause. I-tap para magpatuloy");
        TEXT.put("Voice typing failed", "Hindi gumana ang voice typing");
        TEXT.put("Voice typing isn't available on this device", "Hindi available ang voice typing sa device na ito");
        TEXT.put("GIF copied — paste it here", "Nakopya ang GIF — i-paste dito");
        TEXT.put("Text editing", "Pag-edit ng teksto");
        TEXT.put("Shortcuts", "Mga shortcut");
        TEXT.put("Incognito mode", "Incognito mode");
        TEXT.put("Share", "Ibahagi");
        TEXT.put("Stickers", "Mga sticker");
        TEXT.put("My stickers", "Mga sticker ko");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Pindutin nang matagal ang sticker mo para burahin");
        TEXT.put("New sticker", "Bagong sticker");
        TEXT.put("Type your sticker's words...", "I-type ang mga salita ng sticker...");
        TEXT.put("Tap to change color", "I-tap para palitan ang kulay");
        TEXT.put("My sticker", "Sticker ko");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Pindutin nang matagal ang sticker para burahin");
        TEXT.put("All stickers", "Lahat ng sticker");
        TEXT.put("This app doesn't allow sending stickers here", "Hindi pinapayagan ng app na ito ang pagpapadala ng sticker dito");
        TEXT.put("Preferences", "Mga kagustuhan");
        TEXT.put("Settings", "Mga Setting");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Clipboard");
        TEXT.put("Classic", "Klasiko");
        TEXT.put("Smiling", "Nakangiti");
        TEXT.put("Love", "Pag-ibig");
        TEXT.put("Hugging", "Yakap");
        TEXT.put("Flexing", "Lakas");
        TEXT.put("Animals", "Hayop");
        TEXT.put("Sad", "Malungkot");
        TEXT.put("Angry", "Galit");
        TEXT.put("Surprised", "Gulat");
        TEXT.put("Shrug", "Ewan");
        TEXT.put("One-handed", "Isang kamay");
        TEXT.put("Resize", "Baguhin ang laki");
        TEXT.put("Themes", "Mga tema");
        TEXT.put("Languages", "Mga wika");
        TEXT.put("Tap + or − to pick the bar's tools", "I-tap ang + o − para piliin ang mga tool ng bar");
        TEXT.put("The bar is full; remove a tool first", "Puno na ang bar; mag-alis muna ng tool");
        TEXT.put("Select", "Piliin");
        TEXT.put("Select all", "Piliin lahat");
        TEXT.put("Copy", "Kopyahin");
        TEXT.put("Paste", "I-paste");
    }

    /** Filipino for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String fil = TEXT.get(english);
        return fil != null ? fil : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Kamakailang ginamit",
        "Mga smiley at damdamin",
        "Mga tao at katawan",
        "Kalikasan at okasyon",
        "Mga hayop",
        "Pagkain at inumin",
        "Paglalakbay at mga lugar",
        "Mga simbolo at watawat"
    };
}
