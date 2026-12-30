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
        TEXT.put("Search KLIPY...", "In KLIPY suchen...");
        TEXT.put("Search emoji...", "Emoji suchen...");
        TEXT.put("No emoji found", "Kein Emoji gefunden");
        TEXT.put("Undo", "Rückgängig");
        TEXT.put("No recent emojis yet", "Noch keine zuletzt verwendeten Emojis");
        TEXT.put("No recent GIFs yet", "Noch keine zuletzt verwendeten GIFs");
        TEXT.put("No recent kaomoji yet", "Noch keine zuletzt verwendeten Kaomoji");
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
        TEXT.put("Couldn't load the sticker", "Sticker konnte nicht geladen werden");
        TEXT.put("Microphone permission is needed", "Mikrofonberechtigung erforderlich");
        TEXT.put("No internet connection for voice typing", "Keine Internetverbindung für die Spracheingabe");
        TEXT.put("Listening… tap to pause", "Ich höre zu… zum Pausieren tippen");
        TEXT.put("Paused. Tap to continue", "Pausiert. Zum Fortfahren tippen");
        TEXT.put("Voice typing failed", "Spracheingabe fehlgeschlagen");
        TEXT.put("Voice typing isn't available on this device", "Spracheingabe ist auf diesem Gerät nicht verfügbar");
        TEXT.put("GIF copied — paste it here", "GIF kopiert – hier einfügen");
        TEXT.put("Text editing", "Textbearbeitung");
        TEXT.put("Shortcuts", "Kürzel");
        TEXT.put("Incognito mode", "Inkognitomodus");
        TEXT.put("Share", "Teilen");
        TEXT.put("Stickers", "Sticker");
        TEXT.put("My stickers", "Meine Sticker");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Deinen Sticker lange drücken, um ihn zu löschen");
        TEXT.put("New sticker", "Neuer Sticker");
        TEXT.put("Type your sticker's words...", "Schreib die Worte für deinen Sticker...");
        TEXT.put("Tap to change color", "Tippen, um die Farbe zu ändern");
        TEXT.put("My sticker", "Mein Sticker");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Sticker lange drücken, um ihn zu löschen");
        TEXT.put("All stickers", "Alle Sticker");
        TEXT.put("This app doesn't allow sending stickers here", "Diese App erlaubt hier keine Sticker");
        TEXT.put("Preferences", "Präferenzen");
        TEXT.put("Settings", "Einstellungen");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Zwischenablage");
        TEXT.put("Classic", "Klassisch");
        TEXT.put("Smiling", "Lächeln");
        TEXT.put("Love", "Liebe");
        TEXT.put("Hugging", "Umarmen");
        TEXT.put("Flexing", "Stark");
        TEXT.put("Animals", "Tiere");
        TEXT.put("Sad", "Traurig");
        TEXT.put("Angry", "Wütend");
        TEXT.put("Surprised", "Überrascht");
        TEXT.put("Shrug", "Achselzucken");
        TEXT.put("One-handed", "Einhandmodus");
        TEXT.put("Resize", "Größe ändern");
        TEXT.put("Themes", "Designs");
        TEXT.put("Languages", "Sprachen");
        TEXT.put("Tap + or − to pick the bar's tools", "Tippe auf + oder −, um die Tools der Leiste zu wählen");
        TEXT.put("The bar is full; remove a tool first", "Die Leiste ist voll; entferne zuerst ein Tool");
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
        "Natur und Feste",
        "Tiere",
        "Essen und Trinken",
        "Reisen und Orte",
        "Symbole und Flaggen"
    };
}
