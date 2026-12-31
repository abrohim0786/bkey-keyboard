package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Dutch text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class DutchUi {
    private DutchUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Schermafbeelding gekopieerd — plak hem hier");
        TEXT.put("Delete", "Verwijderen");
        TEXT.put("Screenshot", "Schermafbeelding");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Incognitomodus staat aan\nHet klembord is verborgen en er wordt niets nieuws opgeslagen");
        TEXT.put("Nothing copied yet", "Nog niets gekopieerd");
        TEXT.put("Unpin", "Losmaken");
        TEXT.put("Pin", "Vastzetten");
        TEXT.put("Expand", "Uitvouwen");
        TEXT.put("Collapse", "Samenvouwen");
        TEXT.put("Search KLIPY...", "Zoeken in KLIPY...");
        TEXT.put("Search emoji...", "Emoji zoeken...");
        TEXT.put("No emoji found", "Geen emoji gevonden");
        TEXT.put("Undo", "Ongedaan maken");
        TEXT.put("No recent emojis yet", "Nog geen recent gebruikte emoji");
        TEXT.put("No recent GIFs yet", "Nog geen recent gebruikte GIF's");
        TEXT.put("No recent kaomoji yet", "Nog geen recent gebruikte kaomoji");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Houd een emoji ingedrukt om hem te verwijderen");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Houd een GIF ingedrukt om hem te verwijderen");
        TEXT.put("Loading...", "Laden...");
        TEXT.put("Couldn't load: ", "Kan niet laden: ");
        TEXT.put("No results", "Geen resultaten");
        TEXT.put("Recently used", "Recent gebruikt");
        TEXT.put("Search results", "Zoekresultaten");
        TEXT.put("Trending now", "Nu populair");
        TEXT.put("This app doesn't allow sending GIFs here", "Deze app staat het versturen van GIF's hier niet toe");
        TEXT.put("This app doesn't allow sending screenshots here", "Deze app staat het versturen van schermafbeeldingen hier niet toe");
        TEXT.put("Couldn't load GIF", "Kan GIF niet laden");
        TEXT.put("Couldn't load the sticker", "Kan sticker niet laden");
        TEXT.put("Microphone permission is needed", "Toestemming voor de microfoon is nodig");
        TEXT.put("No internet connection for voice typing", "Geen internetverbinding voor spraakinvoer");
        TEXT.put("Listening… tap to pause", "Ik luister… tik om te pauzeren");
        TEXT.put("Paused. Tap to continue", "Gepauzeerd. Tik om door te gaan");
        TEXT.put("Voice typing failed", "Spraakinvoer is mislukt");
        TEXT.put("Voice typing isn't available on this device", "Spraakinvoer is niet beschikbaar op dit apparaat");
        TEXT.put("GIF copied — paste it here", "GIF gekopieerd — plak hem hier");
        TEXT.put("Text editing", "Tekst bewerken");
        TEXT.put("Shortcuts", "Snelkoppelingen");
        TEXT.put("Incognito mode", "Incognitomodus");
        TEXT.put("Share", "Delen");
        TEXT.put("Stickers", "Stickers");
        TEXT.put("My stickers", "Mijn stickers");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Houd je sticker ingedrukt om hem te verwijderen");
        TEXT.put("New sticker", "Nieuwe sticker");
        TEXT.put("Type your sticker's words...", "Typ de woorden van je sticker...");
        TEXT.put("Tap to change color", "Tik om de kleur te wijzigen");
        TEXT.put("My sticker", "Mijn sticker");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Houd een sticker ingedrukt om hem te verwijderen");
        TEXT.put("All stickers", "Alle stickers");
        TEXT.put("This app doesn't allow sending stickers here", "Deze app staat hier geen stickers toe");
        TEXT.put("Preferences", "Voorkeuren");
        TEXT.put("Settings", "Instellingen");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Klembord");
        TEXT.put("Classic", "Klassiek");
        TEXT.put("Smiling", "Lachend");
        TEXT.put("Love", "Liefde");
        TEXT.put("Hugging", "Knuffels");
        TEXT.put("Flexing", "Sterk");
        TEXT.put("Animals", "Dieren");
        TEXT.put("Sad", "Verdrietig");
        TEXT.put("Angry", "Boos");
        TEXT.put("Surprised", "Verrast");
        TEXT.put("Shrug", "Schouders");
        TEXT.put("One-handed", "Eén hand");
        TEXT.put("Resize", "Formaat wijzigen");
        TEXT.put("Themes", "Thema's");
        TEXT.put("Languages", "Talen");
        TEXT.put("Tap + or − to pick the bar's tools", "Tik op + of − om de tools van de balk te kiezen");
        TEXT.put("The bar is full; remove a tool first", "De balk is vol; verwijder eerst een tool");
        TEXT.put("Select", "Selecteren");
        TEXT.put("Select all", "Alles selecteren");
        TEXT.put("Copy", "Kopiëren");
        TEXT.put("Paste", "Plakken");
    }

    /** Dutch for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String nl = TEXT.get(english);
        return nl != null ? nl : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Recent gebruikt",
        "Smileys en emoties",
        "Mensen en lichaam",
        "Natuur en evenementen",
        "Dieren",
        "Eten en drinken",
        "Reizen en plaatsen",
        "Symbolen en vlaggen"
    };
}
