package com.bbgboard.keyboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The tools of the suggestion bar and of the tools panel the bar's left button opens (as on
 * Gboard): their ids, icons, and which of them sit in the bar.
 */
final class StripTools {
    private StripTools() {}

    static final String SETTINGS = "settings";
    static final String EMOJI = "emoji";
    static final String TEXT_EDIT = "edit";
    static final String CLIPBOARD = "clipboard";
    static final String ONE_HAND = "onehand";
    static final String RESIZE = "resize";
    static final String THEMES = "themes";
    static final String LANGUAGES = "languages";
    static final String GIF = "gif";
    static final String PREFERENCES = "preferences";
    static final String SHORTCUTS = "shortcuts";
    static final String INCOGNITO = "incognito";
    static final String SHARE = "share";
    static final String STICKERS = "stickers";
    static final String TRANSLATE = "translate";

    /** How many tools the bar holds at most. */
    static final int MAX_IN_BAR = 5;
    static final List<String> DEFAULT_BAR = Arrays.asList(CLIPBOARD, SETTINGS);

    /** Every tool, in the order of the panel's tiles. GIF and translation need the internet,
     *  so they exist only in bkey Plus. */
    static List<String> all(boolean gifAvailable) {
        List<String> out = new ArrayList<>(Arrays.asList(
                ONE_HAND, RESIZE, SETTINGS, PREFERENCES, EMOJI, STICKERS, CLIPBOARD, THEMES, LANGUAGES, TEXT_EDIT, SHORTCUTS,
                INCOGNITO, SHARE));
        if (gifAvailable) {
            out.add(GIF);
            out.add(TRANSLATE);
        }
        return out;
    }

    /** The tools panel's order: the user's saved ids that still exist, then any tool not placed
     *  yet (one added in an update) in the default order. */
    static List<String> ordered(List<String> saved, boolean gifAvailable) {
        List<String> known = all(gifAvailable);
        List<String> out = new ArrayList<>();
        for (String id : saved) if (known.contains(id) && !out.contains(id)) out.add(id);
        for (String id : known) if (!out.contains(id)) out.add(id);
        return out;
    }

    /** Share stays in the tools panel only; every other tool can also sit in the bar. */
    static boolean canBeInBar(String id) {
        return !SHARE.equals(id);
    }

    /** Keeps known bar tools only, once each, at most MAX_IN_BAR of them. */
    static List<String> clean(List<String> ids, boolean gifAvailable) {
        List<String> known = all(gifAvailable);
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            if (known.contains(id) && canBeInBar(id) && !out.contains(id) && out.size() < MAX_IN_BAR) out.add(id);
        }
        return out;
    }

    static int iconType(String id) {
        switch (id) {
            case SETTINGS: return ModernIconView.ICON_SETTINGS_GEAR;
            case EMOJI: return ModernIconView.ICON_EMOJI_SMILE;
            case CLIPBOARD: return ModernIconView.ICON_CLIPBOARD_PAD;
            case ONE_HAND: return ModernIconView.ICON_ONE_HAND;
            case RESIZE: return ModernIconView.ICON_RESIZE_HEIGHT;
            case THEMES: return ModernIconView.ICON_PALETTE_BRUSH; // same icon as the Theme row in settings
            case LANGUAGES: return ModernIconView.ICON_GLOBE_LANG;
            case GIF: return ModernIconView.ICON_GIF_BOX;
            case TRANSLATE: return ModernIconView.ICON_TRANSLATE;
            case PREFERENCES: return ModernIconView.ICON_SLIDERS_PREFS; // same sliders as the Preferences row in settings
            case SHORTCUTS: return ModernIconView.ICON_BOLT; // same bolt as the Word shortcuts row in settings
            case INCOGNITO: return ModernIconView.ICON_SHIELD_CHECK;
            case SHARE: return ModernIconView.ICON_SHARE;
            case STICKERS: return ModernIconView.ICON_STICKER;
            default: return ModernIconView.ICON_TEXT_CURSOR;
        }
    }
}
