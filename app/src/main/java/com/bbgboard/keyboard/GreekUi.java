package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Greek text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class GreekUi {
    private GreekUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Το στιγμιότυπο αντιγράφηκε — επικολλήστε το εδώ");
        TEXT.put("Delete", "Διαγραφή");
        TEXT.put("Screenshot", "Στιγμιότυπο οθόνης");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Η λειτουργία ανώνυμης περιήγησης είναι ενεργή\nΤο πρόχειρο είναι κρυφό και δεν αποθηκεύεται τίποτα νέο");
        TEXT.put("Nothing copied yet", "Δεν έχει αντιγραφεί τίποτα ακόμα");
        TEXT.put("Unpin", "Ξεκαρφίτσωμα");
        TEXT.put("Pin", "Καρφίτσωμα");
        TEXT.put("Expand", "Ανάπτυξη");
        TEXT.put("Collapse", "Σύμπτυξη");
        TEXT.put("Search KLIPY...", "Αναζήτηση στο KLIPY...");
        TEXT.put("Search emoji...", "Αναζήτηση emoji...");
        TEXT.put("No emoji found", "Δεν βρέθηκαν emoji");
        TEXT.put("Undo", "Αναίρεση");
        TEXT.put("No recent emojis yet", "Δεν υπάρχουν πρόσφατα emoji ακόμα");
        TEXT.put("No recent GIFs yet", "Δεν υπάρχουν πρόσφατα GIF ακόμα");
        TEXT.put("No recent kaomoji yet", "Δεν υπάρχουν πρόσφατα kaomoji ακόμα");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Πατήστε παρατεταμένα ένα emoji για να το διαγράψετε");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Πατήστε παρατεταμένα ένα GIF για να το διαγράψετε");
        TEXT.put("Loading...", "Φόρτωση...");
        TEXT.put("Couldn't load: ", "Δεν ήταν δυνατή η φόρτωση: ");
        TEXT.put("No results", "Κανένα αποτέλεσμα");
        TEXT.put("Recently used", "Πρόσφατα");
        TEXT.put("Search results", "Αποτελέσματα αναζήτησης");
        TEXT.put("Trending now", "Δημοφιλή τώρα");
        TEXT.put("This app doesn't allow sending GIFs here", "Αυτή η εφαρμογή δεν επιτρέπει την αποστολή GIF εδώ");
        TEXT.put("This app doesn't allow sending screenshots here", "Αυτή η εφαρμογή δεν επιτρέπει την αποστολή στιγμιότυπων εδώ");
        TEXT.put("Couldn't load GIF", "Δεν ήταν δυνατή η φόρτωση του GIF");
        TEXT.put("Couldn't load the sticker", "Δεν ήταν δυνατή η φόρτωση του αυτοκόλλητου");
        TEXT.put("Microphone permission is needed", "Απαιτείται άδεια για το μικρόφωνο");
        TEXT.put("No internet connection for voice typing", "Δεν υπάρχει σύνδεση στο διαδίκτυο για φωνητική πληκτρολόγηση");
        TEXT.put("Listening… tap to pause", "Σας ακούω… πατήστε για παύση");
        TEXT.put("Paused. Tap to continue", "Σε παύση. Πατήστε για συνέχεια");
        TEXT.put("Voice typing failed", "Η φωνητική πληκτρολόγηση απέτυχε");
        TEXT.put("Voice typing isn't available on this device", "Η φωνητική πληκτρολόγηση δεν είναι διαθέσιμη σε αυτήν τη συσκευή");
        TEXT.put("GIF copied — paste it here", "Το GIF αντιγράφηκε — επικολλήστε το εδώ");
        TEXT.put("Text editing", "Επεξεργασία κειμένου");
        TEXT.put("Settings", "Ρυθμίσεις");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Πρόχειρο");
        TEXT.put("Classic", "Κλασικά");
        TEXT.put("Smiling", "Χαμόγελα");
        TEXT.put("Love", "Αγάπη");
        TEXT.put("Hugging", "Αγκαλιές");
        TEXT.put("Flexing", "Δύναμη");
        TEXT.put("Animals", "Ζώα");
        TEXT.put("Sad", "Λύπη");
        TEXT.put("Angry", "Θυμός");
        TEXT.put("Surprised", "Έκπληξη");
        TEXT.put("Shrug", "Δεν ξέρω");
        TEXT.put("One-handed", "Με ένα χέρι");
        TEXT.put("Resize", "Αλλαγή μεγέθους");
        TEXT.put("Themes", "Θέματα");
        TEXT.put("Languages", "Γλώσσες");
        TEXT.put("Preferences", "Προτιμήσεις");
        TEXT.put("Shortcuts", "Συντομεύσεις");
        TEXT.put("Incognito mode", "Ανώνυμη λειτουργία");
        TEXT.put("Share", "Κοινοποίηση");
        TEXT.put("Stickers", "Αυτοκόλλητα");
        TEXT.put("My stickers", "Τα αυτοκόλλητά μου");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Πατήστε παρατεταμένα το αυτοκόλλητό σας για να το διαγράψετε");
        TEXT.put("New sticker", "Νέο αυτοκόλλητο");
        TEXT.put("Type your sticker's words...", "Γράψτε τις λέξεις του αυτοκόλλητου...");
        TEXT.put("Tap to change color", "Πατήστε για αλλαγή χρώματος");
        TEXT.put("My sticker", "Το αυτοκόλλητό μου");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Πατήστε παρατεταμένα ένα αυτοκόλλητο για να το διαγράψετε");
        TEXT.put("All stickers", "Όλα τα αυτοκόλλητα");
        TEXT.put("This app doesn't allow sending stickers here", "Αυτή η εφαρμογή δεν επιτρέπει την αποστολή αυτοκόλλητων εδώ");
        TEXT.put("Tap + or − to pick the bar's tools", "Πατήστε + ή − για να επιλέξετε τα εργαλεία της γραμμής");
        TEXT.put("The bar is full; remove a tool first", "Η γραμμή είναι γεμάτη· αφαιρέστε πρώτα ένα εργαλείο");
        TEXT.put("Select", "Επιλογή");
        TEXT.put("Select all", "Επιλογή όλων");
        TEXT.put("Copy", "Αντιγραφή");
        TEXT.put("Paste", "Επικόλληση");
    }

    /** Greek for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String el = TEXT.get(english);
        return el != null ? el : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Πρόσφατα",
        "Φατσούλες και συναισθήματα",
        "Άνθρωποι και σώμα",
        "Φύση και εκδηλώσεις",
        "Ζώα",
        "Φαγητό και ποτό",
        "Ταξίδια και μέρη",
        "Σύμβολα και σημαίες"
    };
}
