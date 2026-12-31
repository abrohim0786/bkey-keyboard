package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Hungarian text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class HungarianUi {
    private HungarianUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Képernyőkép másolva — illeszd be ide");
        TEXT.put("Delete", "Törlés");
        TEXT.put("Screenshot", "Képernyőkép");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Az inkognitó mód be van kapcsolva\nA vágólap rejtve van, és semmi új nem kerül mentésre");
        TEXT.put("Nothing copied yet", "Még nincs másolt elem");
        TEXT.put("Unpin", "Rögzítés feloldása");
        TEXT.put("Pin", "Rögzítés");
        TEXT.put("Expand", "Több");
        TEXT.put("Collapse", "Kevesebb");
        TEXT.put("Search KLIPY...", "Keresés a KLIPY-n...");
        TEXT.put("Search emoji...", "Emoji keresése...");
        TEXT.put("No emoji found", "Nincs ilyen emoji");
        TEXT.put("Undo", "Visszavonás");
        TEXT.put("No recent emojis yet", "Még nincsenek legutóbbi emojik");
        TEXT.put("No recent GIFs yet", "Még nincsenek legutóbbi GIF-ek");
        TEXT.put("No recent kaomoji yet", "Még nincsenek legutóbbi kaomojik");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  A törléshez tartsd lenyomva az emojit");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  A törléshez tartsd lenyomva a GIF-et");
        TEXT.put("Loading...", "Betöltés...");
        TEXT.put("Couldn't load: ", "Nem sikerült betölteni: ");
        TEXT.put("No results", "Nincs találat");
        TEXT.put("Recently used", "Legutóbbiak");
        TEXT.put("Search results", "Találatok");
        TEXT.put("Trending now", "Most népszerű");
        TEXT.put("This app doesn't allow sending GIFs here", "Ez az alkalmazás itt nem engedi GIF küldését");
        TEXT.put("This app doesn't allow sending screenshots here", "Ez az alkalmazás itt nem engedi képernyőkép küldését");
        TEXT.put("Couldn't load GIF", "Nem sikerült betölteni a GIF-et");
        TEXT.put("Couldn't load the sticker", "Nem sikerült betölteni a matricát");
        TEXT.put("Microphone permission is needed", "Mikrofonengedély szükséges");
        TEXT.put("No internet connection for voice typing", "Nincs internetkapcsolat a hangbevitelhez");
        TEXT.put("Listening… tap to pause", "Figyelek… koppints a szüneteltetéshez");
        TEXT.put("Paused. Tap to continue", "Szünetel. Koppints a folytatáshoz");
        TEXT.put("Voice typing failed", "A hangbevitel nem sikerült");
        TEXT.put("Voice typing isn't available on this device", "A hangbevitel nem érhető el ezen az eszközön");
        TEXT.put("GIF copied — paste it here", "GIF másolva — illeszd be ide");
        TEXT.put("Text editing", "Szövegszerkesztés");
        TEXT.put("Shortcuts", "Parancsikonok");
        TEXT.put("Incognito mode", "Inkognitó mód");
        TEXT.put("Share", "Megosztás");
        TEXT.put("Stickers", "Matricák");
        TEXT.put("My stickers", "Saját matricák");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  A törléshez tartsd lenyomva a matricádat");
        TEXT.put("New sticker", "Új matrica");
        TEXT.put("Type your sticker's words...", "Írd be a matrica szövegét...");
        TEXT.put("Tap to change color", "Koppints a szín módosításához");
        TEXT.put("My sticker", "Saját matrica");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  A törléshez tartsd lenyomva a matricát");
        TEXT.put("All stickers", "Összes matrica");
        TEXT.put("This app doesn't allow sending stickers here", "Ez az alkalmazás itt nem engedi matrica küldését");
        TEXT.put("Preferences", "Beállítások");
        TEXT.put("Settings", "Beállítások");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Vágólap");
        TEXT.put("Classic", "Klasszikus");
        TEXT.put("Smiling", "Mosolygós");
        TEXT.put("Love", "Szerelem");
        TEXT.put("Hugging", "Ölelés");
        TEXT.put("Flexing", "Erő");
        TEXT.put("Animals", "Állatok");
        TEXT.put("Sad", "Szomorú");
        TEXT.put("Angry", "Dühös");
        TEXT.put("Surprised", "Meglepett");
        TEXT.put("Shrug", "Vállrándítás");
        TEXT.put("One-handed", "Egykezes");
        TEXT.put("Resize", "Átméretezés");
        TEXT.put("Themes", "Témák");
        TEXT.put("Languages", "Nyelvek");
        TEXT.put("Tap + or − to pick the bar's tools", "Koppints a + vagy − jelre a sáv eszközeinek kiválasztásához");
        TEXT.put("The bar is full; remove a tool first", "A sáv megtelt; előbb vegyél ki egy eszközt");
        TEXT.put("Select", "Kijelölés");
        TEXT.put("Select all", "Összes kijelölése");
        TEXT.put("Copy", "Másolás");
        TEXT.put("Paste", "Beillesztés");
    }

    /** Hungarian for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String hu = TEXT.get(english);
        return hu != null ? hu : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Legutóbbiak",
        "Hangulatjelek és érzelmek",
        "Emberek és testrészek",
        "Természet és események",
        "Állatok",
        "Étel és ital",
        "Utazás és helyek",
        "Szimbólumok és zászlók"
    };
}
