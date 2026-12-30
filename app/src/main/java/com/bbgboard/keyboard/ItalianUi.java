package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Italian text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class ItalianUi {
    private ItalianUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Screenshot copiato — incollalo qui");
        TEXT.put("Delete", "Elimina");
        TEXT.put("Screenshot", "Screenshot");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved",
                "La modalità in incognito è attiva\nGli appunti sono nascosti e non viene salvato nulla di nuovo");
        TEXT.put("Nothing copied yet", "Non hai ancora copiato nulla");
        TEXT.put("Unpin", "Sblocca");
        TEXT.put("Pin", "Blocca");
        TEXT.put("Expand", "Espandi");
        TEXT.put("Collapse", "Comprimi");
        TEXT.put("Search KLIPY...", "Cerca su KLIPY...");
        TEXT.put("Search emoji...", "Cerca emoji...");
        TEXT.put("No emoji found", "Nessuna emoji trovata");
        TEXT.put("Undo", "Annulla");
        TEXT.put("No recent emojis yet", "Nessuna emoji recente");
        TEXT.put("No recent GIFs yet", "Nessuna GIF recente");
        TEXT.put("No recent kaomoji yet", "Nessun kaomoji recente");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Tieni premuta un'emoji per eliminarla");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Tieni premuta una GIF per eliminarla");
        TEXT.put("Loading...", "Caricamento...");
        TEXT.put("Couldn't load: ", "Impossibile caricare: ");
        TEXT.put("No results", "Nessun risultato");
        TEXT.put("Recently used", "Usate di recente");
        TEXT.put("Search results", "Risultati della ricerca");
        TEXT.put("Trending now", "Di tendenza");
        TEXT.put("This app doesn't allow sending GIFs here", "Questa app non consente di inviare GIF qui");
        TEXT.put("This app doesn't allow sending screenshots here", "Questa app non consente di inviare screenshot qui");
        TEXT.put("Couldn't load GIF", "Impossibile caricare la GIF");
        TEXT.put("Couldn't load the sticker", "Impossibile caricare lo sticker");
        TEXT.put("Microphone permission is needed", "È necessaria l'autorizzazione per il microfono");
        TEXT.put("No internet connection for voice typing", "Nessuna connessione a Internet per la digitazione vocale");
        TEXT.put("Listening… tap to pause", "Ti ascolto… tocca per mettere in pausa");
        TEXT.put("Paused. Tap to continue", "In pausa. Tocca per continuare");
        TEXT.put("Voice typing failed", "Digitazione vocale non riuscita");
        TEXT.put("Voice typing isn't available on this device", "La digitazione vocale non è disponibile su questo dispositivo");
        TEXT.put("GIF copied — paste it here", "GIF copiata — incollala qui");
        TEXT.put("Text editing", "Modifica del testo");
        TEXT.put("Shortcuts", "Scorciatoie");
        TEXT.put("Incognito mode", "Modalità in incognito");
        TEXT.put("Share", "Condividi");
        TEXT.put("Stickers", "Adesivi");
        TEXT.put("My stickers", "I miei adesivi");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Tieni premuto il tuo adesivo per eliminarlo");
        TEXT.put("New sticker", "Nuovo adesivo");
        TEXT.put("Type your sticker's words...", "Scrivi le parole dell'adesivo...");
        TEXT.put("Tap to change color", "Tocca per cambiare colore");
        TEXT.put("My sticker", "Il mio adesivo");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Tieni premuto un adesivo per eliminarlo");
        TEXT.put("All stickers", "Tutti gli adesivi");
        TEXT.put("This app doesn't allow sending stickers here", "Questa app non consente di inviare adesivi qui");
        TEXT.put("Preferences", "Preferenze");
        TEXT.put("Settings", "Impostazioni");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Appunti");
        TEXT.put("Classic", "Classici");
        TEXT.put("Smiling", "Sorrisi");
        TEXT.put("Love", "Amore");
        TEXT.put("Hugging", "Abbracci");
        TEXT.put("Flexing", "Forza");
        TEXT.put("Animals", "Animali");
        TEXT.put("Sad", "Tristi");
        TEXT.put("Angry", "Arrabbiati");
        TEXT.put("Surprised", "Sorpresi");
        TEXT.put("Shrug", "Boh");
        TEXT.put("One-handed", "Una mano");
        TEXT.put("Resize", "Ridimensiona");
        TEXT.put("Themes", "Temi");
        TEXT.put("Languages", "Lingue");
        TEXT.put("Tap + or − to pick the bar's tools", "Tocca + o − per scegliere gli strumenti della barra");
        TEXT.put("The bar is full; remove a tool first", "La barra è piena; rimuovi prima uno strumento");
        TEXT.put("Select", "Seleziona");
        TEXT.put("Select all", "Seleziona tutto");
        TEXT.put("Copy", "Copia");
        TEXT.put("Paste", "Incolla");
    }

    /** Italian for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String it = TEXT.get(english);
        return it != null ? it : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Usate di recente",
        "Faccine ed emozioni",
        "Persone e corpo",
        "Natura ed eventi",
        "Animali",
        "Cibo e bevande",
        "Viaggi e luoghi",
        "Simboli e bandiere"
    };
}
