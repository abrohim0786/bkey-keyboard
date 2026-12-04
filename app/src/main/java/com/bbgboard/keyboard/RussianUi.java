package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Russian text for the keyboard's own drawers (clipboard, emoji, GIF), keyed by the English
 * string the drawer code already carries. Anything missing falls back to the English text.
 */
final class RussianUi {
    private RussianUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Скриншот скопирован — вставьте его сюда");
        TEXT.put("Delete", "Удалить");
        TEXT.put("Screenshot", "Скриншот");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Режим инкогнито включён\nБуфер обмена скрыт, и ничего нового не сохраняется");
        TEXT.put("Nothing copied yet", "Пока ничего не скопировано");
        TEXT.put("Unpin", "Открепить");
        TEXT.put("Pin", "Закрепить");
        TEXT.put("Expand", "Развернуть");
        TEXT.put("Collapse", "Свернуть");
        TEXT.put("Powered by KLIPY", "Работает на KLIPY");
        TEXT.put("Search KLIPY...", "Поиск в KLIPY...");
        TEXT.put("Undo", "Отменить");
        TEXT.put("No recent emojis yet", "Пока нет недавних эмодзи");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Нажмите и удерживайте эмодзи, чтобы удалить его");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Нажмите и удерживайте GIF, чтобы удалить его");
        TEXT.put("Loading...", "Загрузка...");
        TEXT.put("Couldn't load: ", "Не удалось загрузить: ");
        TEXT.put("No results", "Ничего не найдено");
        TEXT.put("Recently used", "Недавние");
        TEXT.put("Search results", "Результаты поиска");
        TEXT.put("Trending now", "Сейчас в тренде");
        TEXT.put("This app doesn't allow sending GIFs here", "Это приложение не позволяет отправлять сюда GIF");
        TEXT.put("This app doesn't allow sending screenshots here", "Это приложение не позволяет отправлять сюда скриншоты");
        TEXT.put("Couldn't load GIF", "Не удалось загрузить GIF");
        TEXT.put("Microphone permission is needed", "Нужно разрешение на микрофон");
        TEXT.put("No internet connection for voice typing", "Нет подключения к интернету для голосового ввода");
        TEXT.put("Voice typing failed", "Не удалось выполнить голосовой ввод");
        TEXT.put("Voice typing isn't available on this device", "Голосовой ввод недоступен на этом устройстве");
        TEXT.put("GIF copied — paste it here", "GIF скопирован — вставьте его сюда");
        TEXT.put("Text editing", "Редактирование текста");
        TEXT.put("Select", "Выделить");
        TEXT.put("Select all", "Выделить всё");
        TEXT.put("Copy", "Копировать");
        TEXT.put("Paste", "Вставить");
    }

    /** Russian for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String ru = TEXT.get(english);
        return ru != null ? ru : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Недавние",
        "Смайлики и эмоции",
        "Люди и тело",
        "Природа, праздники и ислам",
        "Животные",
        "Еда и напитки",
        "Путешествия и места",
        "Символы и флаги"
    };
}
