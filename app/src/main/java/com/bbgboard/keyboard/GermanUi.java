package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * German text for the keyboard's own drawers (clipboard, emoji, GIF), keyed by the English
 * string the drawer code already carries. Anything missing falls back to the English text.
 */
final class GermanUi {
    private GermanUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Screenshot kopiert – hier einfügen");
        TEXT.put("Delete", "Löschen");
        TEXT.put("Screenshot", "Screenshot");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Inkognitomodus ist an\nDie Zwischenablage ist ausgeblendet und es wird nichts Neues gespeichert");
        TEXT.put("Nothing copied yet", "Noch nichts kopiert");
        TEXT.put("Unpin", "Loslösen");
        TEXT.put("Pin", "Anheften");
        TEXT.put("Expand", "Maximieren");
        TEXT.put("Collapse", "Minimieren");
        TEXT.put("Powered by KLIPY", "Bereitgestellt von KLIPY");
        TEXT.put("Search KLIPY...", "In KLIPY suchen...");
        TEXT.put("Undo", "Rückgängig");
        TEXT.put("No recent emojis yet", "Noch keine zuletzt verwendeten Emojis");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Emoji lange drücken, um es zu löschen");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  GIF lange drücken, um es zu löschen");
        TEXT.put("Loading...", "Wird geladen...");
        TEXT.put("Couldn't load: ", "Konnte nicht geladen werden: ");
        TEXT.put("No results", "Keine Ergebnisse");
        TEXT.put("Recently used", "Zuletzt verwendet");
        TEXT.put("Search results", "Suchergebnisse");
        TEXT.put("Trending now", "Gerade angesagt");
        TEXT.put("This app doesn't allow sending GIFs here", "Diese App erlaubt hier keine GIFs");
        TEXT.put("This app doesn't allow sending screenshots here", "Diese App erlaubt hier keine Screenshots");
        TEXT.put("Couldn't load GIF", "GIF konnte nicht geladen werden");
        TEXT.put("Microphone permission is needed", "Mikrofonberechtigung erforderlich");
        TEXT.put("No internet connection for voice typing", "Keine Internetverbindung für die Spracheingabe");
        TEXT.put("Voice typing failed", "Spracheingabe fehlgeschlagen");
        TEXT.put("Voice typing isn't available on this device", "Spracheingabe ist auf diesem Gerät nicht verfügbar");
        TEXT.put("GIF copied — paste it here", "GIF kopiert – hier einfügen");
        TEXT.put("Text editing", "Textbearbeitung");
        TEXT.put("Select", "Auswählen");
        TEXT.put("Select all", "Alles auswählen");
        TEXT.put("Copy", "Kopieren");
        TEXT.put("Paste", "Einfügen");
    }

    /** German for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String de = TEXT.get(english);
        return de != null ? de : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Zuletzt verwendet",
        "Smileys und Emotionen",
        "Menschen und Körper",
        "Natur, Feste und Islam",
        "Tiere",
        "Essen und Trinken",
        "Reisen und Orte",
        "Symbole und Flaggen"
    };
}
