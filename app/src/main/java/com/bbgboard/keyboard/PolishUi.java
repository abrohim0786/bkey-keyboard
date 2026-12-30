package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Polish text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class PolishUi {
    private PolishUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Zrzut ekranu skopiowany — wklej go tutaj");
        TEXT.put("Delete", "Usuń");
        TEXT.put("Screenshot", "Zrzut ekranu");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Tryb incognito jest włączony\nSchowek jest ukryty i nic nowego nie jest zapisywane");
        TEXT.put("Nothing copied yet", "Nic jeszcze nie skopiowano");
        TEXT.put("Unpin", "Odepnij");
        TEXT.put("Pin", "Przypnij");
        TEXT.put("Expand", "Rozwiń");
        TEXT.put("Collapse", "Zwiń");
        TEXT.put("Search KLIPY...", "Szukaj w KLIPY...");
        TEXT.put("Search emoji...", "Szukaj emoji...");
        TEXT.put("No emoji found", "Nie znaleziono emoji");
        TEXT.put("Undo", "Cofnij");
        TEXT.put("No recent emojis yet", "Brak ostatnio używanych emoji");
        TEXT.put("No recent GIFs yet", "Brak ostatnio używanych GIF-ów");
        TEXT.put("No recent kaomoji yet", "Brak ostatnio używanych kaomoji");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Przytrzymaj emoji, aby je usunąć");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Przytrzymaj GIF, aby go usunąć");
        TEXT.put("Loading...", "Wczytywanie...");
        TEXT.put("Couldn't load: ", "Nie udało się wczytać: ");
        TEXT.put("No results", "Brak wyników");
        TEXT.put("Recently used", "Ostatnio używane");
        TEXT.put("Search results", "Wyniki wyszukiwania");
        TEXT.put("Trending now", "Popularne teraz");
        TEXT.put("This app doesn't allow sending GIFs here", "Ta aplikacja nie pozwala tutaj wysyłać GIF-ów");
        TEXT.put("This app doesn't allow sending screenshots here", "Ta aplikacja nie pozwala tutaj wysyłać zrzutów ekranu");
        TEXT.put("Couldn't load GIF", "Nie udało się wczytać GIF-a");
        TEXT.put("Couldn't load the sticker", "Nie udało się wczytać naklejki");
        TEXT.put("Microphone permission is needed", "Potrzebne jest uprawnienie do mikrofonu");
        TEXT.put("No internet connection for voice typing", "Brak połączenia z internetem do pisania głosowego");
        TEXT.put("Listening… tap to pause", "Słucham… dotknij, aby wstrzymać");
        TEXT.put("Paused. Tap to continue", "Wstrzymano. Dotknij, aby kontynuować");
        TEXT.put("Voice typing failed", "Pisanie głosowe nie powiodło się");
        TEXT.put("Voice typing isn't available on this device", "Pisanie głosowe nie jest dostępne na tym urządzeniu");
        TEXT.put("GIF copied — paste it here", "GIF skopiowany — wklej go tutaj");
        TEXT.put("Text editing", "Edycja tekstu");
        TEXT.put("Shortcuts", "Skróty");
        TEXT.put("Incognito mode", "Tryb incognito");
        TEXT.put("Share", "Udostępnij");
        TEXT.put("Stickers", "Naklejki");
        TEXT.put("My stickers", "Moje naklejki");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Przytrzymaj swoją naklejkę, aby ją usunąć");
        TEXT.put("New sticker", "Nowa naklejka");
        TEXT.put("Type your sticker's words...", "Wpisz słowa naklejki...");
        TEXT.put("Tap to change color", "Dotknij, aby zmienić kolor");
        TEXT.put("My sticker", "Moja naklejka");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Przytrzymaj naklejkę, aby ją usunąć");
        TEXT.put("All stickers", "Wszystkie naklejki");
        TEXT.put("This app doesn't allow sending stickers here", "Ta aplikacja nie pozwala tu wysyłać naklejek");
        TEXT.put("Preferences", "Preferencje");
        TEXT.put("Settings", "Ustawienia");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Schowek");
        TEXT.put("Classic", "Klasyczne");
        TEXT.put("Smiling", "Uśmiechy");
        TEXT.put("Love", "Miłość");
        TEXT.put("Hugging", "Uściski");
        TEXT.put("Flexing", "Siła");
        TEXT.put("Animals", "Zwierzęta");
        TEXT.put("Sad", "Smutne");
        TEXT.put("Angry", "Złe");
        TEXT.put("Surprised", "Zdziwione");
        TEXT.put("Shrug", "Wzruszenie");
        TEXT.put("One-handed", "Jedna ręka");
        TEXT.put("Resize", "Zmień rozmiar");
        TEXT.put("Themes", "Motywy");
        TEXT.put("Languages", "Języki");
        TEXT.put("Tap + or − to pick the bar's tools", "Dotknij + lub −, aby wybrać narzędzia paska");
        TEXT.put("The bar is full; remove a tool first", "Pasek jest pełny; najpierw usuń narzędzie");
        TEXT.put("Select", "Zaznacz");
        TEXT.put("Select all", "Zaznacz wszystko");
        TEXT.put("Copy", "Kopiuj");
        TEXT.put("Paste", "Wklej");
    }

    /** Polish for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String pl = TEXT.get(english);
        return pl != null ? pl : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Ostatnio używane",
        "Buźki i emocje",
        "Ludzie i ciało",
        "Przyroda i wydarzenia",
        "Zwierzęta",
        "Jedzenie i napoje",
        "Podróże i miejsca",
        "Symbole i flagi"
    };
}
