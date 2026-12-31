package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Swedish text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class SwedishUi {
    private SwedishUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Skärmbild kopierad — klistra in den här");
        TEXT.put("Delete", "Radera");
        TEXT.put("Screenshot", "Skärmbild");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Inkognitoläget är på\nUrklipp är dolt och inget nytt sparas");
        TEXT.put("Nothing copied yet", "Inget kopierat än");
        TEXT.put("Unpin", "Lossa");
        TEXT.put("Pin", "Fäst");
        TEXT.put("Expand", "Visa mer");
        TEXT.put("Collapse", "Visa mindre");
        TEXT.put("Search KLIPY...", "Sök på KLIPY...");
        TEXT.put("Search emoji...", "Sök emoji...");
        TEXT.put("No emoji found", "Ingen emoji hittades");
        TEXT.put("Undo", "Ångra");
        TEXT.put("No recent emojis yet", "Inga senaste emojier än");
        TEXT.put("No recent GIFs yet", "Inga senaste GIF:ar än");
        TEXT.put("No recent kaomoji yet", "Inga senaste kaomoji än");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Håll ned en emoji för att radera den");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Håll ned en GIF för att radera den");
        TEXT.put("Loading...", "Läser in...");
        TEXT.put("Couldn't load: ", "Kunde inte läsa in: ");
        TEXT.put("No results", "Inga resultat");
        TEXT.put("Recently used", "Senast använda");
        TEXT.put("Search results", "Sökresultat");
        TEXT.put("Trending now", "Populärt just nu");
        TEXT.put("This app doesn't allow sending GIFs here", "Den här appen tillåter inte att GIF:ar skickas här");
        TEXT.put("This app doesn't allow sending screenshots here", "Den här appen tillåter inte att skärmbilder skickas här");
        TEXT.put("Couldn't load GIF", "Kunde inte läsa in GIF:en");
        TEXT.put("Couldn't load the sticker", "Kunde inte läsa in klistermärket");
        TEXT.put("Microphone permission is needed", "Behörighet till mikrofonen krävs");
        TEXT.put("No internet connection for voice typing", "Ingen internetanslutning för röstinmatning");
        TEXT.put("Listening… tap to pause", "Lyssnar… tryck för att pausa");
        TEXT.put("Paused. Tap to continue", "Pausad. Tryck för att fortsätta");
        TEXT.put("Voice typing failed", "Röstinmatningen misslyckades");
        TEXT.put("Voice typing isn't available on this device", "Röstinmatning är inte tillgänglig på den här enheten");
        TEXT.put("GIF copied — paste it here", "GIF kopierad — klistra in den här");
        TEXT.put("Text editing", "Textredigering");
        TEXT.put("Shortcuts", "Genvägar");
        TEXT.put("Incognito mode", "Inkognitoläge");
        TEXT.put("Share", "Dela");
        TEXT.put("Stickers", "Klistermärken");
        TEXT.put("My stickers", "Mina klistermärken");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Håll ned ditt klistermärke för att radera det");
        TEXT.put("New sticker", "Nytt klistermärke");
        TEXT.put("Type your sticker's words...", "Skriv orden för klistermärket...");
        TEXT.put("Tap to change color", "Tryck för att byta färg");
        TEXT.put("My sticker", "Mitt klistermärke");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Håll ned ett klistermärke för att radera det");
        TEXT.put("All stickers", "Alla klistermärken");
        TEXT.put("This app doesn't allow sending stickers here", "Den här appen tillåter inte klistermärken här");
        TEXT.put("Preferences", "Preferenser");
        TEXT.put("Settings", "Inställningar");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Urklipp");
        TEXT.put("Classic", "Klassiska");
        TEXT.put("Smiling", "Leenden");
        TEXT.put("Love", "Kärlek");
        TEXT.put("Hugging", "Kramar");
        TEXT.put("Flexing", "Styrka");
        TEXT.put("Animals", "Djur");
        TEXT.put("Sad", "Ledsna");
        TEXT.put("Angry", "Arga");
        TEXT.put("Surprised", "Förvånade");
        TEXT.put("Shrug", "Axelryck");
        TEXT.put("One-handed", "En hand");
        TEXT.put("Resize", "Ändra storlek");
        TEXT.put("Themes", "Teman");
        TEXT.put("Languages", "Språk");
        TEXT.put("Tap + or − to pick the bar's tools", "Tryck på + eller − för att välja fältets verktyg");
        TEXT.put("The bar is full; remove a tool first", "Fältet är fullt; ta bort ett verktyg först");
        TEXT.put("Select", "Markera");
        TEXT.put("Select all", "Markera allt");
        TEXT.put("Copy", "Kopiera");
        TEXT.put("Paste", "Klistra in");
    }

    /** Swedish for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String sv = TEXT.get(english);
        return sv != null ? sv : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Senast använda",
        "Smileys och känslor",
        "Människor och kropp",
        "Natur och händelser",
        "Djur",
        "Mat och dryck",
        "Resor och platser",
        "Symboler och flaggor"
    };
}
