package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Swahili text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class SwahiliUi {
    private SwahiliUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Picha ya skrini imenakiliwa — ibandike hapa");
        TEXT.put("Delete", "Futa");
        TEXT.put("Screenshot", "Picha ya skrini");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Hali fiche imewashwa\nUbao wa kunakili umefichwa na hakuna kipya kinachohifadhiwa");
        TEXT.put("Nothing copied yet", "Bado hakuna kilichonakiliwa");
        TEXT.put("Unpin", "Ondoa juu");
        TEXT.put("Pin", "Weka juu");
        TEXT.put("Expand", "Onyesha zaidi");
        TEXT.put("Collapse", "Onyesha kidogo");
        TEXT.put("Search KLIPY...", "Tafuta KLIPY...");
        TEXT.put("Search emoji...", "Tafuta emoji...");
        TEXT.put("No emoji found", "Hakuna emoji iliyopatikana");
        TEXT.put("Undo", "Tendua");
        TEXT.put("No recent emojis yet", "Bado hakuna emoji za hivi karibuni");
        TEXT.put("No recent GIFs yet", "Bado hakuna GIF za hivi karibuni");
        TEXT.put("No recent kaomoji yet", "Bado hakuna kaomoji za hivi karibuni");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Bonyeza emoji kwa muda kuifuta");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Bonyeza GIF kwa muda kuifuta");
        TEXT.put("Loading...", "Inapakia...");
        TEXT.put("Couldn't load: ", "Imeshindwa kupakia: ");
        TEXT.put("No results", "Hakuna matokeo");
        TEXT.put("Recently used", "Zilizotumika hivi karibuni");
        TEXT.put("Search results", "Matokeo ya utafutaji");
        TEXT.put("Trending now", "Zinazovuma sasa");
        TEXT.put("This app doesn't allow sending GIFs here", "Programu hii hairuhusu kutuma GIF hapa");
        TEXT.put("This app doesn't allow sending screenshots here", "Programu hii hairuhusu kutuma picha za skrini hapa");
        TEXT.put("Couldn't load GIF", "Imeshindwa kupakia GIF");
        TEXT.put("Couldn't load the sticker", "Imeshindwa kupakia kibandiko");
        TEXT.put("Microphone permission is needed", "Ruhusa ya maikrofoni inahitajika");
        TEXT.put("No internet connection for voice typing", "Hakuna intaneti kwa kuandika kwa sauti");
        TEXT.put("Listening… tap to pause", "Ninasikiliza… gusa kusitisha");
        TEXT.put("Paused. Tap to continue", "Imesitishwa. Gusa kuendelea");
        TEXT.put("Voice typing failed", "Kuandika kwa sauti kumeshindikana");
        TEXT.put("Voice typing isn't available on this device", "Kuandika kwa sauti hakupatikani kwenye kifaa hiki");
        TEXT.put("GIF copied — paste it here", "GIF imenakiliwa — ibandike hapa");
        TEXT.put("Text editing", "Kuhariri maandishi");
        TEXT.put("Settings", "Mipangilio");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Ubao wa kunakili");
        TEXT.put("Classic", "Za kawaida");
        TEXT.put("Smiling", "Tabasamu");
        TEXT.put("Love", "Upendo");
        TEXT.put("Hugging", "Kukumbatia");
        TEXT.put("Flexing", "Nguvu");
        TEXT.put("Animals", "Wanyama");
        TEXT.put("Sad", "Huzuni");
        TEXT.put("Angry", "Hasira");
        TEXT.put("Surprised", "Mshangao");
        TEXT.put("Shrug", "Kuinua mabega");
        TEXT.put("One-handed", "Mkono mmoja");
        TEXT.put("Resize", "Badilisha ukubwa");
        TEXT.put("Themes", "Mandhari");
        TEXT.put("Languages", "Lugha");
        TEXT.put("Preferences", "Mapendeleo");
        TEXT.put("Shortcuts", "Njia za mkato");
        TEXT.put("Incognito mode", "Hali fiche");
        TEXT.put("Share", "Shiriki");
        TEXT.put("Stickers", "Vibandiko");
        TEXT.put("My stickers", "Vibandiko vyangu");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Bonyeza kibandiko chako kwa muda kukifuta");
        TEXT.put("New sticker", "Kibandiko kipya");
        TEXT.put("Type your sticker's words...", "Andika maneno ya kibandiko...");
        TEXT.put("Tap to change color", "Gusa kubadilisha rangi");
        TEXT.put("My sticker", "Kibandiko changu");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Bonyeza kibandiko kwa muda kukifuta");
        TEXT.put("All stickers", "Vibandiko vyote");
        TEXT.put("This app doesn't allow sending stickers here", "Programu hii hairuhusu kutuma vibandiko hapa");
        TEXT.put("Tap + or − to pick the bar's tools", "Gusa + au − kuchagua zana za upau");
        TEXT.put("The bar is full; remove a tool first", "Upau umejaa; ondoa zana kwanza");
        TEXT.put("Select", "Chagua");
        TEXT.put("Select all", "Chagua zote");
        TEXT.put("Copy", "Nakili");
        TEXT.put("Paste", "Bandika");
    }

    /** Swahili for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String sw = TEXT.get(english);
        return sw != null ? sw : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Zilizotumika hivi karibuni",
        "Nyuso na hisia",
        "Watu na mwili",
        "Asili na matukio",
        "Wanyama",
        "Chakula na vinywaji",
        "Safari na maeneo",
        "Alama na bendera"
    };
}
