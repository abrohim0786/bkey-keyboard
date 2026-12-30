package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Catalan text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class CatalanUi {
    private CatalanUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Captura de pantalla copiada — enganxa-la aquí");
        TEXT.put("Delete", "Suprimeix");
        TEXT.put("Screenshot", "Captura de pantalla");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "El mode d'incògnit està activat\nEl porta-retalls està amagat i no es desa res de nou");
        TEXT.put("Nothing copied yet", "Encara no has copiat res");
        TEXT.put("Unpin", "Deixa de fixar");
        TEXT.put("Pin", "Fixa");
        TEXT.put("Expand", "Desplega");
        TEXT.put("Collapse", "Replega");
        TEXT.put("Search KLIPY...", "Cerca a KLIPY...");
        TEXT.put("Search emoji...", "Cerca emojis...");
        TEXT.put("No emoji found", "No s'ha trobat cap emoji");
        TEXT.put("Undo", "Desfés");
        TEXT.put("No recent emojis yet", "Encara no hi ha emojis recents");
        TEXT.put("No recent GIFs yet", "Encara no hi ha GIF recents");
        TEXT.put("No recent kaomoji yet", "Encara no hi ha kaomojis recents");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Mantén premut un emoji per suprimir-lo");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Mantén premut un GIF per suprimir-lo");
        TEXT.put("Loading...", "S'està carregant...");
        TEXT.put("Couldn't load: ", "No s'ha pogut carregar: ");
        TEXT.put("No results", "No hi ha resultats");
        TEXT.put("Recently used", "Usats recentment");
        TEXT.put("Search results", "Resultats de la cerca");
        TEXT.put("Trending now", "Tendències");
        TEXT.put("This app doesn't allow sending GIFs here", "Aquesta aplicació no permet enviar GIF aquí");
        TEXT.put("This app doesn't allow sending screenshots here", "Aquesta aplicació no permet enviar captures de pantalla aquí");
        TEXT.put("Couldn't load GIF", "No s'ha pogut carregar el GIF");
        TEXT.put("Couldn't load the sticker", "No s'ha pogut carregar l'adhesiu");
        TEXT.put("Microphone permission is needed", "Cal el permís del micròfon");
        TEXT.put("No internet connection for voice typing", "No hi ha connexió a internet per a l'escriptura per veu");
        TEXT.put("Listening… tap to pause", "Escoltant… toca per posar en pausa");
        TEXT.put("Paused. Tap to continue", "En pausa. Toca per continuar");
        TEXT.put("Voice typing failed", "L'escriptura per veu ha fallat");
        TEXT.put("Voice typing isn't available on this device", "L'escriptura per veu no està disponible en aquest dispositiu");
        TEXT.put("GIF copied — paste it here", "GIF copiat — enganxa'l aquí");
        TEXT.put("Text editing", "Edició de text");
        TEXT.put("Shortcuts", "Dreceres");
        TEXT.put("Incognito mode", "Mode d'incògnit");
        TEXT.put("Share", "Comparteix");
        TEXT.put("Stickers", "Adhesius");
        TEXT.put("My stickers", "Els meus adhesius");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Mantén premut el teu adhesiu per suprimir-lo");
        TEXT.put("New sticker", "Adhesiu nou");
        TEXT.put("Type your sticker's words...", "Escriu les paraules de l'adhesiu...");
        TEXT.put("Tap to change color", "Toca per canviar el color");
        TEXT.put("My sticker", "El meu adhesiu");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Mantén premut un adhesiu per suprimir-lo");
        TEXT.put("All stickers", "Tots els adhesius");
        TEXT.put("This app doesn't allow sending stickers here", "Aquesta aplicació no permet enviar adhesius aquí");
        TEXT.put("Preferences", "Preferències");
        TEXT.put("Settings", "Configuració");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Porta-retalls");
        TEXT.put("Classic", "Clàssics");
        TEXT.put("Smiling", "Somriures");
        TEXT.put("Love", "Amor");
        TEXT.put("Hugging", "Abraçades");
        TEXT.put("Flexing", "Força");
        TEXT.put("Animals", "Animals");
        TEXT.put("Sad", "Tristesa");
        TEXT.put("Angry", "Enuig");
        TEXT.put("Surprised", "Sorpresa");
        TEXT.put("Shrug", "Qui sap");
        TEXT.put("One-handed", "Una mà");
        TEXT.put("Resize", "Canvia la mida");
        TEXT.put("Themes", "Temes");
        TEXT.put("Languages", "Idiomes");
        TEXT.put("Tap + or − to pick the bar's tools", "Toca + o − per triar les eines de la barra");
        TEXT.put("The bar is full; remove a tool first", "La barra és plena; treu-ne una eina primer");
        TEXT.put("Select", "Selecciona");
        TEXT.put("Select all", "Selecciona-ho tot");
        TEXT.put("Copy", "Copia");
        TEXT.put("Paste", "Enganxa");
    }

    /** Catalan for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String ca = TEXT.get(english);
        return ca != null ? ca : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Usats recentment",
        "Cares i emocions",
        "Persones i cos",
        "Natura i esdeveniments",
        "Animals",
        "Menjar i beguda",
        "Viatges i llocs",
        "Símbols i banderes"
    };
}
