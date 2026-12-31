package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Romanian text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class RomanianUi {
    private RomanianUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Captură de ecran copiată — lipește-o aici");
        TEXT.put("Delete", "Șterge");
        TEXT.put("Screenshot", "Captură de ecran");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Modul incognito este activat\nClipboardul este ascuns și nu se salvează nimic nou");
        TEXT.put("Nothing copied yet", "Nimic copiat încă");
        TEXT.put("Unpin", "Anulează fixarea");
        TEXT.put("Pin", "Fixează");
        TEXT.put("Expand", "Extinde");
        TEXT.put("Collapse", "Restrânge");
        TEXT.put("Search KLIPY...", "Caută în KLIPY...");
        TEXT.put("Search emoji...", "Caută emoji...");
        TEXT.put("No emoji found", "Niciun emoji găsit");
        TEXT.put("Undo", "Anulează");
        TEXT.put("No recent emojis yet", "Încă nu există emoji recente");
        TEXT.put("No recent GIFs yet", "Încă nu există GIF-uri recente");
        TEXT.put("No recent kaomoji yet", "Încă nu există kaomoji recente");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Ține apăsat un emoji pentru a-l șterge");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Ține apăsat un GIF pentru a-l șterge");
        TEXT.put("Loading...", "Se încarcă...");
        TEXT.put("Couldn't load: ", "Nu s-a putut încărca: ");
        TEXT.put("No results", "Niciun rezultat");
        TEXT.put("Recently used", "Folosite recent");
        TEXT.put("Search results", "Rezultatele căutării");
        TEXT.put("Trending now", "În tendințe acum");
        TEXT.put("This app doesn't allow sending GIFs here", "Această aplicație nu permite trimiterea de GIF-uri aici");
        TEXT.put("This app doesn't allow sending screenshots here", "Această aplicație nu permite trimiterea de capturi de ecran aici");
        TEXT.put("Couldn't load GIF", "Nu s-a putut încărca GIF-ul");
        TEXT.put("Couldn't load the sticker", "Nu s-a putut încărca autocolantul");
        TEXT.put("Microphone permission is needed", "Este necesară permisiunea pentru microfon");
        TEXT.put("No internet connection for voice typing", "Nu există conexiune la internet pentru dictare");
        TEXT.put("Listening… tap to pause", "Ascult… atinge pentru pauză");
        TEXT.put("Paused. Tap to continue", "În pauză. Atinge pentru a continua");
        TEXT.put("Voice typing failed", "Dictarea a eșuat");
        TEXT.put("Voice typing isn't available on this device", "Dictarea nu este disponibilă pe acest dispozitiv");
        TEXT.put("GIF copied — paste it here", "GIF copiat — lipește-l aici");
        TEXT.put("Text editing", "Editare text");
        TEXT.put("Shortcuts", "Comenzi rapide");
        TEXT.put("Incognito mode", "Mod incognito");
        TEXT.put("Share", "Distribuie");
        TEXT.put("Stickers", "Autocolante");
        TEXT.put("My stickers", "Autocolantele mele");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Ține apăsat autocolantul tău pentru a-l șterge");
        TEXT.put("New sticker", "Autocolant nou");
        TEXT.put("Type your sticker's words...", "Scrie cuvintele autocolantului...");
        TEXT.put("Tap to change color", "Atinge pentru a schimba culoarea");
        TEXT.put("My sticker", "Autocolantul meu");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Ține apăsat un autocolant pentru a-l șterge");
        TEXT.put("All stickers", "Toate autocolantele");
        TEXT.put("This app doesn't allow sending stickers here", "Această aplicație nu permite trimiterea de autocolante aici");
        TEXT.put("Preferences", "Preferințe");
        TEXT.put("Settings", "Setări");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Clipboard");
        TEXT.put("Classic", "Clasice");
        TEXT.put("Smiling", "Zâmbete");
        TEXT.put("Love", "Dragoste");
        TEXT.put("Hugging", "Îmbrățișări");
        TEXT.put("Flexing", "Forță");
        TEXT.put("Animals", "Animale");
        TEXT.put("Sad", "Triste");
        TEXT.put("Angry", "Furioase");
        TEXT.put("Surprised", "Surprinse");
        TEXT.put("Shrug", "Ridicat din umeri");
        TEXT.put("One-handed", "O mână");
        TEXT.put("Resize", "Redimensionează");
        TEXT.put("Themes", "Teme");
        TEXT.put("Languages", "Limbi");
        TEXT.put("Tap + or − to pick the bar's tools", "Atinge + sau − pentru a alege instrumentele barei");
        TEXT.put("The bar is full; remove a tool first", "Bara e plină; elimină mai întâi un instrument");
        TEXT.put("Select", "Selectează");
        TEXT.put("Select all", "Selectează tot");
        TEXT.put("Copy", "Copiază");
        TEXT.put("Paste", "Lipește");
    }

    /** Romanian for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String ro = TEXT.get(english);
        return ro != null ? ro : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Folosite recent",
        "Fețe zâmbitoare și emoții",
        "Oameni și corp",
        "Natură și evenimente",
        "Animale",
        "Mâncare și băutură",
        "Călătorii și locuri",
        "Simboluri și steaguri"
    };
}
