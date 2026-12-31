package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * French text for the keyboard's own drawers (clipboard, emoji, GIF), keyed by the English
 * string the drawer code already carries. Anything missing falls back to the English text.
 */
final class FrenchUi {
    private FrenchUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Capture d’écran copiée — collez-la ici");
        TEXT.put("Delete", "Supprimer");
        TEXT.put("Screenshot", "Capture d’écran");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved",
                "Le mode navigation privée est activé\nLe presse-papiers est masqué et rien de nouveau n’est enregistré");
        TEXT.put("Nothing copied yet", "Rien n’a encore été copié");
        TEXT.put("Unpin", "Détacher");
        TEXT.put("Pin", "Épingler");
        TEXT.put("Expand", "Développer");
        TEXT.put("Collapse", "Réduire");
        TEXT.put("Search KLIPY...", "Rechercher sur KLIPY...");
        TEXT.put("Search emoji...", "Rechercher un emoji...");
        TEXT.put("No emoji found", "Aucun emoji trouvé");
        TEXT.put("Undo", "Annuler");
        TEXT.put("No recent emojis yet", "Aucun emoji récent pour l’instant");
        TEXT.put("No recent GIFs yet", "Aucun GIF récent pour l’instant");
        TEXT.put("No recent kaomoji yet", "Aucun kaomoji récent pour l’instant");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Appuyez longuement sur un emoji pour le supprimer");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Appuyez longuement sur un GIF pour le supprimer");
        TEXT.put("Loading...", "Chargement...");
        TEXT.put("Couldn't load: ", "Chargement impossible : ");
        TEXT.put("No results", "Aucun résultat");
        TEXT.put("Recently used", "Récemment utilisés");
        TEXT.put("Search results", "Résultats de recherche");
        TEXT.put("Trending now", "Tendances du moment");
        TEXT.put("This app doesn't allow sending GIFs here", "Cette application ne permet pas d’envoyer des GIF ici");
        TEXT.put("This app doesn't allow sending screenshots here", "Cette application ne permet pas d’envoyer des captures d’écran ici");
        TEXT.put("Couldn't load GIF", "Impossible de charger le GIF");
        TEXT.put("Couldn't load the sticker", "Impossible de charger le sticker");
        TEXT.put("Microphone permission is needed", "L'autorisation du micro est nécessaire");
        TEXT.put("No internet connection for voice typing", "Pas de connexion Internet pour la saisie vocale");
        TEXT.put("Listening… tap to pause", "Je vous écoute… touchez pour mettre en pause");
        TEXT.put("Paused. Tap to continue", "En pause. Touchez pour continuer");
        TEXT.put("Voice typing failed", "La saisie vocale a échoué");
        TEXT.put("Voice typing isn't available on this device", "La saisie vocale n'est pas disponible sur cet appareil");
        TEXT.put("GIF copied — paste it here", "GIF copié — collez-le ici");
        TEXT.put("Text editing", "Modification du texte");
        TEXT.put("Shortcuts", "Raccourcis");
        TEXT.put("Incognito mode", "Mode privé");
        TEXT.put("Share", "Partager");
        TEXT.put("Stickers", "Autocollants");
        TEXT.put("My stickers", "Mes autocollants");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Appuyez longuement sur votre autocollant pour le supprimer");
        TEXT.put("New sticker", "Nouvel autocollant");
        TEXT.put("Type your sticker's words...", "Tapez les mots de l'autocollant...");
        TEXT.put("Tap to change color", "Touchez pour changer la couleur");
        TEXT.put("My sticker", "Mon autocollant");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Appuyez longuement sur un autocollant pour le supprimer");
        TEXT.put("All stickers", "Tous les autocollants");
        TEXT.put("This app doesn't allow sending stickers here", "Cette application ne permet pas d'envoyer des autocollants ici");
        TEXT.put("Preferences", "Préférences");
        TEXT.put("Settings", "Paramètres");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Presse-papiers");
        TEXT.put("Classic", "Classiques");
        TEXT.put("Smiling", "Sourires");
        TEXT.put("Love", "Amour");
        TEXT.put("Hugging", "Câlins");
        TEXT.put("Flexing", "Muscles");
        TEXT.put("Animals", "Animaux");
        TEXT.put("Sad", "Tristesse");
        TEXT.put("Angry", "Colère");
        TEXT.put("Surprised", "Surprise");
        TEXT.put("Shrug", "Bof");
        TEXT.put("One-handed", "Une main");
        TEXT.put("Resize", "Redimensionner");
        TEXT.put("Themes", "Thèmes");
        TEXT.put("Languages", "Langues");
        TEXT.put("Tap + or − to pick the bar's tools", "Touchez + ou − pour choisir les outils de la barre");
        TEXT.put("The bar is full; remove a tool first", "La barre est pleine ; retirez d'abord un outil");
        TEXT.put("Select", "Sélectionner");
        TEXT.put("Select all", "Tout sélectionner");
        TEXT.put("Copy", "Copier");
        TEXT.put("Paste", "Coller");
    }

    /** French for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String fr = TEXT.get(english);
        return fr != null ? fr : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Récemment utilisés",
        "Visages et émotions",
        "Personnes et corps",
        "Nature et événements",
        "Animaux",
        "Nourriture et boissons",
        "Voyages et lieux",
        "Symboles et drapeaux"
    };
}
