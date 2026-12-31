package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Ukrainian text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class UkrainianUi {
    private UkrainianUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Знімок екрана скопійовано — вставте його сюди");
        TEXT.put("Delete", "Видалити");
        TEXT.put("Screenshot", "Знімок екрана");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Режим інкогніто ввімкнено\nБуфер обміну приховано, і нічого нового не зберігається");
        TEXT.put("Nothing copied yet", "Ще нічого не скопійовано");
        TEXT.put("Unpin", "Відкріпити");
        TEXT.put("Pin", "Закріпити");
        TEXT.put("Expand", "Розгорнути");
        TEXT.put("Collapse", "Згорнути");
        TEXT.put("Search KLIPY...", "Пошук у KLIPY...");
        TEXT.put("Search emoji...", "Пошук емодзі...");
        TEXT.put("No emoji found", "Емодзі не знайдено");
        TEXT.put("Undo", "Скасувати");
        TEXT.put("No recent emojis yet", "Ще немає нещодавніх емодзі");
        TEXT.put("No recent GIFs yet", "Ще немає нещодавніх GIF");
        TEXT.put("No recent kaomoji yet", "Ще немає нещодавніх каомодзі");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Утримуйте емодзі, щоб видалити його");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Утримуйте GIF, щоб видалити його");
        TEXT.put("Loading...", "Завантаження...");
        TEXT.put("Couldn't load: ", "Не вдалося завантажити: ");
        TEXT.put("No results", "Немає результатів");
        TEXT.put("Recently used", "Нещодавно використані");
        TEXT.put("Search results", "Результати пошуку");
        TEXT.put("Trending now", "Популярне зараз");
        TEXT.put("This app doesn't allow sending GIFs here", "Цей додаток не дозволяє надсилати сюди GIF");
        TEXT.put("This app doesn't allow sending screenshots here", "Цей додаток не дозволяє надсилати сюди знімки екрана");
        TEXT.put("Couldn't load GIF", "Не вдалося завантажити GIF");
        TEXT.put("Couldn't load the sticker", "Не вдалося завантажити стікер");
        TEXT.put("Microphone permission is needed", "Потрібен дозвіл на мікрофон");
        TEXT.put("No internet connection for voice typing", "Немає підключення до інтернету для голосового введення");
        TEXT.put("Listening… tap to pause", "Слухаю… торкніться, щоб призупинити");
        TEXT.put("Paused. Tap to continue", "Призупинено. Торкніться, щоб продовжити");
        TEXT.put("Voice typing failed", "Не вдалося виконати голосове введення");
        TEXT.put("Voice typing isn't available on this device", "Голосове введення недоступне на цьому пристрої");
        TEXT.put("GIF copied — paste it here", "GIF скопійовано — вставте його сюди");
        TEXT.put("Text editing", "Редагування тексту");
        TEXT.put("Shortcuts", "Скорочення");
        TEXT.put("Incognito mode", "Режим інкогніто");
        TEXT.put("Share", "Поділитися");
        TEXT.put("Stickers", "Стікери");
        TEXT.put("My stickers", "Мої стікери");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Утримуйте свій стікер, щоб видалити його");
        TEXT.put("New sticker", "Новий стікер");
        TEXT.put("Type your sticker's words...", "Введіть слова для стікера...");
        TEXT.put("Tap to change color", "Натисніть, щоб змінити колір");
        TEXT.put("My sticker", "Мій стікер");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Утримуйте стікер, щоб видалити його");
        TEXT.put("All stickers", "Усі стікери");
        TEXT.put("This app doesn't allow sending stickers here", "Цей застосунок не дозволяє надсилати стікери тут");
        TEXT.put("Preferences", "Уподобання");
        TEXT.put("Settings", "Налаштування");
        TEXT.put("Emoji", "Емодзі");
        TEXT.put("Clipboard", "Буфер обміну");
        TEXT.put("Classic", "Класика");
        TEXT.put("Smiling", "Усмішки");
        TEXT.put("Love", "Кохання");
        TEXT.put("Hugging", "Обійми");
        TEXT.put("Flexing", "Сила");
        TEXT.put("Animals", "Тварини");
        TEXT.put("Sad", "Сум");
        TEXT.put("Angry", "Злість");
        TEXT.put("Surprised", "Здивування");
        TEXT.put("Shrug", "Знизування плечима");
        TEXT.put("One-handed", "Однією рукою");
        TEXT.put("Resize", "Змінити розмір");
        TEXT.put("Themes", "Теми");
        TEXT.put("Languages", "Мови");
        TEXT.put("Tap + or − to pick the bar's tools", "Торкніться + або −, щоб вибрати інструменти панелі");
        TEXT.put("The bar is full; remove a tool first", "Панель заповнена; спершу приберіть інструмент");
        TEXT.put("Select", "Виділити");
        TEXT.put("Select all", "Виділити все");
        TEXT.put("Copy", "Копіювати");
        TEXT.put("Paste", "Вставити");
    }

    /** Ukrainian for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String uk = TEXT.get(english);
        return uk != null ? uk : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Нещодавно використані",
        "Смайлики та емоції",
        "Люди й тіло",
        "Природа й події",
        "Тварини",
        "Їжа та напої",
        "Подорожі й місця",
        "Символи та прапори"
    };
}
