package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Czech text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class CzechUi {
    private CzechUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Snímek obrazovky zkopírován — vložte ho sem");
        TEXT.put("Delete", "Smazat");
        TEXT.put("Screenshot", "Snímek obrazovky");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Anonymní režim je zapnutý\nSchránka je skrytá a nic nového se neukládá");
        TEXT.put("Nothing copied yet", "Zatím nic zkopírováno");
        TEXT.put("Unpin", "Odepnout");
        TEXT.put("Pin", "Připnout");
        TEXT.put("Expand", "Rozbalit");
        TEXT.put("Collapse", "Sbalit");
        TEXT.put("Search KLIPY...", "Hledat v KLIPY...");
        TEXT.put("Search emoji...", "Hledat emoji...");
        TEXT.put("No emoji found", "Žádné emoji nenalezeno");
        TEXT.put("Undo", "Zpět");
        TEXT.put("No recent emojis yet", "Zatím žádné nedávné emoji");
        TEXT.put("No recent GIFs yet", "Zatím žádné nedávné GIFy");
        TEXT.put("No recent kaomoji yet", "Zatím žádné nedávné kaomoji");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Emoji smažete dlouhým stisknutím");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  GIF smažete dlouhým stisknutím");
        TEXT.put("Loading...", "Načítání...");
        TEXT.put("Couldn't load: ", "Nelze načíst: ");
        TEXT.put("No results", "Žádné výsledky");
        TEXT.put("Recently used", "Nedávno použité");
        TEXT.put("Search results", "Výsledky hledání");
        TEXT.put("Trending now", "Právě populární");
        TEXT.put("This app doesn't allow sending GIFs here", "Tato aplikace sem nedovoluje posílat GIFy");
        TEXT.put("This app doesn't allow sending screenshots here", "Tato aplikace sem nedovoluje posílat snímky obrazovky");
        TEXT.put("Couldn't load GIF", "GIF nelze načíst");
        TEXT.put("Couldn't load the sticker", "Nálepku nelze načíst");
        TEXT.put("Microphone permission is needed", "Je potřeba oprávnění k mikrofonu");
        TEXT.put("No internet connection for voice typing", "Pro hlasové zadávání chybí připojení k internetu");
        TEXT.put("Listening… tap to pause", "Poslouchám… klepnutím pozastavíte");
        TEXT.put("Paused. Tap to continue", "Pozastaveno. Klepnutím pokračujte");
        TEXT.put("Voice typing failed", "Hlasové zadávání selhalo");
        TEXT.put("Voice typing isn't available on this device", "Hlasové zadávání není na tomto zařízení dostupné");
        TEXT.put("GIF copied — paste it here", "GIF zkopírován — vložte ho sem");
        TEXT.put("Text editing", "Úprava textu");
        TEXT.put("Shortcuts", "Zkratky");
        TEXT.put("Incognito mode", "Anonymní režim");
        TEXT.put("Share", "Sdílet");
        TEXT.put("Stickers", "Nálepky");
        TEXT.put("My stickers", "Moje nálepky");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Nálepku smažete dlouhým stisknutím");
        TEXT.put("New sticker", "Nová nálepka");
        TEXT.put("Type your sticker's words...", "Napište slova nálepky...");
        TEXT.put("Tap to change color", "Klepnutím změníte barvu");
        TEXT.put("My sticker", "Moje nálepka");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Nálepku smažete dlouhým stisknutím");
        TEXT.put("All stickers", "Všechny nálepky");
        TEXT.put("This app doesn't allow sending stickers here", "Tato aplikace zde nepovoluje posílat nálepky");
        TEXT.put("Preferences", "Předvolby");
        TEXT.put("Settings", "Nastavení");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Schránka");
        TEXT.put("Classic", "Klasika");
        TEXT.put("Smiling", "Úsměvy");
        TEXT.put("Love", "Láska");
        TEXT.put("Hugging", "Objetí");
        TEXT.put("Flexing", "Síla");
        TEXT.put("Animals", "Zvířata");
        TEXT.put("Sad", "Smutek");
        TEXT.put("Angry", "Vztek");
        TEXT.put("Surprised", "Překvapení");
        TEXT.put("Shrug", "Pokrčení");
        TEXT.put("One-handed", "Jedna ruka");
        TEXT.put("Resize", "Změnit velikost");
        TEXT.put("Themes", "Motivy");
        TEXT.put("Languages", "Jazyky");
        TEXT.put("Tap + or − to pick the bar's tools", "Klepnutím na + nebo − vyberte nástroje lišty");
        TEXT.put("The bar is full; remove a tool first", "Lišta je plná; nejdřív odeberte nástroj");
        TEXT.put("Select", "Vybrat");
        TEXT.put("Select all", "Vybrat vše");
        TEXT.put("Copy", "Kopírovat");
        TEXT.put("Paste", "Vložit");
    }

    /** Czech for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String cs = TEXT.get(english);
        return cs != null ? cs : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Nedávno použité",
        "Smajlíci a emoce",
        "Lidé a tělo",
        "Příroda a události",
        "Zvířata",
        "Jídlo a pití",
        "Cestování a místa",
        "Symboly a vlajky"
    };
}
