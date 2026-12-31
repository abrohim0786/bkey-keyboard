package com.bbgboard.keyboard;

import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.annotation.TargetApi;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputContentInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.bumptech.glide.Glide;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BlackBerryImeService extends InputMethodService implements BlackBerryKeyboardView.KeyboardActionListener {

    private KeyboardPreferences keyboardPrefs;
    private SoundController soundController;
    private PredictionEngine predictionEngine;
    private ClipboardRepository clipboardRepo;
    // Latin-to-Bangla composing while the keyboard is in Bangla mode (see BanglaComposer).
    private BanglaComposer banglaComposer;
    // Hindi typed with English letters ("abc → हिन्दी"), the default Hindi layout (see HindiComposer).
    private HindiComposer hindiComposer;
    // True while the settings training field has focus: nothing may be pasted into it.
    private boolean noPasteField = false;
    // Android's keyboard picker is set to bkey's language once per start; later switches update it.
    private boolean subtypeSelected = false;

    /** API 30+ code kept in its own class so older phones never load it. */
    @TargetApi(Build.VERSION_CODES.R)
    private static final class NavBarSpace {
        /** edgeToEdge: Android 15+ with a build that targets it, which draws the keyboard under
         *  the navigation bar. Either way the keys keep clear of a camera cutout at the side
         *  (a phone on its side), whose strip takes the keyboard's own color, as on Gboard. */
        static void reserve(View root, boolean edgeToEdge, java.util.function.IntConsumer navHeight) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets nav = edgeToEdge
                        ? insets.getInsets(android.view.WindowInsets.Type.navigationBars()) : android.graphics.Insets.NONE;
                android.graphics.Insets cut = insets.getInsets(android.view.WindowInsets.Type.displayCutout());
                if (edgeToEdge) navHeight.accept(nav.bottom);
                // The IME's own bar (back / hide-keyboard buttons) is reported as a caption bar:
                // the keyboard clears it fully while those buttons show, and drops when they don't.
                int caption = edgeToEdge ? insets.getInsets(android.view.WindowInsets.Type.captionBar()).bottom : 0;
                // Otherwise 75% of the bar's height, which matches where it sits on Android 14.
                int bottom = Math.max(Math.round(nav.bottom * 0.75f), caption);
                // The same margin on both sides, as Gboard does, so the keys stay centered on the
                // screen when only one side has the camera or the navigation bar.
                int side = Math.max(Math.max(nav.left, cut.left), Math.max(nav.right, cut.right));
                int left = side, right = side;
                if (v.getPaddingLeft() != left || v.getPaddingRight() != right || v.getPaddingBottom() != bottom) {
                    v.setPadding(left, v.getPaddingTop(), right, bottom);
                }
                // Not consumed: the keyboard view still gets the same insets for its own gap.
                return insets;
            });
        }
    }
    // The word that was being typed when the language was switched (null when none).
    private String langSwitchWord = null;

    private boolean typedBeforeLanguageSwitch(String prefix) {
        return langSwitchWord != null && prefix != null && !prefix.isEmpty() && prefix.startsWith(langSwitchWord);
    }

    /** Tells the prediction engine, and the settings screen, which language the keyboard types in. */
    private void syncEngineLanguage() {
        if (predictionEngine == null || keyboardView == null) return;
        String code = keyboardView.getActiveLanguageCode();
        predictionEngine.setActiveLatinLanguage(code);
        predictionEngine.setPartnerLanguage(keyboardPrefs != null ? keyboardPrefs.multilingualPartner(code) : null);
        if (keyboardPrefs != null) keyboardPrefs.setCurrentKeyboardLanguage(code);
        if (KeyboardPreferences.LANG_BN.equals(code)) loadBanglaPhoneticCorrections();
        if (KeyboardPreferences.LANG_HI.equals(code)) loadHindiTransliterator();
    }

    private void loadHindiTransliterator() {
        HindiTransliterator.loadAsync(() -> {
            try {
                return getAssets().open("dict_hi.txt");
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "loadHindiTransliterator()", e);
                return null;
            }
        });
    }

    private HindiComposer hindiComposer() {
        if (hindiComposer == null) hindiComposer = new HindiComposer(this::getCurrentInputConnection);
        return hindiComposer;
    }

    /** Ends any word still being typed in English letters (Bangla phonetic or Hindi), keeping it. */
    private void finishRomanComposing() {
        composer().finish();
        if (hindiComposer != null) hindiComposer.finish();
    }

    /** True when typed letters are Hindi written with English letters (the default Hindi layout). */
    private boolean hindiTranslitActive() {
        return keyboardView != null && keyboardView.isHindi() && keyboardPrefs.getHindiLayout() == 0
                && phoneticFieldOk();
    }

    /** Loads the phonetic correction table for Bangla mode; reloading per switch is cheap. */
    private void loadBanglaPhoneticCorrections() {
        try (java.io.InputStream in = getAssets().open("bn_phonetic_fixes.txt")) {
            PhoneticCorrections.load(in);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "loadBanglaPhoneticCorrections()", e);
        }
    }

    private BanglaComposer composer() {
        if (banglaComposer == null) banglaComposer = new BanglaComposer(this::getCurrentInputConnection);
        return banglaComposer;
    }

    private void finishBanglaComposing() {
        if (banglaComposer != null && banglaComposer.isComposing()) {
            composer().finish();
        }
    }

    /** True when typed letters go through the Latin-to-Bangla phonetic engine instead of plain text. */
    private boolean banglaPhoneticActive() {
        if (keyboardView == null || !keyboardView.isBangla()) return false;
        return phoneticFieldOk();
    }

    private boolean banglaAlphabeticalActive() {
        return keyboardView != null && keyboardView.isBangla()
                && keyboardPrefs.getBanglaLayout() == KeyboardPreferences.BANGLA_LAYOUT_ALPHABETICAL;
    }

    private void syncBanglaVowelMode() {
        if (keyboardView == null) return;
        if (!banglaAlphabeticalActive()) {
            keyboardView.setBanglaAfterConsonant(false);
            return;
        }
        char last = 0;
        if (banglaComposer != null && banglaComposer.isComposing()) {
            last = banglaComposer.lastChar();
        } else {
            InputConnection ic = getCurrentInputConnection();
            CharSequence before = ic != null ? textBefore(ic, 1) : null;
            if (before != null && before.length() > 0) {
                last = before.charAt(before.length() - 1);
            }
        }
        keyboardView.setBanglaAfterConsonant(BanglaAlphabeticalLayout.isBanglaConsonant(last));
    }

    /** A plain text field where letters may be turned into another script (not a password,
     *  email or number field). */
    private boolean phoneticFieldOk() {
        if (passwordFieldActive || numericFieldActive) return false;
        android.view.inputmethod.EditorInfo ei = getCurrentInputEditorInfo();
        if (ei == null) return false;
        int type = ei.inputType;
        if ((type & android.text.InputType.TYPE_MASK_CLASS) != android.text.InputType.TYPE_CLASS_TEXT) return false;
        int v = type & android.text.InputType.TYPE_MASK_VARIATION;
        // Link fields stay allowed: a browser's address bar is also its search box.
        return v != android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            && v != android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            && v != android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            && v != android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            && v != android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
    }
    private ClipboardManager clipboardManager;

    private FrameLayout rootContainer;
    /**
     * The keyboard window's view: the keyboard plus a see-through space above it where picked
     * words fly, as on the BlackBerry keyboard and LatinIME. Only the keyboard takes touches
     * (onComputeInsets), so taps above it reach the app.
     */
    private FrameLayout imeFrame;
    private static final int FLY_SPACE_DP = 110;
    private BlackBerryKeyboardView keyboardView;

    private static final java.util.Set<String> APPEARANCE_PREF_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "theme_mode", "auto_day_theme", "auto_night_theme", "auto_trigger_mode",
            "auto_night_start_minutes", "auto_night_end_minutes",
            "custom_bg_enabled", "custom_bg_dim", "custom_bg_blur", "custom_bg_key_alpha", "custom_bg_version",
            "rgb_led_mode", "rgb_led_palette", "rgb_single_color", "rgb_led_speed",
            "rgb_led_brightness", "rgb_tap_wave", "rgb_swipe_trail", "rgb_auto_battery_saver",
            "fx_turbo_rgb_enabled", "fx_turbo_rgb_sensitivity",
            "fx_gyro_parallax_enabled", "fx_liquid_glass_keys_enabled", "fx_gyro_intensity",
            "fx_particle_style", "fx_particle_intensity",
            "fx_music_sync_enabled", "fx_music_sync_style", "fx_music_sync_sensitivity",
            "theme_follow_system", "keyboard_style", "key_font", "enter_color",
            "key_font_scale", "keyboard_scale", "bottom_space_dp", "suggestion_bar_scale", "suggestion_text_level"));
    /** Settings that change which keys, tabs or buttons the keyboard is built with. */
    private static final java.util.Set<String> RELOAD_VIEW_PREF_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "number_row_enabled", "number_row_for_passwords", "symbol_hints", "letter_symbols", "show_number_hints",
            "words_on_keys", "always_uppercase_keycaps_en", "arabic_indic_digits", "voice_button_enabled",
            "gif_tab_enabled", "sticker_tab_enabled", "clip_chip_enabled", "clip_mail_button",
            "clip_phone_button", "screenshot_clip_enabled"));

    private final Runnable reloadInputViewRunnable = this::reloadInputViewForSettings;

    /** Builds the open keyboard again with the current settings, keeping the field it types in. */
    private void reloadInputViewForSettings() {
        if (keyboardView == null || !isInputViewShown()) return;
        EditorInfo info = getCurrentInputEditorInfo();
        BlackBerryKeyboardView oldView = keyboardView;
        FrameLayout oldRoot = rootContainer;
        View view = onCreateInputView();
        if (oldRoot != null) {
            rootContainer.setPadding(oldRoot.getPaddingLeft(), oldRoot.getPaddingTop(),
                    oldRoot.getPaddingRight(), oldRoot.getPaddingBottom());
        }
        keyboardView.takeBottomGapFrom(oldView);
        keyboardView.showToolsWithoutAnimationOnce();
        if (oldView != null && oldView.isToolbarIdleMode()) keyboardView.setToolbarIdleMode(true);
        setInputView(view);
        view.post(view::requestApplyInsets);
        if (info != null) onStartInputView(info, true);
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener appearanceChangeListener = (sp, key) -> {
        if ("multilingual_pair".equals(key)) {
            // Typing in two languages turned on/off or changed in Settings: applies at once.
            if (keyboardView == null) return;
            keyboardView.post(() -> {
                if (predictionEngine != null && keyboardView != null) {
                    syncEngineLanguage();
                    refreshPredictions();
                }
            });
            return;
        }
        if ("enabled_languages".equals(key) || "hide_emoji_key".equals(key) || "space_swipe_lang_enabled".equals(key)
                || "show_language_switch_key".equals(key)
                || "split_keyboard_mode".equals(key) || "french_layout".equals(key) || "dutch_layout".equals(key)
                || "bangla_layout".equals(key) || "urdu_layout".equals(key) || "hindi_layout".equals(key) || "turkish_layout".equals(key)
                || "czech_layout".equals(key) || "hungarian_layout".equals(key)) {
            // Languages turned on/off or reordered in Settings apply to the open keyboard at once.
            if ("enabled_languages".equals(key)) ImeSubtypes.sync(this, keyboardPrefs.getEnabledLanguages());
            if (keyboardView == null) return;
            keyboardView.post(() -> {
                if (keyboardView == null) return;
                keyboardView.reloadAppearanceFromPrefs();
                keyboardView.requestLayout();
                keyboardView.invalidate();
                if (predictionEngine != null) {
                    syncEngineLanguage();
                    refreshPredictions();
                }
            });
            return;
        }
        if ("clipboard_retention_hours".equals(key)) {
            if (keyboardView != null) keyboardView.post(this::refreshClipboardDrawerList);
            return;
        }
        if ("advanced_voice_typing_enabled".equals(key)) {
            syncAdvancedVoiceTypingPref();
            return;
        }
        if ("frequently_used_emojis_enabled".equals(key)) {
            if (keyboardView == null) return;
            keyboardView.post(() -> {
                refreshEmojiDrawerIfReady();
                refreshQuickEmojiStrip();
            });
            return;
        }
        if ("quick_emoji_strip_enabled".equals(key)) {
            if (keyboardView == null) return;
            keyboardView.post(this::updateQuickEmojiStripVisibility);
            return;
        }
        if ("floating_keyboard_enabled".equals(key)) {
            if (keyboardView == null) return;
            keyboardView.post(this::applyOneHandedMode);
            return;
        }
        if ("clipboard_history_enabled".equals(key)) {
            if (keyboardView == null) return;
            keyboardView.post(this::refreshClipboardDrawerList);
            return;
        }
        if ("one_handed_mode".equals(key)) {
            // Changed in Settings: the open keyboard moves at once (the tool applies it itself).
            if (keyboardView != null) keyboardView.post(this::applyOneHandedMode);
            return;
        }
        if (key != null && RELOAD_VIEW_PREF_KEYS.contains(key)) {
            // Settings that change which keys, tabs or buttons the keyboard has: the open keyboard
            // is built again, as when the screen turns, so the change shows at once.
            if (keyboardView != null) {
                keyboardView.removeCallbacks(reloadInputViewRunnable);
                keyboardView.postDelayed(reloadInputViewRunnable, 120);
            }
            return;
        }
        if (key == null || !APPEARANCE_PREF_KEYS.contains(key)) return;
        if (keyboardView != null) {
            keyboardView.reloadAppearanceFromPrefs();
            keyboardView.invalidate();
            boolean liveRgbTweak = "rgb_led_speed".equals(key) || "rgb_tap_wave".equals(key)
                    || "rgb_led_mode".equals(key) || "rgb_led_palette".equals(key)
                    || "rgb_single_color".equals(key) || "rgb_led_brightness".equals(key)
                    || "rgb_swipe_trail".equals(key) || "rgb_auto_battery_saver".equals(key)
                    || "custom_bg_dim".equals(key) || "custom_bg_blur".equals(key)
                    || "custom_bg_key_alpha".equals(key)
                    || "fx_turbo_rgb_enabled".equals(key) || "fx_turbo_rgb_sensitivity".equals(key)
                    || "fx_gyro_parallax_enabled".equals(key) || "fx_liquid_glass_keys_enabled".equals(key)
                    || "fx_gyro_intensity".equals(key)
                    || "fx_particle_style".equals(key) || "fx_particle_intensity".equals(key)
                    || "fx_music_sync_enabled".equals(key) || "fx_music_sync_style".equals(key)
                    || "fx_music_sync_sensitivity".equals(key);
            if (!liveRgbTweak) {
                try {
                    keyboardView.animate().cancel();
                    keyboardView.setAlpha(0.55f);
                    keyboardView.animate().alpha(1f).setDuration(220).start();
                } catch (Exception ignored) {}
            }
        }
        rebuildDrawersIfThemeChanged();
        // Repaint the area around the keyboard and the one-hand buttons right away.
        applyNavigationBarColor();
        styleOneHandedButtons();
        if (predictionEngine != null) updateLearningPolicy(getCurrentInputEditorInfo());
    };

    private FrameLayout oneHandedSwitchBtn;
    private ModernIconView oneHandedSwitchIcon;
    private FrameLayout oneHandedRestoreBtn;
    // Mic in the clipboard header: shown only when the suggestion-bar mic is turned off.
    private View clipMicHeaderBtn;
    private View clipSettingsHeaderBtn;
    private View clipResizeHeaderBtn;
    private View clipEditHeaderBtn;
    private View clipOverflowHeaderBtn;
    private View clipListFrame;
    private View textEditPanel;
    /** The tools panel's margin at each side, inside its pages. */
    private int toolsSidePad;
    private boolean textEditShowing = false;
    private boolean textEditSelecting = false;
    private TextView textEditSelectBtn;
    // Pad keys that only make sense when the field has text, and Copy, which needs a selection.
    private final List<View> textEditNeedsText = new ArrayList<>();
    private View textEditCopyKey;
    private View textEditCutKey;
    private View privacyDot;
    private TextView privacyText;
    private android.animation.ObjectAnimator privacyPulse;
    private boolean privateFieldNow = false;
    private LinearLayout clipboardDrawerView;
    private LinearLayout quickToolsDrawerView;
    private LinearLayout translateBarView;
    private TextView translateSourceBtn;
    private TextView translateTargetBtn;
    private TextView translateInputTv;
    private TextView translateStatusTv;
    private LinearLayout translateInputRow;
    private LinearLayout translatePickerPanel;
    private TextView translatePickerQueryTv;
    private LinearLayout translatePickerList;
    private android.widget.ScrollView translatePickerScroll;
    private boolean translateBarActive = false;
    private boolean translateLangSearchActive = false;
    private boolean translateLangSearchIsSource = true;
    private final StringBuilder translateLangQuery = new StringBuilder();
    private final StringBuilder translateInputBuilder = new StringBuilder();
    private String translateLastOutput = "";
    private final BkeyTranslateHelper translateHelper = new BkeyTranslateHelper();
    private final Runnable translateDebounceRunnable = this::runLiveTranslation;
    private LinearLayout voiceToolbarView;
    private TextView voiceToolbarStatusTv;
    private TextView voiceToolbarVerbatimBtn;
    private TextView voiceToolbarMinMaxBtn;
    private View voiceToolbarLevelBar;
    private boolean voiceToolbarActive = false;
    private boolean voiceToolbarMinimized = false;
    private LinearLayout fontPickerDrawerView;
    private String lastGlidedWord = null;
    private String lastGlidedCommitText = null;
    private List<String> lastGlidedCandidates = java.util.Collections.emptyList();
    private static final int EDITOR_CONTEXT_NONE = 0;
    private static final int EDITOR_CONTEXT_URL = 1;
    private static final int EDITOR_CONTEXT_EMAIL = 2;
    private static final int EDITOR_CONTEXT_CODE = 3;
    private int activeEditorContext = EDITOR_CONTEXT_NONE;
    private LinearLayout quickEmojiStripView;
    private LinearLayout quickEmojiRow;
    private LinearLayout floatingHandleBar;
    private float floatingDragStartRawX = 0f;
    private float floatingDragStartRawY = 0f;
    private int floatingStartOffsetX = 0;
    private int floatingStartOffsetY = 0;
    private LinearLayout toolsPanelView;
    private boolean toolsEditMode = false;
    private LinearLayout clipsListContainer;
    private TextView clipCountTv;
    private LinearLayout clipHeaderRow;
    private LinearLayout clipNormalHeader;
    private LinearLayout clipMultiHeader;
    private TextView clipMultiCountTv;
    private ModernToggleSwitch clipEnableSwitch;
    private LinearLayout clipUndoBar;
    private TextView clipUndoText;
    private boolean clipMultiSelectMode = false;
    private final java.util.Set<String> clipSelectedTexts = new java.util.LinkedHashSet<>();
    private List<ClipboardRepository.ClipEntry> clipLastDeleted = null;
    private final Runnable clipUndoHideRunnable = () -> {
        if (clipUndoBar != null) clipUndoBar.setVisibility(View.GONE);
        clipLastDeleted = null;
    };
    private LinearLayout clipAddBarView;
    private TextView clipAddTextTv;
    private boolean clipAddActive = false;
    private final StringBuilder clipAddBuilder = new StringBuilder();

    private FrameLayout inlineStrip;
    private HorizontalScrollView inlineStripScroll;
    private LinearLayout inlineStripRow;
    private boolean inlineHasSuggestions = false;
    private int inlineGen = 0;
    // Autofill suggestions that came before the keyboard's views were built (the first time
    // the keyboard opens): shown as soon as the keyboard is up.
    private Object pendingInlineResponse;
    // The app the shown autofill suggestions belong to. They stay when the keyboard closes and
    // come back in that same app: after unlocking a password manager, its new suggestions arrive
    // while its own unlock screen has the keyboard, and are not sent a second time.
    private String inlineOwnerPackage;
    private LinearLayout emojiHeaderRow;
    private ModernIconView emojiBackBtn;
    private int emojiGridCols = 8;
    private int emojiGridCellW = 0;
    private LinearLayout emojiDrawerView;
    private FrameLayout emojiContentFrameView;
    private ScrollView emojiScroll;
    private LinearLayout emojiSectionsHost;
    private GridLayout emojiRecentGrid;
    private TextView emojiRecentEmptyText;
    private final List<View> emojiSectionHeaders = new ArrayList<>();
    private final List<View> emojiTabViews = new ArrayList<>();
    private int activeEmojiCategory = 0;

    private boolean suppressEmojiTabScrollSync = true;
    private TextView emojiAbcBackLabel;
    private TextView kaomojiAbcBackLabel;

    private TextView kaomojiTabView;
    private BkeyKaomojiPanel.Controller kaomojiController;
    private boolean kaomojiPanelShown = false;

    private TextView gifTabView;
    private FrameLayout gifPanel;
    private TextView gifSearchBox;
    private TextView gifSearchClearBtn;
    private LinearLayout gifGrid;
    private ScrollView gifScroll;
    // The clipboard list; it opens at the top every time, like the emoji and GIF panels.
    private ScrollView clipScroll;
    private TextView gifStatusText;
    private boolean gifPanelShown = false;
    private String gifLastQuery = null;
    // Language code ("ar"/"en"/"es") the GIF panel's text was last rendered for, so switching
    // between any two of the three languages (not just Arabic<->not) re-renders it.
    private String gifLastLoadedLangCode = "";

    private boolean gifSearchFocused = false;
    private final StringBuilder gifQueryBuilder = new StringBuilder();
    private FrameLayout gifSearchBar;
    private TextView gifAttributionLabel;
    private TextView gifKlipyPillLabel;
    /** Every "Powered by KLIPY" credit (the GIF tab's and KLIPY's stickers'), for language and theme changes. */
    private final List<LinearLayout> klipyCredits = new ArrayList<>();
    private LinearLayout gifAttributionBar;
    private TextView gifQueryDisplay;
    private LinearLayout gifBarRowView;
    private ModernIconView searchFieldIcon;
    private static final int SEARCH_ROW_DP = 48;
    /** On a phone on its side: a 40dp box, close above its field. */
    private static final int SEARCH_ROW_SIDEWAYS_DP = 42;
    private static final int SEARCH_TOP_BOX_SIDEWAYS_DP = 47;
    private LinearLayout searchFieldRow;
    /** The emoji search's results above its field. */
    /** The box above the fields is at least this tall (its margins included). */
    private static final int SEARCH_TOP_BOX_MIN_DP = 50;
    /** KLIPY's credit inside the field that searches it. */
    private View searchFieldCredit;
    private TextView gifCancelBtnView;
    // Emoji search reuses the GIF search bar above the keyboard: the typed words sit at the
    // start of the bar and the matching emoji scroll beside them, so the emoji grid loses no space.
    private boolean emojiSearchMode = false;
    /** The search bar is being used to write a new sticker (its words go in the same field). */
    private boolean stickerMakeMode = false;
    /** The field is searching KLIPY's stickers (the stickers tab, bkey Plus and Google Play). */
    private boolean klipyStickerSearchMode = false;
    private LinearLayout stickerMakeRow;
    private android.widget.ImageView stickerMakePreview;
    private TextView stickerMakeHint;
    private ModernIconView stickerSaveBtn;
    private int stickerMakeColor;
    private int stickerMakeGen;
    private static final int STICKER_MAKE_ROW_DP = 62;
    private FrameLayout stickerMakeStage;
    /** The preview's height, and the share of the drawn sticker it is shown at: one word shows
     *  as large as each of two lines did in the old, larger preview, and longer words shrink to fit. */
    private static final int STICKER_PREVIEW_DP = 42;
    private static final float STICKER_PREVIEW_SCALE = 0.65f;
    private HorizontalScrollView emojiSearchResultsScroll;
    private LinearLayout emojiSearchResultsRow;
    private final java.util.Map<String, EmojiSearch.Index> emojiSearchIndexes = new java.util.HashMap<>();
    private long lastSpaceTapTime = 0L;
    private boolean numericFieldActive = false;
    // The field asked for no suggestions (code editors, some terminals) or is a raw field that
    // takes key presses (TYPE_NULL, SSH and terminal apps): no suggestions, auto-correct,
    // auto-space, shortcut expansion, double-space period or learning there.
    private boolean noSuggestionsField = false;
    // Words are suggested but never auto-corrected: one-line browser fields that asked for no
    // suggestions (browsers set this on many ordinary boxes) and email fields.
    private boolean autoCorrectBlocked = false;
    private boolean passwordFieldActive = false;
    // The app asked for no learning here (a browser's private/incognito tab does this).
    private boolean noLearningField = false;

    private static final long CLIP_CHIP_MS = 60 * 1000L;
    private static final long SHOT_CHIP_MS = 60 * 1000L;
    private String clipChipText = null;
    private long clipChipTime = 0L;

    private boolean clipChipSensitive = false;
    private final Runnable clipChipExpiry = this::refreshPredictions;

    // Multi-step Undo history stack (up to 120 steps): covers swipe-delete, held backspace,
    // bulk deletions, autocorrections, OCR insertions, and AI writing replacements.
    private static final int MAX_UNDO_STEPS = 120;
    private static final class UndoStep {
        final boolean isAutoCorrect;
        String restoreText;
        String replaceText;
        int cursorAfter;
        int anchor;

        UndoStep(boolean isAutoCorrect, String restoreText, String replaceText, int cursorAfter, int anchor) {
            this.isAutoCorrect = isAutoCorrect;
            this.restoreText = restoreText;
            this.replaceText = replaceText;
            this.cursorAfter = cursorAfter;
            this.anchor = anchor;
        }
    }
    private final java.util.Deque<UndoStep> undoHistory = new java.util.ArrayDeque<>();
    private boolean undoPending = false;
    private int undoCursor = -1;
    private int undoAnchor = -1;
    private long undoRecordTime = 0L;
    private boolean undoImmediate = false;
    // The Undo card appears only once deleting has stopped (finger off the backspace, no more
    // swipe-deletes) for this long, or immediately after autocorrections / replacements.
    private static final long UNDO_CHIP_DELAY_MS = 300L;
    private final Runnable undoChipReveal = this::refreshPredictions;

    private boolean undoChipShowing() {
        return undoPending && !undoHistory.isEmpty()
                && (undoImmediate || SystemClock.uptimeMillis() - undoRecordTime >= UNDO_CHIP_DELAY_MS);
    }

    /** The side slot the Undo card takes next to another card: left, or right for Arabic script. */
    private int undoSideSlot() {
        return keyboardView != null && keyboardView.isRtlScript() ? 2 : 0;
    }

    /**
     * The card that would hold the middle of the bar if Undo weren't showing: {label, type,
     * blocked} for a code (3), screenshot (2) or copied text (4), or null.
     */
    private Object[] waitingChip(InputConnection ic, String prefix) {
        if (prefix == null) return null;
        // While the keyboard's own field is open, only copied text can go there: a code or a
        // screenshot is for the app's field, so it waits until that field is back.
        if (!gifSearchFocused && prefix.isEmpty() && otpChipWins(ic) && fieldIsEmpty(ic)) return new Object[]{currentOtpCode(), 3, false};
        if (!chipPrefixOk(prefix)) return null;
        if (!gifSearchFocused && !numericFieldActive && hasValidShotChip() && chipFieldOk(ic)) {
            return new Object[]{uiText("لصق", "Paste", "Pegar"), 2, !editorAcceptsScreenshot()};
        }
        if (!noPasteField && !numericFieldActive && hasValidClipChip() && chipFieldOk(ic)
                && !(gifSearchFocused && clipChipSensitive)) {
            return new Object[]{clipChipDisplay(clipChipText), 4, false};
        }
        return null;
    }

    private boolean undoAllowed() {
        return keyboardPrefs != null && keyboardPrefs.isUndoAfterDeleteEnabled() && !passwordFieldActive;
    }

    private int cursorNow(InputConnection ic) {
        try {
            android.view.inputmethod.ExtractedText et = ic.getExtractedText(new android.view.inputmethod.ExtractedTextRequest(), 0);
            if (et != null && et.selectionStart >= 0) return et.startOffset + et.selectionStart;
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "cursorNow()", e);
        }
        return -1;
    }

    /** Called right before deleting: cursorBefore is where the deleted text ends. */
    private void recordUndo(String deleted, int cursorBefore) {
        if (!undoAllowed() || deleted == null || deleted.isEmpty() || cursorBefore < 0) return;
        UndoStep top = undoHistory.peekFirst();
        if (undoPending && top != null && !top.isAutoCorrect && cursorBefore == top.cursorAfter
                && SystemClock.uptimeMillis() - undoRecordTime < 900L) {
            top.restoreText = deleted + top.restoreText;
            top.cursorAfter = cursorBefore - deleted.length();
        } else {
            while (undoHistory.size() >= MAX_UNDO_STEPS) undoHistory.removeLast();
            undoHistory.addFirst(new UndoStep(false, deleted, "", cursorBefore - deleted.length(), cursorBefore));
        }
        UndoStep cur = undoHistory.peekFirst();
        undoCursor = cur != null ? cur.cursorAfter : -1;
        undoAnchor = cur != null ? cur.anchor : -1;
        undoPending = !undoHistory.isEmpty();
        undoImmediate = deleted.length() > 1;
        undoRecordTime = SystemClock.uptimeMillis();
    }

    /** Records an autocorrection or replacement so 1-tap Undo appears proactively in the strip. */
    private void recordAutoCorrectUndo(String original, String replacement, int cursorAfter) {
        if (!undoAllowed() || original == null || replacement == null) return;
        while (undoHistory.size() >= MAX_UNDO_STEPS) undoHistory.removeLast();
        undoHistory.addFirst(new UndoStep(true, original, replacement, cursorAfter, cursorAfter));
        undoCursor = cursorAfter;
        undoAnchor = cursorAfter;
        undoPending = true;
        undoImmediate = true;
        undoRecordTime = SystemClock.uptimeMillis();
    }

    private void clearUndo() {
        if (!undoPending && undoHistory.isEmpty()) return;
        undoPending = false;
        undoImmediate = false;
        uiHandler.removeCallbacks(undoChipReveal);
        undoHistory.clear();
        undoCursor = -1;
        undoAnchor = -1;
        refreshPredictions();
    }

    private boolean hasValidClipChip() {
        return clipChipText != null
                && keyboardPrefs != null && keyboardPrefs.isClipChipEnabled()
                && !keyboardPrefs.isIncognitoMode()
                && !passwordFieldActive
                && !noLearningField
                && (SystemClock.elapsedRealtime() - clipChipTime) < CLIP_CHIP_MS;
    }

    private boolean screenshotChipActive = false;
    private long screenshotChipTime = 0L;

    private boolean hasValidShotChip() {
        return screenshotChipActive
                && keyboardPrefs != null && keyboardPrefs.isScreenshotClipEnabled()
                && keyboardPrefs.isClipChipEnabled()
                && !keyboardPrefs.isIncognitoMode()
                && !passwordFieldActive
                && !noLearningField
                && (SystemClock.elapsedRealtime() - screenshotChipTime) < SHOT_CHIP_MS
                && editorAcceptsScreenshot()
                && ScreenshotClip.exists(this);
    }

    /** True only when the whole field is empty (not just the current word). */
    private boolean fieldIsEmpty(InputConnection ic) {
        if (ic == null) return true;
        CharSequence b = ic.getTextBeforeCursor(1, 0);
        CharSequence a = ic.getTextAfterCursor(1, 0);
        return (b == null || b.length() == 0) && (a == null || a.length() == 0);
    }

    // True from the moment something is copied / a screenshot is taken until the next typed
    // character: in that window the chips skip the "field must be empty" rule.
    private boolean chipsFresh = false;

    /** True when the cursor's own line is empty (nothing before or after it on that line). */
    private boolean lineIsEmpty(InputConnection ic) {
        if (ic == null) return true;
        CharSequence b = ic.getTextBeforeCursor(1, 0);
        CharSequence a = ic.getTextAfterCursor(1, 0);
        boolean beforeOk = b == null || b.length() == 0 || b.charAt(0) == '\n';
        boolean afterOk = a == null || a.length() == 0 || a.charAt(0) == '\n';
        return beforeOk && afterOk;
    }

    /** No word being typed, or, while the chips are fresh, one just closed by a period. */
    private boolean chipPrefixOk(String prefix) {
        return prefix.isEmpty() || (chipsFresh && prefix.endsWith("."));
    }

    private boolean chipFieldOk(InputConnection ic) {
        return chipsFresh || lineIsEmpty(ic);
    }

    private void clearClipChip() {
        screenshotChipActive = false;
        clipChipText = null;
        clipChipSensitive = false;
        uiHandler.removeCallbacks(clipChipExpiry);
    }

    private String clipChipDisplay(String full) {
        if (clipChipSensitive) {
            int len = Math.max(4, Math.min(full.trim().length(), 10));
            StringBuilder dots = new StringBuilder(len);
            for (int i = 0; i < len; i++) dots.append('•');
            return dots.toString();
        }
        String flat = full.replaceAll("\\s+", " ").trim();
        return flat.length() > 40 ? flat.substring(0, 40) + "…" : flat;
    }

    private String lastAutoCorrectOriginal = null;
    private String lastAutoCorrectResult = null;

    private String rejectedAutoCorrectWord = null;

    private boolean hasValidPendingOtp() {
        return currentOtpCode() != null;
    }

    /**
     * The code chip shows unless a screenshot or copied-text chip arrived after the code
     * (whichever is newest takes the single chip slot; the older one returns once it's gone).
     */
    private boolean otpChipWins(InputConnection ic) {
        if (!hasValidPendingOtp()) return false;
        if (numericFieldActive || !chipFieldOk(ic)) return true;
        long otpAge = System.currentTimeMillis() - keyboardPrefs.getPendingWhatsAppOtpTime();
        long now = SystemClock.elapsedRealtime();
        if (hasValidShotChip() && now - screenshotChipTime < otpAge) return false;
        if (hasValidClipChip() && now - clipChipTime < otpAge) return false;
        return true;
    }

    private String currentOtpCode() {
        if (keyboardPrefs != null && keyboardPrefs.isIncognitoMode()) return null;
        return keyboardPrefs != null ? keyboardPrefs.getPendingWhatsAppOtp() : null;
    }

    /** A copied verification code: 4 to 8 digits, nothing else. */
    private static boolean looksLikeCode(String t) {
        return t != null && t.matches("[0-9]{4,8}");
    }

    /**
     * Types a code one character at a time, a moment apart. Forms that give each digit its own
     * box move to the next box after each one; pasting the whole code at once would put all of
     * it in the first box. In a normal single field the result is the same as pasting.
     */
    private void typeCodeOneByOne(final String code) {
        if (code == null || code.isEmpty()) return;
        for (int i = 0; i < code.length(); i++) {
            final char ch = code.charAt(i);
            final boolean last = i == code.length() - 1;
            uiHandler.postDelayed(() -> {
                try {
                    // Re-read every time: the focused box (and its connection) changes as it goes.
                    sendKeyChar(ch);
                    invalidateTextCache();
                    if (last) refreshPredictions();
                } catch (Exception e) {
                    AppLogger.log("BlackBerryImeService", "typeCodeOneByOne()", e);
                }
            }, i * 45L);
        }
    }

    private void clearPendingOtp() {
        if (keyboardPrefs != null) keyboardPrefs.clearPendingWhatsAppOtp();
    }

    private static final String[] EMOJI_CAT_TITLES = new String[]{
        "مستخدم حديثاً",
        "الوجوه والابتسامات",
        "الأيدي والقلوب والأشخاص",
        "الطبيعة والمناسبات",
        "الحيوانات",
        "الطعام والمشروبات",
        "السفر والأشياء",
        "الرموز والأعلام"
    };

    private static final String[] EMOJI_CAT_TITLES_EN = new String[]{
        "Recently used",
        "Smileys & Emotion",
        "People & Body",
        "Nature & Events",
        "Animals",
        "Food & Drink",
        "Travel & Places",
        "Symbols & Flags"
    };

    private static final String[] EMOJI_CAT_TITLES_ES = new String[]{
        "Usados recientemente",
        "Caras y emociones",
        "Personas y cuerpo",
        "Naturaleza y eventos",
        "Animales",
        "Comida y bebida",
        "Viajes y lugares",
        "Símbolos y banderas"
    };

    private String[] emojiCatTitles() {
        if (keyboardView == null) return EMOJI_CAT_TITLES_EN;
        String code = keyboardView.getActiveLanguageCode();
        if (KeyboardPreferences.LANG_AR.equals(code)) return EMOJI_CAT_TITLES;
        if (KeyboardPreferences.LANG_ES.equals(code)) return EMOJI_CAT_TITLES_ES;
        if (KeyboardPreferences.LANG_HI.equals(code)) return HindiUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_UR.equals(code)) return UrduUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_FR.equals(code)) return FrenchUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_ID.equals(code)) return IndonesianUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_PT.equals(code)) return PortugueseUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_PT_BR.equals(code)) return PortugueseUi.EMOJI_CATEGORIES_BRAZIL;
        if (KeyboardPreferences.LANG_BN.equals(code)) return BanglaUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_RU.equals(code)) return RussianUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_DE.equals(code)) return GermanUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_FA.equals(code)) return FarsiUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_TR.equals(code)) return TurkishUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_FIL.equals(code)) return FilipinoUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_IT.equals(code)) return ItalianUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_MS.equals(code)) return MalayUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_PL.equals(code)) return PolishUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_NL.equals(code)) return DutchUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_UK.equals(code)) return UkrainianUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_RO.equals(code)) return RomanianUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_CS.equals(code)) return CzechUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_EN_IN.equals(code)) return EMOJI_CAT_TITLES_EN;
        if (KeyboardPreferences.LANG_CA.equals(code)) return CatalanUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_SV.equals(code)) return SwedishUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_HU.equals(code)) return HungarianUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_SW.equals(code)) return SwahiliUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_EL.equals(code)) return GreekUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_VI.equals(code)) return VietnameseUi.EMOJI_CATEGORIES;
        if (KeyboardPreferences.LANG_HI_LATN.equals(code)) return HinglishUi.EMOJI_CATEGORIES;
        return EMOJI_CAT_TITLES_EN;
    }

    private static final int[] EMOJI_CAT_ICON_TYPES = new int[]{
        ModernIconView.ICON_CLOCK_RECENT,
        ModernIconView.ICON_EMOJI_SMILE,
        ModernIconView.ICON_HEART_OUTLINE,
        ModernIconView.ICON_CRESCENT_MOON,
        ModernIconView.ICON_PAW_PRINT,
        ModernIconView.ICON_CUP_DRINK,
        ModernIconView.ICON_CAR,
        ModernIconView.ICON_WARNING_SIGN
    };

    private static final String[][] EMOJI_CATEGORIES = new String[][]{
        new String[]{},
        new String[]{
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
            "🥲", "☺️", "😊", "😇", "🙂", "🙃", "😉", "😌",
            "😍", "🥰", "😘", "😗", "😙", "😚", "😋", "😛",
            "😝", "😜", "🤪", "🤨", "🧐", "🤓", "😎", "🥸",
            "🤩", "🥳", "😏", "😒", "😞", "😔", "😟", "😕",
            "🫤", "🙁", "☹️", "😣", "😖", "😫", "😩", "🥺",
            "🥹", "😢", "😭", "😮‍💨", "🤥", "🫨", "🙂‍↔️", "🙂‍↕️",
            "😤", "😠", "😡", "🤬", "🤯", "😳", "🥵", "🥶",
            "😱", "😨", "😰", "😥", "😓", "🤗", "🤔", "🤭",
            "🫢", "🫣", "🤫", "🫡", "🫠", "😶", "🫥", "😶‍🌫️",
            "😐", "😑", "😬", "🙄", "😯", "😦", "😧", "😮",
            "😲", "🥱", "😴", "🤤", "😪", "😵", "😵‍💫", "🤐",
            "🥴", "🤢", "🤮", "🤧", "😷", "🤒", "🤕", "🤑",
            "🤠", "😈", "👿", "👹", "👺", "🤡", "💩", "👻",
            "💀", "☠️", "👽", "👾", "🤖", "🎃", "😺", "😸",
            "😹", "😻", "😼", "😽", "🙀", "😿", "😾", "🙈",
            "🙉", "🙊"
        },
        new String[]{
            "❤️", "🩷", "🧡", "💛", "💚", "💙", "🩵", "💜",
            "🖤", "🩶", "🤍", "🤎", "❤️‍🔥", "❤️‍🩹", "💔", "❣️",
            "💕", "💞", "💓", "💗", "💖", "💘", "💝", "💟",
            "💌", "💋", "👍", "👎", "👊", "✊", "🤛", "🤜",
            "👏", "🙌", "🫶", "👐", "🤲", "🤝", "🙏", "✍️",
            "💅", "🤳", "💪", "🦾", "🦿", "🦵", "🦶", "👂",
            "🦻", "👃", "🧠", "🫀", "🫁", "🦷", "🦴", "👀",
            "👁️", "👅", "👄", "🫦", "👌", "🤌", "🤏", "✌️",
            "🤞", "🫰", "🤟", "🤘", "🤙", "👈", "👉", "👆",
            "🖕", "👇", "☝️", "🫵", "👋", "🤚", "🖐️", "✋",
            "🖖", "🫱", "🫲", "🫳", "🫴", "🫷", "🫸", "💯",
            "💢", "💥", "💫", "💦", "💨", "🕳️", "💬", "👁️‍🗨️",
            "🗨️", "🗯️", "💭", "💤", "👶", "🧒", "👦", "👧",
            "🧑", "👱", "👨", "👩", "🧑‍🦰", "🧑‍🦱", "🧑‍🦳", "🧑‍🦲",
            "🧓", "👴", "👵", "🙍", "🙎", "🙅", "🙆", "💁",
            "🙋", "🧏", "🙇", "🤦", "🤷", "🧑‍⚕️", "🧑‍🎓", "🧑‍🏫",
            "🧑‍⚖️", "🧑‍🌾", "🧑‍🍳", "🧑‍🔧", "🧑‍🏭", "🧑‍💼", "🧑‍🔬", "🧑‍💻",
            "🧑‍🎤", "🧑‍🎨", "🧑‍✈️", "🧑‍🚀", "🧑‍🚒", "👮", "🕵️", "💂",
            "👨‍👩‍👧‍👦", "🗣️", "👤", "👥", "🫂", "👣", "🧔", "👳",
            "👲", "🧕", "🤵", "👰", "🤰", "🫃", "🫄", "🤱",
            "🧑‍🍼", "👼", "🎅", "🤶", "🧑‍🎄", "🥷", "👷", "🫅",
            "🤴", "👸", "🦸", "🦹", "🧙", "🧚", "🧛", "🧜",
            "🧝", "🧞", "🧟", "🧌", "💆", "💇", "🚶", "🧍",
            "🧎", "🧑‍🦯", "🧑‍🦼", "🧑‍🦽", "🏃", "💃", "🕺", "🕴️",
            "👯", "🧖", "🧗", "🤺", "🏇", "⛷️", "🏂", "🏌️",
            "🏄", "🚣", "🏊", "⛹️", "🏋️", "🚴", "🚵", "🤸",
            "🤼", "🤽", "🤾", "🤹", "🧘", "🛀", "🛌", "🧑‍🤝‍🧑",
            "👭", "👫", "👬", "💏", "💑"
        },
        new String[]{
            "🌙", "🌚", "🌛", "🌜", "🌡️", "🌝", "🌞", "🌕",
            "🌖", "🌗", "🌘", "🌑", "🌒", "🌓", "🌔", "🌟",
            "⭐", "✨", "⚡", "🔥", "☀️", "🌤️", "⛅", "🌥️",
            "☁️", "🌦️", "🌧️", "⛈️", "🌩️", "🌨️", "❄️", "☃️",
            "⛄", "☄️", "🌬️", "🌀", "🌪️", "🌫️", "🌈", "☔",
            "⛱️", "☂️", "💧", "🌊", "🌍", "🌎", "🌏", "🌐",
            "🪐", "🌠", "🌌", "🕌", "🛕", "🕍", "⛩️", "🕋",
            "⛲", "⛺", "🌁", "🌃", "🏙️", "🌄", "🌅", "🌆",
            "🌇", "🌉", "♨️", "🎠", "🛝", "🎡", "🎢", "💈",
            "🎪", "🚂", "🚃", "🚄", "🚅", "📿", "🤲", "🕯️",
            "🪔", "🎉", "🎊", "🎋", "🎍", "🎎", "🎏", "🎐",
            "🎑", "🧧", "🎈", "🎁", "🎗️", "🎟️", "🎫", "🎂",
            "🎀", "🎄", "🎆", "🎇", "🧨", "🏆", "🥇", "🥈",
            "🥉", "🏅", "🎖️", "👑", "💎", "🔔", "🎵", "🎶",
            "🌴", "🌵", "🌾", "🌿", "☘️", "🍀", "🍁", "🍂",
            "🍃", "🪹", "🪺", "🍄", "🌱", "🌲", "🌳", "🪴",
            "🌸", "💮", "🪷", "🏵️", "🌹", "🥀", "🌺", "🌻",
            "🌼", "🌷", "🪻", "💐", "🏜️", "🏝️", "🏞️", "🏟️",
            "🏛️", "🏗️", "🧱", "🪨", "🪵", "🛖", "🏘️", "🏚️",
            "🏔️", "⛰️", "🌋", "🗻", "🏕️", "🏖️"
        },
        new String[]{
            "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼",
            "🐻‍❄️", "🐨", "🐯", "🦁", "🐮", "🐷", "🐽", "🐸",
            "🐵", "🐒", "🐔", "🐧", "🐦", "🐤", "🐥", "🦆",
            "🦅", "🦉", "🦤", "🪶", "🦇", "🐺", "🐗", "🐴",
            "🫎", "🫏", "🦄", "🐝", "🪱", "🦠", "🐛", "🦋",
            "🐌", "🐞", "🐜", "🪰", "🪲", "🦟", "🦗", "🪳",
            "🕷️", "🕸️", "🦂", "🐢", "🐍", "🦎", "🦖", "🦕",
            "🐙", "🐚", "🪸", "🪼", "🦑", "🦪", "🦐", "🦞",
            "🦀", "🐡", "🐠", "🐟", "🐬", "🦭", "🐳", "🐋",
            "🦈", "🐊", "🐅", "🐆", "🦓", "🦍", "🦧", "🐘",
            "🦣", "🦛", "🦏", "🐪", "🐫", "🦒", "🦘", "🐃",
            "🐂", "🐄", "🐎", "🐖", "🐏", "🐑", "🦙", "🐐",
            "🦌", "🦬", "🐕", "🦮", "🐕‍🦺", "🐩", "🐈", "🐈‍⬛",
            "🐓", "🐣", "🦃", "🦚", "🦜", "🪽", "🐦‍⬛", "🪿",
            "🐦‍🔥", "🦢", "🦩", "🕊️", "🐇", "🦝", "🦨", "🦡",
            "🦫", "🦦", "🦥", "🐁", "🐀", "🐿️", "🦔", "🐾",
            "🐉", "🐲"
        },
        new String[]{
            "☕", "🫖", "🍵", "🧃", "🧉", "🥤", "🧋", "🍶",
            "🍾", "🍺", "🍻", "🥂", "🥃", "🫗", "🍷", "🍸",
            "🍹", "🥛", "🍼", "🍯", "🧊", "🍎", "🍏", "🍐",
            "🍊", "🍋", "🍋‍🟩", "🍌", "🍉", "🍇", "🍓", "🫐",
            "🍈", "🍒", "🍑", "🥭", "🍍", "🥥", "🥝", "🍅",
            "🫒", "🍆", "🥑", "🥦", "🥬", "🥒", "🌶️", "🫑",
            "🌽", "🥕", "🧄", "🧅", "🥔", "🍠", "🍢", "🥐",
            "🥯", "🍞", "🥖", "🫓", "🥨", "🧀", "🥚", "🍳",
            "🧈", "🧂", "🥫", "🥞", "🧇", "🥓", "🥩", "🍗",
            "🍖", "🌭", "🍔", "🍟", "🍕", "🥪", "🥙", "🧆",
            "🌮", "🌯", "🫔", "🥗", "🥘", "🍲", "🫕", "🍝",
            "🍜", "🍛", "🍚", "🍙", "🍘", "🍥", "🥮", "🍡",
            "🍣", "🍤", "🍱", "🥟", "🥠", "🥡", "🍦", "🍧",
            "🍨", "🍩", "🍪", "🎂", "🍰", "🧁", "🥧", "🍫",
            "🍬", "🍭", "🍮", "🍿", "🥜", "🫘", "🌰", "🫚",
            "🫛", "🍄‍🟫", "🥣", "🍴", "🥄", "🔪", "🫙", "🏺",
            "🥢", "🍽️"
        },
        new String[]{
            "🚗", "🚕", "🚙", "🚌", "🚎", "🏎️", "🚓", "🚑",
            "🚒", "🚐", "🛻", "🚚", "🚛", "🚜", "🏍️", "🛵",
            "🦽", "🦼", "🛺", "🚲", "🛴", "🛹", "🛼", "🚏",
            "🛣️", "🛤️", "🛢️", "🚨", "🚥", "🚔", "🚍", "🚘",
            "🚖", "🚆", "🚇", "🚈", "🚊", "🚝", "🚞", "🚋",
            "🚉", "✈️", "🛩️", "🛫", "🛬", "🪂", "💺", "🚀",
            "🛸", "🛎️", "🧳", "🚁", "🚟", "🚠", "🚡", "🛰️",
            "⛵", "🛶", "🚤", "🛳️", "⛴️", "🛥️", "🚢", "⚓",
            "🛟", "⛽", "🛞", "🚦", "🛑", "🚧", "🏠", "🏡",
            "🏢", "🏣", "🏤", "🏥", "🏦", "🏨", "🏩", "🏪",
            "🏫", "🏬", "🏭", "🏯", "🏰", "💒", "🗼", "🗽",
            "⛪", "🗺️", "🗾", "🧭", "📱", "📲", "📞", "📟",
            "📠", "☎️", "💻", "🖥️", "⌨️", "🖨️", "🖱️", "🖲️",
            "💽", "💾", "💿", "📀", "🧮", "🔋", "🪫", "🔌",
            "💡", "🔦", "🏮", "⌚", "⏰", "⏱️", "⏲️", "🕰️",
            "⏳", "⌛", "📡", "📷", "📸", "📹", "📼", "🔍",
            "🔎", "🎥", "🎞️", "📽️", "🎬", "📺", "📻", "🎷",
            "🎺", "🪗", "🎸", "🎹", "🎻", "🪕", "🥁", "🪘",
            "🪇", "🪈", "🎙️", "🎚️", "🎛️", "🎧", "🎤", "🎮",
            "🕹️", "🎰", "🎯", "🪀", "🪁", "🔫", "🎲", "🧩",
            "🧸", "🪅", "🪩", "🪆", "♠️", "♥️", "♦️", "♣️",
            "♟️", "🃏", "🀄", "🎴", "🎭", "🖼️", "🎨", "🧵",
            "🪡", "🧶", "🪢", "⚽", "🏀", "🏈", "⚾", "🥎",
            "🎾", "🥏", "🎳", "🏏", "🏑", "🏒", "🥍", "🏐",
            "🏉", "🎱", "🔮", "🪄", "🏓", "🏸", "🥊", "🥋",
            "🥅", "⛳", "⛸️", "🏹", "🛡️", "🪚", "🎣", "🤿",
            "🎽", "🎿", "🛷", "🥌", "🔑", "🗝️", "🔒", "🔓",
            "🔏", "🔐", "📌", "📍", "📎", "🖇️", "📏", "📐",
            "✂️", "🗃️", "🗄️", "🗑️", "✏️", "✒️", "🖊️", "🖌️",
            "🖍️", "🖋️", "📝", "💼", "📚", "📖", "📒", "📃",
            "📜", "📄", "📰", "🗞️", "📑", "🔖", "🏷️", "🪙",
            "📓", "📔", "📕", "📗", "📘", "📙", "📂", "🗂️",
            "📁", "📅", "📆", "🗒️", "🗓️", "📇", "📈", "📉",
            "📊", "📋", "💰", "💵", "💴", "💶", "💷", "💸",
            "💳", "🧾", "💹", "✉️", "📧", "📨", "📩", "📤",
            "📥", "📦", "📫", "📪", "📬", "📭", "📮", "🗳️",
            "🛠️", "🗡️", "⚔️", "🔧", "🪛", "🔩", "🔨", "🪓",
            "⛏️", "⚒️", "⚙️", "🗜️", "⚖️", "🦯", "🔗", "⛓️‍💥",
            "⛓️", "🪝", "🧰", "🧲", "🪜", "⚗️", "💣", "🪃",
            "🧪", "🧫", "💊", "🩹", "🩼", "💉", "🩸", "🩺",
            "🩻", "🧬", "🔬", "🔭", "🛒", "🚬", "⚰️", "🪦",
            "⚱️", "🧿", "🪬", "🗿", "🪧", "🪪", "🛍️", "🎒",
            "🩴", "👞", "👜", "👝", "👛", "👓", "🕶️", "🥽",
            "🥼", "🦺", "👔", "👕", "👖", "🧣", "🧤", "🧥",
            "🧦", "👗", "👘", "🥻", "🩱", "🩲", "🩳", "👙",
            "👚", "🪭", "👟", "🥾", "🥿", "👠", "👡", "🩰",
            "👢", "🪮", "🧢", "🪖", "⛑️", "💄", "👒", "🎩",
            "🎓", "💍", "🔇", "🔈", "🔉", "🔊", "📢", "📣",
            "📯", "🔕", "🎼", "🌂", "🧹", "🧺", "🧻", "🪣",
            "🛏️", "🛋️", "🚪", "🛗", "🪞", "🪟", "🪑", "🚽",
            "🪠", "🚿", "🛁", "🪤", "🪒", "🧴", "🧷", "🧼",
            "🫧", "🪥", "🧽", "🧯"
        },
        new String[]{
            "✅", "❌", "❎", "➰", "➿", "〽️", "✳️", "✴️",
            "❇️", "❓", "❔", "❗", "〰️", "💱", "❕", "‼️",
            "⁉️", "🏧", "🚮", "🚰", "♿", "🚹", "🚺", "🚻",
            "🚼", "🚾", "🛂", "🛃", "🛄", "🛅", "⚠️", "🚸",
            "⛔", "🚫", "🚳", "🚭", "🚯", "🚱", "🚷", "🔞",
            "☢️", "☣️", "📵", "♻️", "✔️", "➕", "➖", "➗",
            "🟰", "✖️", "💲", "⚕️", "™️", "©️", "®️", "🔴",
            "🟠", "🟡", "🟢", "🔵", "🟣", "⚫", "⚪", "🟥",
            "🟧", "🟨", "🟩", "🟦", "🟪", "🟫", "🟤", "🔺",
            "🔻", "💠", "🔸", "🔹", "🔶", "🔷", "⬛", "⬜",
            "◼️", "◻️", "◾", "◽", "▪️", "▫️", "▶️", "⏸️",
            "⏹️", "⏺️", "⏏️", "🎦", "🔅", "🔆", "📶", "🛜",
            "📳", "📴", "♀️", "♂️", "⚧️", "⏭️", "⏯️", "◀️",
            "⏮️", "🔼", "⏫", "🔽", "⏬", "⏩", "⏪", "🔀",
            "🔁", "🔂", "🔄", "🔃", "⬆️", "⬇️", "⬅️", "➡️",
            "↗️", "↘️", "↙️", "↖️", "↕️", "↔️", "↩️", "↪️",
            "⤴️", "⤵️", "🔙", "🔚", "🔛", "🔜", "🔝", "🛐",
            "⚛️", "🕉️", "☑️", "🔘", "🔳", "🔲", "ℹ️", "🆔",
            "Ⓜ️", "🆗", "🅿️", "🆒", "🆕", "🆖", "🅾️", "🆓",
            "🆙", "🆚", "🆘", "🔤", "🅰️", "🆎", "🅱️", "🆑",
            "🔠", "🔡", "🔢", "🔣", "#️⃣", "*️⃣", "0️⃣", "1️⃣",
            "2️⃣", "3️⃣", "4️⃣", "5️⃣", "6️⃣", "7️⃣", "8️⃣", "9️⃣",
            "🔟", "☪️", "✡️", "☸️", "☮️", "🕎", "🔯", "🪯",
            "♈", "♉", "♊", "♋", "♌", "♍", "♎", "♏",
            "♐", "♑", "♒", "♓", "⛎", "✝️", "☦️", "☯️",
            "♾️", "🔱", "📛", "🔰", "⭕", "⚜️", "🏁", "🚩",
            "🎌", "🏴", "🏳️", "🏳️‍🌈", "🏳️‍⚧️", "🏴‍☠️", "🇸🇦", "🇦🇪",
            "🇰🇼", "🇶🇦", "🇧🇭", "🇴🇲", "🇾🇪", "🇯🇴", "🇮🇶", "🇸🇾",
            "🇱🇧", "🇵🇸", "🇪🇬", "🇸🇩", "🇱🇾", "🇹🇳", "🇩🇿", "🇲🇦",
            "🇲🇷", "🇸🇴", "🇹🇷", "🇮🇷", "🇵🇰", "🇮🇳", "🇺🇸", "🇬🇧",
            "🇫🇷", "🇩🇪", "🇪🇸", "🇮🇹", "🇧🇷", "🇦🇷", "🇨🇳", "🇯🇵",
            "🇰🇷", "🇷🇺", "🇨🇦", "🇦🇺", "🇺🇳", "🇿🇦", "🇳🇬", "🇰🇪",
            "🇪🇹", "🇬🇭", "🇸🇳", "🇨🇮", "🇨🇲", "🇺🇬", "🇹🇿", "🇿🇼",
            "🇮🇩", "🇲🇾", "🇸🇬", "🇹🇭", "🇻🇳", "🇵🇭", "🇧🇩", "🇱🇰",
            "🇳🇵", "🇦🇫", "🇰🇿", "🇺🇿", "🇦🇿", "🇦🇲", "🇬🇪", "🇳🇱",
            "🇧🇪", "🇨🇭", "🇦🇹", "🇸🇪", "🇳🇴", "🇩🇰", "🇫🇮", "🇵🇱",
            "🇵🇹", "🇬🇷", "🇮🇪", "🇨🇿", "🇭🇺", "🇷🇴", "🇺🇦", "🇲🇽",
            "🇨🇱", "🇨🇴", "🇵🇪", "🇻🇪", "🇨🇺", "🇳🇿", "🇦🇨", "🇦🇩",
            "🇦🇬", "🇦🇮", "🇦🇱", "🇦🇴", "🇦🇶", "🇦🇸", "🇦🇼", "🇦🇽",
            "🇧🇦", "🇧🇧", "🇧🇫", "🇧🇬", "🇧🇮", "🇧🇯", "🇧🇱", "🇧🇲",
            "🇧🇳", "🇧🇴", "🇧🇶", "🇧🇸", "🇧🇹", "🇧🇻", "🇧🇼", "🇧🇾",
            "🇧🇿", "🇨🇨", "🇨🇩", "🇨🇫", "🇨🇬", "🇨🇰", "🇨🇵", "🇨🇷",
            "🇨🇻", "🇨🇼", "🇨🇽", "🇨🇾", "🇩🇬", "🇩🇯", "🇩🇲", "🇩🇴",
            "🇪🇦", "🇪🇨", "🇪🇪", "🇪🇭", "🇪🇷", "🇪🇺", "🇫🇯", "🇫🇰",
            "🇫🇲", "🇫🇴", "🇬🇦", "🇬🇩", "🇬🇫", "🇬🇬", "🇬🇮", "🇬🇱",
            "🇬🇲", "🇬🇳", "🇬🇵", "🇬🇶", "🇬🇸", "🇬🇹", "🇬🇺", "🇬🇼",
            "🇬🇾", "🇭🇰", "🇭🇲", "🇭🇳", "🇭🇷", "🇭🇹", "🇮🇨", "🇮🇱",
            "🇮🇲", "🇮🇴", "🇮🇸", "🇯🇪", "🇯🇲", "🇰🇬", "🇰🇭", "🇰🇮",
            "🇰🇲", "🇰🇳", "🇰🇵", "🇰🇾", "🇱🇦", "🇱🇨", "🇱🇮", "🇱🇷",
            "🇱🇸", "🇱🇹", "🇱🇺", "🇱🇻", "🇲🇨", "🇲🇩", "🇲🇪", "🇲🇫",
            "🇲🇬", "🇲🇭", "🇲🇰", "🇲🇱", "🇲🇲", "🇲🇳", "🇲🇴", "🇲🇵",
            "🇲🇶", "🇲🇸", "🇲🇹", "🇲🇺", "🇲🇻", "🇲🇼", "🇲🇿", "🇳🇦",
            "🇳🇨", "🇳🇪", "🇳🇫", "🇳🇮", "🇳🇷", "🇳🇺", "🇵🇦", "🇵🇫",
            "🇵🇬", "🇵🇲", "🇵🇳", "🇵🇷", "🇵🇼", "🇵🇾", "🇷🇪", "🇷🇸",
            "🇷🇼", "🇸🇧", "🇸🇨", "🇸🇭", "🇸🇮", "🇸🇯", "🇸🇰", "🇸🇱",
            "🇸🇲", "🇸🇷", "🇸🇸", "🇸🇹", "🇸🇻", "🇸🇽", "🇸🇿", "🇹🇦",
            "🇹🇨", "🇹🇩", "🇹🇫", "🇹🇬", "🇹🇯", "🇹🇰", "🇹🇱", "🇹🇲",
            "🇹🇴", "🇹🇹", "🇹🇻", "🇹🇼", "🇺🇲", "🇺🇾", "🇻🇦", "🇻🇨",
            "🇻🇬", "🇻🇮", "🇻🇺", "🇼🇫", "🇼🇸", "🇽🇰", "🇾🇹", "🇿🇲",
            "🏴󠁧󠁢󠁥󠁮󠁧󠁿", "🏴󠁧󠁢󠁳󠁣󠁴󠁿", "🏴󠁧󠁢󠁷󠁬󠁳󠁿"
        }
    };

    private static boolean isSensitiveClip(ClipData clip) {
        try {
            android.content.ClipDescription d = clip.getDescription();
            if (d == null) return false;
            android.os.PersistableBundle extras = d.getExtras();
            if (extras == null) return false;
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                if (extras.getBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, false)) return true;
            }
            return extras.getBoolean("android.content.extra.IS_SENSITIVE", false);
        } catch (Exception e) {
            return false;
        }
    }

    private final ClipboardManager.OnPrimaryClipChangedListener clipListener = new ClipboardManager.OnPrimaryClipChangedListener() {
        @Override
        public void onPrimaryClipChanged() {
            // Reading another app's clip can throw (a link to a file we may not open, on older
            // Android); that must never take the keyboard down.
            try {
                handlePrimaryClipChanged();
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "onPrimaryClipChanged()", e);
            }
        }

        private void handlePrimaryClipChanged() {
            if (clipboardManager == null) return;
            ClipData clip = clipboardManager.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0
                    && clip.getDescription() != null
                    && !clip.getDescription().hasMimeType("text/*")
                    && !clip.getDescription().hasMimeType("text/plain")) {
                return;
            }
            boolean sensitive = clip != null && isSensitiveClip(clip);
            if (clip != null && clip.getItemCount() > 0) {
                CharSequence cs = clip.getItemAt(0).coerceToText(BlackBerryImeService.this);
                if (cs != null) {
                    String copiedText = cs.toString().trim();

                    boolean sensitiveLooksLikeCode = sensitive && copiedText.replaceAll("\\s+", "").matches("\\d{4,10}");
                    boolean sensitiveBlocked = sensitive && !sensitiveLooksLikeCode;
                    if (!copiedText.isEmpty() && !keyboardPrefs.isIncognitoMode() && !sensitiveBlocked) {

                        if (!sensitive && keyboardPrefs.isClipboardHistoryEnabled()) {
                            clipboardRepo.addClip(copiedText, false);
                            refreshClipboardDrawerList();
                        }
                        if (keyboardPrefs.isClipChipEnabled()) {
                            screenshotChipActive = false;
                            chipsFresh = true;
                            clipChipText = copiedText;
                            clipChipSensitive = sensitive;
                            clipChipTime = SystemClock.elapsedRealtime();
                            uiHandler.removeCallbacks(clipChipExpiry);
                            uiHandler.postDelayed(clipChipExpiry, CLIP_CHIP_MS + 100L);
                            refreshPredictions();
                            updateInlineStripVisibility();
                        }
                    }
                }
            }
        }
    };

    @Override
    public void onCreate() {
        setTheme(R.style.ImeTheme);
        super.onCreate();
        AppLogger.init(this);
        // Glide's default on-disk cache is 250 MB, which GIF previews filled to ~90 MB
        // of app cache; 10 MB held too few previews (one page of GIFs and stickers is a few
        // MB), so they downloaded again and showed blank. Cap it before Glide's first use,
        // once per process: a second init
        // tears the first Glide down while its writes are still landing in the same folder,
        // and files it never recorded are then never trimmed.
        try {
            if (!Glide.isInitialized()) {
                Glide.init(this, new com.bumptech.glide.GlideBuilder().setDiskCache(
                        new com.bumptech.glide.load.engine.cache.InternalCacheDiskCacheFactory(
                                this, 60L * 1024 * 1024)));
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onCreate() Glide.init", e);
        }
        activeInstance = this;
        lastOrientation = getResources().getConfiguration().orientation;
        keyboardPrefs = new KeyboardPreferences(this);
        // Once, after the update: empty the picture cache, so files earlier versions left in its
        // folder without a record (never trimmed) go too; it fills again as pictures are shown.
        if (keyboardPrefs.takeImageCacheReset()) {
            ioExecutor.execute(() -> {
                try {
                    Glide.get(this).clearDiskCache();
                } catch (Exception e) {
                    AppLogger.log("BlackBerryImeService", "onCreate() clearDiskCache", e);
                }
            });
        }
        keyboardPrefs.autoSetupLanguagesOnFirstRun(this);
        keyboardPrefs.registerChangeListener(appearanceChangeListener);
        ImeSubtypes.sync(this, keyboardPrefs.getEnabledLanguages());
        soundController = new SoundController(this, keyboardPrefs);

        predictionEngine = new PredictionEngine(this, keyboardPrefs, true);
        predictionEngine.setIdleSave(true);
        predictionEngine.setOnReadyListener(() -> uiHandler.post(this::refreshPredictions));
        watchPhoneDictionary();
        BkeySpellCheckerService.warmUpIfSelected(getApplicationContext());
        clipboardRepo = new ClipboardRepository(this);
        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboardManager != null) {
            clipboardManager.addPrimaryClipChangedListener(clipListener);
        }
    }

    // Words the user added to the phone's dictionary ("Add to dictionary"): the keyboard treats
    // them as real words too, so it never auto-corrects them away.
    private android.database.ContentObserver phoneDictObserver;
    private final Runnable loadPhoneDictRunnable = this::loadPhoneDictionary;

    private void watchPhoneDictionary() {
        loadPhoneDictionary();
        try {
            phoneDictObserver = new android.database.ContentObserver(uiHandler) {
                @Override
                public void onChange(boolean selfChange) {
                    uiHandler.removeCallbacks(loadPhoneDictRunnable);
                    uiHandler.postDelayed(loadPhoneDictRunnable, 250L);
                }
            };
            getContentResolver().registerContentObserver(android.provider.UserDictionary.Words.CONTENT_URI, true, phoneDictObserver);
        } catch (Exception e) {
            phoneDictObserver = null;
        }
    }

    private void loadPhoneDictionary() {
        if (ioExecutor.isShutdown()) return;
        final Context ctx = getApplicationContext();
        final PredictionEngine engine = predictionEngine;
        try {
            ioExecutor.execute(() -> {
                List<String[]> out = new ArrayList<>();
                try (android.database.Cursor c = ctx.getContentResolver().query(android.provider.UserDictionary.Words.CONTENT_URI,
                        new String[]{android.provider.UserDictionary.Words.WORD, android.provider.UserDictionary.Words.LOCALE,
                                android.provider.UserDictionary.Words.SHORTCUT},
                        null, null, null)) {
                    if (c != null) {
                        while (c.moveToNext() && out.size() < 5000) out.add(new String[]{c.getString(0), c.getString(1), c.getString(2)});
                    }
                } catch (Exception e) {
                    // No access to the phone's dictionary: nothing to add.
                }
                if (engine != null) engine.setPhoneDictionary(out);
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // Shutting down.
        }
    }

    @Override
    public void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        if (predictionEngine != null) {
            predictionEngine.flushPendingSaveBlocking();
        }
        if (keyboardPrefs != null) keyboardPrefs.savePendingStats();
        unregisterShotObserver();
        if (phoneDictObserver != null) {
            try { getContentResolver().unregisterContentObserver(phoneDictObserver); } catch (Exception ignored) { }
            phoneDictObserver = null;
        }
        if (keyboardView != null) keyboardView.stopAllFx();
        if (voiceController != null) voiceController.destroy();
        translateHelper.close();
        uiHandler.removeCallbacks(clipChipExpiry);
        predictionExecutor.shutdownNow();
        ioExecutor.shutdown();
        if (soundController != null) soundController.release();
        if (clipboardManager != null) {
            clipboardManager.removePrimaryClipChangedListener(clipListener);
        }
        if (keyboardPrefs != null) keyboardPrefs.unregisterChangeListener(appearanceChangeListener);
        if (activeInstance == this) activeInstance = null;
        super.onDestroy();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_BACKGROUND) {
            releaseReclaimableCaches();
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        releaseReclaimableCaches();
    }

    private void releaseReclaimableCaches() {
        try {
            Glide.get(this).clearMemory();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "releaseReclaimableCaches()", e);
        }
        if (soundController != null) soundController.releaseSounds();
    }

    private static volatile BlackBerryImeService activeInstance;

    static void notifyWhatsAppOtpDetected() {
        BlackBerryImeService instance = activeInstance;
        if (instance == null) return;
        instance.uiHandler.post(() -> {
            instance.refreshPredictions();
            instance.updateInlineStripVisibility();
        });
        // Bring the system suggestions back once the code has expired.
        instance.uiHandler.postDelayed(instance::updateInlineStripVisibility,
                KeyboardPreferences.OTP_VALIDITY_MS + 500);
    }

    @Override
    public View onCreateInputView() {
        stopVoice();   // the new view starts on its keys
        rootContainer = new FrameLayout(this);
        rootContainer.setClipChildren(false);
        rootContainer.setClipToPadding(false);
        rootContainer.setBackgroundColor(Color.parseColor("#111111"));
        rootContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        // Android 15+ draws the keyboard window of a build that targets it under the navigation
        // bar. Older setups keep the keyboard above that bar, so the same space is reserved
        // here and the keyboard sits exactly where it does there; its own bottom gap is
        // computed from the same numbers as before. Nothing changes on other setups.
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            boolean edgeToEdge = android.os.Build.VERSION.SDK_INT >= 35 && getApplicationInfo().targetSdkVersion >= 35;
            // The window reaches into a camera cutout at the side, so its strip there is painted
            // in the keyboard's color instead of showing the app behind (white).
            android.view.Window w = getWindow() != null ? getWindow().getWindow() : null;
            if (w != null) {
                android.view.WindowManager.LayoutParams a = w.getAttributes();
                if (a.layoutInDisplayCutoutMode != android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
                    a.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
                    w.setAttributes(a);
                }
            }
            NavBarSpace.reserve(rootContainer, edgeToEdge, h -> {
                if (navAreaBackground.height != h) {
                    navAreaBackground.height = h;
                    navAreaBackground.invalidateSelf();
                }
            });
        }

        keyboardView = new BlackBerryKeyboardView(this, keyboardPrefs, soundController);
        keyboardView.setKeyboardActionListener(this);
        // The view picks its starting language in its constructor, before it has a listener,
        // so onLanguageChanged() never fires for it: tell the prediction engine here.
        syncEngineLanguage();

        clipboardDrawerView = buildClipboardAndResizeDrawer();
        quickToolsDrawerView = buildQuickToolsDrawer();
        fontPickerDrawerView = buildFontPickerDrawer();
        emojiDrawerView = buildCategorizedEmojiDrawer();
        translateBarView = buildTranslateBar();
        voiceToolbarView = buildVoiceToolbar();
        quickEmojiStripView = buildQuickEmojiStrip();
        floatingHandleBar = buildFloatingHandleBar();
        toolsPanelView = buildToolsPanel();
        updateStripTools();

        rootContainer.addView(keyboardView);
        rootContainer.addView(translateBarView);
        rootContainer.addView(voiceToolbarView);
        rootContainer.addView(quickEmojiStripView);
        rootContainer.addView(floatingHandleBar);
        rootContainer.addView(quickToolsDrawerView);
        rootContainer.addView(fontPickerDrawerView);
        rootContainer.addView(clipboardDrawerView);
        rootContainer.addView(emojiDrawerView);
        refreshQuickEmojiStrip();
        updateQuickEmojiStripVisibility();
        rootContainer.addView(toolsPanelView);
        drawersTheme = keyboardPrefs.getThemeMode();
        drawersPalette = keyboardPrefs.getRgbLedPalette();
        drawersSingleColor = keyboardPrefs.getRgbSingleColor();

        oneHandedSwitchIcon = new ModernIconView(this, ModernIconView.ICON_FORWARD_ARROW, Color.WHITE, Color.parseColor("#33FFFFFF"));
        oneHandedSwitchIcon.setStyle(0.85f, 2.0f);
        oneHandedSwitchBtn = new FrameLayout(this);
        GradientDrawable oneHandedBtnBg = new GradientDrawable();
        oneHandedBtnBg.setShape(GradientDrawable.OVAL);
        oneHandedBtnBg.setColor(Color.parseColor("#33FFFFFF"));
        oneHandedSwitchBtn.setBackground(oneHandedBtnBg);
        FrameLayout.LayoutParams lpOneHandedIcon = new FrameLayout.LayoutParams(dp(22), dp(22));
        lpOneHandedIcon.gravity = Gravity.CENTER;
        oneHandedSwitchBtn.addView(oneHandedSwitchIcon, lpOneHandedIcon);
        oneHandedSwitchBtn.setVisibility(View.GONE);
        oneHandedSwitchBtn.setOnClickListener(v -> {
            int mode = keyboardPrefs.getOneHandedMode();
            keyboardPrefs.setOneHandedMode(mode == 2 ? 1 : 2);
            applyOneHandedMode();
            soundController.playKeyClick();
        });
        FrameLayout.LayoutParams lpOneHandedBtn = new FrameLayout.LayoutParams(dp(40), dp(40));
        rootContainer.addView(oneHandedSwitchBtn, lpOneHandedBtn);

        ModernIconView oneHandedRestoreIcon = new ModernIconView(this, ModernIconView.ICON_EXPAND_CORNERS, Color.WHITE, Color.parseColor("#33FFFFFF"));
        oneHandedRestoreIcon.setStyle(0.85f, 2.0f);
        oneHandedRestoreBtn = new FrameLayout(this);
        GradientDrawable oneHandedRestoreBg = new GradientDrawable();
        oneHandedRestoreBg.setShape(GradientDrawable.OVAL);
        oneHandedRestoreBg.setColor(Color.parseColor("#33FFFFFF"));
        oneHandedRestoreBtn.setBackground(oneHandedRestoreBg);
        FrameLayout.LayoutParams lpRestoreIcon = new FrameLayout.LayoutParams(dp(22), dp(22));
        lpRestoreIcon.gravity = Gravity.CENTER;
        oneHandedRestoreBtn.addView(oneHandedRestoreIcon, lpRestoreIcon);
        oneHandedRestoreBtn.setVisibility(View.GONE);
        oneHandedRestoreBtn.setOnClickListener(v -> {
            keyboardPrefs.setOneHandedMode(0);
            applyOneHandedMode();
            soundController.playKeyClick();
        });
        rootContainer.addView(oneHandedRestoreBtn, new FrameLayout.LayoutParams(dp(40), dp(40)));
        keyboardView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) liftOneHandedButtons();
        });

        // Gboard-style search: a solid bar over the keys with an X, then the field with a magnifier.
        // Emoji search adds a row of matching emoji above the field.
        gifSearchBar = new FrameLayout(this);
        gifSearchBar.setBackgroundColor(sugBarC());
        gifSearchBar.setVisibility(View.GONE);
        LinearLayout searchCol = new LinearLayout(this);
        searchCol.setOrientation(LinearLayout.VERTICAL);
        searchCol.setGravity(Gravity.BOTTOM);
        gifSearchBar.addView(searchCol, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        emojiSearchResultsScroll = new HorizontalScrollView(this);
        emojiSearchResultsScroll.setHorizontalScrollBarEnabled(false);
        emojiSearchResultsScroll.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        emojiSearchResultsRow = new LinearLayout(this);
        emojiSearchResultsRow.setOrientation(LinearLayout.HORIZONTAL);
        emojiSearchResultsRow.setGravity(Gravity.CENTER_VERTICAL);
        emojiSearchResultsRow.setPadding(dp(6), 0, dp(6), 0);
        emojiSearchResultsScroll.addView(emojiSearchResultsRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        emojiSearchResultsScroll.setVisibility(View.GONE);

        // Above every field, a box like the field: the sticker's live preview (a tap changes its
        // color), the emoji found, or the first GIFs and stickers found (no box around those).
        stickerMakeRow = new LinearLayout(this);
        stickerMakeRow.setOrientation(LinearLayout.VERTICAL);
        stickerMakeRow.setGravity(Gravity.CENTER);
        stickerMakePreview = new android.widget.ImageView(this);
        stickerMakePreview.setScaleType(android.widget.ImageView.ScaleType.MATRIX);
        // Laid out again (one-handed mode, a new height on its side): the sticker is placed again.
        stickerMakePreview.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) placeStickerPreview();
        });
        stickerMakePreview.setOnClickListener(v -> {
            soundController.playKeyClick();
            stickerMakeColor = (stickerMakeColor + 1) % StickerRenderer.colorCount();
            refreshStickerMakePreview();
        });
        // The preview sits in a field like the one under it (same color and corners), from the
        // X's left edge to the field's right edge. The sticker is drawn without its clear margin,
        // so it fills the preview's height.
        stickerMakeRow.setBackground(gifFloatingPillBg());
        // The sticker in the middle, the short hint beside it at the start (left, or right in
        // Arabic, Persian and Urdu), so the hint takes no row of its own.
        stickerMakeStage = new FrameLayout(this);
        stickerMakeStage.addView(stickerMakePreview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        stickerMakeHint = new TextView(this);
        stickerMakeHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        stickerMakeHint.setMaxLines(1);
        stickerMakeHint.setEllipsize(android.text.TextUtils.TruncateAt.END);
        stickerMakeHint.setIncludeFontPadding(false);
        FrameLayout.LayoutParams lpHint = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL);
        lpHint.setMarginStart(dp(10));
        stickerMakeStage.addView(stickerMakeHint, lpHint);
        LinearLayout.LayoutParams lpStage = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(STICKER_PREVIEW_DP));
        lpStage.topMargin = dp(5);
        stickerMakeRow.addView(stickerMakeStage, lpStage);
        stickerMakeRow.addView(emojiSearchResultsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (BuildConfig.GIF_ENABLED) {
            stickerMakeRow.addView(buildSearchStrip(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        LinearLayout.LayoutParams lpMakeRow = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(STICKER_MAKE_ROW_DP - 10));
        // Its left edge lines up with the X's square under it.
        lpMakeRow.setMargins(dp(6) + (dp(40) - dp(33)) / 2, dp(8), dp(10), dp(2));
        searchCol.addView(stickerMakeRow, lpMakeRow);

        LinearLayout searchRow = new LinearLayout(this);
        searchFieldRow = searchRow;
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(6), 0, dp(10), 0);
        searchCol.addView(searchRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(SEARCH_ROW_DP)));

        TextView gifCancelBtn = new TextView(this);
        gifCancelBtn.setText("✕");
        gifCancelBtn.setTextColor(labelC());
        gifCancelBtnView = gifCancelBtn;
        gifCancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        gifCancelBtn.setGravity(Gravity.CENTER);
        gifCancelBtn.setContentDescription("Close");
        gifCancelBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            gifQueryBuilder.setLength(0);
            closeGifSearchKeyboard(true);
        });
        gifCancelBtn.setBackground(cancelBtnBg());
        searchRow.addView(gifCancelBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout gifBarRow = new LinearLayout(this);
        gifBarRow.setOrientation(LinearLayout.HORIZONTAL);
        gifBarRow.setGravity(Gravity.CENTER_VERTICAL);
        gifBarRow.setBackground(gifFloatingPillBg());
        gifBarRowView = gifBarRow;
        LinearLayout.LayoutParams lpField = new LinearLayout.LayoutParams(0, dp(36), 1f);
        lpField.leftMargin = dp(4);
        searchRow.addView(gifBarRow, lpField);

        gifQueryDisplay = new TextView(this);
        gifQueryDisplay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        gifQueryDisplay.setSingleLine(true);
        gifQueryDisplay.setGravity(Gravity.CENTER_VERTICAL);
        gifQueryDisplay.setEllipsize(android.text.TextUtils.TruncateAt.START);
        gifQueryDisplay.setPadding(dp(14), 0, dp(6), 0);
        gifBarRow.addView(gifQueryDisplay, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        if (BuildConfig.GIF_ENABLED) {
            searchFieldCredit = buildKlipyCredit();
            LinearLayout.LayoutParams lpCredit = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpCredit.leftMargin = dp(8);
            gifBarRow.addView(searchFieldCredit, lpCredit);
        }

        searchFieldIcon = new ModernIconView(this, ModernIconView.ICON_SEARCH, labelC(), Color.TRANSPARENT);
        searchFieldIcon.setStyle(0.9f, 1.7f);
        // In the GIF and sticker search the magnifier searches, like Enter (the emoji search
        // shows its results while typing, so there it is only a sign).
        searchFieldIcon.setContentDescription("Search");
        searchFieldIcon.setOnClickListener(v -> {
            if (emojiSearchMode || stickerMakeMode) return;
            soundController.playKeyClick();
            closeGifSearchKeyboard(true);
        });
        LinearLayout.LayoutParams lpMag = new LinearLayout.LayoutParams(dp(29), dp(29));
        lpMag.rightMargin = dp(10);
        gifBarRow.addView(searchFieldIcon, lpMag);

        // Writing a sticker: a check at the field's end saves it (Enter does too).
        stickerSaveBtn = new ModernIconView(this, ModernIconView.ICON_CHECK, labelC(), Color.TRANSPARENT);
        stickerSaveBtn.setStyle(0.9f, 1.7f);
        stickerSaveBtn.setVisibility(View.GONE);
        stickerSaveBtn.setContentDescription("Save");
        stickerSaveBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            closeGifSearchKeyboard(true);
        });
        LinearLayout.LayoutParams lpSave = new LinearLayout.LayoutParams(dp(33), dp(33));
        lpSave.rightMargin = dp(8);
        gifBarRow.addView(stickerSaveBtn, lpSave);

        FrameLayout.LayoutParams lpGifBar = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(SEARCH_ROW_DP));
        lpGifBar.gravity = Gravity.TOP;
        rootContainer.addView(gifSearchBar, lpGifBar);

        showKeyboardMain();
        refreshPredictions();
        applyNavigationBarColor();
        applyOneHandedMode();
        imeFrame = new KeyboardFrame(this, flySpacePx());
        imeFrame.setClipChildren(false);
        imeFrame.setClipToPadding(false);
        FrameLayout.LayoutParams lpRoot = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        imeFrame.addView(rootContainer, lpRoot);
        imeFrame.addView(keyboardView.flyingWordLayer(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        imeFrame.addView(keyboardView.keyPreviewLayer(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));
        imeFrame.addView(keyboardView.resizeLayer(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return imeFrame;
    }

    private int drawersTheme = -1;
    private int drawersPalette = -1;
    private int drawersSingleColor = KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR;

    private void rebuildDrawersIfThemeChanged() {
        int theme = keyboardPrefs.getThemeMode();
        int palette = keyboardPrefs.getRgbLedPalette();
        int singleColor = keyboardPrefs.getRgbSingleColor();
        boolean unchanged = theme == drawersTheme
                && (theme != KeyboardPreferences.THEME_NEO_RGB_LED
                || (palette == drawersPalette && singleColor == drawersSingleColor));
        if (rootContainer == null || clipboardDrawerView == null || emojiDrawerView == null || unchanged) return;
        drawersTheme = theme;
        drawersPalette = palette;
        drawersSingleColor = singleColor;
        rootContainer.removeView(clipboardDrawerView);
        rootContainer.removeView(emojiDrawerView);
        if (quickToolsDrawerView != null) rootContainer.removeView(quickToolsDrawerView);
        if (fontPickerDrawerView != null) rootContainer.removeView(fontPickerDrawerView);
        if (translateBarView != null) rootContainer.removeView(translateBarView);
        if (voiceToolbarView != null) rootContainer.removeView(voiceToolbarView);
        if (quickEmojiStripView != null) rootContainer.removeView(quickEmojiStripView);
        if (floatingHandleBar != null) rootContainer.removeView(floatingHandleBar);
        if (toolsPanelView != null) rootContainer.removeView(toolsPanelView);
        clipboardDrawerView = buildClipboardAndResizeDrawer();
        quickToolsDrawerView = buildQuickToolsDrawer();
        fontPickerDrawerView = buildFontPickerDrawer();
        emojiDrawerView = buildCategorizedEmojiDrawer();
        translateBarView = buildTranslateBar();
        voiceToolbarView = buildVoiceToolbar();
        quickEmojiStripView = buildQuickEmojiStrip();
        floatingHandleBar = buildFloatingHandleBar();
        rootContainer.addView(translateBarView);
        rootContainer.addView(voiceToolbarView);
        rootContainer.addView(quickEmojiStripView);
        rootContainer.addView(floatingHandleBar);
        rootContainer.addView(quickToolsDrawerView);
        rootContainer.addView(fontPickerDrawerView);
        rootContainer.addView(clipboardDrawerView);
        rootContainer.addView(emojiDrawerView);
        refreshQuickEmojiStrip();
        updateQuickEmojiStripVisibility();
        toolsPanelView = buildToolsPanel();
        rootContainer.addView(toolsPanelView);
        refreshGifSearchBarColors();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        boolean rotated = lastOrientation != -1 && lastOrientation != newConfig.orientation;
        // Turning the phone keeps the emoji, GIF, sticker or text-face window open, as on Gboard:
        // noted here, before the views are rebuilt for the new screen, and reopened when the
        // field comes back (onStartInputView).
        panelBeforeRotation = rotated ? openEmojiWindowPanel() : PANEL_NONE;
        klipySectionBeforeRotation = stickerKlipySection;
        super.onConfigurationChanged(newConfig);
        if (rotated) {
            orientationJustChanged = true;
        }
        lastOrientation = newConfig.orientation;
        // Day/night switch of the system: re-resolve the theme when "follow system" is on.
        try {
            if (keyboardPrefs != null && keyboardPrefs.themeFollowsSystem() && keyboardView != null) {
                keyboardView.reloadAppearanceFromPrefs();
                keyboardView.invalidate();
                // Dynamic keeps its theme number when the wallpaper colors change: rebuild anyway.
                if (keyboardView.isDynamicTheme()) drawersTheme = -1;
                rebuildDrawersIfThemeChanged();
                applyNavigationBarColor();
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onConfigurationChanged() follow system theme", e);
        }
    }

    /** The main thread's priority while the keyboard shows (the one Android gives the app on screen). */
    private static final int TYPING_PRIORITY = -10;
    private Integer priorityBefore = null;

    /** While the keyboard shows, the letters and their drawing go before the suggestions. */
    private void typingFirst(boolean on) {
        try {
            int tid = android.os.Process.myTid();
            if (on && priorityBefore == null) {
                int now = android.os.Process.getThreadPriority(tid);
                if (now <= TYPING_PRIORITY) return;
                android.os.Process.setThreadPriority(tid, TYPING_PRIORITY);
                priorityBefore = now;
            } else if (!on && priorityBefore != null) {
                android.os.Process.setThreadPriority(tid, priorityBefore);
                priorityBefore = null;
            }
        } catch (RuntimeException e) {
            AppLogger.log("BlackBerryImeService", "typingFirst()", e);
        }
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        typingFirst(true);
        justLearnedWord = null;
        super.onStartInputView(info, restarting);
        if (!restarting) onListenClose();
        if (!subtypeSelected && keyboardView != null) {
            subtypeSelected = true;
            ImeSubtypes.select(this, keyboardView.getActiveLanguageCode());
        }
        // A new field: nothing known about its text yet; the cursor is where the app says.
        textCache.newField(info != null ? info.initialSelStart : -1, info != null ? info.initialSelEnd : -1);
        updateStripTools();
        shownFor = null;   // the words on show belonged to the last field
        if (inlineHasSuggestions) {
            String pkg = info != null ? info.packageName : null;
            if (inlineOwnerPackage == null || !inlineOwnerPackage.equals(pkg)) {
                clearInlineSuggestions();
            } else {
                uiHandler.post(this::updateInlineStripVisibility);
            }
        }
        if (pendingInlineResponse != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            final Object pending = pendingInlineResponse;
            pendingInlineResponse = null;
            uiHandler.post(() -> onInlineSuggestionsResponse((android.view.inputmethod.InlineSuggestionsResponse) pending));
        }
        noPasteField = info != null && "bkey.trainfield".equals(info.privateImeOptions);
        langSwitchWord = null;
        lastLearnedEmail = "";
        clearGlidedWordState();
        clearUndo();
        // A Bangla word left composing (e.g. the app cleared the field after its own Send
        // button) must not come back with the next key.
        if (banglaComposer != null) banglaComposer.finish();
        if (hindiComposer != null) hindiComposer.finish();

        final int reopenPanel = orientationJustChanged ? panelBeforeRotation : PANEL_NONE;
        panelBeforeRotation = PANEL_NONE;
        if (orientationJustChanged) {
            // Just a screen rotation, not a real close/reopen or field switch -- keep
            // whatever layout (symbols vs. alphabet) was already showing.
            orientationJustChanged = false;
        } else if (keyboardView != null) {
            keyboardView.exitSymbolsIfActive();
        }

        if (gifSearchFocused) {
            gifSearchFocused = false;
            fitKeysUnderSearchBar(false);
            emojiSearchMode = false;
            stickerMakeMode = false;
            klipyStickerSearchMode = false;
            applySearchBarMode();
            if (gifSearchBar != null) gifSearchBar.setVisibility(View.GONE);
            closeSearchStrip();
            if (keyboardView != null) {
                ViewGroup.LayoutParams lp = keyboardView.getLayoutParams();
                if (lp instanceof FrameLayout.LayoutParams) {
                    ((FrameLayout.LayoutParams) lp).topMargin = 0;
                    keyboardView.setLayoutParams(lp);
                }
            }
        }
        invalidateTextCache();
        if (info != null) {
            curSelStart = info.initialSelStart;
            curSelEnd = info.initialSelEnd;
        }
        updateLearningPolicy(info);
        try {
            if (keyboardView != null) {
                keyboardView.reloadAppearanceFromPrefs();
                int actionId = info != null ? (info.imeOptions & EditorInfo.IME_MASK_ACTION) : EditorInfo.IME_ACTION_NONE;
                boolean noEnterAction = info != null && (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
                keyboardView.setEnterActionIcon(noEnterAction ? EditorInfo.IME_ACTION_NONE : actionId);
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onStartInputView() appearance/enterIcon", e);
        }

        if (soundController != null) soundController.ensureLoaded();

        // Everything below rebuilds or re-colors views every single time the keyboard is shown
        // again (closing a drawer, switching apps, coming back from background) -- this is the
        // path that runs on EVERY reopen, so any uncaught exception here is exactly what leaves
        // the keyboard window stuck on a blank/black surface with nothing in the error log,
        // since onStartInputView() itself wasn't wrapped before. Each step now fails on its own
        // without taking the rest of the reopen sequence down with it.
        try {
            rebuildDrawersIfThemeChanged();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onStartInputView() rebuildDrawersIfThemeChanged()", e);
        }
        try {
            applyNavigationBarColor();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onStartInputView() applyNavigationBarColor()", e);
        }
        try {
            applyOneHandedMode();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onStartInputView() applyOneHandedMode()", e);
        }
        showKeyboardMain();
        // After the keys are laid out for the new screen, so the window takes its new height.
        if (reopenPanel != PANEL_NONE && keyboardView != null) keyboardView.post(() -> reopenEmojiWindowPanel(reopenPanel));
        try {
            // Reported separately from the resize-corner bug: after closing the keyboard and
            // reopening it in a different app, it has sometimes come back fully black with no
            // keys drawn, until something else forced a fresh frame (the user found that just
            // taking a screenshot "woke" it back up). That points at the same family of issue
            // as the resize corners -- a stale window surface that isn't getting repainted on
            // its own -- just triggered by switching apps/input fields instead of a resize.
            // onStartInputView() is exactly the method that runs every time the keyboard
            // reappears in a (possibly different) app, so nudge a redraw here too.
            forceWindowRepaintAfterResize();
            if (keyboardView != null) keyboardView.invalidate();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onStartInputView() forceWindowRepaintAfterResize()", e);
        }
        try {
            if (!keyboardPrefs.isWhatsAppOtpSuggestEnabled()) {
                keyboardPrefs.clearPendingWhatsAppOtp();
            }
            if (keyboardView != null && keyboardPrefs != null) {
                syncActiveFontBadge();
            }
            syncPrimaryClipboardOnOpen();
            String scannedOcrText = BkeyCameraOcrHelper.consumePendingText();
            if (scannedOcrText != null && !scannedOcrText.isEmpty()) {
                InputConnection ocrIc = getCurrentInputConnection();
                if (ocrIc != null) {
                    ocrIc.commitText(scannedOcrText, 1);
                    int cAfter = cursorNow(ocrIc);
                    if (cAfter >= 0) recordAutoCorrectUndo("", scannedOcrText, cAfter);
                    showKbToast(uiText("تم إدراج النص الممسوح", "Scanned text inserted", "Texto escaneado insertado"));
                }
            }
            refreshPredictions();
            registerShotObserverIfNeeded();
            tryCaptureScreenshotClip(false);
            setExtractViewShown(false);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onStartInputView() tail", e);
        }
    }

    /**
     * Safely syncs the system primary clipboard into local history whenever the keyboard opens,
     * ensuring reliable history across Android 10+ OEMs (Samsung One UI, Vivo, stock Android).
     */
    private void syncPrimaryClipboardOnOpen() {
        try {
            if (clipboardManager == null || clipboardRepo == null || keyboardPrefs == null) return;
            if (keyboardPrefs.isIncognitoMode() || !keyboardPrefs.isClipboardHistoryEnabled()) return;
            if (!clipboardManager.hasPrimaryClip()) return;
            ClipData clip = clipboardManager.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            if (isSensitiveClip(clip)) return;
            if (clip.getDescription() != null
                    && !clip.getDescription().hasMimeType("text/*")
                    && !clip.getDescription().hasMimeType("text/plain")) {
                return;
            }
            CharSequence cs = clip.getItemAt(0).coerceToText(this);
            if (cs == null) return;
            String copied = cs.toString().trim();
            if (!copied.isEmpty()) {
                clipboardRepo.addClip(copied, false);
            }
        } catch (Throwable ignored) {}
    }

    private VoiceInputController voiceController;

    private VoiceInputController voice() {
        if (voiceController == null) {
            voiceController = new VoiceInputController(this, new VoiceInputController.Callback() {
                @Override public void onPartial(String text) {
                    InputConnection ic = getCurrentInputConnection();
                    finishBanglaComposing();
                    if (ic != null) ic.setComposingText(text, 1);
                    updateVoiceToolbarPartial(text);
                }
                @Override public void onResult(String text) {
                    InputConnection ic = getCurrentInputConnection();
                    finishBanglaComposing();
                    String toCommit = text;
                    if (keyboardPrefs != null && keyboardPrefs.isAdvancedVoiceTypingEnabled()) {
                        boolean sentenceStart = isVoiceAtSentenceStart(ic);
                        boolean verbatim = keyboardPrefs.isVoiceVerbatimEnabled();
                        String formatted = BkeyVoiceCleaner.clean(text, sentenceStart, verbatim);
                        if (formatted != null && !formatted.isEmpty()) toCommit = formatted;
                    }
                    if (ic != null) ic.commitText(toCommit + " ", 1);
                    updateVoiceToolbarPartial("");
                    refreshPredictions();
                }
                @Override public void onListeningChanged(boolean listening) {
                    if (keyboardView != null) {
                        keyboardView.setVoiceTypingActive(listening);
                        keyboardView.setVoiceListening(listening);
                    }
                    voiceToolbarActive = listening;
                    if (!listening) {
                        voiceToolbarMinimized = false;
                        InputConnection ic = getCurrentInputConnection();
                        if (ic != null) ic.finishComposingText();
                        voicePausing = false;
                        if (voiceGoOnAfterPause) {
                            voiceGoOnAfterPause = false;
                            uiHandler.post(() -> {
                                if (keyboardView != null && keyboardView.isListenScreenOpen() && !voice().isListening()) onListenMic();
                            });
                        }
                    }
                    refreshVoiceToolbarState();
                    syncKeyboardOverlaysAndMargins();
                }
                @Override public void onError(String message) {
                    if (message != null) showKbToast(voiceText(message));
                }
                @Override public void onLevel(float level) {
                    if (keyboardView != null) keyboardView.setVoiceLevel(level);
                    updateVoiceToolbarLevel(level);
                }
            });
            if (keyboardPrefs != null) {
                voiceController.setAdvancedVoiceTypingEnabled(keyboardPrefs.isAdvancedVoiceTypingEnabled());
            }
        }
        return voiceController;
    }

    private void syncAdvancedVoiceTypingPref() {
        if (voiceController != null && keyboardPrefs != null) {
            voiceController.setAdvancedVoiceTypingEnabled(keyboardPrefs.isAdvancedVoiceTypingEnabled());
        }
    }

    private void refreshEmojiDrawerIfReady() {
        if (emojiDrawerView != null) {
            rebuildEmojiSections();
        }
    }

    private boolean isVoiceAtSentenceStart(InputConnection ic) {
        if (ic == null) return true;
        try {
            CharSequence before = ic.getTextBeforeCursor(32, 0);
            if (before == null) return true;
            String s = before.toString().trim();
            if (s.isEmpty()) return true;
            char last = s.charAt(s.length() - 1);
            return last == '.' || last == '?' || last == '!' || last == '؟' || last == '\n';
        } catch (Exception e) {
            return true;
        }
    }

    @Override
    public void onVoiceInputRequested() {
        // Typing into the keyboard's own search or sticker field: this doesn't reach the app.
        if (gifSearchFocused) return;
        if (passwordFieldActive || numericFieldActive) return;
        if (!VoiceInputController.hasPermission(this)) {

            Intent i = new Intent(this, MicPermissionActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "onVoiceInputRequested()", e);
            }
            return;
        }
        if (!VoiceInputController.isAvailable(this)) {
            showKbToast(voiceText("Voice typing isn't available on this device"));
            return;
        }
        if (keyboardView != null) keyboardView.setVoiceTypingActive(true);
        keyboardView.openListenScreen(
                uiText("أسمعك… اضغط للإيقاف المؤقت", "Listening… tap to pause", "Escuchando… toca para pausar"),
                uiText("متوقف مؤقتاً، اضغط للمتابعة", "Paused. Tap to continue", "En pausa. Toca para continuar"));
        onListenMic();
    }

    /** The mic was tapped to pause: the last words heard are still coming. */
    private boolean voicePausing;
    /** ... and tapped again before they came: listening goes on right after. */
    private boolean voiceGoOnAfterPause;

    @Override
    public void onListenMic() {
        if (!voice().isListening()) {
            voice().toggle(voiceLanguageTag());
        } else if (voicePausing) {
            voiceGoOnAfterPause = !voiceGoOnAfterPause;
            keyboardView.setVoiceListening(voiceGoOnAfterPause);
        } else {
            voicePausing = true;
            keyboardView.setVoiceListening(false);
            voice().toggle(voiceLanguageTag());
        }
    }

    @Override
    public void onListenKey() {
        stopVoice();
    }

    @Override
    public void onListenClose() {
        stopVoice();
        if (keyboardView != null) {
            keyboardView.setVoiceTypingActive(false);
            keyboardView.closeListenScreen();
        }
    }

    /** Ends listening at once; the words heard so far stay in the field. */
    private void stopVoice() {
        voiceGoOnAfterPause = false;
        if (voiceController != null && voiceController.isListening()) voiceController.cancel();
    }

    private String voiceLanguageTag() {
        String voiceLang = keyboardView != null ? keyboardView.getActiveLanguageCode() : KeyboardPreferences.LANG_EN;
        return KeyboardPreferences.LANG_AR.equals(voiceLang) ? "ar-SA"
                : KeyboardPreferences.LANG_ES.equals(voiceLang) ? "es-ES"
                : KeyboardPreferences.LANG_FR.equals(voiceLang) ? "fr-FR"
                : KeyboardPreferences.LANG_HI.equals(voiceLang) ? "hi-IN"
                : KeyboardPreferences.LANG_UR.equals(voiceLang) ? "ur-PK"
                : KeyboardPreferences.LANG_ID.equals(voiceLang) ? "id-ID"
                : KeyboardPreferences.LANG_PT.equals(voiceLang) ? "pt-PT"
                : KeyboardPreferences.LANG_PT_BR.equals(voiceLang) ? "pt-BR"
                : KeyboardPreferences.LANG_BN.equals(voiceLang) ? "bn-BD"
                : KeyboardPreferences.LANG_RU.equals(voiceLang) ? "ru-RU"
                : KeyboardPreferences.LANG_DE.equals(voiceLang) ? "de-DE"
                : KeyboardPreferences.LANG_FA.equals(voiceLang) ? "fa-IR"
                : KeyboardPreferences.LANG_TR.equals(voiceLang) ? "tr-TR"
                : KeyboardPreferences.LANG_FIL.equals(voiceLang) ? "fil-PH"
                : KeyboardPreferences.LANG_IT.equals(voiceLang) ? "it-IT"
                : KeyboardPreferences.LANG_MS.equals(voiceLang) ? "ms-MY"
                : KeyboardPreferences.LANG_PL.equals(voiceLang) ? "pl-PL"
                : KeyboardPreferences.LANG_NL.equals(voiceLang) ? "nl-NL"
                : KeyboardPreferences.LANG_UK.equals(voiceLang) ? "uk-UA"
                : KeyboardPreferences.LANG_RO.equals(voiceLang) ? "ro-RO"
                : KeyboardPreferences.LANG_CS.equals(voiceLang) ? "cs-CZ"
                : KeyboardPreferences.LANG_EN_IN.equals(voiceLang) ? "en-IN"
                : KeyboardPreferences.LANG_CA.equals(voiceLang) ? "ca-ES"
                : KeyboardPreferences.LANG_SV.equals(voiceLang) ? "sv-SE"
                : KeyboardPreferences.LANG_HU.equals(voiceLang) ? "hu-HU"
                : KeyboardPreferences.LANG_SW.equals(voiceLang) ? "sw-KE"
                : KeyboardPreferences.LANG_EL.equals(voiceLang) ? "el-GR"
                : KeyboardPreferences.LANG_VI.equals(voiceLang) ? "vi-VN"
                // Indian English writes Hinglish speech in Latin letters; hi-IN writes Devanagari.
                : KeyboardPreferences.LANG_HI_LATN.equals(voiceLang) ? "en-IN" : "en-US";
    }

    private final ExecutorService predictionExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-predict");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        // The normal priority, as LatinIME's suggestion thread: one step lower and Android runs it
        // with the background work, so on a busy phone the words wait for their turn.
        t.setPriority(Thread.NORM_PRIORITY);
        return t;
    });
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-io");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private volatile int predictionGen = 0;

    // Learning a finished word never blocks typing: it runs on the prediction thread, in order
    // with the suggestion work, instead of waiting on the UI thread for that work to finish.
    private void learnInBackground(String word, String prev, String prev2, boolean arabic) {
        if (predictionEngine == null) return;
        // Decide now, in the field the word was typed in: the queued task can run after focus has
        // already moved on (Enter in a password field), when learning is allowed again.
        if (!predictionEngine.isLearningAllowed() || passwordFieldActive) return;
        final boolean start = arabic || learnedWordAtSentenceStart(word);
        // The word-training box in settings always saves: the user is adding words on purpose,
        // even with "Save new words automatically" turned off.
        final boolean manual = noPasteField;
        justLearnedWord = word;
        justLearnedPrev = prev;
        justLearnedPrev2 = prev2;
        try {
            predictionExecutor.execute(() -> predictionEngine.learnWordAndTransition(word, prev, prev2, arabic, start, manual));
        } catch (java.util.concurrent.RejectedExecutionException e) {
            predictionEngine.learnWordAndTransition(word, prev, prev2, arabic, start, manual);
        }
    }

    /**
     * True when the word just typed begins a sentence (or that can't be told), so its first
     * letter's case isn't counted as how the word is usually written. Also true in fields that
     * capitalize every word (names), where the capital is automatic.
     */
    private boolean learnedWordAtSentenceStart(String word) {
        try {
            if (word == null || word.isEmpty() || !latinCaseLanguage()) return true;
            int caps = fieldCapsFlags();
            if (caps > 0 && (caps & (android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
                    | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)) != 0) return true;
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return true;
            CharSequence cs = textBefore(ic, 90);   // what is kept already: a space asks the app nothing
            if (cs == null) return true;
            return LearnedCase.startsSentence(cs.toString(), word);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "learnedWordAtSentenceStart()", e);
            return true;
        }
    }
    private long lastShotCheckTime = 0L;

    private final TypingTextCache textCache = new TypingTextCache();

    // Lets onStartInputView() tell a real close/reopen (or switching fields) apart from
    // just a screen rotation: the symbols/alphabet layout should reset on the former but
    // stay put on the latter, like other keyboards do.
    private int lastOrientation = -1;
    private boolean orientationJustChanged = false;

    private static final int PANEL_NONE = 0, PANEL_EMOJI = 1, PANEL_GIF = 2, PANEL_STICKER = 3, PANEL_KAOMOJI = 4;
    private int panelBeforeRotation = PANEL_NONE;
    private boolean klipySectionBeforeRotation = true;

    /** Which page of the emoji window is open, or PANEL_NONE when the window is closed. */
    private int openEmojiWindowPanel() {
        if (emojiDrawerView == null || emojiDrawerView.getVisibility() != View.VISIBLE) return PANEL_NONE;
        if (gifPanelShown) return PANEL_GIF;
        if (stickerShown) return PANEL_STICKER;
        if (kaomojiShown) return PANEL_KAOMOJI;
        return PANEL_EMOJI;
    }

    private void reopenEmojiWindowPanel(int panel) {
        if (keyboardView == null || keyboardView.getVisibility() != View.VISIBLE) return;
        onToggleEmoji();
        if (panel == PANEL_GIF && gifToolAvailable() && editorAcceptsGif()) showGifPanel();
        else if (panel == PANEL_STICKER && stickerMime() != null) {
            // The same section of the stickers tab as before the turn.
            stickerKlipySection = klipySectionBeforeRotation;
            showStickerPanel();
        }
        else if (panel == PANEL_KAOMOJI) showKaomojiPanel();
    }

    private static final long CURSOR_SESSION_MS = 600L;
    private int curSelStart = -1;
    private boolean cursorMovedByApp = false;
    private int curSelEnd = -1;
    private long lastCursorStepTime = 0L;
    private boolean cursorRtl = false;

    private void invalidateTextCache() {
        textCache.invalidate();
    }

    /** A commit at the cursor: the known text before it is kept up to date (see TypingTextCache). */
    private void noteCommit(CharSequence text, int newCursorPosition) {
        commitCount++;
        textCache.onCommit(text, newCursorPosition, romanComposing(), SystemClock.uptimeMillis());
    }

    /** The same for a delete next to the cursor. */
    private void noteDelete(int before, int after) {
        commitCount++;
        textCache.onDelete(before, after, romanComposing(), SystemClock.uptimeMillis());
    }

    /** A Bangla or Hindi word is being typed in English letters. */
    private boolean romanComposing() {
        return (banglaComposer != null && banglaComposer.isComposing())
                || (hindiComposer != null && hindiComposer.isComposing());
    }

    private String textBefore90(InputConnection ic) {
        long now = SystemClock.uptimeMillis();
        String c = textCache.get(now);
        if (c != null) {
            scheduleTextCacheCheck();
            return c;
        }
        String s = readTextBefore90(ic);
        textCache.put(s, now);
        return s;
    }

    private static String readTextBefore90(InputConnection ic) {
        CharSequence cs = ic.getTextBeforeCursor(90, 0);
        String s = cs == null ? "" : cs.toString();
        // Apps like Samsung Notes keep a placeholder char (U+FFFC "OBJ") in the text for each
        // inserted image/GIF; treat it as a plain space (same length) so it is never read as a word.
        if (s.indexOf('\uFFFC') >= 0) s = s.replace('\uFFFC', ' ');
        return s;
    }

    // Once typing pauses, the kept text is compared with the field's real text: if they differ,
    // it is dropped, so a wrong copy never outlives the pause.
    private static final long TEXT_CACHE_CHECK_MS = 400L;
    private final Runnable textCacheCheck = () -> {
        try {
            String kept = textCache.get(SystemClock.uptimeMillis());
            InputConnection ic = getCurrentInputConnection();
            if (kept == null || ic == null) return;
            String real = readTextBefore90(ic);
            if (!real.endsWith(kept) && !kept.endsWith(real)) {
                invalidateTextCache();
                refreshPredictions();
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "textCacheCheck", e);
        }
    };

    private void scheduleTextCacheCheck() {
        uiHandler.removeCallbacks(textCacheCheck);
        uiHandler.postDelayed(textCacheCheck, TEXT_CACHE_CHECK_MS);
    }

    private CharSequence textBefore(InputConnection ic, int n) {
        if (n > 90) return ic.getTextBeforeCursor(n, 0);
        String all = textBefore90(ic);
        return all.length() <= n ? all : all.substring(all.length() - n);
    }

    private final class CacheInvalidatingConnection extends InputConnectionWrapper {
        CacheInvalidatingConnection(InputConnection target) { super(target, true); }
        @Override public boolean commitText(CharSequence text, int newCursorPosition) { noteCommit(text, newCursorPosition); return super.commitText(text, newCursorPosition); }
        @Override public boolean deleteSurroundingText(int before, int after) { noteDelete(before, after); return super.deleteSurroundingText(before, after); }
        @Override public boolean deleteSurroundingTextInCodePoints(int before, int after) { invalidateTextCache(); return super.deleteSurroundingTextInCodePoints(before, after); }
        @Override public boolean setComposingText(CharSequence text, int newCursorPosition) { invalidateTextCache(); return super.setComposingText(text, newCursorPosition); }
        @Override public boolean setComposingRegion(int start, int end) { invalidateTextCache(); return super.setComposingRegion(start, end); }
        @Override public boolean finishComposingText() { invalidateTextCache(); return super.finishComposingText(); }
        @Override public boolean setSelection(int start, int end) { invalidateTextCache(); return super.setSelection(start, end); }
        @Override public boolean sendKeyEvent(KeyEvent event) { invalidateTextCache(); return super.sendKeyEvent(event); }
        @Override public boolean performContextMenuAction(int id) { invalidateTextCache(); return super.performContextMenuAction(id); }
        @Override public boolean performEditorAction(int editorAction) { invalidateTextCache(); return super.performEditorAction(editorAction); }

        @Override public boolean commitCompletion(android.view.inputmethod.CompletionInfo text) { invalidateTextCache(); return super.commitCompletion(text); }
        @Override public boolean commitCorrection(android.view.inputmethod.CorrectionInfo correctionInfo) { invalidateTextCache(); return super.commitCorrection(correctionInfo); }
        @Override public boolean commitContent(InputContentInfo inputContentInfo, int flags, Bundle opts) { invalidateTextCache(); return super.commitContent(inputContentInfo, flags, opts); }
    }

    private InputConnection icTarget = null;
    private InputConnection icWrapped = null;

    @Override
    public InputConnection getCurrentInputConnection() {
        InputConnection ic = super.getCurrentInputConnection();
        if (ic == null) {
            icTarget = null;
            icWrapped = null;
            return null;
        }
        if (ic != icTarget) {
            icTarget = ic;
            icWrapped = new CacheInvalidatingConnection(ic);
        }
        return icWrapped;
    }

    @Override
    @TargetApi(Build.VERSION_CODES.R)
    @android.annotation.SuppressLint("RestrictedApi")
    public android.view.inputmethod.InlineSuggestionsRequest onCreateInlineSuggestionsRequest(Bundle uiExtras) {
        try {
            int barH = keyboardView != null ? Math.round(keyboardView.getSuggestionBarHeightPx()) : dp(40);
            if (barH <= 0) barH = dp(40);

            androidx.autofill.inline.v1.InlineSuggestionUi.Style.Builder styleBuilder =
                    androidx.autofill.inline.v1.InlineSuggestionUi.newStyleBuilder();
            if (keyboardView != null) {
                // A drawable resource tinted to the key color, never a drawn bitmap: the system
                // copies this style into the password manager's unlock request, and a large
                // bitmap travels there as a file descriptor, which crashes the browser
                // ("Not allowed to write file descriptors here") when that request is sent.
                int chipTint = keyboardView.isGradientTheme() ? Color.parseColor("#3B3C7E")
                        : keyboardView.isNeoRgbLedTheme() ? BlackBerryKeyboardView.NEO_RGB_KEY_BG
                        : keyboardView.getKeyBgColor();
                android.graphics.drawable.Icon chipBg = android.graphics.drawable.Icon
                        .createWithResource(this, R.drawable.inline_chip_bg)
                        .setTint(chipTint);
                androidx.autofill.inline.common.ViewStyle chipStyle =
                        new androidx.autofill.inline.common.ViewStyle.Builder()
                                .setBackground(chipBg)
                                .setPadding(dp(12), 0, dp(12), 0)
                                .build();
                int label = keyboardView.getKeyLabelColor();
                androidx.autofill.inline.common.TextViewStyle titleStyle =
                        new androidx.autofill.inline.common.TextViewStyle.Builder()
                                .setTextColor(label)
                                .setTextSize(14f)
                                .build();
                androidx.autofill.inline.common.TextViewStyle subStyle =
                        new androidx.autofill.inline.common.TextViewStyle.Builder()
                                .setTextColor((label & 0x00FFFFFF) | 0xB0000000)
                                .setTextSize(11f)
                                .build();
                styleBuilder.setChipStyle(chipStyle)
                        .setSingleIconChipStyle(chipStyle)
                        .setTitleStyle(titleStyle)
                        .setSubtitleStyle(subStyle);
            } else {
                // The keyboard view isn't built yet: send a dark style anyway so the system
                // doesn't fall back to its default white cards.
                int fbBg, fbText;
                switch (keyboardPrefs.getThemeMode()) {
                    case KeyboardPreferences.THEME_GBOARD_WHITE:
                    case KeyboardPreferences.THEME_SILVER:
                        fbBg = Color.parseColor("#FFFFFF"); fbText = Color.parseColor("#1E293B"); break;
                    case KeyboardPreferences.THEME_MIDNIGHT_SLATE:
                        fbBg = Color.parseColor("#1E293B"); fbText = Color.parseColor("#F8FAFC"); break;
                    case KeyboardPreferences.THEME_FOREST_GREEN:
                        fbBg = Color.parseColor("#1B3126"); fbText = Color.parseColor("#F0FDF4"); break;
                    case KeyboardPreferences.THEME_GRADIENT:
                        fbBg = Color.parseColor("#3B3C7E"); fbText = Color.WHITE; break;
                    case KeyboardPreferences.THEME_NEO_RGB_LED:
                        fbBg = BlackBerryKeyboardView.NEO_RGB_KEY_BG; fbText = Color.WHITE; break;
                    case KeyboardPreferences.THEME_NEO:
                        fbBg = BlackBerryKeyboardView.NEO_KEY_BG; fbText = Color.parseColor("#F8FAFC"); break;
                    case KeyboardPreferences.THEME_DYNAMIC: {
                        int[] dc = DynamicTheme.colors(this, keyboardPrefs.systemIsNight());
                        fbBg = dc[DynamicTheme.KEY]; fbText = dc[DynamicTheme.LABEL]; break;
                    }
                    default:
                        fbBg = Color.parseColor("#313131"); fbText = Color.WHITE;
                }
                androidx.autofill.inline.common.ViewStyle fallbackChip =
                        new androidx.autofill.inline.common.ViewStyle.Builder()
                                .setBackgroundColor(fbBg)
                                .setPadding(dp(12), 0, dp(12), 0)
                                .build();
                androidx.autofill.inline.common.TextViewStyle fallbackTitle =
                        new androidx.autofill.inline.common.TextViewStyle.Builder()
                                .setTextColor(fbText)
                                .setTextSize(14f)
                                .build();
                androidx.autofill.inline.common.TextViewStyle fallbackSub =
                        new androidx.autofill.inline.common.TextViewStyle.Builder()
                                .setTextColor((fbText & 0x00FFFFFF) | 0xB0000000)
                                .setTextSize(11f)
                                .build();
                styleBuilder.setChipStyle(fallbackChip)
                        .setSingleIconChipStyle(fallbackChip)
                        .setTitleStyle(fallbackTitle)
                        .setSubtitleStyle(fallbackSub);
            }
            Bundle styles = androidx.autofill.inline.UiVersions.newStylesBuilder()
                    .addStyle(styleBuilder.build())
                    .build();
            int screenW = getResources().getDisplayMetrics().widthPixels;
            android.util.Size min = new android.util.Size(dp(80), Math.min(barH, dp(30)));
            android.util.Size max = new android.util.Size(screenW, barH);
            android.widget.inline.InlinePresentationSpec spec =
                    new android.widget.inline.InlinePresentationSpec.Builder(min, max).setStyle(styles).build();
            return new android.view.inputmethod.InlineSuggestionsRequest.Builder(
                    java.util.Collections.singletonList(spec)).setMaxSuggestionCount(6).build();
        } catch (Throwable t) {
            AppLogger.log("Autofill", "onCreateInlineSuggestionsRequest()", t);
            return null;
        }
    }

    @Override
    @TargetApi(Build.VERSION_CODES.R)
    public boolean onInlineSuggestionsResponse(android.view.inputmethod.InlineSuggestionsResponse response) {
        if (response == null) return false;
        try {
            List<android.view.inputmethod.InlineSuggestion> list = response.getInlineSuggestions();
            if (rootContainer == null) {
                // The keyboard isn't built yet: keep the newest answer for when it is.
                pendingInlineResponse = (list == null || list.isEmpty()) ? null : response;
                return true;
            }
            ensureInlineStrip();
            if (inlineStrip == null) return false;
            // A password field with text in it keeps the suggestions it got while empty (hidden
            // now), so they come back as soon as it is emptied again; the newer, narrower answer
            // the autofill service sends for the typed text is not used.
            InputConnection pic = getCurrentInputConnection();
            if (passwordFieldActive && inlineHasSuggestions && !fieldIsEmpty(pic)
                    && fieldKey(getCurrentInputEditorInfo()).equals(inlineFieldKey)) {
                updateInlineStripVisibility();
                return true;
            }
            // The autofill service answers again after each letter typed or deleted. In the same
            // field the chips on show stay until the new ones are all ready, and an empty answer
            // clears them after a moment, as in Android's own sample: the bar doesn't blink.
            String fieldNow = fieldKey(getCurrentInputEditorInfo());
            final boolean replace = inlineHasSuggestions && !fieldNow.isEmpty() && fieldNow.equals(inlineFieldKey);
            inlineFieldKey = fieldNow;
            final int gen = ++inlineGen;
            uiHandler.removeCallbacks(clearInlineLater);
            if (!replace) clearInlineChips();
            else uiHandler.postDelayed(clearInlineLater, INLINE_CLEAR_DELAY_MS);
            if (list == null || list.isEmpty()) return true;
            // The autofill service offers passwords here: treat the box as a password field
            // even when the app shows it as plain text, so nothing typed is suggested or learned.
            if (autofillOffersPassword(list)) {
                EditorInfo ei = getCurrentInputEditorInfo();
                String key = fieldKey(ei);
                if (!key.isEmpty() && !key.equals(autofillPasswordField)) {
                    autofillPasswordField = key;
                    updateLearningPolicy(ei);
                    refreshPredictions();
                }
            }
            // Only the password manager's pinned button (the key) is left once typing starts: it
            // must not cover the words, so the bar keeps them, as Gboard does.
            boolean anyUnpinned = false;
            for (android.view.inputmethod.InlineSuggestion s : list) {
                if (!isPinned(s)) { anyUnpinned = true; break; }
            }
            if (!anyUnpinned) return true;
            uiHandler.removeCallbacks(clearInlineLater);
            String pkg = currentEditorPackage();
            if (inlineOwnerPackage == null || !isAutofillServicePackage(pkg)) inlineOwnerPackage = pkg;
            int barH = keyboardView != null ? Math.round(keyboardView.getSuggestionBarHeightPx()) : dp(40);
            if (barH <= 0) barH = dp(40);
            // A little narrower than before and clear of the bar's top and bottom edges (as on
            // Gboard), never below the smallest size asked for in the request.
            int chipH = Math.max(Math.min(barH, dp(30)), barH - dp(12));
            // The logins and codes first, in the order they were sent; the password manager's own
            // button ("Passwords", the key) after them and only as wide as it needs.
            List<android.view.inputmethod.InlineSuggestion> ordered = new ArrayList<>();
            for (android.view.inputmethod.InlineSuggestion s : list) if (!isPinned(s)) ordered.add(s);
            for (android.view.inputmethod.InlineSuggestion s : list) if (isPinned(s)) ordered.add(s);
            int barW = keyboardLayoutWidth();
            final int chipW = inlineChipWidth(inlineStripRight(barW) - inlineStripLeft(barW), ordered.size());
            final View[] chips = new View[ordered.size()], ready = new View[ordered.size()];
            final int[] waiting = {ordered.size()};
            for (int i = 0; i < chips.length; i++) {
                final int slot = i;
                final boolean pinned = isPinned(ordered.get(i));
                android.util.Size size = new android.util.Size(
                        pinned ? ViewGroup.LayoutParams.WRAP_CONTENT : chipW, chipH);
                ordered.get(i).inflate(this, size, getMainExecutor(), view -> {
                    if (gen != inlineGen || inlineStripRow == null) return;
                    if (view != null && !replace) {
                        addInlineChip(chips, slot, view, inlineChipWidth(view, pinned, chipW), chipH);
                    }
                    ready[slot] = view;
                    if (--waiting[0] > 0 || !replace) return;
                    clearInlineChips();
                    for (int k = 0; k < ready.length; k++) {
                        if (ready[k] != null) {
                            addInlineChip(chips, k, ready[k], inlineChipWidth(ready[k], isPinned(ordered.get(k)), chipW), chipH);
                        }
                    }
                });
            }
            return true;
        } catch (Throwable t) {
            AppLogger.log("Autofill", "onInlineSuggestionsResponse()", t);
            return false;
        }
    }

    @TargetApi(Build.VERSION_CODES.R)
    private static boolean isPinned(android.view.inputmethod.InlineSuggestion s) {
        return s.getInfo() != null && s.getInfo().isPinned();
    }

    /** The chips sit between the tools button and the mic, which stay in view and in use. */
    private int inlineStripLeft(int barWidth) {
        return keyboardView == null ? 0 : Math.round(keyboardView.stripToolsLeft(barWidth));
    }

    private int inlineStripRight(int barWidth) {
        return keyboardView == null ? barWidth : Math.round(keyboardView.stripToolsRight(barWidth));
    }

    /** 160dp each, or narrower (never under 110dp) so that the chips fit the room they have. */
    private int inlineChipWidth(int room, int count) {
        int share = (room - dp(4)) / Math.max(1, count) - dp(6);
        return Math.max(dp(110), Math.min(dp(160), share));
    }

    /** The password manager's own button is only as wide as it needs. */
    private static int inlineChipWidth(View chip, boolean pinned, int width) {
        return pinned && chip.getLayoutParams() != null ? chip.getLayoutParams().width : width;
    }

    /** Puts a chip in its own place: they get ready in any order. */
    private void addInlineChip(View[] chips, int slot, View view, int width, int height) {
        int at = 0;
        for (int i = 0; i < slot; i++) if (chips[i] != null) at++;
        chips[slot] = view;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height);
        // A small gap on each side so several chips don't touch.
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        inlineStripRow.addView(view, at, lp);
        inlineHasSuggestions = true;
        updateInlineStripVisibility();
    }

    @TargetApi(Build.VERSION_CODES.R)
    private static boolean autofillOffersPassword(List<android.view.inputmethod.InlineSuggestion> list) {
        for (android.view.inputmethod.InlineSuggestion s : list) {
            android.view.inputmethod.InlineSuggestionInfo info = s.getInfo();
            String[] hints = info == null ? null : info.getAutofillHints();
            if (hints == null) continue;
            for (String h : hints) {
                if (h != null && h.toLowerCase(java.util.Locale.ROOT).contains("password")) return true;
            }
        }
        return false;
    }

    private void ensureInlineStrip() {
        if (rootContainer == null) return;
        if (inlineStrip != null) {
            // The keyboard's views are built again after some changes (theme, folding the
            // phone...): the strip then still sits in the old, no longer shown container.
            if (inlineStrip.getParent() != rootContainer) {
                if (inlineStrip.getParent() instanceof ViewGroup) {
                    ((ViewGroup) inlineStrip.getParent()).removeView(inlineStrip);
                }
                rootContainer.addView(inlineStrip);
            }
            return;
        }
        inlineStrip = new FrameLayout(this);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        inlineStripScroll = hs;
        // On a right-to-left phone too, the first chip is the one in view when some don't fit.
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        hs.setHorizontalScrollBarEnabled(false);
        // The row is at least as wide as the strip, so a few chips sit in the middle; more chips
        // than fit still scroll sideways.
        hs.setFillViewport(true);
        inlineStripRow = new LinearLayout(this);
        inlineStripRow.setOrientation(LinearLayout.HORIZONTAL);
        inlineStripRow.setGravity(Gravity.CENTER);
        inlineStripRow.setPadding(dp(2), 0, dp(2), 0);
        hs.addView(inlineStripRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        inlineStrip.addView(hs, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // The chips are drawn by the system on surfaces of their own, above the keyboard: scrolled
        // ones are clipped to the strip by hand, so they never cover the tools button or the mic.
        hs.setOnScrollChangeListener((v, x, y, oldX, oldY) -> clipInlineChips());
        inlineStripRow.addOnLayoutChangeListener((v, l, tp, rt, b, ol, ot, or, ob) -> clipInlineChips());
        inlineStrip.setVisibility(View.GONE);
        rootContainer.addView(inlineStrip);
    }

    private void clipInlineChips() {
        int from = inlineStripScroll.getScrollX(), to = from + inlineStripScroll.getWidth();
        for (int i = 0; i < inlineStripRow.getChildCount(); i++) {
            View chip = inlineStripRow.getChildAt(i);
            int left = Math.max(0, from - chip.getLeft()), right = Math.min(chip.getWidth(), to - chip.getLeft());
            chip.setClipBounds(new android.graphics.Rect(left, 0, Math.max(left, right), chip.getHeight()));
        }
    }

    private void updateInlineStripVisibility() {
        if (inlineStrip == null || keyboardView == null) return;
        boolean show = inlineHasSuggestions && keyboardView.getVisibility() == View.VISIBLE
                && inlineOwnerPackage != null && inlineOwnerPackage.equals(currentEditorPackage());
        // While a fresh OTP chip is showing, it must not be covered by the system's suggestion.
        if (show && otpChipWins(getCurrentInputConnection()) && fieldIsEmpty(getCurrentInputConnection())) show = false;
        // A password field: the saved logins and "Suggest strong password" are for before typing
        // starts, so they go with the first letter, without waiting for the autofill service.
        if (show && passwordFieldActive && !fieldIsEmpty(getCurrentInputConnection())) show = false;
        if (show) {
            inlineStripScroll.setBackgroundColor(keyboardView.getSuggestionBarColor());
            int barH = Math.round(keyboardView.getSuggestionBarHeightPx());
            if (barH <= 0) barH = dp(40);
            ViewGroup.LayoutParams kbLp = keyboardView.getLayoutParams();
            int w = ViewGroup.LayoutParams.MATCH_PARENT;
            int hGravity = Gravity.NO_GRAVITY;
            if (kbLp instanceof FrameLayout.LayoutParams) {
                w = kbLp.width;
                int g = ((FrameLayout.LayoutParams) kbLp).gravity;
                if (g != Gravity.NO_GRAVITY && g != -1) hGravity = g & Gravity.HORIZONTAL_GRAVITY_MASK;
            }
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, barH);
            lp.topMargin = Math.round(keyboardView.getSuggestionBarTopPx());
            lp.gravity = Gravity.TOP | hGravity;
            inlineStrip.setLayoutParams(lp);
            // The bar's own line under it stays in one piece, below the icons and the chips alike.
            int barW = keyboardLayoutWidth();
            inlineStrip.setPadding(inlineStripLeft(barW), dp(2), barW - inlineStripRight(barW), dp(2));
        }
        inlineStrip.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private String currentEditorPackage() {
        EditorInfo ei = getCurrentInputEditorInfo();
        return ei != null ? ei.packageName : null;
    }

    /** True for the app chosen as the phone's autofill service (Bitwarden, Google...). */
    private boolean isAutofillServicePackage(String pkg) {
        if (pkg == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) try {
            android.view.autofill.AutofillManager afm = getSystemService(android.view.autofill.AutofillManager.class);
            android.content.ComponentName cn = afm != null ? afm.getAutofillServiceComponentName() : null;
            if (cn != null) return pkg.equals(cn.getPackageName());
        } catch (Exception ignored) {
        }
        try {
            String svc = android.provider.Settings.Secure.getString(getContentResolver(), "autofill_service");
            return svc != null && svc.startsWith(pkg + "/");
        } catch (Exception e) {
            return false;
        }
    }

    private static final long INLINE_CLEAR_DELAY_MS = 200L;
    private final Runnable clearInlineLater = this::clearInlineSuggestions;

    private void clearInlineSuggestions() {
        inlineGen++;
        uiHandler.removeCallbacks(clearInlineLater);
        clearInlineChips();
    }

    private void clearInlineChips() {
        inlineHasSuggestions = false;
        if (inlineStripRow != null) {
            inlineStripRow.removeAllViews();
            inlineStripScroll.scrollTo(0, 0);
        }
        updateInlineStripVisibility();
    }

    @Override
    public boolean onEvaluateFullscreenMode() {

        return false;
    }

    /** The keyboard's top as the app last saw it. */
    private int settledTop = 0;

    @Override
    public void onComputeInsets(InputMethodService.Insets outInsets) {
        super.onComputeInsets(outInsets);
        if (!isInputViewShown()) return;
        if (imeFrame != null && rootContainer != null && !isFullscreenMode() && rootContainer.isShown()) {
            // As the BlackBerry keyboard and LatinIME do: the app sees the keyboard's top as the
            // keyboard's edge, and only the keyboard takes touches, not the space above it.
            int[] root = new int[2];
            int[] frame = new int[2];
            rootContainer.getLocationInWindow(root);
            imeFrame.getLocationInWindow(frame);
            int top = root[1];
            // While the resize's bar is dragged the app keeps its place, and moves once it is let go.
            if (keyboardView == null || !keyboardView.isResizeDragging()) settledTop = top;
            else top = settledTop;
            outInsets.contentTopInsets = top;
            outInsets.visibleTopInsets = top;
            outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_REGION;
            // The resize's bar sits above the keyboard, and takes touches too.
            if (keyboardView != null && keyboardView.isResizeDragMode()) top = frame[1];
            outInsets.touchableRegion.set(0, top, frame[0] + imeFrame.getWidth(), frame[1] + imeFrame.getHeight());
            return;
        }
        outInsets.contentTopInsets = outInsets.visibleTopInsets;
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        typingFirst(false);
        finishRomanComposing();
        dismissClipMenu();
        clearUndo();
        // An address typed into a field and left by tapping Next/Login or switching app never
        // got a space or Enter, so it was never saved. Save it now if it is correctly written.
        try {
            if (predictionEngine != null && keyboardView != null && !gifSearchFocused) {
                invalidateTextCache();
                String[] ctx = getTypingContext();
                if (!ctx[0].isEmpty() && ctx[0].indexOf('@') > 0) learnEmailIfValid(ctx[0]);
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onFinishInputView() learnEmail", e);
        }
        if (keyboardView != null) {
            keyboardView.dismissFlyingPopup();

            // A resize left open ends with the size it shows.
            if (keyboardView.isResizeDragMode()) {
                keyboardView.setResizeDragMode(false);
            }

            keyboardView.setEmojiKeySuggestion(null);

            keyboardView.resetShiftState();
            keyboardView.stopAllFx();

            if (!hasValidShotChip()) keyboardView.setScreenshotThumb(null);
        }
        // Closing the keyboard in the app the autofill suggestions belong to clears them, so the
        // system sends fresh ones when it opens again. Closing it elsewhere (the password
        // manager's unlock screen) only hides them: they are for the app the user goes back to.
        String finishingPkg = currentEditorPackage();
        if (inlineOwnerPackage == null || inlineOwnerPackage.equals(finishingPkg)) {
            clearInlineSuggestions();
        } else if (inlineStrip != null) {
            inlineStrip.setVisibility(View.GONE);
        }
        unregisterShotObserver();
        onListenClose();
        invalidateTextCache();
        if (predictionEngine != null) {
            predictionEngine.flushPendingSave();
        }
        keyboardPrefs.savePendingStats();

        resetEmojiAndGifToFirstTab();

        // Sweeps sent-GIF temp files older than the grace window (and enforces the size cap).
        try { GifDownloadCache.dir(this); } catch (Exception ignored) {}

        try {
            Glide.get(this).clearMemory();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onFinishInputView()", e);
        }
        super.onFinishInputView(finishingInput);
    }

    private void resetEmojiAndGifToFirstTab() {
        activeEmojiCategory = 0;
        gifPanelShown = false;
        kaomojiPanelShown = false;
        gifSearchFocused = false;
        translateBarActive = false;
        translateInputBuilder.setLength(0);
        translateLastOutput = "";
        clipAddActive = false;
        clipAddBuilder.setLength(0);
        uiHandler.removeCallbacks(translateDebounceRunnable);
        fitKeysUnderSearchBar(false);
        emojiSearchMode = false;
        stickerMakeMode = false;
        klipyStickerSearchMode = false;
        applySearchBarMode();
        applyNavigationBarColor();
        gifQueryBuilder.setLength(0);
        gifLastQuery = null;
        closeSearchStrip();
        updateGifSearchBoxDisplay(null);
        suppressEmojiTabScrollSync = true;
        if (gifPanel != null) gifPanel.setVisibility(View.GONE);
        if (kaomojiController != null) kaomojiController.root.setVisibility(View.GONE);
        if (emojiContentFrameView != null) emojiContentFrameView.setVisibility(View.VISIBLE);
        if (kaomojiTabView != null) {
            kaomojiTabView.setAlpha(0.60f);
            kaomojiTabView.setBackgroundColor(Color.TRANSPARENT);
        }
        if (gifTabView != null) {
            gifTabView.setAlpha(0.60f);
            gifTabView.setBackgroundColor(Color.TRANSPARENT);
        }
        kaomojiShown = false;
        if (kaomojiPanel != null) kaomojiPanel.setVisibility(View.GONE);
        stickerShown = false;
        stickerKlipySection = true;
        if (stickerPanel != null) stickerPanel.setVisibility(View.GONE);
        if (emojiHeaderRow != null) emojiHeaderRow.setVisibility(View.VISIBLE);
        if (emojiContentFrameView != null) emojiContentFrameView.setVisibility(View.VISIBLE);
        selectEmojiBarTab(false);
        if (gifSearchBar != null) gifSearchBar.setVisibility(View.GONE);
        syncKeyboardOverlaysAndMargins();
        scrollEmojiToStart();
        if (gifScroll != null) gifScroll.scrollTo(0, 0);
        if (!emojiTabViews.isEmpty()) updateEmojiTabHighlight(firstEmojiTab());
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd, int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd);
        // Our own commit landing where expected keeps the text we already know; anything
        // else (a tap elsewhere, the app changing the text) drops it.
        boolean ownCommit = textCache.onSelection(newSelStart, newSelEnd, candidatesStart);
        if (textEditShowing) updateTextEditKeysState();
        // In a password field the autofill suggestions only show while it is empty.
        if (passwordFieldActive && inlineHasSuggestions) updateInlineStripVisibility();
        if (undoPending) {
            boolean collapsed = newSelStart == newSelEnd;
            boolean atUndo = collapsed && newSelStart == undoCursor;
            // Keep undo alive briefly after rapid deletes or chained multi-step undos.
            boolean lateUpdate = collapsed && SystemClock.uptimeMillis() - undoRecordTime < 450L;
            if (!atUndo && !lateUpdate) clearUndo();
        }

        // Decide Bangla composing action: finish on tap-elsewhere first, reset only on
        // external text change when the composing region is gone.
        if (banglaComposer != null && banglaComposer.isComposing()) {
            InputConnection ic = getCurrentInputConnection();
            CharSequence before = textBefore(ic, banglaComposer.composingLength());
            BanglaComposerSelection.Action action = BanglaComposerSelection.decide(
                    true,
                    candidatesStart,
                    candidatesEnd,
                    newSelStart,
                    newSelEnd,
                    banglaComposer.composingLength(),
                    before,
                    banglaComposer.lastRendered());
            if (action == BanglaComposerSelection.Action.FINISH) {
                composer().finish();
            } else if (action == BanglaComposerSelection.Action.RESET) {
                composer().reset();
            }
        }
        // Same for a Hindi word being typed in English letters.
        if (hindiComposer != null && hindiComposer.isComposing()) {
            InputConnection ic = getCurrentInputConnection();
            CharSequence before = textBefore(ic, hindiComposer.composingLength());
            BanglaComposerSelection.Action action = BanglaComposerSelection.decide(
                    true,
                    candidatesStart,
                    candidatesEnd,
                    newSelStart,
                    newSelEnd,
                    hindiComposer.composingLength(),
                    before,
                    hindiComposer.lastRendered());
            if (action == BanglaComposerSelection.Action.FINISH) {
                hindiComposer.finish();
            } else if (action == BanglaComposerSelection.Action.RESET) {
                hindiComposer.reset();
            }
        }

        if (SystemClock.uptimeMillis() - lastCursorStepTime > CURSOR_SESSION_MS) {
            curSelStart = newSelStart;
            curSelEnd = newSelEnd;
        }
        // The app confirming our own typing changes nothing: the predictions were already
        // refreshed when the letter was typed, so they are not worked out (and drawn) twice.
        // (Only when a refresh was asked for after the last commit: a commit that did not ask
        // for one still gets it here, as before.)
        syncBanglaVowelMode();
        if (!ownCommit || refreshedAtCommit != commitCount) refreshPredictions();
    }

    /** Rounded, theme-colored pill with a hairline border: same look as the settings test field. */
    /** The search bar's X: a 33dp square with 12dp corners, coloured like the panels' header buttons, inside its 40dp touch area. */
    private android.graphics.drawable.Drawable cancelBtnBg() {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(headerButtonC());
        d.setCornerRadius(dp(12));
        int in = (dp(40) - dp(33)) / 2;
        return new android.graphics.drawable.InsetDrawable(d, in);
    }

    /** The search field and the box over it (emoji results, KLIPY's credit), like the header buttons. */
    private android.graphics.drawable.Drawable gifFloatingPillBg() {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(headerButtonC());
        d.setCornerRadius(dp(12));
        return d;
    }

    /** Height of the bar of fields over the keys, the same for all of them. */
    private int searchBarHeightPx() {
        // Every field (emoji, GIF and sticker search, a new sticker) opens at the same height,
        // the sticker field's, so moving between them never changes the window's size. The field
        // sits on the keys; what a field has above it (results, the preview) fills up from there.
        return searchRowPx() + searchTopBoxPx();
    }

    /** The sticker preview's row: full height when the screen has room for it above the keys;
     *  shorter on a short screen (a foldable on its side), and left out where even a small one
     *  doesn't fit (a phone on its side), so the keys under the field are never pushed off the bottom. */
    private int stickerMakeRowPx() {
        int full = dp(STICKER_MAKE_ROW_DP);
        if (rootContainer == null || keyboardView == null) return full;
        int kb = keyboardView.naturalHeightPx();
        if (kb <= 0) return full;
        int room = roomAboveKeysPx() - kb - dp(SEARCH_ROW_DP);
        // Too little room for even a small preview: the field alone, over the keys.
        return room < dp(STICKER_MAKE_ROW_MIN_DP) ? 0 : Math.min(full, room);
    }

    private static final int STICKER_MAKE_ROW_MIN_DP = 52;

    /** The height the keyboard and anything over it can take: the screen below the status bar
     *  (the free space above for flying words gives way, see KeyboardFrame). The keyboard's own
     *  window is only as tall as what it shows, so it can't be asked. */
    private int roomAboveKeysPx() {
        return usableScreenHeightPx() - (rootContainer != null ? rootContainer.getPaddingTop() : 0);
    }

    /** The screen's height between the status bar and the navigation bar, on the screen the
     *  keyboard is on: asked of the keyboard's own window, so a foldable's outer screen isn't
     *  measured as its larger inner one. */
    private int usableScreenHeightPx() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.view.Window w = getWindow() != null ? getWindow().getWindow() : null;
                android.view.WindowManager wm = w != null ? w.getWindowManager() : getSystemService(android.view.WindowManager.class);
                android.view.WindowMetrics m = wm.getCurrentWindowMetrics();
                android.view.WindowInsets in = m.getWindowInsets();
                // The bars count even while an app hides them: the keyboard's window stays clear
                // of them, so the room is never counted larger than it is.
                int h = m.getBounds().height()
                        - in.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars()).top
                        - in.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars()).bottom;
                return Math.min(h, getResources().getDisplayMetrics().heightPixels);
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "usableScreenHeightPx()", e);
            }
        }
        return getResources().getDisplayMetrics().heightPixels;
    }

    /** The free space kept above the keys for picked words to fly through: 110dp, or a quarter
     *  of a short screen (a small phone on its side), which needs the room for the keyboard. */
    private int flySpacePx() {
        return Math.min(dp(FLY_SPACE_DP), usableScreenHeightPx() / 4);
    }

    /** With a field open over the keys, the keys give up room on a screen too short for both
     *  (a phone on its side), so nothing is pushed off the bottom; 0 lifts the limit. */
    private void fitKeysUnderSearchBar(boolean open) {
        if (keyboardView == null) return;
        keyboardView.setMaxHeightPx(open ? Math.max(1, roomAboveKeysPx() - searchBarHeightPx()) : 0);
    }

    /** The row with the X and the field. */
    private int searchRowPx() {
        return dp(phoneSideways() ? SEARCH_ROW_SIDEWAYS_DP : SEARCH_ROW_DP);
    }

    /** A phone (or a foldable's outer screen) on its side, where the app has little room left:
     *  every field over the keys is lower there, still one height for all of them. */
    private boolean phoneSideways() {
        Configuration c = getResources().getConfiguration();
        return c.orientation == Configuration.ORIENTATION_LANDSCAPE && c.smallestScreenWidthDp < 600;
    }

    /** The box above the fields with its margins: the sticker preview's full row where the
     *  screen has room, smaller on a short screen, never less than SEARCH_TOP_BOX_MIN_DP. */
    private int searchTopBoxPx() {
        if (phoneSideways()) return dp(SEARCH_TOP_BOX_SIDEWAYS_DP);
        return Math.max(stickerMakeRowPx(), dp(SEARCH_TOP_BOX_MIN_DP));
    }

    /** Sizes the box above the fields, and the sticker preview inside it, to the bar. */
    private void fitSearchTopBox() {
        if (stickerMakeRow == null || stickerMakeStage == null) return;
        boolean sideways = phoneSideways();
        int above = dp(sideways ? 6 : 8), below = dp(sideways ? 1 : 2);
        int box = searchTopBoxPx() - dp(sideways ? 7 : 10);   // less those margins
        LinearLayout.LayoutParams lr = (LinearLayout.LayoutParams) stickerMakeRow.getLayoutParams();
        // The GIFs and stickers found run off the screen's edge, as they scroll that way.
        int right = searchingKlipy() ? 0 : dp(10);
        if (lr.height != box || lr.rightMargin != right || lr.topMargin != above) {
            lr.height = box;
            lr.rightMargin = right;
            lr.topMargin = above;
            lr.bottomMargin = below;
            stickerMakeRow.setLayoutParams(lr);
        }
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) stickerMakeStage.getLayoutParams();
        lp.height = Math.min(dp(STICKER_PREVIEW_DP), box - dp(sideways ? 6 : 10));
        lp.topMargin = 0;
        stickerMakeStage.setLayoutParams(lp);
        ViewGroup.LayoutParams row = searchFieldRow.getLayoutParams();
        if (row.height != searchRowPx()) {
            row.height = searchRowPx();
            searchFieldRow.setLayoutParams(row);
        }
    }

    /**
     * The keyboard's window: the keyboard at the bottom, and above it free space for picked words
     * to fly through. That space gives way when the keyboard needs the room (a field open over the
     * keys on a short screen), so the window grows up into it and nothing is cut at the bottom.
     */
    private final class KeyboardFrame extends FrameLayout {
        private final int flySpace;

        KeyboardFrame(Context c, int flySpace) {
            super(c);
            this.flySpace = flySpace;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (getChildCount() > 0 && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                View keyboard = getChildAt(0);
                LayoutParams lp = (LayoutParams) keyboard.getLayoutParams();
                int room = MeasureSpec.getSize(heightMeasureSpec);
                keyboard.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST));
                // While resizing, room above the keys for the tallest size the resize offers:
                // the window keeps one height and only the keyboard inside it changes.
                int above = flySpace;
                if (keyboardView != null && keyboardView.isResizeDragMode()) {
                    above += keyboardView.resizeRoomAbovePx();
                }
                lp.topMargin = Math.max(0, Math.min(above, room - keyboard.getMeasuredHeight()));
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    /** The window's background: clear, except the navigation bar's strip at the bottom. */
    private static final class NavAreaDrawable extends android.graphics.drawable.Drawable {
        final android.graphics.Paint paint = new android.graphics.Paint();
        int height;

        @Override public void draw(android.graphics.Canvas canvas) {
            if (height <= 0) return;
            android.graphics.Rect b = getBounds();
            canvas.drawRect(b.left, b.bottom - height, b.right, b.bottom, paint);
        }
        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    private final NavAreaDrawable navAreaBackground = new NavAreaDrawable();

    private void applyNavigationBarColor() {
        if (keyboardView == null) return;
        try {
            int color = keyboardView.getNavBarColor();
            int side = keyboardView.getSideStripColor();
            // Under the emoji window the navigation area takes the bottom bar's color.
            if (emojiDrawerView != null && emojiDrawerView.getVisibility() == View.VISIBLE) color = side = emojiBarC();
            // The clipboard and tools panels: their own background (the plain color; over the
            // gradient theme they show the gradient, whose bottom is the color above already).
            else if (!keyboardView.isGradientTheme()
                    && ((clipboardDrawerView != null && clipboardDrawerView.getVisibility() == View.VISIBLE)
                    || (toolsPanelView != null && toolsPanelView.getVisibility() == View.VISIBLE))) color = side = shellC();
            // Painted with the search bar open too: the bar is solid now, and in one-handed mode
            // the strip beside the keys would otherwise show the app behind (white).
            if (rootContainer != null) rootContainer.setBackgroundColor(side);
            android.view.Window w = getWindow() != null ? getWindow().getWindow() : null;
            if (w == null) return;
            w.setNavigationBarColor(color);
            // The keyboard paints its own colour; the window itself stays see-through, so the
            // space above the keyboard where picked words fly shows the app. Only the navigation
            // bar's strip at the bottom gets the bar's colour: Android 15+ no longer paints it for
            // a keyboard that targets it, and on some phones (Samsung) its rounded corners then
            // showed the app behind.
            navAreaBackground.paint.setColor(color);
            if (w.getDecorView().getBackground() != navAreaBackground) w.setBackgroundDrawable(navAreaBackground);
            else navAreaBackground.invalidateSelf();
            View decor = w.getDecorView();
            int flags = decor.getSystemUiVisibility();
            // Silver is light at the top and slate at the bottom: the bar's own color decides.
            boolean lightBar = keyboardView.isSilverTheme() ? KeyStylePreviewView.isLightColor(color) : keyboardView.isLightTheme();
            if (lightBar) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "applyNavigationBarColor()", e);
        }
    }

    // Switching between the keyboard and the clipboard/emoji drawer, or opening/closing the
    // GIF search field, changes how tall the IME window needs to be, which on some devices
    // (seen on Samsung/One UI) can leave a stale, unpainted sliver at the window's rounded
    // corners after the resize settles -- it shows the app behind the keyboard through those
    // corners until something forces a full repaint. A plain invalidate() right after the
    // layout change isn't enough since the stale pixels are at the very edge the view may no
    // longer cover; posting it lets the resize/relayout pass finish first, then nudges the
    // whole window (decor view, not just our content) to redraw so the system corner mask gets
    // repainted over those pixels instead of leaving whatever was there before.
    private void forceWindowRepaintAfterResize() {
        try {
            android.view.Window w = getWindow() != null ? getWindow().getWindow() : null;
            if (w == null) return;
            View decor = w.getDecorView();
            decor.post(decor::invalidate);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "forceWindowRepaintAfterResize()", e);
        }
    }

    // onStartInputView() runs BEFORE the keyboard window is actually on screen, so any
    // repaint requested only from there can be consumed by a window that isn't visible
    // yet. When the first visible frame is lost (seen after switching apps, locking and
    // unlocking, or reopening in another app) the keyboard sits there as a blank/black
    // box with no keys until something else forces a frame -- a screenshot, a theme
    // change, or closing and reopening. onWindowShown() fires once the window really
    // is visible, so the repaint belongs here, aimed at the keyboard view itself and
    // not only the decor view, and repeated shortly after to catch a slow first frame.
    @Override
    public void onWindowShown() {
        super.onWindowShown();
        try {
            if (keyboardView != null) keyboardView.setImeWindowVisible(true);
            repaintKeyboardSurface();
            if (rootContainer != null) {
                rootContainer.postDelayed(this::repaintKeyboardSurface, 120);
                rootContainer.postDelayed(this::repaintKeyboardSurface, 450);
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onWindowShown()", e);
        }
    }

    @Override
    public void onWindowHidden() {
        try {
            if (keyboardView != null) keyboardView.setImeWindowVisible(false);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onWindowHidden()", e);
        }
        super.onWindowHidden();
    }

    private void repaintKeyboardSurface() {
        try {
            if (keyboardView != null) {
                // A cancelled/interrupted fade can leave the view partly or fully
                // transparent, which looks exactly like an empty box.
                if (keyboardView.getVisibility() == View.VISIBLE
                        && keyboardView.getAlpha() < 1f && !drawerOrGifShowing()) {
                    keyboardView.animate().cancel();
                    keyboardView.setAlpha(1f);
                    keyboardView.setTranslationY(0f);
                }
                keyboardView.requestLayout();
                keyboardView.invalidate();
            }
            if (rootContainer != null) {
                rootContainer.requestLayout();
                rootContainer.invalidate();
            }
            forceWindowRepaintAfterResize();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "repaintKeyboardSurface()", e);
        }
    }

    private boolean drawerOrGifShowing() {
        return (clipboardDrawerView != null && clipboardDrawerView.getVisibility() == View.VISIBLE)
                || (emojiDrawerView != null && emojiDrawerView.getVisibility() == View.VISIBLE)
                || (toolsPanelView != null && toolsPanelView.getVisibility() == View.VISIBLE);
    }

    /** The field the autofill suggestions in the strip were made for (fieldKey). */
    private String inlineFieldKey = "";

    /** The field the autofill service last called a password field (fieldKey), or "". */
    private String autofillPasswordField = "";

    private static String fieldKey(EditorInfo info) {
        return info == null ? "" : info.packageName + ":" + info.fieldId;
    }

    private void updateLearningPolicy(EditorInfo info) {
        boolean allowed = true;
        boolean passwordField = false;
        boolean numericOnly = false;
        if (info != null) {
            int type = info.inputType;
            int cls = type & android.text.InputType.TYPE_MASK_CLASS;
            int var = type & android.text.InputType.TYPE_MASK_VARIATION;
            if (cls == android.text.InputType.TYPE_CLASS_TEXT) {
                if (var == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_URI) {
                    allowed = false;
                }
                passwordField = var == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
            } else if (cls == android.text.InputType.TYPE_CLASS_NUMBER) {
                if (var == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
                    allowed = false;
                    passwordField = true;
                }
                numericOnly = true;
            } else if (cls == android.text.InputType.TYPE_CLASS_PHONE
                    || cls == android.text.InputType.TYPE_CLASS_DATETIME) {
                numericOnly = true;
            }
            if ((info.imeOptions & 0x1000000) != 0) {
                allowed = false;
            }
            // A web password box with "Show password" ticked becomes a plain text box, but the
            // autofill service still marks it as a password: it is kept a password field.
            if (!passwordField && !numericOnly && fieldKey(info).equals(autofillPasswordField)) {
                passwordField = true;
                allowed = false;
            }
        }
        noLearningField = info != null && (info.imeOptions & 0x1000000) != 0;
        boolean flagNoSuggestions = info != null
                && (info.inputType & android.text.InputType.TYPE_MASK_CLASS) == android.text.InputType.TYPE_CLASS_TEXT
                && (info.inputType & android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0;
        boolean webField = isWebEditField(info);
        // Chat and message boxes (more than one line) often ask for no suggestions by mistake:
        // like other keyboards, they get suggestions and auto-correct anyway.
        boolean multiLineBox = flagNoSuggestions
                && (info.inputType & android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        // A browser's address/search bar (a link box, or Go/Search on the enter key) that asks for
        // no suggestions still gets them, like other keyboards, but is never auto-corrected or learned from.
        int action = info == null ? 0 : (info.imeOptions & EditorInfo.IME_MASK_ACTION);
        boolean addressOrSearchBar = flagNoSuggestions && !multiLineBox
                && ((info.inputType & android.text.InputType.TYPE_MASK_VARIATION) == android.text.InputType.TYPE_TEXT_VARIATION_URI
                    || action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_SEARCH);
        boolean noSuggestions = info != null && (info.inputType == android.text.InputType.TYPE_NULL
                || (flagNoSuggestions && !webField && !multiLineBox && !addressOrSearchBar));
        // A one-line browser box (user names, codes) gets suggestions but is never auto-corrected.
        autoCorrectBlocked = flagNoSuggestions && (webField || addressOrSearchBar) && !multiLineBox;
        // The privacy dot is for private fields only; a no-suggestions field just doesn't learn.
        privateFieldNow = !allowed;
        if (noSuggestions || addressOrSearchBar) allowed = false;
        // Password fields get the same treatment: no suggestions shown from what is typed, and no
        // auto-correct, shortcut or double-space period that could change the password.
        noSuggestionsField = noSuggestions || passwordField;
        boolean emailField = false;
        if (info != null && (info.inputType & android.text.InputType.TYPE_MASK_CLASS) == android.text.InputType.TYPE_CLASS_TEXT) {
            int v = info.inputType & android.text.InputType.TYPE_MASK_VARIATION;
            emailField = v == android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    || v == android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS;
        }
        autoSpaceBlockedField = !allowed || emailField || numericOnly;
        // A name typed into an email field before the @ must never be changed into another word.
        if (emailField) autoCorrectBlocked = true;
        if (predictionEngine != null) predictionEngine.setEmailField(emailField);
        fieldAllowsLearning = allowed;
        updatePrivacyIndicator();
        numericFieldActive = numericOnly;
        passwordFieldActive = passwordField;
        activeEditorContext = detectEditorContext(info, emailField, passwordField, numericOnly);
        if (keyboardView != null) {
            keyboardView.setPasswordFieldMode(passwordField);
            // No voice or emoji in a password or a number pad: they stay on the toolbar, greyed out.
            keyboardView.setVoiceAndEmojiDisabled(passwordField || numericOnly);
            keyboardView.setStripToolDimmed(StripTools.EMOJI, passwordField || numericOnly);
            keyboardView.setNumericFieldMode(numericOnly);
        }
    }

    private void applyOneHandedMode() {
        if (keyboardView == null) return;
        int widthBefore = keyboardLayoutWidth();
        boolean floating = keyboardPrefs.isFloatingKeyboardEnabled();
        int mode = floating ? 0 : oneHandedModeNow();
        int screenW = getResources().getDisplayMetrics().widthPixels;
        FrameLayout.LayoutParams lp;
        if (floating) {
            int w = (int) (screenW * 0.84f);
            lp = new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
            int maxShift = Math.max(0, (screenW - w) / 2 - dp(4));
            int tx = Math.max(-maxShift, Math.min(maxShift, keyboardPrefs.getFloatingOffsetX()));
            keyboardView.setTranslationX(tx);
            keyboardView.setElevation(dp(6));
        } else if (mode == 0) {
            lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            keyboardView.setTranslationX(0f);
            keyboardView.setElevation(0f);
        } else {
            int w = (int) (screenW * 0.85f);
            lp = new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT);
            lp.gravity = (mode == 1) ? Gravity.LEFT : Gravity.RIGHT;
            keyboardView.setTranslationX(0f);
            keyboardView.setElevation(0f);
        }
        keyboardView.setOneHandedLayout(mode != 0);
        if (gifSearchFocused) lp.topMargin = searchBarHeightPx();
        keyboardView.setLayoutParams(lp);
        matchSearchBarToKeyboard();
        if (keyboardView.getVisibility() == View.GONE && keyboardView.getHeight() > 0) {
            // Behind an open window the keys aren't laid out, and the window takes its size from them.
            int w = keyboardLayoutWidth();
            keyboardView.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            keyboardView.layout(0, 0, w, keyboardView.getMeasuredHeight());
        }
        // The emoji and clipboard panels follow the keyboard sideways.
        matchDrawerHeightToKeyboard(clipboardDrawerView);
        matchEmojiDrawerHeight();
        matchDrawerHeightToKeyboard(toolsPanelView);
        if (keyboardLayoutWidth() != widthBefore) fitOpenPanelToWidth();
        updateOneHandedSwitchButton();
        syncKeyboardOverlaysAndMargins();
        matchDrawerHeightToKeyboard(quickToolsDrawerView);
        matchDrawerHeightToKeyboard(fontPickerDrawerView);
        // The "one-hand" shortcut in the clipboard header is pointless once it is already on.
        applyClipHeaderButtons();
    }

    private void syncKeyboardOverlaysAndMargins() {
        if (keyboardView == null) return;
        boolean keyboardShown = keyboardView.getVisibility() == View.VISIBLE;
        boolean floating = keyboardPrefs != null && keyboardPrefs.isFloatingKeyboardEnabled();
        boolean showClipAdd = keyboardShown && clipAddActive && !gifSearchFocused;
        boolean showVoiceBar = keyboardShown && voiceToolbarActive && !gifSearchFocused && !showClipAdd;
        boolean showTranslate = keyboardShown && translateBarActive && !gifSearchFocused && !showClipAdd && !showVoiceBar;
        boolean showEmojiStrip = keyboardShown && !gifSearchFocused && !translateBarActive && !showClipAdd && !showVoiceBar
                && !passwordFieldActive && !numericFieldActive
                && keyboardPrefs != null && keyboardPrefs.isQuickEmojiStripEnabled();
        boolean showFloatingBar = keyboardShown && floating;

        if (clipAddBarView != null) {
            clipAddBarView.setVisibility(showClipAdd ? View.VISIBLE : View.GONE);
        }
        if (voiceToolbarView != null) {
            voiceToolbarView.setVisibility(showVoiceBar ? View.VISIBLE : View.GONE);
        }
        if (quickEmojiStripView != null) {
            quickEmojiStripView.setVisibility(showEmojiStrip ? View.VISIBLE : View.GONE);
        }
        if (translateBarView != null) {
            translateBarView.setVisibility(showTranslate ? View.VISIBLE : View.GONE);
        }
        if (floatingHandleBar != null) {
            floatingHandleBar.setVisibility(showFloatingBar ? View.VISIBLE : View.GONE);
        }

        int voiceH = voiceToolbarMinimized ? dp(36) : dp(48);
        int translateH = translateLangSearchActive ? dp(200) : dp(86);
        int topMargin = 0;
        if (gifSearchFocused || showClipAdd) topMargin = dp(48);
        else if (showVoiceBar) topMargin = voiceH;
        else if (showTranslate) topMargin = translateH;
        else if (showEmojiStrip) topMargin = dp(36);

        int bottomMargin = showFloatingBar ? dp(34) : 0;

        ViewGroup.LayoutParams rawLp = keyboardView.getLayoutParams();
        if (rawLp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams kLp = (FrameLayout.LayoutParams) rawLp;
            if (kLp.topMargin != topMargin || kLp.bottomMargin != bottomMargin) {
                kLp.topMargin = topMargin;
                kLp.bottomMargin = bottomMargin;
                keyboardView.setLayoutParams(kLp);
            }
            int overlayW = kLp.width;
            int overlayGravity = (kLp.gravity == Gravity.LEFT || kLp.gravity == Gravity.RIGHT || kLp.gravity == (Gravity.CENTER_HORIZONTAL | Gravity.TOP))
                    ? (kLp.gravity & Gravity.HORIZONTAL_GRAVITY_MASK) : Gravity.CENTER_HORIZONTAL;
            float tx = keyboardView.getTranslationX();
            if (clipAddBarView != null) {
                FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(overlayW, dp(48));
                clp.gravity = Gravity.TOP | overlayGravity;
                clipAddBarView.setLayoutParams(clp);
                clipAddBarView.setTranslationX(tx);
            }
            if (voiceToolbarView != null) {
                int vW = voiceToolbarMinimized ? ViewGroup.LayoutParams.WRAP_CONTENT : overlayW;
                FrameLayout.LayoutParams vlp = new FrameLayout.LayoutParams(vW, voiceH);
                vlp.gravity = Gravity.TOP | (voiceToolbarMinimized ? Gravity.END : overlayGravity);
                if (voiceToolbarMinimized) vlp.rightMargin = dp(8);
                voiceToolbarView.setLayoutParams(vlp);
                voiceToolbarView.setTranslationX(voiceToolbarMinimized ? 0f : tx);
            }
            if (quickEmojiStripView != null) {
                FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(overlayW, dp(36));
                elp.gravity = Gravity.TOP | overlayGravity;
                quickEmojiStripView.setLayoutParams(elp);
                quickEmojiStripView.setTranslationX(tx);
            }
            if (translateBarView != null) {
                FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(overlayW, translateH);
                tlp.gravity = Gravity.TOP | overlayGravity;
                translateBarView.setLayoutParams(tlp);
                translateBarView.setTranslationX(tx);
            }
            if (floatingHandleBar != null) {
                FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(overlayW, dp(34));
                flp.gravity = Gravity.BOTTOM | overlayGravity;
                floatingHandleBar.setLayoutParams(flp);
                floatingHandleBar.setTranslationX(tx);
            }
        }
    }



    /** The window open over the keys is filled again for its new width, on the page it was showing. */
    private void fitOpenPanelToWidth() {
        if (keyboardView.getVisibility() == View.VISIBLE) return;
        dismissClipMenu();
        refreshBottomBarGeometry();
        if (toolsPanelView != null && toolsPanelView.getVisibility() == View.VISIBLE) refreshToolsPanel();
        if (emojiDrawerView == null || emojiDrawerView.getVisibility() != View.VISIBLE) return;
        if (gifPanelShown) refillGifPage();
        else if (stickerShown) showStickerPanel();
        else if (kaomojiShown) showKaomojiCategory(kaomojiCategory);
        else {
            int category = activeEmojiCategory;
            rebuildEmojiSections();
            scrollEmojiToStart();
            if (category > 0) scrollEmojiToSectionOnceLaidOut(category);
        }
    }

    /** Whether the current field itself lets the keyboard learn (not a password or no-learning field). */
    private boolean fieldAllowsLearning = true;

    /**
     * Applies incognito mode to the open field: no learning while it's on, and the field's own
     * rule again once it's off. The tools button shows a shield and the incognito tool looks
     * switched on, like Gboard's incognito icon.
     */
    private void updatePrivacyIndicator() {
        boolean incognito = keyboardPrefs.isIncognitoMode();
        if (predictionEngine != null) predictionEngine.setLearningAllowed(fieldAllowsLearning && !incognito);
        if (keyboardView != null) {
            keyboardView.setIncognitoIcon(incognito);
            keyboardView.setStripToolActive(StripTools.INCOGNITO, incognito);
        }
    }

    /** Keeps the two side buttons readable on any theme: dark icon on light shells, white on dark. */
    private void styleOneHandedButtons() {
        // Silver: the strip beside the keys has the navigation bar's color (slate), not the panels' grey.
        boolean silver = keyboardView != null && keyboardView.isSilverTheme() && keyboardView.getVisibility() == View.VISIBLE;
        int shell = silver ? keyboardView.getSideStripColor() : shellC();
        double lum = (0.299 * Color.red(shell) + 0.587 * Color.green(shell) + 0.114 * Color.blue(shell)) / 255.0;
        int ink = lum > 0.55 ? Color.parseColor("#374151") : silver ? Color.parseColor("#F1F5F9") : labelC();
        int fill = (ink & 0x00FFFFFF) | 0x26000000;
        int ring = (ink & 0x00FFFFFF) | 0x80000000;
        FrameLayout[] btns = {oneHandedSwitchBtn, oneHandedRestoreBtn};
        for (FrameLayout b : btns) {
            if (b == null) continue;
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(fill);
            bg.setStroke(dp(1), ring);
            b.setBackground(bg);
            View icon = b.getChildAt(0);
            if (icon instanceof ModernIconView) ((ModernIconView) icon).setColors(ink, Color.TRANSPARENT);
        }
    }

    private void updateOneHandedSwitchButton() {
        if (oneHandedSwitchBtn == null) return;
        styleOneHandedButtons();
        boolean floating = keyboardPrefs != null && keyboardPrefs.isFloatingKeyboardEnabled();
        int mode = floating ? 0 : oneHandedModeNow();
        if (mode == 0 || keyboardView == null) {
            oneHandedSwitchBtn.setVisibility(View.GONE);
            if (oneHandedRestoreBtn != null) oneHandedRestoreBtn.setVisibility(View.GONE);
            return;
        }

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) oneHandedSwitchBtn.getLayoutParams();
        lp.gravity = Gravity.BOTTOM | (mode == 1 ? Gravity.RIGHT : Gravity.LEFT);
        // Centered in the free strip beside the keyboard, which is narrow on small phones.
        int side = Math.max(0, (getResources().getDisplayMetrics().widthPixels - keyboardLayoutWidth() - dp(40)) / 2);
        lp.rightMargin = mode == 1 ? side : 0;
        lp.leftMargin = mode == 1 ? 0 : side;
        oneHandedSwitchBtn.setLayoutParams(lp);
        oneHandedSwitchIcon.setIconType(mode == 1 ? ModernIconView.ICON_FORWARD_ARROW : ModernIconView.ICON_BACK_ARROW);
        oneHandedSwitchBtn.setVisibility(View.VISIBLE);
        if (oneHandedRestoreBtn != null) {
            FrameLayout.LayoutParams lpR = new FrameLayout.LayoutParams(dp(40), dp(40));
            lpR.gravity = lp.gravity;
            lpR.rightMargin = lp.rightMargin;
            lpR.leftMargin = lp.leftMargin;
            oneHandedRestoreBtn.setLayoutParams(lpR);
            oneHandedRestoreBtn.setVisibility(View.VISIBLE);
        }
        liftOneHandedButtons();
    }

    /** Beside the middle of the keys, and at the same place when a taller window is open over them. */
    private void liftOneHandedButtons() {
        if (oneHandedSwitchBtn == null || oneHandedRestoreBtn == null || keyboardView == null) return;
        int up = Math.max(0, (keyboardView.getHeight() - dp(40)) / 2);
        oneHandedSwitchBtn.setTranslationY(-up);
        oneHandedRestoreBtn.setTranslationY(-up - dp(48));
    }

    /** The keyboard's width as set by one-handed mode (the panels follow it), even before layout. */
    private int keyboardLayoutWidth() {
        ViewGroup.LayoutParams lp = keyboardView != null ? keyboardView.getLayoutParams() : null;
        if (lp != null && lp.width > 0) return lp.width;
        return rootContentWidth();
    }

    /** The width inside the keyboard's side padding (a camera cutout or navigation bar at the
     *  side of a phone held sideways), where the keys and every panel are laid out. */
    private int rootContentWidth() {
        int w = rootContainer != null && rootContainer.getWidth() > 0 ? rootContainer.getWidth()
                : getResources().getDisplayMetrics().widthPixels;
        if (rootContainer != null) w -= rootContainer.getPaddingLeft() + rootContainer.getPaddingRight();
        return w;
    }

    private void matchDrawerHeightToKeyboard(View drawer) {
        if (keyboardView == null || drawer == null) return;
        ViewGroup.LayoutParams kbLp = keyboardView.getLayoutParams();
        ViewGroup.LayoutParams dLp = drawer.getLayoutParams();
        if (kbLp instanceof FrameLayout.LayoutParams && dLp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams k = (FrameLayout.LayoutParams) kbLp;
            FrameLayout.LayoutParams d = (FrameLayout.LayoutParams) dLp;
            if (d.width != k.width || d.gravity != k.gravity) {
                d.width = k.width;
                d.gravity = k.gravity;
                drawer.setLayoutParams(d);
            }
            drawer.setTranslationX(keyboardView.getTranslationX());
        }
        int h = keyboardView.getHeight();
        if (h <= 0) h = keyboardView.getMeasuredHeight();
        if (h <= 0) return;
        ViewGroup.LayoutParams lp = drawer.getLayoutParams();
        if (lp != null && lp.height != h) {
            lp.height = h;
            drawer.setLayoutParams(lp);
        }
    }

    private void fadeIn(View v, int slideDp) {
        fadeIn(v, slideDp, 180);
    }

    private void fadeIn(View v, int slideDp, int durationMs) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationY(dp(slideDp));
        v.animate().alpha(1f).translationY(0f).setDuration(durationMs)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    private void showKeyboardMain() {
        if (keyboardView == null) return;
        try {
            dismissClipMenu();
            if (gifSearchFocused) closeGifSearchKeyboard(false);
            if (gifPanelShown) hideGifPanel();
            if (kaomojiPanelShown) hideKaomojiPanel();
            boolean wasDrawer = clipboardDrawerView.getVisibility() == View.VISIBLE
                    || emojiDrawerView.getVisibility() == View.VISIBLE
                    || (quickToolsDrawerView != null && quickToolsDrawerView.getVisibility() == View.VISIBLE)
                    || (fontPickerDrawerView != null && fontPickerDrawerView.getVisibility() == View.VISIBLE);
            keyboardView.setVisibility(View.VISIBLE);
            clipboardDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
            if (wasDrawer) fadeIn(keyboardView, 0);
            syncKeyboardOverlaysAndMargins();
            boolean fromEmoji = emojiDrawerView != null && emojiDrawerView.getVisibility() == View.VISIBLE;
            if (toolsPanelView != null) toolsPanelView.setVisibility(View.GONE);
            if (clipSelectMode) { clipSelectMode = false; clipSelected.clear(); setClipSelectModeLook(); }
            if (fromEmoji) hideStickerPanel();
            if (wasDrawer) applyNavigationBarColor();
            updateInlineStripVisibility();
            updateOneHandedSwitchButton();
            if (wasDrawer) forceWindowRepaintAfterResize();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "showKeyboardMain()", e);
            try {
                keyboardView.setVisibility(View.VISIBLE);
                clipboardDrawerView.setVisibility(View.GONE);
                emojiDrawerView.setVisibility(View.GONE);
                if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
                if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
                syncKeyboardOverlaysAndMargins();
            } catch (Exception ignored) {
            }
        }
    }

    private void openAppSettingsActivity() {
        try {
            showKeyboardMain();
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openAppSettingsActivity()", e);
        }
    }

    private void openThemeSettingsFromKeyboard() {
        try {
            showKeyboardMain();
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            intent.putExtra(MainActivity.EXTRA_OPEN_THEME_SETTINGS, true);
            startActivity(intent);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openThemeSettingsFromKeyboard()", e);
        }
    }

    private void openGifFromQuickTools() {
        try {
            onToggleEmoji();
            if (keyboardPrefs.isGifTabEnabled()) {
                showGifPanel();
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openGifFromQuickTools()", e);
        }
    }

    /** Each button's own height in the emoji window's bottom bar, before any fitting. */
    private final java.util.Map<View, Integer> emojiBarButtonHeights = new java.util.HashMap<>();

    /** The bar is as tall as the keys' bottom row, which is short on a short keyboard: its
     *  buttons then shrink to the bar, a little inside it, instead of being cut. */
    private void fitEmojiBarButtons(View v, int barH) {
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        int room = Math.max(dp(24), barH - dp(2));
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            ViewGroup.LayoutParams lp = c.getLayoutParams();
            if (lp == null) continue;
            Integer own = emojiBarButtonHeights.get(c);
            if (own == null && lp.height > 0) emojiBarButtonHeights.put(c, own = lp.height);
            if (own != null) {
                int h = Math.min(own, room);
                if (lp.height != h) {
                    lp.height = h;
                    c.setLayoutParams(lp);
                }
            } else {
                fitEmojiBarButtons(c, barH);
            }
        }
    }

    /** The tabs between ABC and delete: their size and the gap on each side. */
    private static final int EMOJI_TAB_W_DP = 58, EMOJI_TAB_H_DP = 32, EMOJI_TAB_MARGIN_DP = 3;

    /** The tabs between ABC and delete are EMOJI_TAB_W_DP each, narrower when the bar is
     *  (one-handed mode, a small screen), so they never run under ABC or delete. */
    private void fitEmojiBarTabs() {
        if (!(emojiBarView instanceof ViewGroup) || ((ViewGroup) emojiBarView).getChildCount() < 3) return;
        ViewGroup bar = (ViewGroup) emojiBarView;
        if (!(bar.getChildAt(1) instanceof ViewGroup)) return;
        ViewGroup tabs = (ViewGroup) bar.getChildAt(1);
        int shown = 0;
        for (int i = 0; i < tabs.getChildCount(); i++) if (tabs.getChildAt(i).getVisibility() != View.GONE) shown++;
        if (shown == 0) return;
        int sides = bar.getChildAt(0).getLayoutParams().width + bar.getChildAt(2).getLayoutParams().width;
        int room = keyboardLayoutWidth() - bar.getPaddingLeft() - bar.getPaddingRight() - sides;
        int w = Math.max(dp(36), Math.min(dp(EMOJI_TAB_W_DP), room / shown - 2 * dp(EMOJI_TAB_MARGIN_DP)));
        for (int i = 0; i < tabs.getChildCount(); i++) {
            ViewGroup.LayoutParams lp = tabs.getChildAt(i).getLayoutParams();
            if (lp != null && lp.width != w) {
                lp.width = w;
                tabs.getChildAt(i).setLayoutParams(lp);
            }
        }
        // The tabs sit in the middle between ABC and delete, but a wide ABC label reaches further
        // into its button than the delete icon does, so the gap on its side looks smaller: the
        // tabs move toward delete by half that difference, so the gaps look the same.
        if (emojiAbcBackLabel != null) {
            float label = emojiAbcBackLabel.getPaint().measureText(emojiAbcBackLabel.getText().toString());
            tabs.setTranslationX(Math.max(0f, (label - dp(EMOJI_BAR_DELETE_INK_DP)) / 4f));
        }
    }

    /** How wide the bar's delete icon is drawn. */
    private static final int EMOJI_BAR_DELETE_INK_DP = 22;

    /** On a phone held upright the panel is this much taller still, while the app above keeps
     *  EMOJI_PANEL_APP_ROOM_DP for its text. */
    private static final int EMOJI_PANEL_APP_ROOM_DP = 150;
    private static final float EMOJI_PANEL_EXTRA = 0.03f;

    /** How much taller than the keyboard the emoji, sticker and GIF panel opens: 25% at the
     *  default keyboard height, easing to 20% toward the shortest and the tallest keyboard, and
     *  EMOJI_PANEL_EXTRA more on a phone held upright. */
    private float emojiDrawerRatio() {
        float p = (keyboardView != null ? keyboardView.userScale() : keyboardPrefs.getKeyboardScale())
                / KeyboardPreferences.DEFAULT_KEYBOARD_SCALE;
        float t = p <= 1f ? (1f - p) / 0.38f : (p - 1f) / 0.27f;
        return 1.25f + (phoneUpright() ? EMOJI_PANEL_EXTRA : 0f) - 0.05f * Math.max(0f, Math.min(1f, t));
    }

    /** The emoji (and GIF) panel opens taller than the keyboard, as on Gboard (see emojiDrawerRatio). */
    private void matchEmojiDrawerHeight() {
        matchDrawerHeightToKeyboard(emojiDrawerView);
        if (emojiDrawerView == null || keyboardView == null) return;
        int h = keyboardView.getHeight();
        if (h <= 0) h = keyboardView.getMeasuredHeight();
        if (h <= 0) return;
        ViewGroup.LayoutParams lp = emojiDrawerView.getLayoutParams();
        // Taller than the keys, but never past the screen's room (a phone on its side), where
        // its bottom bar would be pushed out of sight.
        float ratio = emojiDrawerRatio();
        int room = roomAboveKeysPx();
        int tall = Math.round(h * ratio);
        if (phoneUpright()) {
            tall = Math.min(tall, Math.max(Math.round(h * (ratio - EMOJI_PANEL_EXTRA)), room - dp(EMOJI_PANEL_APP_ROOM_DP)));
        }
        tall = Math.min(tall, Math.max(h, room));
        if (lp != null && lp.height != tall) {
            lp.height = tall;
            emojiDrawerView.setLayoutParams(lp);
        }
        // The bottom bar sits exactly where the keys' bottom row is: same height, same gap below.
        if (emojiBarView != null && emojiBarView.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams bar = (FrameLayout.LayoutParams) emojiBarView.getLayoutParams();
            int barH = Math.round(keyboardView.getBottomRowHeightPx());
            int below = Math.round(keyboardView.getBelowBottomRowPx());
            if (barH > 0) fitEmojiBarButtons(emojiBarView, barH);
            fitEmojiBarTabs();
            // The bar's color fills the gap under it too (and the navigation area below), so the
            // bottom of the window is one piece, as on Gboard.
            if (barH > 0 && (bar.height != barH + below || emojiBarView.getPaddingBottom() != below)) {
                bar.height = barH + below;
                emojiBarView.setPadding(emojiBarView.getPaddingLeft(), 0, emojiBarView.getPaddingRight(), below);
                emojiBarView.setLayoutParams(bar);
                int pad = barH + below + dp(4);
                if (emojiSectionsHost != null) emojiSectionsHost.setPadding(emojiSectionsHost.getPaddingLeft(),
                        emojiSectionsHost.getPaddingTop(), emojiSectionsHost.getPaddingRight(), pad);
                if (gifGrid != null) gifGrid.setPadding(gifGrid.getPaddingLeft(), gifGrid.getPaddingTop(),
                        gifGrid.getPaddingRight(), pad);
                // Every page's list ends clear of the bar, the sticker pages too.
                for (View list : new View[]{kaomojiGrid, stickerGrid, klipyStickerList}) {
                    if (list != null) list.setPadding(list.getPaddingLeft(), list.getPaddingTop(), list.getPaddingRight(), pad);
                }
            }
        }
    }

    private boolean gifToolAvailable() {
        return BuildConfig.GIF_ENABLED;
    }

    private void updateStripTools() {
        if (keyboardView == null || keyboardPrefs == null) return;
        keyboardView.setStripTools(keyboardPrefs.getStripTools(gifToolAvailable()));
        keyboardView.setStripToolDimmed(StripTools.ONE_HAND, !oneHandedAvailable());
    }

    private String toolLabel(String id) {
        switch (id) {
            case StripTools.SETTINGS: return uiText("الإعدادات", "Settings", "Ajustes");
            case StripTools.EMOJI: return uiText("الإيموجي", "Emoji", "Emoji");
            case StripTools.CLIPBOARD: return uiText("الحافظة", "Clipboard", "Portapapeles");
            case StripTools.ONE_HAND: return uiText("يد واحدة", "One-handed", "Una mano");
            case StripTools.RESIZE: return uiText("تغيير الحجم", "Resize", "Cambiar tamaño");
            case StripTools.THEMES: return uiText("الثيمات", "Themes", "Temas");
            case StripTools.LANGUAGES: return uiText("اللغات", "Languages", "Idiomas");
            case StripTools.PREFERENCES: return uiText("التفضيلات", "Preferences", "Preferencias");
            case StripTools.SHORTCUTS: return uiText("الاختصارات", "Shortcuts", "Atajos");
            case StripTools.INCOGNITO: return uiText("وضع الخصوصية", "Incognito mode", "Modo incógnito");
            case StripTools.SHARE: return uiText("مشاركة", "Share", "Compartir");
            case StripTools.GIF: return "GIF";
            case StripTools.STICKERS: return uiText("ملصقات", "Stickers", "Stickers");
            default: return uiText("تحرير النص", "Text editing", "Edición de texto");
        }
    }

    /** A tool that can't do anything in this field is shown grey (GIF where the app takes none,
     *  emoji in a password or a number pad). */
    private boolean toolUsable(String id) {
        if (StripTools.ONE_HAND.equals(id)) return oneHandedAvailable();
        if (StripTools.EMOJI.equals(id)) return !passwordFieldActive && !numericFieldActive;
        // Stickers are images: only where the app takes them, like the sticker tab.
        if (StripTools.STICKERS.equals(id)) return stickerMime() != null;
        return !StripTools.GIF.equals(id) || editorAcceptsGif();
    }

    /** GIF and stickers stay pressable while grey, to say why they can't be used here. */
    private static boolean explainsWhenGrey(String id) {
        return StripTools.GIF.equals(id) || StripTools.STICKERS.equals(id);
    }

    private boolean toolSwitchedOn(String id) {
        return StripTools.INCOGNITO.equals(id) && keyboardPrefs.isIncognitoMode();
    }

    /** One-handed mode is for phone-sized screens; an unfolded foldable or a tablet keeps the full keyboard. */
    /** One-handed mode is for a phone-sized screen held upright, as on Gboard: held sideways
     *  the keys are already within reach, so the keyboard is full width and the tool is grey.
     *  The chosen side comes back when the phone is upright again. */
    private boolean oneHandedAvailable() {
        return phoneUpright();
    }

    /** A phone-sized screen (a foldable's outer one too) held upright. */
    private boolean phoneUpright() {
        Configuration c = getResources().getConfiguration();
        return c.smallestScreenWidthDp < 600 && c.orientation != Configuration.ORIENTATION_LANDSCAPE;
    }

    /** The saved one-handed side, or full width where one-handed mode isn't offered. */
    private int oneHandedModeNow() {
        return oneHandedAvailable() ? keyboardPrefs.getOneHandedMode() : 0;
    }

    @Override
    public void onMenuButton() {
        showToolsPanel();
    }

    @Override
    public void onStripTool(String tool) {
        runTool(tool);
    }

    /** Opens the share sheet with a link to bkey (its Play page in the Play build, GitHub otherwise). */
    private void shareApp() {
        String link = "play".equals(BuildConfig.FLAVOR)
                ? "https://play.google.com/store/apps/details?id=com.snooptiger9.bkey"
                : "https://github.com/snooptiger9/bkey-keyboard";
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "bkey keyboard: " + link);
        Intent chooser = Intent.createChooser(send, toolLabel(StripTools.SHARE));
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        requestHideSelf(0);
        startActivity(chooser);
    }

    private void runTool(String id) {
        try {
            switch (id) {
                case StripTools.SETTINGS: openAppSettingsActivity(); break;
                case StripTools.EMOJI: onToggleEmoji(); break;
                case StripTools.CLIPBOARD: onToggleClipboardMenu(); break;
                case StripTools.TEXT_EDIT: onToggleClipboardMenu(); showTextEditPanel(true); break;
                case StripTools.ONE_HAND:
                    if (!oneHandedAvailable()) break;
                    showKeyboardMain();
                    keyboardPrefs.setOneHandedMode(keyboardPrefs.getOneHandedMode() == 0 ? 2 : 0);
                    applyOneHandedMode();
                    break;
                case StripTools.RESIZE:
                    showKeyboardMain();
                    keyboardView.setResizeDragMode(!keyboardView.isResizeDragMode());
                    break;
                case StripTools.THEMES: openSettingsScreen("themes"); break;
                case StripTools.LANGUAGES: openSettingsScreen("languages"); break;
                case StripTools.PREFERENCES: openSettingsScreen("preferences"); break;
                case StripTools.SHORTCUTS: openSettingsScreen("shortcuts"); break;
                case StripTools.INCOGNITO:
                    // Same switch as in settings; the bar's shield and the tool's pressed look show while it's on.
                    showKeyboardMain();
                    keyboardPrefs.setIncognitoMode(!keyboardPrefs.isIncognitoMode());
                    updatePrivacyIndicator();
                    refreshPredictions();
                    break;
                case StripTools.SHARE: shareApp(); break;
                case StripTools.STICKERS:
                    if (stickerMime() == null) {
                        showKbToast(uiText("هذا التطبيق لا يتيح إرسال الملصقات هنا",
                                "This app doesn't allow sending stickers here",
                                "Esta aplicación no permite enviar stickers aquí"));
                        return;
                    }
                    onToggleEmoji();
                    showStickerPanel();
                    break;
                case StripTools.GIF:
                    if (!editorAcceptsGif()) {
                        showKbToast(uiText("هذا التطبيق لا يتيح إرسال GIF هنا",
                                "This app doesn't allow sending GIFs here",
                                "Esta aplicación no permite enviar GIF aquí"));
                        return;
                    }
                    onToggleEmoji();
                    showGifPanel();
                    break;
                default: break;
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "runTool(" + id + ")", e);
        }
    }

    private void openSettingsScreen(String screen) {
        try {
            showKeyboardMain();
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            intent.putExtra(MainActivity.EXTRA_OPEN_SCREEN, screen);
            startActivity(intent);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openSettingsScreen()", e);
        }
    }

    private FrameLayout toolsHeaderTools;
    private ModernIconView toolsHeaderMic;
    private LinearLayout toolsGrid;

    /** Gboard-style tools panel: the bar keeps its tools with an X in place of the left button,
     *  and the keys give way to tiles. The pencil lets the user pick the bar's tools. */
    private LinearLayout buildToolsPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        setShellBackground(panel);
        panel.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(300)));
        panel.setVisibility(View.GONE);
        panel.setClickable(true);

        int barH = keyboardView != null ? Math.round(keyboardView.getSuggestionBarHeightPx()) : dp(36);
        FrameLayout header = new FrameLayout(this);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        // No band of its own: like the main toolbar, it sits on the panel's background.
        panel.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barH));

        int edge = keyboardView != null ? Math.round(keyboardView.getBottomRowEdgeInsetPx(getResources().getDisplayMetrics().widthPixels)) : 0;
        ModernIconView close = new ModernIconView(this, ModernIconView.ICON_CLOSE, labelC(), pressedC());
        // Same 12dp corners as the emoji and GIF search fields, like the toolbar's mic.
        close.setBackgroundCornerRadius(dp(12));
        close.setBold(true);
        close.setStyle(0.76f, 1.7f);
        FrameLayout.LayoutParams lpClose = new FrameLayout.LayoutParams(dp(38), Math.min(barH, dp(38)),
                Gravity.LEFT | Gravity.CENTER_VERTICAL);
        lpClose.leftMargin = edge + dp(2);
        header.addView(close, lpClose);
        close.setContentDescription("Close");
        close.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });

        // Placed in refreshToolsPanel, where the toolbar's own tools are.
        toolsHeaderTools = new FrameLayout(this);
        header.addView(toolsHeaderTools, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT));

        // The mic stays where it is on the toolbar, as on Gboard; a tap goes back to the keys and listens.
        toolsHeaderMic = new ModernIconView(this, ModernIconView.ICON_MIC, labelC(), keyBgC());
        toolsHeaderMic.setBold(true);
        toolsHeaderMic.setBackgroundCornerRadius(dp(12));
        toolsHeaderMic.setContentDescription("Voice typing");
        toolsHeaderMic.setOnClickListener(v -> {
            showKeyboardMain();
            onVoiceInputRequested();
        });
        header.addView(toolsHeaderMic, new FrameLayout.LayoutParams(dp(37), dp(37), Gravity.RIGHT | Gravity.CENTER_VERTICAL));

        toolsGrid = new LinearLayout(this);
        toolsGrid.setOrientation(LinearLayout.VERTICAL);
        // The side margin goes inside each page and the bottom row, not around the pager, so a
        // page being swiped slides out to the screen's edge with a gap before the next one,
        // instead of being cut at the margin.
        toolsSidePad = edge + dp(27);
        toolsGrid.setPadding(0, dp(16), 0, dp(10));
        panel.addView(toolsGrid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return panel;
    }

    private void showToolsPanel() {
        if (toolsPanelView == null || keyboardView == null) return;
        try {
            dismissClipMenu();
            if (gifSearchFocused) closeGifSearchKeyboard(false);
            if (gifPanelShown) hideGifPanel();
            hideKaomojiPanel();
            toolsEditMode = false;
            toolsPage = 0;
            refreshToolsPanel();
            matchDrawerHeightToKeyboard(toolsPanelView);
            keyboardView.setVisibility(View.GONE);
            clipboardDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            toolsPanelView.setVisibility(View.VISIBLE);
            applyNavigationBarColor();
            fadeIn(toolsGrid, 8, 200);
            updateInlineStripVisibility();
            updateOneHandedSwitchButton();
            forceWindowRepaintAfterResize();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "showToolsPanel()", e);
            showKeyboardMain();
        }
    }

    private void updateClipMicVisibility() {
        if (clipMicHeaderBtn == null || keyboardPrefs == null) return;
        clipMicHeaderBtn.setVisibility(keyboardPrefs.isVoiceButtonEnabled() || passwordFieldActive ? View.GONE : View.VISIBLE);
    }

    /** Lays out the bar's tools and the tiles; in edit mode a tap adds or removes a tool. */
    private void refreshToolsPanel() {
        if (toolsHeaderTools == null || toolsGrid == null || keyboardView == null) return;
        final List<String> bar = keyboardPrefs.getStripTools(gifToolAvailable());
        toolsHeaderTools.removeAllViews();
        // Each tool sits exactly where the main toolbar draws it, at the same size and color
        // (BlackBerryKeyboardView.drawStripTools), so nothing shifts when the panel opens.
        int kbW = keyboardLayoutWidth();
        int n = bar.size();
        float pitch = keyboardView.stripToolPitch(n, kbW);
        // The area is the toolbar's words' space, also the drop target.
        int areaLeft = Math.round(keyboardView.stripToolsLeft(kbW));
        int areaRight = Math.round(keyboardView.stripToolsRight(kbW));
        FrameLayout.LayoutParams areaLp = (FrameLayout.LayoutParams) toolsHeaderTools.getLayoutParams();
        areaLp.leftMargin = areaLeft;
        areaLp.width = Math.max(0, areaRight - areaLeft);
        toolsHeaderTools.setLayoutParams(areaLp);
        int iconPx = Math.round(keyboardView.getStripIconSizePx());
        int slotW = Math.round(pitch);
        if (toolsHeaderMic != null) {
            boolean mic = keyboardView.isVoiceButtonShown();
            toolsHeaderMic.setVisibility(mic ? View.VISIBLE : View.GONE);
            if (mic) {
                // Same middle as the toolbar's mic (42dp wide, at the keyboard's edge), same icon size.
                FrameLayout.LayoutParams mlp = (FrameLayout.LayoutParams) toolsHeaderMic.getLayoutParams();
                mlp.rightMargin = Math.round(keyboardView.getBottomRowEdgeInsetPx(kbW) + dp(21) - mlp.width / 2f);
                toolsHeaderMic.setLayoutParams(mlp);
                // Greyed out and not tappable in a password or a number pad, as on the toolbar.
                boolean micOff = passwordFieldActive || numericFieldActive;
                int micC = keyboardView.getToolbarIconColor();
                toolsHeaderMic.setColors(micOff ? (micC & 0x00FFFFFF) | 0x66000000 : micC, keyBgC());
                toolsHeaderMic.setEnabled(!micOff);
                toolsHeaderMic.setStyle(keyboardView.getStripIconSizePx() / (mlp.width * 0.36f * 2.3f), 1.7f);
            }
        }
        for (int i = 0; i < n; i++) {
            final String id = bar.get(i);
            FrameLayout slot = new FrameLayout(this);
            ModernIconView icon = new ModernIconView(this, StripTools.iconType(id), keyboardView.getToolbarIconColor(), Color.TRANSPARENT);
            icon.setBold(true);
            icon.setStyle(1f / 0.828f, 1.7f);
            slot.addView(icon, new FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER));
            if (toolsEditMode) {
                View badge = editBadge(false);
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER);
                badge.setTranslationX(iconPx / 2f + dp(2));
                badge.setTranslationY(-iconPx / 2f + dp(5));
                slot.addView(badge, blp);
            }
            slot.setAlpha(toolUsable(id) ? 1f : 0.4f);
            if (!toolsEditMode && !explainsWhenGrey(id) && !toolUsable(id)) slot.setEnabled(false);
            slot.setContentDescription(toolLabel(id));
            slot.setOnClickListener(v -> {
                soundController.playKeyClick();
                if (toolsEditMode) toggleBarTool(id);
                else runTool(id);
            });
            attachToolDrag(slot, id, true);
            slot.setTranslationX(keyboardView.stripToolCenterX(i, n, kbW) - areaLeft - slotW / 2f);
            toolsHeaderTools.addView(slot, new FrameLayout.LayoutParams(slotW, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // Tiles hold only what isn't already on the bar: six to a page (two columns, three rows),
        // or eight (four columns, two rows) on any screen held sideways, as on a large screen.
        toolsGrid.removeAllViews();
        List<String> tiles = keyboardPrefs.getToolsOrder(gifToolAvailable());
        tiles.removeAll(bar);
        toolTileIds.clear();
        toolTileViews.clear();
        final boolean wide = keyboardView.isLargeScreenLandscape(kbW)
                || getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        final int cols = wide ? 4 : 2;
        int rows = wide ? 2 : 3;
        // The width the panel is about to get, not the one it had last time: one-handed mode
        // narrows it, and leaving that mode widens it again before it is laid out.
        int pageW = keyboardLayoutWidth() - 2 * toolsSidePad;
        // Rows are 52dp, or less on a short keyboard so all rows always fit above the edit button.
        final int colGap = dp(14), rowGap = dp(8), bottomRowH = dp(31);
        int rowH = dp(52);
        int kbH = keyboardView != null ? keyboardView.getHeight() : 0;
        if (kbH > 0) {
            int barH = Math.round(keyboardView.getSuggestionBarHeightPx());
            int space = kbH - barH - toolsGrid.getPaddingTop() - toolsGrid.getPaddingBottom() - bottomRowH - dp(8);
            // A short keyboard (a phone on its side, the lowest height) holds fewer rows of 40dp
            // or more a page, and the rest move to the next pages, so no tile is ever cut.
            rows = Math.max(1, Math.min(rows, (space + rowGap) / (dp(40) + rowGap)));
            rowH = Math.max(dp(40), Math.min(rowH, (space - (rows - 1) * rowGap) / rows));
        }
        final int perPage = cols * rows;
        final int pages = Math.max(1, (tiles.size() + perPage - 1) / perPage);

        final ToolsPager pager = new ToolsPager(this);
        toolsPager = pager;
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        pager.addView(strip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        toolsGrid.addView(pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        for (int p = 0; p < pages; p++) {
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setGravity(Gravity.CENTER);
            page.setPadding(toolsSidePad, 0, toolsSidePad, 0);
            strip.addView(page, new LinearLayout.LayoutParams(pageW + 2 * toolsSidePad, ViewGroup.LayoutParams.MATCH_PARENT));
            int from = p * perPage, to = Math.min(tiles.size(), from + perPage);
            for (int i = from; i < to; i += cols) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowH);
                rlp.topMargin = i == from ? 0 : rowGap;
                page.addView(row, rlp);
                int tileW = (pageW - (cols - 1) * colGap) / cols;
                for (int j = i; j < Math.min(to, i + cols); j++) {
                    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(tileW, ViewGroup.LayoutParams.MATCH_PARENT);
                    if (j > i) tlp.leftMargin = colGap;
                    View tile = buildToolTile(tiles.get(j), rowH);
                    toolTileIds.add(tiles.get(j));
                    toolTileViews.add(tile);
                    row.addView(tile, tlp);
                }
            }
        }

        FrameLayout bottom = new FrameLayout(this);
        bottom.setPadding(toolsSidePad, 0, toolsSidePad, 0);
        LinearLayout.LayoutParams bottomLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, bottomRowH);
        bottomLp.topMargin = dp(8);
        toolsGrid.addView(bottom, bottomLp);

        final LinearLayout dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        if (pages > 1) {
            for (int p = 0; p < pages; p++) {
                View dot = new View(this);
                dot.setBackground(roundedBg(labelC(), 4));
                dot.setAlpha(p == Math.min(toolsPage, pages - 1) ? 0.9f : 0.3f);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(6), dp(6));
                dlp.leftMargin = dp(3);
                dlp.rightMargin = dp(3);
                dots.addView(dot, dlp);
            }
        }
        bottom.addView(dots, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        pager.setPageListener(page -> {
            toolsPage = page;
            for (int p = 0; p < dots.getChildCount(); p++) dots.getChildAt(p).setAlpha(p == page ? 0.9f : 0.3f);
        });
        // A refresh (a tool moved, edit mode switched) stays on the page the user is on.
        toolsPage = Math.min(toolsPage, pages - 1);
        if (toolsPage > 0) {
            final int keep = toolsPage;
            pager.post(() -> pager.scrollTo(keep * pager.getWidth(), 0));
        }

        FrameLayout edit = new FrameLayout(this);
        GradientDrawable editBg = new GradientDrawable();
        // Same 12dp corners as the mic and close buttons.
        editBg.setCornerRadius(dp(12));
        if (toolsEditMode) editBg.setColor(pressedC());
        else editBg.setStroke(Math.max(1, dp(1)), (labelC() & 0x00FFFFFF) | (110 << 24));
        edit.setBackground(editBg);
        ModernIconView editIcon = new ModernIconView(this,
                toolsEditMode ? ModernIconView.ICON_CHECK : ModernIconView.ICON_EDIT_PENCIL, labelC(), Color.TRANSPARENT);
        editIcon.setBold(true);
        editIcon.setStyle(1f / 0.828f, 1.7f);
        edit.addView(editIcon, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        edit.setContentDescription(toolsEditMode ? "Done" : "Edit");
        edit.setOnClickListener(v -> {
            soundController.playKeyClick();
            toolsEditMode = !toolsEditMode;
            refreshToolsPanel();
        });
        bottom.addView(edit, new FrameLayout.LayoutParams(dp(71), bottomRowH, Gravity.END | Gravity.CENTER_VERTICAL));
    }

    private View buildToolTile(final String id, int height) {
        String text = toolLabel(id);
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        final boolean rtl = android.text.BidiFormatter.getInstance().isRtl(text);
        tile.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        GradientDrawable bg = new GradientDrawable();
        // A switched-on tool (incognito) keeps the toolbar's "on" fill until it's tapped off.
        bg.setColor(toolSwitchedOn(id) && keyboardView != null ? keyboardView.getToolActiveColor(keyBgC()) : keyBgC());
        // Between sharp and round, the same 12dp corners as the emoji and GIF search fields.
        bg.setCornerRadius(dp(12));
        tile.setBackground(bg);
        // Plain left/right paddings: relative ones set before the tile is attached could stay
        // resolved left-to-right, which pulled Arabic labels up against their icons.
        int padStart = dp(13), padEnd = toolsEditMode ? dp(8) : dp(12);
        tile.setPadding(rtl ? padEnd : padStart, 0, rtl ? padStart : padEnd, 0);
        ModernIconView icon = new ModernIconView(this, StripTools.iconType(id), labelC(), Color.TRANSPARENT);
        icon.setStyle(1f / 0.828f, 1.7f);
        tile.addView(icon, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(labelC());
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        label.setPadding(rtl ? dp(2) : dp(13), 0, rtl ? dp(13) : dp(2), 0);
        label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        tile.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        final boolean barTool = StripTools.canBeInBar(id);
        if (toolsEditMode && barTool) {
            tile.addView(editBadge(true), new LinearLayout.LayoutParams(dp(22), dp(22)));
        }
        boolean usable = toolUsable(id);
        if (!usable && !toolsEditMode) {
            tile.setAlpha(0.4f);
            // Greyed out and not pressable (one-handed on a big screen, emoji in a password);
            // GIF and stickers keep their tap to explain.
            if (!explainsWhenGrey(id)) tile.setEnabled(false);
        }
        tile.setOnClickListener(v -> {
            if (toolsEditMode && !barTool) return; // not addable to the bar
            soundController.playKeyClick();
            if (toolsEditMode) toggleBarTool(id);
            else runTool(id);
        });
        attachToolDrag(tile, id, false);
        return tile;
    }

    /** A small round + (add to the bar) or − (take it off the bar). */
    private View editBadge(boolean add) {
        TextView b = new TextView(this);
        b.setText(add ? "+" : "−");
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(shellC());
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(labelC());
        b.setBackground(dot);
        return b;
    }

    private View toolDragFloat;
    private String toolDragId;
    private boolean toolDragFromBar;
    /** The panel's tiles as laid out, for dropping a dragged tool onto one to take its place. */
    private final List<String> toolTileIds = new ArrayList<>();
    private final List<View> toolTileViews = new ArrayList<>();
    private ToolsPager toolsPager;
    private int toolsPage;
    private View toolDropTarget;
    /** -1 or 1 while a dragged tool is held at the pages' left or right edge, else 0. */
    private int toolEdgeDir;
    private final Runnable toolEdgeFlip = new Runnable() {
        @Override
        public void run() {
            if (toolDragFloat == null || toolEdgeDir == 0 || toolsPager == null) return;
            // As on a launcher's home screen: held at an edge, the pages turn, again and again.
            toolsPager.turnPage(toolEdgeDir);
            uiHandler.postDelayed(this, 900);
        }
    };

    /** In edit mode a tool can be dragged: from the tiles onto the bar (at the spot it's let go),
     *  along the bar to reorder it, or off the bar to take it away. A tap still adds or removes. */
    private void attachToolDrag(final View v, final String id, final boolean fromBar) {
        final int slop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        final float[] down = new float[2];
        // A tile on the pages starts its drag on a long press or a mostly vertical move,
        // so a sideways swipe still turns the page (like a launcher's home screen).
        final Runnable longPress = () -> {
            if (toolsEditMode && toolDragFloat == null && v.isPressed()) {
                v.setPressed(false);
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                startToolDrag(v, id, fromBar);
                moveToolDrag(down[0], down[1]);
            }
        };
        v.setOnTouchListener((view, e) -> {
            if (!toolsEditMode) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down[0] = e.getRawX();
                    down[1] = e.getRawY();
                    view.setPressed(true);
                    if (!fromBar) view.postDelayed(longPress, android.view.ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (toolDragFloat == null) {
                        float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
                        if (Math.hypot(dx, dy) < slop) return true;
                        if (!fromBar && Math.abs(dx) > Math.abs(dy)) {
                            // Sideways: leave it to the pages.
                            view.removeCallbacks(longPress);
                            view.setPressed(false);
                            return false;
                        }
                        view.removeCallbacks(longPress);
                        view.setPressed(false);
                        startToolDrag(view, id, fromBar);
                    }
                    moveToolDrag(e.getRawX(), e.getRawY());
                    return true;
                case MotionEvent.ACTION_UP:
                    view.removeCallbacks(longPress);
                    if (toolDragFloat == null) {
                        if (view.isPressed()) view.performClick();
                        view.setPressed(false);
                    } else endToolDrag(e.getRawX(), e.getRawY(), false);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    view.removeCallbacks(longPress);
                    view.setPressed(false);
                    if (toolDragFloat != null) endToolDrag(e.getRawX(), e.getRawY(), true);
                    return true;
                default:
                    return true;
            }
        });
    }

    private void startToolDrag(View source, String id, boolean fromBar) {
        if (rootContainer == null) return;
        source.getParent().requestDisallowInterceptTouchEvent(true);
        source.setAlpha(0.3f);
        toolDragId = id;
        toolDragFromBar = fromBar;
        ModernIconView f = new ModernIconView(this, StripTools.iconType(id), labelC(), keyBgC());
        f.setPillBackground(true);
        f.setBold(true);
        f.setStyle(0.75f, 1.7f);
        f.setElevation(dp(6));
        rootContainer.addView(f, new FrameLayout.LayoutParams(dp(48), dp(48)));
        toolDragFloat = f;
    }

    private void moveToolDrag(float rawX, float rawY) {
        if (toolDragFloat == null) return;
        int[] o = new int[2];
        rootContainer.getLocationOnScreen(o);
        toolDragFloat.setTranslationX(rawX - o[0] - dp(24));
        toolDragFloat.setTranslationY(rawY - o[1] - dp(24));
        boolean overBar = overToolsBar(rawY);
        // Share can't go in the bar, so the bar doesn't light up for it.
        toolsHeaderTools.setBackground(overBar && StripTools.canBeInBar(toolDragId) ? roundedBg(pressedC(), 12) : null);
        View under = overBar ? null : toolTileViewAt(rawX, rawY);
        // Its own tile isn't a place to drop it.
        if (under != null && toolDragId != null && toolDragId.equals(toolTileIds.get(toolTileViews.indexOf(under)))) under = null;
        setToolDropTarget(under);
        int edge = 0;
        if (!overBar && toolsPager != null) {
            int[] g = new int[2];
            toolsPager.getLocationOnScreen(g);
            if (rawX < g[0] + dp(28)) edge = -1;
            else if (rawX > g[0] + toolsPager.getWidth() - dp(28)) edge = 1;
        }
        if (edge != toolEdgeDir) {
            toolEdgeDir = edge;
            uiHandler.removeCallbacks(toolEdgeFlip);
            if (edge != 0) uiHandler.postDelayed(toolEdgeFlip, 600);
        }
    }

    /** The tile under the finger on the page that's showing, or null. */
    private View toolTileViewAt(float rawX, float rawY) {
        int[] o = new int[2];
        for (View t : toolTileViews) {
            t.getLocationOnScreen(o);
            if (rawX >= o[0] && rawX < o[0] + t.getWidth() && rawY >= o[1] && rawY < o[1] + t.getHeight()) return t;
        }
        return null;
    }

    /** Outlines the tile a dragged tool would take the place of. */
    private void setToolDropTarget(View t) {
        if (t == toolDropTarget) return;
        if (toolDropTarget != null && toolDropTarget.getBackground() instanceof GradientDrawable) {
            ((GradientDrawable) toolDropTarget.getBackground()).setStroke(0, Color.TRANSPARENT);
        }
        toolDropTarget = t;
        if (t != null && t.getBackground() instanceof GradientDrawable) {
            ((GradientDrawable) t.getBackground()).setStroke(dp(2), (labelC() & 0x00FFFFFF) | 0x88000000);
        }
    }

    private boolean overToolsBar(float rawY) {
        int[] h = new int[2];
        toolsHeaderTools.getLocationOnScreen(h);
        return rawY < h[1] + toolsHeaderTools.getHeight() + dp(12);
    }

    private void endToolDrag(float rawX, float rawY, boolean cancelled) {
        if (toolDragFloat != null) rootContainer.removeView(toolDragFloat);
        toolDragFloat = null;
        toolsHeaderTools.setBackground(null);
        View dropTile = toolDropTarget;
        setToolDropTarget(null);
        toolEdgeDir = 0;
        uiHandler.removeCallbacks(toolEdgeFlip);
        String id = toolDragId;
        boolean fromBar = toolDragFromBar;
        toolDragId = null;
        if (id == null || cancelled) {
            refreshToolsPanel();
            return;
        }
        List<String> bar = new ArrayList<>(keyboardPrefs.getStripTools(gifToolAvailable()));
        boolean overBar = overToolsBar(rawY);
        if (overBar && !StripTools.canBeInBar(id)) {
            refreshToolsPanel();
            return;
        }
        if (overBar) {
            // Insert where the finger is: after every other bar icon whose middle is to its left.
            List<String> shown = new ArrayList<>(bar);
            bar.remove(id);
            int[] h = new int[2];
            toolsHeaderTools.getLocationOnScreen(h);
            int at = 0;
            for (int i = 0; i < shown.size() && i < toolsHeaderTools.getChildCount(); i++) {
                View c = toolsHeaderTools.getChildAt(i);
                float mid = h[0] + c.getLeft() + c.getTranslationX() + c.getWidth() / 2f;
                if (!shown.get(i).equals(id) && mid < rawX) at++;
            }
            if (!fromBar && bar.size() >= StripTools.MAX_IN_BAR) {
                showKbToast(uiText("الشريط ممتلئ، شيل أداة أول",
                        "The bar is full; remove a tool first",
                        "La barra está llena; quita una herramienta primero"));
                refreshToolsPanel();
                return;
            }
            bar.add(Math.min(at, bar.size()), id);
        } else {
            // Dropped on a tile: the tool takes that tile's place and the rest move along,
            // the same order on every screen size.
            int t = dropTile != null ? toolTileViews.indexOf(dropTile) : -1;
            String target = t >= 0 ? toolTileIds.get(t) : null;
            boolean moved = target != null && !target.equals(id);
            if (moved) {
                List<String> order = keyboardPrefs.getToolsOrder(gifToolAvailable());
                int at = order.indexOf(target);
                order.remove(id);
                order.add(Math.min(at, order.size()), id);
                keyboardPrefs.setToolsOrder(order);
            }
            if (fromBar) bar.remove(id);
            else if (!moved) {
                refreshToolsPanel();
                return;
            }
        }
        soundController.playKeyClick();
        keyboardPrefs.setStripTools(bar);
        updateStripTools();
        refreshToolsPanel();
    }

    private void toggleBarTool(String id) {
        List<String> bar = new ArrayList<>(keyboardPrefs.getStripTools(gifToolAvailable()));
        if (bar.contains(id)) {
            bar.remove(id);
        } else if (bar.size() >= StripTools.MAX_IN_BAR) {
            showKbToast(uiText("الشريط ممتلئ، شيل أداة أول",
                    "The bar is full; remove a tool first",
                    "La barra está llena; quita una herramienta primero"));
            return;
        } else {
            bar.add(id);
        }
        keyboardPrefs.setStripTools(bar);
        updateStripTools();
        refreshToolsPanel();
    }

    @Override
    public void onToggleClipboardMenu() {
        try {
            dismissClipMenu();
            if (gifSearchFocused) closeGifSearchKeyboard(false);
            if (gifPanelShown) hideGifPanel();
            if (kaomojiPanelShown) hideKaomojiPanel();
            if (translateBarActive) closeTranslateBar(true);

            // Rebuild Quick-Tools grid so live states (One-handed / Floating) stay synced.
            if (rootContainer != null) {
                if (quickToolsDrawerView != null) rootContainer.removeView(quickToolsDrawerView);
                quickToolsDrawerView = buildQuickToolsDrawer();
                rootContainer.addView(quickToolsDrawerView);
            }
            matchDrawerHeightToKeyboard(quickToolsDrawerView);
            keyboardView.setVisibility(View.GONE);
            clipboardDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
            if (quickToolsDrawerView != null) {
                quickToolsDrawerView.setVisibility(View.VISIBLE);
                fadeIn(quickToolsDrawerView, 10, 220);
            }
            syncKeyboardOverlaysAndMargins();
            updateInlineStripVisibility();
            updateOneHandedSwitchButton();
            forceWindowRepaintAfterResize();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onToggleClipboardMenu()", e);
            showKeyboardMain();
        }
    }

    private void openClipboardDrawer() {
        try {
            dismissClipMenu();
            if (gifSearchFocused) closeGifSearchKeyboard(false);
            if (gifPanelShown) hideGifPanel();
            if (kaomojiPanelShown) hideKaomojiPanel();
            if (translateBarActive) closeTranslateBar(true);

            updateAbcBackLabels(keyboardView == null || keyboardView.isArabic());
            exitClipMultiSelectMode();
            showTextEditPanel(false);
            refreshClipboardDrawerList();
            if (clipScroll != null) clipScroll.scrollTo(0, 0);
            matchDrawerHeightToKeyboard(clipboardDrawerView);
            refreshBottomBarGeometry();
            keyboardView.setVisibility(View.GONE);
            if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            if (toolsPanelView != null) toolsPanelView.setVisibility(View.GONE);
            clipboardDrawerView.setVisibility(View.VISIBLE);
            applyNavigationBarColor();
            fadeIn(clipboardDrawerView, 10, 220);
            syncKeyboardOverlaysAndMargins();
            updateInlineStripVisibility();
            updateOneHandedSwitchButton();
            forceWindowRepaintAfterResize();
            tryCaptureScreenshotClip(true);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openClipboardDrawer()", e);
            showKeyboardMain();
        }
    }

    private void openTextEditingDrawer() {
        try {
            dismissClipMenu();
            if (gifSearchFocused) closeGifSearchKeyboard(false);
            if (gifPanelShown) hideGifPanel();
            if (kaomojiPanelShown) hideKaomojiPanel();
            if (translateBarActive) closeTranslateBar(true);

            updateAbcBackLabels(keyboardView == null || keyboardView.isArabic());
            exitClipMultiSelectMode();
            showTextEditPanel(true);
            matchDrawerHeightToKeyboard(clipboardDrawerView);
            keyboardView.setVisibility(View.GONE);
            if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            clipboardDrawerView.setVisibility(View.VISIBLE);
            fadeIn(clipboardDrawerView, 10, 220);
            syncKeyboardOverlaysAndMargins();
            updateInlineStripVisibility();
            updateOneHandedSwitchButton();
            forceWindowRepaintAfterResize();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openTextEditingDrawer()", e);
            showKeyboardMain();
        }
    }

    private void openTranslateBar() {
        try {
            dismissClipMenu();
            if (gifSearchFocused) closeGifSearchKeyboard(false);
            if (gifPanelShown) hideGifPanel();
            if (kaomojiPanelShown) hideKaomojiPanel();
            translateBarActive = true;
            translateLangSearchActive = false;
            translateLangQuery.setLength(0);
            translateInputBuilder.setLength(0);
            translateLastOutput = "";
            updateTranslateBarUi();
            keyboardView.setVisibility(View.VISIBLE);
            if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
            clipboardDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            syncKeyboardOverlaysAndMargins();
            updateInlineStripVisibility();
            updateOneHandedSwitchButton();
            forceWindowRepaintAfterResize();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openTranslateBar()", e);
            showKeyboardMain();
        }
    }

    private void closeTranslateBar(boolean commit) {
        if (!translateBarActive) return;
        uiHandler.removeCallbacks(translateDebounceRunnable);
        if (commit) {
            InputConnection ic = getCurrentInputConnection();
            String finalOut = !translateLastOutput.isEmpty() ? translateLastOutput : translateInputBuilder.toString();
            if (ic != null) {
                try {
                    if (!finalOut.isEmpty()) {
                        ic.commitText(finalOut, 1);
                    } else {
                        ic.finishComposingText();
                    }
                    invalidateTextCache();
                } catch (Exception ignored) {}
            }
        } else {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                try {
                    ic.setComposingText("", 1);
                    ic.finishComposingText();
                    invalidateTextCache();
                } catch (Exception ignored) {}
            }
        }
        translateBarActive = false;
        translateLangSearchActive = false;
        translateLangQuery.setLength(0);
        translateInputBuilder.setLength(0);
        translateLastOutput = "";
        updateTranslateBarUi();
        syncKeyboardOverlaysAndMargins();
        forceWindowRepaintAfterResize();
    }

    private boolean shotObserverRegistered = false;
    private final Runnable shotObserverRunnable = () -> tryCaptureScreenshotClip(true);
    private final android.database.ContentObserver shotObserver =
            new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {

                    uiHandler.removeCallbacks(shotObserverRunnable);
                    uiHandler.postDelayed(shotObserverRunnable, 700L);
                }
            };

    private void registerShotObserverIfNeeded() {
        if (shotObserverRegistered) return;
        if (!keyboardPrefs.isScreenshotClipEnabled() || !ScreenshotClip.hasPermission(this)) return;
        try {
            getContentResolver().registerContentObserver(
                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, shotObserver);
            shotObserverRegistered = true;
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "registerShotObserverIfNeeded()", e);
        }
    }

    private void unregisterShotObserver() {
        uiHandler.removeCallbacks(shotObserverRunnable);
        if (!shotObserverRegistered) return;
        try {
            getContentResolver().unregisterContentObserver(shotObserver);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "unregisterShotObserver()", e);
        }
        shotObserverRegistered = false;
    }

    // The thumbnail is cleared when the keyboard closes; if the screenshot card shows again
    // without it (switching apps quickly), load it again in the background.
    private boolean shotThumbLoading = false;

    private void ensureShotThumb() {
        if (keyboardView == null || keyboardView.hasScreenshotThumb() || shotThumbLoading) return;
        shotThumbLoading = true;
        final android.content.Context appCtx = getApplicationContext();
        try {
            ioExecutor.execute(() -> {
                final android.graphics.Bitmap thumb = ScreenshotClip.loadSmallThumb(appCtx, 160);
                uiHandler.post(() -> {
                    shotThumbLoading = false;
                    if (thumb != null && keyboardView != null && hasValidShotChip()) {
                        keyboardView.setScreenshotThumb(thumb);
                    }
                });
            });
        } catch (Exception e) {
            shotThumbLoading = false;
            AppLogger.log("BlackBerryImeService", "ensureShotThumb()", e);
        }
    }

    private void tryCaptureScreenshotClip(boolean force) {
        if (!keyboardPrefs.isScreenshotClipEnabled()) return;
        if (!ScreenshotClip.hasPermission(this)) return;

        long now = SystemClock.elapsedRealtime();
        if (!force && now - lastShotCheckTime < 3000L) return;
        lastShotCheckTime = now;
        final android.content.Context appCtx = getApplicationContext();
        try {
            ioExecutor.execute(() -> {
                boolean changed = ScreenshotClip.captureLatest(appCtx);
                final android.graphics.Bitmap thumb = changed ? ScreenshotClip.loadSmallThumb(appCtx, 160) : null;
                if (changed) {
                    uiHandler.post(() -> {
                        if (keyboardView != null) keyboardView.setScreenshotThumb(thumb);
                        if (keyboardPrefs.isClipChipEnabled()) {
                            clipChipText = null;
                            screenshotChipActive = true;
                            chipsFresh = true;
                            screenshotChipTime = SystemClock.elapsedRealtime();
                            uiHandler.removeCallbacks(clipChipExpiry);
                            uiHandler.postDelayed(clipChipExpiry, SHOT_CHIP_MS + 100L);
                            refreshPredictions();
                            updateInlineStripVisibility();
                        }
                        if (clipboardDrawerView != null && clipboardDrawerView.getVisibility() == View.VISIBLE) {
                            refreshClipboardDrawerList();
                        }
                    });
                }
            });
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "tryCaptureScreenshotClip()", e);
        }
    }

    private View kbToastView;
    private final Runnable kbToastHide = () -> {
        View v = kbToastView;
        if (v == null) return;
        kbToastView = null;
        v.animate().alpha(0f).setDuration(180).withEndAction(() -> {
            if (rootContainer != null) rootContainer.removeView(v);
        }).start();
    };

    /** Small themed message shown inside the keyboard window (a system toast can end up hidden behind it). */
    private void showKbToast(CharSequence msg) {
        if (rootContainer == null) return;
        uiHandler.removeCallbacks(kbToastHide);
        if (kbToastView != null) { rootContainer.removeView(kbToastView); kbToastView = null; }
        TextView tv = new TextView(this);
        tv.setText(msg);
        // Light key labels mean a dark theme: dark glass there, white glass on light themes.
        boolean dark = Color.luminance(labelC()) > 0.5f;
        tv.setTextColor(GlassToast.textColor(dark));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(3);
        tv.setPadding(dp(16), dp(10), dp(16), dp(10));
        tv.setBackground(GlassToast.background(getResources().getDisplayMetrics().density, 22, dark));
        tv.setElevation(dp(10));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        lp.leftMargin = dp(20);
        lp.rightMargin = dp(20);
        rootContainer.addView(tv, lp);
        kbToastView = tv;
        tv.setAlpha(0f);
        tv.animate().alpha(1f).setDuration(180).start();
        uiHandler.postDelayed(kbToastHide, 2200);
    }

    /** True when the focused field accepts GIFs (image/gif or image/*). Unknown (old Android or no
     *  editor info) counts as yes so nothing that worked before is blocked. */
    private boolean editorAcceptsGif() {
        EditorInfo info = getCurrentInputEditorInfo();
        if (info == null || Build.VERSION.SDK_INT < 25) return true;
        if (info.contentMimeTypes == null) return false;
        for (String mime : info.contentMimeTypes) {
            if (mime != null && (mime.equalsIgnoreCase("image/gif") || mime.equalsIgnoreCase("image/*"))) return true;
        }
        return false;
    }

    private boolean editorAcceptsScreenshot() {
        EditorInfo info = getCurrentInputEditorInfo();
        if (info == null || Build.VERSION.SDK_INT < 25) return true;
        if (info.contentMimeTypes == null) return false;
        for (String mime : info.contentMimeTypes) {
            if (mime != null && (mime.equalsIgnoreCase("image/jpeg") || mime.equalsIgnoreCase("image/png")
                    || mime.equalsIgnoreCase("image/*"))) return true;
        }
        return false;
    }

    private void useScreenshotClip() {
        if (!ScreenshotClip.exists(this)) return;
        if (!editorAcceptsScreenshot()) {
            showKbToast(uiText("هذا التطبيق لا يتيح إرسال لقطة شاشة هنا",
                    "This app doesn't allow sending screenshots here",
                    "Esta aplicación no permite enviar capturas aquí"));
            return;
        }
        Uri uri = ScreenshotClip.contentUri(this);
        boolean committedInline = false;
        EditorInfo info = getCurrentInputEditorInfo();
        InputConnection ic = getCurrentInputConnection();
        if (Build.VERSION.SDK_INT >= 25 && ic != null && info != null && info.contentMimeTypes != null) {
            for (String mime : info.contentMimeTypes) {
                if (mime != null && (mime.equalsIgnoreCase("image/jpeg") || mime.equalsIgnoreCase("image/*"))) {
                    try {
                        grantUriPermission(info.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        InputContentInfo ici = new InputContentInfo(uri,
                                new ClipDescription("Screenshot", new String[]{"image/jpeg"}), null);
                        committedInline = ic.commitContent(ici, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
                    } catch (Exception e) {
                        AppLogger.log("BlackBerryImeService", "useScreenshotClip()", e);
                    }
                    break;
                }
            }
        }
        if (!committedInline) {
            try {
                ClipData cd = ClipData.newUri(getContentResolver(), "Screenshot", uri);
                if (clipboardManager != null) clipboardManager.setPrimaryClip(cd);
                showKbToast(uiText("تم نسخ لقطة الشاشة — اضغط لصق هنا",
                        "Screenshot copied — paste it here",
                        "Captura copiada — toca para pegarla aquí"));
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "useScreenshotClip()", e);
            }
        }
        soundController.playKeyClick();
        showKeyboardMain();
    }

    /** Just the screenshot preview itself — no title/subtitle text, sized by whatever slot the caller gives it. */
    private View buildScreenshotThumbRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        GradientDrawable cardBg = roundedBg(keyBgC(), 14);
        cardBg.setStroke(dp(1), keyDividerC());
        row.setBackground(cardBg);
        row.setPadding(dp(4), dp(4), dp(4), dp(4));

        ImageView thumb = new ImageView(this);
        // Taller than wide, like the portrait screenshot it's previewing — not a flat landscape strip.
        thumb.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(140)));
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(roundedBg(shellC(), 12));
        thumb.setClipToOutline(true);
        try {
            Bitmap bmp = BitmapFactory.decodeFile(ScreenshotClip.file(this).getAbsolutePath());
            if (bmp != null) thumb.setImageBitmap(bmp);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "buildScreenshotThumbRow()", e);
        }

        row.setOnClickListener(v -> useScreenshotClip());
        row.setOnLongClickListener(v -> {
            showThemedMenu(v, buildMenuItemView(ModernIconView.ICON_TRASH, uiText("حذف", "Delete", "Eliminar"), () -> {
                ScreenshotClip.clear(this);
                clearClipChip();
                refreshClipboardDrawerList();
                refreshPredictions();
            }));
            return true;
        });
        row.addView(thumb);
        return row;
    }

    @Override
    public void onToggleEmoji() {
        dismissClipMenu();
        if (gifSearchFocused) closeGifSearchKeyboard(false);
        if (gifPanelShown) hideGifPanel();
        if (kaomojiPanelShown) hideKaomojiPanel();
        if (translateBarActive) closeTranslateBar(true);
        refreshBottomBarGeometry();

        suppressEmojiTabScrollSync = true;
        rebuildEmojiSections();
        updateAbcBackLabels(keyboardView == null || keyboardView.isArabic());
        scrollEmojiToStart();
        matchEmojiDrawerHeight();
        showEmojiBar();
        selectEmojiBarTab(kaomojiShown ? BAR_TAB_KAOMOJI : stickerShown ? BAR_TAB_STICKER
                : gifPanelShown ? BAR_TAB_GIF : BAR_TAB_EMOJI);
        keyboardView.setVisibility(View.GONE);
        clipboardDrawerView.setVisibility(View.GONE);
        if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
        if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
        if (gifTabView != null) gifTabView.setVisibility(keyboardPrefs.isGifTabEnabled() ? View.VISIBLE : View.GONE);
        if (stickerTabView != null) stickerTabView.setVisibility(keyboardPrefs.isStickerTabEnabled() ? View.VISIBLE : View.GONE);
        fitEmojiBarTabs();
        emojiDrawerView.setVisibility(View.VISIBLE);
        for (ModernIconView b : panelBackBtns) {
            b.setColors(labelC(), Color.TRANSPARENT);
            b.setBackground(roundedBg(panelButtonC(), 12));
        }
        emojiDrawerView.animate().cancel();
        emojiDrawerView.setAlpha(1f);
        emojiDrawerView.setTranslationY(0f);
        syncKeyboardOverlaysAndMargins();
        if (toolsPanelView != null) toolsPanelView.setVisibility(View.GONE);
        applyNavigationBarColor();
        rollSmileyTab();
        updateInlineStripVisibility();
        updateOneHandedSwitchButton();
        forceWindowRepaintAfterResize();
    }

    private LinearLayout buildQuickToolsDrawer() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        setShellBackground(container);
        container.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(304)));
        container.setVisibility(View.GONE);

        // Top quick-access bar: ✕ | Text editing | Translate | Clipboard | Voice
        LinearLayout topStrip = new LinearLayout(this);
        topStrip.setOrientation(LinearLayout.HORIZONTAL);
        topStrip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        topStrip.setGravity(Gravity.CENTER_VERTICAL);
        topStrip.setBackgroundColor(sugBarC());
        topStrip.setPadding(dp(8), dp(6), dp(8), dp(6));

        ModernIconView closeBtn = new ModernIconView(this, ModernIconView.ICON_CLOSE, labelC(), pillCLight());
        closeBtn.setPillBackground(true);
        closeBtn.setStyle(0.72f, 2.0f);
        closeBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });
        topStrip.addView(closeBtn, new LinearLayout.LayoutParams(dp(38), dp(36)));

        int[] quickIcons = {
                ModernIconView.ICON_TEXT_CURSOR,
                ModernIconView.ICON_GLOBE_LANG,
                ModernIconView.ICON_CLIPBOARD_PAD,
                ModernIconView.ICON_MIC
        };
        Runnable[] quickActions = {
                this::openTextEditingDrawer,
                this::openTranslateBar,
                this::openClipboardDrawer,
                () -> {
                    showKeyboardMain();
                    try { onVoiceInputRequested(); } catch (Exception ignored) {}
                }
        };
        for (int i = 0; i < quickIcons.length; i++) {
            final Runnable act = quickActions[i];
            ModernIconView btn = new ModernIconView(this, quickIcons[i], labelC(), Color.TRANSPARENT);
            btn.setStyle(0.72f, 1.8f);
            btn.setOnClickListener(v -> {
                soundController.playKeyClick();
                act.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            lp.leftMargin = dp(4);
            topStrip.addView(btn, lp);
        }
        container.addView(topStrip);

        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            View rgbBar = new View(this);
            rgbBar.setBackground(BlackBerryKeyboardView.newNeoRgbAccentStripDrawable(
                    keyboardPrefs != null ? keyboardPrefs.getRgbLedPalette() : KeyboardPreferences.RGB_PALETTE_RAINBOW,
                    keyboardPrefs != null ? keyboardPrefs.getRgbSingleColor() : KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR));
            container.addView(rgbBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        }

        // 2-column scrollable grid of Material 3 action tiles
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(12), dp(12), dp(12), dp(12));

        boolean oneHandActive = keyboardPrefs != null && !keyboardPrefs.isFloatingKeyboardEnabled() && oneHandedModeNow() != 0;
        boolean floatingActive = keyboardPrefs != null && keyboardPrefs.isFloatingKeyboardEnabled();

        List<Object[]> tileList = new ArrayList<>();
        tileList.add(new Object[]{ModernIconView.ICON_THEME_PALETTE, uiText("الثيمات", "Theme", "Tema"), false, (Runnable) this::openThemeSettingsFromKeyboard});
        tileList.add(new Object[]{ModernIconView.ICON_EMOJI_SMILE, "GIF", false, (Runnable) this::openGifFromQuickTools});
        if (BkeyCameraOcrHelper.isSupported()) {
            tileList.add(new Object[]{ModernIconView.ICON_CLIPBOARD_PAD, uiText("مسح النص", "Scan text", "Escanear texto"), false, (Runnable) this::launchCameraOcrFromKeyboard});
        }
        tileList.add(new Object[]{ModernIconView.ICON_SETTINGS_GEAR, uiText("الإعدادات", "Settings", "Ajustes"), false, (Runnable) this::openAppSettingsActivity});
        tileList.add(new Object[]{ModernIconView.ICON_ONE_HAND, uiText("يد واحدة", "One-handed", "Una mano"), oneHandActive, (Runnable) () -> {
            if (keyboardPrefs.isFloatingKeyboardEnabled()) {
                keyboardPrefs.setFloatingKeyboardEnabled(false);
            }
            int cur = keyboardPrefs.getOneHandedMode();
            keyboardPrefs.setOneHandedMode(cur == 0 ? 2 : 0);
            applyOneHandedMode();
            showKeyboardMain();
        }});
        tileList.add(new Object[]{ModernIconView.ICON_EXPAND_CORNERS, uiText("لوحة عائمة", "Floating", "Flotante"), floatingActive, (Runnable) () -> {
            boolean next = !keyboardPrefs.isFloatingKeyboardEnabled();
            keyboardPrefs.setFloatingKeyboardEnabled(next);
            if (next) keyboardPrefs.setOneHandedMode(0);
            applyOneHandedMode();
            showKeyboardMain();
        }});
        tileList.add(new Object[]{ModernIconView.ICON_TEXT_CURSOR, uiText("تحرير النص", "Text editing", "Edición"), false, (Runnable) this::openTextEditingDrawer});
        boolean fontActive = keyboardPrefs != null && keyboardPrefs.getUnicodeFontStyle() != BkeyUnicodeFonts.STYLE_NORMAL;
        tileList.add(new Object[]{ModernIconView.ICON_TEXT_CORRECTION, uiText("الخطوط Aa", "Aa Fonts", "Fuentes Aa"), fontActive, (Runnable) this::openFontPickerDrawer});
        Object[][] tiles = tileList.toArray(new Object[0][]);

        int accentFill = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                ? neoDrawerAccentC(0xFF)
                : Color.parseColor("#2563EB");

        for (int i = 0; i < tiles.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(10);
            for (int c = 0; c < 2 && (i + c) < tiles.length; c++) {
                Object[] t = tiles[i + c];
                int iconType = (Integer) t[0];
                String label = (String) t[1];
                boolean active = (Boolean) t[2];
                final Runnable action = (Runnable) t[3];

                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.HORIZONTAL);
                tile.setGravity(Gravity.CENTER_VERTICAL);
                tile.setPadding(dp(14), dp(14), dp(14), dp(14));
                int bgFill = active ? ((accentFill & 0x00FFFFFF) | 0x33000000) : keyBgC();
                GradientDrawable bg = roundedBg(bgFill, 16);
                if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
                    bg.setColor(active ? bgFill : BlackBerryKeyboardView.NEO_RGB_KEY_BG);
                    bg.setStroke(dp(active ? 2 : 1), active ? accentFill : neoDrawerAccentC(0x77));
                } else {
                    bg.setStroke(dp(active ? 2 : 1), active ? accentFill : keyDividerC());
                }
                tile.setBackground(bg);

                ModernIconView iv = new ModernIconView(this, iconType, active ? accentFill : labelC(), Color.TRANSPARENT);
                iv.setStyle(0.78f, 1.9f);
                tile.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));

                TextView tv = new TextView(this);
                tv.setText(label);
                tv.setTextColor(labelC());
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setSingleLine(true);
                tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tlp.leftMargin = dp(10);
                tile.addView(tv, tlp);

                tile.setOnClickListener(v -> {
                    soundController.playKeyClick();
                    action.run();
                });

                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c == 0) tileLp.rightMargin = dp(10);
                row.addView(tile, tileLp);
            }
            grid.addView(row, rlp);
        }
        scroll.addView(grid);
        container.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return container;
    }

    private LinearLayout buildTranslateBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(sugBarC());
        bar.setPadding(dp(8), dp(4), dp(8), dp(4));
        bar.setVisibility(View.GONE);

        // Top row: ← [Source ▾] ⇄ [Target ▾]  status
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        ModernIconView backBtn = new ModernIconView(this, ModernIconView.ICON_BACK_ARROW, labelC(), Color.TRANSPARENT);
        backBtn.setStyle(0.75f, 2.0f);
        backBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            closeTranslateBar(true);
        });
        topRow.addView(backBtn, new LinearLayout.LayoutParams(dp(34), dp(32)));

        TextView srcBtn = new TextView(this);
        srcBtn.setTextColor(labelC());
        srcBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        srcBtn.setTypeface(Typeface.DEFAULT_BOLD);
        srcBtn.setGravity(Gravity.CENTER);
        srcBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        srcBtn.setBackground(roundedBg(pillC(), 12));
        srcBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            showTranslateLangPicker(v, true);
        });
        translateSourceBtn = srcBtn;
        topRow.addView(srcBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)));

        TextView swapBtn = new TextView(this);
        swapBtn.setText("⇄");
        swapBtn.setTextColor(labelC());
        swapBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        swapBtn.setGravity(Gravity.CENTER);
        swapBtn.setPadding(dp(8), 0, dp(8), 0);
        swapBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            String s = keyboardPrefs.getTranslateSourceLang();
            String t = keyboardPrefs.getTranslateTargetLang();
            if ("auto".equalsIgnoreCase(s)) s = "en";
            keyboardPrefs.setTranslateSourceLang(t);
            keyboardPrefs.setTranslateTargetLang(BkeyTranslateHelper.normalizeTargetCode(s));
            updateTranslateBarUi();
            scheduleLiveTranslation();
        });
        topRow.addView(swapBtn, new LinearLayout.LayoutParams(dp(34), dp(30)));

        TextView tgtBtn = new TextView(this);
        tgtBtn.setTextColor(labelC());
        tgtBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tgtBtn.setTypeface(Typeface.DEFAULT_BOLD);
        tgtBtn.setGravity(Gravity.CENTER);
        tgtBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        tgtBtn.setBackground(roundedBg(pillC(), 12));
        tgtBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            showTranslateLangPicker(v, false);
        });
        translateTargetBtn = tgtBtn;
        topRow.addView(tgtBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)));

        TextView statusTv = new TextView(this);
        statusTv.setTextColor(subC());
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        statusTv.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        statusTv.setSingleLine(true);
        statusTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        translateStatusTv = statusTv;
        LinearLayout.LayoutParams lpStatus = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpStatus.leftMargin = dp(8);
        topRow.addView(statusTv, lpStatus);

        bar.addView(topRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));

        // Bottom row: "Type here to translate" pill + Clear + Commit ✓
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable inputBg = roundedBg(keyBgC(), 14);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            inputBg.setColor(BlackBerryKeyboardView.NEO_RGB_KEY_BG);
            inputBg.setStroke(dp(1), neoDrawerAccentC(0xAA));
        } else {
            inputBg.setStroke(dp(1), keyDividerC());
        }
        inputRow.setBackground(inputBg);
        inputRow.setPadding(dp(10), dp(2), dp(6), dp(2));

        TextView inputTv = new TextView(this);
        inputTv.setTextColor(labelC());
        inputTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        inputTv.setSingleLine(true);
        inputTv.setEllipsize(android.text.TextUtils.TruncateAt.START);
        inputTv.setGravity(Gravity.CENTER_VERTICAL);
        translateInputTv = inputTv;
        inputRow.addView(inputTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        TextView clearBtn = new TextView(this);
        clearBtn.setText("✕");
        clearBtn.setTextColor(subC());
        clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            translateInputBuilder.setLength(0);
            translateLastOutput = "";
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                try { ic.setComposingText("", 1); } catch (Exception ignored) {}
            }
            updateTranslateBarUi();
        });
        inputRow.addView(clearBtn, new LinearLayout.LayoutParams(dp(30), dp(32)));

        TextView doneBtn = new TextView(this);
        doneBtn.setText("✓");
        doneBtn.setTextColor(Color.WHITE);
        doneBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        doneBtn.setTypeface(Typeface.DEFAULT_BOLD);
        doneBtn.setGravity(Gravity.CENTER);
        int doneFill = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                ? neoDrawerAccentC(0xFF)
                : Color.parseColor("#2563EB");
        doneBtn.setBackground(roundedBg(doneFill, 12));
        doneBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            closeTranslateBar(true);
        });
        inputRow.addView(doneBtn, new LinearLayout.LayoutParams(dp(34), dp(30)));

        translateInputRow = inputRow;
        LinearLayout.LayoutParams lpIn = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38));
        lpIn.topMargin = dp(4);
        bar.addView(inputRow, lpIn);

        // Searchable 100+ language picker panel (kept inside IME container so typing filters live without stealing focus)
        LinearLayout pickerPanel = new LinearLayout(this);
        pickerPanel.setOrientation(LinearLayout.VERTICAL);
        pickerPanel.setVisibility(View.GONE);
        LinearLayout.LayoutParams lpPicker = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(152));
        lpPicker.topMargin = dp(4);
        pickerPanel.setLayoutParams(lpPicker);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable searchBg = roundedBg(keyBgC(), 12);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            searchBg.setColor(BlackBerryKeyboardView.NEO_RGB_KEY_BG);
            searchBg.setStroke(dp(1), neoDrawerAccentC(0xAA));
        } else {
            searchBg.setStroke(dp(1), keyDividerC());
        }
        searchRow.setBackground(searchBg);
        searchRow.setPadding(dp(10), dp(2), dp(6), dp(2));

        TextView queryTv = new TextView(this);
        queryTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        queryTv.setSingleLine(true);
        queryTv.setEllipsize(android.text.TextUtils.TruncateAt.START);
        queryTv.setGravity(Gravity.CENTER_VERTICAL);
        translatePickerQueryTv = queryTv;
        searchRow.addView(queryTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        TextView pickerCloseBtn = new TextView(this);
        pickerCloseBtn.setText("✕");
        pickerCloseBtn.setTextColor(subC());
        pickerCloseBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        pickerCloseBtn.setGravity(Gravity.CENTER);
        pickerCloseBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            if (translateLangQuery.length() > 0) {
                translateLangQuery.setLength(0);
                refreshTranslateLangList();
            } else {
                closeTranslateLangPicker();
            }
        });
        searchRow.addView(pickerCloseBtn, new LinearLayout.LayoutParams(dp(30), dp(28)));
        pickerPanel.addView(searchRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)));

        android.widget.ScrollView pickerScroll = new android.widget.ScrollView(this);
        pickerScroll.setVerticalScrollBarEnabled(true);
        LinearLayout pickerList = new LinearLayout(this);
        pickerList.setOrientation(LinearLayout.VERTICAL);
        pickerScroll.addView(pickerList);
        translatePickerScroll = pickerScroll;
        translatePickerList = pickerList;
        LinearLayout.LayoutParams lpScroll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lpScroll.topMargin = dp(4);
        pickerPanel.addView(pickerScroll, lpScroll);

        translatePickerPanel = pickerPanel;
        bar.addView(pickerPanel);

        updateTranslateBarUi();
        return bar;
    }

    private void showTranslateLangPicker(View anchor, final boolean isSource) {
        if (translateLangSearchActive && translateLangSearchIsSource == isSource) {
            closeTranslateLangPicker();
            return;
        }
        translateLangSearchActive = true;
        translateLangSearchIsSource = isSource;
        translateLangQuery.setLength(0);
        updateTranslateBarUi();
        refreshTranslateLangList();
        syncKeyboardOverlaysAndMargins();
        forceWindowRepaintAfterResize();
    }

    private void closeTranslateLangPicker() {
        if (!translateLangSearchActive) return;
        translateLangSearchActive = false;
        translateLangQuery.setLength(0);
        updateTranslateBarUi();
        syncKeyboardOverlaysAndMargins();
        forceWindowRepaintAfterResize();
    }

    private void refreshTranslateLangList() {
        if (translatePickerQueryTv != null) {
            String q = translateLangQuery.toString();
            if (q.isEmpty()) {
                translatePickerQueryTv.setText(uiText(
                        translateLangSearchIsSource ? "ابحث في +100 لغة (المصدر)..." : "ابحث في +100 لغة (الهدف)...",
                        translateLangSearchIsSource ? "Search 100+ source languages (type below)..." : "Search 100+ target languages (type below)...",
                        translateLangSearchIsSource ? "Buscar más de 100 idiomas (origen)..." : "Buscar más de 100 idiomas (destino)..."));
                translatePickerQueryTv.setTextColor(subC());
            } else {
                translatePickerQueryTv.setText(q);
                translatePickerQueryTv.setTextColor(labelC());
            }
        }
        if (translatePickerList == null) return;
        translatePickerList.removeAllViews();

        String filter = translateLangQuery.toString().trim().toLowerCase(java.util.Locale.ROOT);
        String activeCode = translateLangSearchIsSource
                ? keyboardPrefs.getTranslateSourceLang()
                : BkeyTranslateHelper.normalizeTargetCode(keyboardPrefs.getTranslateTargetLang());

        int count = 0;
        for (int i = 0; i < BkeyTranslateHelper.LANG_CODES.length; i++) {
            final String code = BkeyTranslateHelper.LANG_CODES[i];
            final String name = BkeyTranslateHelper.LANG_LABELS[i];
            if (!translateLangSearchIsSource && "auto".equals(code)) continue;
            if (!filter.isEmpty()) {
                boolean match = name.toLowerCase(java.util.Locale.ROOT).contains(filter)
                        || code.toLowerCase(java.util.Locale.ROOT).contains(filter);
                if (!match) continue;
            }
            boolean selected = code.equalsIgnoreCase(activeCode);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(7), dp(10), dp(7));
            if (selected) {
                row.setBackground(roundedBg(pillC(), 8));
            }
            TextView nameTv = new TextView(this);
            nameTv.setText((selected ? "✓ " : "") + name);
            nameTv.setTextColor(labelC());
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            nameTv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            nameTv.setSingleLine(true);
            row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView codeTv = new TextView(this);
            codeTv.setText(code.toUpperCase(java.util.Locale.ROOT));
            codeTv.setTextColor(subC());
            codeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            row.addView(codeTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            row.setOnClickListener(v -> {
                soundController.playKeyClick();
                if (translateLangSearchIsSource) {
                    keyboardPrefs.setTranslateSourceLang(code);
                } else {
                    keyboardPrefs.setTranslateTargetLang(code);
                }
                closeTranslateLangPicker();
                scheduleLiveTranslation();
            });
            translatePickerList.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            count++;
        }
        if (count == 0) {
            TextView empty = new TextView(this);
            empty.setText(uiText("لا توجد لغة مطابقة", "No matching language", "Sin coincidencias"));
            empty.setTextColor(subC());
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(16), dp(12), dp(16));
            translatePickerList.addView(empty);
        }
        if (translatePickerScroll != null) {
            translatePickerScroll.scrollTo(0, 0);
        }
    }

    private void updateTranslateBarUi() {
        if (translateSourceBtn != null) {
            translateSourceBtn.setText(BkeyTranslateHelper.labelFor(keyboardPrefs.getTranslateSourceLang()) + " ▾");
        }
        if (translateTargetBtn != null) {
            translateTargetBtn.setText(BkeyTranslateHelper.labelFor(
                    BkeyTranslateHelper.normalizeTargetCode(keyboardPrefs.getTranslateTargetLang())) + " ▾");
        }
        if (translateInputRow != null) {
            translateInputRow.setVisibility(translateLangSearchActive ? View.GONE : View.VISIBLE);
        }
        if (translatePickerPanel != null) {
            translatePickerPanel.setVisibility(translateLangSearchActive ? View.VISIBLE : View.GONE);
        }
        if (translateInputTv != null) {
            if (translateInputBuilder.length() == 0) {
                translateInputTv.setText(uiText("اكتب هنا للترجمة", "Type here to translate", "Escribe aquí para traducir"));
                translateInputTv.setTextColor(subC());
            } else {
                translateInputTv.setText(translateInputBuilder.toString());
                translateInputTv.setTextColor(labelC());
            }
        }
        if (translateStatusTv != null && translateInputBuilder.length() == 0) {
            translateStatusTv.setText(BkeyTranslateHelper.isSupported() ? "" : uiText("Full APK", "Full APK", "Full APK"));
        }
    }

    private void scheduleLiveTranslation() {
        uiHandler.removeCallbacks(translateDebounceRunnable);
        if (!translateBarActive) return;
        if (translateInputBuilder.length() == 0) {
            translateLastOutput = "";
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                try { ic.setComposingText("", 1); } catch (Exception ignored) {}
            }
            return;
        }
        uiHandler.postDelayed(translateDebounceRunnable, 250L);
    }

    private void runLiveTranslation() {
        if (!translateBarActive) return;
        final String text = translateInputBuilder.toString();
        if (text.trim().isEmpty()) return;
        String src = keyboardPrefs.getTranslateSourceLang();
        String tgt = keyboardPrefs.getTranslateTargetLang();
        translateHelper.translate(this, src, tgt, text, new BkeyTranslateHelper.Callback() {
            @Override
            public void onDownloading() {
                uiHandler.post(() -> {
                    if (translateStatusTv != null && translateBarActive) {
                        translateStatusTv.setText(uiText("جارٍ التحميل...", "Downloading...", "Descargando..."));
                    }
                });
            }

            @Override
            public void onTranslated(String translated) {
                uiHandler.post(() -> {
                    if (!translateBarActive) return;
                    if (!text.equals(translateInputBuilder.toString())) return;
                    translateLastOutput = translated != null ? translated : text;
                    if (translateStatusTv != null) translateStatusTv.setText("");
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) {
                        try {
                            ic.setComposingText(translateLastOutput, 1);
                            invalidateTextCache();
                        } catch (Exception ignored) {}
                    }
                });
            }

            @Override
            public void onError(String message) {
                uiHandler.post(() -> {
                    if (!translateBarActive) return;
                    if (translateStatusTv != null) {
                        translateStatusTv.setText(message != null ? message : "Error");
                    }
                    translateLastOutput = text;
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) {
                        try {
                            ic.setComposingText(text, 1);
                        } catch (Exception ignored) {}
                    }
                });
            }
        });
    }

    // ── Minimizable Floating Voice Dictation Toolbar ────────────────────────────────────────────

    private LinearLayout buildVoiceToolbar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(4), dp(10), dp(4));
        bar.setVisibility(View.GONE);

        boolean neon = keyboardView != null && keyboardView.isNeoRgbLedTheme();
        int accent = neon ? neoDrawerAccentC(0xFF) : Color.parseColor("#2563EB");
        int bgC = neon ? BlackBerryKeyboardView.NEO_RGB_KEY_BG : sugBarC();
        GradientDrawable bg = roundedBg(bgC, 18);
        if (neon) {
            bg.setStroke(dp(1), neoDrawerAccentC(0xBB));
        }
        bar.setBackground(bg);

        // Live pulsing indicator dot
        View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(Color.parseColor("#EF4444"));
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(9), dp(9));
        dotLp.rightMargin = dp(8);
        bar.addView(dot, dotLp);

        // Level bar + live partial status container
        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setGravity(Gravity.CENTER_VERTICAL);

        TextView status = new TextView(this);
        status.setText(uiText("جارٍ الاستماع...", "Listening...", "Escuchando..."));
        status.setTextColor(labelC());
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        voiceToolbarStatusTv = status;
        infoCol.addView(status);

        // Compact live voice loudness bar
        FrameLayout meterTrack = new FrameLayout(this);
        meterTrack.setBackground(roundedBg(pillCLight(), 4));
        View levelFill = new View(this);
        levelFill.setBackground(roundedBg(accent, 4));
        levelFill.setPivotX(0f);
        levelFill.setScaleX(0.15f);
        voiceToolbarLevelBar = levelFill;
        meterTrack.addView(levelFill, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams meterLp = new LinearLayout.LayoutParams(dp(72), dp(4));
        meterLp.topMargin = dp(2);
        infoCol.addView(meterTrack, meterLp);

        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        infoLp.rightMargin = dp(6);
        bar.addView(infoCol, infoLp);

        // 1-tap Verbatim toggle pill
        TextView verbatimBtn = new TextView(this);
        verbatimBtn.setText(uiText("حرفي", "Verbatim", "Literal"));
        verbatimBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        verbatimBtn.setTypeface(Typeface.DEFAULT_BOLD);
        verbatimBtn.setPadding(dp(9), dp(4), dp(9), dp(4));
        verbatimBtn.setGravity(Gravity.CENTER);
        verbatimBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            if (keyboardPrefs != null) {
                boolean next = !keyboardPrefs.isVoiceVerbatimEnabled();
                keyboardPrefs.setVoiceVerbatimEnabled(next);
                refreshVoiceToolbarState();
                showKbToast(next
                        ? uiText("الوضع الحرفي: مفعّل", "Verbatim: ON", "Literal: SÍ")
                        : uiText("التنظيف الذكي: مفعّل", "Smart clean: ON", "Limpieza inteligente: SÍ"));
            }
        });
        LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28));
        vLp.rightMargin = dp(6);
        voiceToolbarVerbatimBtn = verbatimBtn;
        bar.addView(verbatimBtn, vLp);

        // Minimize / Expand pill button
        TextView minBtn = new TextView(this);
        minBtn.setText("–");
        minBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        minBtn.setTypeface(Typeface.DEFAULT_BOLD);
        minBtn.setTextColor(labelC());
        minBtn.setGravity(Gravity.CENTER);
        minBtn.setBackground(roundedBg(pillCLight(), 14));
        minBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            voiceToolbarMinimized = !voiceToolbarMinimized;
            refreshVoiceToolbarState();
            syncKeyboardOverlaysAndMargins();
        });
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        mLp.rightMargin = dp(6);
        voiceToolbarMinMaxBtn = minBtn;
        bar.addView(minBtn, mLp);

        // Stop dictation button
        TextView stopBtn = new TextView(this);
        stopBtn.setText("■");
        stopBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        stopBtn.setTextColor(Color.WHITE);
        stopBtn.setGravity(Gravity.CENTER);
        stopBtn.setBackground(roundedBg(Color.parseColor("#DC2626"), 14));
        stopBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            if (voiceController != null && voiceController.isListening()) {
                voiceController.cancel();
            }
        });
        bar.addView(stopBtn, new LinearLayout.LayoutParams(dp(28), dp(28)));

        refreshVoiceToolbarState();
        return bar;
    }

    private void refreshVoiceToolbarState() {
        boolean verbatim = keyboardPrefs != null && keyboardPrefs.isVoiceVerbatimEnabled();
        boolean neon = keyboardView != null && keyboardView.isNeoRgbLedTheme();
        int accent = neon ? neoDrawerAccentC(0xFF) : Color.parseColor("#2563EB");
        if (voiceToolbarVerbatimBtn != null) {
            voiceToolbarVerbatimBtn.setVisibility(voiceToolbarMinimized ? View.GONE : View.VISIBLE);
            voiceToolbarVerbatimBtn.setBackground(roundedBg(verbatim ? accent : pillCLight(), 14));
            voiceToolbarVerbatimBtn.setTextColor(verbatim ? Color.WHITE : labelC());
        }
        if (voiceToolbarLevelBar != null && voiceToolbarLevelBar.getParent() instanceof View) {
            ((View) voiceToolbarLevelBar.getParent()).setVisibility(voiceToolbarMinimized ? View.GONE : View.VISIBLE);
        }
        if (voiceToolbarMinMaxBtn != null) {
            voiceToolbarMinMaxBtn.setText(voiceToolbarMinimized ? "+" : "–");
        }
        if (voiceToolbarStatusTv != null && voiceToolbarMinimized) {
            voiceToolbarStatusTv.setText(uiText("صوت", "Voice", "Voz"));
        } else if (voiceToolbarStatusTv != null && voiceToolbarActive) {
            voiceToolbarStatusTv.setText(uiText("جارٍ الاستماع...", "Listening...", "Escuchando..."));
        }
    }

    private void updateVoiceToolbarPartial(String partial) {
        if (voiceToolbarStatusTv == null || !voiceToolbarActive || voiceToolbarMinimized) return;
        if (partial == null || partial.trim().isEmpty()) {
            voiceToolbarStatusTv.setText(uiText("جارٍ الاستماع...", "Listening...", "Escuchando..."));
        } else {
            voiceToolbarStatusTv.setText(partial.trim());
        }
    }

    private void updateVoiceToolbarLevel(float level) {
        if (voiceToolbarLevelBar == null || !voiceToolbarActive || voiceToolbarMinimized) return;
        float clamped = Math.max(0.12f, Math.min(1f, level));
        voiceToolbarLevelBar.setScaleX(clamped);
    }

    // ── On-Device Camera OCR ("Scan text") ──────────────────────────────────────────────────────

    private void launchCameraOcrFromKeyboard() {
        showKeyboardMain();
        if (!BkeyCameraOcrHelper.isSupported()) {
            showKbToast(uiText("يتطلب الإصدار الكامل", "Requires Full build", "Requiere versión Full"));
            return;
        }
        boolean launched = BkeyCameraOcrHelper.launchCameraOcr(this);
        if (!launched) {
            showKbToast(uiText("تعذّر فتح الكاميرا", "Could not open camera", "No se pudo abrir la cámara"));
        }
    }

    private static final String[] QUICK_EMOJI_DEFAULTS = {
            "😂", "❤️", "😭", "🙏", "🔥", "👍", "😍", "😊", "🥺", "✨", "🎉", "😎", "💯", "🤔", "👌"
    };

    private LinearLayout buildQuickEmojiStrip() {
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            strip.setBackgroundColor(BlackBerryKeyboardView.NEO_RGB_SHELL);
        } else {
            strip.setBackgroundColor(sugBarC());
        }
        strip.setVisibility(View.GONE);

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(2), dp(8), dp(2));
        quickEmojiRow = row;
        scroll.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        strip.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return strip;
    }

    private void refreshQuickEmojiStrip() {
        if (quickEmojiRow == null || keyboardPrefs == null) return;
        quickEmojiRow.removeAllViews();
        java.util.LinkedHashSet<String> list = new java.util.LinkedHashSet<>();
        List<String> recent = keyboardPrefs.getDisplayRecentEmojis();
        if (recent != null) list.addAll(recent);
        for (String def : QUICK_EMOJI_DEFAULTS) {
            if (list.size() >= 18) break;
            list.add(def);
        }
        for (final String em : list) {
            TextView tv = new TextView(this);
            tv.setText(em);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(7), 0, dp(7), 0);
            tv.setOnClickListener(v -> {
                soundController.playKeyClick();
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) {
                    finishRomanComposing();
                    ic.commitText(em, 1);
                    invalidateTextCache();
                }
                keyboardPrefs.recordUsedEmoji(em);
                refreshQuickEmojiStrip();
            });
            quickEmojiRow.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        TextView removeBtn = new TextView(this);
        removeBtn.setText(uiText("إخفاء الصف", "Remove row", "Quitar fila"));
        removeBtn.setTextColor(subC());
        removeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        removeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        removeBtn.setGravity(Gravity.CENTER);
        removeBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable rmBg = roundedBg(pillCLight(), 12);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            rmBg.setStroke(dp(1), neoDrawerAccentC(0x88));
        }
        removeBtn.setBackground(rmBg);
        removeBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            keyboardPrefs.setQuickEmojiStripEnabled(false);
            updateQuickEmojiStripVisibility();
            showKbToast(uiText("يمكنك إعادة تفعيله من الإعدادات", "Re-enable anytime in Settings", "Reactiva en Ajustes"));
        });
        LinearLayout.LayoutParams lpRm = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(26));
        lpRm.leftMargin = dp(8);
        quickEmojiRow.addView(removeBtn, lpRm);
    }

    private void updateQuickEmojiStripVisibility() {
        refreshQuickEmojiStrip();
        syncKeyboardOverlaysAndMargins();
        forceWindowRepaintAfterResize();
    }

    private LinearLayout buildFloatingHandleBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = roundedBg(sugBarC(), 14);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            bg.setColor(BlackBerryKeyboardView.NEO_RGB_SHELL);
            bg.setStroke(dp(1), neoDrawerAccentC(0xAA));
        } else {
            bg.setStroke(dp(1), keyDividerC());
        }
        bar.setBackground(bg);
        bar.setElevation(dp(6));
        bar.setPadding(dp(12), dp(2), dp(8), dp(2));
        bar.setVisibility(View.GONE);

        // Left spacer to keep drag pill centered
        bar.addView(new View(this), new LinearLayout.LayoutParams(dp(34), dp(24)));

        // Center draggable handle ═══
        FrameLayout gripWrap = new FrameLayout(this);
        View gripPill = new View(this);
        gripPill.setBackground(roundedBg((labelC() & 0x00FFFFFF) | 0x66000000, 4));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(48), dp(5));
        glp.gravity = Gravity.CENTER;
        gripWrap.addView(gripPill, glp);
        gripWrap.setOnTouchListener((v, ev) -> {
            if (keyboardView == null) return false;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    floatingDragStartRawX = ev.getRawX();
                    floatingDragStartRawY = ev.getRawY();
                    floatingStartOffsetX = keyboardPrefs.getFloatingOffsetX();
                    floatingStartOffsetY = keyboardPrefs.getFloatingOffsetY();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    int screenW = getResources().getDisplayMetrics().widthPixels;
                    int w = keyboardView.getWidth() > 0 ? keyboardView.getWidth() : (int) (screenW * 0.84f);
                    int maxShift = Math.max(0, (screenW - w) / 2 - dp(4));
                    int nx = Math.max(-maxShift, Math.min(maxShift, floatingStartOffsetX + Math.round(ev.getRawX() - floatingDragStartRawX)));
                    keyboardView.setTranslationX(nx);
                    bar.setTranslationX(nx);
                    if (quickEmojiStripView != null) quickEmojiStripView.setTranslationX(nx);
                    if (translateBarView != null) translateBarView.setTranslationX(nx);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    keyboardPrefs.setFloatingOffsetX(Math.round(keyboardView.getTranslationX()));
                    return true;
                default:
                    return false;
            }
        });
        bar.addView(gripWrap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        // 1-tap dock back button (⤢)
        ModernIconView dockBtn = new ModernIconView(this, ModernIconView.ICON_EXPAND_CORNERS, labelC(), Color.TRANSPARENT);
        dockBtn.setStyle(0.7f, 1.8f);
        dockBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            keyboardPrefs.setFloatingKeyboardEnabled(false);
            applyOneHandedMode();
            forceWindowRepaintAfterResize();
        });
        bar.addView(dockBtn, new LinearLayout.LayoutParams(dp(34), dp(28)));
        return bar;
    }

    @Override
    protected void onCurrentInputMethodSubtypeChanged(android.view.inputmethod.InputMethodSubtype newSubtype) {
        // A language picked in Android's keyboard picker switches bkey to it.
        if (keyboardView != null && newSubtype != null) keyboardView.switchToLanguage(ImeSubtypes.bkeyCode(newSubtype));
    }

    @Override
    public void onLanguageChanged(boolean isArabic) {
        if (keyboardView != null) ImeSubtypes.select(this, keyboardView.getActiveLanguageCode());
        finishRomanComposing();
        // A word half-typed in the old language is not learned or auto-corrected in the new one.
        try {
            String inProgress = getTypingContext()[0];
            langSwitchWord = inProgress.isEmpty() ? null : inProgress;
        } catch (Exception e) {
            langSwitchWord = null;
        }
        syncEngineLanguage();
        refreshPredictions();

        if (emojiDrawerView != null && emojiDrawerView.getVisibility() == View.VISIBLE) {
            rebuildEmojiSections();
        }
        updateAbcBackLabels(isArabic);

        updateGifSearchBoxDisplay(gifLastQuery);
        updateGifAttributionBar();
        if (gifSearchFocused) {
            updateGifQueryDisplay();
        } else if (gifPanelShown && gifLastQuery != null) {
            loadGifResults(gifLastQuery.isEmpty(), gifLastQuery);
        }
    }

    /** Picks text for the keyboard's current active language (ar/en/es) instead of just
     *  Arabic-vs-not: the clipboard/emoji/GIF drawers used to fall back to English for anything
     *  that wasn't Arabic, so Spanish mode silently showed English text in these drawers. Layout
     *  direction/alignment is untouched by this -- Spanish still follows English there, same as
     *  everywhere else in the keyboard. */
    private String uiText(String ar, String en, String es) {
        if (keyboardView == null) return en;
        String code = keyboardView.getActiveLanguageCode();
        if (KeyboardPreferences.LANG_AR.equals(code)) return ar;
        if (KeyboardPreferences.LANG_ES.equals(code)) return es;
        if (KeyboardPreferences.LANG_HI.equals(code)) return HindiUi.get(en);
        if (KeyboardPreferences.LANG_UR.equals(code)) return UrduUi.get(en);
        if (KeyboardPreferences.LANG_FR.equals(code)) return FrenchUi.get(en);
        if (KeyboardPreferences.LANG_ID.equals(code)) return IndonesianUi.get(en);
        if (KeyboardPreferences.LANG_PT.equals(code)) return PortugueseUi.get(en, false);
        if (KeyboardPreferences.LANG_PT_BR.equals(code)) return PortugueseUi.get(en, true);
        if (KeyboardPreferences.LANG_BN.equals(code)) return BanglaUi.get(en);
        if (KeyboardPreferences.LANG_RU.equals(code)) return RussianUi.get(en);
        if (KeyboardPreferences.LANG_DE.equals(code)) return GermanUi.get(en);
        if (KeyboardPreferences.LANG_FA.equals(code)) return FarsiUi.get(en);
        if (KeyboardPreferences.LANG_TR.equals(code)) return TurkishUi.get(en);
        if (KeyboardPreferences.LANG_FIL.equals(code)) return FilipinoUi.get(en);
        if (KeyboardPreferences.LANG_IT.equals(code)) return ItalianUi.get(en);
        if (KeyboardPreferences.LANG_MS.equals(code)) return MalayUi.get(en);
        if (KeyboardPreferences.LANG_PL.equals(code)) return PolishUi.get(en);
        if (KeyboardPreferences.LANG_NL.equals(code)) return DutchUi.get(en);
        if (KeyboardPreferences.LANG_UK.equals(code)) return UkrainianUi.get(en);
        if (KeyboardPreferences.LANG_RO.equals(code)) return RomanianUi.get(en);
        if (KeyboardPreferences.LANG_CS.equals(code)) return CzechUi.get(en);
        if (KeyboardPreferences.LANG_EN_IN.equals(code)) return en;
        if (KeyboardPreferences.LANG_CA.equals(code)) return CatalanUi.get(en);
        if (KeyboardPreferences.LANG_SV.equals(code)) return SwedishUi.get(en);
        if (KeyboardPreferences.LANG_HU.equals(code)) return HungarianUi.get(en);
        if (KeyboardPreferences.LANG_SW.equals(code)) return SwahiliUi.get(en);
        if (KeyboardPreferences.LANG_EL.equals(code)) return GreekUi.get(en);
        if (KeyboardPreferences.LANG_VI.equals(code)) return VietnameseUi.get(en);
        if (KeyboardPreferences.LANG_HI_LATN.equals(code)) return HinglishUi.get(en);
        return en;
    }

    /** Voice typing messages (English key) in the keyboard's active language. */
    private String voiceText(String en) {
        switch (en) {
            case "Microphone permission is needed":
                return uiText("إذن الميكروفون مطلوب", en, "Se necesita permiso del micrófono");
            case "No internet connection for voice typing":
                return uiText("لا يوجد اتصال بالإنترنت للكتابة بالصوت", en, "No hay conexión a internet para el dictado por voz");
            case "Voice typing failed":
                return uiText("تعذّرت الكتابة بالصوت", en, "No se pudo usar el dictado por voz");
            case "Voice typing isn't available on this device":
                return uiText("الكتابة بالصوت غير متوفرة على هذا الجهاز", en, "El dictado por voz no está disponible en este dispositivo");
            default:
                return en;
        }
    }

    private String lettersKeyLabel(boolean isArabic) {
        if (isArabic) return "أبجد";
        if (keyboardView != null && (keyboardView.isUrdu() || keyboardView.isFarsi())) return "ابپ";
        if (keyboardView != null && keyboardView.isHindi() && keyboardPrefs.getHindiLayout() == 1) return "अआइ";
        // Phonetic Bangla types on Latin keys; BSTI mode returns to Bengali letters.
        if (keyboardView != null && keyboardView.isBangla() && keyboardPrefs.getBanglaLayout() >= 1) return "অআই";
        if (keyboardView != null && keyboardView.isRussian()) return "АБВ";
        if (keyboardView != null && keyboardView.isGreek()) return "ΑΒΓ";
        return "ABC";
    }

    private void updateAbcBackLabels(boolean isArabic) {
        String label = lettersKeyLabel(isArabic);
        if (emojiAbcBackLabel != null) emojiAbcBackLabel.setText(label);
        if (kaomojiAbcBackLabel != null) kaomojiAbcBackLabel.setText(label);
    }

    @Override
    public void onCursorStep(boolean moveRight) {
        // Typing into the keyboard's own search or sticker field: this doesn't reach the app.
        if (gifSearchFocused) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        // Terminals (Termux, SSH apps) don't share their text, so the cursor can't be placed
        // directly: send real arrow key presses, as a hardware keyboard would.
        EditorInfo stepInfo = getCurrentInputEditorInfo();
        if (stepInfo != null && stepInfo.inputType == android.text.InputType.TYPE_NULL) {
            sendDownUpKeyEvents(moveRight ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT);
            return;
        }

        long now = SystemClock.uptimeMillis();
        boolean newSession = (now - lastCursorStepTime) > CURSOR_SESSION_MS;
        lastCursorStepTime = now;

        if (newSession) {

            cursorRtl = isRtlAroundCursor(textBefore(ic, 2), ic.getTextAfterCursor(2, 0));
            if (curSelStart < 0 || curSelEnd < 0 || cursorMovedByApp) {
                cursorMovedByApp = false;

                android.view.inputmethod.ExtractedTextRequest req = new android.view.inputmethod.ExtractedTextRequest();
                android.view.inputmethod.ExtractedText et = ic.getExtractedText(req, 0);
                if (et == null) return;
                curSelStart = et.startOffset + et.selectionStart;
                curSelEnd = et.startOffset + et.selectionEnd;
            }
        }

        boolean forward = cursorRtl ? !moveRight : moveRight;

        CharSequence neighbor = forward ? ic.getTextAfterCursor(2, 0) : ic.getTextBeforeCursor(2, 0);
        if (neighbor == null) {
            // The app doesn't share its text: fall back to arrow key presses.
            sendDownUpKeyEvents(moveRight ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT);
            return;
        }
        if (neighbor.length() == 0) return;
        int step = 1;
        if (forward && neighbor.length() >= 2 && Character.isHighSurrogate(neighbor.charAt(0))
                && Character.isLowSurrogate(neighbor.charAt(1))) {
            step = 2;
        } else if (!forward && neighbor.length() >= 2
                && Character.isLowSurrogate(neighbor.charAt(neighbor.length() - 1))
                && Character.isHighSurrogate(neighbor.charAt(neighbor.length() - 2))) {
            step = 2;
        }
        int base = forward ? curSelEnd : curSelStart;
        int target = forward ? base + step : base - step;
        if (target < 0) target = 0;
        ic.setSelection(target, target);
        curSelStart = target;
        curSelEnd = target;
    }

    @Override
    public void onCursorLine(boolean down) {
        // Typing into the keyboard's own search or sticker field: this doesn't reach the app.
        if (gifSearchFocused) return;
        InputConnection ic = getCurrentInputConnection();
        EditorInfo info = getCurrentInputEditorInfo();
        // Terminals take up and down as command history, not as a line move.
        if (ic == null || info == null || info.inputType == android.text.InputType.TYPE_NULL) return;
        // Arrow keys, as a hardware keyboard sends them: the app's own editor knows its wrapped
        // lines (many note apps don't mark their field as multi-line). Already at the very start
        // or end, an editor passes the arrow on and focus leaves the field, so stop there.
        CharSequence side = down ? ic.getTextAfterCursor(1, 0) : ic.getTextBeforeCursor(1, 0);
        if (side != null && side.length() == 0) return;
        finishRomanComposing();
        sendDownUpKeyEvents(down ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP);
        // The app placed the cursor itself, so the next sideways step asks the app where it is
        // now; a late selection update from an earlier sideways step must not stand in for it.
        cursorMovedByApp = true;
        lastCursorStepTime = 0L;
        invalidateTextCache();
    }

    private boolean isRtlAroundCursor(CharSequence before, CharSequence after) {
        if (before != null) {
            for (int i = before.length() - 1; i >= 0; i--) {
                byte d = Character.getDirectionality(before.charAt(i));
                if (d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return true;
                if (d == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return false;
            }
        }
        if (after != null) {
            for (int i = 0; i < after.length(); i++) {
                byte d = Character.getDirectionality(after.charAt(i));
                if (d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return true;
                if (d == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return false;
            }
        }
        return keyboardView != null && keyboardView.isRtlScript();
    }

    @Override
    public void onEmojiSuggestionAccepted(String emoji) {
        // Typing into the keyboard's own search or sticker field: this doesn't reach the app.
        if (gifSearchFocused) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || emoji == null) return;
        clearUndo();
        finishBanglaComposing();

        CharSequence beforeCs = textBefore(ic, 1);
        String before = beforeCs != null ? beforeCs.toString() : "";
        String prefixSpace = (!before.isEmpty() && !Character.isWhitespace(before.charAt(before.length() - 1))) ? " " : "";
        ic.commitText(prefixSpace + emoji + " ", 1);

        refreshPredictions();
    }

    // Last email saved through learnEmailIfValid(), so the same address isn't counted twice
    // when e.g. Enter and then leaving the field both see it.
    private String lastLearnedEmail = "";

    /** Saves an address to the learned words, but only if it is a correctly written email
     *  (valid shape, real-looking domain, not a known typo like "gmial.com"). Anything else is ignored. */
    private void learnEmailIfValid(String token) {
        if (token == null || predictionEngine == null || keyboardView == null) return;
        String t = token.trim().replaceAll("^[\\u060C.\\u061F!\\u061B:\",()]+|[\\u060C.\\u061F!\\u061B:\",()]+$", "");
        if (!PredictionEngine.looksLikeEmail(t)) return;
        if (t.equals(lastLearnedEmail)) return;
        lastLearnedEmail = t;
        learnInBackground(t, "", "", false);
    }

    private String[] getTypingContext() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return new String[]{"", "", ""};
        String before = textBefore90(ic);
        if (before.isEmpty()) return new String[]{"", "", ""};

        if (before.charAt(before.length() - 1) == '\n') return new String[]{"", "", ""};

        boolean endsWithSpace = Character.isWhitespace(before.charAt(before.length() - 1));
        String trimmed = before.trim();
        if (trimmed.isEmpty()) return new String[]{"", "", ""};
        String[] parts = trimmed.split("\\s+");
        String[] soft = WordSplit.splitAtSoftPunct(parts[parts.length - 1]);
        if (soft != null) {
            String[] np = new String[parts.length + 1];
            System.arraycopy(parts, 0, np, 0, parts.length - 1);
            np[parts.length - 1] = soft[0];
            np[parts.length] = soft[1];
            parts = np;
        }

        if (endsWithSpace) {
            String lastCompleted = parts.length > 0 ? parts[parts.length - 1] : "";
            String beforeLast = parts.length >= 2 ? parts[parts.length - 2] : "";
            return new String[]{"", lastCompleted, beforeLast};
        } else {
            String currentPrefix = parts.length > 0 ? parts[parts.length - 1] : "";
            // An opening bracket or quote stays when the word after it is picked or corrected.
            int start = WordSplit.wordStart(currentPrefix);
            if (start > 0 && keyboardPrefs.findShortcutExpansion(currentPrefix) == null) {
                currentPrefix = currentPrefix.substring(start);
            }
            String prevCompleted = parts.length >= 2 ? parts[parts.length - 2] : "";
            String prevCompleted2 = parts.length >= 3 ? parts[parts.length - 3] : "";
            return new String[]{currentPrefix, prevCompleted, prevCompleted2};
        }
    }

    private void applyAutoCapitalizeAtStart() {
        try {
            if (keyboardView == null || keyboardView.isArabic() || keyboardView.isHindi() || keyboardView.isUrdu()
                    || keyboardView.isFarsi() || keyboardView.isBangla() || numericFieldActive) return;
            EditorInfo ei = getCurrentInputEditorInfo();
            if (ei != null) {
                int type = ei.inputType;
                if ((type & android.text.InputType.TYPE_MASK_CLASS) != android.text.InputType.TYPE_CLASS_TEXT) return;
                int var = type & android.text.InputType.TYPE_MASK_VARIATION;
                // Addresses, links and passwords are not sentences: never start them with a capital.
                if (var == android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_URI
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) return;
            }
            keyboardView.updateAutoCapitalization(shouldAutoCapitalizeEnglish());
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "applyAutoCapitalizeAtStart()", e);
        }
    }

    private static final String LEAD_PUNCT = "¿¡«(\"'“‘[{<";
    private static final String TRAIL_PUNCT = ".,!?;:؟،؛۔)»\"”…।॥]}>";

    static String keepEdgePunctuation(String typed, String correction) {
        if (typed == null || correction == null) return correction;
        int i = 0;
        while (i < typed.length() && LEAD_PUNCT.indexOf(typed.charAt(i)) >= 0) i++;
        int j = typed.length();
        while (j > i && TRAIL_PUNCT.indexOf(typed.charAt(j - 1)) >= 0) j--;
        String lead = typed.substring(0, i), trail = typed.substring(j);
        String out = correction;
        if (!lead.isEmpty() && !out.startsWith(lead)) out = lead + out;
        if (!trail.isEmpty() && !out.endsWith(trail)) out = out + trail;
        return out;
    }

    /**
     * True when suggestions shown with nothing typed should start with a capital: a Latin
     * language with case, the auto-capitalize setting on, a normal text field (not email, link,
     * password or number) and the cursor at the start of a sentence.
     */
    private boolean suggestionsStartCapital() {
        try {
            if (keyboardView == null || !latinCaseLanguage() || numericFieldActive || passwordFieldActive) return false;
            if (!keyboardPrefs.isAutoCapitalizeSentences()) return false;
            EditorInfo ei = getCurrentInputEditorInfo();
            if (ei != null) {
                int type = ei.inputType;
                if ((type & android.text.InputType.TYPE_MASK_CLASS) != android.text.InputType.TYPE_CLASS_TEXT) return false;
                int var = type & android.text.InputType.TYPE_MASK_VARIATION;
                if (var == android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_URI
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        || var == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) return false;
            }
            if (fieldCapsFlags() == 0) return false;
            return shouldAutoCapitalizeEnglish() || FinishedWord.endsSentence(getTypingContext()[0]);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "suggestionsStartCapital()", e);
            return false;
        }
    }

    /** The Latin-letter languages and Russian: the languages whose letters have capitals. */
    private boolean latinCaseLanguage() {
        return keyboardView != null && !keyboardView.isArabic() && !keyboardView.isHindi()
                && !keyboardView.isUrdu() && !keyboardView.isFarsi() && !keyboardView.isBangla();
    }

    /** The suggestions as they are shown and inserted: same words, first letter cased by SuggestionCase. */
    private List<String> casedSuggestions(List<String> words, String typedPrefix) {
        if (words == null || !latinCaseLanguage()) return words;
        return applyCase(storedCase(words), typedPrefix);
    }

    /** Each word as the word lists usually write it ("London", "iPhone"): a word-list lookup. */
    private List<String> storedCase(List<String> words) {
        if (words == null || predictionEngine == null) return words;
        List<String> out = new ArrayList<>(words.size());
        for (String w : words) out.add(predictionEngine.preferredCase(w));
        return out;
    }

    /** The field's and the typed letters' capitals on top (no word-list lookup). */
    private List<String> applyCase(List<String> words, String typedPrefix) {
        if (words == null || !latinCaseLanguage()) return words;
        boolean start = (typedPrefix == null || typedPrefix.isEmpty()) && suggestionsStartCapital();
        List<String> out = new ArrayList<>(words.size());
        for (String w : words) out.add(SuggestionCase.apply(w, typedPrefix, start, keyboardView.isTurkish()));
        return out;
    }

    /** The capitalization a text field asked for (all caps, each word, sentences), or 0 for none. */
    private int fieldCapsFlags() {
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ei == null || (ei.inputType & android.text.InputType.TYPE_MASK_CLASS) != android.text.InputType.TYPE_CLASS_TEXT) return -1;
        int caps = ei.inputType & (android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        // A name field that asked for nothing: each word starts with a capital.
        if (caps == 0 && (ei.inputType & android.text.InputType.TYPE_MASK_VARIATION)
                == android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME) {
            return android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS;
        }
        // A multi-line browser box (comments, posts) that asked for nothing: capitalize sentences.
        if (caps == 0 && isWebEditField(ei) && (ei.inputType & android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) {
            return android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        }
        return caps;
    }

    /** A text box on a web page (Chrome, Brave and other browsers mark them this way). */
    private static boolean isWebEditField(EditorInfo ei) {
        return ei != null
                && (ei.inputType & android.text.InputType.TYPE_MASK_CLASS) == android.text.InputType.TYPE_CLASS_TEXT
                && (ei.inputType & android.text.InputType.TYPE_MASK_VARIATION) == android.text.InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT;
    }

    private boolean shouldAutoCapitalizeEnglish() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return true;
        // Follow what the field asked for, like other keyboards: no capitals where none were
        // asked for (user names, codes), every letter for all-caps fields (plates, codes), and
        // the first letter of each word for name fields.
        int caps = fieldCapsFlags();
        if (caps == 0) return false;
        if (caps > 0 && (caps & android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0) return true;
        CharSequence cs = textBefore(ic, 40);
        if (cs == null || cs.length() == 0) return true;
        String before = cs.toString();
        if (caps > 0 && (caps & android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS) != 0
                && (caps & android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) == 0) {
            return Character.isWhitespace(before.charAt(before.length() - 1));
        }
        if (before.endsWith("\n")) return true;
        String trimmed = before.trim();
        if (trimmed.isEmpty()) return true;
        char lastChar = trimmed.charAt(trimmed.length() - 1);
        return (lastChar == '.' || lastChar == '!' || lastChar == '?') && Character.isWhitespace(before.charAt(before.length() - 1));
    }

    private final android.os.Handler uiHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean predictionsPending = false;

    // Counts our commits, and which one the last refresh request came after.
    private int commitCount = 0, refreshedAtCommit = -1;

    private void refreshPredictions() {
        refreshedAtCommit = commitCount;
        if (predictionsPending) return;
        predictionsPending = true;
        uiHandler.post(() -> {
            predictionsPending = false;
            refreshPredictionsNow();
        });
    }

    private void refreshPredictionsNow() {
        if (keyboardView == null) return;
        syncBanglaVowelMode();
        final int gen = ++predictionGen;
        keyboardView.clearTouchHint();
        if (hindiComposer != null && hindiComposer.isComposing() && keyboardView.isHindi()) {
            keyboardView.setToolbarIdleMode(false);
            keyboardView.setSuggestions(hindiComposer.barSuggestions());
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        String[] ctx = getTypingContext();

        // Auto-capitalization used to run only at the very end of this method, so every early
        // return below (an empty field, an OTP/screenshot/clipboard chip, a numeric field) skipped
        // it -- which is exactly why the first letter in an empty field never came out capital.
        // Run it up front instead, so it applies on every path.
        applyAutoCapitalizeAtStart();

        final InputConnection chipIc = getCurrentInputConnection();
        keyboardView.setMiddleBlocked(false);
        keyboardView.setUndoSideSlot(-1);
        keyboardView.setContextChips(java.util.Collections.<String>emptyList());
        barWordsHidden = false;
        if (undoPending) {
            if (undoChipShowing()) {
                Object[] chip = waitingChip(chipIc, ctx[0]);
                if (chip != null) {
                    int side = undoSideSlot();
                    List<String> bar = new ArrayList<>(Arrays.asList("", (String) chip[0], ""));
                    bar.set(side, uiText("تراجع", "Undo", "Deshacer"));
                    int type = (Integer) chip[1];
                    if (type == 2) ensureShotThumb();
                    keyboardView.setToolbarIdleMode(false);
                    keyboardView.setMiddleBlocked((Boolean) chip[2]);
                    keyboardView.setSuggestions(bar, type);
                    keyboardView.setUndoSideSlot(side);
                    keyboardView.setEmojiKeySuggestion(null);
                    keyboardView.clearKeyWords();
                    return;
                }
                keyboardView.setToolbarIdleMode(false);
                keyboardView.setSuggestions(Arrays.asList("", uiText("تراجع", "Undo", "Deshacer"), ""), 5);
                keyboardView.setEmojiKeySuggestion(null);
                keyboardView.clearKeyWords();
                return;
            }
            uiHandler.removeCallbacks(undoChipReveal);
            uiHandler.postDelayed(undoChipReveal,
                    Math.max(30L, UNDO_CHIP_DELAY_MS - (SystemClock.uptimeMillis() - undoRecordTime) + 20L));
            // The field was emptied: stay on the plain bar until the Undo card comes in, rather
            // than starting the toolbar only for the card to replace it a moment later.
            // A bar that already shows its tools (a number pad) keeps them until then.
            if (ctx[0].isEmpty() && (ctx[1] == null || ctx[1].isEmpty()) && waitingChip(chipIc, ctx[0]) == null) {
                if (!keyboardView.toolsOnShow()) keyboardView.setToolbarIdleMode(false);
                keyboardView.setSuggestions(java.util.Collections.<String>emptyList());
                keyboardView.setEmojiKeySuggestion(null);
                keyboardView.clearKeyWords();
                return;
            }
        }
        if (!gifSearchFocused && otpChipWins(chipIc) && ctx[0].isEmpty() && fieldIsEmpty(chipIc)) {

            keyboardView.setToolbarIdleMode(false);
            keyboardView.setSuggestions(Arrays.asList("", currentOtpCode(), ""), 3);
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        if (!gifSearchFocused && !numericFieldActive && hasValidShotChip() && chipPrefixOk(ctx[0]) && chipFieldOk(chipIc)) {
            ensureShotThumb();
            keyboardView.setToolbarIdleMode(false);
            keyboardView.setMiddleBlocked(!editorAcceptsScreenshot());
            keyboardView.setSuggestions(Arrays.asList("", uiText("لصق", "Paste", "Pegar"), ""), 2);
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        if (!lastGlidedCandidates.isEmpty() && lastGlidedWord != null && ctx[0].isEmpty()) {
            keyboardView.setToolbarIdleMode(false);
            keyboardView.setSuggestions(lastGlidedCandidates);
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        if (!noPasteField && !numericFieldActive && hasValidClipChip() && ctx[0].isEmpty() && chipFieldOk(chipIc)) {
            keyboardView.setToolbarIdleMode(false);
            keyboardView.setSuggestions(Arrays.asList("", clipChipDisplay(clipChipText), ""), 4);
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        List<String> appSmartChips = buildAppAwareSmartChips(chipIc, ctx[0]);
        if (!appSmartChips.isEmpty()) {
            keyboardView.setToolbarIdleMode(false);
            keyboardView.setContextChips(appSmartChips);
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        if (numericFieldActive || noSuggestionsField) {
            // Number pads, password and no-suggestion fields keep the toolbar, as they have no words to show.
            keyboardView.setToolbarIdleMode(true);
            keyboardView.setSuggestions(java.util.Collections.<String>emptyList());
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }

        if (ctx[0].isEmpty() && (ctx[1] == null || ctx[1].isEmpty())) {
            keyboardView.setToolbarIdleMode(true);
            keyboardView.setSuggestions(java.util.Collections.<String>emptyList());
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        // Words above the letters: the bar keeps its tools the whole time (no blink per key).
        // Otherwise the bar keeps what it shows until the words arrive, and shows the tools
        // when there are none (as Gboard does, e.g. on a number or after a quote).
        if (keyboardPrefs.isWordsOnKeysEnabled() && !hindiTranslitActive() && !banglaPhoneticActive()) {
            keyboardView.setToolbarIdleMode(true);
        }

        // After the word is finished, the emoji suggestion lives for one space only: a second
        // space (or anything else) before the next word hides it.
        boolean singleSpaceAfterWord = false;
        if (ctx[0].isEmpty() && chipIc != null) {
            CharSequence two = textBefore(chipIc, 2);
            singleSpaceAfterWord = two != null && two.length() == 2
                    && !Character.isWhitespace(two.charAt(0)) && two.charAt(1) == ' ';
        }
        String emojiSuggestion = !ctx[0].isEmpty() ? EmojiSuggester.suggestFor(ctx[0], keyboardView.getActiveLanguageCode())
                : (singleSpaceAfterWord && ctx[1] != null && !ctx[1].isEmpty() ? EmojiSuggester.suggestFor(ctx[1], keyboardView.getActiveLanguageCode()) : null);
        keyboardView.setEmojiKeySuggestion(emojiSuggestion);

        // "word." with no space yet is a finished word: suggest the next word instead of
        // offering to replace it (picking would otherwise delete the word and its mark).
        final String finished = FinishedWord.wordOf(ctx[0]);
        final String c0 = finished != null ? "" : ctx[0];
        final String c1 = finished != null ? finished : ctx[1];
        final String c2 = finished != null ? ctx[1] : ctx[2];
        final boolean arabic = keyboardView.isArabic();
        // Composing languages (abc → Hindi/Bangla) type Latin keys into another script, so their
        // keys cannot be checked against the words.
        final boolean touchHintOk = !c0.isEmpty() && !hindiTranslitActive() && !banglaPhoneticActive();
        final boolean keyWordsMode = keyboardPrefs.isWordsOnKeysEnabled() && !hindiTranslitActive() && !banglaPhoneticActive();
        final boolean strongCorrect = keyboardPrefs.isAutoCorrectStrong();
        final boolean latinCase = latinCaseLanguage();
        final String shownContext = shownKey(c0, c1);   // taken now, with the language of this request
        final TapProximity touches = c0.isEmpty() ? null : tapsFor(c0);
        try {
            predictionExecutor.execute(() -> {
                if (gen != predictionGen) return;
                final List<List<String>> both = predictionEngine.getSuggestionsWithExtras(c0, c1, c2, arabic, touches);
                final List<String> suggestions = both.get(0);
                final List<String> extras = keyWordsMode ? both.get(1) : java.util.Collections.emptyList();
                final java.util.Set<String> nextLetters = touchHintOk ? predictionEngine.possibleNextLetters(c0, arabic) : null;
                // Everything the main thread needs from the word lists is worked out here, so it
                // never waits on them (they are busy learning right after a space): each word's
                // usual capitals, and the correction for the word being typed (as LatinIME does).
                final List<String> storedCase = latinCase ? storedCase(suggestions) : suggestions;
                final List<String> storedCaseExtras = latinCase ? storedCase(extras) : extras;
                final String correction = c0.isEmpty() ? null : predictionEngine.findAutoCorrection(c0, arabic, strongCorrect, touches, c1);
                uiHandler.post(() -> {
                    if (gen != predictionGen || keyboardView == null) return;
                    shownFor = shownContext;
                    shownCorrection = correction;
                    shownCorrectionStrong = strongCorrect;
                    keyboardView.setTouchHint(nextLetters, l -> predictionEngine.foldLetter(l, arabic));
                    List<String> cased = applyCase(storedCase, c0);
                    shownWords = cased;
                    shownExtras = java.util.Collections.emptyList();
                    shownRaw = suggestions;
                    shownRawExtras = extras;
                    if (!arabic) {
                        keyboardView.updateAutoCapitalization(shouldAutoCapitalizeEnglish());
                    }
                    if (keyWordsMode) {
                        // Words above the letters: the bar shows its tools, the words sit on the keys.
                        barWordsHidden = true;
                        keyboardView.setToolbarIdleMode(true);
                        keyboardView.setSuggestions(java.util.Collections.<String>emptyList());
                        // The three slots, then the next-best words to fill a key two slots would share.
                        keyWordExtras = extras;
                        List<String> casedExtras = applyCase(storedCaseExtras, c0);
                        shownExtras = casedExtras;
                        List<String> onKeys = new ArrayList<>(cased);
                        onKeys.addAll(casedExtras);
                        keyboardView.setKeyWords(onKeys, cased.size(), c0, l -> predictionEngine.foldLetter(l, arabic));
                    } else {
                        barWordsHidden = false;
                        keyboardView.clearKeyWords();
                        boolean anyWord = false;
                        for (String w : cased) if (w != null && !w.isEmpty()) { anyWord = true; break; }
                        keyboardView.setToolbarIdleMode(!anyWord);
                        keyboardView.setSuggestions(anyWord ? cased : java.util.Collections.<String>emptyList());
                    }
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            AppLogger.log("BlackBerryImeService", "refreshPredictionsNow()", e);
        }
    }

    // The words on show (bar slots, then the extras on the keys) and the correction for the
    // word being typed, all worked out in the background for the context in shownFor. A pick or
    // a space uses them as shown instead of asking the word lists again on the main thread.
    private String shownFor = null;
    private List<String> shownWords = java.util.Collections.emptyList();
    private List<String> shownExtras = java.util.Collections.emptyList();
    private List<String> shownRaw = java.util.Collections.emptyList();
    private List<String> shownRawExtras = java.util.Collections.emptyList();
    private String shownCorrection = null;
    private boolean shownCorrectionStrong = false;

    // The context the words were worked out for: the typed word, the one before it and the
    // keyboard language (a switch from English to French must not reuse the English words).
    private String shownKey(String prefix, String prev) {
        return prefix + '\u0000' + prev + '\u0000' + keyboardView.getCurrentLangCode();
    }

    private boolean shownMatches(String prefix, String prev) {
        return shownFor != null && shownFor.equals(shownKey(prefix, prev));
    }

    // Words above the letters: the bar's words are hidden, so a tap or swipe on the bar must not
    // put a hidden word in; only a flick up from a key with a word does.
    private boolean barWordsHidden = false;
    private boolean keyWordFlickPick = false;
    // The next-best words shown on the keys after the three slots (index 3 and up).
    private List<String> keyWordExtras = java.util.Collections.emptyList();

    @Override
    public void onShowKeyboardPicker() {
        try {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showInputMethodPicker();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onShowKeyboardPicker()", e);
        }
    }

    @Override
    public void onKeyWordFlick(int suggestionIndex) {
        // Typing into the keyboard's own search or sticker field: this doesn't reach the app.
        if (gifSearchFocused) return;
        keyWordFlickPick = true;
        try {
            onSwipeUpSuggestion(suggestionIndex);
        } finally {
            keyWordFlickPick = false;
        }
    }

    private boolean autoSpaceBlockedField = false;

    /**
     * Optional: a letter or digit typed straight after "word?" or "word!" gets a space first.
     * Deliberately narrow so it never touches anything else: only right after a letter/digit
     * followed by one ? ! or ؟, never in links, emails, passwords or number fields, and never
     * when the word looks like an address or code (contains / . @ : = and similar).
     */
    private void maybeAutoSpaceAfterPunctuation(InputConnection ic, String text) {
        if (text == null || text.isEmpty() || autoSpaceBlockedField || passwordFieldActive) return;
        if (!keyboardPrefs.isAutoSpaceAfterPunctuation()) return;
        if (!Character.isLetterOrDigit(text.codePointAt(0))) return;
        try {
            // The text before the cursor first (usually already known): only after ? or ! is
            // the app asked whether text is selected, so a normal letter never waits on it.
            CharSequence cs = textBefore(ic, 64);
            if (cs == null || cs.length() < 2) return;
            String b = cs.toString();
            int n = b.length();
            char p = b.charAt(n - 1);
            if (p != '?' && p != '!' && p != '\u061F') return;
            CharSequence sel = ic.getSelectedText(0);
            if (sel != null && sel.length() > 0) return;
            if (!Character.isLetterOrDigit(b.charAt(n - 2))) return;
            int s = n - 1;
            while (s > 0 && !Character.isWhitespace(b.charAt(s - 1))) s--;
            if (s == 0 && n >= 64) return; // the word may be longer than what we can see
            String token = b.substring(s, n - 1);
            for (int i = 0; i < token.length(); i++) {
                if ("/.@:=#&%\\_<>*+~|^$".indexOf(token.charAt(i)) >= 0) return;
            }
            ic.commitText(" ", 1);
            invalidateTextCache();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "maybeAutoSpaceAfterPunctuation()", e);
        }
    }

    // The word the user just accepted from the suggestion bar; its trailing space may be removed
    // if the very next key is a period or comma (only when that option is on).
    private String lastSuggestionWord = null;

    /** The letters typed lately and where each was touched, for corrections. */
    private final TapProximity.Trace tapTrace = new TapProximity.Trace();

    /** The touches of this word when it is what was just typed, with the keys' places; else null. */
    private TapProximity tapsFor(String word) {
        return keyboardView == null ? null : tapTrace.snapshot(word, keyboardView.keyGeometry());
    }

    /** Adds text to the keyboard's own field (search or sticker), within that field's limit.
     *  False when none of it fits. */
    private boolean appendToSearchField(String text) {
        gifQueryBuilder.append(text);
        if (stickerMakeMode) {
            // A sticker holds a short line: letters past the limit aren't taken.
            int max = KeyboardPreferences.MY_STICKER_MAX_CHARS;
            if (gifQueryBuilder.codePointCount(0, gifQueryBuilder.length()) > max) {
                gifQueryBuilder.setLength(gifQueryBuilder.offsetByCodePoints(0, max));
            }
        }
        return true;
    }

    /** The copied-text card while the keyboard's own field is open: the text goes into that
     *  field, as typed, on one line and up to the field's limit. */
    private void pasteIntoSearchField(String text) {
        String line = text.replaceAll("\\s+", " ").trim();
        int before = gifQueryBuilder.length();
        for (int i = 0; i < line.length(); ) {
            int end = line.offsetByCodePoints(i, 1);
            if (!appendToSearchField(line.substring(i, end))) break;
            i = end;
        }
        if (gifQueryBuilder.length() != before) updateGifQueryDisplay();
    }

    /** Letters at the end of the text: the word being typed there. */
    private static int lastWordLength(CharSequence before) {
        int n = before.length();
        while (n > 0 && Character.isLetter(before.charAt(n - 1))) n--;
        return before.length() - n;
    }

    /**
     * Vietnamese (Telex): the word before the cursor as this key changes it ("tiêng" + s → tiếng),
     * or null when the key only adds itself. Links, addresses, passwords and codes are left alone.
     */
    private String telexWord(CharSequence before, String text) {
        if (keyboardView == null || !KeyboardPreferences.LANG_VI.equals(keyboardView.getCurrentLangCode())
                || text.length() != 1 || before == null) return null;
        int len = lastWordLength(before);
        int at = before.length() - len;
        if (len == 0 || len > 8) return null;
        if (at > 0 && "@/\\._-0123456789".indexOf(before.charAt(at - 1)) >= 0) return null;
        String word = before.subSequence(at, before.length()).toString();
        String typed = VietnameseTelex.type(word, text.charAt(0));
        return typed.equals(word + text) ? null : typed;
    }

    @Override
    public void onCharacterTyped(String text) {
        tapTrace.add(text, keyboardView != null ? keyboardView.tapPoint() : null);
        justLearnedWord = null;   // typing on: the word learned last was kept
        if (gifSearchFocused) {
            String telex = telexWord(gifQueryBuilder, text);
            if (telex != null) {
                gifQueryBuilder.setLength(gifQueryBuilder.length() - lastWordLength(gifQueryBuilder));
                text = telex;
            }
            if (appendToSearchField(text)) updateGifQueryDisplay();
            return;
        }
        if (translateBarActive) {
            if (translateLangSearchActive) {
                if (!"\n".equals(text)) {
                    translateLangQuery.append(text);
                    refreshTranslateLangList();
                }
                return;
            }
            translateInputBuilder.append(text);
            updateTranslateBarUi();
            scheduleLiveTranslation();
            return;
        }
        if (clipAddActive) {
            clipAddBuilder.append(text);
            updateClipAddBarUi();
            return;
        }
        clearUndo();
        clearGlidedWordState();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        final String acceptedWord = lastSuggestionWord;
        lastSuggestionWord = null;
        if (acceptedWord != null) keepSpaceBeforeNextWord(ic, acceptedWord);
        else if (lastAutoCorrectResult != null && !" ".equals(text)) keepSpaceBeforeNextWord(ic, lastAutoCorrectResult);
        if (hindiTranslitActive()) {
            if (hindiComposer().handleCharacter(text)) {
                refreshPredictions();
                return;
            } else if (hindiComposer().isComposing()) {
                hindiComposer().finish();   // space or punctuation keeps the Hindi word
            }
        }
        if (!autoSpaceBlockedField && !passwordFieldActive) {
            CharSequence before = textBefore(ic, 12);
            String telex = telexWord(before, text);
            CharSequence sel = telex != null ? ic.getSelectedText(0) : null;
            if (telex != null && (sel == null || sel.length() == 0)) {
                // Only what changes is written again: the letters before it stay as they are.
                String old = before.subSequence(before.length() - lastWordLength(before), before.length()).toString();
                int same = 0;
                while (same < old.length() && same < telex.length() && old.charAt(same) == telex.charAt(same)) same++;
                replaceAroundCursor(ic, old.length() - same, 0, telex.substring(same));
                lastSpaceTapTime = 0L;
                chipsFresh = false;
                refreshPredictions();
                return;
            }
        }
        if (banglaPhoneticActive()) {
            composer().setFixedLayout(keyboardPrefs.getBanglaLayout() >= 1);
            if (" ".equals(text) || "।".equals(text) || ".".equals(text)) {
                composer().finish();
            } else if (composer().handleCharacter(text)) {
                syncBanglaVowelMode();
                refreshPredictions();
                return;
            } else if (composer().isComposing()) {
                composer().finish();   // commitText replaces the composing region
            }
        }
        if (acceptedWord != null && SpaceBeforePunct.isMark(text) && keyboardPrefs.isRemoveSpaceBeforePunct()
                && !passwordFieldActive && !numericFieldActive) {
            try {
                CharSequence sel = ic.getSelectedText(0);
                if (sel == null || sel.length() == 0) {
                    if (SpaceBeforePunct.canRemove(textBefore(ic, acceptedWord.length() + 3), acceptedWord)) {
                        ic.deleteSurroundingText(1, 0);
                        invalidateTextCache();
                    }
                }
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "remove space before punctuation", e);
            }
        }
        // A picked suggestion already ends in a space: a space pressed right after it adds no
        // second one (it still counts toward the double-space period).
        if (acceptedWord != null && " ".equals(text)) {
            CharSequence justPicked = textBefore(ic, acceptedWord.length() + 1);
            if (justPicked != null && (acceptedWord + " ").contentEquals(justPicked)) {
                lastSpaceTapTime = SystemClock.uptimeMillis();
                refreshPredictions();
                return;
            }
        }
        maybeAutoSpaceAfterPunctuation(ic, text);
        String[] ctx = getTypingContext();
        String currentPrefix = ctx[0];
        String prevWord = ctx[1];
        String prevWord2 = ctx[2];

        // The "fresh" state of the copied-text / screenshot chips ends on a typed character;
        // a space or a period alone keeps it.
        if (!" ".equals(text) && !".".equals(text)) chipsFresh = false;
        // Typing only hides the code / screenshot / clipboard chips; they stay valid and show
        // again whenever their normal conditions hold, until their time window ends.

        if (" ".equals(text)) {
            long now = SystemClock.uptimeMillis();
            if (!currentPrefix.isEmpty() && keyboardPrefs.isAutoExpandShortcuts() && !noSuggestionsField) {
                String expanded = keyboardPrefs.findShortcutExpansion(currentPrefix);
                if (expanded != null && !expanded.isEmpty()) {
                    replaceAroundCursor(ic, currentPrefix.length(), 0, expanded + spaceAfter(expanded));
                    // Not learned: a shortcut's text can be in any language, not the active one.
                    lastSpaceTapTime = 0L;
                    refreshPredictions();
                    return;
                }
            }
            if (currentPrefix.isEmpty() && keyboardPrefs.isDoubleSpacePeriod() && !noSuggestionsField && (now - lastSpaceTapTime < 320L)) {
                CharSequence beforeTwo = textBefore(ic, 2);
                if (beforeTwo != null && beforeTwo.length() >= 2 && beforeTwo.charAt(1) == ' ' && !Character.isWhitespace(beforeTwo.charAt(0))) {
                    ic.deleteSurroundingText(1, 0);
                    ic.commitText(keyboardView != null && keyboardView.isHindi() ? "। "
                            : keyboardView != null && keyboardView.isUrdu() ? "۔ "
                            : keyboardView != null && keyboardView.isBangla() ? "। " : ". ", 1);
                    lastSpaceTapTime = 0L;
                    refreshPredictions();
                    return;
                }
            }

            if (!currentPrefix.isEmpty() && keyboardPrefs.isAutoCorrectEnabled() && !noSuggestionsField && !autoCorrectBlocked && currentPrefix.indexOf('@') < 0
                    && !typedBeforeLanguageSwitch(currentPrefix)
                    && !currentPrefix.equalsIgnoreCase(rejectedAutoCorrectWord)
                    && !keyboardPrefs.isAutoCorrectException(currentPrefix)) {
                boolean strong = keyboardPrefs.isAutoCorrectStrong();
                String correction = shownMatches(currentPrefix, prevWord) && shownCorrectionStrong == strong
                        ? shownCorrection
                        : predictionEngine.findAutoCorrection(currentPrefix, keyboardView.isArabic(), strong, tapsFor(currentPrefix), prevWord);
                if (correction != null) {
                    // Keep punctuation typed around the word ("¿qué", "hello,"): the correction
                    // only covers the letters.
                    correction = keepEdgePunctuation(currentPrefix, correction);
                    // Fixing a word mid-text: the space already after it is reused, not doubled.
                    replaceAroundCursor(ic, currentPrefix.length(), spaceAfterCursor(ic, 0) ? 1 : 0, correction + " ");
                    learnInBackground(correction, prevWord, prevWord2, keyboardView.isArabic());
                    keyboardPrefs.recordWord(keyboardView.getCurrentLangCode());
                    keyboardPrefs.addStat("stat_autocorrects", 1);
                    if (!keyboardPrefs.isIncognitoMode() && !passwordFieldActive) keyboardPrefs.addTypo(currentPrefix, 1);
                    lastAutoCorrectOriginal = currentPrefix;
                    lastAutoCorrectResult = correction;
                    int afterCursor = cursorNow(ic);
                    if (afterCursor >= 0) {
                        recordAutoCorrectUndo(currentPrefix, correction + " ", afterCursor);
                    }
                    lastSpaceTapTime = 0L;
                    refreshPredictions();
                    return;
                }
            }
            lastSpaceTapTime = now;
        } else {
            lastSpaceTapTime = 0L;
            // The user kept going after a correction, so they accepted it: forget earlier undos
            // of that word (only 2 undos in a row switch its correction off).
            if (lastAutoCorrectOriginal != null && !keyboardPrefs.isIncognitoMode()) {
                keyboardPrefs.resetAutoCorrectUndo(lastAutoCorrectOriginal);
            }
            lastAutoCorrectOriginal = null;
            lastAutoCorrectResult = null;
        }

        if (" ".equals(text) || ".".equals(text) || "۔".equals(text) || "؟".equals(text) || "?".equals(text)
                || "،".equals(text) || ",".equals(text) || "!".equals(text)) {
            boolean midEmail = ".".equals(text) && currentPrefix.indexOf('@') > 0;
            if (!currentPrefix.isEmpty() && !midEmail) {
                if (!typedBeforeLanguageSwitch(currentPrefix)) {
                    learnInBackground(currentPrefix, prevWord, prevWord2, keyboardView.isArabic());
                }
                keyboardPrefs.recordWord(keyboardView.getCurrentLangCode());
            }
            langSwitchWord = null;
        }

        // An address that ended a sentence ("write to me@x.com.") is never learned at the
        // period itself (the dot could still be part of the domain), so catch it here once the
        // space proves the address really ended.
        if (" ".equals(text) && currentPrefix.isEmpty() && prevWord != null
                && prevWord.indexOf('@') > 0 && prevWord.endsWith(".")) {
            learnEmailIfValid(prevWord);
        }

        String outText = shouldApplyUnicodeFont()
                ? BkeyUnicodeFonts.transform(text, keyboardPrefs.getUnicodeFontStyle())
                : text;
        ic.commitText(outText, 1);
        syncBanglaVowelMode();
        refreshPredictions();
    }

    @Override
    public boolean onBackspaceSingle() {
        tapTrace.removeLast();
        unlearnIfDeletingJustLearned();
        return backspaceOnce(false);
    }

    /** The word learned last, while the user has typed nothing after it but its space. */
    private String justLearnedWord, justLearnedPrev, justLearnedPrev2;

    /**
     * As LatinIME unlearns a word being deleted: Backspace reaching the end of the word just
     * learned (only its space or punctuation deleted since) means it was not wanted.
     */
    private void unlearnIfDeletingJustLearned() {
        final String word = justLearnedWord;
        if (word == null || predictionEngine == null) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) { justLearnedWord = null; return; }
        CharSequence cs = textBefore(ic, word.length() + 3);
        String before = cs == null ? "" : cs.toString();
        if (before.endsWith(word)) {
            // This Backspace starts deleting the word itself.
            unlearnJustLearned();
            return;
        }
        // Only the space or punctuation after it goes: keep watching; anything else ends it.
        if (!withoutTrailingPunctuation(before).endsWith(word)) justLearnedWord = null;
    }

    /** The same for a swipe, which deletes the word with the space after it in one go. */
    private void unlearnIfSwipedAway(String deleted) {
        if (justLearnedWord == null || predictionEngine == null) return;
        if (withoutTrailingPunctuation(deleted).endsWith(justLearnedWord)) unlearnJustLearned();
        else justLearnedWord = null;
    }

    private void unlearnJustLearned() {
        final String word = justLearnedWord;
        final String prev = justLearnedPrev, prev2 = justLearnedPrev2;
        justLearnedWord = null;
        try {
            predictionExecutor.execute(() -> predictionEngine.unlearnWord(word, prev, prev2));
        } catch (java.util.concurrent.RejectedExecutionException e) {
            predictionEngine.unlearnWord(word, prev, prev2);
        }
    }

    private static String withoutTrailingPunctuation(String s) {
        int end = s.length();
        while (end > 0 && !Character.isLetterOrDigit(s.charAt(end - 1))) end--;
        return s.substring(0, end);
    }

    @Override
    public boolean onBackspaceRepeat() {
        tapTrace.removeLast();
        unlearnIfDeletingJustLearned();
        return backspaceOnce(true);
    }

    /** held: part of a press-and-hold, so the removed text can be undone; a single tap hides the undo card. */
    private boolean backspaceOnce(boolean held) {
        if (gifSearchFocused) {
            int len = gifQueryBuilder.length();
            if (len <= 0) return false;
            // A whole character, so an emoji's two halves go together.
            gifQueryBuilder.setLength(gifQueryBuilder.offsetByCodePoints(len, -1));
            updateGifQueryDisplay();
            return true;
        }
        if (translateBarActive) {
            if (translateLangSearchActive) {
                int len = translateLangQuery.length();
                if (len <= 0) return false;
                translateLangQuery.deleteCharAt(len - 1);
                refreshTranslateLangList();
                return true;
            }
            int len = translateInputBuilder.length();
            if (len <= 0) return false;
            translateInputBuilder.deleteCharAt(len - 1);
            updateTranslateBarUi();
            scheduleLiveTranslation();
            return true;
        }
        if (clipAddActive) {
            int len = clipAddBuilder.length();
            if (len <= 0) return false;
            clipAddBuilder.deleteCharAt(len - 1);
            updateClipAddBarUi();
            return true;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        if (!held) clearUndo();
        if (hindiComposer != null && hindiComposer.isComposing() && hindiComposer.handleBackspace()) {
            lastAutoCorrectOriginal = null;
            lastAutoCorrectResult = null;
            refreshPredictions();
            return true;
        }
        if (banglaPhoneticActive() && composer().isComposing() && composer().handleBackspace()) {
            // The normal delete path clears these on its way out; do the same here so a stale
            // autocorrect/undo state cannot show an Undo chip instead of Bangla suggestions.
            lastAutoCorrectOriginal = null;
            lastAutoCorrectResult = null;
            syncBanglaVowelMode();
            refreshPredictions();
            return true;
        }
        // While typing or deleting it is already known that nothing is selected.
        CharSequence selected = textCache.nothingSelected(SystemClock.uptimeMillis()) ? null : ic.getSelectedText(0);
        boolean deleted;
        if (selected != null && selected.length() > 0) {
            if (undoAllowed()) {
                int c = cursorNow(ic);
                if (c >= 0) recordUndo(selected.toString(), c + selected.length());
            }
            ic.commitText("", 1);
            clearGlidedWordState();
            deleted = true;
        } else if (!held && lastGlidedCommitText != null && deleteLastGlidedWordIfImmediate(ic)) {
            deleted = true;
        } else if (lastAutoCorrectResult != null && undoAutoCorrectIfImmediate(ic)) {
            clearUndo();
            deleted = true;
        } else {
            CharSequence before = textBefore(ic, 1);
            EditorInfo ei = getCurrentInputEditorInfo();
            boolean rawKeyField = ei != null && ei.inputType == android.text.InputType.TYPE_NULL;
            if (rawKeyField || before == null) {
                // Terminals (Termux, SSH apps) and fields that don't share their text: the
                // keyboard can't see what's there, so send a real Delete key press, as a
                // hardware keyboard would. The app does the deleting itself.
                sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL);
                deleted = true;
            } else if (before.length() == 0) {
                // Nothing before the cursor that the app shares with the keyboard. In a plain
                // empty field there is nothing to delete, but web code editors (GitLab, GitHub,
                // VS Code in the browser) keep their text out of reach and show the keyboard an
                // empty box, so they only react to a real Delete key -- as Gboard sends. A Delete
                // key in a truly empty field does nothing, so it is safe to send either way.
                sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL);
                deleted = false;
            } else {
                // Bengali text goes one character at a time, the last typed first (a vowel sign
                // before its letter), as LatinIME and Gboard delete it. Emoji, flags and other
                // characters built from several code points keep going as one.
                CharSequence prev = textBefore(ic, 2);
                boolean bengaliBefore = prev != null && prev.length() > 0;
                if (bengaliBefore) {
                    int cp = Character.codePointBefore(prev, prev.length());
                    bengaliBefore = cp >= 0x0980 && cp <= 0x09FF;
                }
                int len = keyboardView != null && keyboardView.isBangla() && bengaliBefore ? 1 : lastGraphemeLength(ic);
                if (held && undoAllowed()) {
                    CharSequence gone = textBefore(ic, len);
                    int c = undoPending ? undoCursor : cursorNow(ic);
                    if (gone != null) recordUndo(gone.toString(), c);
                }
                ic.deleteSurroundingText(len, 0);
                deleted = true;
            }
        }
        if (deleted) {
            lastAutoCorrectOriginal = null;
            lastAutoCorrectResult = null;
            syncBanglaVowelMode();
            refreshPredictions();
        }
        return deleted;
    }

    private boolean undoAutoCorrectIfImmediate(InputConnection ic) {
        String expected = lastAutoCorrectResult + " ";
        CharSequence before = textBefore(ic, expected.length());
        if (before == null || !expected.equals(before.toString())) return false;
        replaceAroundCursor(ic, expected.length(), 0, lastAutoCorrectOriginal);
        rejectedAutoCorrectWord = lastAutoCorrectOriginal;
        // The word put in was not wanted, so it no longer counts as typed (LatinIME's revert).
        if (lastAutoCorrectResult.equals(justLearnedWord)) unlearnJustLearned();
        // Remember it for good (not just until the next correction), unless nothing is being saved.
        // It only becomes permanent after the 2nd reversal of the same word.
        if (!keyboardPrefs.isIncognitoMode()) {
            keyboardPrefs.addTypo(lastAutoCorrectOriginal, -1);
            if (keyboardPrefs.bumpAutoCorrectUndo(lastAutoCorrectOriginal) >= KeyboardPreferences.AUTOCORRECT_UNDOS_TO_STOP) {
                keyboardPrefs.addAutoCorrectException(lastAutoCorrectOriginal);
            }
        }
        return true;
    }

    private int lastGraphemeLength(InputConnection ic) {
        CharSequence before = textBefore(ic, 32);
        if (before == null || before.length() == 0) return 1;
        String str = before.toString();
        try {
            java.text.BreakIterator it = java.text.BreakIterator.getCharacterInstance();
            it.setText(str);
            int end = str.length();
            int start = it.preceding(end);
            if (start == java.text.BreakIterator.DONE || start >= end) start = end - 1;
            int len = end - start;

            int cp = str.codePointBefore(end);
            boolean emojiLike = cp > 0xFFFF || (cp >= 0x2190 && cp <= 0x2BFF) || cp == 0xFE0F || cp == 0x200D || (cp >= 0x20E3 && cp <= 0x20E3);
            if (!emojiLike && len > 1) {
                len = Character.charCount(cp);
            }
            return Math.max(1, Math.min(len, 32));
        } catch (Exception e) {
            return Character.charCount(str.codePointBefore(str.length()));
        }
    }

    // Faster swipe-delete: swipes less than this apart count as one run.
    private static final long SWIPE_DELETE_RUN_MS = 700L;
    private int swipeDeleteRun = 0;
    private long lastSwipeDeleteUptime = 0L;

    /** How many words this swipe deletes: 1, or with the faster option on, 2 from the 4th quick
     *  swipe in a row and 3 from the 7th. A pause longer than SWIPE_DELETE_RUN_MS starts over. */
    private int wordsForThisSwipe() {
        long now = SystemClock.uptimeMillis();
        swipeDeleteRun = (now - lastSwipeDeleteUptime) < SWIPE_DELETE_RUN_MS ? swipeDeleteRun + 1 : 1;
        lastSwipeDeleteUptime = now;
        if (!keyboardPrefs.isFastSwipeDelete()) return 1;
        return swipeDeleteRun >= 7 ? 3 : swipeDeleteRun >= 4 ? 2 : 1;
    }

    @Override
    public boolean onSwipeLeftDeleteWord() {
        if (gifSearchFocused) {
            // In the keyboard's own field: the last word goes, as in the app's field.
            String q = gifQueryBuilder.toString();
            int end = q.length();
            while (end > 0 && Character.isWhitespace(q.charAt(end - 1))) end--;
            int start = end;
            while (start > 0 && !Character.isWhitespace(q.charAt(start - 1))) start--;
            if (start == q.length()) return false;
            gifQueryBuilder.setLength(start);
            updateGifQueryDisplay();
            return true;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        // The word being composed (Bangla, Hindi) is ended in the field first, so the delete
        // below and the next letter never act on a composing region the keyboard forgot.
        finishRomanComposing();

        android.view.inputmethod.ExtractedTextRequest selReq = new android.view.inputmethod.ExtractedTextRequest();
        android.view.inputmethod.ExtractedText selEt = ic.getExtractedText(selReq, 0);
        if (selEt != null && selEt.selectionEnd > selEt.selectionStart) {
            if (undoAllowed() && selEt.text != null) {
                try {
                    String sel = selEt.text.subSequence(selEt.selectionStart, selEt.selectionEnd).toString();
                    recordUndo(sel, selEt.startOffset + selEt.selectionEnd);
                } catch (Exception e) {
                    AppLogger.log("BlackBerryImeService", "swipe undo", e);
                }
            }
            ic.commitText("", 1);
            refreshPredictions();
            return true;
        }

        // Same as backspace: right after an auto-correction, the swipe brings the original word back.
        if (lastAutoCorrectResult != null && undoAutoCorrectIfImmediate(ic)) {
            clearUndo();
            lastAutoCorrectOriginal = null;
            lastAutoCorrectResult = null;
            refreshPredictions();
            return true;
        }

        int words = wordsForThisSwipe();
        CharSequence cs = textBefore(ic, words > 1 ? 192 : 64);
        if (cs == null || cs.length() == 0) return false;
        String before = cs.toString();

        int i = before.length();
        for (int w = 0; w < words && i > 0; w++) {
            while (i > 0 && Character.isWhitespace(before.charAt(i - 1))) {
                i--;
            }
            while (i > 0 && !Character.isWhitespace(before.charAt(i - 1))) {
                i--;
            }
        }
        int deleteLength = before.length() - i;
        if (deleteLength > 0) {
            if (undoAllowed()) {
                int c = undoPending ? undoCursor
                        : (selEt != null && selEt.selectionStart >= 0 ? selEt.startOffset + selEt.selectionStart : cursorNow(ic));
                recordUndo(before.substring(i), c);
            }
            unlearnIfSwipedAway(before.substring(i));
            ic.deleteSurroundingText(deleteLength, 0);
            keyboardPrefs.addStat("stat_swipe_deletes", 1);
        }
        refreshPredictions();
        return deleteLength > 0;
    }

    @Override
    public boolean onSwipeSelectAll() {
        // Typing into the keyboard's own search or sticker field: this doesn't reach the app.
        if (gifSearchFocused) return false;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        // As with the swipe delete: the word being composed is ended before selecting.
        finishRomanComposing();
        if (keyboardPrefs != null && keyboardPrefs.getSwipeSelectMode() == 1) {
            try {
                return selectCurrentParagraph(ic);
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "selectCurrentParagraph()", e);
                return false;
            }
        }

        try {
            if (ic.performContextMenuAction(android.R.id.selectAll)) return true;
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onSwipeSelectAll()", e);
        }

        android.view.inputmethod.ExtractedTextRequest req = new android.view.inputmethod.ExtractedTextRequest();
        android.view.inputmethod.ExtractedText et = ic.getExtractedText(req, 0);
        if (et == null || et.text == null || et.text.length() == 0) return false;
        return ic.setSelection(0, et.text.length());
    }

    /** Selects the paragraph around the cursor: from the line break before it to the one after. */
    private boolean selectCurrentParagraph(InputConnection ic) {
        android.view.inputmethod.ExtractedText et = null;
        try {
            et = ic.getExtractedText(new android.view.inputmethod.ExtractedTextRequest(), 0);
        } catch (Exception ignored) {
        }
        if (et != null && et.text != null && et.selectionStart >= 0) {
            CharSequence t = et.text;
            int len = t.length();
            int from = Math.min(Math.max(Math.min(et.selectionStart, et.selectionEnd), 0), len);
            int to = Math.min(Math.max(Math.max(et.selectionStart, et.selectionEnd), from), len);
            int s = from;
            while (s > 0 && t.charAt(s - 1) != '\n') s--;
            int e = to;
            while (e < len && t.charAt(e) != '\n') e++;
            if (e <= s) return false;
            return ic.setSelection(et.startOffset + s, et.startOffset + e);
        }
        // The app gave no full text: work from the text right around the cursor.
        if (curSelStart < 0) return false;
        int selFrom = Math.min(curSelStart, curSelEnd >= 0 ? curSelEnd : curSelStart);
        int selTo = Math.max(curSelStart, curSelEnd >= 0 ? curSelEnd : curSelStart);
        CharSequence before = ic.getTextBeforeCursor(5000, 0);
        CharSequence after = ic.getTextAfterCursor(5000, 0);
        if (before == null) before = "";
        if (after == null) after = "";
        int b = before.length();
        while (b > 0 && before.charAt(b - 1) != '\n') b--;
        int a = 0;
        while (a < after.length() && after.charAt(a) != '\n') a++;
        int start = selFrom - (before.length() - b);
        int end = selTo + a;
        if (start < 0 || end <= start) return false;
        return ic.setSelection(start, end);
    }

    private long lastCopyTime = 0L;
    private static final long PASTE_WINDOW_MS = 60_000L;

    @Override
    public void onSwipeDownHideKeyboard() {
        try {
            requestHideSelf(0);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onSwipeDownHideKeyboard()", e);
        }
    }

    @Override
    public boolean onSwipeDownCopyPaste() {
        // Typing into the keyboard's own search or sticker field: this doesn't reach the app.
        if (gifSearchFocused) return false;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        long now = android.os.SystemClock.uptimeMillis();
        CharSequence sel = null;
        try {
            sel = ic.getSelectedText(0);
        } catch (Exception ignored) {}
        boolean hasSelection = sel != null && sel.length() > 0;

        if (hasSelection) {
            try {
                boolean copied = ic.performContextMenuAction(android.R.id.copy);
                if (!copied) {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("bkey", sel));
                        copied = true;
                    }
                }
                if (copied) {
                    lastCopyTime = now;
                    return true;
                }
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "onSwipeDownCopyPaste() copy", e);
            }
            return false;
        }

        // The words-training field takes no paste at all, by any route.
        if (noPasteField) return false;
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        // getPrimaryClip() can return null even right after hasPrimaryClip() said yes.
        ClipData primary = cm != null && cm.hasPrimaryClip() ? cm.getPrimaryClip() : null;
        if (primary == null || primary.getItemCount() == 0) {
            return false;
        }
        CharSequence text = primary.getItemAt(0).coerceToText(this);
        if (text == null || text.length() == 0) {
            return false;
        }
        try {
            finishBanglaComposing();
            if (ic.performContextMenuAction(android.R.id.paste)) {
                lastCopyTime = 0L;
                return true;
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onSwipeDownCopyPaste() paste", e);
        }
        try {
            finishBanglaComposing();
            ic.commitText(text, 1);
            lastCopyTime = 0L;
            return true;
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onSwipeDownCopyPaste() commit", e);
        }
        return false;
    }

    @Override
    public void onSwipeUpSuggestion(int zoneIndex) {
        // Typing into the keyboard's own search or sticker field: this doesn't reach the app,
        // but the copied-text card pastes into that field.
        if (gifSearchFocused) {
            InputConnection fic = getCurrentInputConnection();
            Object[] chip = fic != null ? waitingChip(fic, getTypingContext()[0]) : null;
            if (zoneIndex == 1 && chip != null && (Integer) chip[1] == 4) {
                pasteIntoSearchField(clipChipText);
                clearClipChip();
                refreshPredictions();
            }
            return;
        }
        composer().finish();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        // A Hindi word being typed in English letters: the slots are its own choices.
        if (hindiComposer != null && hindiComposer.isComposing()) {
            List<String> bar = hindiComposer.barSuggestions();
            String chosen = zoneIndex >= 0 && zoneIndex < bar.size() ? bar.get(zoneIndex) : "";
            if (chosen.isEmpty()) chosen = bar.get(1);
            String[] hctx = getTypingContext();
            hindiComposer.commit(chosen);
            ic.commitText(" ", 1);
            learnInBackground(chosen, hctx[1], hctx[2], false);
            keyboardPrefs.recordWord(keyboardView.getCurrentLangCode());
            lastSuggestionWord = chosen;
            refreshPredictions();
            return;
        }
        boolean undoBesideChip = undoChipShowing() && waitingChip(ic, getTypingContext()[0]) != null;
        if (undoChipShowing() && !(undoBesideChip && zoneIndex == 1)) {
            if (zoneIndex == (undoBesideChip ? undoSideSlot() : 1)) {
                UndoStep step = undoHistory.pollFirst();
                if (step != null) {
                    if (step.isAutoCorrect) {
                        CharSequence beforeSeq = ic.getTextBeforeCursor(step.replaceText.length() + 4, 0);
                        String beforeStr = beforeSeq == null ? "" : beforeSeq.toString();
                        if (!step.replaceText.isEmpty() && beforeStr.endsWith(step.replaceText)) {
                            ic.deleteSurroundingText(step.replaceText.length(), 0);
                            if (!step.restoreText.isEmpty()) {
                                String restoreWithSpace = step.replaceText.endsWith(" ")
                                        ? (step.restoreText + " ")
                                        : step.restoreText;
                                ic.commitText(restoreWithSpace, 1);
                            }
                            if (!step.restoreText.isEmpty()) {
                                rejectedAutoCorrectWord = step.restoreText;
                                if (!keyboardPrefs.isIncognitoMode()) {
                                    keyboardPrefs.bumpAutoCorrectUndo(step.restoreText);
                                }
                            }
                        } else if (!step.restoreText.isEmpty()) {
                            ic.commitText(step.restoreText, 1);
                        }
                    } else {
                        ic.commitText(step.restoreText, 1);
                    }
                    int nextCur = cursorNow(ic);
                    undoCursor = nextCur;
                    undoAnchor = nextCur;
                    undoPending = !undoHistory.isEmpty();
                    undoImmediate = undoPending;
                    undoRecordTime = SystemClock.uptimeMillis();
                } else {
                    undoPending = false;
                    undoImmediate = false;
                    undoCursor = -1;
                    undoAnchor = -1;
                }
                refreshPredictions();
            }
            return;
        }
        String[] ctx = getTypingContext();
        String currentPrefix = ctx[0];
        String lastCompletedWord = ctx[1];
        String lastCompletedWord2 = ctx[2];

        if (otpChipWins(ic) && currentPrefix.isEmpty() && fieldIsEmpty(ic)) {

            if (zoneIndex == 1) {
                typeCodeOneByOne(currentOtpCode());
                clearPendingOtp();
            }
            return;
        }

        // Number fields show no suggestions, so a tap on the empty bar or a swipe up must not
        // put a word in either (only the code chip above can fill them).
        if (numericFieldActive) return;

        if (!numericFieldActive && hasValidShotChip() && currentPrefix.isEmpty() && chipFieldOk(ic)) {
            if (zoneIndex == 1) {
                if (!editorAcceptsScreenshot()) {
                    useScreenshotClip();
                    return;
                }
                clearClipChip();
                useScreenshotClip();
                refreshPredictions();
            }
            return;
        }

        if (!noPasteField && !numericFieldActive && hasValidClipChip() && currentPrefix.isEmpty() && chipFieldOk(ic)) {

            if (zoneIndex == 1) {
                finishBanglaComposing();
                if (looksLikeCode(clipChipText)) typeCodeOneByOne(clipChipText);
                else {
                    ic.commitText(clipChipText, 1);
                    refreshPredictions();
                }
                clearClipChip();
            }
            return;
        }

        // Fields that ask for no suggestions (and password fields) still take the copy and
        // screenshot chips above, but never a suggested word.
        if (noSuggestionsField) return;

        if (lastGlidedWord != null && !lastGlidedCandidates.isEmpty() && zoneIndex >= 0 && zoneIndex < lastGlidedCandidates.size()) {
            CharSequence beforeGlide = textBefore(ic, lastGlidedWord.length() + 2);
            if (beforeGlide != null && beforeGlide.toString().endsWith(lastGlidedWord)) {
                String replacement = lastGlidedCandidates.get(zoneIndex);
                replaceAroundCursor(ic, lastGlidedWord.length(), 0, replacement + spaceAfter(replacement));
                lastSuggestionWord = replacement;
                clearGlidedWordState();
                refreshPredictions();
                return;
            }
        }

        // Same as the bar: "word." with no space yet is finished, so the pick goes after it.
        String finishedWord = FinishedWord.wordOf(currentPrefix);
        if (finishedWord != null) {
            lastCompletedWord2 = lastCompletedWord;
            lastCompletedWord = finishedWord;
            currentPrefix = "";
        }

        if (currentPrefix.isEmpty() && (lastCompletedWord == null || lastCompletedWord.isEmpty())) return;

        if (barWordsHidden && !keyWordFlickPick) return;
        // The word picked is the one on show (worked out in the background for this very
        // context); only if the screen is behind the text are the word lists asked again.
        // Each list in two forms: as stored (learnt as is) and as shown (inserted as is).
        boolean fromShown = shownMatches(currentPrefix, lastCompletedWord);
        List<String> raw = fromShown ? shownRaw
                : predictionEngine.getThreeSuggestions(currentPrefix, lastCompletedWord, lastCompletedWord2, keyboardView.isArabic());
        if (raw == null || raw.isEmpty()) return;
        List<String> shown = fromShown ? shownWords : casedSuggestions(raw, currentPrefix);
        int pick = (zoneIndex >= 0 && zoneIndex < raw.size()) ? zoneIndex : 0;
        String chosenRaw = raw.get(pick);
        String chosen = shown != null && pick < shown.size() ? shown.get(pick) : chosenRaw;
        // A next-best word flicked from its key (it fills a key two of the three slots shared).
        if (keyWordFlickPick && zoneIndex >= raw.size()) {
            int e = zoneIndex - raw.size();
            List<String> exRaw = fromShown ? shownRawExtras : keyWordExtras;
            if (e < 0 || exRaw == null || e >= exRaw.size()) return;
            List<String> exShown = fromShown ? shownExtras : casedSuggestions(exRaw, currentPrefix);
            chosenRaw = exRaw.get(e);
            chosen = exShown != null && e < exShown.size() ? exShown.get(e) : chosenRaw;
        }

        if (chosen == null || chosen.isEmpty()) return;
        // Learn the word as stored; insert it with the same case the bar showed.
        final String learnAs = chosenRaw;
        boolean learnableChoice = learnAs.indexOf(' ') < 0 && containsLetter(learnAs)
                && !learnAs.equals(keyboardPrefs.findShortcutExpansion(currentPrefix));

        if (!currentPrefix.isEmpty()) {
            // The pick replaces the whole word, also the letters after the cursor ("hel|lo"), and
            // reuses a space that already follows it instead of adding a second one.
            int tail = wordTailAfterCursor(ic);
            int afterLen = tail + (spaceAfterCursor(ic, tail) ? 1 : 0);
            chosen = keepEdgePunctuation(currentPrefix, chosen);   // "wat)": the bracket stays
            replaceAroundCursor(ic, currentPrefix.length(), afterLen, chosen + spaceAfter(chosen));
            if (learnableChoice) learnInBackground(learnAs, lastCompletedWord, lastCompletedWord2, keyboardView.isArabic());
            keyboardPrefs.incrementFlickWordCount();
            keyboardPrefs.recordWord(keyboardView.getCurrentLangCode());
            keyboardPrefs.addStat("stat_saved_keys", Math.max(0, chosen.length() - currentPrefix.length() + 1));
        } else {
            CharSequence beforeCs = textBefore(ic, 2);
            String before = beforeCs != null ? beforeCs.toString() : "";
            char last = before.isEmpty() ? ' ' : before.charAt(before.length() - 1);
            // "word." needs a space before the next word; "word (" does not.
            boolean opened = WordSplit.isOpening(last)
                    && (before.length() < 2 || Character.isWhitespace(before.charAt(0)) || WordSplit.isOpening(before.charAt(0)));
            String prefixSpace = Character.isWhitespace(last) || opened ? "" : " ";
            if (spaceAfterCursor(ic, 0)) ic.deleteSurroundingText(0, 1);
            ic.commitText(prefixSpace + chosen + spaceAfter(chosen), 1);
            if (learnableChoice) learnInBackground(learnAs, lastCompletedWord, lastCompletedWord2, keyboardView.isArabic());
            keyboardPrefs.incrementFlickWordCount();
            keyboardPrefs.recordWord(keyboardView.getCurrentLangCode());
            keyboardPrefs.addStat("stat_saved_keys", chosen.length() + 1);
        }
        lastSuggestionWord = chosen;
        refreshPredictions();
    }

    /** The space after a picked word, but none after an email address (it is usually followed
     *  by nothing, or by a send or the next field). */
    static String spaceAfter(String word) {
        return isEmailAddress(word) ? "" : " ";
    }

    static boolean isEmailAddress(String s) {
        return s != null && s.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    }

    /**
     * Replaces the text around the cursor (before chars before it, after chars after it) with
     * the given text, as keyboards do: the old word is marked and the new one typed over it, in
     * one step, so the field is never left empty in between (some apps, e.g. Gemini, reset an
     * empty field and the new word was lost). Falls back to delete-then-type when the app does
     * not take the mark.
     */
    private void replaceAroundCursor(InputConnection ic, int before, int after, String text) {
        try {
            android.view.inputmethod.ExtractedTextRequest req = new android.view.inputmethod.ExtractedTextRequest();
            req.hintMaxChars = 256;   // only the cursor position is needed, not a long document
            android.view.inputmethod.ExtractedText et = ic.getExtractedText(req, 0);
            if (et != null && et.selectionStart >= 0 && et.selectionStart == et.selectionEnd) {
                int cursor = et.startOffset + et.selectionStart;
                int start = cursor - before, end = cursor + after;
                if (start >= 0 && ic.setComposingRegion(start, end)) {
                    ic.commitText(text, 1);
                    return;
                }
            }
        } catch (RuntimeException ignored) {
            // fall through to the plain way
        }
        // The app takes no mark: delete and type as one batch edit, closed right away.
        boolean batch = ic.beginBatchEdit();
        try {
            ic.deleteSurroundingText(before, after);
            ic.commitText(text, 1);
        } finally {
            if (batch) ic.endBatchEdit();
        }
    }

    /** How many letters of the current word continue after the cursor ("hel|lo" gives 2). */
    private int wordTailAfterCursor(InputConnection ic) {
        CharSequence a = ic.getTextAfterCursor(48, 0);
        if (a == null) return 0;
        int n = 0;
        while (n < a.length()) {
            char c = a.charAt(n);
            int t = Character.getType(c);
            // ' and ’ join French and Catalan words, · the Catalan l·l (col·legi).
            if (Character.isLetterOrDigit(c) || c == '\'' || c == '\u2019' || c == '\u00B7'
                    || t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK) n++;
            else break;
        }
        return n;
    }

    /** True when the character at {@code offset} after the cursor is a space. */
    private boolean spaceAfterCursor(InputConnection ic, int offset) {
        CharSequence a = ic.getTextAfterCursor(offset + 1, 0);
        return a != null && a.length() > offset && a.charAt(offset) == ' ';
    }

    /**
     * Typing on after a word picked or corrected mid-text: its space is the one that was already there
     * ("water |today"), so the next word gets a space of its own ("water n| today") and never
     * joins the word after it.
     */
    private void keepSpaceBeforeNextWord(InputConnection ic, String word) {
        CharSequence before = textBefore(ic, word.length() + 1);
        if (before == null || !(word + " ").contentEquals(before)) return;
        if (wordTailAfterCursor(ic) == 0) return;
        ic.commitText(" ", 0);   // 0: the cursor stays before the space
    }

    private static boolean containsLetter(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) return true;
        }
        return false;
    }

    @Override
    public void onSuggestionLongPress(int slotIndex, String word) {
        if (word == null || word.isEmpty()) return;
        boolean isArabic = keyboardView.isArabic();
        if (predictionEngine.isDefaultPlaceholderWord(word, isArabic)) {
            keyboardPrefs.dismissDefaultWord(keyboardView.getActiveLanguageCode(), word);
            refreshPredictions();
        }
    }

    private void clearGlidedWordState() {
        lastGlidedWord = null;
        lastGlidedCommitText = null;
        lastGlidedCandidates = java.util.Collections.emptyList();
    }

    private boolean deleteLastGlidedWordIfImmediate(InputConnection ic) {
        if (lastGlidedCommitText == null || lastGlidedCommitText.isEmpty()) return false;
        CharSequence before = textBefore(ic, lastGlidedCommitText.length() + 2);
        if (before != null && before.toString().endsWith(lastGlidedCommitText)) {
            if (undoAllowed()) {
                int c = cursorNow(ic);
                if (c >= 0) recordUndo(lastGlidedCommitText, c);
            }
            ic.deleteSurroundingText(lastGlidedCommitText.length(), 0);
            clearGlidedWordState();
            return true;
        }
        clearGlidedWordState();
        return false;
    }

    private boolean shouldApplyUnicodeFont() {
        return keyboardPrefs != null
                && keyboardPrefs.getUnicodeFontStyle() != BkeyUnicodeFonts.STYLE_NORMAL
                && !passwordFieldActive
                && !numericFieldActive
                && activeEditorContext != EDITOR_CONTEXT_URL
                && activeEditorContext != EDITOR_CONTEXT_EMAIL
                && activeEditorContext != EDITOR_CONTEXT_CODE
                && !hindiTranslitActive()
                && !banglaPhoneticActive();
    }

    private void syncActiveFontBadge() {
        if (keyboardView == null || keyboardPrefs == null) return;
        int style = keyboardPrefs.getUnicodeFontStyle();
        keyboardView.setActiveFontBadge(shouldApplyUnicodeFont() ? BkeyUnicodeFonts.styleBadge(style) : "");
    }

    private LinearLayout buildFontPickerDrawer() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        setShellBackground(container);
        container.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(304)));
        container.setVisibility(View.GONE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(sugBarC());
        header.setPadding(dp(8), dp(6), dp(8), dp(6));

        ModernIconView backBtn = new ModernIconView(this, ModernIconView.ICON_BACK_ARROW, labelC(), pillCLight());
        backBtn.setPillBackground(true);
        backBtn.setStyle(0.72f, 2.0f);
        backBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });
        header.addView(backBtn, new LinearLayout.LayoutParams(dp(36), dp(34)));

        TextView title = new TextView(this);
        title.setText(uiText("خطوط يونيكود أنيقة", "Stylish Unicode Fonts", "Fuentes Unicode"));
        title.setTextColor(labelC());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.leftMargin = dp(8);
        header.addView(title, titleLp);
        container.addView(header);

        boolean neon = keyboardView != null && keyboardView.isNeoRgbLedTheme();
        int accentFill = neon ? neoDrawerAccentC(0xFF) : Color.parseColor("#2563EB");

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(12), dp(10), dp(12), dp(12));

        int curStyle = keyboardPrefs != null ? keyboardPrefs.getUnicodeFontStyle() : BkeyUnicodeFonts.STYLE_NORMAL;
        for (int i = 0; i < BkeyUnicodeFonts.STYLE_COUNT; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            for (int c = 0; c < 2 && (i + c) < BkeyUnicodeFonts.STYLE_COUNT; c++) {
                final int styleId = i + c;
                boolean active = (styleId == curStyle);
                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setPadding(dp(12), dp(10), dp(12), dp(10));
                int bgFill = active ? ((accentFill & 0x00FFFFFF) | 0x33000000) : keyBgC();
                GradientDrawable bg = roundedBg(bgFill, 14);
                if (neon) {
                    bg.setColor(active ? bgFill : BlackBerryKeyboardView.NEO_RGB_KEY_BG);
                    bg.setStroke(dp(active ? 2 : 1), active ? accentFill : neoDrawerAccentC(0x77));
                } else {
                    bg.setStroke(dp(active ? 2 : 1), active ? accentFill : keyDividerC());
                }
                tile.setBackground(bg);

                TextView nameTv = new TextView(this);
                nameTv.setText(BkeyUnicodeFonts.styleLabel(styleId));
                nameTv.setTextColor(labelC());
                nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                nameTv.setTypeface(Typeface.DEFAULT_BOLD);
                nameTv.setSingleLine(true);
                tile.addView(nameTv);

                TextView sampleTv = new TextView(this);
                sampleTv.setText(BkeyUnicodeFonts.transform("Hello World 123", styleId));
                sampleTv.setTextColor(subC());
                sampleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                sampleTv.setSingleLine(true);
                tile.addView(sampleTv);

                tile.setOnClickListener(v -> {
                    soundController.playKeyClick();
                    if (keyboardPrefs != null) {
                        keyboardPrefs.setUnicodeFontStyle(styleId);
                    }
                    syncActiveFontBadge();
                    showKeyboardMain();
                });

                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c == 0) tlp.rightMargin = dp(8);
                row.addView(tile, tlp);
            }
            if ((i + 1) >= BkeyUnicodeFonts.STYLE_COUNT) {
                View spacer = new View(this);
                row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            }
            grid.addView(row, rlp);
        }
        scroll.addView(grid);
        container.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return container;
    }

    private void openFontPickerDrawer() {
        try {
            dismissClipMenu();
            if (gifSearchFocused) closeGifSearchKeyboard(false);
            if (gifPanelShown) hideGifPanel();
            if (kaomojiPanelShown) hideKaomojiPanel();
            if (translateBarActive) closeTranslateBar(true);

            if (rootContainer != null) {
                if (fontPickerDrawerView != null) rootContainer.removeView(fontPickerDrawerView);
                fontPickerDrawerView = buildFontPickerDrawer();
                rootContainer.addView(fontPickerDrawerView);
            }
            matchDrawerHeightToKeyboard(fontPickerDrawerView);
            keyboardView.setVisibility(View.GONE);
            clipboardDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) {
                fontPickerDrawerView.setVisibility(View.VISIBLE);
                fadeIn(fontPickerDrawerView, 10, 220);
            }
            syncKeyboardOverlaysAndMargins();
            updateInlineStripVisibility();
            updateOneHandedSwitchButton();
            forceWindowRepaintAfterResize();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openFontPickerDrawer()", e);
            showKeyboardMain();
        }
    }

    private int detectEditorContext(EditorInfo info, boolean emailField, boolean passwordField, boolean numericOnly) {
        if (info == null || passwordField || numericOnly) return EDITOR_CONTEXT_NONE;
        if (emailField) return EDITOR_CONTEXT_EMAIL;
        int type = info.inputType;
        int cls = type & android.text.InputType.TYPE_MASK_CLASS;
        int var = type & android.text.InputType.TYPE_MASK_VARIATION;
        String pkg = info.packageName != null ? info.packageName.toLowerCase(Locale.ROOT) : "";
        int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;

        if (type == android.text.InputType.TYPE_NULL
                || pkg.contains("termux")
                || pkg.contains("github")
                || pkg.contains("acode")
                || pkg.contains("droidedit")
                || pkg.contains("vscode")
                || pkg.contains("terminal")
                || pkg.contains("connectbot")
                || pkg.contains("juicessh")) {
            return EDITOR_CONTEXT_CODE;
        }
        if (cls == android.text.InputType.TYPE_CLASS_TEXT) {
            if (var == android.text.InputType.TYPE_TEXT_VARIATION_URI) {
                return EDITOR_CONTEXT_URL;
            }
            if (var == android.text.InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT
                    && (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_SEARCH)) {
                return EDITOR_CONTEXT_URL;
            }
            boolean browserPkg = pkg.contains("chrome") || pkg.contains("firefox") || pkg.contains("brave")
                    || pkg.contains("opera") || pkg.contains("edge") || pkg.contains("duckduckgo")
                    || pkg.contains("samsung") && pkg.contains("sbrowser");
            if (browserPkg && (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_SEARCH)) {
                return EDITOR_CONTEXT_URL;
            }
        }
        return EDITOR_CONTEXT_NONE;
    }

    private List<String> buildAppAwareSmartChips(InputConnection ic, String currentPrefix) {
        if (keyboardPrefs == null || !keyboardPrefs.isAppAwareSmartKeysEnabled()
                || passwordFieldActive || numericFieldActive) {
            return java.util.Collections.emptyList();
        }
        if (activeEditorContext == EDITOR_CONTEXT_URL) {
            if (currentPrefix.isEmpty() || noSuggestionsField) {
                return Arrays.asList(".com", ".in", ".org", "/", "https://");
            }
            return java.util.Collections.emptyList();
        }
        if (activeEditorContext == EDITOR_CONTEXT_EMAIL) {
            CharSequence before = ic != null ? textBefore(ic, 2) : null;
            boolean endsAt = (before != null && before.length() > 0 && before.charAt(before.length() - 1) == '@');
            if (currentPrefix.isEmpty() || endsAt || currentPrefix.endsWith("@")) {
                return Arrays.asList("@gmail.com", "@outlook.com", "@yahoo.com", ".com");
            }
            return java.util.Collections.emptyList();
        }
        if (activeEditorContext == EDITOR_CONTEXT_CODE && currentPrefix.isEmpty()) {
            return Arrays.asList("{}", "()", "[]", "=>", "!=", "_", ";");
        }
        return java.util.Collections.emptyList();
    }

    @Override
    public void onFontBadgeResetClicked() {
        if (keyboardPrefs != null) {
            keyboardPrefs.setUnicodeFontStyle(BkeyUnicodeFonts.STYLE_NORMAL);
        }
        syncActiveFontBadge();
        showKbToast(uiText("تمت استعادة الخط العادي", "Normal font restored", "Fuente normal restaurada"));
    }

    @Override
    public void onContextChipClicked(String chipText) {
        if (chipText == null || chipText.isEmpty()) return;
        InputConnection ic = getCurrentInputConnection();
        if (chipText.startsWith("📋 ") && hasValidClipChip()) {
            if (ic != null) {
                finishBanglaComposing();
                if (looksLikeCode(clipChipText)) typeCodeOneByOne(clipChipText);
                else {
                    ic.commitText(clipChipText, 1);
                    refreshPredictions();
                }
                clearClipChip();
            }
            return;
        }
        if (ic == null) return;
        String commit = chipText;
        if (activeEditorContext == EDITOR_CONTEXT_EMAIL && commit.startsWith("@")) {
            CharSequence before = textBefore(ic, 2);
            if (before != null && before.length() > 0 && before.charAt(before.length() - 1) == '@') {
                commit = commit.substring(1);
            }
        }
        ic.commitText(commit, 1);
        refreshPredictions();
    }

    @Override
    public void onGlideStrokeFinished(final List<BkeyGlideDecoder.TouchPoint> path,
                                      final Map<Character, BkeyGlideDecoder.KeyPoint> keyLayout) {
        if (path == null || path.size() < 3 || keyLayout == null || keyLayout.size() < 4) return;
        if (passwordFieldActive || numericFieldActive || noSuggestionsField) return;
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        final String[] typingCtx = getTypingContext();
        final boolean shiftActive = keyboardView != null && keyboardView.isShift();
        final boolean capsActive = keyboardView != null && keyboardView.isCapsLock();
        final boolean isTurkish = keyboardView != null && KeyboardPreferences.LANG_TR.equals(keyboardView.getCurrentLangCode());
        final String activeLang = keyboardView != null ? keyboardView.getCurrentLangCode() : KeyboardPreferences.LANG_EN;
        final int unicodeStyle = shouldApplyUnicodeFont() ? keyboardPrefs.getUnicodeFontStyle() : BkeyUnicodeFonts.STYLE_NORMAL;

        try {
            predictionExecutor.execute(() -> {
                Map<String, Integer> dict = predictionEngine.snapshotLatinWordWeights();
                List<String> decoded = BkeyGlideDecoder.decode(path, keyLayout, dict, 3);
                if (decoded == null || decoded.isEmpty()) return;
                uiHandler.post(() -> {
                    InputConnection liveIc = getCurrentInputConnection();
                    if (liveIc == null || keyboardView == null) return;
                    clearUndo();
                    String baseTop = decoded.get(0);
                    List<String> displayCandidates = new ArrayList<>(decoded.size());
                    Locale loc = isTurkish ? new Locale("tr", "TR") : Locale.ROOT;
                    for (String w : decoded) {
                        String cw = w;
                        if (capsActive) {
                            cw = w.toUpperCase(loc);
                        } else if (shiftActive && !w.isEmpty()) {
                            cw = w.substring(0, 1).toUpperCase(loc) + w.substring(1);
                        }
                        if (unicodeStyle != BkeyUnicodeFonts.STYLE_NORMAL) {
                            cw = BkeyUnicodeFonts.transform(cw, unicodeStyle);
                        }
                        displayCandidates.add(cw);
                    }
                    String commitWord = displayCandidates.get(0);

                    CharSequence before = textBefore(liveIc, 2);
                    boolean needsLeadingSpace = false;
                    if (before != null && before.length() > 0) {
                        char prev = before.charAt(before.length() - 1);
                        needsLeadingSpace = !Character.isWhitespace(prev)
                                && prev != '(' && prev != '[' && prev != '{'
                                && prev != '"' && prev != '\'' && prev != '/' && prev != '@';
                    }
                    String commitFull = (needsLeadingSpace ? " " : "") + commitWord;
                    liveIc.commitText(commitFull, 1);

                    if (shiftActive && !capsActive) {
                        keyboardView.resetShiftState();
                    }
                    learnInBackground(baseTop, typingCtx[1], typingCtx[2], false);
                    keyboardPrefs.recordWord(activeLang);
                    keyboardPrefs.addStat("stat_saved_keys", Math.max(1, baseTop.length()));

                    lastGlidedWord = commitWord;
                    lastGlidedCommitText = commitFull;
                    lastGlidedCandidates = displayCandidates;
                    lastSuggestionWord = commitWord;
                    refreshPredictions();
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            AppLogger.log("BlackBerryImeService", "onGlideStrokeFinished()", e);
        }
    }

    @Override
    public void onEnterKey() {
        // Enter ends voice typing: the words heard so far stay in the field, then Enter
        // does what it normally does there (send, search, new line...).
        stopVoice();
        finishRomanComposing();
        if (gifSearchFocused) {
            closeGifSearchKeyboard(true);
            return;
        }
        if (translateBarActive) {
            closeTranslateBar(true);
            return;
        }
        if (clipAddActive) {
            closeClipAddBar(true);
            return;
        }
        clearUndo();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        String[] ctx = getTypingContext();
        if (!ctx[0].isEmpty() && !typedBeforeLanguageSwitch(ctx[0])) {
            // The last word gets the same auto-correction as with space, so a typo isn't sent
            // or saved as a learned word.
            String corrected = autoCorrectBeforeEnter(ic, ctx[0], ctx[1]);
            learnInBackground(corrected != null ? corrected : ctx[0], ctx[1], ctx[2], keyboardView.isArabic());
            if (ctx[0].indexOf('@') > 0) lastLearnedEmail = ctx[0];
        }
        langSwitchWord = null;

        EditorInfo info = getCurrentInputEditorInfo();
        int actionId = info != null ? (info.imeOptions & EditorInfo.IME_MASK_ACTION) : EditorInfo.IME_ACTION_NONE;
        boolean noEnterAction = info != null && (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;

        if (!noEnterAction && info != null && info.actionLabel != null && info.actionId != 0) {
            // The app gave Enter its own label ("Log in", "Post"...): run the app's own action.
            ic.performEditorAction(info.actionId);
        } else if (!noEnterAction && actionId != EditorInfo.IME_ACTION_NONE && actionId != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(actionId);
        } else if (isMultiLineTextField(info)) {
            // A new line is typed as text. A real Enter key press here is taken by messaging
            // apps as a hardware keyboard's Enter, which sends the message.
            ic.commitText("\n", 1);
        } else {
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        }
        refreshPredictions();
    }

    /** A text field that takes several lines (chats, notes, mail bodies). Terminals (no input
     *  type) and single-line fields keep the real Enter key press. */
    private static boolean isMultiLineTextField(EditorInfo info) {
        if (info == null) return false;
        int type = info.inputType;
        if ((type & android.text.InputType.TYPE_MASK_CLASS) != android.text.InputType.TYPE_CLASS_TEXT) return false;
        return (type & (android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE)) != 0;
    }

    /** Auto-corrects the word before the cursor as space would, without adding a space.
     *  Returns the correction, or null when the word stays as typed. */
    private String autoCorrectBeforeEnter(InputConnection ic, String word, String prevWord) {
        try {
            if (keyboardView == null || !keyboardPrefs.isAutoCorrectEnabled() || noSuggestionsField || autoCorrectBlocked || numericFieldActive
                    || word.indexOf('@') >= 0
                    || word.equalsIgnoreCase(rejectedAutoCorrectWord)
                    || keyboardPrefs.isAutoCorrectException(word)) return null;
            String correction = predictionEngine.findAutoCorrection(word, keyboardView.isArabic(), keyboardPrefs.isAutoCorrectStrong(), tapsFor(word), prevWord);
            if (correction == null) return null;
            correction = keepEdgePunctuation(word, correction);
            replaceAroundCursor(ic, word.length(), 0, correction);
            invalidateTextCache();
            keyboardPrefs.addStat("stat_autocorrects", 1);
            if (!keyboardPrefs.isIncognitoMode() && !passwordFieldActive) keyboardPrefs.addTypo(word, 1);
            return correction;
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "autoCorrectBeforeEnter()", e);
            return null;
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    /** The keyboard's background on a panel that covers it: the gradient, or the plain color. */
    private void setShellBackground(View v) {
        if (keyboardView != null && keyboardView.isGradientTheme()) {
            v.setBackground(BlackBerryKeyboardView.newGradientShellDrawable());
        } else if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            v.setBackgroundColor(BlackBerryKeyboardView.NEO_RGB_SHELL);
        } else {
            v.setBackgroundColor(shellC());
        }
    }

    private int shellC()      { return keyboardView != null ? keyboardView.getShellColor() : Color.parseColor("#111111"); }
    private int sugBarC()     { return keyboardView != null ? keyboardView.getSuggestionBarColor() : Color.parseColor("#171717"); }
    /** The emoji window's top and bottom bars take the window's own colour, as on Gboard. The
     *  gradient theme keeps its bar colour (its window is a gradient, not one colour). */
    private int emojiBarC() {
        return keyboardView != null && keyboardView.isGradientTheme() ? sugBarC() : shellC();
    }

    /** Buttons and fields on the clipboard and search bars. */
    private int headerButtonC() {
        return buttonOn(sugBarC());
    }

    /** Buttons on the emoji window's bars (back, search, sections). */
    private int panelButtonC() {
        return buttonOn(emojiBarC());
    }

    /** A button on a bar: the bar's colour with a little of the label colour mixed in, so it shows
     *  on any theme, the dynamic one included. */
    private int buttonOn(int bar) {
        boolean light = keyboardView != null && keyboardView.isLightTheme();
        return androidx.core.graphics.ColorUtils.blendARGB(bar, labelC(), light ? 0.06f : 0.2f);
    }
    private int keyBgC()      { return keyboardView != null ? keyboardView.getKeyBgColor() : Color.parseColor("#313131"); }
    private int labelC()     { return keyboardView != null ? keyboardView.getKeyLabelColor() : Color.WHITE; }
    private int subC()       { return (labelC() & 0x00FFFFFF) | 0xA0000000; }
    private int pillC()      { return (labelC() & 0x00FFFFFF) | 0x33000000; }
    private int pillCLight() { return (labelC() & 0x00FFFFFF) | 0x18000000; }

    private int floatingPillC() {
        // Fixed per theme instead of a user-picked color: the old default (black) was
        // nearly invisible against the Matte Black/Midnight Slate themes' own dark
        // background once the extra dark base layer below was added on top of it too.
        int theme = keyboardPrefs != null ? keyboardPrefs.getThemeMode() : KeyboardPreferences.THEME_GBOARD_WHITE;
        if (theme == KeyboardPreferences.THEME_GBOARD_WHITE) {
            // White theme: match the exact pill style used by the back-arrow buttons in
            // the clipboard/emoji drawers (pillC()) instead of the old black-tinted look.
            return (labelC() & 0x00FFFFFF) | 0x43000000; // pillC() alpha 0x33 + 6%
        }
        int alpha = Math.round(255 * 34 / 100f); // was 32%: 2% less transparent
        return (0x9CA3AF) | (alpha << 24);
    }

    private int neoDrawerAccentC(int alpha) {
        int palette = keyboardPrefs != null ? keyboardPrefs.getRgbLedPalette() : KeyboardPreferences.RGB_PALETTE_RAINBOW;
        int singleColor = keyboardPrefs != null ? keyboardPrefs.getRgbSingleColor() : KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR;
        int rgb = BlackBerryKeyboardView.primaryNeoAccentColor(palette, singleColor) & 0x00FFFFFF;
        return (Math.max(0, Math.min(255, alpha)) << 24) | rgb;
    }

    private GradientDrawable activeDrawerTabBg() {
        GradientDrawable gd = roundedBg(pressedC(), 8);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            gd.setStroke(dp(1), neoDrawerAccentC(0xCC));
        }
        return gd;
    }

    private android.graphics.drawable.Drawable buildFloatingCapsuleDrawable() {
        // A single solid pill now -- the previous version layered this color over an
        // always-present, mostly-opaque black base, which is what made the capsule read
        // as plain black (and vanish into a dark keyboard background) regardless of the
        // color chosen above it.
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            pill.setColor(BlackBerryKeyboardView.NEO_RGB_KEY_BG);
            pill.setStroke(dp(1), neoDrawerAccentC(0xB8));
        } else {
            pill.setColor(floatingPillC());
        }
        pill.setCornerRadius(dp(40));
        return new android.graphics.drawable.InsetDrawable(pill, dp(3), dp(6), dp(3), dp(6));
    }
    private int pressedC()    { return keyboardView != null ? keyboardView.getKeyPressedColor() : Color.parseColor("#323846"); }
    private int keyDividerC() { return keyboardView != null ? keyboardView.getKeyDividerColor() : Color.parseColor("#363636"); }
    private int keyOutlineC() { return keyboardView != null ? keyboardView.getKeyOutlineColor() : Color.parseColor("#525B6C"); }

    private GradientDrawable roundedBg(int color, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private GradientDrawable roundedBg(String hexColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(hexColor));
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private void refreshBottomBarGeometry() {
        if (keyboardView == null) return;
        int width = keyboardView.getWidth();
        if (width <= 0) width = getResources().getDisplayMetrics().widthPixels;
        if (width <= 0) return;

        int edgeGap = Math.round(keyboardView.getBottomRowEdgeInsetPx(width));
        int symW = Math.round(keyboardView.getSymbolsKeyWidthPx(width));
        float gapX = keyboardView.getTabletKeyGapXPx(width);
        boolean tablet = gapX > 0f;


        int contentSidePad = dp(4) + edgeGap;
        if (clipsListContainer != null) {
            clipsListContainer.setPadding(contentSidePad, clipsListContainer.getPaddingTop(),
                    contentSidePad, clipsListContainer.getPaddingBottom());
        }
        if (emojiSectionsHost != null) {
            emojiSectionsHost.setPadding(contentSidePad, emojiSectionsHost.getPaddingTop(),
                    contentSidePad, emojiSectionsHost.getPaddingBottom());
        }
        if (gifGrid != null) {
            gifGrid.setPadding(contentSidePad, gifGrid.getPaddingTop(),
                    contentSidePad, gifGrid.getPaddingBottom());
        }

        if (emojiHeaderRow != null) {
            emojiHeaderRow.setPadding(tablet ? edgeGap : dp(8), dp(5), tablet ? edgeGap : dp(8), dp(5));
        }
        // On a large screen the GIF, sticker, text-face and text-editing pages keep the same
        // distance from the edges as the emoji page; on a phone they keep their own.
        int pageSide = tablet ? contentSidePad : dp(6);
        for (View grid : new View[]{kaomojiGrid, stickerGrid, klipyStickerList}) {
            if (grid != null) grid.setPadding(pageSide, grid.getPaddingTop(), pageSide, grid.getPaddingBottom());
        }
        if (textEditPanel != null) {
            // Its buttons keep a 3dp margin of their own, so their edges line up with the clips.
            int side = tablet ? contentSidePad - dp(3) : dp(5);
            textEditPanel.setPadding(side, dp(5), side, dp(8));
        }
        if (kaomojiHeader != null) kaomojiHeader.setPadding(tablet ? edgeGap : dp(8), dp(5), tablet ? edgeGap : dp(8), dp(5));
        if (stickerHeader != null) stickerHeader.setPadding(tablet ? edgeGap : dp(8), dp(5), tablet ? edgeGap : dp(8), dp(5));
        if (gifTopBarView != null) gifTopBarView.setPadding(tablet ? edgeGap : dp(8), dp(5), tablet ? edgeGap : dp(12), dp(5));
        if (clipHeaderRow != null) {
            clipHeaderRow.setPadding(tablet ? edgeGap : dp(8), dp(6),
                    tablet ? edgeGap + dp(6) : dp(12), dp(6));
        }

        if (emojiBackBtn != null) {
            ViewGroup.LayoutParams lp = emojiBackBtn.getLayoutParams();
            if (lp != null) {
                int target = tablet ? symW : dp(62);
                if (lp.width != target) {
                    lp.width = target;
                    emojiBackBtn.setLayoutParams(lp);
                }
            }
        }

        int availW = width - contentSidePad * 2;
        int cols = Math.max(8, Math.min(16, availW / dp(46)));
        emojiGridCols = cols;
        emojiGridCellW = Math.max(dp(30), availW / cols);
    }

    private LinearLayout buildClipboardAndResizeDrawer() {
        LinearLayout container = new LinearLayout(this);
        // Its buttons work by touch only: an arrow key the app passes back must not move focus
        // here and paint the focus highlight on a button.
        container.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        container.setOrientation(LinearLayout.VERTICAL);
        setShellBackground(container);
        container.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(304)));
        container.setVisibility(View.GONE);

        // Header container holding Normal header and Multi-Select header
        FrameLayout headerHost = new FrameLayout(this);
        headerHost.setBackgroundColor(sugBarC());

        // Normal Header: ← | Clipboard (or Text editing) | Toggle ON/OFF | + Add | ✎ Edit
        LinearLayout normalHeader = new LinearLayout(this);
        normalHeader.setOrientation(LinearLayout.HORIZONTAL);
        normalHeader.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        normalHeader.setGravity(Gravity.CENTER_VERTICAL);
        normalHeader.setPadding(dp(8), dp(6), dp(10), dp(6));
        clipHeaderRow = normalHeader;
        clipNormalHeader = normalHeader;

        ModernIconView backBtn = new ModernIconView(this, ModernIconView.ICON_BACK_ARROW, labelC(), Color.TRANSPARENT);
        backBtn.setStyle(0.8f, 2.2f);
        backBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });
        normalHeader.addView(backBtn, new LinearLayout.LayoutParams(dp(38), dp(36)));

        clipCountTv = new TextView(this);
        clipCountTv.setText(uiText("الحافظة", "Clipboard", "Portapapeles"));
        clipCountTv.setTextColor(labelC());
        clipCountTv.setTypeface(Typeface.DEFAULT_BOLD);
        clipCountTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        clipCountTv.setSingleLine(true);
        clipCountTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lpTitle = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpTitle.leftMargin = dp(4);
        normalHeader.addView(clipCountTv, lpTitle);

        // Clipboard ON/OFF toggle switch
        ModernToggleSwitch enableSwitch = new ModernToggleSwitch(this);
        int accentFill = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                ? neoDrawerAccentC(0xFF)
                : Color.parseColor("#2563EB");
        enableSwitch.setColors(accentFill, pillC(), accentFill, subC());
        enableSwitch.setChecked(keyboardPrefs == null || keyboardPrefs.isClipboardHistoryEnabled());
        enableSwitch.setOnToggleListener(checked -> {
            soundController.playKeyClick();
            keyboardPrefs.setClipboardHistoryEnabled(checked);
            refreshClipboardDrawerList();
        });
        clipEnableSwitch = enableSwitch;
        LinearLayout.LayoutParams lpSw = new LinearLayout.LayoutParams(dp(46), dp(26));
        lpSw.rightMargin = dp(8);
        normalHeader.addView(enableSwitch, lpSw);

        // Add custom clip (+) button
        TextView addBtn = new TextView(this);
        addBtn.setText("+");
        addBtn.setTextColor(labelC());
        addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        addBtn.setTypeface(Typeface.DEFAULT_BOLD);
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setBackground(roundedBg(pillCLight(), 18));
        addBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            openClipAddBar();
        });
        LinearLayout.LayoutParams lpAdd = new LinearLayout.LayoutParams(dp(34), dp(34));
        lpAdd.rightMargin = dp(6);
        normalHeader.addView(addBtn, lpAdd);

        // Edit / Multi-select (✎) button
        TextView editMultiBtn = new TextView(this);
        editMultiBtn.setText("✎");
        editMultiBtn.setTextColor(labelC());
        editMultiBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        editMultiBtn.setGravity(Gravity.CENTER);
        editMultiBtn.setBackground(roundedBg(pillCLight(), 18));
        editMultiBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            enterClipMultiSelectMode();
        });
        clipEditHeaderBtn = editMultiBtn;
        LinearLayout.LayoutParams lpEdit = new LinearLayout.LayoutParams(dp(34), dp(34));
        lpEdit.rightMargin = dp(6);
        normalHeader.addView(editMultiBtn, lpEdit);

        // Overflow (⋮) quick-clear menu: Clear unpinned / Clear all (both with Undo)
        TextView clipMoreBtn = new TextView(this);
        clipMoreBtn.setText("⋮");
        clipMoreBtn.setTextColor(labelC());
        clipMoreBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        clipMoreBtn.setTypeface(Typeface.DEFAULT_BOLD);
        clipMoreBtn.setGravity(Gravity.CENTER);
        clipMoreBtn.setBackground(roundedBg(pillCLight(), 18));
        clipMoreBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            View clearUnpinnedItem = buildMenuItemView(ModernIconView.ICON_TRASH,
                    uiText("مسح غير المثبتة", "Clear unpinned", "Borrar no fijados"), () -> {
                        List<ClipboardRepository.ClipEntry> removed = clipboardRepo.clearUnpinned();
                        refreshClipboardDrawerList();
                        if (!removed.isEmpty()) {
                            showClipUndoSnackbar(removed);
                        } else {
                            showKbToast(uiText("لا توجد عناصر غير مثبتة", "No unpinned items", "No hay elementos sin fijar"));
                        }
                    });
            View clearAllItem = buildMenuItemView(ModernIconView.ICON_TRASH,
                    uiText("مسح الكل", "Clear all", "Borrar todo"), () -> {
                        List<ClipboardRepository.ClipEntry> removed = clipboardRepo.clearAll();
                        refreshClipboardDrawerList();
                        if (!removed.isEmpty()) {
                            showClipUndoSnackbar(removed);
                        } else {
                            showKbToast(uiText("الحافظة فارغة", "Clipboard is empty", "El portapapeles está vacío"));
                        }
                    });
            showThemedMenu(v, clearUnpinnedItem, clearAllItem);
        });
        clipOverflowHeaderBtn = clipMoreBtn;
        normalHeader.addView(clipMoreBtn, new LinearLayout.LayoutParams(dp(34), dp(34)));

        // Keep unused legacy header button refs nulled cleanly
        clipSettingsHeaderBtn = null;
        clipMicHeaderBtn = null;
        clipResizeHeaderBtn = null;

        headerHost.addView(normalHeader, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Multi-Select Header: ✕ | X selected | 📌 Pin/Unpin | 🗑 Delete | + Add
        LinearLayout multiHeader = new LinearLayout(this);
        multiHeader.setOrientation(LinearLayout.HORIZONTAL);
        multiHeader.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        multiHeader.setGravity(Gravity.CENTER_VERTICAL);
        multiHeader.setPadding(dp(8), dp(6), dp(10), dp(6));
        multiHeader.setVisibility(View.GONE);
        clipMultiHeader = multiHeader;

        ModernIconView exitMultiBtn = new ModernIconView(this, ModernIconView.ICON_CLOSE, labelC(), Color.TRANSPARENT);
        exitMultiBtn.setStyle(0.76f, 2.0f);
        exitMultiBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            exitClipMultiSelectMode();
        });
        multiHeader.addView(exitMultiBtn, new LinearLayout.LayoutParams(dp(38), dp(36)));

        clipMultiCountTv = new TextView(this);
        clipMultiCountTv.setTextColor(labelC());
        clipMultiCountTv.setTypeface(Typeface.DEFAULT_BOLD);
        clipMultiCountTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        LinearLayout.LayoutParams lpMultiCount = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpMultiCount.leftMargin = dp(4);
        multiHeader.addView(clipMultiCountTv, lpMultiCount);

        ModernIconView bulkPinBtn = new ModernIconView(this, ModernIconView.ICON_PUSHPIN, labelC(), pillCLight());
        bulkPinBtn.setPillBackground(true);
        bulkPinBtn.setStyle(0.72f, 1.8f);
        bulkPinBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            if (clipSelectedTexts.isEmpty()) return;
            // Pin if any selected item is unpinned; otherwise unpin all selected.
            boolean anyUnpinned = false;
            List<ClipboardRepository.ClipEntry> all = clipboardRepo.getClips();
            for (ClipboardRepository.ClipEntry c : all) {
                if (clipSelectedTexts.contains(c.text) && !c.pinned) {
                    anyUnpinned = true;
                    break;
                }
            }
            clipboardRepo.setPinnedBatch(clipSelectedTexts, anyUnpinned);
            exitClipMultiSelectMode();
            refreshClipboardDrawerList();
        });
        LinearLayout.LayoutParams lpBPin = new LinearLayout.LayoutParams(dp(36), dp(34));
        lpBPin.rightMargin = dp(6);
        multiHeader.addView(bulkPinBtn, lpBPin);

        ModernIconView bulkDelBtn = new ModernIconView(this, ModernIconView.ICON_TRASH, labelC(), pillCLight());
        bulkDelBtn.setPillBackground(true);
        bulkDelBtn.setStyle(0.72f, 1.8f);
        bulkDelBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            if (clipSelectedTexts.isEmpty()) return;
            List<ClipboardRepository.ClipEntry> removed = clipboardRepo.removeClips(clipSelectedTexts);
            exitClipMultiSelectMode();
            refreshClipboardDrawerList();
            if (!removed.isEmpty()) showClipUndoSnackbar(removed);
        });
        LinearLayout.LayoutParams lpBDel = new LinearLayout.LayoutParams(dp(36), dp(34));
        lpBDel.rightMargin = dp(6);
        multiHeader.addView(bulkDelBtn, lpBDel);

        TextView multiAddBtn = new TextView(this);
        multiAddBtn.setText("+");
        multiAddBtn.setTextColor(labelC());
        multiAddBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        multiAddBtn.setTypeface(Typeface.DEFAULT_BOLD);
        multiAddBtn.setGravity(Gravity.CENTER);
        multiAddBtn.setBackground(roundedBg(pillCLight(), 18));
        multiAddBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            exitClipMultiSelectMode();
            openClipAddBar();
        });
        multiHeader.addView(multiAddBtn, new LinearLayout.LayoutParams(dp(34), dp(34)));

        headerHost.addView(multiHeader, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        container.addView(headerHost);

        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            View rgbBar = new View(this);
            rgbBar.setBackground(BlackBerryKeyboardView.newNeoRgbAccentStripDrawable(
                    keyboardPrefs != null ? keyboardPrefs.getRgbLedPalette() : KeyboardPreferences.RGB_PALETTE_RAINBOW,
                    keyboardPrefs != null ? keyboardPrefs.getRgbSingleColor() : KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR));
            container.addView(rgbBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        }

        FrameLayout clipContentFrame = new FrameLayout(this);
        clipContentFrame.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scroll.setVerticalScrollBarEnabled(false);
        clipScroll = scroll;

        clipsListContainer = new LinearLayout(this);
        clipsListContainer.setOrientation(LinearLayout.VERTICAL);
        clipsListContainer.setPadding(dp(10), dp(10), dp(10), dp(64));

        scroll.addView(clipsListContainer);
        clipContentFrame.addView(scroll);


        // Bottom 4-second Undo snackbar inside clipboard drawer
        LinearLayout undoBar = new LinearLayout(this);
        undoBar.setOrientation(LinearLayout.HORIZONTAL);
        undoBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        undoBar.setGravity(Gravity.CENTER_VERTICAL);
        undoBar.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable undoBg = roundedBg(Color.parseColor("#1E293B"), 14);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            undoBg.setStroke(dp(1), neoDrawerAccentC(0xCC));
        }
        undoBar.setBackground(undoBg);
        undoBar.setElevation(dp(4));
        undoBar.setVisibility(View.GONE);

        TextView undoMsg = new TextView(this);
        undoMsg.setTextColor(Color.WHITE);
        undoMsg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        clipUndoText = undoMsg;
        undoBar.addView(undoMsg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView undoAction = new TextView(this);
        undoAction.setText(uiText("تراجع", "Undo", "Deshacer"));
        undoAction.setTextColor((keyboardView != null && keyboardView.isNeoRgbLedTheme())
                ? neoDrawerAccentC(0xFF)
                : Color.parseColor("#60A5FA"));
        undoAction.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        undoAction.setTypeface(Typeface.DEFAULT_BOLD);
        undoAction.setPadding(dp(10), dp(2), dp(4), dp(2));
        undoAction.setOnClickListener(v -> {
            soundController.playKeyClick();
            uiHandler.removeCallbacks(clipUndoHideRunnable);
            if (clipLastDeleted != null && !clipLastDeleted.isEmpty()) {
                clipboardRepo.restoreClips(clipLastDeleted);
                clipLastDeleted = null;
            }
            undoBar.setVisibility(View.GONE);
            refreshClipboardDrawerList();
        });
        undoBar.addView(undoAction);
        clipUndoBar = undoBar;

        FrameLayout.LayoutParams undoLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        undoLp.gravity = Gravity.BOTTOM;
        undoLp.setMargins(dp(12), dp(6), dp(12), dp(52));
        clipContentFrame.addView(undoBar, undoLp);

        container.addView(clipContentFrame);
        clipListFrame = clipContentFrame;

        textEditPanel = buildTextEditPanel();
        textEditPanel.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        textEditPanel.setVisibility(View.GONE);
        container.addView(textEditPanel);
        textEditShowing = false;

        return container;
    }

    private void enterClipMultiSelectMode() {
        clipMultiSelectMode = true;
        clipSelectedTexts.clear();
        updateClipMultiSelectHeader();
        refreshClipboardDrawerList();
    }

    private void exitClipMultiSelectMode() {
        clipMultiSelectMode = false;
        clipSelectedTexts.clear();
        updateClipMultiSelectHeader();
    }

    private void updateClipMultiSelectHeader() {
        boolean showMulti = clipMultiSelectMode && !textEditShowing;
        if (clipNormalHeader != null) clipNormalHeader.setVisibility(showMulti ? View.GONE : View.VISIBLE);
        if (clipMultiHeader != null) clipMultiHeader.setVisibility(showMulti ? View.VISIBLE : View.GONE);
        if (clipMultiCountTv != null) {
            int n = clipSelectedTexts.size();
            clipMultiCountTv.setText(uiText(
                    n + " محدد",
                    n + " selected",
                    n + " seleccionados"));
        }
    }

    private void showClipUndoSnackbar(List<ClipboardRepository.ClipEntry> removed) {
        if (clipUndoBar == null || clipUndoText == null || removed == null || removed.isEmpty()) return;
        clipLastDeleted = new ArrayList<>(removed);
        int n = removed.size();
        clipUndoText.setText(uiText(
                "تم حذف " + n + " عنصر",
                n + (n == 1 ? " item deleted" : " items deleted"),
                n + (n == 1 ? " elemento eliminado" : " elementos eliminados")));
        clipUndoBar.setVisibility(View.VISIBLE);
        uiHandler.removeCallbacks(clipUndoHideRunnable);
        uiHandler.postDelayed(clipUndoHideRunnable, 4000L);
    }

    private void openClipAddBar() {
        try {
            clipAddActive = true;
            clipAddBuilder.setLength(0);
            if (rootContainer != null) {
                if (clipAddBarView != null) rootContainer.removeView(clipAddBarView);
                LinearLayout bar = new LinearLayout(this);
                bar.setOrientation(LinearLayout.HORIZONTAL);
                bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                bar.setGravity(Gravity.CENTER_VERTICAL);
                bar.setBackgroundColor(sugBarC());
                bar.setPadding(dp(10), dp(4), dp(10), dp(4));

                LinearLayout pill = new LinearLayout(this);
                pill.setOrientation(LinearLayout.HORIZONTAL);
                pill.setGravity(Gravity.CENTER_VERTICAL);
                GradientDrawable pbg = roundedBg(keyBgC(), 14);
                if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
                    pbg.setColor(BlackBerryKeyboardView.NEO_RGB_KEY_BG);
                    pbg.setStroke(dp(1), neoDrawerAccentC(0xAA));
                } else {
                    pbg.setStroke(dp(1), keyDividerC());
                }
                pill.setBackground(pbg);
                pill.setPadding(dp(12), dp(2), dp(6), dp(2));

                TextView tv = new TextView(this);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                tv.setSingleLine(true);
                tv.setEllipsize(android.text.TextUtils.TruncateAt.START);
                tv.setGravity(Gravity.CENTER_VERTICAL);
                clipAddTextTv = tv;
                pill.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

                TextView cancel = new TextView(this);
                cancel.setText("✕");
                cancel.setTextColor(subC());
                cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                cancel.setGravity(Gravity.CENTER);
                cancel.setOnClickListener(v -> {
                    soundController.playKeyClick();
                    closeClipAddBar(false);
                });
                pill.addView(cancel, new LinearLayout.LayoutParams(dp(32), dp(32)));

                TextView save = new TextView(this);
                save.setText("✓ " + uiText("حفظ", "Save", "Guardar"));
                int accentFill = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                        ? neoDrawerAccentC(0xFF)
                        : Color.parseColor("#2563EB");
                save.setTextColor(KeyStylePreviewView.isLightColor(accentFill) ? Color.parseColor("#0B1B3A") : Color.WHITE);
                save.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                save.setTypeface(Typeface.DEFAULT_BOLD);
                save.setGravity(Gravity.CENTER);
                save.setPadding(dp(10), dp(4), dp(10), dp(4));
                save.setBackground(roundedBg(accentFill, 12));
                save.setOnClickListener(v -> {
                    soundController.playKeyClick();
                    closeClipAddBar(true);
                });
                pill.addView(save, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)));

                bar.addView(pill, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                clipAddBarView = bar;
                rootContainer.addView(bar);
            }
            updateClipAddBarUi();
            keyboardView.setVisibility(View.VISIBLE);
            clipboardDrawerView.setVisibility(View.GONE);
            if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            syncKeyboardOverlaysAndMargins();
            forceWindowRepaintAfterResize();
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openClipAddBar()", e);
            clipAddActive = false;
            openClipboardDrawer();
        }
    }

    private void updateClipAddBarUi() {
        if (clipAddTextTv == null) return;
        if (clipAddBuilder.length() == 0) {
            clipAddTextTv.setText(uiText("اكتب نصاً جديداً لتثبيته...", "Type a new clip to pin...", "Escribe un nuevo recorte..."));
            clipAddTextTv.setTextColor(subC());
        } else {
            clipAddTextTv.setText(clipAddBuilder.toString());
            clipAddTextTv.setTextColor(labelC());
        }
    }

    private void closeClipAddBar(boolean save) {
        if (!clipAddActive) return;
        String text = clipAddBuilder.toString().trim();
        clipAddActive = false;
        clipAddBuilder.setLength(0);
        if (save && !text.isEmpty()) {
            clipboardRepo.addClip(text, true);
        }
        syncKeyboardOverlaysAndMargins();
        openClipboardDrawer();
    }

    /** Shows/hides clipboard header controls depending on whether Text editing or Clipboard is active. */
    private void applyClipHeaderButtons() {
        boolean showClipControls = !textEditShowing;
        if (clipEnableSwitch != null) {
            clipEnableSwitch.setVisibility(showClipControls ? View.VISIBLE : View.GONE);
            clipEnableSwitch.setChecked(keyboardPrefs == null || keyboardPrefs.isClipboardHistoryEnabled());
        }
        if (clipEditHeaderBtn != null) {
            clipEditHeaderBtn.setVisibility(showClipControls ? View.VISIBLE : View.GONE);
        }
        if (clipOverflowHeaderBtn != null) {
            clipOverflowHeaderBtn.setVisibility(showClipControls ? View.VISIBLE : View.GONE);
        }
        if (clipNormalHeader != null) {
            // Also toggle the '+' button (index 3 in normalHeader) when switching to Text editing
            if (clipNormalHeader.getChildCount() >= 4) {
                clipNormalHeader.getChildAt(3).setVisibility(showClipControls ? View.VISIBLE : View.GONE);
            }
        }
        updateClipMultiSelectHeader();
    }

    /** Swaps the clipboard list for the text-editing pad (or back). */
    private String clipboardTitle() {
        return uiText("الحافظة", "Clipboard", "Portapapeles");
    }

    private boolean clipSelectMode = false;
    private final java.util.LinkedHashSet<String> clipSelected = new java.util.LinkedHashSet<>();
    private ModernIconView clipSelectBtn;
    private ModernIconView clipSelectPinBtn;
    private ModernIconView clipSelectDeleteBtn;

    private ModernIconView clipHeaderBtn(int icon, int color, Runnable action) {
        ModernIconView b = new ModernIconView(this, icon, color, headerButtonC());
        b.setStyle(0.72f, 1.7f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
        lp.leftMargin = (int) (5.5f * getResources().getDisplayMetrics().density);
        lp.rightMargin = lp.leftMargin;
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            soundController.playKeyClick();
            action.run();
        });
        return b;
    }

    /** The pencil: tap cards to pick them, then pin or delete them together. */
    private void setClipSelectMode(boolean on) {
        clipSelectMode = on;
        clipSelected.clear();
        if (on && textEditShowing) showTextEditPanel(false);
        if (on) {
            if (clipSelectBtn != null) {
                clipSelectBtn.setIconType(ModernIconView.ICON_CHECK);
                clipSelectBtn.setColors(labelC(), headerButtonC());
            }
            updateClipSelectActions();
        } else {
            setClipSelectModeLook();
        }
        refreshClipboardDrawerList();
    }

    /** Puts the header back to normal without rebuilding the list (the drawer is closing). */
    private void setClipSelectModeLook() {
        if (clipSelectBtn != null) {
            clipSelectBtn.setIconType(ModernIconView.ICON_EDIT_PENCIL);
            clipSelectBtn.setColors((labelC() & 0x00FFFFFF) | 0x80000000, headerButtonC());
        }
        updateClipSelectActions();
    }

    private void updateClipSelectActions() {
        boolean any = clipSelectMode && !clipSelected.isEmpty();
        if (clipSelectPinBtn != null) {
            clipSelectPinBtn.setVisibility(clipSelectMode ? View.VISIBLE : View.GONE);
            clipSelectPinBtn.setAlpha(any ? 1f : 0.35f);
            clipSelectPinBtn.setEnabled(any);
        }
        if (clipSelectDeleteBtn != null) {
            clipSelectDeleteBtn.setVisibility(clipSelectMode ? View.VISIBLE : View.GONE);
            clipSelectDeleteBtn.setAlpha(any ? 1f : 0.35f);
            clipSelectDeleteBtn.setEnabled(any);
        }
    }

    /** Pins the picked clips, or unpins them when every one is already pinned. */
    private void pinSelectedClips() {
        if (clipSelected.isEmpty()) return;
        boolean allPinned = true;
        for (ClipboardRepository.ClipEntry c : clipboardRepo.getClips()) {
            if (clipSelected.contains(c.text) && !c.pinned) { allPinned = false; break; }
        }
        clipboardRepo.setPinned(new ArrayList<>(clipSelected), !allPinned);
        setClipSelectMode(false);
    }

    private void deleteSelectedClips() {
        if (clipSelected.isEmpty()) return;
        clipboardRepo.removeClips(new ArrayList<>(clipSelected));
        setClipSelectMode(false);
    }

    private ModernIconView clipTitleIconView;

    private void showTextEditPanel(boolean show) {
        if (show && clipSelectMode) setClipSelectMode(false);
        textEditShowing = show;
        textEditSelecting = false;
        if (show) exitClipMultiSelectMode();
        updateTextEditSelectLook();
        applyClipHeaderButtons();
        if (clipListFrame != null) clipListFrame.setVisibility(show ? View.GONE : View.VISIBLE);
        if (textEditPanel != null) textEditPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        // As on Gboard: the text editing panel has its own title and keeps none of the clipboard's
        // buttons (the pencil selects clips; the pin and delete buttons already hide with it).
        if (clipTitleIconView != null) {
            clipTitleIconView.setIconType(show ? ModernIconView.ICON_TEXT_CURSOR : ModernIconView.ICON_CLIPBOARD_PAD);
        }
        if (clipSelectBtn != null) clipSelectBtn.setVisibility(show ? View.GONE : View.VISIBLE);
        if (show) {
            for (Object[] l : textEditLabels) {
                ((TextView) l[0]).setText(uiText((String) l[1], (String) l[2], (String) l[3]));
            }
            updateTextEditKeysState();
        }
        if (clipCountTv != null) {
            if (show) {
                clipCountTv.setText(uiText("تحرير النص", "Text editing", "Edición de texto"));
            } else {
                clipCountTv.setText(uiText("الحافظة", "Clipboard", "Portapapeles"));
                refreshClipboardDrawerList();
            }
        }
    }

    /** Greys out the keys that can't do anything right now: everything but Paste in an empty
     *  field, and Cut/Copy while nothing is selected. */
    private void updateTextEditKeysState() {
        if (!textEditShowing) return;
        boolean hasText = true;
        boolean hasSelection = true;
        InputConnection ic = getCurrentInputConnection();
        EditorInfo info = getCurrentInputEditorInfo();
        boolean knowable = ic != null && info != null && info.inputType != android.text.InputType.TYPE_NULL;
        if (knowable) {
            try {
                CharSequence b = ic.getTextBeforeCursor(1, 0);
                CharSequence a = ic.getTextAfterCursor(1, 0);
                CharSequence sel = ic.getSelectedText(0);
                if (b != null && a != null) {
                    hasSelection = sel != null && sel.length() > 0;
                    hasText = b.length() > 0 || a.length() > 0 || hasSelection;
                }
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "updateTextEditKeysState()", e);
            }
        }
        for (View v : textEditNeedsText) setTextEditKeyEnabled(v, hasText);
        if (textEditCopyKey != null) setTextEditKeyEnabled(textEditCopyKey, hasText && hasSelection);
        if (textEditCutKey != null) setTextEditKeyEnabled(textEditCutKey, hasText && hasSelection);
    }

    /** Like Gboard: the key keeps its background and only its label or arrow turns grey. */
    private void setTextEditKeyEnabled(View key, boolean on) {
        key.setEnabled(on);
        View content = key instanceof ViewGroup && ((ViewGroup) key).getChildCount() > 0
                ? ((ViewGroup) key).getChildAt(0) : key;
        content.setAlpha(on ? 1f : 0.3f);
    }

    private void updateTextEditSelectLook() {
        if (textEditSelectBtn == null) return;
        int activeBg = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                ? neoDrawerAccentC(0xFF)
                : Color.parseColor("#8AB4F8");
        GradientDrawable bg = roundedBg(textEditSelecting ? activeBg : keyBgC(), 12);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme() && !textEditSelecting) {
            bg.setColor(BlackBerryKeyboardView.NEO_RGB_KEY_BG);
            bg.setStroke(dp(1), neoDrawerAccentC(0x88));
        }
        textEditSelectBtn.setBackground(bg);
        textEditSelectBtn.setTextColor(textEditSelecting ? Color.parseColor("#0B1B33") : labelC());
    }

    /** One key press sent to the app, the way a hardware keyboard would. While "Select" is on,
     *  Shift is held around it so the arrows extend the selection. */
    private void sendEditKey(int keyCode) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        // As for the space-bar line moves: at the very start or end an editor passes the arrow
        // on and focus leaves the field, so up and down stop there.
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            boolean down = keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
            CharSequence side = down ? ic.getTextAfterCursor(1, 0) : ic.getTextBeforeCursor(1, 0);
            if (side != null && side.length() == 0) return;
        }
        finishRomanComposing();
        long t = SystemClock.uptimeMillis();
        int meta = textEditSelecting ? (KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON) : 0;
        if (textEditSelecting) {
            ic.sendKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, 0, meta));
        }
        ic.sendKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0, meta));
        ic.sendKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, keyCode, 0, meta));
        if (textEditSelecting) {
            ic.sendKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, 0, 0));
        }
        invalidateTextCache();
        uiHandler.post(this::updateTextEditKeysState);
    }

    private void editContextAction(int id) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (id == android.R.id.paste && noPasteField) return;
        finishRomanComposing();
        try {
            ic.performContextMenuAction(id);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "editContextAction()", e);
        }
        invalidateTextCache();
        uiHandler.post(this::updateTextEditKeysState);
    }

    /** A pad key: runs once on touch, and again and again while held when repeat is true. */
    private View textEditKey(View content, int bgColor, boolean repeat, Runnable action) {
        FrameLayout key = new FrameLayout(this);
        GradientDrawable bg = roundedBg(bgColor, 12);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme() && bgColor != Color.TRANSPARENT) {
            bg.setStroke(dp(1), neoDrawerAccentC(0x77));
        }
        key.setBackground(bg);
        content.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        key.addView(content);
        final Runnable[] repeater = new Runnable[1];
        repeater[0] = () -> {
            action.run();
            uiHandler.postDelayed(repeater[0], 60L);
        };
        key.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (!v.isEnabled()) return true;
                    v.setAlpha(0.6f);
                    soundController.playKeyClick();
                    action.run();
                    if (repeat) uiHandler.postDelayed(repeater[0], 400L);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setAlpha(1f);
                    uiHandler.removeCallbacks(repeater[0]);
                    return true;
                default:
                    return true;
            }
        });
        return key;
    }

    /** Labels of the text-editing pad with their {ar, en, es} texts, re-read on every open
     *  so they follow the keyboard's current language. */
    private final List<Object[]> textEditLabels = new ArrayList<>();

    private TextView textEditLabel(String ar, String en, String es) {
        TextView tv = new TextView(this);
        tv.setText(uiText(ar, en, es));
        textEditLabels.add(new Object[]{tv, ar, en, es});
        tv.setTextColor(labelC());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(2);
        return tv;
    }

    /** A chevron (0 left, 1 right, 2 up, 3 down) or a chevron against a bar (4 line start, 5 line end). */
    private View textEditGlyph(final int kind) {
        final int color = labelC();
        return new View(this) {
            private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override
            protected void onDraw(android.graphics.Canvas c) {
                paint.setColor(color);
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                float cx = getWidth() / 2f, cy = getHeight() / 2f, a = dp(6);
                android.graphics.Path p = new android.graphics.Path();
                switch (kind) {
                    case 0: case 4:
                        p.moveTo(cx + a * 0.5f, cy - a); p.lineTo(cx - a * 0.5f, cy); p.lineTo(cx + a * 0.5f, cy + a);
                        if (kind == 4) c.drawLine(cx - a * 1.3f, cy - a, cx - a * 1.3f, cy + a, paint);
                        break;
                    case 1: case 5:
                        p.moveTo(cx - a * 0.5f, cy - a); p.lineTo(cx + a * 0.5f, cy); p.lineTo(cx - a * 0.5f, cy + a);
                        if (kind == 5) c.drawLine(cx + a * 1.3f, cy - a, cx + a * 1.3f, cy + a, paint);
                        break;
                    case 2:
                        p.moveTo(cx - a, cy + a * 0.5f); p.lineTo(cx, cy - a * 0.5f); p.lineTo(cx + a, cy + a * 0.5f);
                        break;
                    default:
                        p.moveTo(cx - a, cy - a * 0.5f); p.lineTo(cx, cy + a * 0.5f); p.lineTo(cx + a, cy - a * 0.5f);
                }
                c.drawPath(p, paint);
            }
        };
    }

    private View needsText(View key) {
        textEditNeedsText.add(key);
        return key;
    }

    private LinearLayout.LayoutParams weighted(boolean vertical, float weight, int gap) {
        LinearLayout.LayoutParams lp = vertical
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, weight)
                : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(gap, gap, gap, gap);
        return lp;
    }

    /** Material 3 text editing pad: arrows + Select + Line start/end on the left,
     *  Select all / Cut + Copy / Paste / Backspace on the right. */
    private View buildTextEditPanel() {
        int g = dp(3);
        int keyC = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                ? BlackBerryKeyboardView.NEO_RGB_KEY_BG
                : keyBgC();
        textEditNeedsText.clear();
        textEditLabels.clear();
        int theme = keyboardPrefs.getThemeMode();
        boolean keyGrey = theme == KeyboardPreferences.THEME_GBOARD_WHITE || theme == KeyboardPreferences.THEME_BLACKBERRY_DARK
                || theme == KeyboardPreferences.THEME_DYNAMIC;
        int sideC = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                ? BlackBerryKeyboardView.NEO_RGB_SPECIAL_BG
                : (keyGrey && keyboardView != null ? keyboardView.getKeySpecialBgColor() : (labelC() & 0x00FFFFFF) | 0x26000000);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        panel.setPadding(dp(5), dp(5), dp(5), dp(8));
        if (keyboardView != null && keyboardView.isGradientTheme()) panel.setBackgroundColor(Color.TRANSPARENT);
        else panel.setBackgroundColor(shellC());

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        LinearLayout arrows = new LinearLayout(this);
        arrows.setOrientation(LinearLayout.HORIZONTAL);
        arrows.addView(needsText(textEditKey(textEditGlyph(0), keyC, true, () -> sendEditKey(KeyEvent.KEYCODE_DPAD_LEFT))), weighted(false, 1f, g));

        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.VERTICAL);
        middle.addView(needsText(textEditKey(textEditGlyph(2), keyC, true, () -> sendEditKey(KeyEvent.KEYCODE_DPAD_UP))), weighted(true, 1f, g));
        textEditSelectBtn = textEditLabel("تحديد", "Select", "Seleccionar");
        View selectKey = textEditKey(textEditSelectBtn, Color.TRANSPARENT, false, () -> {
            textEditSelecting = !textEditSelecting;
            updateTextEditSelectLook();
        });
        middle.addView(needsText(selectKey), weighted(true, 1f, g));
        middle.addView(needsText(textEditKey(textEditGlyph(3), keyC, true, () -> sendEditKey(KeyEvent.KEYCODE_DPAD_DOWN))), weighted(true, 1f, g));
        arrows.addView(middle, weighted(false, 1f, 0));

        arrows.addView(needsText(textEditKey(textEditGlyph(1), keyC, true, () -> sendEditKey(KeyEvent.KEYCODE_DPAD_RIGHT))), weighted(false, 1f, g));
        left.addView(arrows, weighted(true, 3f, 0));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.addView(needsText(textEditKey(textEditGlyph(4), keyC, false, () -> sendEditKey(KeyEvent.KEYCODE_MOVE_HOME))), weighted(false, 1f, g));
        bottom.addView(needsText(textEditKey(textEditGlyph(5), keyC, false, () -> sendEditKey(KeyEvent.KEYCODE_MOVE_END))), weighted(false, 1f, g));
        left.addView(bottom, weighted(true, 1f, 0));
        panel.addView(left, weighted(false, 2.8f, 0));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.addView(needsText(textEditKey(textEditLabel("تحديد الكل", "Select all", "Todo"), sideC, false,
                () -> editContextAction(android.R.id.selectAll))), weighted(true, 1f, g));

        // Dynamic Cut / Copy row (both light up when text is selected)
        LinearLayout cutCopyRow = new LinearLayout(this);
        cutCopyRow.setOrientation(LinearLayout.HORIZONTAL);
        textEditCutKey = textEditKey(textEditLabel("قص", "Cut", "Cortar"), sideC, false,
                () -> editContextAction(android.R.id.cut));
        textEditCopyKey = textEditKey(textEditLabel("نسخ", "Copy", "Copiar"), sideC, false,
                () -> editContextAction(android.R.id.copy));
        cutCopyRow.addView(textEditCutKey, weighted(false, 1f, g));
        cutCopyRow.addView(textEditCopyKey, weighted(false, 1f, g));
        right.addView(cutCopyRow, weighted(true, 1f, 0));

        right.addView(textEditKey(textEditLabel("لصق", "Paste", "Pegar"), sideC, false,
                () -> editContextAction(android.R.id.paste)), weighted(true, 1f, g));
        ModernIconView del = new ModernIconView(this, ModernIconView.ICON_BACKSPACE, labelC(), Color.TRANSPARENT);
        del.setStyle(0.55f, 1.8f);
        right.addView(needsText(textEditKey(del, sideC, true, this::onBackspaceSingle)), weighted(true, 1f, g));
        panel.addView(right, weighted(false, 1.35f, 0));

        updateTextEditSelectLook();
        return panel;
    }

    private void refreshClipboardDrawerList() {
        if (clipsListContainer == null) return;
        clipsListContainer.removeAllViews();
        if (clipEnableSwitch != null) {
            clipEnableSwitch.setChecked(keyboardPrefs == null || keyboardPrefs.isClipboardHistoryEnabled());
        }

        if (keyboardPrefs.isIncognitoMode()) {
            if (clipCountTv != null && !textEditShowing) clipCountTv.setText(clipboardTitle());
            LinearLayout incog = new LinearLayout(this);
            incog.setOrientation(LinearLayout.VERTICAL);
            incog.setGravity(Gravity.CENTER);
            incog.setPadding(dp(16), dp(26), dp(16), dp(26));

            ModernIconView incogIcon = new ModernIconView(this, ModernIconView.ICON_CLIPBOARD_PAD,
                    subC(), Color.TRANSPARENT);
            incogIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(54)));

            TextView incogTv = new TextView(this);
            incogTv.setText(uiText(
                    "وضع التخفي مفعّل\nالحافظة مخفية الآن ولا تُحفظ عناصر جديدة",
                    "Incognito mode is on\nClipboard is hidden and nothing new is being saved",
                    "El modo de incógnito está activado\nEl portapapeles está oculto y no se guarda nada nuevo"));
            incogTv.setTextColor(subC());
            incogTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            incogTv.setGravity(Gravity.CENTER);
            incogTv.setPadding(0, dp(6), 0, 0);

            incog.addView(incogIcon);
            incog.addView(incogTv);
            clipsListContainer.addView(incog);
            return;
        }

        if (!keyboardPrefs.isClipboardHistoryEnabled()) {
            LinearLayout offBox = new LinearLayout(this);
            offBox.setOrientation(LinearLayout.VERTICAL);
            offBox.setGravity(Gravity.CENTER);
            offBox.setPadding(dp(16), dp(28), dp(16), dp(28));

            ModernIconView offIcon = new ModernIconView(this, ModernIconView.ICON_CLIPBOARD_PAD, subC(), Color.TRANSPARENT);
            offIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));

            TextView offTv = new TextView(this);
            offTv.setText(uiText(
                    "سجل الحافظة متوقف\nفعّل المفتاح بالأعلى لحفظ العناصر المنسوخة",
                    "Clipboard is turned off\nTurn on the switch above to save copied items",
                    "El portapapeles está desactivado\nActiva el interruptor arriba para guardar recortes"));
            offTv.setTextColor(subC());
            offTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            offTv.setGravity(Gravity.CENTER);
            offTv.setPadding(0, dp(8), 0, 0);

            offBox.addView(offIcon);
            offBox.addView(offTv);
            clipsListContainer.addView(offBox);
            return;
        }

        int retHours = keyboardPrefs.getClipRetentionHours();
        if (retHours > 0) {
            ScreenshotClip.pruneIfOld(this, retHours * 3600L * 1000L);
        }
        boolean hasShotThumb = keyboardPrefs.isScreenshotClipEnabled() && ScreenshotClip.exists(this);

        List<ClipboardRepository.ClipEntry> clips = clipboardRepo.getClips();
        if (clipCountTv != null && !textEditShowing) {
            clipCountTv.setText(clipSelectMode ? uiText("اختر", "Select", "Seleccionar") : clipboardTitle());
        }
        // Nothing to pick: leave select mode here instead of calling setClipSelectMode(false),
        // which would rebuild this list from inside itself and add the empty state twice.
        if (clips.isEmpty() && clipSelectMode) {
            clipSelectMode = false;
            clipSelected.clear();
            setClipSelectModeLook();
            if (clipCountTv != null && !textEditShowing) clipCountTv.setText(clipboardTitle());
        }
        if (clips.isEmpty() && !hasShotThumb) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(26), dp(16), dp(26));

            ModernIconView emptyIcon = new ModernIconView(this, ModernIconView.ICON_CLIPBOARD_PAD,
                    subC(), Color.TRANSPARENT);
            emptyIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(54)));

            TextView emptyTv = new TextView(this);
            emptyTv.setText(uiText("ما فيه شي منسوخ بعد", "Nothing copied yet", "Nada copiado todavía"));
            emptyTv.setTextColor(subC());
            emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            emptyTv.setGravity(Gravity.CENTER);
            emptyTv.setPadding(0, dp(6), 0, 0);

            empty.addView(emptyIcon);
            empty.addView(emptyTv);
            clipsListContainer.addView(empty);
            return;
        }

        List<ClipboardRepository.ClipEntry> pinnedClips = new ArrayList<>();
        List<ClipboardRepository.ClipEntry> recentClips = new ArrayList<>();
        for (ClipboardRepository.ClipEntry c : clips) {
            if (c.pinned) pinnedClips.add(c);
            else recentClips.add(c);
        }

        if (!pinnedClips.isEmpty()) {
            addClipSectionHeader(uiText("المثبتة", "Pinned", "Anclados"));
            addClipTwoColumnSection(pinnedClips, false);
        }
        if (!recentClips.isEmpty() || hasShotThumb) {
            addClipSectionHeader(uiText("الأخيرة", "Recent", "Recientes"));
            addClipTwoColumnSection(recentClips, hasShotThumb);
        }
    }

    private void addClipSectionHeader(String title) {
        TextView hdr = new TextView(this);
        hdr.setText(title);
        hdr.setTextColor(subC());
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        hdr.setPadding(dp(4), dp(4), dp(4), dp(6));
        clipsListContainer.addView(hdr, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addClipTwoColumnSection(List<ClipboardRepository.ClipEntry> items, boolean includeScreenshot) {
        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        cols.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams colsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colsLp.bottomMargin = dp(8);
        cols.setLayoutParams(colsLp);

        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftLp.rightMargin = dp(8);
        leftCol.setLayoutParams(leftLp);

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cols.addView(leftCol);
        cols.addView(rightCol);

        float leftH = 0f, rightH = 0f;
        if (includeScreenshot) {
            View shotCard = buildScreenshotThumbRow();
            LinearLayout.LayoutParams shotLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            shotLp.bottomMargin = dp(8);
            shotCard.setLayoutParams(shotLp);
            rightCol.addView(shotCard);
            rightH = 3.5f;
        }
        for (int i = 0; i < items.size(); i++) {
            ClipboardRepository.ClipEntry entry = items.get(i);
            View card = buildClipCard(entry);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dp(8);
            card.setLayoutParams(cardLp);
            float units = Math.min(4f, (float) Math.ceil(Math.max(1, entry.text.length()) / 24f));
            if (leftH <= rightH) { leftCol.addView(card); leftH += units; }
            else { rightCol.addView(card); rightH += units; }
        }
        clipsListContainer.addView(cols);
    }

    /** True when a clip card's text does not fit in its four lines (something is hidden). */
    private static boolean clipTextIsCutOff(TextView tv) {
        android.text.Layout layout = tv.getLayout();
        CharSequence text = tv.getText();
        if (layout == null || text == null) return false;
        int last = layout.getLineCount() - 1;
        if (last < 0) return false;
        if (layout.getEllipsisCount(last) > 0) return true;
        return layout.getLineEnd(last) < text.toString().trim().length();
    }

    private View buildClipCard(final ClipboardRepository.ClipEntry clip) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final boolean arabicUi = keyboardView == null || keyboardView.isRtlScript();
        final boolean selected = clipMultiSelectMode && clipSelectedTexts.contains(clip.text);
        int accentFill = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                ? neoDrawerAccentC(0xFF)
                : Color.parseColor("#2563EB");

        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int fillC = selected ? ((accentFill & 0x00FFFFFF) | 0x26000000)
                : (keyboardView != null && keyboardView.isNeoRgbLedTheme() ? BlackBerryKeyboardView.NEO_RGB_KEY_BG : keyBgC());
        GradientDrawable cardBg = roundedBg(fillC, 14);
        int cardStroke = selected ? accentFill
                : (clip.pinned
                ? (keyboardView != null && keyboardView.isNeoRgbLedTheme() ? neoDrawerAccentC(0xCC) : keyOutlineC())
                : keyDividerC());
        cardBg.setStroke(dp(selected ? 2 : 1), cardStroke);
        row.setBackground(cardBg);
        row.setPadding(dp(6), dp(6), dp(6), dp(6));

        if (clipMultiSelectMode) {
            TextView checkCircle = new TextView(this);
            checkCircle.setText(selected ? "✓" : "");
            checkCircle.setTextColor(KeyStylePreviewView.isLightColor(accentFill) ? Color.parseColor("#0B1B3A") : Color.WHITE);
            checkCircle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            checkCircle.setTypeface(Typeface.DEFAULT_BOLD);
            checkCircle.setGravity(Gravity.CENTER);
            GradientDrawable cbg = new GradientDrawable();
            cbg.setShape(GradientDrawable.OVAL);
            cbg.setColor(selected ? accentFill : Color.TRANSPARENT);
            cbg.setStroke(dp(2), selected ? accentFill : subC());
            checkCircle.setBackground(cbg);
            LinearLayout.LayoutParams lpChk = new LinearLayout.LayoutParams(dp(20), dp(20));
            lpChk.leftMargin = dp(4);
            lpChk.rightMargin = dp(6);
            row.addView(checkCircle, lpChk);
        }

        TextView textTv = new TextView(this);
        textTv.setText(clip.text);
        textTv.setTextColor(labelC());
        textTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        textTv.setGravity((arabicUi ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        textTv.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        textTv.setMaxLines(4);
        textTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textTv.setPadding(dp(6), dp(4), dp(6), dp(4));
        final String phone = !clipMultiSelectMode && keyboardPrefs.isClipPhoneButtonEnabled() ? phoneNumberOrNull(clip.text) : null;
        final String email = (!clipMultiSelectMode && phone == null && keyboardPrefs.isClipMailButtonEnabled()) ? emailOrNull(clip.text) : null;
        textTv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View.OnClickListener cardClick = v -> {
            soundController.playKeyClick();
            if (clipMultiSelectMode) {
                if (clipSelectedTexts.contains(clip.text)) clipSelectedTexts.remove(clip.text);
                else clipSelectedTexts.add(clip.text);
                updateClipMultiSelectHeader();
                refreshClipboardDrawerList();
                return;
            }
            InputConnection ic = getCurrentInputConnection();
            if (ic != null && !noPasteField) {
                finishBanglaComposing();
                ic.commitText(clip.text + " ", 1);
            }
            showKeyboardMain();
        };
        row.setOnClickListener(cardClick);
        textTv.setOnClickListener(cardClick);
        textTv.setOnLongClickListener(v -> {
            if (clipMultiSelectMode) {
                cardClick.onClick(v);
                return true;
            }
            final boolean pinned = clip.pinned;
            final boolean expanded = textTv.getMaxLines() > 4;
            final java.util.List<View> items = new java.util.ArrayList<>();
            if (expanded || clipTextIsCutOff(textTv)) {
                items.add(buildMenuItemView(
                        expanded ? ModernIconView.ICON_COLLAPSE_CORNERS : ModernIconView.ICON_EXPAND_CORNERS,
                        expanded ? uiText("تصغير", "Collapse", "Contraer")
                                 : uiText("توسيع", "Expand", "Expandir"),
                        () -> {
                            if (expanded) {
                                textTv.setMaxLines(4);
                                textTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                            } else {
                                textTv.setEllipsize(null);
                                textTv.setMaxLines(Integer.MAX_VALUE);
                            }
                        }));
            }
            items.add(buildMenuItemView(ModernIconView.ICON_PUSHPIN,
                    pinned ? uiText("إلغاء التثبيت", "Unpin", "Desanclar")
                           : uiText("تثبيت", "Pin", "Anclar"),
                    () -> {
                        clipboardRepo.togglePin(clip.text);
                        refreshClipboardDrawerList();
                    }));
            items.add(buildMenuItemView(ModernIconView.ICON_TRASH, uiText("حذف", "Delete", "Eliminar"),
                    () -> {
                        List<ClipboardRepository.ClipEntry> removed = clipboardRepo.removeClips(java.util.Collections.singletonList(clip.text));
                        refreshClipboardDrawerList();
                        if (!removed.isEmpty()) showClipUndoSnackbar(removed);
                    }));
            showThemedMenu(row, items.toArray(new View[0]));
            return true;
        });

        row.addView(textTv);
        if (phone != null) {
            TextView callBtn = new TextView(this);
            callBtn.setText("📞");
            callBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            callBtn.setGravity(Gravity.CENTER);
            callBtn.setBackground(roundedBg(pressedC(), 12));
            LinearLayout.LayoutParams lpCall = new LinearLayout.LayoutParams(dp(36), dp(34));
            lpCall.setMargins(dp(2), 0, dp(2), 0);
            callBtn.setLayoutParams(lpCall);
            callBtn.setOnClickListener(v -> {
                soundController.playKeyClick();
                try {
                    Intent dial = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone)));
                    dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(dial);
                } catch (Exception e) {
                    AppLogger.log("BlackBerryImeService", "buildClipCard() dial", e);
                }
            });
            row.addView(callBtn);
        }
        if (email != null) {
            TextView mailBtn = new TextView(this);
            mailBtn.setText("✉️");
            mailBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            mailBtn.setGravity(Gravity.CENTER);
            mailBtn.setBackground(roundedBg(pressedC(), 12));
            LinearLayout.LayoutParams lpMail = new LinearLayout.LayoutParams(dp(36), dp(34));
            lpMail.setMargins(dp(2), 0, dp(2), 0);
            mailBtn.setLayoutParams(lpMail);
            mailBtn.setOnClickListener(v -> {
                soundController.playKeyClick();
                try {
                    Intent mail = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(email, "@")));
                    mail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(mail);
                } catch (Exception e) {
                    AppLogger.log("BlackBerryImeService", "buildClipCard() mail", e);
                }
            });
            row.addView(mailBtn);
        }
        return row;
    }

    /** The call or mail button on a clipboard card: the keyboard's own icon on the card's pill. */
    private View clipActionIcon(int icon) {
        ModernIconView b = new ModernIconView(this, icon, labelC(), Color.TRANSPARENT);
        b.setStyle(CLIP_ACTION_ICON_SCALE, 1.7f);
        b.setBackground(roundedBg(pressedC(), 12));
        return b;
    }

    private static final float CLIP_ACTION_ICON_SCALE = 0.74f;

    /** Returns the address if the whole text is a single plain email address, else null. */
    static String emailOrNull(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.length() < 6 || t.length() > 254) return null;
        return t.matches("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9\\-]+(\\.[A-Za-z0-9\\-]+)*\\.[A-Za-z]{2,}") ? t : null;
    }

    /** Returns the number (digits, optional leading +) if the whole text is a phone number, else null. */
    static String phoneNumberOrNull(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.length() < 7 || t.length() > 24) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
            else if (c >= '\u0660' && c <= '\u0669') sb.append((char) ('0' + (c - '\u0660')));
            else if (c == '+' && i == 0) sb.append(c);
            else if (c == ' ' || c == '-' || c == '(' || c == ')' || c == '.') continue;
            else return null;
        }
        String n = sb.toString();
        int digits = n.startsWith("+") ? n.length() - 1 : n.length();
        return (digits >= 7 && digits <= 15) ? n : null;
    }

    /**
     * Themed long-press menu added directly into the keyboard's own window (rootContainer)
     * instead of a separate PopupWindow — a focusable popup window was briefly stealing the
     * input window's focus and making the keyboard glitch/disappear on long-press.
     */
    private FrameLayout activeClipMenuOverlay;

    private void dismissClipMenu() {
        if (activeClipMenuOverlay != null && rootContainer != null) {
            rootContainer.removeView(activeClipMenuOverlay);
        }
        activeClipMenuOverlay = null;
    }

    /**
     * A view's offset relative to rootContainer, walking up the parent chain and accounting for
     * any scrollable ancestor (the clip list sits in a ScrollView) — unlike getLocationOnScreen(),
     * this never depends on the IME window's own position, which the system can still be animating
     * (resizing/sliding into place) right when a long-press fires. Using screen coordinates there
     * was the cause of the menu sometimes landing below, sometimes above, and sometimes stuck
     * pinned to the very top of the keyboard: the window's on-screen position was briefly stale.
     */
    private int[] offsetWithinRoot(View v) {
        int x = 0, y = 0;
        View cur = v;
        while (cur != null && cur != rootContainer) {
            x += cur.getLeft();
            y += cur.getTop();
            android.view.ViewParent parentObj = cur.getParent();
            if (!(parentObj instanceof View)) break;
            View parent = (View) parentObj;
            x -= parent.getScrollX();
            y -= parent.getScrollY();
            cur = parent;
        }
        return new int[]{x, y};
    }

    private void showThemedMenu(final View anchor, View... items) {
        if (rootContainer == null) return;
        dismissClipMenu();

        final LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable menuBg = roundedBg(keyBgC(), 14);
        menuBg.setStroke(dp(1), keyDividerC());
        menu.setBackground(menuBg);
        menu.setElevation(dp(6));
        for (int i = 0; i < items.length; i++) {
            menu.addView(items[i]);
            if (i < items.length - 1) {
                View divider = new View(this);
                divider.setBackgroundColor(keyDividerC());
                divider.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
                menu.addView(divider);
            }
        }

        // Fixed to the keyboard's CURRENT measured size rather than MATCH_PARENT: a match_parent
        // child added to a wrap_content FrameLayout forces a second measure pass that can briefly
        // resolve to a different height than the content actually needs, which is what made the
        // keyboard window's own height flicker (quickly resize then snap back) right as the menu
        // appeared. A fixed, already-known size never changes what rootContainer resolves to.
        int rootW = rootContentWidth();
        // Without the room kept for the navigation bar: the container adds that itself, and counting
        // it twice made the keyboard taller while the menu was open.
        int rootH0 = rootContainer.getHeight() - rootContainer.getPaddingTop() - rootContainer.getPaddingBottom();
        final FrameLayout overlay = new FrameLayout(this);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(rootW, rootH0));
        overlay.setClickable(true);
        overlay.setOnClickListener(v -> dismissClipMenu());

        int[] anchorOff = offsetWithinRoot(anchor);
        final int anchorTop = anchorOff[1] - rootContainer.getPaddingTop();
        final int anchorBottom = anchorTop + anchor.getHeight();
        // The menu's layer sits inside the keyboard's side padding, so it is measured from there.
        int anchorLeft = anchorOff[0] - rootContainer.getPaddingLeft();

        int menuWidth = dp(176);
        int gap = dp(6);
        int maxLeft = Math.max(gap, rootW - menuWidth - gap);
        int left = Math.max(gap, Math.min(anchorLeft, maxLeft));

        // Measure the menu now so its final position is known before it is ever shown: below the
        // anchor, above it when it would overflow below, and beside it when neither has the room.
        int menuH = measuredMenuHeight(menu, menuWidth);
        int over = menuH - (rootH0 - 2 * gap);
        if (over > 0) {
            // Taller than the smallest keyboards: its rows sit closer together.
            int rowPad = Math.max(dp(2), dp(12) - (over + 2 * items.length - 1) / (2 * items.length));
            for (View item : items) item.setPadding(item.getPaddingLeft(), rowPad, item.getPaddingRight(), rowPad);
            menuH = measuredMenuHeight(menu, menuWidth);
        }
        int top = anchorBottom + gap;
        if (top + menuH > rootH0 - gap) top = anchorTop - menuH - gap;
        if (top < gap) {
            int roomLeft = anchorLeft - 2 * gap;
            int roomRight = rootW - (anchorLeft + anchor.getWidth()) - 2 * gap;
            int sideWidth = Math.min(menuWidth, Math.max(roomLeft, roomRight));
            menu.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            if (sideWidth >= menu.getMeasuredWidth()) {
                menuWidth = sideWidth;
                left = roomRight >= roomLeft ? anchorLeft + anchor.getWidth() + gap : anchorLeft - gap - menuWidth;
                top = anchorTop;
            }
        }
        // Clamped inside the keyboard so no row can be clipped.
        top = Math.max(gap, Math.min(top, rootH0 - menuH - gap));
        FrameLayout.LayoutParams menuLp = new FrameLayout.LayoutParams(menuWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        menuLp.leftMargin = left;
        menuLp.topMargin = top;
        menu.setLayoutParams(menuLp);

        overlay.addView(menu);
        rootContainer.addView(overlay);
        activeClipMenuOverlay = overlay;
        menu.setAlpha(0f);
        menu.setScaleX(0.92f);
        menu.setScaleY(0.92f);
        menu.setPivotX(menuWidth / 2f);
        menu.setPivotY(top >= anchorTop ? 0f : menuH);
        menu.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    private static int measuredMenuHeight(View menu, int width) {
        menu.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return menu.getMeasuredHeight();
    }

    private View buildMenuItemView(int iconType, String label, final Runnable action) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(14), dp(12), dp(16), dp(12));

        ModernIconView icon = new ModernIconView(this, iconType, labelC(), Color.TRANSPARENT);
        icon.setStyle(0.85f, 1.9f);
        LinearLayout.LayoutParams lpIcon = new LinearLayout.LayoutParams(dp(22), dp(22));
        lpIcon.rightMargin = dp(12);
        icon.setLayoutParams(lpIcon);
        item.addView(icon);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(labelC());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        item.addView(tv);

        item.setOnClickListener(v -> {
            action.run();
            dismissClipMenu();
        });
        return item;
    }

    private LinearLayout buildCategorizedEmojiDrawer() {
        panelBackBtns.clear();   // the emoji and GIF pages are built again here
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        setShellBackground(container);
        container.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(309)));
        container.setVisibility(View.GONE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(emojiBarC());
        header.setPadding(dp(8), dp(5), dp(8), dp(5));
        emojiHeaderRow = header;
        // Back to the keys, in the top-left corner as on the kaomoji page.
        LinearLayout.LayoutParams lpEmojiBack = new LinearLayout.LayoutParams(dp(34), dp(34));
        lpEmojiBack.rightMargin = dp(PANEL_BACK_GAP_DP);
        header.addView(panelBackButton(), lpEmojiBack);

        LinearLayout tabsRow = new LinearLayout(this);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setGravity(Gravity.CENTER_VERTICAL);
        tabsRow.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Search after the back button, the same button as the GIF and sticker pages' search.
        // It opens the normal keyboard with the emoji search bar above it.
        LinearLayout searchPill = new LinearLayout(this);
        searchPill.setGravity(Gravity.CENTER);
        searchPill.setMinimumWidth(dp(56));
        searchPill.setBackground(roundedBg(panelButtonC(), 12));
        emojiSearchPillView = searchPill;
        emojiSearchIconView = new ModernIconView(this, ModernIconView.ICON_SEARCH, labelC(), Color.TRANSPARENT);
        emojiSearchIconView.setStyle(0.9f, 2.1f);
        LinearLayout.LayoutParams lpSearchIc = new LinearLayout.LayoutParams(dp(28), dp(28));
        lpSearchIc.setMargins(dp(14), 0, dp(14), 0);
        searchPill.addView(emojiSearchIconView, lpSearchIc);
        searchPill.setContentDescription("Search emoji");
        searchPill.setOnClickListener(v -> {
            soundController.playKeyClick();
            openEmojiSearchKeyboard();
        });
        LinearLayout.LayoutParams lpSearchPill = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        lpSearchPill.rightMargin = dp(8);
        header.addView(searchPill, lpSearchPill);

        emojiTabViews.clear();
        for (int i = 0; i < EMOJI_CAT_ICON_TYPES.length; i++) {
            final int catIdx = i;
            ModernIconView tab = new ModernIconView(this, EMOJI_CAT_ICON_TYPES[i], labelC(), Color.TRANSPARENT);
            tab.setStyle(0.74f, 1.7f);
            LinearLayout.LayoutParams lpTab = new LinearLayout.LayoutParams(0, dp(34), 1f);
            lpTab.leftMargin = dp(2);
            lpTab.rightMargin = dp(2);
            tab.setLayoutParams(lpTab);
            tab.setOnClickListener(v -> {
                soundController.playKeyClick();
                scrollToEmojiSection(catIdx);
            });
            emojiTabViews.add(tab);
            tabsRow.addView(tab);
        }

        // Kaomoji, fancy symbols & dividers tab (100% offline, enabled in all flavors including lite).
        TextView kaomojiTab = new TextView(this);
        kaomojiTab.setText("★");
        kaomojiTab.setGravity(Gravity.CENTER);
        kaomojiTab.setIncludeFontPadding(false);
        kaomojiTab.setTextColor(labelC());
        kaomojiTab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        kaomojiTab.setTypeface(Typeface.DEFAULT_BOLD);
        kaomojiTab.setPadding(dp(2), dp(4), dp(2), dp(4));
        LinearLayout.LayoutParams lpKaomojiTab = new LinearLayout.LayoutParams(0, dp(38), 1f);
        lpKaomojiTab.leftMargin = dp(2);
        lpKaomojiTab.rightMargin = dp(2);
        kaomojiTab.setLayoutParams(lpKaomojiTab);
        kaomojiTab.setAlpha(0.60f);
        kaomojiTab.setContentDescription(uiText("كاوموجي ورموز", "Kaomoji & Symbols", "Kaomoji y símbolos"));
        kaomojiTabView = kaomojiTab;
        kaomojiTab.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKaomojiPanel();
        });
        tabsRow.addView(kaomojiTab);

        // GIF search needs INTERNET, which the bkey (lite) flavor's manifest strips entirely
        // (see app/src/lite/AndroidManifest.xml) -- so the tab is skipped there instead of
        // showing a tab that can only ever fail to load. gifTabView stays null in that build;
        // every other use of it already null-checks before touching it.
        if (BuildConfig.OTP_FEATURES_ENABLED) {
            TextView gifTab = new TextView(this);
            gifTab.setText("GIF");
            gifTab.setGravity(Gravity.CENTER);
            gifTab.setIncludeFontPadding(false);
            gifTab.setTextColor(labelC());
            gifTab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            gifTab.setTypeface(Typeface.DEFAULT_BOLD);
            gifTab.setPadding(dp(2), dp(5), dp(2), dp(5));
            LinearLayout.LayoutParams lpGifTab = new LinearLayout.LayoutParams(0, dp(38), 1f);
            lpGifTab.leftMargin = dp(2);
            lpGifTab.rightMargin = dp(2);
            gifTab.setLayoutParams(lpGifTab);
            gifTab.setAlpha(0.60f);
            gifTabView = gifTab;
            gifTab.setOnClickListener(v -> {
                soundController.playKeyClick();
                if (!editorAcceptsGif()) {
                    showKbToast(uiText("هذا التطبيق لا يتيح إرسال GIF هنا",
                            "This app doesn't allow sending GIFs here",
                            "Esta aplicación no permite enviar GIF aquí"));
                    return;
                }
                showGifPanel();
            });
            tabsRow.addView(gifTab);
        }

        ModernIconView backIconBtn = new ModernIconView(
                this,
                ModernIconView.ICON_FORWARD_ARROW,
                labelC(),
                pillC()
        );
        backIconBtn.setPillBackground(true);
        backIconBtn.setStyle(0.85f, 2.3f);
        LinearLayout.LayoutParams lpBack = new LinearLayout.LayoutParams(dp(62), dp(42));
        lpBack.leftMargin = dp(10);
        backIconBtn.setLayoutParams(lpBack);
        emojiBackBtn = backIconBtn;
        backIconBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });

        header.addView(tabsRow);
        container.addView(header);
        if (keyboardView != null && keyboardView.isNeoRgbLedTheme()) {
            View rgbBar = new View(this);
            rgbBar.setBackground(BlackBerryKeyboardView.newNeoRgbAccentStripDrawable(
                    keyboardPrefs != null ? keyboardPrefs.getRgbLedPalette() : KeyboardPreferences.RGB_PALETTE_RAINBOW,
                    keyboardPrefs != null ? keyboardPrefs.getRgbSingleColor() : KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR));
            container.addView(rgbBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        }

        FrameLayout emojiContentFrame = new FrameLayout(this);
        emojiContentFrame.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        emojiContentFrameView = emojiContentFrame;

        // The first touch of a swipe usually lands on an emoji, which takes it, so the scroll
        // view's own touch listener would miss it; dispatchTouchEvent sees every touch.
        emojiScroll = new ScrollView(this) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    suppressEmojiTabScrollSync = false;
                    emojiBarFollowsScroll = true;
                }
                return super.dispatchTouchEvent(ev);
            }
        };
        emojiScroll.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        emojiScroll.setVerticalScrollBarEnabled(false);
        emojiScroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> {
            updateActiveEmojiTabFromScroll(sy);
            // A jump to a category (tab tap) is not the user scrolling, so the bar stays put.
            if (emojiBarFollowsScroll) slideEmojiBar(v, sy - oy);
        });

        emojiSectionsHost = new LinearLayout(this);
        emojiSectionsHost.setOrientation(LinearLayout.VERTICAL);
        emojiSectionsHost.setPadding(dp(6), dp(2), dp(6), dp(56));
        emojiScroll.addView(emojiSectionsHost);
        emojiContentFrame.addView(emojiScroll);

        emojiContentFrame.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout emojiBody = new FrameLayout(this);
        emojiBody.addView(emojiContentFrame);
        container.addView(emojiBody, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        boolean gifArabic = keyboardView == null || keyboardView.isArabic();
        gifPanel = new FrameLayout(this);
        gifPanel.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        gifPanel.setVisibility(View.GONE);

        LinearLayout gifCol = new LinearLayout(this);
        gifCol.setOrientation(LinearLayout.VERTICAL);
        gifCol.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final LinearLayout gifSearchRow = new LinearLayout(this);
        gifSearchRowView = gifSearchRow;
        gifSearchRow.setOrientation(LinearLayout.HORIZONTAL);
        gifSearchRow.setGravity(Gravity.CENTER_VERTICAL);
        gifSearchRow.setBackground(roundedBg(panelButtonC(), 12));
        // The GIF tab's own top bar, as tall as the emoji tab row: the search button fixed on the
        // left, the KLIPY credit alone on the right. Tapping search opens the field above the keys.
        LinearLayout gifTopBar = new LinearLayout(this);
        gifTopBarView = gifTopBar;
        gifTopBar.setOrientation(LinearLayout.HORIZONTAL);
        gifTopBar.setGravity(Gravity.CENTER_VERTICAL);
        gifTopBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        gifTopBar.setBackgroundColor(emojiBarC());
        gifTopBar.setPadding(dp(8), dp(5), dp(12), dp(5));
        gifSearchRow.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)));
        gifSearchRow.setMinimumWidth(dp(56));
        gifSearchRow.setGravity(Gravity.CENTER);

        // Kept only as the holder of the current query text (not shown).
        gifSearchBox = new TextView(this);

        gifSearchIconView = new ModernIconView(this, ModernIconView.ICON_SEARCH, labelC(), Color.TRANSPARENT);
        gifSearchIconView.setStyle(0.9f, 2.1f);
        LinearLayout.LayoutParams lpIc = new LinearLayout.LayoutParams(dp(28), dp(28));
        lpIc.setMargins(dp(14), 0, dp(14), 0);
        gifSearchIconView.setLayoutParams(lpIc);
        gifKlipyPillLabel = new TextView(this);
        gifKlipyPillLabel.setText(gifProviderLabel());
        gifKlipyPillLabel.setTextColor((labelC() & 0x00FFFFFF) | 0xE6000000);
        gifKlipyPillLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        gifKlipyPillLabel.setSingleLine(true);
        LinearLayout.LayoutParams lpKl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gifKlipyPillLabel.setLayoutParams(lpKl);
        View gifKlipyCredit = buildKlipyCredit();
        gifBarKlipyCredit = (LinearLayout) gifKlipyCredit;
        gifBarKlipyCredit.getChildAt(1).getLayoutParams().height = dp(11);
        setKlipyCreditPrefix();
        gifSearchRow.addView(gifSearchIconView);
        gifSearchRow.setOnClickListener(v -> {
            soundController.playKeyClick();
            emojiSearchMode = false;
            stickerMakeMode = false;
            klipyStickerSearchMode = false;
            applySearchBarMode();
            openGifSearchKeyboard();
        });

        gifSearchClearBtn = new TextView(this);
        gifSearchClearBtn.setText("✕");
        gifSearchClearBtn.setTextColor(labelC());
        gifSearchClearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        gifSearchClearBtn.setGravity(Gravity.CENTER);
        gifSearchClearBtn.setPadding(dp(4), 0, dp(12), 0);
        gifSearchClearBtn.setVisibility(View.GONE);
        gifSearchClearBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            showGifTab(GIF_TAB_TRENDING);
        });
        gifSearchRow.addView(gifSearchClearBtn);
        LinearLayout.LayoutParams lpGifBack = new LinearLayout.LayoutParams(dp(34), dp(34));
        lpGifBack.rightMargin = dp(PANEL_BACK_GAP_DP);
        gifTopBar.addView(panelBackButton(), lpGifBack);
        gifTopBar.addView(gifSearchRow);
        // The recent tab and the common searches between search and the KLIPY credit, in the
        // same bar, as the :-) tab keeps its tabs in its one top bar.
        gifTopBar.addView(buildGifTabRow());
        LinearLayout.LayoutParams lpCredit = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpCredit.leftMargin = dp(8);
        gifTopBar.addView(gifKlipyCredit, lpCredit);
        gifCol.addView(gifTopBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        gifStatusText = new TextView(this);
        gifStatusText.setGravity(Gravity.CENTER);
        gifStatusText.setTextColor(subC());
        gifStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        gifStatusText.setPadding(dp(16), dp(24), dp(16), dp(16));
        gifStatusText.setVisibility(View.GONE);
        gifCol.addView(gifStatusText);

        gifScroll = new ScrollView(this);
        gifScroll.setVerticalScrollBarEnabled(false);
        gifScroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        gifGrid = new LinearLayout(this);
        // A new, empty grid (as after the screen turns): the next open loads it again.
        gifLastQuery = null;
        gifGrid.setOrientation(LinearLayout.VERTICAL);
        gifGrid.setPadding(dp(2), dp(4), dp(2), dp(56));
        // New tiles (a tab, a search, a further page) get their pictures once they have a place.
        gifGrid.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> loadNearTiles(gifScroll));
        gifScroll.addView(gifGrid);
        gifCol.addView(gifScroll);

        gifPanel.addView(gifCol);
        // The KLIPY credit sits on the right of the GIF tab's top bar.
        buildGifAttributionBar();
        emojiBody.addView(gifPanel);
        emojiBody.addView(buildKaomojiPanel());
        emojiBody.addView(buildStickerPanel());
        emojiBarView = buildEmojiBottomBar();
        emojiBody.addView(emojiBarView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round(43.5f * getResources().getDisplayMetrics().density), Gravity.BOTTOM));
        gifScroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> {
            slideEmojiBar(v, sy - oy);
            loadNearTiles(gifScroll);
            if (nearScrollEnd(gifScroll)) loadMoreGifs();
        });
        selectEmojiBarTab(false);

        LinearLayout kaomojiBar = new LinearLayout(this);
        kaomojiBar.setOrientation(LinearLayout.HORIZONTAL);
        kaomojiBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        kaomojiBar.setGravity(Gravity.CENTER_VERTICAL);
        kaomojiBar.setBackgroundColor(sugBarC());
        kaomojiBar.setClickable(true);
        int kaomojiEdge = keyboardView != null ? Math.round(keyboardView.getBottomRowEdgeInsetPx(getResources().getDisplayMetrics().widthPixels)) : 0;
        kaomojiBar.setPadding(kaomojiEdge + dp(6), 0, kaomojiEdge + dp(6), 0);
        TextView kaomojiAbc = new TextView(this);
        kaomojiAbc.setText(keyboardView == null ? "أبجد" : lettersKeyLabel(keyboardView.isArabic()));
        kaomojiAbc.setTextColor(labelC());
        kaomojiAbc.setTypeface(Typeface.DEFAULT_BOLD);
        kaomojiAbc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f);
        kaomojiAbc.setGravity(Gravity.CENTER);
        kaomojiAbc.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });
        kaomojiAbcBackLabel = kaomojiAbc;
        kaomojiBar.addView(kaomojiAbc, new LinearLayout.LayoutParams(dp(60), dp(40)));
        kaomojiBar.addView(new View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        ModernIconView kaomojiDel = new ModernIconView(this, ModernIconView.ICON_BACKSPACE, labelC(), Color.TRANSPARENT);
        kaomojiDel.setStyle(1.02f, 1.7f);
        kaomojiDel.setContentDescription("Delete");
        kaomojiDel.setOnClickListener(v -> {
            soundController.playBackspaceClick();
            onBackspaceSingle();
        });
        kaomojiBar.addView(kaomojiDel, new LinearLayout.LayoutParams(dp(60), dp(40)));
        boolean isNeoRtl = keyboardView == null || keyboardView.isRtlScript();
        boolean isNeoRgb = keyboardView != null && keyboardView.isNeoRgbLedTheme();
        int kaomojiAccent = isNeoRgb ? neoDrawerAccentC(0xFF) : Color.parseColor("#2563EB");
        kaomojiController = new BkeyKaomojiPanel.Controller(
                this,
                keyboardPrefs,
                labelC(),
                subC(),
                pillC(),
                kaomojiAccent,
                isNeoRgb,
                isNeoRtl,
                kaomojiBar,
                new BkeyKaomojiPanel.Callback() {
                    @Override public void onItemSelected(String item) {
                        InputConnection ic = getCurrentInputConnection();
                        if (ic != null) {
                            finishBanglaComposing();
                            ic.commitText(item, 1);
                        }
                        soundController.playKeyClick();
                        if (kaomojiController != null) kaomojiController.refresh(BlackBerryImeService.this);
                    }
                    @Override public void onBackToKeyboard() {
                        soundController.playKeyClick();
                        showKeyboardMain();
                    }
                    @Override public void onBackspace() {
                        soundController.playBackspaceClick();
                        onBackspaceSingle();
                    }
                });
        container.addView(kaomojiController.root);
        // The emoji themselves are made when the window first opens, not with the keyboard.
        return container;
    }

    /** What the emoji sections were built with (their size and color); built again when it changes. */
    private String emojiSectionsBuiltFor;

    private void rebuildEmojiSections() {
        if (emojiSectionsHost == null) return;
        String[] catTitles = emojiCatTitles();
        String look = emojiGridCols + "/" + emojiGridCellW + "/" + keyboardPrefs.getEmojiSizeSp() + "/" + subC();
        // There are too many emoji to make again at every opening: the page is kept, and only
        // the recent ones and the titles (they follow the language) are refreshed.
        if (emojiSectionsHost.getChildCount() == 0 || !look.equals(emojiSectionsBuiltFor)) {
            emojiSectionsHost.removeAllViews();
            emojiSectionHeaders.clear();
            for (int c = 0; c < catTitles.length; c++) {
                TextView title = new TextView(this);
                title.setTextColor(subC());
                title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                title.setTypeface(Typeface.DEFAULT_BOLD);
                title.setPadding(dp(8), dp(10), dp(8), dp(4));
                emojiSectionsHost.addView(title);
                emojiSectionHeaders.add(title);

                GridLayout grid = new GridLayout(this);
                grid.setColumnCount(emojiGridCols);
                if (c == 0) emojiRecentGrid = grid;
                else fillEmojiGrid(grid, EmojiGlyphs.shown(EMOJI_CATEGORIES[c]), false);
                emojiSectionsHost.addView(grid);
                if (c == 0) {
                    TextView empty = new TextView(this);
                    empty.setTextColor(subC());
                    empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    empty.setGravity(Gravity.CENTER);
                    empty.setPadding(dp(8), dp(18), dp(8), dp(22));
                    emojiRecentEmptyText = empty;
                    emojiSectionsHost.addView(empty);
                }
            }
            emojiSectionsBuiltFor = look;
        }
        for (int c = 1; c < catTitles.length; c++) ((TextView) emojiSectionHeaders.get(c)).setText(catTitles[c]);
        boolean frequentMode = keyboardPrefs != null && keyboardPrefs.isFrequentlyUsedEmojisEnabled();
        emojiRecentEmptyText.setText(frequentMode
                ? uiText("لا توجد إيموجي متكررة بعد", "No frequently used emojis yet", "Aún no hay emojis frecuentes")
                : uiText("لا توجد إيموجي مستخدمة حديثاً", "No recent emojis yet", "Aún no hay emojis recientes"));
        fillEmojiGrid(emojiRecentGrid, keyboardPrefs.getDisplayRecentEmojis(), true);
        applyRecentEmojiVisibility();
        updateEmojiTabHighlight(firstEmojiTab());
    }

    /** Empty "Recently used" / "Frequently used": the section stays (its clock tab scrolls to it) and shows a short message. */
    private void applyRecentEmojiVisibility() {
        boolean frequentMode = keyboardPrefs != null && keyboardPrefs.isFrequentlyUsedEmojisEnabled();
        boolean has = !keyboardPrefs.getDisplayRecentEmojis().isEmpty();
        if (!emojiSectionHeaders.isEmpty() && emojiSectionHeaders.get(0) instanceof TextView) {
            String title = frequentMode
                    ? uiText("الأكثر استخداماً", "Frequently used", "Usados con frecuencia")
                    : emojiCatTitles()[0];
            if (has) title += uiText("  •  اضغط مطولاً على أي رمز لحذفه",
                    "  •  Long-press any emoji to delete it",
                    "  •  Mantén pulsado un emoji para eliminarlo");
            ((TextView) emojiSectionHeaders.get(0)).setText(title);
        }
        if (emojiRecentGrid != null) emojiRecentGrid.setVisibility(has ? View.VISIBLE : View.GONE);
        if (emojiRecentEmptyText != null) emojiRecentEmptyText.setVisibility(has ? View.GONE : View.VISIBLE);
    }

    /** Opens at the top; with nothing recent it starts at Smileys, the empty section sits just above. */
    private void scrollEmojiToStart() {
        if (emojiScroll == null) return;
        // Opening the page isn't the user scrolling: the bar stays in view until they scroll.
        emojiBarFollowsScroll = false;
        emojiScroll.scrollTo(0, 0);
        if (!keyboardPrefs.getDisplayRecentEmojis().isEmpty() || emojiSectionHeaders.size() < 2) return;
        final View faces = emojiSectionHeaders.get(1);
        final ViewTreeObserver vto = emojiScroll.getViewTreeObserver();
        vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                ViewTreeObserver live = emojiScroll.getViewTreeObserver();
                if (live.isAlive()) live.removeOnPreDrawListener(this);
                int y = faces.getTop();
                if (y > 0 && emojiScroll.getScrollY() != y) {
                    emojiScroll.scrollTo(0, y);
                    emojiScroll.fling(0);
                    return false;
                }
                return true;
            }
        });
    }

    private android.animation.ValueAnimator smileyRoll;

    /** The smiley in the bottom bar rolls into place like a ball when the emoji window opens. */
    private void rollSmileyTab() {
        if (!(emojiBarEmojiTab instanceof ModernIconView)) return;
        final ModernIconView smile = (ModernIconView) emojiBarEmojiTab;
        final float distance = dp(48);
        final float dir = smile.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? 1f : -1f;
        // Turns as far as a ball of the icon's size would roll over that distance.
        final float turn = (float) (distance / (2 * Math.PI * dp(10)) * 360.0);
        if (smileyRoll != null) smileyRoll.cancel();
        smileyRoll = android.animation.ValueAnimator.ofFloat(1f, 0f);
        smileyRoll.setDuration(520);
        smileyRoll.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
        smileyRoll.addUpdateListener(a -> {
            float left = (Float) a.getAnimatedValue();
            smile.setIconRoll(dir * distance * left, dir * turn * left);
        });
        smile.setIconRoll(dir * distance, dir * turn);
        smileyRoll.start();
    }

    private int firstEmojiTab() {
        return keyboardPrefs.getDisplayRecentEmojis().isEmpty() && emojiTabViews.size() > 1 ? 1 : 0;
    }

    private void fillEmojiGrid(final GridLayout grid, List<String> emojis, final boolean recent) {
        grid.removeAllViews();
        int cellW = emojiGridCellW > 0 ? emojiGridCellW
                : Math.max(dp(38), (getResources().getDisplayMetrics().widthPixels - dp(20)) / 8);
        final android.graphics.Paint markPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        markPaint.setColor(subC());
        final android.graphics.Path markPath = new android.graphics.Path();
        for (final String em : emojis) {
            final boolean toned = !recent && supportsSkinTone(em) && EmojiGlyphs.canDraw(withSkinTone(em, SKIN_MEDIUM));
            TextView tv = !toned ? new TextView(this) : new TextView(this) {
                @Override protected void onDraw(android.graphics.Canvas canvas) {
                    super.onDraw(canvas);
                    // Tiny corner triangle: this emoji has skin tones (long-press).
                    float s = dp(6), r = getWidth() - dp(5), b = getHeight() - dp(5);
                    markPath.reset();
                    markPath.moveTo(r, b - s);
                    markPath.lineTo(r, b);
                    markPath.lineTo(r - s, b);
                    markPath.close();
                    canvas.drawPath(markPath, markPaint);
                }
            };
            tv.setText(em);
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, keyboardPrefs.getEmojiSizeSp());
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = cellW;
            lp.height = dp(Math.max(42, Math.round(keyboardPrefs.getEmojiSizeSp()) + 19));
            tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) {
                    finishBanglaComposing();
                    ic.commitText(em, 1);
                }
                soundController.playKeyClick();
                keyboardPrefs.recordUsedEmoji(em);
                refreshQuickEmojiStrip();
            });
            if (recent) {
                tv.setOnLongClickListener(v -> {
                    keyboardPrefs.removeRecentEmoji(em);
                    soundController.playKeyClick();
                    fillEmojiGrid(grid, keyboardPrefs.getDisplayRecentEmojis(), true);
                    applyRecentEmojiVisibility();
                    return true;
                });
            } else if (toned) {
                tv.setOnLongClickListener(v -> {
                    showSkinTonePopup(tv, em);
                    return true;
                });
            }
            grid.addView(tv);
        }
    }

    // ---- Skin tones: long-press an emoji that has tones to pick medium (wheat) or dark.
    private static final int[][] SKIN_BASES = {
        {0x261D,0x261D},{0x26F9,0x26F9},{0x270A,0x270D},{0x1F385,0x1F385},{0x1F3C2,0x1F3C4},
        {0x1F3C7,0x1F3C7},{0x1F3CA,0x1F3CC},{0x1F442,0x1F443},{0x1F446,0x1F450},{0x1F466,0x1F469},
        {0x1F46B,0x1F46E},{0x1F470,0x1F478},{0x1F47C,0x1F47C},{0x1F481,0x1F483},{0x1F485,0x1F487},
        {0x1F4AA,0x1F4AA},{0x1F574,0x1F575},{0x1F57A,0x1F57A},{0x1F590,0x1F590},{0x1F595,0x1F596},
        {0x1F645,0x1F647},{0x1F64B,0x1F64F},{0x1F6A3,0x1F6A3},{0x1F6B4,0x1F6B6},{0x1F6C0,0x1F6C0},
        {0x1F6CC,0x1F6CC},{0x1F90C,0x1F90C},{0x1F90F,0x1F90F},{0x1F918,0x1F91F},{0x1F926,0x1F926},
        {0x1F930,0x1F939},{0x1F93C,0x1F93E},{0x1F977,0x1F977},{0x1F9B5,0x1F9B6},{0x1F9B8,0x1F9B9},
        {0x1F9BB,0x1F9BB},{0x1F9CD,0x1F9CF},{0x1F9D1,0x1F9DD},{0x1FAC3,0x1FAC5},{0x1FAF0,0x1FAF8}
    };
    private static final int SKIN_MEDIUM = 0x1F3FD; // wheat
    private static final int SKIN_DARK = 0x1F3FF;

    private static boolean isSkinBase(int cp) {
        for (int[] r : SKIN_BASES) if (cp >= r[0] && cp <= r[1]) return true;
        return false;
    }

    private static boolean supportsSkinTone(String em) {
        if (em == null || em.isEmpty()) return false;
        int i = 0;
        while (i < em.length()) {
            int cp = em.codePointAt(i);
            if (cp >= 0x1F3FB && cp <= 0x1F3FF) return false; // already toned
            i += Character.charCount(cp);
        }
        return isSkinBase(em.codePointAt(0));
    }

    private static String withSkinTone(String em, int tone) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < em.length()) {
            int cp = em.codePointAt(i);
            i += Character.charCount(cp);
            sb.appendCodePoint(cp);
            // The clasped hands inside "people holding hands" take no tone of their own.
            boolean joined = cp == 0x1F91D && sb.length() > 2 && sb.charAt(sb.length() - 3) == 0x200D;
            if (isSkinBase(cp) && !joined) {
                if (i < em.length() && em.charAt(i) == 0xFE0F) i++; // drop the variation selector
                sb.appendCodePoint(tone);
            }
        }
        return sb.toString();
    }

    private void showSkinTonePopup(final View anchor, final String em) {
        try {
            final android.widget.PopupWindow[] pw = new android.widget.PopupWindow[1];
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.HORIZONTAL);
            box.setPadding(dp(6), dp(4), dp(6), dp(4));
            box.setBackground(roundedBg(pressedC(), 16));
            String[] options = {em, withSkinTone(em, SKIN_MEDIUM), withSkinTone(em, SKIN_DARK)};
            final int[] tones = {0, SKIN_MEDIUM, SKIN_DARK};
            for (int oi = 0; oi < options.length; oi++) {
                final String opt = options[oi];
                final int optTone = tones[oi];
                TextView t = new TextView(this);
                t.setText(opt);
                t.setGravity(Gravity.CENTER);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
                t.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
                t.setOnClickListener(v -> {
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) {
                        finishBanglaComposing();
                        ic.commitText(opt, 1);
                    }
                    soundController.playKeyClick();
                    keyboardPrefs.recordUsedEmoji(opt);
                    keyboardPrefs.setEmojiSkinTone(optTone);
                    if (pw[0] != null) pw[0].dismiss();
                });
                box.addView(t);
            }
            int w = dp(48) * 3 + dp(12), h = dp(56);
            pw[0] = new android.widget.PopupWindow(box, w, h, false);
            pw[0].setOutsideTouchable(true);
            pw[0].setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            pw[0].setElevation(dp(8));
            pw[0].showAsDropDown(anchor, (anchor.getWidth() - w) / 2, -(anchor.getHeight() + h));
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "showSkinTonePopup()", e);
        }
    }

    /** Back to a category after the page was made again, in the frame that first shows it. */
    private void scrollEmojiToSectionOnceLaidOut(final int index) {
        if (emojiScroll == null || index >= emojiSectionHeaders.size()) return;
        updateEmojiTabHighlight(index);
        final View header = emojiSectionHeaders.get(index);
        emojiScroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                ViewTreeObserver live = emojiScroll.getViewTreeObserver();
                if (live.isAlive()) live.removeOnPreDrawListener(this);
                emojiScroll.scrollTo(0, header.getTop());
                return true;
            }
        });
    }

    private void scrollToEmojiSection(int index) {
        if (gifPanelShown) hideGifPanel();
        if (kaomojiPanelShown) hideKaomojiPanel();
        if (emojiScroll == null || index < 0 || index >= emojiSectionHeaders.size()) return;
        updateEmojiTabHighlight(index);
        emojiBarFollowsScroll = false;
        showEmojiBar();
        emojiScroll.smoothScrollTo(0, emojiSectionHeaders.get(index).getTop());
    }

    private String gifProviderLabel() {
        return KlipyClient.isUsingKlipy()
                ? uiText("مقدَّم من KLIPY", "Powered by KLIPY", "Ofrecido por KLIPY")
                : uiText("GIF مجانية • ويكيميديا", "Free GIFs", "GIFs gratis");
    }

    private String gifSearchHintText() {
        return KlipyClient.isUsingKlipy()
                ? uiText("ابحث في KLIPY...", "Search KLIPY...", "Buscar en KLIPY...")
                : uiText("ابحث عن GIF...", "Search GIFs...", "Buscar GIFs...");
    }

    private View buildGifAttributionBar() {
        boolean arabic = keyboardView == null || keyboardView.isRtlScript();

        LinearLayout bar = new LinearLayout(this);
        gifAttributionBar = bar;
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL | (arabic ? Gravity.RIGHT : Gravity.LEFT));
        // ~25% transparent so GIFs scroll visibly behind it; the label stays fully readable.
        bar.setBackground(new android.graphics.drawable.ColorDrawable((emojiBarC() & 0x00FFFFFF) | 0xBF000000));
        bar.setPadding(dp(10), 0, dp(10), 0);

        TextView label = new TextView(this);
        gifAttributionLabel = label;
        label.setText(gifProviderLabel());
        label.setTextColor((labelC() & 0x00FFFFFF) | 0xF2000000);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        label.setPadding(dp(6), 0, dp(6), 0);
        label.setIncludeFontPadding(false);
        bar.addView(label);

        return bar;
    }

    private void updateGifAttributionBar() {
        if (gifAttributionBar != null && gifAttributionLabel != null) {
            boolean arabic = keyboardView == null || keyboardView.isRtlScript();
            gifAttributionBar.setGravity(Gravity.CENTER_VERTICAL | (arabic ? Gravity.RIGHT : Gravity.LEFT));
            gifAttributionLabel.setText(gifProviderLabel());
        }
        if (gifKlipyPillLabel != null) gifKlipyPillLabel.setText(gifProviderLabel());
        setKlipyCreditPrefix();
    }

    /** KLIPY's credit as their logo lays it out: the words in small type on the baseline of the
     *  logo, before or after it as the language puts them ("POWERED BY KLIPY", "KLIPY द्वारा संचालित"). */
    private View buildKlipyCredit() {
        LinearLayout credit = new LinearLayout(this);
        credit.setOrientation(LinearLayout.HORIZONTAL);
        credit.setBaselineAligned(true);
        credit.setGravity(Gravity.CENTER_VERTICAL);
        TextView before = klipyCreditWords();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_klipy_logo);
        logo.setAdjustViewBounds(true);
        logo.setBaselineAlignBottom(true);
        TextView after = klipyCreditWords();
        credit.addView(before);
        credit.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(13)));
        credit.addView(after);
        klipyCredits.add(credit);
        setKlipyCreditPrefix();
        tintKlipyCredit();
        return credit;
    }

    private TextView klipyCreditWords() {
        TextView t = new TextView(this);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setSingleLine(true);
        return t;
    }

    /** The credit's words: "Powered by" in English for every language, as GIF services give
     *  their marks, in small capitals before KLIPY's logo. */
    private LinearLayout gifBarKlipyCredit;

    private void setKlipyCreditPrefix() {
        for (LinearLayout credit : klipyCredits) {
            float scale = credit == gifBarKlipyCredit ? 11f / 13f : 1f;
            credit.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            for (int n = 0; n < 2; n++) {
                TextView t = (TextView) credit.getChildAt(n == 0 ? 0 : 2);
                String text = n == 0 ? "POWERED BY" : "";
                t.setText(text);
                t.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 6.5f * scale);
                t.setLetterSpacing(0.04f);
                t.setIncludeFontPadding(false);
                t.setPaddingRelative(0, 0, n == 0 ? dp(3) : 0, 0);
            }
        }
    }

    private void tintKlipyCredit() {
        int c = (labelC() & 0x00FFFFFF) | 0xE6000000;
        for (LinearLayout credit : klipyCredits) {
            ((TextView) credit.getChildAt(0)).setTextColor(c);
            ((ImageView) credit.getChildAt(1)).setColorFilter(c, android.graphics.PorterDuff.Mode.SRC_IN);
            ((TextView) credit.getChildAt(2)).setTextColor(c);
        }
    }

    private View emojiBarView;
    private View emojiBarEmojiTab;
    private int emojiBarScrollAcc = 0;

    /** Gboard-style bar under the emoji and GIF pages: letters, the emoji and GIF tabs, delete. */
    private LinearLayout buildEmojiBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(emojiBarC());
        bar.setClickable(true);
        int edge = keyboardView != null ? Math.round(keyboardView.getBottomRowEdgeInsetPx(getResources().getDisplayMetrics().widthPixels)) : 0;
        bar.setPadding(edge + dp(6), 0, edge + dp(6), 0);

        TextView abc = new TextView(this);
        abc.setText(keyboardView == null ? "أبجد" : lettersKeyLabel(keyboardView.isArabic()));
        abc.setTextColor(labelC());
        abc.setTypeface(Typeface.DEFAULT_BOLD);
        abc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f);
        abc.setGravity(Gravity.CENTER);
        abc.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });
        emojiAbcBackLabel = abc;
        bar.addView(abc, new LinearLayout.LayoutParams(dp(60), dp(40)));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER);
        tabs.setClipChildren(false);   // the smiley rolls in from beside its tab
        bar.addView(tabs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        ModernIconView emojiTab = new ModernIconView(this, ModernIconView.ICON_EMOJI_SMILE, labelC(), Color.TRANSPARENT);
        emojiTab.setStyle(0.95f, 1.7f);
        emojiTab.setContentDescription("Emoji");
        emojiTab.setOnClickListener(v -> {
            soundController.playKeyClick();
            hideGifPanel();
            hideKaomojiPanel();
            hideStickerPanel();
        });
        emojiBarEmojiTab = emojiTab;
        LinearLayout.LayoutParams lpTab = new LinearLayout.LayoutParams(dp(EMOJI_TAB_W_DP), dp(EMOJI_TAB_H_DP));
        lpTab.leftMargin = dp(EMOJI_TAB_MARGIN_DP);
        lpTab.rightMargin = dp(EMOJI_TAB_MARGIN_DP);
        tabs.addView(emojiTab, lpTab);

        // GIF needs the internet, which bkey Plus and the Google Play build have, so the tab
        // exists only there.
        if (BuildConfig.GIF_ENABLED) {
            TextView gifTab = new TextView(this);
            gifTab.setText("GIF");
            gifTab.setGravity(Gravity.CENTER);
            gifTab.setIncludeFontPadding(false);
            gifTab.setTextColor(labelC());
            gifTab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            gifTab.setTypeface(Typeface.DEFAULT_BOLD);
            gifTabView = gifTab;
            gifTab.setOnClickListener(v -> {
                soundController.playKeyClick();
                if (!editorAcceptsGif()) {
                    showKbToast(uiText("هذا التطبيق لا يتيح إرسال GIF هنا",
                            "This app doesn't allow sending GIFs here",
                            "Esta aplicación no permite enviar GIF aquí"));
                    return;
                }
                showGifPanel();
            });
            LinearLayout.LayoutParams lpGif = new LinearLayout.LayoutParams(dp(EMOJI_TAB_W_DP), dp(EMOJI_TAB_H_DP));
            lpGif.leftMargin = dp(EMOJI_TAB_MARGIN_DP);
            lpGif.rightMargin = dp(EMOJI_TAB_MARGIN_DP);
            tabs.addView(gifTab, lpGif);
            if (!keyboardPrefs.isGifTabEnabled()) gifTab.setVisibility(View.GONE);
        }

        // Word stickers are drawn on the phone, so every build has this tab.
        ModernIconView stickerTab = new ModernIconView(this, ModernIconView.ICON_STICKER, labelC(), Color.TRANSPARENT);
        // The sticker symbol fills less of its square than the smiley, so it's drawn a bit
        // larger to look the same size as the emoji tab.
        stickerTab.setStyle(1.05f, 1.7f);
        stickerTab.setContentDescription("Stickers");
        stickerTabView = stickerTab;
        stickerTab.setOnClickListener(v -> {
            soundController.playKeyClick();
            // Grey where the app takes no images, and it says so instead of opening, as GIF does.
            if (stickerMime() == null) {
                showKbToast(uiText("هذا التطبيق لا يتيح إرسال الملصقات هنا",
                        "This app doesn't allow sending stickers here",
                        "Esta aplicación no permite enviar stickers aquí"));
                return;
            }
            showStickerPanel();
        });
        LinearLayout.LayoutParams lpSticker = new LinearLayout.LayoutParams(dp(EMOJI_TAB_W_DP), dp(EMOJI_TAB_H_DP));
        lpSticker.leftMargin = dp(EMOJI_TAB_MARGIN_DP);
        lpSticker.rightMargin = dp(EMOJI_TAB_MARGIN_DP);
        tabs.addView(stickerTab, lpSticker);
        if (!keyboardPrefs.isStickerTabEnabled()) stickerTab.setVisibility(View.GONE);

        // Text faces work offline, so every build has this tab.
        TextView kaoTab = new TextView(this);
        kaoTab.setText(":-)");
        kaoTab.setGravity(Gravity.CENTER);
        kaoTab.setIncludeFontPadding(false);
        kaoTab.setTextColor(labelC());
        kaoTab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        kaoTab.setTypeface(Typeface.DEFAULT_BOLD);
        kaoTab.setContentDescription("Kaomoji");
        kaomojiTabView = kaoTab;
        kaoTab.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKaomojiPanel();
        });
        LinearLayout.LayoutParams lpKao = new LinearLayout.LayoutParams(dp(EMOJI_TAB_W_DP), dp(EMOJI_TAB_H_DP));
        lpKao.leftMargin = dp(EMOJI_TAB_MARGIN_DP);
        lpKao.rightMargin = dp(EMOJI_TAB_MARGIN_DP);
        tabs.addView(kaoTab, lpKao);

        ModernIconView del = new ModernIconView(this, ModernIconView.ICON_BACKSPACE, labelC(), Color.TRANSPARENT);
        del.setStyle(1.02f, 1.7f);
        del.setContentDescription("Delete");
        del.setOnClickListener(v -> {
            soundController.playKeyClick();
            onBackspaceSingle();
        });
        bar.addView(del, new LinearLayout.LayoutParams(dp(60), dp(40)));
        return bar;
    }

    private static final int BAR_TAB_EMOJI = 0, BAR_TAB_GIF = 1, BAR_TAB_KAOMOJI = 2, BAR_TAB_STICKER = 3;

    private void selectEmojiBarTab(boolean gif) {
        selectEmojiBarTab(gif ? BAR_TAB_GIF : BAR_TAB_EMOJI);
    }

    /** Marks the emoji, GIF or :-) tab; GIF stays grey where the app takes no GIFs. */
    private void selectEmojiBarTab(int which) {
        if (emojiBarEmojiTab != null) {
            emojiBarEmojiTab.setBackground(which == BAR_TAB_EMOJI ? roundedBg(pressedC(), 12) : null);
            emojiBarEmojiTab.setAlpha(which == BAR_TAB_EMOJI ? 1f : 0.7f);
        }
        if (gifTabView != null) {
            gifTabView.setBackground(which == BAR_TAB_GIF ? roundedBg(pressedC(), 12) : null);
            gifTabView.setAlpha(which == BAR_TAB_GIF ? 1f : (editorAcceptsGif() ? 0.7f : 0.3f));
        }
        if (kaomojiTabView != null) {
            kaomojiTabView.setBackground(which == BAR_TAB_KAOMOJI ? roundedBg(pressedC(), 12) : null);
            kaomojiTabView.setAlpha(which == BAR_TAB_KAOMOJI ? 1f : 0.7f);
        }
        if (stickerTabView != null) {
            stickerTabView.setBackground(which == BAR_TAB_STICKER ? roundedBg(pressedC(), 12) : null);
            stickerTabView.setAlpha(which == BAR_TAB_STICKER ? 1f : (stickerMime() != null ? 0.7f : 0.3f));
        }
    }

    private boolean emojiBarHidden = false;
    /** Only the user's own scrolling moves the bar, not a jump to a category. */
    private boolean emojiBarFollowsScroll = false;

    /** The bottom bar slides away while the page scrolls down and comes back on the way up; it
     *  always comes back at the top or the end of the page, so it can never stay out of reach.
     *  Only a change of direction starts an animation, so a fling can't leave it half way. */
    private void slideEmojiBar(View scroller, int dy) {
        if (emojiBarView == null || dy == 0) return;
        if (!scroller.canScrollVertically(-1) || !scroller.canScrollVertically(1)) {
            setEmojiBarHidden(false);
            return;
        }
        emojiBarScrollAcc = (emojiBarScrollAcc > 0) == (dy > 0) ? emojiBarScrollAcc + dy : dy;
        if (Math.abs(emojiBarScrollAcc) < dp(16)) return;
        setEmojiBarHidden(emojiBarScrollAcc > 0);
    }

    private void setEmojiBarHidden(boolean hide) {
        if (hide == emojiBarHidden) return;
        emojiBarHidden = hide;
        emojiBarView.animate().cancel();
        emojiBarView.animate().translationY(hide ? emojiBarView.getHeight() : 0f).setDuration(180)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    private void showEmojiBar() {
        if (emojiBarView == null) return;
        emojiBarView.animate().cancel();
        emojiBarView.setTranslationY(0f);
        emojiBarHidden = false;
        emojiBarScrollAcc = 0;
    }

    private void showGifPanel() {
        if (gifPanel == null) return;
        if (kaomojiPanelShown) hideKaomojiPanel();
        hideStickerPanel();
        gifPanelShown = true;
        showEmojiBar();
        if (emojiContentFrameView != null) emojiContentFrameView.setVisibility(View.GONE);
        // As on Gboard and the :-) tab: the GIF tab has its own search, so the emoji tab row goes.
        if (emojiHeaderRow != null) emojiHeaderRow.setVisibility(View.GONE);
        gifPanel.setVisibility(View.VISIBLE);

        if (gifTabView != null) {
            gifTabView.setAlpha(1.0f);
            gifTabView.setBackground(activeDrawerTabBg());
        }
        if (kaomojiTabView != null) {
            kaomojiTabView.setAlpha(0.60f);
            kaomojiTabView.setBackgroundColor(Color.TRANSPARENT);
        }
        for (View t : emojiTabViews) {
            t.setAlpha(0.60f);
            t.setBackgroundColor(Color.TRANSPARENT);
        }
        selectEmojiBarTab(true);
        String activeLangCode = keyboardView != null ? keyboardView.getActiveLanguageCode() : KeyboardPreferences.LANG_EN;
        for (int i = 0; i < gifTabViews.size(); i++) {
            String[] w = GIF_TAB_WORDS[i];
            gifTabViews.get(i).setText(uiText(w[0], w[1], w[2]));
        }
        refreshGifTabColors();
        if (gifLastQuery == null) {
            // As the emoji and :-) tabs: open on the recent GIFs when there are any.
            showGifTab(keyboardPrefs.getRecentGifs().isEmpty() ? GIF_TAB_TRENDING : GIF_TAB_RECENT);
        } else if (gifTab != GIF_TAB_RECENT && !gifLastLoadedLangCode.equals(activeLangCode)) {
            loadGifResults(gifLastQuery.isEmpty(), gifLastQuery);
        } else if (gifFilledWidth != gifGridWidth()) {
            refillGifPage();   // one-handed mode was turned on or off since
        }
    }

    /** The width the GIFs shown were laid out for. */
    private int gifFilledWidth;

    /** The same GIF tab or search again, for the panel's new width. */
    private void refillGifPage() {
        if (gifTab == GIF_TAB_RECENT) showGifTab(GIF_TAB_RECENT);
        else if (gifLastQuery != null) loadGifResults(gifLastQuery.isEmpty(), gifLastQuery);
    }

    private void hideGifPanel() {
        if (gifSearchFocused) closeGifSearchKeyboard(false);
        if (!gifPanelShown) return;
        gifPanelShown = false;
        showEmojiBar();
        if (gifPanel != null) gifPanel.setVisibility(View.GONE);
        if (emojiContentFrameView != null && !kaomojiPanelShown) emojiContentFrameView.setVisibility(View.VISIBLE);
        if (gifTabView != null) {
            gifTabView.setAlpha(0.60f);
            gifTabView.setBackgroundColor(Color.TRANSPARENT);
        }
    }

    // ---- :-) tab: text faces by category, like the emoji page but with words for tabs. ----
    private boolean kaomojiShown = false;
    private LinearLayout kaomojiPanel;
    private LinearLayout kaomojiHeader;
    private ModernIconView kaomojiBackBtn;
    private ModernIconView kaomojiRecentTab;
    private final List<TextView> kaomojiCatTabs = new ArrayList<>();
    private HorizontalScrollView kaomojiCatScroll;
    private ScrollView kaomojiScroll;
    private GridLayout kaomojiGrid;
    /** -1 is the recent tab, otherwise an index into Kaomoji.CATEGORIES. */
    private int kaomojiCategory = -1;

    /** The emoji and GIF pages' back-to-keys buttons, coloured with the theme when the window opens. */
    private final List<ModernIconView> panelBackBtns = new ArrayList<>();

    /** A back-to-keys button like the kaomoji page's, for the top-left corner of a page. */
    private ModernIconView panelBackButton() {
        ModernIconView b = new ModernIconView(this, ModernIconView.ICON_BACK_ARROW, labelC(), Color.TRANSPARENT);
        b.setStyle(0.95f, 1.9f);
        b.setContentDescription("Back");
        b.setBackground(roundedBg(panelButtonC(), 12));
        b.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });
        panelBackBtns.add(b);
        return b;
    }

    private View buildKaomojiPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        panel.setVisibility(View.GONE);
        kaomojiPanel = panel;

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), dp(5), dp(8), dp(5));
        kaomojiHeader = header;

        kaomojiBackBtn = new ModernIconView(this, ModernIconView.ICON_BACK_ARROW, labelC(), Color.TRANSPARENT);
        kaomojiBackBtn.setStyle(0.95f, 1.9f);
        kaomojiBackBtn.setContentDescription("Back");
        kaomojiBackBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });
        LinearLayout.LayoutParams lpBack = new LinearLayout.LayoutParams(dp(34), dp(34));
        lpBack.rightMargin = dp(6);
        header.addView(kaomojiBackBtn, lpBack);

        kaomojiRecentTab = new ModernIconView(this, ModernIconView.ICON_CLOCK_RECENT, labelC(), Color.TRANSPARENT);
        kaomojiRecentTab.setStyle(0.66f, 1.7f);
        kaomojiRecentTab.setContentDescription("Recent");
        kaomojiRecentTab.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKaomojiCategory(-1);
        });
        header.addView(kaomojiRecentTab, new LinearLayout.LayoutParams(dp(40), dp(34)));

        kaomojiCatScroll = new HorizontalScrollView(this);
        kaomojiCatScroll.setHorizontalScrollBarEnabled(false);
        kaomojiCatScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout cats = new LinearLayout(this);
        cats.setOrientation(LinearLayout.HORIZONTAL);
        cats.setGravity(Gravity.CENTER_VERTICAL);
        kaomojiCatTabs.clear();
        for (int i = 0; i < Kaomoji.CATEGORIES.length; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(1);
            t.setIncludeFontPadding(false);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            t.setPadding(dp(12), 0, dp(12), 0);
            t.setOnClickListener(v -> {
                soundController.playKeyClick();
                showKaomojiCategory(idx);
            });
            kaomojiCatTabs.add(t);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
            lp.leftMargin = dp(1);
            lp.rightMargin = dp(1);
            cats.addView(t, lp);
        }
        kaomojiCatScroll.addView(cats);
        header.addView(kaomojiCatScroll, new LinearLayout.LayoutParams(0, dp(34), 1f));
        panel.addView(header);

        kaomojiScroll = new ScrollView(this);
        kaomojiScroll.setVerticalScrollBarEnabled(false);
        kaomojiScroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> slideEmojiBar(v, sy - oy));
        kaomojiGrid = new GridLayout(this);
        kaomojiGrid.setColumnCount(4);
        kaomojiGrid.setPadding(dp(6), dp(2), dp(6), dp(56));
        kaomojiScroll.addView(kaomojiGrid);
        panel.addView(kaomojiScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return panel;
    }

    private void showKaomojiPanel() {
        if (kaomojiPanel == null) return;
        if (gifPanelShown) hideGifPanel();
        if (stickerShown) {
            stickerShown = false;
            stickerPanel.setVisibility(View.GONE);
        }
        kaomojiShown = true;
        showEmojiBar();
        if (emojiContentFrameView != null) emojiContentFrameView.setVisibility(View.GONE);
        if (emojiHeaderRow != null) emojiHeaderRow.setVisibility(View.GONE);
        kaomojiPanel.setVisibility(View.VISIBLE);
        selectEmojiBarTab(BAR_TAB_KAOMOJI);

        kaomojiHeader.setBackgroundColor(emojiBarC());
        kaomojiBackBtn.setColors(labelC(), Color.TRANSPARENT);
        kaomojiBackBtn.setBackground(roundedBg(panelButtonC(), 12));
        for (int i = 0; i < kaomojiCatTabs.size(); i++) {
            String en = Kaomoji.CATEGORIES[i];
            kaomojiCatTabs.get(i).setText(uiText(kaomojiArabicName(i), en, kaomojiSpanishName(i)));
        }
        boolean hasRecent = !keyboardPrefs.getRecentKaomoji().isEmpty();
        showKaomojiCategory(hasRecent ? -1 : 0);
    }

    private void hideKaomojiPanel() {
        if (!kaomojiShown) return;
        kaomojiShown = false;
        showEmojiBar();
        if (kaomojiPanel != null) kaomojiPanel.setVisibility(View.GONE);
        if (emojiHeaderRow != null) emojiHeaderRow.setVisibility(View.VISIBLE);
        if (emojiContentFrameView != null) emojiContentFrameView.setVisibility(View.VISIBLE);
        selectEmojiBarTab(BAR_TAB_EMOJI);
    }

    private void showKaomojiCategory(int idx) {
        kaomojiCategory = idx;
        kaomojiRecentTab.setColors(labelC(), Color.TRANSPARENT);
        kaomojiRecentTab.setBackground(idx == -1 ? roundedBg(pressedC(), 12) : null);
        kaomojiRecentTab.setAlpha(idx == -1 ? 1f : 0.7f);
        for (int i = 0; i < kaomojiCatTabs.size(); i++) {
            TextView t = kaomojiCatTabs.get(i);
            boolean on = i == idx;
            t.setTextColor(on ? labelC() : subC());
            t.setBackground(on ? roundedBg(pressedC(), 12) : null);
        }
        if (idx >= 0 && idx < kaomojiCatTabs.size()) {
            final View sel = kaomojiCatTabs.get(idx);
            kaomojiCatScroll.post(() -> kaomojiCatScroll.smoothScrollTo(
                    Math.max(0, sel.getLeft() - (kaomojiCatScroll.getWidth() - sel.getWidth()) / 2), 0));
        }

        List<String> faces = idx < 0 ? keyboardPrefs.getRecentKaomoji() : java.util.Arrays.asList(Kaomoji.FACES[idx]);
        kaomojiGrid.removeAllViews();
        int width = keyboardLayoutWidth();
        int cellW = (width - kaomojiGrid.getPaddingLeft() - kaomojiGrid.getPaddingRight()) / 4;
        float maxSp = 15f, minSp = 9f;
        for (final String face : faces) {
            TextView tv = new TextView(this);
            tv.setText(face);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(1);
            tv.setTextColor(labelC());
            android.graphics.drawable.StateListDrawable press = new android.graphics.drawable.StateListDrawable();
            press.addState(new int[]{android.R.attr.state_pressed}, roundedBg(pressedC(), 12));
            tv.setBackground(press);
            // Long faces shrink to fit their cell instead of being cut off.
            float sp = maxSp;
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
            float avail = cellW - dp(8);
            float w = tv.getPaint().measureText(face);
            if (w > avail) sp = Math.max(minSp, sp * avail / w);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = cellW;
            lp.height = dp(52);
            tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) {
                    finishBanglaComposing();
                    ic.commitText(face, 1);
                }
                soundController.playKeyClick();
                keyboardPrefs.recordUsedKaomoji(face);
            });
            if (idx < 0) {
                // As in the emoji and GIF recents: a long press takes a face out of the list.
                tv.setOnLongClickListener(v -> {
                    keyboardPrefs.removeRecentKaomoji(face);
                    soundController.playKeyClick();
                    int y = kaomojiScroll.getScrollY();
                    boolean empty = keyboardPrefs.getRecentKaomoji().isEmpty();
                    showKaomojiCategory(empty ? 0 : -1);
                    if (!empty) kaomojiScroll.post(() -> kaomojiScroll.scrollTo(0, y));
                    return true;
                });
            }
            kaomojiGrid.addView(tv);
        }
        if (idx < 0 && faces.isEmpty()) {
            // An empty Recent tab says so, as the emoji page does.
            TextView empty = new TextView(this);
            empty.setText(uiText("لا توجد وجوه مستخدمة حديثاً", "No recent kaomoji yet", "Aún no hay kaomojis recientes"));
            empty.setTextColor(subC());
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(8), dp(18), dp(8), dp(22));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(0), GridLayout.spec(0, kaomojiGrid.getColumnCount()));
            lp.width = cellW * kaomojiGrid.getColumnCount();
            empty.setLayoutParams(lp);
            kaomojiGrid.addView(empty);
        }
        kaomojiScroll.scrollTo(0, 0);
        showEmojiBar();
    }

    private static final String[] KAOMOJI_AR = {
        "كلاسيكي", "ابتسامة", "حب", "عناق", "قوة", "حيوانات", "حزن", "غضب", "دهشة", "لا أدري"
    };
    private static final String[] KAOMOJI_ES = {
        "Clásicos", "Sonrisas", "Amor", "Abrazos", "Fuerza", "Animales", "Tristes", "Enojo", "Sorpresa", "Ni idea"
    };

    private String kaomojiArabicName(int i) { return KAOMOJI_AR[i]; }
    private String kaomojiSpanishName(int i) { return KAOMOJI_ES[i]; }

    // ---- Word stickers (drawn on the phone by StickerRenderer, sent as an image) ----
    private boolean stickerShown = false;
    private LinearLayout stickerPanel;
    private LinearLayout stickerHeader;
    private ModernIconView stickerBackBtn;
    private TextView stickerTitle;
    private ModernIconView stickerTitleIcon;
    private ScrollView stickerScroll;
    private GridLayout stickerGrid;
    private ModernIconView stickerTabView;
    private final java.util.concurrent.ExecutorService stickerExec =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    /** Previews drawn for the grid, kept while the language and cell size stay the same. */
    private final java.util.Map<String, Bitmap> stickerPreviews = new java.util.HashMap<>();
    private String stickerPreviewKey = "";

    private View buildStickerPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        panel.setVisibility(View.GONE);
        stickerPanel = panel;

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        // Laid out like the clipboard's: back button, then the icon and title on the left, in every language.
        header.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        header.setPadding(dp(8), dp(5), dp(8), dp(5));
        stickerHeader = header;
        stickerBackBtn = new ModernIconView(this, ModernIconView.ICON_BACK_ARROW, labelC(), Color.TRANSPARENT);
        stickerBackBtn.setStyle(0.95f, 1.9f);
        stickerBackBtn.setContentDescription("Back");
        stickerBackBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });
        LinearLayout.LayoutParams lpBack = new LinearLayout.LayoutParams(dp(34), dp(34));
        // With KLIPY's search next to it, a wider gap so a quick tap doesn't land on the wrong one.
        lpBack.rightMargin = dp(BuildConfig.GIF_ENABLED ? PANEL_BACK_GAP_DP : 10);
        header.addView(stickerBackBtn, lpBack);
        // The stickers icon before the title, sized and dimmed like the clipboard's.
        stickerTitleIcon = new ModernIconView(this, ModernIconView.ICON_STICKER,
                (labelC() & 0x00FFFFFF) | 0xCC000000, Color.TRANSPARENT);
        stickerTitleIcon.setStyle(1f, 1.6f);
        LinearLayout.LayoutParams lpStickerIcon = new LinearLayout.LayoutParams(dp(32), dp(32));
        lpStickerIcon.rightMargin = dp(6);
        header.addView(stickerTitleIcon, lpStickerIcon);
        stickerTitle = new TextView(this);
        stickerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        stickerTitle.setTypeface(Typeface.DEFAULT_BOLD);
        stickerTitle.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        header.addView(stickerTitle, new LinearLayout.LayoutParams(0, dp(34), 1f));
        if (BuildConfig.GIF_ENABLED) {
            // Two sections, switched from the header: KLIPY's stickers on the left, the user's own on the right.
            stickerTitleIcon.setVisibility(View.GONE);
            stickerTitle.setVisibility(View.GONE);
            stickerSegment = new LinearLayout(this);
            stickerSegment.setOrientation(LinearLayout.HORIZONTAL);
            stickerSegment.setPadding(dp(3), dp(3), dp(3), dp(3));
            stickerTabKlipy = klipyStickerTab();
            stickerTabMine = stickerSectionTab(false);
            stickerSegment.addView(stickerTabKlipy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            stickerSegment.addView(stickerTabMine, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            // KLIPY's search sits between the back button and the two sections.
            LinearLayout.LayoutParams lpSearch = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
            lpSearch.rightMargin = dp(8);
            header.addView(buildKlipyStickerSearchPill(), lpSearch);
            header.addView(stickerSegment, new LinearLayout.LayoutParams(0, dp(34), 1f));
        }
        panel.addView(header);
        if (BuildConfig.GIF_ENABLED) panel.addView(buildKlipyStickerSection(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        stickerScroll = new ScrollView(this);
        stickerScroll.setVerticalScrollBarEnabled(false);
        stickerScroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> slideEmojiBar(v, sy - oy));
        stickerGrid = new GridLayout(this);
        stickerGrid.setColumnCount(3);
        stickerGrid.setPadding(dp(6), dp(2), dp(6), dp(56));
        stickerScroll.addView(stickerGrid);
        panel.addView(stickerScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return panel;
    }

    private void showStickerPanel() {
        if (stickerPanel == null) return;
        if (gifPanelShown) hideGifPanel();
        if (kaomojiShown) {
            kaomojiShown = false;
            kaomojiPanel.setVisibility(View.GONE);
        }
        stickerShown = true;
        showEmojiBar();
        if (emojiContentFrameView != null) emojiContentFrameView.setVisibility(View.GONE);
        if (emojiHeaderRow != null) emojiHeaderRow.setVisibility(View.GONE);
        stickerPanel.setVisibility(View.VISIBLE);
        selectEmojiBarTab(BAR_TAB_STICKER);
        stickerHeader.setBackgroundColor(emojiBarC());
        stickerBackBtn.setColors(labelC(), Color.TRANSPARENT);
        stickerBackBtn.setBackground(roundedBg(panelButtonC(), 12));
        stickerTitle.setTextColor(labelC());
        stickerTitleIcon.setColors((labelC() & 0x00FFFFFF) | 0xCC000000, Color.TRANSPARENT);
        stickerTitle.setText(uiText("ملصقات", "Stickers", "Stickers"));
        if (!BuildConfig.GIF_ENABLED) {
            fillStickerGrid();
        } else {
            // On a dark theme the frame keeps the key colour, so the chosen section still shows on it.
            stickerSegment.setBackground(roundedBg(keyboardView != null && keyboardView.isLightTheme() ? panelButtonC() : keyBgC(), 12));
            if (klipyStickerSearchPill != null) klipyStickerSearchPill.setBackground(roundedBg(panelButtonC(), 12));
            if (klipyStickerSearchIcon != null) klipyStickerSearchIcon.setColors(labelC(), Color.TRANSPARENT);
            if (klipyStickerClearBtn != null) klipyStickerClearBtn.setTextColor(labelC());
            if (klipyStickerStatus != null) klipyStickerStatus.setTextColor(subC());
            setStickerSection(stickerKlipySection);
        }
    }

    // ---- KLIPY's stickers (bkey Plus and Google Play) ----

    private LinearLayout stickerSegment;
    private View stickerTabKlipy;
    private TextView stickerTabMine;
    private LinearLayout klipyStickerSection;
    private LinearLayout klipyStickerSearchPill;
    private ModernIconView klipyStickerSearchIcon;
    private TextView klipyStickerClearBtn;
    private TextView klipyStickerStatus;
    private ScrollView klipyStickerScroll;
    private LinearLayout klipyStickerList;
    private String klipyStickerLastQuery = "";
    /** The last results shown, so reopening the tab shows them again (with fresh recents) without a new request. */
    private List<KlipyClient.StickerResult> klipyStickerResults;
    private String klipyStickerResultsFor;
    private int klipyStickerGen = 0;
    private static final int KLIPY_STICKER_COLUMNS = 4;
    /** About the width of a sticker cell on a phone (four across). */
    private static final int KLIPY_STICKER_PHONE_CELL_DP = 100;

    private int klipyStickerColumns() {
        int width = keyboardLayoutWidth();
        width -= klipyStickerList.getPaddingLeft() + klipyStickerList.getPaddingRight();
        return movingGridColumns(width, KLIPY_STICKER_COLUMNS, KLIPY_STICKER_PHONE_CELL_DP);
    }

    /** The KLIPY section's tab: KLIPY's credit, in place of a separate row for it. */
    private View klipyStickerTab() {
        FrameLayout tab = new FrameLayout(this);
        tab.addView(buildKlipyCredit(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        tab.setContentDescription("Powered by KLIPY");
        tab.setOnClickListener(v -> {
            soundController.playKeyClick();
            setStickerSection(true);
        });
        return tab;
    }

    private TextView stickerSectionTab(boolean klipy) {
        TextView tab = new TextView(this);
        tab.setGravity(Gravity.CENTER);
        tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tab.setTypeface(Typeface.DEFAULT_BOLD);
        tab.setSingleLine(true);
        tab.setOnClickListener(v -> {
            soundController.playKeyClick();
            setStickerSection(klipy);
        });
        return tab;
    }

    /** KLIPY's stickers show first each time the keyboard opens; the user's own stay one tap away. */
    private boolean stickerKlipySection = true;

    /** Shows KLIPY's stickers or the user's own, until the keyboard closes. */
    private void setStickerSection(boolean klipy) {
        if (!BuildConfig.GIF_ENABLED || klipyStickerSection == null) return;
        stickerKlipySection = klipy;
        stickerTabMine.setText(uiText("ملصقاتي", "My stickers", "Mis stickers"));
        stickerTabMine.setTextColor(labelC());
        for (View tab : new View[]{stickerTabKlipy, stickerTabMine}) {
            boolean on = (tab == stickerTabKlipy) == klipy;
            tab.setBackground(on ? roundedBg(pressedC(), 10) : null);
            tab.setAlpha(on ? 1f : 0.7f);
        }
        klipyStickerSection.setVisibility(klipy ? View.VISIBLE : View.GONE);
        // Kept in its place in "My stickers", so the two sections don't move.
        if (klipyStickerSearchPill != null) klipyStickerSearchPill.setVisibility(klipy ? View.VISIBLE : View.INVISIBLE);
        stickerScroll.setVisibility(klipy ? View.GONE : View.VISIBLE);
        if (klipy) {
            updateKlipyStickerSearchPill();
            if (klipyStickerResults != null && klipyStickerLastQuery.equals(klipyStickerResultsFor)) {
                fillKlipyStickers(klipyStickerResults);
            } else {
                loadKlipyStickers();
            }
        } else {
            fillStickerGrid();
        }
        showEmojiBar();
    }

    /** KLIPY's sticker search, in the stickers header between the back button and the sections. */
    private View buildKlipyStickerSearchPill() {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        pill.setMinimumWidth(dp(56));
        klipyStickerSearchPill = pill;
        klipyStickerSearchIcon = new ModernIconView(this, ModernIconView.ICON_SEARCH, labelC(), Color.TRANSPARENT);
        klipyStickerSearchIcon.setStyle(0.9f, 2.1f);
        LinearLayout.LayoutParams lpIc = new LinearLayout.LayoutParams(dp(28), dp(28));
        lpIc.setMargins(dp(14), 0, dp(14), 0);
        pill.addView(klipyStickerSearchIcon, lpIc);
        klipyStickerClearBtn = new TextView(this);
        klipyStickerClearBtn.setText("✕");
        klipyStickerClearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        klipyStickerClearBtn.setGravity(Gravity.CENTER);
        klipyStickerClearBtn.setPadding(dp(4), 0, dp(12), 0);
        klipyStickerClearBtn.setVisibility(View.GONE);
        klipyStickerClearBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            klipyStickerLastQuery = "";
            updateKlipyStickerSearchPill();
            loadKlipyStickers();
        });
        pill.addView(klipyStickerClearBtn);
        pill.setOnClickListener(v -> {
            soundController.playKeyClick();
            emojiSearchMode = false;
            stickerMakeMode = false;
            klipyStickerSearchMode = true;
            applySearchBarMode();
            openGifSearchKeyboard();
        });
        return pill;
    }

    /** The gap after a page's back button where a search button follows it. */
    private static final int PANEL_BACK_GAP_DP = 12;

    /** KLIPY's stickers (the search and the credit are in the header). */
    private View buildKlipyStickerSection() {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setVisibility(View.GONE);
        klipyStickerSection = section;

        klipyStickerStatus = new TextView(this);
        klipyStickerStatus.setGravity(Gravity.CENTER);
        klipyStickerStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        klipyStickerStatus.setPadding(dp(16), dp(24), dp(16), dp(16));
        klipyStickerStatus.setVisibility(View.GONE);
        section.addView(klipyStickerStatus);

        klipyStickerScroll = new ScrollView(this);
        klipyStickerScroll.setVerticalScrollBarEnabled(false);
        klipyStickerScroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> {
            slideEmojiBar(v, sy - oy);
            loadNearTiles(klipyStickerScroll);
            if (nearScrollEnd(klipyStickerScroll)) loadMoreKlipyStickers();
        });
        klipyStickerList = new LinearLayout(this);
        klipyStickerList.setOrientation(LinearLayout.VERTICAL);
        klipyStickerList.setPadding(dp(6), dp(2), dp(6), dp(56));
        klipyStickerList.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> loadNearTiles(klipyStickerScroll));
        klipyStickerScroll.addView(klipyStickerList);
        section.addView(klipyStickerScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return section;
    }

    /** The search button shows an X to clear the search while one is shown. */
    private void updateKlipyStickerSearchPill() {
        if (klipyStickerClearBtn != null) {
            klipyStickerClearBtn.setVisibility(klipyStickerLastQuery.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    /** Trending stickers, or the results for the last search. */
    private void loadKlipyStickers() {
        if (klipyStickerList == null) return;
        final int gen = ++klipyStickerGen;
        final String query = klipyStickerLastQuery;
        klipyStickerPage = 1;
        klipyStickerHasMore = false;
        klipyStickerLoadingMore = false;
        updateKlipyStickerSearchPill();
        klipyStickerList.removeAllViews();
        klipyStickerStatus.setText(uiText("جاري التحميل...", "Loading...", "Cargando..."));
        klipyStickerStatus.setVisibility(View.VISIBLE);
        KlipyClient.StickerCallback cb = (results, error) -> {
            if (gen != klipyStickerGen || klipyStickerList == null) return;
            if (error != null) {
                klipyStickerStatus.setText(uiText("تعذّر التحميل: ", "Couldn't load: ", "No se pudo cargar: ") + error);
                klipyStickerStatus.setVisibility(View.VISIBLE);
                return;
            }
            klipyStickerResults = new ArrayList<>(results);
            klipyStickerResultsFor = query;
            klipyStickerHasMore = !results.isEmpty();
            fillKlipyStickers(klipyStickerResults);
        };
        if (query.isEmpty()) {
            KlipyClient.trendingStickers(1, cb);
        } else {
            KlipyClient.searchStickers(query, 1, cb);
        }
    }

    // ---- More stickers as the list is scrolled near its end, a page at a time. ----
    private int klipyStickerPage = 1;
    private boolean klipyStickerHasMore = false;
    private boolean klipyStickerLoadingMore = false;
    private View klipyStickerMoreSpinner;
    /** The trending or search grid that further pages are added to. */
    private GridLayout klipyStickerMainGrid;

    private void loadMoreKlipyStickers() {
        if (klipyStickerLoadingMore || !klipyStickerHasMore || klipyStickerMainGrid == null
                || klipyStickerResults == null || !stickerKlipySection || klipyStickerPage >= KLIPY_MAX_PAGES) return;
        klipyStickerLoadingMore = true;
        removeFromParent(klipyStickerMoreSpinner);
        klipyStickerMoreSpinner = loadingMoreView();
        klipyStickerList.addView(klipyStickerMoreSpinner);
        final int gen = klipyStickerGen;
        final int page = klipyStickerPage + 1;
        KlipyClient.StickerCallback cb = (results, error) -> {
            if (gen != klipyStickerGen || klipyStickerList == null) return;
            klipyStickerLoadingMore = false;
            removeFromParent(klipyStickerMoreSpinner);
            klipyStickerMoreSpinner = null;
            if (error != null || results.isEmpty() || klipyStickerMainGrid == null) {
                klipyStickerHasMore = false;
                return;
            }
            klipyStickerPage = page;
            // Not again what is already shown, in the list or in the recents above it.
            java.util.Set<String> shown = new java.util.HashSet<>();
            for (KlipyClient.StickerResult st : klipyStickerResults) shown.add(st.key());
            for (String[] r : keyboardPrefs.getRecentKlipyStickers()) shown.add(r[0]);
            List<KlipyClient.StickerResult> fresh = new ArrayList<>();
            for (KlipyClient.StickerResult st : results) if (shown.add(st.key())) fresh.add(st);
            klipyStickerResults.addAll(fresh);
            addKlipyStickerTiles(klipyStickerMainGrid, fresh, false);
        };
        if (klipyStickerLastQuery.isEmpty()) {
            KlipyClient.trendingStickers(page, cb);
        } else {
            KlipyClient.searchStickers(klipyStickerLastQuery, page, cb);
        }
    }

    private void fillKlipyStickers(List<KlipyClient.StickerResult> results) {
        klipyStickerList.removeAllViews();
        klipyStickerMainGrid = null;
        boolean search = !klipyStickerLastQuery.isEmpty();
        List<KlipyClient.StickerResult> recents = new ArrayList<>();
        if (!search) {
            for (String[] r : keyboardPrefs.getRecentKlipyStickers()) {
                if (recents.size() >= klipyStickerColumns() * 2) break;
                recents.add(new KlipyClient.StickerResult(r[0], emptyToNull(r[1]), emptyToNull(r[2]), emptyToNull(r[3])));
            }
        }
        List<KlipyClient.StickerResult> main = new ArrayList<>();
        for (KlipyClient.StickerResult st : results) {
            boolean dup = false;
            for (KlipyClient.StickerResult r : recents) {
                if (r.key().equals(st.key())) { dup = true; break; }
            }
            if (!dup) main.add(st);
        }
        if (recents.isEmpty() && main.isEmpty()) {
            klipyStickerStatus.setText(uiText("ما فيه نتائج", "No results", "Sin resultados"));
            klipyStickerStatus.setVisibility(View.VISIBLE);
            return;
        }
        klipyStickerStatus.setVisibility(View.GONE);
        if (!recents.isEmpty()) {
            TextView h = gifSectionHeader(uiText("آخر ما استخدمته", "Recently used", "Usados recientemente"));
            h.append(uiText("  •  اضغط مطولاً على أي ملصق لحذفه",
                    "  •  Long-press any sticker to delete it",
                    "  •  Mantén pulsado un sticker para eliminarlo"));
            klipyStickerList.addView(h);
            klipyStickerList.addView(buildKlipyStickerGrid(recents, true));
        }
        if (!main.isEmpty()) {
            klipyStickerList.addView(gifSectionHeader(search
                    ? uiText("نتائج البحث", "Search results", "Resultados de búsqueda")
                    : uiText("شائع الآن", "Trending now", "Tendencias")));
            klipyStickerMainGrid = buildKlipyStickerGrid(main, false);
            klipyStickerList.addView(klipyStickerMainGrid);
        }
        klipyStickerScroll.scrollTo(0, 0);
        showEmojiBar();
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    private GridLayout buildKlipyStickerGrid(List<KlipyClient.StickerResult> stickers, boolean isRecent) {
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(klipyStickerColumns());
        addKlipyStickerTiles(grid, stickers, isRecent);
        return grid;
    }

    private void addKlipyStickerTiles(GridLayout grid, List<KlipyClient.StickerResult> stickers, boolean isRecent) {
        int cols = grid.getColumnCount();
        int width = keyboardLayoutWidth();
        int cell = (width - klipyStickerList.getPaddingLeft() - klipyStickerList.getPaddingRight()) / cols;
        for (final KlipyClient.StickerResult st : stickers) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(dp(6), dp(6), dp(6), dp(6));
            android.graphics.drawable.StateListDrawable press = new android.graphics.drawable.StateListDrawable();
            press.addState(new int[]{android.R.attr.state_pressed}, roundedBg(pressedC(), 14));
            iv.setBackground(press);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = cell;
            lp.height = cell;
            iv.setLayoutParams(lp);
            iv.setTag(new MovingTile(st.previewUrl));
            iv.setOnClickListener(v -> sendKlipySticker(st));
            if (isRecent) {
                iv.setOnLongClickListener(v -> {
                    soundController.playKeyClick();
                    keyboardPrefs.removeRecentKlipySticker(st.previewUrl);
                    if (klipyStickerResults != null) fillKlipyStickers(klipyStickerResults);
                    return true;
                });
            }
            grid.addView(iv);
        }
    }

    /** Sends a KLIPY sticker in the first file type the app takes: WebP, then PNG, then GIF. */
    private void sendKlipySticker(KlipyClient.StickerResult st) {
        soundController.playKeyClick();
        EditorInfo info = getCurrentInputEditorInfo();
        boolean webp = false, png = false, gif = false;
        if (info != null && info.contentMimeTypes != null && Build.VERSION.SDK_INT >= 25) {
            for (String mime : info.contentMimeTypes) {
                if (mime == null) continue;
                boolean any = mime.equalsIgnoreCase("image/*");
                webp |= any || mime.equalsIgnoreCase("image/webp");
                png |= any || mime.equalsIgnoreCase("image/png");
                gif |= any || mime.equalsIgnoreCase("image/gif");
            }
        }
        final String url, mime, ext;
        if (webp && st.webpUrl != null) { url = st.webpUrl; mime = "image/webp"; ext = ".webp"; }
        else if (png && st.pngUrl != null) { url = st.pngUrl; mime = "image/png"; ext = ".png"; }
        else if (gif && st.gifUrl != null) { url = st.gifUrl; mime = "image/gif"; ext = ".gif"; }
        else {
            showKbToast(uiText("هذا التطبيق لا يتيح إرسال الملصقات هنا",
                    "This app doesn't allow sending stickers here",
                    "Esta aplicación no permite enviar stickers aquí"));
            return;
        }
        ioExecutor.execute(() -> {
            String fileName = GifDownloadCache.downloadBlocking(this, url, ext);
            uiHandler.post(() -> {
                if (fileName == null) {
                    showKbToast(uiText("تعذّر تحميل الملصق", "Couldn't load the sticker", "No se pudo cargar el sticker"));
                    return;
                }
                EditorInfo ei = getCurrentInputEditorInfo();
                InputConnection ic = getCurrentInputConnection();
                if (ic == null || ei == null) return;
                try {
                    Uri uri = Uri.parse("content://" + GifCacheProvider.AUTHORITY + "/" + fileName);
                    finishBanglaComposing();
                    grantUriPermission(ei.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    InputContentInfo ici = new InputContentInfo(uri, new ClipDescription("Sticker", new String[]{mime}), null);
                    if (ic.commitContent(ici, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)) {
                        keyboardPrefs.recordUsedKlipySticker(st.previewUrl, st.webpUrl, st.pngUrl, st.gifUrl);
                    }
                } catch (Exception e) {
                    AppLogger.log("BlackBerryImeService", "sendKlipySticker()", e);
                }
            });
        });
    }

    private void hideStickerPanel() {
        if (!stickerShown) return;
        stickerShown = false;
        showEmojiBar();
        if (stickerPanel != null) stickerPanel.setVisibility(View.GONE);
        if (emojiHeaderRow != null) emojiHeaderRow.setVisibility(View.VISIBLE);
        if (emojiContentFrameView != null) emojiContentFrameView.setVisibility(View.VISIBLE);
        selectEmojiBarTab(BAR_TAB_EMOJI);
    }

    private void fillStickerGrid() {
        String lang = keyboardView != null ? keyboardView.getActiveLanguageCode() : KeyboardPreferences.LANG_EN;
        final String[] phrases = StickerPhrases.forLanguage(lang);
        int width = keyboardLayoutWidth();
        final int cell = (width - stickerGrid.getPaddingLeft() - stickerGrid.getPaddingRight()) / 3;
        String key = lang + ":" + cell;
        if (!key.equals(stickerPreviewKey)) {
            stickerPreviews.clear();
            stickerPreviewKey = key;
        }
        stickerGrid.removeAllViews();
        // The user's own stickers first, after the tile that makes a new one.
        List<String[]> mine = keyboardPrefs.getMyStickers();
        TextView mineHeader = gifSectionHeader(uiText("ملصقاتي", "My stickers", "Mis stickers"));
        if (!mine.isEmpty()) {
            mineHeader.append(uiText("  •  اضغط مطولاً على ملصقك لحذفه",
                    "  •  Long-press your sticker to delete it",
                    "  •  Mantén pulsado tu sticker para eliminarlo"));
        }
        addStickerHeader(mineHeader, cell);
        addNewStickerCell(cell);
        for (String[] m : mine) addStickerCell(m[0], parseIndex(m[1]), cell, STICKER_MINE);
        // Then the recently sent ones, like the GIF tab; a long press takes one off the list.
        List<String[]> recents = keyboardPrefs.getRecentStickers();
        if (!recents.isEmpty()) {
            TextView recentHeader = gifSectionHeader(uiText("آخر ما استخدمته", "Recently used", "Usados recientemente"));
            recentHeader.append(uiText("  •  اضغط مطولاً على أي ملصق لحذفه",
                    "  •  Long-press any sticker to delete it",
                    "  •  Mantén pulsado un sticker para eliminarlo"));
            addStickerHeader(recentHeader, cell);
            for (String[] r : recents) addStickerCell(r[0], parseIndex(r[1]), cell, STICKER_RECENT);
        }
        addStickerHeader(gifSectionHeader(uiText("كل الملصقات", "All stickers", "Todos los stickers")), cell);
        for (int i = 0; i < phrases.length; i++) addStickerCell(phrases[i], i, cell, STICKER_READY);
        // Back to the top, and stop any fling still running from the last visit, so the panel
        // never reopens part-way down.
        stickerScroll.scrollTo(0, 0);
        stickerScroll.fling(0);
        showEmojiBar();
    }

    private void addStickerHeader(TextView header, int cell) {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 3));
        lp.width = cell * 3;
        header.setLayoutParams(lp);
        stickerGrid.addView(header);
    }

    private static final int STICKER_READY = 0, STICKER_RECENT = 1, STICKER_MINE = 2;

    private static int parseIndex(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
    }

    /** The first tile of "My stickers": a plus that opens the field to write a new one. */
    private void addNewStickerCell(int cell) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setStroke(Math.max(1, Math.round(1.5f * getResources().getDisplayMetrics().density)), (labelC() & 0x00FFFFFF) | 0x66000000, dp(6), dp(4));
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, roundedBg(pressedC(), 14));
        states.addState(new int[]{}, bg);
        tile.setBackground(states);
        ModernIconView plus = new ModernIconView(this, ModernIconView.ICON_ADD, labelC(), Color.TRANSPARENT);
        plus.setStyle(1f / 0.828f, 1.7f);
        tile.addView(plus, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView label = new TextView(this);
        label.setText(uiText("ملصق جديد", "New sticker", "Nuevo sticker"));
        label.setTextColor(labelC());
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpL.topMargin = dp(6);
        tile.addView(label, lpL);
        tile.setContentDescription(label.getText());
        tile.setOnClickListener(v -> {
            soundController.playKeyClick();
            openStickerMaker();
        });
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        // A little smaller than a sticker's cell, centred in it.
        int m = dp(NEW_STICKER_TILE_MARGIN_DP);
        lp.width = cell - 2 * m;
        lp.height = cell - 2 * m;
        lp.setMargins(m, m, m, m);
        tile.setLayoutParams(lp);
        stickerGrid.addView(tile);
    }

    private static final int NEW_STICKER_TILE_MARGIN_DP = 12;

    private void addStickerCell(final String phrase, final int index, final int cell, int kind) {
        final android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(dp(4), dp(4), dp(4), dp(4));
        iv.setContentDescription(phrase);
        android.graphics.drawable.StateListDrawable press = new android.graphics.drawable.StateListDrawable();
        press.addState(new int[]{android.R.attr.state_pressed}, roundedBg(pressedC(), 14));
        iv.setBackground(press);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = cell;
        lp.height = cell;
        iv.setLayoutParams(lp);
        iv.setOnClickListener(v -> sendSticker(phrase, index));
        if (kind == STICKER_RECENT) {
            iv.setOnLongClickListener(v -> {
                keyboardPrefs.removeRecentSticker(phrase, index);
                soundController.playKeyClick();
                fillStickerGrid();
                return true;
            });
        } else if (kind == STICKER_MINE) {
            // Deleting one of the user's stickers also takes it out of "Recently used".
            iv.setOnLongClickListener(v -> {
                keyboardPrefs.removeMySticker(phrase, index);
                keyboardPrefs.removeRecentSticker(phrase, index);
                soundController.playKeyClick();
                fillStickerGrid();
                return true;
            });
        }
        // The colors come from the index, so the same words can look different per index.
        final String cacheKey = index + "\u0001" + phrase;
        Bitmap ready = stickerPreviews.get(cacheKey);
        if (ready != null) {
            iv.setImageBitmap(ready);
        } else {
            // Drawn off the main thread so the panel opens at once.
            stickerExec.execute(() -> {
                Bitmap b = StickerRenderer.render(this, phrase, index, cell);
                uiHandler.post(() -> {
                    stickerPreviews.put(cacheKey, b);
                    iv.setImageBitmap(b);
                });
            });
        }
        stickerGrid.addView(iv);
    }

    /** The image type to send a sticker as: WebP, or PNG for apps that only take that; null for none. */
    private String stickerMime() {
        EditorInfo info = getCurrentInputEditorInfo();
        if (info == null || info.contentMimeTypes == null || Build.VERSION.SDK_INT < 25) return null;
        boolean png = false;
        for (String mime : info.contentMimeTypes) {
            if (mime == null) continue;
            if (mime.equalsIgnoreCase("image/webp") || mime.equalsIgnoreCase("image/*")) return "image/webp";
            if (mime.equalsIgnoreCase("image/png")) png = true;
        }
        return png ? "image/png" : null;
    }

    private void sendSticker(String phrase, int index) {
        soundController.playKeyClick();
        final String mime = stickerMime();
        if (mime == null) {
            showKbToast(uiText("هذا التطبيق لا يتيح إرسال الملصقات هنا",
                    "This app doesn't allow sending stickers here",
                    "Esta aplicación no permite enviar stickers aquí"));
            return;
        }
        final android.content.Context ctx = this;
        stickerExec.execute(() -> {
            try {
                Bitmap b = StickerRenderer.render(ctx, phrase, index, StickerRenderer.SEND_SIZE);
                boolean webp = "image/webp".equals(mime);
                // One file, replaced each time, so the cache never grows.
                java.io.File f = new java.io.File(StickerProvider.dir(ctx), webp ? "sticker.webp" : "sticker.png");
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
                    @SuppressWarnings("deprecation")
                    Bitmap.CompressFormat fmt = webp
                            ? (Build.VERSION.SDK_INT >= 30 ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP)
                            : Bitmap.CompressFormat.PNG;
                    b.compress(fmt, 90, out);
                }
                b.recycle();
                uiHandler.post(() -> commitSticker(StickerProvider.uriFor(f.getName()), mime, phrase, index));
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "sendSticker()", e);
            }
        });
    }

    private void commitSticker(Uri uri, String mime, String phrase, int index) {
        EditorInfo info = getCurrentInputEditorInfo();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || info == null) return;
        try {
            finishBanglaComposing();
            grantUriPermission(info.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            InputContentInfo ici = new InputContentInfo(uri, new ClipDescription(phrase, new String[]{mime}), null);
            if (ic.commitContent(ici, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)) {
                keyboardPrefs.recordUsedSticker(phrase, index);
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "commitSticker()", e);
        }
    }

    // The search bar's colors used to be fixed once, when the keyboard view was first built, so
    // after any theme change the bar kept the old theme's background while its text followed the
    // current theme (dark text on a dark bar with the white theme, a leftover tint after
    // switching back to black). Re-applying them every time the bar opens keeps it in sync.
    private LinearLayout gifSearchRowView;
    /** The emoji page's search button, styled as the GIF page's. */
    private LinearLayout emojiSearchPillView;
    private ModernIconView emojiSearchIconView;
    private LinearLayout gifTopBarView;
    private ModernIconView gifSearchIconView;

    /** The (non-typing) GIF search field: the suggestion-bar color at 85% opacity. */
    private int gifSearchFieldC() {
        return (sugBarC() & 0x00FFFFFF) | 0xC7000000;
    }

    private void refreshGifSearchBarColors() {
        if (gifTopBarView != null) gifTopBarView.setBackgroundColor(emojiBarC());
        refreshGifTabColors();
        if (gifSearchRowView != null) gifSearchRowView.setBackground(roundedBg(panelButtonC(), 12));
        if (gifSearchIconView != null) gifSearchIconView.setColors(labelC(), Color.TRANSPARENT);
        if (emojiSearchPillView != null) emojiSearchPillView.setBackground(roundedBg(panelButtonC(), 12));
        if (emojiSearchIconView != null) emojiSearchIconView.setColors(labelC(), Color.TRANSPARENT);
        tintKlipyCredit();
        if (gifSearchClearBtn != null) gifSearchClearBtn.setTextColor(labelC());
        // The full-width strip behind the rounded search pill had no background of its own, so it
        // showed the window's old color (black) until the keyboard was closed and reopened.
        if (gifSearchBar != null) gifSearchBar.setBackgroundColor(sugBarC());
        if (gifBarRowView != null) gifBarRowView.setBackground(gifFloatingPillBg());
        if (gifCancelBtnView != null) gifCancelBtnView.setBackground(cancelBtnBg());
        if (searchFieldIcon != null) searchFieldIcon.setColors(labelC(), Color.TRANSPARENT);
        if (stickerSaveBtn != null) stickerSaveBtn.setColors(labelC(), Color.TRANSPARENT);
        if (stickerMakeHint != null) stickerMakeHint.setTextColor(subC());
        if (stickerMakeRow != null) stickerMakeRow.setBackground(searchingKlipy() ? null : gifFloatingPillBg());
        if (gifCancelBtnView != null) {
            gifCancelBtnView.setTextColor(labelC());
            gifCancelBtnView.setBackground(cancelBtnBg());
        }
        updateGifQueryDisplay();
    }

    /** The search fields' slide in and out. */
    private static final int SEARCH_SLIDE_DP = 16;
    private static final int SEARCH_SLIDE_MS = 180;

    private void openGifSearchKeyboard() {
        if (keyboardView == null || gifSearchBar == null) return;
        gifSearchFocused = true;
        refreshGifSearchBarColors();
        gifQueryBuilder.setLength(0);
        if (klipyStickerSearchMode) {
            gifQueryBuilder.append(klipyStickerLastQuery);
        } else if (!emojiSearchMode && !stickerMakeMode && gifLastQuery != null) {
            gifQueryBuilder.append(gifLastQuery);
        }
        updateGifQueryDisplay();

        keyboardView.exitSymbolsIfActive();
        if (emojiDrawerView != null) emojiDrawerView.setVisibility(View.GONE);
        keyboardView.setVisibility(View.VISIBLE);
        fitSearchTopBox();
        fitKeysUnderSearchBar(true);
        ViewGroup.LayoutParams lp = keyboardView.getLayoutParams();
        if (lp instanceof FrameLayout.LayoutParams) {
            ((FrameLayout.LayoutParams) lp).topMargin = searchBarHeightPx();
            keyboardView.setLayoutParams(lp);
        }
        matchSearchBarToKeyboard();
        gifSearchBar.setVisibility(View.VISIBLE);
        syncKeyboardOverlaysAndMargins();
        // The fields slide up into place over the keys.
        dropLeavingSearchBar();
        fadeIn(gifSearchBar, SEARCH_SLIDE_DP, SEARCH_SLIDE_MS);
        applyNavigationBarColor();
        updateOneHandedSwitchButton();
        forceWindowRepaintAfterResize();
        // The bar's cards now follow the open field (a code or screenshot waits for the app's).
        refreshPredictions();
    }

    /** The search bar sits over the keys at their width and side, one-handed mode included. */
    private void matchSearchBarToKeyboard() {
        if (gifSearchBar == null || keyboardView == null) return;
        if (!(gifSearchBar.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams bar = (FrameLayout.LayoutParams) gifSearchBar.getLayoutParams();
        ViewGroup.LayoutParams kb = keyboardView.getLayoutParams();
        bar.height = searchBarHeightPx();
        bar.width = kb != null ? kb.width : ViewGroup.LayoutParams.MATCH_PARENT;
        int side = kb instanceof FrameLayout.LayoutParams
                ? ((FrameLayout.LayoutParams) kb).gravity & Gravity.HORIZONTAL_GRAVITY_MASK : 0;
        bar.gravity = Gravity.TOP | side;
        gifSearchBar.setLayoutParams(bar);
    }

    /** The picture of a search field sliding away, while it does. */
    private FrameLayout searchBarLeaving;

    private void dropLeavingSearchBar() {
        if (searchBarLeaving == null) return;
        searchBarLeaving.getChildAt(0).animate().cancel();
        imeFrame.getOverlay().remove(searchBarLeaving);
        searchBarLeaving = null;
    }

    /**
     * The field slides down out of sight, solid all the way, never fading. A picture of it moves, so the real one is free at once for the next search.
     */
    private void slideSearchBarAway() {
        dropLeavingSearchBar();
        if (imeFrame == null || gifSearchBar == null || !gifSearchBar.isShown()
                || gifSearchBar.getWidth() <= 0 || gifSearchBar.getHeight() <= 0) return;
        final int w = gifSearchBar.getWidth(), h = gifSearchBar.getHeight();
        final Bitmap picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        gifSearchBar.draw(new android.graphics.Canvas(picture));
        final android.graphics.Rect at = new android.graphics.Rect(0, 0, w, h);
        imeFrame.offsetDescendantRectToMyCoords(gifSearchBar, at);
        // The window keeps its bottom edge when its height changes.
        final int aboveBottom = imeFrame.getHeight() - at.top;
        final ImageView bar = new ImageView(this);
        bar.setImageBitmap(picture);
        // Cuts the picture off at the line where the field ended.
        final FrameLayout leaving = new FrameLayout(this);
        leaving.addView(bar);
        searchBarLeaving = leaving;
        // Placed once the window has its new height, in the frame that first shows it.
        imeFrame.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                imeFrame.getViewTreeObserver().removeOnPreDrawListener(this);
                if (searchBarLeaving != leaving) return true;
                int top = imeFrame.getHeight() - aboveBottom;
                int down = Math.max(h, rootContainer.getTop() - top);
                leaving.layout(at.left, top, at.left + w, top + down);
                bar.layout(0, 0, w, h);
                imeFrame.getOverlay().add(leaving);
                bar.animate().translationY(down).setDuration(SEARCH_SLIDE_MS)
                        .setInterpolator(new android.view.animation.AccelerateInterpolator())
                        .withEndAction(() -> {
                            if (searchBarLeaving == leaving) dropLeavingSearchBar();
                        }).start();
                return true;
            }
        });
    }

    private void closeGifSearchKeyboard(boolean runSearch) {
        if (!gifSearchFocused) return;
        slideSearchBarAway();
        gifSearchFocused = false;
        fitKeysUnderSearchBar(false);
        final boolean wasEmojiSearch = emojiSearchMode;
        final boolean wasStickerMake = stickerMakeMode;
        final boolean wasKlipySticker = klipyStickerSearchMode;
        emojiSearchMode = false;
        stickerMakeMode = false;
        klipyStickerSearchMode = false;
        applySearchBarMode();
        applyNavigationBarColor();
        String typed = gifQueryBuilder.toString().trim();
        if (gifSearchBar != null) gifSearchBar.setVisibility(View.GONE);
        closeSearchStrip();
        if (keyboardView != null) {
            ViewGroup.LayoutParams lp = keyboardView.getLayoutParams();
            if (lp instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) lp).topMargin = 0;
                keyboardView.setLayoutParams(lp);
            }
            keyboardView.setVisibility(View.GONE);
        }
        syncKeyboardOverlaysAndMargins();
        if (emojiDrawerView != null) emojiDrawerView.setVisibility(View.VISIBLE);
        applyNavigationBarColor();
        if (wasStickerMake) {
            // Enter or the check saves the words as a sticker; X (which empties them) doesn't.
            if (runSearch && keyboardPrefs.addMySticker(typed, stickerMakeColor)) fillStickerGrid();
            gifQueryBuilder.setLength(0);
        } else if (wasEmojiSearch) {
            gifQueryBuilder.setLength(0);
            // Emoji picked from the search show up in "Recently used" / "Frequently used" right away.
            if (emojiRecentGrid != null) {
                fillEmojiGrid(emojiRecentGrid, keyboardPrefs.getDisplayRecentEmojis(), true);
                applyRecentEmojiVisibility();
            }
        } else if (wasKlipySticker) {
            if (runSearch) {
                klipyStickerLastQuery = typed;
                loadKlipyStickers();
            }
            gifQueryBuilder.setLength(0);
        } else if (runSearch) {
            if (typed.isEmpty()) {
                showGifTab(GIF_TAB_TRENDING);
            } else {
                gifLastQuery = typed;
                selectGifTab(GIF_TAB_NONE);
                loadGifResults(false, typed);
            }
        }
        updateGifSearchBoxDisplay(gifLastQuery);
        updateOneHandedSwitchButton();
        forceWindowRepaintAfterResize();
    }

    private void updateGifQueryDisplay() {
        if (gifQueryDisplay == null) return;
        String q = gifQueryBuilder.toString();
        if (q.isEmpty()) {
            gifQueryDisplay.setText(stickerMakeMode
                    ? uiText("اكتب كلمات الملصق...", "Type your sticker's words...", "Escribe las palabras del sticker...")
                    : emojiSearchMode
                    ? uiText("ابحث عن إيموجي...", "Search emoji...", "Buscar emoji...")
                    : gifSearchHintText());
            gifQueryDisplay.setTextColor(subC());
        } else {
            gifQueryDisplay.setText(q);
            gifQueryDisplay.setTextColor(labelC());
        }
        if (emojiSearchMode) refreshEmojiSearchResults();
        if (stickerMakeMode) refreshStickerMakePreview();
        if (gifSearchFocused && searchingKlipy()) refreshSearchStrip();
    }

    // ---- The first GIFs or stickers found, over the field while its words are typed. ----

    /** At most this many are shown there; Enter opens the panel with all of them. */
    private static final int SEARCH_STRIP_MAX = 20;
    /** The words are looked up once typing pauses this long, not at every letter. */
    private static final long SEARCH_STRIP_PAUSE_MS = 350L;
    private HorizontalScrollView searchStrip;
    private LinearLayout searchStripRow;
    /** What the strip shows or is loading ("g" or "s" and the words), null when nothing. */
    private String searchStripFor;
    private volatile int searchStripGen = 0;
    private Runnable searchStripLoad;

    /** The open field searches KLIPY's GIFs or stickers. */
    private boolean searchingKlipy() {
        return BuildConfig.GIF_ENABLED && !emojiSearchMode && !stickerMakeMode;
    }

    private View buildSearchStrip() {
        searchStrip = new HorizontalScrollView(this);
        searchStrip.setHorizontalScrollBarEnabled(false);
        searchStrip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        searchStrip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        searchStripRow = new LinearLayout(this);
        searchStripRow.setOrientation(LinearLayout.HORIZONTAL);
        searchStripRow.setPadding(0, 0, dp(10), 0);
        searchStrip.addView(searchStripRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        searchStrip.setOnScrollChangeListener((v, x, y, ox, oy) -> loadNearStripTiles());
        searchStripRow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> loadNearStripTiles());
        return searchStrip;
    }

    /** Looks up the typed words once typing pauses; what is trending while there are none. */
    private void refreshSearchStrip() {
        if (searchStripRow == null) return;
        final boolean stickers = klipyStickerSearchMode;
        final String q = gifQueryBuilder.toString().trim();
        String key = (stickers ? "s" : "g") + q;
        if (key.equals(searchStripFor)) return;
        boolean otherKind = searchStripFor == null || searchStripFor.charAt(0) != key.charAt(0);
        searchStripFor = key;
        final int gen = ++searchStripGen;
        uiHandler.removeCallbacks(searchStripLoad);
        // Until the new ones come, the last ones stay; plain tiles when there are none.
        if (otherKind) fillSearchStrip(null, null, stickers);
        KlipyClient.Callback gifs = (results, error) -> {
            if (gen != searchStripGen) return;
            if (error != null) searchStripFailed();
            else fillSearchStrip(results, null, false);
        };
        KlipyClient.StickerCallback found = (results, error) -> {
            if (gen != searchStripGen) return;
            if (error != null) searchStripFailed();
            else fillSearchStrip(null, results, true);
        };
        if (q.isEmpty()) {
            if (stickers) {
                if (klipyStickerResults != null && "".equals(klipyStickerResultsFor)) found.onResult(klipyStickerResults, null);
                else KlipyClient.trendingStickers(1, found);
            } else {
                loadTrendingGifs(gifs);
            }
            return;
        }
        searchStripLoad = () -> {
            if (stickers) KlipyClient.searchFewStickers(q, SEARCH_STRIP_MAX, () -> gen == searchStripGen, found);
            else KlipyClient.searchFew(q, SEARCH_STRIP_MAX, () -> gen == searchStripGen, gifs);
        };
        uiHandler.postDelayed(searchStripLoad, otherKind ? 0L : SEARCH_STRIP_PAUSE_MS);
    }

    /** Shows what was found, plain tiles while both lists are null, or that there is nothing. */
    private void fillSearchStrip(List<KlipyClient.GifResult> gifs, List<KlipyClient.StickerResult> stickers, boolean ofStickers) {
        clearSearchStripTiles();
        int h = searchTopBoxPx() - dp(10);
        if (gifs == null && stickers == null) {
            for (int i = 0; i < 6; i++) addStripTile(ofStickers ? h : Math.round(h * (i % 2 == 0 ? 1.3f : 1f)), h, true);
        } else if (ofStickers) {
            for (final KlipyClient.StickerResult st : stickers.subList(0, Math.min(SEARCH_STRIP_MAX, stickers.size()))) {
                ImageView iv = addStripTile(h, h, false);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setPadding(dp(4), dp(4), dp(4), dp(4));
                iv.setTag(new MovingTile(st.previewUrl));
                iv.setContentDescription("Sticker");
                iv.setOnClickListener(v -> sendKlipySticker(st));
            }
        } else {
            for (final KlipyClient.GifResult gif : gifs.subList(0, Math.min(SEARCH_STRIP_MAX, gifs.size()))) {
                // Its own shape, kept between 2:3 and 2:1 so none is a sliver or takes the whole strip.
                float shape = gif.width > 0 && gif.height > 0 ? gif.width / (float) gif.height : 1f;
                ImageView iv = addStripTile(Math.round(h * Math.max(0.67f, Math.min(2f, shape))), h, true);
                iv.setTag(new MovingTile(gif.previewUrl));
                iv.setContentDescription("GIF");
                iv.setOnClickListener(v -> {
                    keyboardPrefs.recordUsedGif(gif.previewUrl, gif.fullUrl, gif.width, gif.height);
                    sendGif(gif.fullUrl);
                });
            }
        }
        if (searchStripRow.getChildCount() == 0) searchStripSays(uiText("ما فيه نتائج", "No results", "Sin resultados"));
        searchStrip.scrollTo(0, 0);
    }

    /** No connection: it says so, and the next letter tries again. */
    private void searchStripFailed() {
        clearSearchStripTiles();
        searchStripSays(uiText("تعذّر التحميل", "Couldn't load", "No se pudo cargar"));
        searchStripFor = null;
    }

    private void searchStripSays(String words) {
        TextView says = new TextView(this);
        says.setText(words);
        says.setTextColor(subC());
        says.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        says.setGravity(Gravity.CENTER_VERTICAL);
        says.setPadding(dp(8), 0, dp(8), 0);
        searchStripRow.addView(says, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private ImageView addStripTile(int w, int h, boolean filled) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (filled) {
            iv.setBackground(roundedBg(panelButtonC(), 10));
            iv.setClipToOutline(true);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.leftMargin = searchStripRow.getChildCount() == 0 ? 0 : dp(6);
        searchStripRow.addView(iv, lp);
        return iv;
    }

    /** Only the pictures on the strip's screen and one beside it play; the rest are let go. */
    private void loadNearStripTiles() {
        int w = searchStrip.getWidth(), x = searchStrip.getScrollX();
        if (w == 0) return;
        for (int i = 0; i < searchStripRow.getChildCount(); i++) {
            View v = searchStripRow.getChildAt(i);
            if (v.getTag() instanceof MovingTile) showTile((ImageView) v, v.getRight() > x - w && v.getLeft() < x + 2 * w);
        }
    }

    private void clearSearchStripTiles() {
        for (int i = 0; i < searchStripRow.getChildCount(); i++) {
            View v = searchStripRow.getChildAt(i);
            if (v.getTag() instanceof MovingTile) showTile((ImageView) v, false);
        }
        searchStripRow.removeAllViews();
    }

    /** The field closed: nothing more is looked up, and its pictures stop. */
    private void closeSearchStrip() {
        if (searchStripRow == null) return;
        searchStripFor = null;
        searchStripGen++;
        uiHandler.removeCallbacks(searchStripLoad);
        clearSearchStripTiles();
    }

    private void openEmojiSearchKeyboard() {
        if (keyboardView == null || gifSearchBar == null) return;
        if (gifPanelShown) hideGifPanel();
        if (kaomojiPanelShown) hideKaomojiPanel();
        emojiSearchMode = true;
        applySearchBarMode();
        // Load the keyword lists off the main thread so the first letters show results at once.
        final String[] codes = emojiSearchLangCodes();
        new Thread(() -> {
            for (String c : codes) emojiSearchIndex(c);
        }, "emoji-search-load").start();
        openGifSearchKeyboard();
    }

    /** The bar shows the GIF field, or the emoji field with its results beside the typed words. */
    private void applySearchBarMode() {
        if (gifQueryDisplay == null) return;
        if (emojiSearchResultsScroll != null) {
            emojiSearchResultsScroll.setVisibility(emojiSearchMode ? View.VISIBLE : View.GONE);
        }
        if (!emojiSearchMode && emojiSearchResultsRow != null) emojiSearchResultsRow.removeAllViews();
        if (stickerMakeStage != null) stickerMakeStage.setVisibility(stickerMakeMode ? View.VISIBLE : View.GONE);
        if (searchFieldCredit != null) searchFieldCredit.setVisibility(searchingKlipy() ? View.VISIBLE : View.GONE);
        if (searchStrip != null) searchStrip.setVisibility(searchingKlipy() ? View.VISIBLE : View.GONE);
        if (searchFieldIcon != null) {
            searchFieldIcon.setVisibility(stickerMakeMode ? View.GONE : View.VISIBLE);
            boolean searches = !emojiSearchMode && !stickerMakeMode;
            searchFieldIcon.setClickable(searches);
            android.graphics.drawable.StateListDrawable press = new android.graphics.drawable.StateListDrawable();
            if (searches) press.addState(new int[]{android.R.attr.state_pressed}, roundedBg(pressedC(), 10));
            searchFieldIcon.setBackground(press);
        }
        if (stickerSaveBtn != null) stickerSaveBtn.setVisibility(stickerMakeMode ? View.VISIBLE : View.GONE);
    }

    /** Opens the field for writing a new sticker, over the keys like the emoji search. */
    private void openStickerMaker() {
        if (keyboardView == null || gifSearchBar == null) return;
        if (gifPanelShown) hideGifPanel();
        emojiSearchMode = false;
        stickerMakeMode = true;
        // Each new sticker starts on the next color, so a few in a row don't all look alike.
        stickerMakeColor = keyboardPrefs.getMyStickers().size() % StickerRenderer.colorCount();
        if (stickerMakePreview != null) stickerMakePreview.setImageDrawable(null);
        applySearchBarMode();
        openGifSearchKeyboard();
    }

    /** Redraws the preview of the sticker being written, off the main thread; a sample until
     *  something is typed. Only the newest drawing is shown. */
    private void refreshStickerMakePreview() {
        if (stickerMakePreview == null) return;
        String typed = gifQueryBuilder.toString().trim();
        final boolean sample = typed.isEmpty();
        final String text = sample ? uiText("ملصقي", "My sticker", "Mi sticker") : typed;
        final int color = stickerMakeColor;
        // Drawn large, then trimmed to the sticker itself.
        final int size = dp(150);
        final int gen = ++stickerMakeGen;
        // In the keyboard's current language, which can change while the field is open.
        if (stickerMakeHint != null) {
            stickerMakeHint.setText(uiText("اضغط لتغيير اللون", "Tap to change color", "Toca para cambiar el color"));
            stickerMakeStage.setLayoutDirection(keyboardView != null && keyboardView.isRtlScript()
                    ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        }
        stickerMakePreview.setAlpha(sample ? 0.35f : 1f);
        if (stickerSaveBtn != null) {
            stickerSaveBtn.setAlpha(sample ? 0.35f : 1f);
            stickerSaveBtn.setEnabled(!sample);
        }
        stickerExec.execute(() -> {
            if (gen != stickerMakeGen) return;
            Bitmap b = StickerRenderer.trimmed(StickerRenderer.render(this, text, color, size));
            uiHandler.post(() -> {
                if (gen == stickerMakeGen && stickerMakePreview != null) {
                    stickerMakePreview.setImageBitmap(b);
                    placeStickerPreview();
                }
            });
        });
    }

    /** Shows the sticker at a fixed share of its drawn size, centered; smaller only when it
     *  wouldn't fit the preview (long words), so one word no longer fills the whole preview. */
    private void placeStickerPreview() {
        if (stickerMakePreview == null) return;
        android.graphics.drawable.Drawable d = stickerMakePreview.getDrawable();
        int vw = stickerMakePreview.getWidth(), vh = stickerMakePreview.getHeight();
        if (d == null || vw <= 0 || vh <= 0 || d.getIntrinsicWidth() <= 0 || d.getIntrinsicHeight() <= 0) return;
        float bw = d.getIntrinsicWidth(), bh = d.getIntrinsicHeight();
        float sc = Math.min(STICKER_PREVIEW_SCALE, Math.min(vw / bw, vh / bh));
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(sc, sc);
        m.postTranslate(Math.round((vw - bw * sc) / 2f), Math.round((vh - bh * sc) / 2f));
        stickerMakePreview.setImageMatrix(m);
        // The hint keeps to the space beside the sticker, so the two never overlap.
        if (stickerMakeHint != null) {
            int room = Math.round((vw - bw * sc) / 2f) - dp(16);
            stickerMakeHint.setMaxWidth(Math.max(dp(40), room));
            stickerMakeHint.setVisibility(room >= dp(40) ? View.VISIBLE : View.INVISIBLE);
        }
    }

    /** Arabic and English are always searched, plus the language being typed. */
    private String[] emojiSearchLangCodes() {
        String active = keyboardView != null ? keyboardView.getActiveLanguageCode() : KeyboardPreferences.LANG_EN;
        java.util.LinkedHashSet<String> codes = new java.util.LinkedHashSet<>();
        if (active != null) codes.add(active);
        codes.add(KeyboardPreferences.LANG_AR);
        codes.add(KeyboardPreferences.LANG_EN);
        return codes.toArray(new String[0]);
    }

    private EmojiSearch.Index emojiSearchIndex(String code) {
        synchronized (emojiSearchIndexes) {
            if (emojiSearchIndexes.containsKey(code)) return emojiSearchIndexes.get(code);
            EmojiSearch.Index idx = null;
            try (java.io.InputStream in = getAssets().open("emoji_kw/" + code + ".txt")) {
                idx = EmojiSearch.parse(in);
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "emojiSearchIndex(" + code + ")", e);
            }
            emojiSearchIndexes.put(code, idx);
            return idx;
        }
    }

    /** Shown in the emoji search before anything is typed, after the recently used ones. */
    private static final String[] QUICK_EMOJI = {
            "😂", "❤️", "🤣", "👍", "😭", "🙏", "😘", "🥰", "😍", "😊", "🎉", "😁",
            "💕", "🥺", "😅", "🔥", "😢", "🤔", "😆", "🤗", "😉", "👏", "💯", "😎"};

    private void refreshEmojiSearchResults() {
        if (emojiSearchResultsRow == null) return;
        emojiSearchResultsRow.removeAllViews();
        String q = gifQueryBuilder.toString().trim();
        List<String> recents = keyboardPrefs.getDisplayRecentEmojis();
        List<String> results;
        if (q.isEmpty()) {
            // Nothing typed yet: the most used emoji for a quick pick (recent ones first, then
            // the everyday favourites); typing replaces them with the matches.
            java.util.LinkedHashSet<String> quick = new java.util.LinkedHashSet<>(recents);
            quick.addAll(Arrays.asList(QUICK_EMOJI));
            results = new ArrayList<>(quick);
            if (results.size() > QUICK_EMOJI.length) results = results.subList(0, QUICK_EMOJI.length);
        } else {
            List<EmojiSearch.Index> indexes = new ArrayList<>();
            for (String c : emojiSearchLangCodes()) indexes.add(emojiSearchIndex(c));
            String lang = keyboardView != null ? keyboardView.getActiveLanguageCode() : null;
            results = EmojiGlyphs.shown(EmojiSearch.search(indexes, q, EmojiSuggester.suggestFor(q, lang), recents, 60)
                    .toArray(new String[0]));
            if (results.isEmpty()) {
                TextView none = new TextView(this);
                none.setText(uiText("لا توجد نتائج", "No emoji found", "No se encontraron emojis"));
                none.setTextColor(subC());
                none.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                none.setGravity(Gravity.CENTER_VERTICAL);
                none.setPadding(dp(8), 0, dp(8), 0);
                emojiSearchResultsRow.addView(none, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        }
        int tone = keyboardPrefs.getEmojiSkinTone();
        for (String em : results) {
            final String shown = (!q.isEmpty() && tone != 0 && supportsSkinTone(em)
                    && EmojiGlyphs.canDraw(withSkinTone(em, tone))) ? withSkinTone(em, tone) : em;
            TextView tv = new TextView(this);
            tv.setText(shown);
            tv.setGravity(Gravity.CENTER);
            tv.setIncludeFontPadding(false);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
            tv.setOnClickListener(v -> {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) {
                    finishBanglaComposing();
                    ic.commitText(shown, 1);
                }
                soundController.playKeyClick();
                keyboardPrefs.recordUsedEmoji(shown);
                refreshQuickEmojiStrip();
            });
            emojiSearchResultsRow.addView(tv, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if (emojiSearchResultsScroll != null) emojiSearchResultsScroll.scrollTo(0, 0);
    }

    private void updateGifSearchBoxDisplay(String query) {
        if (gifSearchBox == null) return;
        boolean hasQuery = query != null && !query.isEmpty();
        if (hasQuery) {
            gifSearchBox.setText(query);
            gifSearchBox.setTextColor(labelC());
        } else {
            gifSearchBox.setText(gifSearchHintText());
            gifSearchBox.setTextColor((labelC() & 0x00FFFFFF) | 0xD0000000);
        }
        if (gifSearchClearBtn != null) gifSearchClearBtn.setVisibility(hasQuery ? View.VISIBLE : View.GONE);
    }

    private void reloadGifPanelIfVisible() {
        if (!gifPanelShown) return;
        String q = gifLastQuery == null ? "" : gifLastQuery;
        loadGifResults(q.isEmpty(), q);
    }

    /** The trending GIFs last loaded, shown again without the network for a while. */
    private List<KlipyClient.GifResult> gifTrending;
    private long gifTrendingAt;
    private static final long GIF_TRENDING_KEEP_MS = 60L * 60L * 1000L;

    private void loadGifResults(boolean trending, String query) {
        gifLastLoadedLangCode = keyboardView != null ? keyboardView.getActiveLanguageCode() : KeyboardPreferences.LANG_EN;
        if (gifStatusText != null) {
            gifStatusText.setText(uiText("جاري التحميل...", "Loading...", "Cargando..."));
            gifStatusText.setVisibility(View.VISIBLE);
        }
        if (gifGrid != null) gifGrid.removeAllViews();
        boolean isTrending = trending || query.isEmpty();
        final int gen = ++gifGen;
        gifPage = 1;
        gifHasMore = false;
        gifLoadingMore = false;
        gifMainGrid = null;
        KlipyClient.Callback cb = (results, error) -> {
            updateGifAttributionBar();
            if (isTrending && !kept && error == null && !results.isEmpty()) {
                gifTrending = results;
                gifTrendingAt = SystemClock.elapsedRealtime();
            }
            if (gifGrid == null || gifStatusText == null || gen != gifGen) return;
            if (error != null) {
                gifStatusText.setText(uiText("تعذّر التحميل: ", "Couldn't load: ", "No se pudo cargar: ") + error);
                gifStatusText.setVisibility(View.VISIBLE);
                return;
            }
            // A reply for a tab or search the user has since left is dropped.
            if (gifTab == GIF_TAB_RECENT || !query.equals(gifLastQuery)) return;
            if (results.isEmpty()) {
                gifStatusText.setText(uiText("ما فيه نتائج", "No results", "Sin resultados"));
                gifStatusText.setVisibility(View.VISIBLE);
                return;
            }
            gifStatusText.setVisibility(View.GONE);
            gifHasMore = true;
            fillGifSections(new ArrayList<>(), results, !isTrending);
        };
        if (isTrending) loadTrendingGifs(cb);
        else KlipyClient.search(query, 1, cb);
    }

    /** The trending GIFs: the kept ones while they are fresh. */
    private void loadTrendingGifs(KlipyClient.Callback cb) {
        if (gifTrending != null && SystemClock.elapsedRealtime() - gifTrendingAt < GIF_TRENDING_KEEP_MS) {
            cb.onResult(gifTrending, null);
            return;
        }
        KlipyClient.trending(1, (results, error) -> {
            if (error == null && !results.isEmpty()) {
                gifTrending = results;
                gifTrendingAt = SystemClock.elapsedRealtime();
            }
            cb.onResult(results, error);
        });
    }

    // ---- More GIFs as the grid is scrolled near its end, a page at a time, as GIF pickers do. ----
    private int gifGen = 0;
    private int gifPage = 1;
    private boolean gifHasMore = false;
    private boolean gifLoadingMore = false;
    /** The trending or search grid that further pages are added to (null on the recent tab). */
    private LinearLayout gifMainGrid;

    /** A GIF or sticker tile's picture, loaded only while the tile is on or near the screen. */
    private static final class MovingTile {
        final String url;
        boolean loaded;
        MovingTile(String url) { this.url = url; }
    }

    /**
     * Loads the pictures of tiles on the screen and a screen above and below it, and lets go of
     * the rest, as a recycling list does: however far the grid grows, only about three screens
     * of moving pictures are decoded and playing at a time.
     */
    private void loadNearTiles(ScrollView scroll) {
        if (scroll == null || scroll.getChildCount() == 0 || scroll.getHeight() == 0) return;
        int h = scroll.getHeight();
        loadNearTiles(scroll.getChildAt(0), 0, scroll.getScrollY() - h, scroll.getScrollY() + 2 * h);
    }

    private void loadNearTiles(View v, int y, int from, int to) {
        Object tag = v.getTag();
        if (tag instanceof MovingTile) {
            showTile((ImageView) v, y + v.getHeight() > from && y < to);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                loadNearTiles(c, y + c.getTop(), from, to);
            }
        }
    }

    /** Loads a tile's picture, or lets go of it. */
    private void showTile(ImageView v, boolean near) {
        MovingTile tile = (MovingTile) v.getTag();
        if (near == tile.loaded) return;
        tile.loaded = near;
        try {
            if (near) {
                Glide.with(this).load(tile.url)
                        .disallowHardwareConfig()   // the search field's strip is drawn into a picture as it closes
                        .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(160))
                        .into(v);
            } else {
                Glide.with(this).clear(v);
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "showTile()", e);
        }
    }

    /** The scroll is within about a screen of its content's end. */
    private boolean nearScrollEnd(ScrollView scroll) {
        if (scroll == null || scroll.getChildCount() == 0) return false;
        int left = scroll.getChildAt(0).getBottom() - (scroll.getScrollY() + scroll.getHeight());
        return left < Math.max(dp(300), scroll.getHeight());
    }

    /** Pages of GIFs or stickers one grid grows to (KLIPY's 50 each): enough to browse, and the
     *  grid stays light to scroll. */
    private static final int KLIPY_MAX_PAGES = 4;

    /** "Loading..." under a grid while its next page loads, in the panels' own status style. */
    private View loadingMoreView() {
        TextView t = new TextView(this);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(subC());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        t.setText(uiText("جاري التحميل...", "Loading...", "Cargando..."));
        t.setPadding(dp(16), dp(14), dp(16), dp(6));
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private static void removeFromParent(View v) {
        if (v != null && v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
    }

    private View gifMoreSpinner;

    private void loadMoreGifs() {
        if (gifLoadingMore || !gifHasMore || gifMainGrid == null || gifTab == GIF_TAB_RECENT || gifLastQuery == null
                || gifPage >= KLIPY_MAX_PAGES) return;
        gifLoadingMore = true;
        removeFromParent(gifMoreSpinner);
        gifMoreSpinner = loadingMoreView();
        gifGrid.addView(gifMoreSpinner);
        final int gen = gifGen;
        final int page = gifPage + 1;
        KlipyClient.Callback cb = (results, error) -> {
            if (gen != gifGen) return;
            gifLoadingMore = false;
            removeFromParent(gifMoreSpinner);
            gifMoreSpinner = null;
            // An error or an empty page ends the list; a new tab or search starts it again.
            if (error != null || results.isEmpty() || gifMainGrid == null) {
                gifHasMore = false;
                return;
            }
            gifPage = page;
            addGifTiles(gifMainGrid, results);
        };
        if (gifLastQuery.isEmpty()) {
            KlipyClient.trending(page, cb);
        } else {
            KlipyClient.search(gifLastQuery, page, cb);
        }
    }

    private static final int GIF_GRID_COLUMNS = 3;
    /** About the width of a GIF tile on a phone (three across). */
    private static final int GIF_PHONE_CELL_DP = 135;
    private static final int GIF_GAP_DP = 6;
    private static final int GIF_ROW_GAP_DP = 8;

    // ---- The GIF tab's row of tabs, like the :-) tab's: recent GIFs, then common searches. ----
    private static final int GIF_TAB_NONE = -2;
    private static final int GIF_TAB_RECENT = -1;
    private static final int GIF_TAB_TRENDING = 0;
    /** Arabic, English, Spanish name, then the search sent to KLIPY (English: its tags are). */
    private static final String[][] GIF_TAB_WORDS = {
        {"الرائج", "Trending", "Tendencias", ""},
        {"ضحك", "Haha", "Jaja", "haha"},
        {"حب", "Love", "Amor", "love"},
        {"حزين", "Sad", "Triste", "sad"},
        {"سعيد", "Happy", "Feliz", "happy"},
        {"شكراً", "Thank you", "Gracias", "thank you"},
        {"مرحباً", "Hello", "Hola", "hello"},
        {"نعم", "Yes", "Sí", "yes"},
        {"لا", "No", "No", "no"},
        {"واو", "Wow", "Wow", "wow"},
        {"غاضب", "Angry", "Enojo", "angry"},
        {"رقص", "Dance", "Baile", "dance"},
        {"مبروك", "Congrats", "Felicidades", "congratulations"},
        {"صباح الخير", "Good morning", "Buenos días", "good morning"},
        {"تصبح على خير", "Good night", "Buenas noches", "good night"},
        {"حضن", "Hug", "Abrazo", "hug"},
        {"آسف", "Sorry", "Perdón", "sorry"},
        {"ملل", "Bored", "Aburrido", "bored"},
        {"تصفيق", "Applause", "Aplausos", "applause"},
    };
    private int gifTab = GIF_TAB_TRENDING;
    private LinearLayout gifTabRow;
    private ModernIconView gifRecentTab;
    private HorizontalScrollView gifTabScroll;
    private final List<TextView> gifTabViews = new ArrayList<>();

    private View buildGifTabRow() {
        LinearLayout row = new LinearLayout(this);
        gifTabRow = row;
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lpRow = new LinearLayout.LayoutParams(0, dp(34), 1f);
        lpRow.leftMargin = dp(6);
        row.setLayoutParams(lpRow);

        gifRecentTab = new ModernIconView(this, ModernIconView.ICON_CLOCK_RECENT, labelC(), Color.TRANSPARENT);
        gifRecentTab.setStyle(0.66f, 1.7f);
        gifRecentTab.setContentDescription("Recent");
        gifRecentTab.setOnClickListener(v -> {
            soundController.playKeyClick();
            showGifTab(GIF_TAB_RECENT);
        });
        row.addView(gifRecentTab, new LinearLayout.LayoutParams(dp(40), dp(34)));

        gifTabScroll = new HorizontalScrollView(this);
        gifTabScroll.setHorizontalScrollBarEnabled(false);
        gifTabScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        // The row fades out at an edge it can scroll past, so a cut word reads as "more this way".
        gifTabScroll.setHorizontalFadingEdgeEnabled(true);
        gifTabScroll.setFadingEdgeLength(dp(24));
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        gifTabViews.clear();
        for (int i = 0; i < GIF_TAB_WORDS.length; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(1);
            t.setIncludeFontPadding(false);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            t.setPadding(dp(12), 0, dp(12), 0);
            t.setOnClickListener(v -> {
                soundController.playKeyClick();
                showGifTab(idx);
            });
            gifTabViews.add(t);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
            lp.leftMargin = dp(1);
            lp.rightMargin = dp(1);
            tabs.addView(t, lp);
        }
        gifTabScroll.addView(tabs);
        row.addView(gifTabScroll, new LinearLayout.LayoutParams(0, dp(34), 1f));
        return row;
    }

    /** Opens a tab of the GIF page: the recent GIFs (no network needed), trending, or a common search. */
    private void showGifTab(int tab) {
        if (gifGrid == null) return;
        if (gifSearchBox != null) updateGifSearchBoxDisplay("");
        gifLastQuery = tab > GIF_TAB_TRENDING ? GIF_TAB_WORDS[tab][3] : "";
        selectGifTab(tab);
        if (gifScroll != null) gifScroll.scrollTo(0, 0);
        if (tab == GIF_TAB_RECENT) {
            gifGen++;
            gifHasMore = false;
            gifLoadingMore = false;
            gifMainGrid = null;
            List<KlipyClient.GifResult> recents = new ArrayList<>();
            for (String[] g : keyboardPrefs.getRecentGifs()) {
                recents.add(new KlipyClient.GifResult(g[0], g[1], Integer.parseInt(g[2]), Integer.parseInt(g[3])));
            }
            if (gifStatusText != null) {
                // An empty Recent tab says so, as the emoji page does.
                gifStatusText.setText(uiText("لا توجد GIF مستخدمة حديثاً", "No recent GIFs yet", "Aún no hay GIF recientes"));
                gifStatusText.setVisibility(recents.isEmpty() ? View.VISIBLE : View.GONE);
            }
            fillGifSections(recents, new ArrayList<>(), false);
        } else {
            loadGifResults(tab == GIF_TAB_TRENDING, gifLastQuery);
        }
    }

    /** Marks the tab shown, as the :-) tab marks its own. */
    private void selectGifTab(int tab) {
        gifTab = tab;
        refreshGifTabColors();
        if (tab >= 0 && tab < gifTabViews.size() && gifTabScroll != null) {
            final View sel = gifTabViews.get(tab);
            gifTabScroll.post(() -> gifTabScroll.smoothScrollTo(
                    Math.max(0, sel.getLeft() - (gifTabScroll.getWidth() - sel.getWidth()) / 2), 0));
        }
    }

    private void refreshGifTabColors() {
        if (gifTabRow == null) return;
        gifRecentTab.setColors(labelC(), Color.TRANSPARENT);
        gifRecentTab.setBackground(gifTab == GIF_TAB_RECENT ? roundedBg(pressedC(), 12) : null);
        gifRecentTab.setAlpha(gifTab == GIF_TAB_RECENT ? 1f : 0.7f);
        for (int i = 0; i < gifTabViews.size(); i++) {
            TextView t = gifTabViews.get(i);
            boolean on = i == gifTab;
            t.setTextColor(on ? labelC() : subC());
            t.setBackground(on ? roundedBg(pressedC(), 12) : null);
        }
    }

    private void fillGifSections(List<KlipyClient.GifResult> recents, List<KlipyClient.GifResult> main, boolean isSearch) {
        gifFilledWidth = gifGridWidth();
        gifGrid.removeAllViews();
        if (!recents.isEmpty()) {
            TextView recentHeader = gifSectionHeader(uiText("آخر ما استخدمته", "Recently used", "Usados recientemente"));
            recentHeader.append(uiText("  •  اضغط مطولاً على أي GIF لحذفه",
                    "  •  Long-press any GIF to delete it",
                    "  •  Mantén pulsado un GIF para eliminarlo"));
            gifGrid.addView(recentHeader);
            gifGrid.addView(buildGifRow(recents, true));
        }
        if (!main.isEmpty()) {
            String title = isSearch
                    ? uiText("نتائج البحث", "Search results", "Resultados de búsqueda")
                    : uiText("شائع الآن", "Trending now", "Tendencias");
            gifGrid.addView(gifSectionHeader(title));
            gifMainGrid = buildGifRow(main, false);
            gifGrid.addView(gifMainGrid);
        }
    }

    private TextView gifSectionHeader(String text) {
        TextView title = new TextView(this);
        title.setText(text);
        title.setTextColor(subC());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(8), dp(10), dp(8), dp(4));
        return title;
    }

    /** The GIF grid's width inside its side margins. */
    private int gifGridWidth() {
        return keyboardLayoutWidth() - gifGrid.getPaddingLeft() - gifGrid.getPaddingRight();
    }

    /** Columns of a grid of moving pictures: as many as keep each about its size on a phone
     *  (three GIFs, four stickers across a phone), so a wide screen shows more of them instead
     *  of larger ones, which are slower to draw while they play. */
    private int movingGridColumns(int width, int phoneColumns, int phoneCellDp) {
        return Math.max(phoneColumns, Math.round(width / (float) dp(phoneCellDp)));
    }

    /** A GIF's height in a column this wide: its own shape, kept between 1:2 and 2:1 so a very
     *  long or wide one doesn't take over the column; square when its size is unknown. */
    private static int gifTileHeight(KlipyClient.GifResult gif, int cellW) {
        if (gif.width <= 0 || gif.height <= 0) return cellW;
        float ratio = Math.max(0.5f, Math.min(2f, gif.height / (float) gif.width));
        return Math.round(cellW * ratio);
    }

    /** GIFs in their own shapes, in columns of equal width: each goes under the shortest column
     *  (the masonry layout of GIF pickers), so the columns end close to one another. */
    private LinearLayout buildGifRow(List<KlipyClient.GifResult> results, boolean isRecent) {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        grid.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // Inside the same side margins as the emoji grid.
        int gap = dp(GIF_GAP_DP);
        int availW = gifGridWidth();
        final int cols = movingGridColumns(availW, GIF_GRID_COLUMNS, GIF_PHONE_CELL_DP);
        int cellW = Math.max(dp(64), (availW - gap * (cols - 1)) / cols);
        int rest = availW - cellW * cols - gap * (cols - 1);
        if (rest > 0) grid.setPadding(rest / 2, 0, rest - rest / 2, 0); // equal edges after rounding
        GifColumns gc = new GifColumns(cols, cellW, isRecent);
        for (int c = 0; c < cols; c++) {
            gc.columns[c] = new LinearLayout(this);
            gc.columns[c].setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(cellW, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = c == 0 ? 0 : gap;
            grid.addView(gc.columns[c], clp);
        }
        grid.setTag(gc);
        addGifTiles(grid, results);
        return grid;
    }

    /** A masonry grid's columns, how tall each has grown, and the GIFs already in it. */
    private static final class GifColumns {
        final LinearLayout[] columns;
        final int[] heights;
        final int cellW;
        final boolean isRecent;
        final java.util.Set<String> shown = new java.util.HashSet<>();
        GifColumns(int cols, int cellW, boolean isRecent) {
            columns = new LinearLayout[cols];
            heights = new int[cols];
            this.cellW = cellW;
            this.isRecent = isRecent;
        }
    }

    /** Adds GIFs under the shortest columns of a grid from buildGifRow, skipping any already in it. */
    private void addGifTiles(LinearLayout grid, List<KlipyClient.GifResult> results) {
        GifColumns gc = (GifColumns) grid.getTag();
        LinearLayout[] columns = gc.columns;
        int[] heights = gc.heights;
        int cols = columns.length;
        int cellW = gc.cellW;
        boolean isRecent = gc.isRecent;
        int rowGap = dp(GIF_ROW_GAP_DP);
        for (final KlipyClient.GifResult gif : results) {
            if (!gc.shown.add(gif.fullUrl)) continue;
            int col = 0;
            for (int c = 1; c < cols; c++) if (heights[c] < heights[col]) col = c;
            int h = gifTileHeight(gif, cellW);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cellW, h);
            // Gaps only between tiles; down a column a little further apart than across.
            lp.topMargin = heights[col] == 0 ? 0 : rowGap;
            heights[col] += lp.topMargin + h;
            iv.setLayoutParams(lp);
            iv.setBackground(roundedBg(panelButtonC(), 6));
            iv.setClipToOutline(true);
            iv.setTag(new MovingTile(gif.previewUrl));
            iv.setOnClickListener(v -> {
                keyboardPrefs.recordUsedGif(gif.previewUrl, gif.fullUrl, gif.width, gif.height);
                sendGif(gif.fullUrl);
            });
            if (isRecent) {
                iv.setOnLongClickListener(v -> {
                    soundController.playKeyClick();
                    keyboardPrefs.removeRecentGif(gif.fullUrl);
                    int y = gifScroll != null ? gifScroll.getScrollY() : 0;
                    showGifTab(keyboardPrefs.getRecentGifs().isEmpty() ? GIF_TAB_TRENDING : GIF_TAB_RECENT);
                    if (gifScroll != null && gifTab == GIF_TAB_RECENT) gifScroll.post(() -> gifScroll.scrollTo(0, y));
                    return true;
                });
            }
            columns[col].addView(iv);
        }
    }

    private void sendGif(String url) {
        soundController.playKeyClick();
        ioExecutor.execute(() -> {
            String fileName = GifDownloadCache.downloadBlocking(this, url);
            uiHandler.post(() -> {
                if (fileName == null) {
                    showKbToast(uiText("تعذّر تحميل الصورة المتحركة", "Couldn't load GIF", "No se pudo cargar el GIF"));
                    return;
                }
                Uri uri = Uri.parse("content://" + GifCacheProvider.AUTHORITY + "/" + fileName);
                boolean committedInline = false;
                EditorInfo info = getCurrentInputEditorInfo();
                InputConnection ic = getCurrentInputConnection();
                if (Build.VERSION.SDK_INT >= 25 && ic != null && info != null && info.contentMimeTypes != null) {
                    for (String mime : info.contentMimeTypes) {
                        if (mime != null && (mime.equalsIgnoreCase("image/gif") || mime.equalsIgnoreCase("image/*"))) {
                            try {
                                grantUriPermission(info.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                InputContentInfo ici = new InputContentInfo(uri,
                                        new ClipDescription("GIF", new String[]{"image/gif"}), null);
                                committedInline = ic.commitContent(ici, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
                            } catch (Exception e) {
                                AppLogger.log("BlackBerryImeService", "sendGif()", e);
                            }
                            break;
                        }
                    }
                }
                if (!committedInline) {
                    try {
                        ClipData cd = ClipData.newUri(getContentResolver(), "GIF", uri);
                        if (clipboardManager != null) clipboardManager.setPrimaryClip(cd);
                        showKbToast(uiText("تم نسخ الصورة المتحركة — اضغط لصق هنا",
                                "GIF copied — paste it here",
                                "GIF copiado — toca para pegarlo aquí"));
                    } catch (Exception e) {
                        AppLogger.log("BlackBerryImeService", "sendGif()", e);
                    }
                }
            });
        });
    }

    private void updateActiveEmojiTabFromScroll(int scrollY) {
        if (suppressEmojiTabScrollSync) return;
        int active = 0;
        for (int i = 0; i < emojiSectionHeaders.size(); i++) {
            if (emojiSectionHeaders.get(i).getTop() <= scrollY + dp(24)) active = i;
        }
        if (active != activeEmojiCategory) updateEmojiTabHighlight(active);
    }

    /** The selection sits snugly around the category icon, not across the whole tab cell. */
    private android.graphics.drawable.Drawable fittedTabBg() {
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(pressedC());
        pill.setCornerRadius(dp(12));
        pill.setSize(dp(36), dp(30));
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{pill});
        ld.setLayerGravity(0, Gravity.CENTER);
        ld.setLayerSize(0, dp(36), dp(30));
        return ld;
    }

    private void updateEmojiTabHighlight(int index) {
        activeEmojiCategory = index;
        for (int i = 0; i < emojiTabViews.size(); i++) {
            View tab = emojiTabViews.get(i);
            if (i == index) {
                tab.setBackground(activeDrawerTabBg());
                tab.setAlpha(1.0f);
            } else {
                tab.setBackgroundColor(Color.TRANSPARENT);
                tab.setAlpha(0.60f);
            }
        }

        if (kaomojiTabView != null) {
            kaomojiTabView.setBackgroundColor(Color.TRANSPARENT);
            kaomojiTabView.setAlpha(0.60f);
        }
        if (gifTabView != null) {
            gifTabView.setBackgroundColor(Color.TRANSPARENT);
            gifTabView.setAlpha(0.60f);
        }
        selectEmojiBarTab(false);
    }

    /** The tool tiles' pages: a swipe or a flick in either direction moves one whole page,
     *  the way a ViewPager snaps, and the dots follow. */
    private static final class ToolsPager extends HorizontalScrollView {
        interface PageListener { void onPage(int page); }
        private PageListener listener;
        private boolean flung;
        private int startPage;

        ToolsPager(android.content.Context context) {
            super(context);
            setHorizontalScrollBarEnabled(false);
            setOverScrollMode(View.OVER_SCROLL_NEVER);
            setFillViewport(true);
        }

        void setPageListener(PageListener l) {
            listener = l;
        }

        private int pageCount() {
            View child = getChildAt(0);
            return child == null || getWidth() == 0 ? 1 : Math.max(1, Math.round(child.getWidth() / (float) getWidth()));
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && getWidth() > 0) {
                startPage = Math.round(getScrollX() / (float) getWidth());
            }
            return super.onInterceptTouchEvent(e);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN && getWidth() > 0) startPage = Math.round(getScrollX() / (float) getWidth());
            if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) flung = false;
            boolean handled = super.onTouchEvent(e);
            if ((act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) && !flung && getWidth() > 0) {
                // A slow swipe past a fifth of the page still turns it.
                float moved = getScrollX() - startPage * getWidth();
                int dir = Math.abs(moved) > getWidth() / 5f ? (moved > 0 ? 1 : -1) : 0;
                goTo(startPage + dir);
            }
            return handled;
        }

        @Override
        public void fling(int velocityX) {
            if (getWidth() == 0) return;
            flung = true;
            goTo(startPage + (velocityX > 0 ? 1 : -1));
        }

        /** One page left (-1) or right (1) from the page showing. */
        void turnPage(int dir) {
            if (getWidth() == 0) return;
            goTo(Math.round(getScrollX() / (float) getWidth()) + dir);
        }

        private void goTo(int page) {
            int dest = Math.max(0, Math.min(pageCount() - 1, page));
            smoothScrollTo(dest * getWidth(), 0);
            if (listener != null) listener.onPage(dest);
        }
    }
}
