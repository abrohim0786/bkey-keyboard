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
        TEXT.put("Powered by KLIPY", "Pinapagana ng KLIPY");
        TEXT.put("Search KLIPY...", "Maghanap sa KLIPY...");
        TEXT.put("Undo", "I-undo");
        TEXT.put("No recent emojis yet", "Wala pang kamakailang emoji");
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
        TEXT.put("Microphone permission is needed", "Kailangan ang pahintulot sa mikropono");
        TEXT.put("No internet connection for voice typing", "Walang koneksyon sa internet para sa voice typing");
        TEXT.put("Voice typing failed", "Hindi gumana ang voice typing");
        TEXT.put("Voice typing isn't available on this device", "Hindi available ang voice typing sa device na ito");
        TEXT.put("GIF copied — paste it here", "Nakopya ang GIF — i-paste dito");
        TEXT.put("Text editing", "Pag-edit ng teksto");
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
        "Kalikasan, okasyon at Islam",
        "Mga hayop",
        "Pagkain at inumin",
        "Paglalakbay at mga lugar",
        "Mga simbolo at watawat"
    };
}
