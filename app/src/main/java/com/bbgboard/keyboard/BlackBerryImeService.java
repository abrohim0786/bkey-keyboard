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

    /** API 30+ code kept in its own class so older phones never load it. */
    @TargetApi(Build.VERSION_CODES.R)
    private static final class NavBarSpace {
        static void reserve(View root) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets nav = insets.getInsets(android.view.WindowInsets.Type.navigationBars());
                // 75% of the bar's height under the keyboard matches where it sits on Android 14.
                int bottom = Math.round(nav.bottom * 0.75f);
                if (v.getPaddingLeft() != nav.left || v.getPaddingRight() != nav.right || v.getPaddingBottom() != bottom) {
                    v.setPadding(nav.left, v.getPaddingTop(), nav.right, bottom);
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

    /** Forgets any word being typed in English letters without touching the text on screen. */
    private void resetRomanComposing() {
        composer().reset();
        if (hindiComposer != null) hindiComposer.reset();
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
    private BlackBerryKeyboardView keyboardView;

    private static final java.util.Set<String> APPEARANCE_PREF_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "theme_mode", "auto_day_theme", "auto_night_theme", "auto_trigger_mode",
            "auto_night_start_minutes", "auto_night_end_minutes",
            "custom_bg_enabled", "custom_bg_dim", "custom_bg_blur", "custom_bg_key_alpha", "custom_bg_version",
            "rgb_led_mode", "rgb_led_palette", "rgb_single_color", "rgb_led_speed",
            "rgb_led_brightness", "rgb_tap_wave", "rgb_swipe_trail", "rgb_auto_battery_saver",
            "theme_follow_system", "keyboard_style", "key_font", "enter_color",
            "key_font_scale", "keyboard_scale", "suggestion_bar_scale", "suggestion_text_level"));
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
        if ("enabled_languages".equals(key) || "hide_emoji_key".equals(key) || "emoji_key_line_icon".equals(key) || "space_swipe_lang_enabled".equals(key)
                || "split_keyboard_mode".equals(key) || "french_layout".equals(key) || "dutch_layout".equals(key)
                || "bangla_layout".equals(key) || "urdu_layout".equals(key) || "hindi_layout".equals(key) || "turkish_layout".equals(key)
                || "czech_layout".equals(key)) {
            // Languages turned on/off or reordered in Settings apply to the open keyboard at once.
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
        if ("custom_klipy_api_key".equals(key)) {
            if (keyboardView != null) keyboardView.post(this::reloadGifPanelIfVisible);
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
        if (key == null || !APPEARANCE_PREF_KEYS.contains(key)) return;
        if (keyboardView != null) {
            keyboardView.reloadAppearanceFromPrefs();
            keyboardView.invalidate();
            boolean liveRgbTweak = "rgb_led_speed".equals(key) || "rgb_tap_wave".equals(key)
                    || "rgb_led_mode".equals(key) || "rgb_led_palette".equals(key)
                    || "rgb_single_color".equals(key) || "rgb_led_brightness".equals(key)
                    || "rgb_swipe_trail".equals(key) || "rgb_auto_battery_saver".equals(key)
                    || "custom_bg_dim".equals(key) || "custom_bg_blur".equals(key)
                    || "custom_bg_key_alpha".equals(key);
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
    private LinearLayout privacyPill;
    private View oneHandHeaderBtn;
    // Mic in the clipboard header: shown only when the suggestion-bar mic is turned off.
    private View clipMicHeaderBtn;
    private View clipSettingsHeaderBtn;
    private View clipResizeHeaderBtn;
    private View clipEditHeaderBtn;
    private View clipOverflowHeaderBtn;
    private View clipListFrame;
    private View textEditPanel;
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
    private LinearLayout writingToolsDrawerView;
    private TextView writingToolsBadgeTv;
    private TextView writingToolsCursorLockBtn;
    private TextView writingToolsPreviewTv;
    private LinearLayout writingToolsShimmerBox;
    private LinearLayout writingToolsDotsRow;
    private TextView writingToolsUseBtn;
    private final List<TextView> writingToolsModeCards = new ArrayList<>();
    private final List<String> writingToolsSuggestions = new ArrayList<>();
    private int writingToolsPageIndex = 0;
    private int writingToolsActiveAction = WritingToolsEngine.ACTION_PROOFREAD;
    private boolean writingToolsCursorLocked = false;
    private boolean writingToolsReplacingSelection = false;
    private String writingToolsOriginalSource = "";
    private int writingToolsReplaceBeforeLen = 0;
    private int writingToolsRequestToken = 0;
    private float writingToolsSwipeStartX = 0f;
    private android.animation.ObjectAnimator writingToolsShimmerAnim;
    private WritingToolsEngine.GrammarChip activeGrammarChip = null;
    private int activeGrammarChipSlot = -1;
    private LinearLayout fontPickerDrawerView;
    private String lastGlidedWord = null;
    private String lastGlidedCommitText = null;
    private List<String> lastGlidedCandidates = java.util.Collections.emptyList();
    private static final int EDITOR_CONTEXT_NONE = 0;
    private static final int EDITOR_CONTEXT_URL = 1;
    private static final int EDITOR_CONTEXT_EMAIL = 2;
    private static final int EDITOR_CONTEXT_CODE = 3;
    private int activeEditorContext = EDITOR_CONTEXT_NONE;
    private static final long SMART_REPLY_CLIP_MS = 20_000L;
    private String smartReplySourceMsg = null;
    private long smartReplySourceTime = 0L;
    private List<String> smartReplySuggestions = java.util.Collections.emptyList();
    private boolean smartReplyLoading = false;
    private boolean smartReplyStripActive = false;
    private int smartReplyToken = 0;
    private LinearLayout quickEmojiStripView;
    private LinearLayout quickEmojiRow;
    private LinearLayout floatingHandleBar;
    private float floatingDragStartRawX = 0f;
    private float floatingDragStartRawY = 0f;
    private int floatingStartOffsetX = 0;
    private int floatingStartOffsetY = 0;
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
    private TextView clipAbcBackLabel;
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
    private LinearLayout gifAttributionBar;
    private TextView gifQueryDisplay;
    private LinearLayout gifBarRowView;
    private TextView gifCancelBtnView;
    // Emoji search reuses the GIF search bar above the keyboard: the typed words sit at the
    // start of the bar and the matching emoji scroll beside them, so the emoji grid loses no space.
    private boolean emojiSearchMode = false;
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
        if (prefix == null || !prefix.isEmpty()) return null;
        if (otpChipWins(ic) && fieldIsEmpty(ic)) return new Object[]{currentOtpCode(), 3, false};
        if (!numericFieldActive && hasValidShotChip() && chipFieldOk(ic)) {
            return new Object[]{uiText("لقطة شاشة", "Screenshot", "Captura"), 2, !editorAcceptsScreenshot()};
        }
        if (!noPasteField && !numericFieldActive && hasValidClipChip() && chipFieldOk(ic)) {
            return new Object[]{clipChipDisplay(clipChipText), 4, false};
        }
        return null;
    }

    private boolean undoAllowed() {
        return keyboardPrefs != null && !passwordFieldActive;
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
        return EMOJI_CAT_TITLES_EN;
    }

    // Index 0 (Recently used) keeps the drawn clock icon; the rest went back to plain emoji
    // glyphs (null marks the one index that isn't an emoji tab).
    private static final String[] EMOJI_CAT_TAB_EMOJI = new String[]{
        null, "🙂", "🤍", "🌒", "🐶", "🧋", "🏎️", "⚠️"
    };

    private static final int[] EMOJI_CAT_ICON_TYPES = new int[]{
        ModernIconView.ICON_CLOCK_RECENT,
        ModernIconView.ICON_EMOJI_SMILE,
        ModernIconView.ICON_HEART,
        ModernIconView.ICON_CRESCENT_MOON,
        ModernIconView.ICON_PAW_PRINT,
        ModernIconView.ICON_CUP_DRINK,
        ModernIconView.ICON_CAR,
        ModernIconView.ICON_HASH_SYMBOLS
    };

    private static final String[][] EMOJI_CATEGORIES = new String[][]{
        new String[]{},
        new String[]{
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
            "🥲", "☺️", "😊", "😇", "🙂", "🙃", "😉", "😌",
            "😍", "🥰", "😘", "😗", "😙", "😚", "😋", "😛",
            "😝", "😜", "🤪", "🤨", "🧐", "🤓", "😎", "🥸",
            "🤩", "🥳", "😏", "😒", "😞", "😔", "😟", "😕",
            "🙁", "☹️", "😣", "😖", "😫", "😩", "🥺", "😢",
            "😭", "😮‍💨", "😤", "😠", "😡", "🤬", "🤯", "😳",
            "🥵", "🥶", "😱", "😨", "😰", "😥", "😓",
            "🤗", "🤔", "🤭", "🤫", "🫡", "🫠",
            "😶", "😶‍🌫️", "😐", "😑", "😬", "🙄", "😯",
            "😦", "😧", "😮", "😲", "🥱", "😴", "🤤", "😪",
            "😵", "😵‍💫", "🤐", "🥴", "🤢", "🤮", "🤧", "😷",
            "🤒", "🤕", "🤑", "🤠", "😈", "👿", "👹", "👺",
            "🤡", "💩", "👻", "💀", "☠️", "👽", "👾", "🤖",
            "🎃", "😺", "😸", "😹", "😻", "😼", "😽", "🙀",
            "😿", "😾", "🙈", "🙉", "🙊"
        },
        new String[]{
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
            "🤎", "❤️‍🔥", "❤️‍🩹", "💔", "❣️", "💕", "💞", "💓",
            "💗", "💖", "💘", "💝", "💟", "💌", "💋", "👍",
            "👎", "👊", "✊", "🤛", "🤜", "👏", "🙌", "🫶",
            "👐", "🤲", "🤝", "🙏", "✍️", "💅", "🤳", "💪",
            "🦾", "🦵", "🦶", "👂", "🦻", "👃", "🧠", "🦷",
            "👀", "👁️", "👅", "👄", "👌", "🤌", "🤏", "✌️",
            "🤞", "🫰", "🤟", "🤘", "🤙", "👈", "👉", "👆",
            "🖕", "👇", "☝️", "👋", "🤚", "🖐️", "✋",
            "🖖", "💯", "💥", "💫",
            "💦", "💨", "🕳️", "💬", "💭", "💤", "👶", "🧒",
            "👦", "👧", "🧑", "👨", "👩", "🧓", "👴", "👵",
            "👨‍👩‍👧‍👦", "🧔", "👳", "🧕", "🥷", "🤴", "👸", "🦸",
            "🦹", "🧙", "🧞", "🚶", "🏃", "💃", "🕺"
        },
        new String[]{
            "🌙", "🌛", "🌜", "🌝", "🌞", "🌕", "🌖", "🌗",
            "🌘", "🌑", "🌒", "🌓", "🌔", "🌟", "⭐", "✨",
            "⚡", "🔥", "☀️", "🌤️", "⛅", "🌥️", "☁️", "🌦️",
            "🌧️", "⛈️", "🌩️", "🌨️", "❄️", "☃️", "⛄", "🌬️",
            "🌪️", "🌫️", "🌈", "☔", "☂️", "💧", "🌊", "🌍",
            "🌎", "🌏", "🪐", "🌠", "🌌", "🕌", "🕋", "📿",
            "🤲", "🕯️", "🪔", "🎉", "🎊", "🎈", "🎁", "🎂",
            "🎀", "🎄", "🎆", "🎇", "🧨", "🏆", "🥇", "🥈",
            "🥉", "🏅", "🎖️", "👑", "💎", "🔔", "🎵", "🎶",
            "🌴", "🌵", "🌾", "🌿", "☘️", "🍀", "🍁", "🍂",
            "🍃", "🌱", "🌲", "🌳", "🪴", "🌸", "🌹", "🥀",
            "🌺", "🌻", "🌼", "🌷", "💐", "🏜️",
            "🏝️", "🏔️", "⛰️", "🌋", "🏕️"
        },
        new String[]{
            "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼",
            "🐻‍❄️", "🐨", "🐯", "🦁", "🐮", "🐷", "🐽", "🐸",
            "🐵", "🐔", "🐧", "🐦", "🐤", "🦆", "🦅", "🦉",
            "🦇", "🐺", "🐗", "🐴", "🦄", "🐝", "🪱", "🐛",
            "🦋", "🐌", "🐞", "🐜", "🪰", "🪲", "🦟", "🦗",
            "🕷️", "🦂", "🐢", "🐍", "🦎", "🦖", "🦕", "🐙",
            "🦑", "🦐", "🦞", "🦀", "🐡", "🐠", "🐟", "🐬",
            "🐳", "🐋", "🦈", "🐊", "🐅", "🐆", "🦓", "🦍",
            "🐘", "🦛", "🦏", "🐪", "🐫", "🦒", "🦘", "🐃",
            "🐂", "🐄", "🐎", "🐖", "🐏", "🐑", "🦙", "🐐",
            "🦌", "🐕", "🐩", "🐈", "🐈‍⬛", "🐓", "🦃", "🦚",
            "🦜", "🦢", "🦩", "🕊️", "🐇", "🦝", "🦨", "🦡",
            "🦫", "🦦", "🦥", "🐁", "🐀", "🐿️", "🦔", "🐾",
            "🐉", "🐲"
        },
        new String[]{
            "☕", "🍵", "🧃", "🥤", "🧋", "🍶", "🍺",
            "🍻", "🥂", "🍷", "🥛", "🍼", "🍯", "🧊", "🍎",
            "🍏", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇", "🍓",
            "🫐", "🍈", "🍒", "🍑", "🥭", "🍍", "🥥", "🥝",
            "🍅", "🍆", "🥑", "🥦", "🥬", "🥒", "🌶️", "🫑",
            "🌽", "🥕", "🧄", "🧅", "🥔", "🍠", "🥐", "🥯",
            "🍞", "🥖", "🥨", "🧀", "🥚", "🍳", "🧈", "🥞",
            "🧇", "🥓", "🥩", "🍗", "🍖", "🌭", "🍔", "🍟",
            "🍕", "🥪", "🥙", "🧆", "🌮", "🌯", "🥗", "🥘",
            "🍲", "🍝", "🍜", "🍛", "🍚", "🍙", "🍘", "🍥",
            "🍣", "🍤", "🍱", "🥟", "🍦", "🍧", "🍨", "🍩",
            "🍪", "🎂", "🍰", "🧁", "🥧", "🍫", "🍬", "🍭",
            "🍮", "🍿", "🥜", "🌰", "🥣", "🍴", "🥄",
            "🔪", "🥢"
        },
        new String[]{
            "🚗", "🚕", "🚙", "🚌", "🚎", "🏎️", "🚓", "🚑",
            "🚒", "🚐", "🛻", "🚚", "🚛", "🚜", "🏍️", "🛵",
            "🚲", "🛴", "🚨", "🚔", "🚍", "🚘", "🚖", "🚆",
            "🚇", "🚊", "🚉", "✈️", "🛫", "🛬", "🚀", "🛸",
            "🚁", "⛵", "🚤", "🛥️", "🚢", "⚓", "⛽", "🚦",
            "🏠", "🏡", "🏢", "🏣", "🏥", "🏦", "🏨", "🏪",
            "🏫", "🏭", "🏰", "🗼", "🗽", "🗺️", "🧭", "📱",
            "📞", "☎️", "💻", "🖥️", "⌨️", "🖨️", "🖱️", "🔋",
            "🔌", "💡", "🔦", "⌚", "⏰", "⏳", "⌛", "📡",
            "📷", "📸", "📹", "🎥", "📺", "📻", "🎙️", "🎧",
            "🎤", "🎮", "🕹️", "🎯", "🎲", "🧩", "⚽", "🏀",
            "🏈", "⚾", "🎾", "🏐", "🏉", "🎱", "🏓", "🏸",
            "🥊", "🥋", "⛳", "🏹", "🎣", "🔑", "🗝️", "🔒",
            "🔓", "🔐", "📌", "📍", "📎", "🖇️", "✏️", "✒️",
            "🖊️", "🖋️", "📝", "📚", "📖", "📒", "📓", "📔",
            "📕", "📗", "📘", "📙", "📂", "📁", "📅", "📆",
            "📈", "📉", "📊", "💰", "💵", "💴", "💶", "💷",
            "💳", "🧾", "🛠️", "🔧", "🔨", "⚙️", "🧰", "🧲",
            "💣", "🧪", "💊", "💉", "🩺", "🧬", "🔬", "🔭",
            "🛒", "🛍️", "🎒", "👜", "👛", "👓", "🕶️", "👕",
            "👖", "👗", "👟", "👠", "🧢", "👒", "💍", "🌂",
            "🧹", "🧺", "🛏️", "🚪", "🪑", "🚿", "🛁", "🧼",
            "🪥"
        },
        new String[]{
            "✅", "❌", "❎", "❓", "❔", "❗", "❕", "‼️",
            "⁉️", "⚠️", "⛔", "🚫", "🚭", "🔞", "📵", "♻️",
            "✔️", "➕", "➖", "➗", "✖️", "💲", "™️", "©️",
            "®️", "🔴", "🟠", "🟡", "🟢", "🔵", "🟣", "⚫",
            "⚪", "🟤", "🔺", "🔻", "🔸", "🔹", "🔶", "🔷",
            "⬛", "⬜", "◼️", "◻️", "▶️", "⏸️", "⏹️", "⏺️",
            "⏭️", "⏮️", "⏩", "⏪", "🔀", "🔁", "🔂", "🔄",
            "🔃", "⬆️", "⬇️", "⬅️", "➡️", "↗️", "↘️", "↙️",
            "↖️", "↕️", "↔️", "↩️", "↪️", "🔙", "🔚", "🔛",
            "🔜", "🔝", "☑️", "🔘", "🔳", "🔲", "ℹ️", "Ⓜ️",
            "🆗", "🆒", "🆕", "🆓", "🆙", "🆘", "🔤", "🔠",
            "🔡", "🔢", "#️⃣", "*️⃣", "0️⃣", "1️⃣", "2️⃣", "3️⃣",
            "4️⃣", "5️⃣", "6️⃣", "7️⃣", "8️⃣", "9️⃣", "🔟", "☪️",
            "✡️", "☮️", "✝️", "☯️", "♾️", "🔱", "⚜️", "🏁",
            "🚩", "🎌", "🏴", "🏳️", "🏳️‍🌈", "🇸🇦", "🇦🇪", "🇰🇼",
            "🇶🇦", "🇧🇭", "🇴🇲", "🇾🇪", "🇯🇴", "🇮🇶", "🇸🇾", "🇱🇧",
            "🇵🇸", "🇪🇬", "🇸🇩", "🇱🇾", "🇹🇳", "🇩🇿", "🇲🇦", "🇲🇷",
            "🇸🇴", "🇹🇷", "🇮🇷", "🇵🇰", "🇮🇳", "🇺🇸", "🇬🇧", "🇫🇷",
            "🇩🇪", "🇪🇸", "🇮🇹", "🇧🇷", "🇦🇷", "🇨🇳", "🇯🇵", "🇰🇷",
            "🇷🇺", "🇨🇦", "🇦🇺", "🇺🇳",
            "🇿🇦", "🇳🇬", "🇰🇪", "🇪🇹", "🇬🇭", "🇸🇳", "🇨🇮", "🇨🇲",
            "🇺🇬", "🇹🇿", "🇿🇼", "🇮🇩", "🇲🇾", "🇸🇬", "🇹🇭", "🇻🇳",
            "🇵🇭", "🇧🇩", "🇱🇰", "🇳🇵", "🇦🇫", "🇰🇿", "🇺🇿", "🇦🇿",
            "🇦🇲", "🇬🇪", "🇳🇱", "🇧🇪", "🇨🇭", "🇦🇹", "🇸🇪", "🇳🇴",
            "🇩🇰", "🇫🇮", "🇵🇱", "🇵🇹", "🇬🇷", "🇮🇪", "🇨🇿", "🇭🇺",
            "🇷🇴", "🇺🇦", "🇲🇽", "🇨🇱", "🇨🇴", "🇵🇪", "🇻🇪", "🇨🇺",
            "🇳🇿"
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
                        if (!sensitive && copiedText.length() >= 2 && copiedText.length() <= 500
                                && !looksLikeCode(copiedText) && !looksLikeUrlOrEmail(copiedText)) {
                            smartReplySourceMsg = copiedText;
                            smartReplySourceTime = SystemClock.elapsedRealtime();
                            smartReplySuggestions = java.util.Collections.emptyList();
                            smartReplyLoading = false;
                            smartReplyStripActive = false;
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
        super.onCreate();
        AppLogger.init(this);
        // Glide's default on-disk cache is 250 MB, which GIF previews filled to ~90 MB
        // of app cache. Cap it before Glide's first use; it can only be set once.
        try {
            Glide.init(this, new com.bumptech.glide.GlideBuilder().setDiskCache(
                    new com.bumptech.glide.load.engine.cache.InternalCacheDiskCacheFactory(
                            this, 10L * 1024 * 1024)));
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onCreate() Glide.init", e);
        }
        activeInstance = this;
        lastOrientation = getResources().getConfiguration().orientation;
        keyboardPrefs = new KeyboardPreferences(this);
        keyboardPrefs.autoSetupLanguagesOnFirstRun(this);
        keyboardPrefs.registerChangeListener(appearanceChangeListener);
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

    private void watchPhoneDictionary() {
        loadPhoneDictionary();
        try {
            phoneDictObserver = new android.database.ContentObserver(uiHandler) {
                @Override
                public void onChange(boolean selfChange) {
                    loadPhoneDictionary();
                }
            };
            getContentResolver().registerContentObserver(android.provider.UserDictionary.Words.CONTENT_URI, true, phoneDictObserver);
        } catch (Exception e) {
            phoneDictObserver = null;
        }
    }

    private void loadPhoneDictionary() {
        final Context ctx = getApplicationContext();
        final PredictionEngine engine = predictionEngine;
        Thread t = new Thread(() -> {
            List<String[]> out = new ArrayList<>();
            try (android.database.Cursor c = ctx.getContentResolver().query(android.provider.UserDictionary.Words.CONTENT_URI,
                    new String[]{android.provider.UserDictionary.Words.WORD, android.provider.UserDictionary.Words.LOCALE},
                    null, null, null)) {
                if (c != null) {
                    while (c.moveToNext() && out.size() < 5000) out.add(new String[]{c.getString(0), c.getString(1)});
                }
            } catch (Exception e) {
                // No access to the phone's dictionary: nothing to add.
            }
            if (engine != null) engine.setPhoneDictionary(out);
        }, "bkey-phone-dict");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    @Override
    public void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        if (predictionEngine != null) {
            predictionEngine.flushPendingSaveBlocking();
        }
        unregisterShotObserver();
        if (phoneDictObserver != null) {
            try { getContentResolver().unregisterContentObserver(phoneDictObserver); } catch (Exception ignored) { }
            phoneDictObserver = null;
        }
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

    private static BlackBerryImeService activeInstance;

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
        if (android.os.Build.VERSION.SDK_INT >= 35 && getApplicationInfo().targetSdkVersion >= 35) {
            NavBarSpace.reserve(rootContainer);
        }

        keyboardView = new BlackBerryKeyboardView(this, keyboardPrefs, soundController);
        keyboardView.setKeyboardActionListener(this);
        // The view picks its starting language in its constructor, before it has a listener,
        // so onLanguageChanged() never fires for it: tell the prediction engine here.
        syncEngineLanguage();

        clipboardDrawerView = buildClipboardAndResizeDrawer();
        quickToolsDrawerView = buildQuickToolsDrawer();
        writingToolsDrawerView = buildWritingToolsDrawer();
        fontPickerDrawerView = buildFontPickerDrawer();
        emojiDrawerView = buildCategorizedEmojiDrawer();
        translateBarView = buildTranslateBar();
        voiceToolbarView = buildVoiceToolbar();
        quickEmojiStripView = buildQuickEmojiStrip();
        floatingHandleBar = buildFloatingHandleBar();

        rootContainer.addView(keyboardView);
        rootContainer.addView(translateBarView);
        rootContainer.addView(voiceToolbarView);
        rootContainer.addView(quickEmojiStripView);
        rootContainer.addView(floatingHandleBar);
        rootContainer.addView(quickToolsDrawerView);
        rootContainer.addView(writingToolsDrawerView);
        rootContainer.addView(fontPickerDrawerView);
        rootContainer.addView(clipboardDrawerView);
        rootContainer.addView(emojiDrawerView);
        refreshQuickEmojiStrip();
        updateQuickEmojiStripVisibility();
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

        // Tiny shield badge (icon only) in the very top corner, so it never covers suggestions.
        privacyPill = new LinearLayout(this);
        privacyPill.setOrientation(LinearLayout.HORIZONTAL);
        privacyPill.setGravity(Gravity.CENTER);
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setShape(GradientDrawable.OVAL);
        pillBg.setColor(Color.parseColor("#E60F172A"));
        pillBg.setStroke(dp(1), Color.parseColor("#9922C55E"));
        privacyPill.setBackground(pillBg);
        privacyPill.setElevation(dp(2));
        privacyDot = privacyPill; // the whole badge breathes softly
        ModernIconView privacyIcon = new ModernIconView(this, ModernIconView.ICON_SHIELD_CHECK,
                Color.parseColor("#4ADE80"), Color.TRANSPARENT);
        privacyIcon.setStyle(0.8f, 1.7f);
        privacyPill.addView(privacyIcon, new LinearLayout.LayoutParams(dp(9), dp(9)));
        privacyText = new TextView(this); // kept only for the accessibility label
        FrameLayout.LayoutParams lpPill = new FrameLayout.LayoutParams(dp(14), dp(14));
        lpPill.gravity = Gravity.TOP | Gravity.END;
        lpPill.topMargin = dp(3);
        lpPill.rightMargin = dp(3);
        privacyPill.setVisibility(View.GONE);
        rootContainer.addView(privacyPill, lpPill);

        gifSearchBar = new FrameLayout(this);
        gifSearchBar.setBackgroundColor(Color.TRANSPARENT); // floating: the app shows around the pill
        gifSearchBar.setVisibility(View.GONE);
        LinearLayout gifBarRow = new LinearLayout(this);
        gifBarRow.setOrientation(LinearLayout.HORIZONTAL);
        gifBarRow.setGravity(Gravity.CENTER_VERTICAL);
        gifBarRow.setBackground(gifFloatingPillBg());
        gifBarRowView = gifBarRow;

        gifQueryDisplay = new TextView(this);
        gifQueryDisplay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        gifQueryDisplay.setSingleLine(true);
        gifQueryDisplay.setGravity(Gravity.CENTER_VERTICAL);
        gifQueryDisplay.setPadding(dp(14), 0, dp(14), 0);
        gifQueryDisplay.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        gifBarRow.addView(gifQueryDisplay);

        emojiSearchResultsScroll = new HorizontalScrollView(this);
        emojiSearchResultsScroll.setHorizontalScrollBarEnabled(false);
        emojiSearchResultsScroll.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        emojiSearchResultsScroll.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        emojiSearchResultsRow = new LinearLayout(this);
        emojiSearchResultsRow.setOrientation(LinearLayout.HORIZONTAL);
        emojiSearchResultsRow.setGravity(Gravity.CENTER_VERTICAL);
        emojiSearchResultsScroll.addView(emojiSearchResultsRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        emojiSearchResultsScroll.setVisibility(View.GONE);
        gifBarRow.addView(emojiSearchResultsScroll);

        TextView gifCancelBtn = new TextView(this);
        gifCancelBtn.setText("✕");
        gifCancelBtn.setTextColor(labelC());
        gifCancelBtnView = gifCancelBtn;
        gifCancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        gifCancelBtn.setGravity(Gravity.CENTER);
        gifCancelBtn.setPadding(dp(14), 0, dp(14), 0);
        gifCancelBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            gifQueryBuilder.setLength(0);
            closeGifSearchKeyboard(true);
        });
        gifBarRow.addView(gifCancelBtn);

        FrameLayout.LayoutParams lpBarRow = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lpBarRow.setMargins(dp(10), dp(6), dp(10), dp(6)); // floating pill, like the settings test field.
        gifSearchBar.addView(gifBarRow, lpBarRow);
        FrameLayout.LayoutParams lpGifBar = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        lpGifBar.gravity = Gravity.TOP;
        rootContainer.addView(gifSearchBar, lpGifBar);

        showKeyboardMain();
        refreshPredictions();
        applyNavigationBarColor();
        applyOneHandedMode();
        return rootContainer;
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
        if (writingToolsDrawerView != null) rootContainer.removeView(writingToolsDrawerView);
        if (fontPickerDrawerView != null) rootContainer.removeView(fontPickerDrawerView);
        if (translateBarView != null) rootContainer.removeView(translateBarView);
        if (voiceToolbarView != null) rootContainer.removeView(voiceToolbarView);
        if (quickEmojiStripView != null) rootContainer.removeView(quickEmojiStripView);
        if (floatingHandleBar != null) rootContainer.removeView(floatingHandleBar);
        clipboardDrawerView = buildClipboardAndResizeDrawer();
        quickToolsDrawerView = buildQuickToolsDrawer();
        writingToolsDrawerView = buildWritingToolsDrawer();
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
        rootContainer.addView(writingToolsDrawerView);
        rootContainer.addView(fontPickerDrawerView);
        rootContainer.addView(clipboardDrawerView);
        rootContainer.addView(emojiDrawerView);
        refreshQuickEmojiStrip();
        updateQuickEmojiStripVisibility();
        refreshGifSearchBarColors();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (lastOrientation != -1 && lastOrientation != newConfig.orientation) {
            orientationJustChanged = true;
        }
        lastOrientation = newConfig.orientation;
        // Day/night switch of the system: re-resolve the theme when "follow system" is on.
        try {
            if (keyboardPrefs != null && keyboardPrefs.isThemeAuto() && keyboardView != null) {
                keyboardView.reloadAppearanceFromPrefs();
                keyboardView.invalidate();
                rebuildDrawersIfThemeChanged();
                applyNavigationBarColor();
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "onConfigurationChanged() follow system theme", e);
        }
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        // A new field: nothing known about its text yet; the cursor is where the app says.
        closeAutoBatch();
        textCache.newField(info != null ? info.initialSelStart : -1, info != null ? info.initialSelEnd : -1);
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
        if (keyboardPrefs != null) keyboardPrefs.syncSoundWithSystem();   // sounds load further down
        noPasteField = info != null && "bkey.trainfield".equals(info.privateImeOptions);
        langSwitchWord = null;
        lastLearnedEmail = "";
        clearGlidedWordState();
        smartReplyStripActive = false;
        smartReplyLoading = false;
        clearUndo();
        // A Bangla word left composing (e.g. the app cleared the field after its own Send
        // button) must not come back with the next key.
        if (banglaComposer != null) banglaComposer.finish();
        if (hindiComposer != null) hindiComposer.finish();

        if (orientationJustChanged) {
            // Just a screen rotation, not a real close/reopen or field switch -- keep
            // whatever layout (symbols vs. alphabet) was already showing.
            orientationJustChanged = false;
        } else if (keyboardView != null) {
            keyboardView.exitSymbolsIfActive();
        }

        if (gifSearchFocused) {
            gifSearchFocused = false;
            emojiSearchMode = false;
            applySearchBarMode();
            if (gifSearchBar != null) gifSearchBar.setVisibility(View.GONE);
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
                keyboardView.setAiWritingToolsVisible(keyboardPrefs.isAiWritingToolsEnabled());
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
                    if (keyboardView != null) keyboardView.setVoiceListening(listening);
                    voiceToolbarActive = listening;
                    if (!listening) {
                        voiceToolbarMinimized = false;
                        InputConnection ic = getCurrentInputConnection();
                        if (ic != null) ic.finishComposingText();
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
        if (passwordFieldActive) return;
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
        String voiceLang = keyboardView != null ? keyboardView.getActiveLanguageCode() : KeyboardPreferences.LANG_EN;
        voice().toggle(KeyboardPreferences.LANG_AR.equals(voiceLang) ? "ar-SA"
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
                : KeyboardPreferences.LANG_EN_IN.equals(voiceLang) ? "en-IN" : "en-US");
    }

    private final ExecutorService predictionExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-predict");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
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
            CharSequence cs = textBefore(ic, 200);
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

    private static final long CURSOR_SESSION_MS = 600L;
    private int curSelStart = -1;
    private int curSelEnd = -1;
    private long lastCursorStepTime = 0L;
    private boolean cursorRtl = false;

    private void invalidateTextCache() {
        textCache.invalidate();
    }

    /** A commit at the cursor: the known text before it is kept up to date (see TypingTextCache). */
    private void noteCommit(CharSequence text, int newCursorPosition) {
        boolean composing = (banglaComposer != null && banglaComposer.isComposing())
                || (hindiComposer != null && hindiComposer.isComposing());
        textCache.onCommit(text, newCursorPosition, composing, SystemClock.uptimeMillis());
    }

    private String textBefore90(InputConnection ic) {
        long now = SystemClock.uptimeMillis();
        String c = textCache.get(now);
        if (c != null) return c;
        CharSequence cs = ic.getTextBeforeCursor(90, 0);
        String s = cs == null ? "" : cs.toString();
        // Apps like Samsung Notes keep a placeholder char (U+FFFC "OBJ") in the text for each
        // inserted image/GIF; treat it as a plain space (same length) so it is never read as a word.
        if (s.indexOf('\uFFFC') >= 0) s = s.replace('\uFFFC', ' ');
        textCache.put(s, now);
        return s;
    }

    private CharSequence textBefore(InputConnection ic, int n) {
        if (n > 90) return ic.getTextBeforeCursor(n, 0);
        String all = textBefore90(ic);
        return all.length() <= n ? all : all.substring(all.length() - n);
    }

    /** The connection holding an open automatic batch edit, if any (see openAutoBatch). */
    private CacheInvalidatingConnection autoBatchConn = null;

    private void closeAutoBatch() {
        CacheInvalidatingConnection c = autoBatchConn;
        if (c == null) return;
        autoBatchConn = null;
        c.endAutoBatch();
    }

    private final class CacheInvalidatingConnection extends InputConnectionWrapper {
        CacheInvalidatingConnection(InputConnection target) { super(target, true); }
        @Override public boolean commitText(CharSequence text, int newCursorPosition) { noteCommit(text, newCursorPosition); return super.commitText(text, newCursorPosition); }
        @Override public boolean deleteSurroundingText(int before, int after) { invalidateTextCache(); openAutoBatch(); return super.deleteSurroundingText(before, after); }
        @Override public boolean deleteSurroundingTextInCodePoints(int before, int after) { invalidateTextCache(); openAutoBatch(); return super.deleteSurroundingTextInCodePoints(before, after); }
        @Override public boolean setComposingText(CharSequence text, int newCursorPosition) { invalidateTextCache(); return super.setComposingText(text, newCursorPosition); }
        @Override public boolean setComposingRegion(int start, int end) { invalidateTextCache(); return super.setComposingRegion(start, end); }
        @Override public boolean finishComposingText() { invalidateTextCache(); return super.finishComposingText(); }
        @Override public boolean setSelection(int start, int end) { invalidateTextCache(); return super.setSelection(start, end); }
        @Override public boolean sendKeyEvent(KeyEvent event) { invalidateTextCache(); closeAutoBatch(); return super.sendKeyEvent(event); }
        @Override public boolean performEditorAction(int editorAction) { invalidateTextCache(); closeAutoBatch(); return super.performEditorAction(editorAction); }

        /**
         * A word is replaced by deleting it and then typing the new one. Both go to the app as one
         * change (a batch edit, closed once this keystroke's work is done), so the app never sees
         * the field empty in between: some apps reset an empty field and the new word was lost.
         */
        private void openAutoBatch() {
            if (autoBatchConn != null) return;
            if (!super.beginBatchEdit()) return;
            autoBatchConn = this;
            uiHandler.post(BlackBerryImeService.this::closeAutoBatch);
        }

        void endAutoBatch() {
            super.endBatchEdit();
        }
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
                        fbBg = Color.parseColor("#FFFFFF"); fbText = Color.parseColor("#1E293B"); break;
                    case KeyboardPreferences.THEME_MIDNIGHT_SLATE:
                        fbBg = Color.parseColor("#1E293B"); fbText = Color.parseColor("#F8FAFC"); break;
                    case KeyboardPreferences.THEME_FOREST_GREEN:
                        fbBg = Color.parseColor("#1B3126"); fbText = Color.parseColor("#F0FDF4"); break;
                    case KeyboardPreferences.THEME_GRADIENT:
                        fbBg = Color.parseColor("#3B3C7E"); fbText = Color.WHITE; break;
                    case KeyboardPreferences.THEME_NEO_RGB_LED:
                        fbBg = BlackBerryKeyboardView.NEO_RGB_KEY_BG; fbText = Color.WHITE; break;
                    default:
                        fbBg = Color.parseColor("#303030"); fbText = Color.WHITE;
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
            final int gen = ++inlineGen;
            inlineStripRow.removeAllViews();
            inlineHasSuggestions = false;
            updateInlineStripVisibility();
            if (list == null || list.isEmpty()) return true;
            String pkg = currentEditorPackage();
            if (inlineOwnerPackage == null || !isAutofillServicePackage(pkg)) inlineOwnerPackage = pkg;
            int barH = keyboardView != null ? Math.round(keyboardView.getSuggestionBarHeightPx()) : dp(40);
            if (barH <= 0) barH = dp(40);
            final android.util.Size size = new android.util.Size(dp(190), barH);
            for (android.view.inputmethod.InlineSuggestion suggestion : list) {
                suggestion.inflate(this, size, getMainExecutor(), view -> {
                    if (view == null || gen != inlineGen || inlineStripRow == null) return;
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size.getWidth(), size.getHeight());
                    // A small gap on each side so several chips don't touch.
                    lp.leftMargin = dp(3);
                    lp.rightMargin = dp(3);
                    inlineStripRow.addView(view, lp);
                    inlineHasSuggestions = true;
                    updateInlineStripVisibility();
                });
            }
            return true;
        } catch (Throwable t) {
            AppLogger.log("Autofill", "onInlineSuggestionsResponse()", t);
            return false;
        }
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
        inlineStrip.setBackgroundColor(Color.parseColor("#161920"));
        HorizontalScrollView hs = new HorizontalScrollView(this);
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
        inlineStrip.setVisibility(View.GONE);
        rootContainer.addView(inlineStrip);
    }

    private void updateInlineStripVisibility() {
        if (inlineStrip == null || keyboardView == null) return;
        boolean show = inlineHasSuggestions && keyboardView.getVisibility() == View.VISIBLE
                && inlineOwnerPackage != null && inlineOwnerPackage.equals(currentEditorPackage());
        // While a fresh OTP chip is showing, it must not be covered by the system's suggestion.
        if (show && otpChipWins(getCurrentInputConnection()) && fieldIsEmpty(getCurrentInputConnection())) show = false;
        if (show) {
            inlineStrip.setBackgroundColor(keyboardView.getSuggestionBarColor());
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

    private void clearInlineSuggestions() {
        inlineGen++;
        inlineHasSuggestions = false;
        if (inlineStripRow != null) inlineStripRow.removeAllViews();
        updateInlineStripVisibility();
    }

    @Override
    public boolean onEvaluateFullscreenMode() {

        return false;
    }

    @Override
    public void onComputeInsets(InputMethodService.Insets outInsets) {
        super.onComputeInsets(outInsets);
        if (!isInputViewShown()) return;
        outInsets.contentTopInsets = outInsets.visibleTopInsets;
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        closeAutoBatch();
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

            // Defensive: don't let a resize-preview popup survive the keyboard being
            // hidden -- if resize-drag mode were somehow still on when this fires,
            // leaving it open would leak that separate floating window.
            if (keyboardView.isResizeDragMode()) {
                keyboardView.setResizeDragMode(false);
            }

            keyboardView.setEmojiKeySuggestion(null);

            keyboardView.resetShiftState();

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
        // The incognito dot pulses forever; stop it while the keyboard is hidden so it doesn't
        // keep the CPU busy every frame. It starts again with the next field.
        if (privacyPulse != null) {
            privacyPulse.cancel();
            privacyPulse = null;
            if (privacyDot != null) privacyDot.setAlpha(1f);
        }
        if (voiceController != null) voiceController.cancel();
        invalidateTextCache();
        if (predictionEngine != null) {
            predictionEngine.flushPendingSave();
        }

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
        emojiSearchMode = false;
        applySearchBarMode();
        applyNavigationBarColor();
        gifQueryBuilder.setLength(0);
        gifLastQuery = null;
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
        textCache.onSelection(newSelStart, newSelEnd, candidatesStart);
        if (textEditShowing) updateTextEditKeysState();
        if (writingToolsDrawerView != null && writingToolsDrawerView.getVisibility() == View.VISIBLE
                && writingToolsCursorLocked) {
            // Cursor Lock is active: stay in Writing Tools and refresh the target text for the new cursor/selection.
            uiHandler.post(this::refreshWritingToolsForCursorLock);
        }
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
        refreshPredictions();
    }

    /** Rounded, theme-colored pill with a hairline border: same look as the settings test field. */
    private android.graphics.drawable.Drawable gifFloatingPillBg() {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(sugBarC());
        d.setCornerRadius(dp(18));
        d.setStroke(Math.max(1, dp(1)), (labelC() & 0x00FFFFFF) | 0x33000000);
        return d;
    }

    private void applyNavigationBarColor() {
        if (keyboardView == null) return;
        try {
            int color = keyboardView.getNavBarColor();
            // While the floating GIF search field is open, nothing is painted around the pill.
            int bg = gifSearchFocused ? Color.TRANSPARENT : color;
            if (rootContainer != null) rootContainer.setBackgroundColor(bg);
            android.view.Window w = getWindow() != null ? getWindow().getWindow() : null;
            if (w == null) return;
            w.setNavigationBarColor(color);
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bg));
            View decor = w.getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (keyboardView.isLightTheme()) {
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
                || (emojiDrawerView != null && emojiDrawerView.getVisibility() == View.VISIBLE);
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
                }
                numericOnly = true;
            } else if (cls == android.text.InputType.TYPE_CLASS_PHONE
                    || cls == android.text.InputType.TYPE_CLASS_DATETIME) {
                numericOnly = true;
            }
            if ((info.imeOptions & 0x1000000) != 0) {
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
        if (keyboardPrefs.isIncognitoMode()) allowed = false;
        predictionEngine.setLearningAllowed(allowed);
        updatePrivacyIndicator();
        numericFieldActive = numericOnly;
        passwordFieldActive = passwordField;
        activeEditorContext = detectEditorContext(info, emailField, passwordField, numericOnly);
        if (keyboardView != null) {
            keyboardView.setPasswordFieldMode(passwordField);
            keyboardView.setNumericFieldMode(numericOnly);
        }
        updateClipMicVisibility();
    }

    private void applyOneHandedMode() {
        if (keyboardView == null) return;
        boolean floating = keyboardPrefs.isFloatingKeyboardEnabled();
        int mode = floating ? 0 : keyboardPrefs.getOneHandedMode();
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
        keyboardView.setLayoutParams(lp);
        syncKeyboardOverlaysAndMargins();
        // Panels follow the keyboard sideways.
        matchDrawerHeightToKeyboard(clipboardDrawerView);
        matchDrawerHeightToKeyboard(emojiDrawerView);
        matchDrawerHeightToKeyboard(quickToolsDrawerView);
        matchDrawerHeightToKeyboard(fontPickerDrawerView);
        // The "one-hand" shortcut in the clipboard header is pointless once it is already on.
        applyClipHeaderButtons();
        updateOneHandedSwitchButton();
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

    private void updatePrivacyIndicator() {
        if (privacyPill == null) return;
        boolean incognito = keyboardPrefs.isIncognitoMode();
        boolean show = incognito;
        if (!show) {
            if (privacyPulse != null) { privacyPulse.cancel(); privacyPulse = null; }
            privacyPill.setVisibility(View.GONE);
            return;
        }
        boolean ar = "ar".equals(java.util.Locale.getDefault().getLanguage());
        privacyPill.setContentDescription(incognito ? (ar ? "وضع الخصوصية" : "Incognito") : (ar ? "حقل محمي" : "Protected field"));
        if (privacyPill.getVisibility() != View.VISIBLE) {
            privacyPill.setAlpha(0f);
            privacyPill.setVisibility(View.VISIBLE);
            privacyPill.animate().alpha(1f).setDuration(220).start();
        }
        if (privacyPulse == null) {
            privacyPulse = android.animation.ObjectAnimator.ofFloat(privacyDot, "alpha", 1f, 0.45f);
            privacyPulse.setDuration(1100);
            privacyPulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            privacyPulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            privacyPulse.start();
        }
    }

    /** Keeps the two side buttons readable on any theme: dark icon on light shells, white on dark. */
    private void styleOneHandedButtons() {
        int shell = shellC();
        double lum = (0.299 * Color.red(shell) + 0.587 * Color.green(shell) + 0.114 * Color.blue(shell)) / 255.0;
        int ink = lum > 0.55 ? Color.parseColor("#374151") : Color.WHITE;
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
        int mode = floating ? 0 : keyboardPrefs.getOneHandedMode();
        boolean keyboardShown = keyboardView != null && keyboardView.getVisibility() == View.VISIBLE;
        if (mode == 0 || !keyboardShown) {
            oneHandedSwitchBtn.setVisibility(View.GONE);
            if (oneHandedRestoreBtn != null) oneHandedRestoreBtn.setVisibility(View.GONE);
            return;
        }

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) oneHandedSwitchBtn.getLayoutParams();
        lp.gravity = Gravity.CENTER_VERTICAL | (mode == 1 ? Gravity.RIGHT : Gravity.LEFT);
        lp.rightMargin = mode == 1 ? dp(10) : 0;
        lp.leftMargin = mode == 1 ? 0 : dp(10);
        oneHandedSwitchBtn.setLayoutParams(lp);
        oneHandedSwitchIcon.setIconType(mode == 1 ? ModernIconView.ICON_FORWARD_ARROW : ModernIconView.ICON_BACK_ARROW);
        oneHandedSwitchBtn.setVisibility(View.VISIBLE);
        if (oneHandedRestoreBtn != null) {
            FrameLayout.LayoutParams lpR = new FrameLayout.LayoutParams(dp(40), dp(40));
            lpR.gravity = lp.gravity;
            lpR.rightMargin = lp.rightMargin;
            lpR.leftMargin = lp.leftMargin;
            oneHandedRestoreBtn.setLayoutParams(lpR);
            oneHandedRestoreBtn.setTranslationY(-dp(48));
            oneHandedRestoreBtn.setVisibility(View.VISIBLE);
        }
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
                    || (writingToolsDrawerView != null && writingToolsDrawerView.getVisibility() == View.VISIBLE)
                    || (fontPickerDrawerView != null && fontPickerDrawerView.getVisibility() == View.VISIBLE);
            keyboardView.setVisibility(View.VISIBLE);
            clipboardDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
            if (writingToolsDrawerView != null) {
                writingToolsDrawerView.setVisibility(View.GONE);
                stopWritingToolsShimmer();
            }
            if (wasDrawer) fadeIn(keyboardView, 0);
            syncKeyboardOverlaysAndMargins();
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
                if (writingToolsDrawerView != null) writingToolsDrawerView.setVisibility(View.GONE);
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
            showKeyboardMain();
        }
    }

    private void updateClipMicVisibility() {
        if (clipMicHeaderBtn == null || keyboardPrefs == null) return;
        boolean chosen = keyboardPrefs.getClipHeaderButtons().contains(KeyboardPreferences.CLIP_BTN_MIC);
        clipMicHeaderBtn.setVisibility(!chosen || keyboardPrefs.isVoiceButtonEnabled() || passwordFieldActive ? View.GONE : View.VISIBLE);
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
            if (writingToolsDrawerView != null) {
                writingToolsDrawerView.setVisibility(View.GONE);
                stopWritingToolsShimmer();
            }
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
            applyClipHeaderButtons();
            if (clipScroll != null) clipScroll.scrollTo(0, 0);
            matchDrawerHeightToKeyboard(clipboardDrawerView);
            refreshBottomBarGeometry();
            keyboardView.setVisibility(View.GONE);
            if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
            if (writingToolsDrawerView != null) {
                writingToolsDrawerView.setVisibility(View.GONE);
                stopWritingToolsShimmer();
            }
            emojiDrawerView.setVisibility(View.GONE);
            clipboardDrawerView.setVisibility(View.VISIBLE);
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
            if (writingToolsDrawerView != null) {
                writingToolsDrawerView.setVisibility(View.GONE);
                stopWritingToolsShimmer();
            }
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
            if (writingToolsDrawerView != null) {
                writingToolsDrawerView.setVisibility(View.GONE);
                stopWritingToolsShimmer();
            }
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
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(3);
        tv.setPadding(dp(16), dp(10), dp(16), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F2111827"));
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1), Color.parseColor("#4D60A5FA"));
        tv.setBackground(bg);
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
        matchDrawerHeightToKeyboard(emojiDrawerView);
        keyboardView.setVisibility(View.GONE);
        clipboardDrawerView.setVisibility(View.GONE);
        if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
        if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
        if (writingToolsDrawerView != null) {
            writingToolsDrawerView.setVisibility(View.GONE);
            stopWritingToolsShimmer();
        }
        if (gifTabView != null) gifTabView.setVisibility(keyboardPrefs.isGifTabEnabled() ? View.VISIBLE : View.GONE);
        emojiDrawerView.setVisibility(View.VISIBLE);
        fadeIn(emojiDrawerView, 10, 260);
        syncKeyboardOverlaysAndMargins();
        updateInlineStripVisibility();
        updateOneHandedSwitchButton();
        forceWindowRepaintAfterResize();
    }

    private void openAdvancedSettingsFromKeyboard() {
        try {
            showKeyboardMain();
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            intent.putExtra(MainActivity.EXTRA_OPEN_ADVANCED_SETTINGS, true);
            startActivity(intent);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openAdvancedSettingsFromKeyboard()", e);
        }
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

        boolean oneHandActive = keyboardPrefs != null && !keyboardPrefs.isFloatingKeyboardEnabled() && keyboardPrefs.getOneHandedMode() != 0;
        boolean floatingActive = keyboardPrefs != null && keyboardPrefs.isFloatingKeyboardEnabled();

        List<Object[]> tileList = new ArrayList<>();
        tileList.add(new Object[]{ModernIconView.ICON_THEME_PALETTE, uiText("الثيمات", "Theme", "Tema"), false, (Runnable) this::openThemeSettingsFromKeyboard});
        tileList.add(new Object[]{ModernIconView.ICON_EMOJI_SMILE, "GIF", false, (Runnable) this::openGifFromQuickTools});
        if (keyboardPrefs != null && keyboardPrefs.isAiWritingToolsEnabled()) {
            tileList.add(new Object[]{ModernIconView.ICON_TEXT_CORRECTION, uiText("أدوات الكتابة", "Writing tools", "Escritura"), false, (Runnable) this::onAiWritingToolsRequested});
        }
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

    // ── Material 3 In-Line AI Writing Tools Assistant ───────────────────────────────────────────

    @Override
    public void onAiWritingToolsRequested() {
        if (passwordFieldActive) return;
        if (keyboardPrefs != null && !keyboardPrefs.isAiWritingToolsEnabled()) return;
        if (writingToolsDrawerView != null && writingToolsDrawerView.getVisibility() == View.VISIBLE) {
            showKeyboardMain();
            return;
        }
        openWritingToolsDrawer();
    }

    private LinearLayout buildWritingToolsDrawer() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        setShellBackground(container);
        container.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(304)));
        container.setVisibility(View.GONE);

        boolean neon = keyboardView != null && keyboardView.isNeoRgbLedTheme();
        int accent = neon ? neoDrawerAccentC(0xFF) : Color.parseColor("#2563EB");

        // Header row: ← Back | "Writing tools" | Tier badge | Cursor Lock pill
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
        title.setText(uiText("أدوات الكتابة", "Writing tools", "Escritura"));
        title.setTextColor(labelC());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.leftMargin = dp(8);
        header.addView(title, titleLp);

        TextView badge = new TextView(this);
        badge.setText(WritingToolsEngine.BADGE_BASIC_OFFLINE);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setTextColor(subC());
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        badge.setBackground(roundedBg(pillCLight(), 10));
        writingToolsBadgeTv = badge;
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.rightMargin = dp(6);
        header.addView(badge, badgeLp);

        TextView lockBtn = new TextView(this);
        lockBtn.setText("🔓 Lock");
        lockBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        lockBtn.setTypeface(Typeface.DEFAULT_BOLD);
        lockBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
        lockBtn.setGravity(Gravity.CENTER);
        lockBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            writingToolsCursorLocked = !writingToolsCursorLocked;
            updateWritingToolsCursorLockStyle();
        });
        writingToolsCursorLockBtn = lockBtn;
        header.addView(lockBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)));
        container.addView(header);

        if (neon) {
            View rgbBar = new View(this);
            rgbBar.setBackground(BlackBerryKeyboardView.newNeoRgbAccentStripDrawable(
                    keyboardPrefs != null ? keyboardPrefs.getRgbLedPalette() : KeyboardPreferences.RGB_PALETTE_RAINBOW,
                    keyboardPrefs != null ? keyboardPrefs.getRgbSingleColor() : KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR));
            container.addView(rgbBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        }

        // Preview card with shimmer skeleton, swipeable text, pager dots, and floating "✓ Use this" pill
        FrameLayout previewCard = new FrameLayout(this);
        GradientDrawable cardBg = roundedBg(neon ? BlackBerryKeyboardView.NEO_RGB_KEY_BG : keyBgC(), 18);
        if (neon) cardBg.setStroke(dp(1), neoDrawerAccentC(0x99));
        previewCard.setBackground(cardBg);
        previewCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        previewCard.setOnTouchListener((v, ev) -> {
            int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) {
                writingToolsSwipeStartX = ev.getX();
                return true;
            } else if (act == android.view.MotionEvent.ACTION_UP) {
                float dx = ev.getX() - writingToolsSwipeStartX;
                if (writingToolsSuggestions.size() > 1 && Math.abs(dx) > dp(28)) {
                    if (dx < 0) {
                        writingToolsPageIndex = (writingToolsPageIndex + 1) % writingToolsSuggestions.size();
                    } else {
                        writingToolsPageIndex = (writingToolsPageIndex - 1 + writingToolsSuggestions.size()) % writingToolsSuggestions.size();
                    }
                    soundController.playKeyClick();
                    renderWritingToolsSuggestions();
                }
                return true;
            }
            return false;
        });

        // Animated shimmer skeleton bars
        LinearLayout shimmerBox = new LinearLayout(this);
        shimmerBox.setOrientation(LinearLayout.VERTICAL);
        shimmerBox.setGravity(Gravity.CENTER_VERTICAL);
        float[] widths = {0.92f, 0.78f, 0.56f};
        for (float wf : widths) {
            View barLine = new View(this);
            barLine.setBackground(roundedBg(pillCLight(), 6));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    Math.round(dp(240) * wf), dp(12));
            blp.bottomMargin = dp(8);
            shimmerBox.addView(barLine, blp);
        }
        shimmerBox.setVisibility(View.GONE);
        writingToolsShimmerBox = shimmerBox;
        previewCard.addView(shimmerBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Scrollable suggestion text preview
        ScrollView textScroll = new ScrollView(this);
        textScroll.setVerticalScrollBarEnabled(false);
        TextView previewTv = new TextView(this);
        previewTv.setTextColor(labelC());
        previewTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        previewTv.setLineSpacing(dp(2), 1.05f);
        previewTv.setPadding(0, 0, 0, dp(42));
        writingToolsPreviewTv = previewTv;
        textScroll.addView(previewTv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        previewCard.addView(textScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Bottom-left pager dots
        LinearLayout dotsRow = new LinearLayout(this);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER_VERTICAL);
        writingToolsDotsRow = dotsRow;
        FrameLayout.LayoutParams dotsLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dotsLp.gravity = Gravity.BOTTOM | Gravity.START;
        dotsLp.bottomMargin = dp(4);
        previewCard.addView(dotsRow, dotsLp);

        // Floating "✓ Use this" pill inside bottom-right of preview card
        TextView useBtn = new TextView(this);
        useBtn.setText(uiText("✓ استخدام", "✓ Use this", "✓ Usar"));
        useBtn.setTextColor(Color.WHITE);
        useBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        useBtn.setTypeface(Typeface.DEFAULT_BOLD);
        useBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
        useBtn.setBackground(roundedBg(accent, 18));
        useBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            applyWritingToolsSuggestion();
        });
        writingToolsUseBtn = useBtn;
        FrameLayout.LayoutParams useLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        useLp.gravity = Gravity.BOTTOM | Gravity.END;
        previewCard.addView(useBtn, useLp);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        cardLp.setMargins(dp(10), dp(8), dp(10), dp(8));
        container.addView(previewCard, cardLp);

        // Bottom 7 mode cards (icon + label)
        HorizontalScrollView modeScroll = new HorizontalScrollView(this);
        modeScroll.setHorizontalScrollBarEnabled(false);
        modeScroll.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setPadding(dp(10), dp(2), dp(10), dp(10));

        writingToolsModeCards.clear();
        int[] actions = {
                WritingToolsEngine.ACTION_PROOFREAD,
                WritingToolsEngine.ACTION_REPHRASE,
                WritingToolsEngine.ACTION_PROFESSIONAL,
                WritingToolsEngine.ACTION_FRIENDLY,
                WritingToolsEngine.ACTION_SHORTEN,
                WritingToolsEngine.ACTION_EMOJIFY,
                WritingToolsEngine.ACTION_ELABORATE
        };
        String[] modeLabels = {
                "✦\nProofread",
                "↻\nRephrase",
                "💼\nProfessional",
                "😊\nCasual",
                "✂\nConcise",
                "✨\nEmojify",
                "➕\nElaborate"
        };
        for (int i = 0; i < actions.length; i++) {
            final int actCode = actions[i];
            TextView card = new TextView(this);
            card.setText(modeLabels[i]);
            card.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            card.setTypeface(Typeface.DEFAULT_BOLD);
            card.setGravity(Gravity.CENTER);
            card.setPadding(dp(12), dp(8), dp(12), dp(8));
            card.setTag(actCode);
            card.setOnClickListener(v -> {
                soundController.playKeyClick();
                runWritingToolsAction(actCode);
            });
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(56));
            ml.rightMargin = dp(8);
            modeRow.addView(card, ml);
            writingToolsModeCards.add(card);
        }
        if (BuildConfig.OTP_FEATURES_ENABLED && keyboardPrefs != null && keyboardPrefs.isAiSmartReplyEnabled()) {
            TextView replyCard = new TextView(this);
            replyCard.setText("⚡\nSmart Reply");
            replyCard.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            replyCard.setTypeface(Typeface.DEFAULT_BOLD);
            replyCard.setGravity(Gravity.CENTER);
            replyCard.setPadding(dp(12), dp(8), dp(12), dp(8));
            replyCard.setTag(-2);
            replyCard.setOnClickListener(v -> {
                soundController.playKeyClick();
                runSmartReplyInDrawer();
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(56));
            rlp.rightMargin = dp(8);
            modeRow.addView(replyCard, rlp);
            writingToolsModeCards.add(replyCard);
        }
        modeScroll.addView(modeRow);
        container.addView(modeScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        updateWritingToolsCursorLockStyle();
        updateWritingToolsModeHighlight();
        return container;
    }

    private void runSmartReplyInDrawer() {
        writingToolsActiveAction = -2;
        updateWritingToolsModeHighlight();
        String incoming = smartReplySourceMsg != null && !smartReplySourceMsg.trim().isEmpty()
                ? smartReplySourceMsg
                : writingToolsOriginalSource;
        if (incoming == null || incoming.trim().isEmpty()) {
            stopWritingToolsShimmer();
            writingToolsSuggestions.clear();
            if (writingToolsPreviewTv != null) {
                writingToolsPreviewTv.setText(uiText(
                        "انسخ رسالة أولاً ثم اضغط الرد الذكي لاقتراح 3 ردود فورية.",
                        "Copy an incoming message first, then tap Smart Reply for 3 instant replies.",
                        "Copia un mensaje primero y pulsa Respuesta Inteligente."));
                writingToolsPreviewTv.setVisibility(View.VISIBLE);
            }
            if (writingToolsUseBtn != null) writingToolsUseBtn.setVisibility(View.GONE);
            if (writingToolsDotsRow != null) writingToolsDotsRow.removeAllViews();
            return;
        }
        final int token = ++writingToolsRequestToken;
        startWritingToolsShimmer();
        if (writingToolsUseBtn != null) writingToolsUseBtn.setVisibility(View.GONE);
        String langHint = keyboardView != null ? keyboardView.getCurrentLangCode() : "en";
        writingToolsReplacingSelection = false;
        writingToolsReplaceBeforeLen = 0;
        WritingToolsEngine.generateSmartReplies(this, incoming, langHint,
                (suggestions, sourceBadge, errorHint) -> {
                    if (token != writingToolsRequestToken) return;
                    stopWritingToolsShimmer();
                    writingToolsSuggestions.clear();
                    if (suggestions != null) writingToolsSuggestions.addAll(suggestions);
                    writingToolsPageIndex = 0;
                    if (writingToolsBadgeTv != null) {
                        writingToolsBadgeTv.setText(sourceBadge != null ? sourceBadge : WritingToolsEngine.BADGE_GEMINI_AI);
                    }
                    if (writingToolsSuggestions.isEmpty() && errorHint != null && writingToolsPreviewTv != null) {
                        writingToolsPreviewTv.setText(errorHint);
                        writingToolsPreviewTv.setVisibility(View.VISIBLE);
                    } else {
                        renderWritingToolsSuggestions();
                    }
                });
    }

    private void openWritingToolsDrawer() {
        try {
            dismissClipMenu();
            if (gifSearchFocused) closeGifSearchKeyboard(false);
            if (gifPanelShown) hideGifPanel();
            if (kaomojiPanelShown) hideKaomojiPanel();
            if (translateBarActive) closeTranslateBar(true);

            matchDrawerHeightToKeyboard(writingToolsDrawerView);
            keyboardView.setVisibility(View.GONE);
            if (quickToolsDrawerView != null) quickToolsDrawerView.setVisibility(View.GONE);
            if (fontPickerDrawerView != null) fontPickerDrawerView.setVisibility(View.GONE);
            clipboardDrawerView.setVisibility(View.GONE);
            emojiDrawerView.setVisibility(View.GONE);
            if (writingToolsDrawerView != null) {
                writingToolsDrawerView.setVisibility(View.VISIBLE);
                fadeIn(writingToolsDrawerView, 10, 220);
            }
            syncKeyboardOverlaysAndMargins();
            updateInlineStripVisibility();
            updateOneHandedSwitchButton();
            forceWindowRepaintAfterResize();

            captureWritingToolsTarget();
            if (writingToolsActiveAction == -2) writingToolsActiveAction = WritingToolsEngine.ACTION_PROOFREAD;
            runWritingToolsAction(writingToolsActiveAction);
        } catch (Exception e) {
            AppLogger.log("BlackBerryImeService", "openWritingToolsDrawer()", e);
            showKeyboardMain();
        }
    }

    private void captureWritingToolsTarget() {
        writingToolsReplacingSelection = false;
        writingToolsOriginalSource = "";
        writingToolsReplaceBeforeLen = 0;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        try {
            CharSequence sel = ic.getSelectedText(0);
            if (sel != null && sel.toString().trim().length() > 0) {
                writingToolsReplacingSelection = true;
                writingToolsOriginalSource = sel.toString();
                return;
            }
            CharSequence before = ic.getTextBeforeCursor(400, 0);
            if (before != null) {
                String s = before.toString();
                int lastNl = s.lastIndexOf('\n');
                String target = lastNl >= 0 ? s.substring(lastNl + 1) : s;
                if (!target.trim().isEmpty()) {
                    writingToolsOriginalSource = target;
                    writingToolsReplaceBeforeLen = target.length();
                }
            }
        } catch (Exception ignored) {}
    }

    private void refreshWritingToolsForCursorLock() {
        if (writingToolsDrawerView == null || writingToolsDrawerView.getVisibility() != View.VISIBLE) return;
        String prev = writingToolsOriginalSource;
        captureWritingToolsTarget();
        if (!writingToolsOriginalSource.equals(prev) && !writingToolsOriginalSource.trim().isEmpty()) {
            runWritingToolsAction(writingToolsActiveAction);
        }
    }

    private void runWritingToolsAction(int action) {
        writingToolsActiveAction = action;
        updateWritingToolsModeHighlight();
        if (writingToolsOriginalSource == null || writingToolsOriginalSource.trim().isEmpty()) {
            stopWritingToolsShimmer();
            writingToolsSuggestions.clear();
            if (writingToolsPreviewTv != null) {
                writingToolsPreviewTv.setText(uiText(
                        "اكتب أو حدد نصاً أولاً لاستخدام أدوات الكتابة.",
                        "Type or select text first to polish or rewrite it.",
                        "Escribe o selecciona texto primero para mejorarlo."));
                writingToolsPreviewTv.setVisibility(View.VISIBLE);
            }
            if (writingToolsUseBtn != null) writingToolsUseBtn.setVisibility(View.GONE);
            if (writingToolsDotsRow != null) writingToolsDotsRow.removeAllViews();
            return;
        }

        final int token = ++writingToolsRequestToken;
        startWritingToolsShimmer();
        if (writingToolsUseBtn != null) writingToolsUseBtn.setVisibility(View.GONE);
        WritingToolsEngine.process(this, writingToolsOriginalSource, action,
                (suggestions, sourceBadge, errorHint) -> {
                    if (token != writingToolsRequestToken) return;
                    stopWritingToolsShimmer();
                    writingToolsSuggestions.clear();
                    if (suggestions != null) writingToolsSuggestions.addAll(suggestions);
                    writingToolsPageIndex = 0;
                    if (writingToolsBadgeTv != null) {
                        writingToolsBadgeTv.setText(sourceBadge != null
                                ? sourceBadge : WritingToolsEngine.BADGE_BASIC_OFFLINE);
                    }
                    renderWritingToolsSuggestions();
                });
    }

    private void startWritingToolsShimmer() {
        if (writingToolsPreviewTv != null) writingToolsPreviewTv.setVisibility(View.INVISIBLE);
        if (writingToolsDotsRow != null) writingToolsDotsRow.removeAllViews();
        if (writingToolsShimmerBox != null) {
            writingToolsShimmerBox.setVisibility(View.VISIBLE);
            if (writingToolsShimmerAnim != null) writingToolsShimmerAnim.cancel();
            writingToolsShimmerAnim = android.animation.ObjectAnimator.ofFloat(writingToolsShimmerBox, "alpha", 0.35f, 1f);
            writingToolsShimmerAnim.setDuration(650L);
            writingToolsShimmerAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            writingToolsShimmerAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            writingToolsShimmerAnim.start();
        }
    }

    private void stopWritingToolsShimmer() {
        if (writingToolsShimmerAnim != null) {
            writingToolsShimmerAnim.cancel();
            writingToolsShimmerAnim = null;
        }
        if (writingToolsShimmerBox != null) {
            writingToolsShimmerBox.setVisibility(View.GONE);
        }
        if (writingToolsPreviewTv != null) {
            writingToolsPreviewTv.setVisibility(View.VISIBLE);
        }
    }

    private void renderWritingToolsSuggestions() {
        if (writingToolsPreviewTv == null) return;
        if (writingToolsSuggestions.isEmpty()) {
            writingToolsPreviewTv.setText(writingToolsOriginalSource);
            if (writingToolsUseBtn != null) writingToolsUseBtn.setVisibility(View.GONE);
            if (writingToolsDotsRow != null) writingToolsDotsRow.removeAllViews();
            return;
        }
        int idx = Math.max(0, Math.min(writingToolsPageIndex, writingToolsSuggestions.size() - 1));
        writingToolsPageIndex = idx;
        writingToolsPreviewTv.setText(writingToolsSuggestions.get(idx));
        if (writingToolsUseBtn != null) writingToolsUseBtn.setVisibility(View.VISIBLE);

        if (writingToolsDotsRow != null) {
            writingToolsDotsRow.removeAllViews();
            if (writingToolsSuggestions.size() > 1) {
                boolean neon = keyboardView != null && keyboardView.isNeoRgbLedTheme();
                int activeC = neon ? neoDrawerAccentC(0xFF) : Color.parseColor("#2563EB");
                for (int i = 0; i < writingToolsSuggestions.size(); i++) {
                    final int page = i;
                    View dot = new View(this);
                    GradientDrawable dBg = new GradientDrawable();
                    dBg.setShape(GradientDrawable.OVAL);
                    dBg.setColor(i == idx ? activeC : subC());
                    dot.setBackground(dBg);
                    dot.setOnClickListener(v -> {
                        writingToolsPageIndex = page;
                        renderWritingToolsSuggestions();
                    });
                    int sz = dp(i == idx ? 8 : 6);
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(sz, sz);
                    dlp.rightMargin = dp(6);
                    writingToolsDotsRow.addView(dot, dlp);
                }
            }
        }
    }

    private void applyWritingToolsSuggestion() {
        if (writingToolsSuggestions.isEmpty()) return;
        int idx = Math.max(0, Math.min(writingToolsPageIndex, writingToolsSuggestions.size() - 1));
        String chosen = writingToolsSuggestions.get(idx);
        InputConnection ic = getCurrentInputConnection();
        if (ic != null && chosen != null && !chosen.isEmpty()) {
            ic.beginBatchEdit();
            try {
                if (writingToolsReplacingSelection) {
                    ic.commitText(chosen, 1);
                } else if (writingToolsReplaceBeforeLen > 0) {
                    ic.deleteSurroundingText(writingToolsReplaceBeforeLen, 0);
                    ic.commitText(chosen, 1);
                } else {
                    ic.commitText(chosen, 1);
                }
            } finally {
                ic.endBatchEdit();
            }
            int cAfter = cursorNow(ic);
            if (cAfter >= 0) {
                recordAutoCorrectUndo(writingToolsOriginalSource, chosen, cAfter);
            }
        }
        if (!writingToolsCursorLocked) {
            showKeyboardMain();
        } else {
            captureWritingToolsTarget();
        }
        refreshPredictions();
    }

    private void updateWritingToolsCursorLockStyle() {
        if (writingToolsCursorLockBtn == null) return;
        boolean neon = keyboardView != null && keyboardView.isNeoRgbLedTheme();
        int accent = neon ? neoDrawerAccentC(0xFF) : Color.parseColor("#2563EB");
        writingToolsCursorLockBtn.setText(writingToolsCursorLocked ? "🔒 Locked" : "🔓 Lock");
        writingToolsCursorLockBtn.setBackground(roundedBg(writingToolsCursorLocked ? accent : pillCLight(), 14));
        writingToolsCursorLockBtn.setTextColor(writingToolsCursorLocked ? Color.WHITE : labelC());
    }

    private void updateWritingToolsModeHighlight() {
        boolean neon = keyboardView != null && keyboardView.isNeoRgbLedTheme();
        int accent = neon ? neoDrawerAccentC(0xFF) : Color.parseColor("#2563EB");
        int idleBg = neon ? BlackBerryKeyboardView.NEO_RGB_KEY_BG : keyBgC();
        for (TextView card : writingToolsModeCards) {
            Object tag = card.getTag();
            boolean selected = tag instanceof Integer && ((Integer) tag) == writingToolsActiveAction;
            GradientDrawable bg = roundedBg(selected ? accent : idleBg, 14);
            if (neon && !selected) bg.setStroke(dp(1), neoDrawerAccentC(0x77));
            card.setBackground(bg);
            card.setTextColor(selected ? Color.WHITE : labelC());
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
    public void onLanguageChanged(boolean isArabic) {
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
        return "ABC";
    }

    private void updateAbcBackLabels(boolean isArabic) {
        String label = lettersKeyLabel(isArabic);
        if (clipAbcBackLabel != null) clipAbcBackLabel.setText(label);
        if (emojiAbcBackLabel != null) emojiAbcBackLabel.setText(label);
        if (kaomojiAbcBackLabel != null) kaomojiAbcBackLabel.setText(label);
    }

    @Override
    public void onCursorStep(boolean moveRight) {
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
            if (curSelStart < 0 || curSelEnd < 0) {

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

    private static final String LEAD_PUNCT = "¿¡«(\"'“‘[";
    private static final String TRAIL_PUNCT = ".,!?;:؟،؛۔)»\"”…।॥]";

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
        boolean start = (typedPrefix == null || typedPrefix.isEmpty()) && suggestionsStartCapital();
        List<String> out = new ArrayList<>(words.size());
        for (String w : words) {
            String cased = predictionEngine != null ? predictionEngine.preferredCase(w) : w;
            out.add(SuggestionCase.apply(cased, typedPrefix, start, keyboardView.isTurkish()));
        }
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

    private void refreshPredictions() {
        if (predictionsPending) return;
        predictionsPending = true;
        uiHandler.post(() -> {
            predictionsPending = false;
            refreshPredictionsNow();
        });
    }

    private void refreshPredictionsNow() {
        if (keyboardView == null) return;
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
        }
        if (otpChipWins(chipIc) && ctx[0].isEmpty() && fieldIsEmpty(chipIc)) {

            keyboardView.setToolbarIdleMode(false);
            keyboardView.setSuggestions(Arrays.asList("", currentOtpCode(), ""), 3);
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        if (!numericFieldActive && hasValidShotChip() && ctx[0].isEmpty() && chipFieldOk(chipIc)) {
            ensureShotThumb();
            keyboardView.setToolbarIdleMode(false);
            keyboardView.setMiddleBlocked(!editorAcceptsScreenshot());
            keyboardView.setSuggestions(Arrays.asList("", uiText("لقطة شاشة", "Screenshot", "Captura"), ""), 2);
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        if (smartReplyStripActive && ctx[0].isEmpty() && !passwordFieldActive && !numericFieldActive) {
            List<String> srChips = smartReplyDisplayChips();
            if (!srChips.isEmpty()) {
                keyboardView.setToolbarIdleMode(false);
                keyboardView.setContextChips(srChips);
                keyboardView.setEmojiKeySuggestion(null);
                keyboardView.clearKeyWords();
                return;
            }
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
            if (canShowSmartReplyChip()) {
                keyboardView.setContextChips(Arrays.asList("📋 " + clipChipDisplay(clipChipText), "✨ Smart Reply"));
            } else {
                keyboardView.setSuggestions(Arrays.asList("", clipChipDisplay(clipChipText), ""), 4);
            }
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        if (!noPasteField && !numericFieldActive && canShowSmartReplyChip() && ctx[0].isEmpty() && chipFieldOk(chipIc)) {
            keyboardView.setToolbarIdleMode(false);
            keyboardView.setContextChips(java.util.Collections.singletonList("✨ Smart Reply"));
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
        activeGrammarChip = null;
        activeGrammarChipSlot = -1;
        if (numericFieldActive || noSuggestionsField) {
            keyboardView.setToolbarIdleMode(false);
            keyboardView.setSuggestions(java.util.Collections.<String>emptyList());
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }

        // Clickable interactive grammar/spelling fix chip right in the suggestion strip.
        if (ctx[0].isEmpty() && chipIc != null && !passwordFieldActive
                && keyboardPrefs != null && keyboardPrefs.isAiWritingToolsEnabled()) {
            CharSequence recentSeq = textBefore(chipIc, 120);
            if (recentSeq != null && recentSeq.length() > 0) {
                List<WritingToolsEngine.GrammarChip> gChips =
                        WritingToolsEngine.extractGrammarChips(recentSeq.toString());
                if (!gChips.isEmpty()) {
                    activeGrammarChip = gChips.get(0);
                    activeGrammarChipSlot = 1;
                    keyboardView.setToolbarIdleMode(false);
                    keyboardView.setSuggestions(Arrays.asList("", activeGrammarChip.label, ""), 4);
                    keyboardView.setEmojiKeySuggestion(null);
                    keyboardView.clearKeyWords();
                    return;
                }
            }
        }

        if (ctx[0].isEmpty() && (ctx[1] == null || ctx[1].isEmpty())) {
            keyboardView.setToolbarIdleMode(true);
            keyboardView.setSuggestions(java.util.Collections.<String>emptyList());
            keyboardView.setEmojiKeySuggestion(null);
            keyboardView.clearKeyWords();
            return;
        }
        keyboardView.setToolbarIdleMode(false);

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
        try {
            predictionExecutor.execute(() -> {
                if (gen != predictionGen) return;
                final List<String> suggestions;
                final List<String> extras;
                if (keyWordsMode) {
                    List<List<String>> both = predictionEngine.getSuggestionsWithExtras(c0, c1, c2, arabic);
                    suggestions = both.get(0);
                    extras = both.get(1);
                } else {
                    suggestions = predictionEngine.getThreeSuggestions(c0, c1, c2, arabic);
                    extras = java.util.Collections.emptyList();
                }
                final java.util.Set<String> nextLetters = touchHintOk ? predictionEngine.possibleNextLetters(c0, arabic) : null;
                uiHandler.post(() -> {
                    if (gen != predictionGen || keyboardView == null) return;
                    keyboardView.setTouchHint(nextLetters, l -> predictionEngine.foldLetter(l, arabic));
                    List<String> cased = casedSuggestions(suggestions, c0);
                    if (keyWordsMode) {
                        // Words above the letters: the bar shows its tools, the words sit on the keys.
                        barWordsHidden = true;
                        keyboardView.setToolbarIdleMode(true);
                        keyboardView.setSuggestions(java.util.Collections.<String>emptyList());
                        // The three slots, then the next-best words to fill a key two slots would share.
                        keyWordExtras = extras;
                        List<String> onKeys = new ArrayList<>(cased);
                        onKeys.addAll(casedSuggestions(extras, c0));
                        keyboardView.setKeyWords(onKeys, cased.size(), c0, l -> predictionEngine.foldLetter(l, arabic));
                    } else {
                        barWordsHidden = false;
                        keyboardView.clearKeyWords();
                        keyboardView.setSuggestions(cased);
                    }
                    if (!arabic) {
                        keyboardView.updateAutoCapitalization(shouldAutoCapitalizeEnglish());
                    }
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            AppLogger.log("BlackBerryImeService", "refreshPredictionsNow()", e);
        }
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

    @Override
    public void onCharacterTyped(String text) {
        if (gifSearchFocused) {
            gifQueryBuilder.append(text);
            updateGifQueryDisplay();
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
        smartReplyStripActive = false;
        smartReplyLoading = false;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        final String acceptedWord = lastSuggestionWord;
        lastSuggestionWord = null;
        if (hindiTranslitActive()) {
            if (hindiComposer().handleCharacter(text)) {
                refreshPredictions();
                return;
            } else if (hindiComposer().isComposing()) {
                hindiComposer().finish();   // space or punctuation keeps the Hindi word
            }
        }
        if (banglaPhoneticActive()) {
            composer().setFixedLayout(keyboardPrefs.getBanglaLayout() >= 1);
            if (" ".equals(text) || "।".equals(text) || ".".equals(text)) {
                composer().finish();
            } else if (composer().handleCharacter(text)) {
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
        // spaces keep it.
        if (!" ".equals(text)) chipsFresh = false;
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
                String correction = predictionEngine.findAutoCorrection(currentPrefix, keyboardView.isArabic(), keyboardPrefs.isAutoCorrectStrong());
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
        refreshPredictions();
    }

    @Override
    public boolean onBackspaceSingle() {
        return backspaceOnce(false);
    }

    @Override
    public boolean onBackspaceRepeat() {
        return backspaceOnce(true);
    }

    /** held: part of a press-and-hold, so the removed text can be undone; a single tap hides the undo card. */
    private boolean backspaceOnce(boolean held) {
        if (gifSearchFocused) {
            int len = gifQueryBuilder.length();
            if (len <= 0) return false;
            gifQueryBuilder.deleteCharAt(len - 1);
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
            refreshPredictions();
            return true;
        }
        CharSequence selected = ic.getSelectedText(0);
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
                // In Bangla mode delete a whole Bengali visual cluster, so a conjunct is never
                // shattered into a base letter plus a dangling hasanta. Non-Bengali characters
                // (emoji, flags, etc.) keep grapheme deletion.
                CharSequence prev = textBefore(ic, 2);
                boolean bengaliBefore = prev != null && prev.length() > 0;
                if (bengaliBefore) {
                    int cp = Character.codePointBefore(prev, prev.length());
                    bengaliBefore = cp >= 0x0980 && cp <= 0x09FF;
                }
                int len = (keyboardView != null && keyboardView.isBangla() && bengaliBefore)
                        ? Math.max(1, BanglaClusterBackspace.deleteLength(textBefore(ic, 32)))
                        : lastGraphemeLength(ic);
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
            refreshPredictions();
        }
        return deleted;
    }

    private boolean undoAutoCorrectIfImmediate(InputConnection ic) {
        String expected = lastAutoCorrectResult + " ";
        CharSequence before = textBefore(ic, expected.length());
        if (before == null || !expected.equals(before.toString())) return false;
        ic.deleteSurroundingText(expected.length(), 0);
        ic.commitText(lastAutoCorrectOriginal, 1);
        rejectedAutoCorrectWord = lastAutoCorrectOriginal;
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
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        resetRomanComposing();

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
            ic.deleteSurroundingText(deleteLength, 0);
            keyboardPrefs.addStat("stat_swipe_deletes", 1);
        }
        refreshPredictions();
        return deleteLength > 0;
    }

    @Override
    public boolean onSwipeSelectAll() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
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
        if (activeGrammarChip != null && zoneIndex == activeGrammarChipSlot) {
            WritingToolsEngine.GrammarChip chip = activeGrammarChip;
            activeGrammarChip = null;
            activeGrammarChipSlot = -1;
            CharSequence beforeSeq = ic.getTextBeforeCursor(120, 0);
            if (beforeSeq != null) {
                String beforeStr = beforeSeq.toString();
                int idx = beforeStr.lastIndexOf(chip.wrong);
                if (idx >= 0) {
                    String tailAfter = beforeStr.substring(idx + chip.wrong.length());
                    int delLen = beforeStr.length() - idx;
                    ic.deleteSurroundingText(delLen, 0);
                    String replacement = chip.fix + tailAfter;
                    ic.commitText(replacement, 1);
                    int cAfter = cursorNow(ic);
                    if (cAfter >= 0) {
                        recordAutoCorrectUndo(chip.wrong + tailAfter, replacement, cAfter);
                    }
                }
            }
            refreshPredictions();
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
        List<String> suggestions = predictionEngine.getThreeSuggestions(currentPrefix, lastCompletedWord, lastCompletedWord2, keyboardView.isArabic());
        if (suggestions.isEmpty()) return;
        String chosen = (zoneIndex >= 0 && zoneIndex < suggestions.size()) ? suggestions.get(zoneIndex) : suggestions.get(0);
        // A next-best word flicked from its key (it fills a key two of the three slots shared).
        if (keyWordFlickPick && zoneIndex >= suggestions.size()) {
            int e = zoneIndex - suggestions.size();
            List<String> ex = keyWordExtras;
            if (e < 0 || e >= ex.size()) return;
            chosen = ex.get(e);
        }

        if (chosen == null || chosen.isEmpty()) return;
        // Learn the word as stored; insert it with the same first-letter case the bar showed.
        final String learnAs = chosen;
        {
            List<String> one = casedSuggestions(java.util.Collections.singletonList(chosen), currentPrefix);
            if (one != null && !one.isEmpty() && one.get(0) != null) chosen = one.get(0);
        }
        boolean learnableChoice = learnAs.indexOf(' ') < 0 && containsLetter(learnAs)
                && !learnAs.equals(keyboardPrefs.findShortcutExpansion(currentPrefix));

        if (!currentPrefix.isEmpty()) {
            // The pick replaces the whole word, also the letters after the cursor ("hel|lo"), and
            // reuses a space that already follows it instead of adding a second one.
            int tail = wordTailAfterCursor(ic);
            int afterLen = tail + (spaceAfterCursor(ic, tail) ? 1 : 0);
            replaceAroundCursor(ic, currentPrefix.length(), afterLen, chosen + spaceAfter(chosen));
            if (learnableChoice) learnInBackground(learnAs, lastCompletedWord, lastCompletedWord2, keyboardView.isArabic());
            keyboardPrefs.incrementFlickWordCount();
            keyboardPrefs.recordWord(keyboardView.getCurrentLangCode());
            keyboardPrefs.addStat("stat_saved_keys", Math.max(0, chosen.length() - currentPrefix.length() + 1));
        } else {
            CharSequence beforeCs = textBefore(ic, 2);
            String before = beforeCs != null ? beforeCs.toString() : "";
            String prefixSpace = (!before.isEmpty() && !Character.isWhitespace(before.charAt(before.length() - 1))) ? " " : "";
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
        ic.deleteSurroundingText(before, after);
        ic.commitText(text, 1);
    }

    /** How many letters of the current word continue after the cursor ("hel|lo" gives 2). */
    private int wordTailAfterCursor(InputConnection ic) {
        CharSequence a = ic.getTextAfterCursor(48, 0);
        if (a == null) return 0;
        int n = 0;
        while (n < a.length()) {
            char c = a.charAt(n);
            int t = Character.getType(c);
            if (Character.isLetterOrDigit(c) || c == '\'' || c == '\u2019'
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
            if (writingToolsDrawerView != null) {
                writingToolsDrawerView.setVisibility(View.GONE);
                stopWritingToolsShimmer();
            }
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

    private static boolean looksLikeUrlOrEmail(String t) {
        if (t == null) return false;
        String s = t.trim().toLowerCase(Locale.ROOT);
        if (s.contains("http://") || s.contains("https://") || s.startsWith("www.")) return true;
        return !s.contains(" ") && s.contains("@") && s.contains(".");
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

    private boolean canShowSmartReplyChip() {
        return BuildConfig.OTP_FEATURES_ENABLED
                && keyboardPrefs != null
                && keyboardPrefs.isAiWritingToolsEnabled()
                && keyboardPrefs.isAiSmartReplyEnabled()
                && !keyboardPrefs.getGeminiApiKey().trim().isEmpty()
                && !passwordFieldActive
                && !numericFieldActive
                && !noSuggestionsField
                && smartReplySourceMsg != null
                && !smartReplySourceMsg.isEmpty()
                && (SystemClock.elapsedRealtime() - smartReplySourceTime) <= SMART_REPLY_CLIP_MS;
    }

    private List<String> smartReplyDisplayChips() {
        if (smartReplyLoading) {
            return java.util.Collections.singletonList("✨ Thinking...");
        }
        if (smartReplySuggestions != null && !smartReplySuggestions.isEmpty()) {
            return smartReplySuggestions;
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
        if ("✨ Smart Reply".equals(chipText)) {
            if (smartReplySourceMsg == null || smartReplySourceMsg.isEmpty()) return;
            smartReplyStripActive = true;
            smartReplyLoading = true;
            smartReplySuggestions = java.util.Collections.emptyList();
            final int token = ++smartReplyToken;
            refreshPredictions();
            String langHint = keyboardView != null ? keyboardView.getCurrentLangCode() : "en";
            WritingToolsEngine.generateSmartReplies(this, smartReplySourceMsg, langHint,
                    (suggestions, sourceBadge, errorHint) -> {
                        if (token != smartReplyToken) return;
                        smartReplyLoading = false;
                        if (suggestions != null && !suggestions.isEmpty()) {
                            smartReplySuggestions = new ArrayList<>(suggestions);
                            smartReplyStripActive = true;
                        } else {
                            smartReplyStripActive = false;
                            showKbToast(errorHint != null ? errorHint : "Smart Reply unavailable");
                        }
                        refreshPredictions();
                    });
            return;
        }
        if ("✨ Thinking...".equals(chipText)) {
            return;
        }
        if (smartReplyStripActive && smartReplySuggestions.contains(chipText)) {
            if (ic != null) {
                ic.commitText(chipText, 1);
            }
            smartReplyStripActive = false;
            smartReplySuggestions = java.util.Collections.emptyList();
            smartReplySourceMsg = null;
            clearClipChip();
            refreshPredictions();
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
        if (voiceController != null && voiceController.isListening()) voiceController.cancel();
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
            String corrected = autoCorrectBeforeEnter(ic, ctx[0]);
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
    private String autoCorrectBeforeEnter(InputConnection ic, String word) {
        try {
            if (keyboardView == null || !keyboardPrefs.isAutoCorrectEnabled() || noSuggestionsField || autoCorrectBlocked || numericFieldActive
                    || word.indexOf('@') >= 0
                    || word.equalsIgnoreCase(rejectedAutoCorrectWord)
                    || keyboardPrefs.isAutoCorrectException(word)) return null;
            String correction = predictionEngine.findAutoCorrection(word, keyboardView.isArabic(), keyboardPrefs.isAutoCorrectStrong());
            if (correction == null) return null;
            correction = keepEdgePunctuation(word, correction);
            ic.deleteSurroundingText(word.length(), 0);
            ic.commitText(correction, 1);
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
    private int keyBgC()      { return keyboardView != null ? keyboardView.getKeyBgColor() : Color.parseColor("#303030"); }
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

    private static class BottomBarRefs {
        LinearLayout bar;
        FrameLayout abcWrap;
        TextView abcLabel;
        FrameLayout delWrap;
        FrameLayout searchWrap;
        KeyShapeBackgroundView abcBg;
        KeyShapeBackgroundView delBg;
    }

    private BottomBarRefs clipBottomBarRefs;
    private BottomBarRefs emojiBottomBarRefs;

    private void refreshFloatingCapsuleColors(BottomBarRefs refs) {
        if (refs == null) return;
        if (refs.abcWrap != null) {
            refs.abcWrap.setBackground(buildFloatingCapsuleDrawable());
        }
        if (refs.delWrap != null) {
            refs.delWrap.setBackground(buildFloatingCapsuleDrawable());
        }
        if (refs.searchWrap != null) {
            refs.searchWrap.setBackground(buildFloatingCapsuleDrawable());
        }
    }

    private BottomBarRefs buildBottomLettersBar(final boolean withBackspace) {
        BottomBarRefs refs = new BottomBarRefs();

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        bar.setBackgroundColor(Color.TRANSPARENT);
        bar.setPadding(dp(10), 0, dp(10), 0);
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
        refs.bar = bar;

        int style = (keyboardView != null) ? keyboardView.getActiveKeyboardStyle() : KeyboardPreferences.STYLE_BLACKBERRY_FRETS;
        int fillColor = (keyboardView != null) ? keyboardView.getKeySpecialBgColor() : Color.parseColor("#262B35");
        int shadowColor = (keyboardView != null) ? keyboardView.getKeyShadowColor() : Color.parseColor("#0F1115");
        int outlineColor = (keyboardView != null) ? keyboardView.getKeyOutlineColor() : Color.parseColor("#475569");
        int dividerColor = (keyboardView != null) ? keyboardView.getKeyDividerColor() : Color.parseColor("#262B35");
        int labelColor = (keyboardView != null) ? keyboardView.getKeyLabelColor() : Color.WHITE;

        FrameLayout abcWrap = new FrameLayout(this);
        abcWrap.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(40)));

        KeyShapeBackgroundView abcBg = new KeyShapeBackgroundView(this, style, fillColor, shadowColor, outlineColor, dividerColor);
        abcBg.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        abcWrap.setBackground(buildFloatingCapsuleDrawable());
        refs.abcBg = abcBg;

        TextView abcLabel = new TextView(this);
        abcLabel.setText(keyboardView == null ? "أبجد" : lettersKeyLabel(keyboardView.isArabic()));
        abcLabel.setTextColor(labelC());
        abcLabel.setTypeface(Typeface.DEFAULT_BOLD);
        abcLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        abcLabel.setGravity(Gravity.CENTER);
        abcLabel.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        abcWrap.addView(abcLabel);
        abcWrap.setOnClickListener(v -> {
            soundController.playKeyClick();
            showKeyboardMain();
        });

        refs.abcWrap = abcWrap;
        refs.abcLabel = abcLabel;
        bar.addView(abcWrap);

        android.widget.Space spacer = new android.widget.Space(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 0, 1f));
        bar.addView(spacer);

        if (withBackspace) {
            FrameLayout delWrap = new FrameLayout(this);
            delWrap.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(40)));
            refs.delBg = null;

            delWrap.setBackground(buildFloatingCapsuleDrawable());

            TextView delIcon = new TextView(this);
            delIcon.setText("⌫");
            delIcon.setTextColor(labelColor);
            delIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
            delIcon.setGravity(Gravity.CENTER);
            delIcon.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            delWrap.addView(delIcon);
            delWrap.setOnClickListener(v -> {
                soundController.playKeyClick();
                onBackspaceSingle();
            });

            refs.delWrap = delWrap;
            bar.addView(delWrap);
        }

        return refs;
    }

    private void refreshBottomBarGeometry() {
        if (keyboardView == null) return;
        int width = keyboardView.getWidth();
        if (width <= 0) width = getResources().getDisplayMetrics().widthPixels;
        if (width <= 0) return;

        int edgeGap = Math.round(keyboardView.getBottomRowEdgeInsetPx(width));
        int symW = Math.round(keyboardView.getSymbolsKeyWidthPx(width));
        int rowH = Math.round(keyboardView.getBottomRowHeightPx());
        float gapX = keyboardView.getTabletKeyGapXPx(width);
        float gapY = keyboardView.getTabletKeyGapYPx(width);
        boolean tablet = gapX > 0f;

        applyBottomBarGeometry(clipBottomBarRefs, edgeGap, symW, rowH, gapX, gapY);
        applyBottomBarGeometry(emojiBottomBarRefs, edgeGap, symW, rowH, gapX, gapY);

        int contentSidePad = dp(4) + edgeGap;
        if (clipsListContainer != null) {
            clipsListContainer.setPadding(contentSidePad, clipsListContainer.getPaddingTop(),
                    contentSidePad, clipsListContainer.getPaddingBottom());
        }
        if (emojiSectionsHost != null) {
            emojiSectionsHost.setPadding(contentSidePad, emojiSectionsHost.getPaddingTop(),
                    contentSidePad, emojiSectionsHost.getPaddingBottom());
        }

        if (emojiHeaderRow != null) {
            emojiHeaderRow.setPadding(tablet ? edgeGap : dp(8), dp(5), tablet ? edgeGap : dp(8), dp(5));
        }
        if (clipHeaderRow != null) {
            clipHeaderRow.setPadding(tablet ? edgeGap + dp(6) : dp(14), dp(6),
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

    private void applyBottomBarGeometry(BottomBarRefs refs, int edgeGap, int symW, int rowH, float gapX, float gapY) {
        if (refs == null || refs.bar == null) return;
        refreshFloatingCapsuleColors(refs);
        if (refs.abcBg != null) refs.abcBg.setExtraInset(gapX, gapY);
        if (refs.delBg != null) refs.delBg.setExtraInset(gapX, gapY);

        int leftPad = edgeGap;
        int rightPad = (refs.delWrap != null) ? Math.max(edgeGap, dp(8)) : edgeGap;
        refs.bar.setPadding(leftPad, 0, rightPad, 0);
        ViewGroup.LayoutParams barLp = refs.bar.getLayoutParams();
        if (barLp != null) {
            barLp.height = rowH;
            refs.bar.setLayoutParams(barLp);
        }
        if (refs.abcWrap != null) {
            ViewGroup.LayoutParams lp = refs.abcWrap.getLayoutParams();
            if (lp != null) {
                lp.width = symW;
                lp.height = rowH;
                refs.abcWrap.setLayoutParams(lp);
            }
        }
        if (refs.delWrap != null) {
            ViewGroup.LayoutParams lp = refs.delWrap.getLayoutParams();
            if (lp != null) {
                lp.width = symW;
                lp.height = rowH;
                refs.delWrap.setLayoutParams(lp);
            }
        }
        if (refs.searchWrap != null) {
            ViewGroup.LayoutParams lp = refs.searchWrap.getLayoutParams();
            if (lp != null) {
                lp.width = symW;
                lp.height = rowH;
                refs.searchWrap.setLayoutParams(lp);
            }
        }
    }

    private LinearLayout buildClipboardAndResizeDrawer() {
        LinearLayout container = new LinearLayout(this);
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
        oneHandHeaderBtn = null;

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

        clipBottomBarRefs = buildBottomLettersBar(false);
        FrameLayout.LayoutParams clipBarLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clipBarLp.gravity = Gravity.BOTTOM;
        clipBottomBarRefs.bar.setLayoutParams(clipBarLp);
        clipContentFrame.addView(clipBottomBarRefs.bar);
        clipAbcBackLabel = clipBottomBarRefs.abcLabel;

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
        applyClipHeaderButtons();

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
    private void showTextEditPanel(boolean show) {
        textEditShowing = show;
        textEditSelecting = false;
        if (show) exitClipMultiSelectMode();
        updateTextEditSelectLook();
        applyClipHeaderButtons();
        if (clipListFrame != null) clipListFrame.setVisibility(show ? View.GONE : View.VISIBLE);
        if (textEditPanel != null) textEditPanel.setVisibility(show ? View.VISIBLE : View.GONE);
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
        int sideC = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                ? BlackBerryKeyboardView.NEO_RGB_SPECIAL_BG
                : ((labelC() & 0x00FFFFFF) | 0x26000000);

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
            showThemedMenu(v, items.toArray(new View[0]));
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
        int rootW = rootContainer.getWidth();
        int rootH0 = rootContainer.getHeight();
        final FrameLayout overlay = new FrameLayout(this);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(rootW, rootH0));
        overlay.setClickable(true);
        overlay.setOnClickListener(v -> dismissClipMenu());

        int[] anchorOff = offsetWithinRoot(anchor);
        final int anchorTop = anchorOff[1];
        final int anchorBottom = anchorTop + anchor.getHeight();
        int anchorLeft = anchorOff[0];

        int menuWidth = dp(176);
        int maxLeft = Math.max(dp(6), rootContainer.getWidth() - menuWidth - dp(6));
        int clampedLeft = Math.max(dp(6), Math.min(anchorLeft, maxLeft));

        FrameLayout.LayoutParams menuLp = new FrameLayout.LayoutParams(menuWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        menuLp.leftMargin = clampedLeft;
        menuLp.topMargin = anchorBottom + dp(4);
        // Measure the menu now so its final position is known before it is ever shown: flip
        // above the anchor when it would overflow below, then clamp inside the keyboard so
        // neither row can be clipped (the post-layout height was unreliable for lower items).
        menu.measure(View.MeasureSpec.makeMeasureSpec(menuWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int menuH = menu.getMeasuredHeight();
        int rootH = rootH0;
        int gap = dp(4);
        int top = anchorBottom + gap;
        if (top + menuH > rootH - gap) {
            top = anchorTop - menuH - gap;
        }
        top = Math.max(gap, Math.min(top, rootH - menuH - gap));
        menuLp.topMargin = top;
        menu.setLayoutParams(menuLp);

        overlay.addView(menu);
        rootContainer.addView(overlay);
        activeClipMenuOverlay = overlay;
        menu.setAlpha(0f);
        menu.setScaleX(0.92f);
        menu.setScaleY(0.92f);
        menu.setPivotX(menuWidth / 2f);
        menu.setPivotY(top > anchorTop ? 0f : menuH);
        menu.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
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
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        setShellBackground(container);
        container.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(309)));
        container.setVisibility(View.GONE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(sugBarC());
        header.setPadding(dp(8), dp(5), dp(8), dp(5));
        emojiHeaderRow = header;

        LinearLayout tabsRow = new LinearLayout(this);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setGravity(Gravity.CENTER_VERTICAL);
        tabsRow.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Search first in the tab row, as on Gboard (no longer a floating key over the grid).
        // It opens the normal keyboard with the emoji search bar above it.
        ModernIconView searchTab = new ModernIconView(this, ModernIconView.ICON_SEARCH, labelC(), Color.TRANSPARENT);
        searchTab.setStyle(0.86f, 2.0f);
        LinearLayout.LayoutParams lpSearchTab = new LinearLayout.LayoutParams(0, dp(38), 1f);
        lpSearchTab.leftMargin = dp(2);
        lpSearchTab.rightMargin = dp(2);
        searchTab.setLayoutParams(lpSearchTab);
        searchTab.setContentDescription("Search emoji");
        searchTab.setOnClickListener(v -> {
            soundController.playKeyClick();
            openEmojiSearchKeyboard();
        });
        tabsRow.addView(searchTab);

        emojiTabViews.clear();
        for (int i = 0; i < EMOJI_CAT_ICON_TYPES.length; i++) {
            final int catIdx = i;
            View tab;
            String emoji = EMOJI_CAT_TAB_EMOJI[i];
            if (emoji != null) {
                TextView emojiTab = new TextView(this);
                emojiTab.setText(emoji);
                emojiTab.setGravity(Gravity.CENTER);
                emojiTab.setIncludeFontPadding(false);
                emojiTab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
                emojiTab.setPadding(dp(2), dp(5), dp(2), dp(5));
                tab = emojiTab;
            } else {
                ModernIconView iconTab = new ModernIconView(this, EMOJI_CAT_ICON_TYPES[i], labelC(), Color.TRANSPARENT);
                iconTab.setStyle(0.86f, 2.0f);
                tab = iconTab;
            }
            LinearLayout.LayoutParams lpTab = new LinearLayout.LayoutParams(0, dp(38), 1f);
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
        header.addView(backIconBtn);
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

        emojiScroll = new ScrollView(this);
        emojiScroll.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        emojiScroll.setVerticalScrollBarEnabled(false);
        emojiScroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> updateActiveEmojiTabFromScroll(sy));

        emojiScroll.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                suppressEmojiTabScrollSync = false;
            }
            return false;
        });

        emojiSectionsHost = new LinearLayout(this);
        emojiSectionsHost.setOrientation(LinearLayout.VERTICAL);
        emojiSectionsHost.setPadding(dp(6), dp(2), dp(6), dp(56));
        emojiScroll.addView(emojiSectionsHost);
        emojiContentFrame.addView(emojiScroll);

        emojiBottomBarRefs = buildBottomLettersBar(true);
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.gravity = Gravity.BOTTOM;
        emojiBottomBarRefs.bar.setLayoutParams(barLp);
        emojiContentFrame.addView(emojiBottomBarRefs.bar);
        emojiAbcBackLabel = emojiBottomBarRefs.abcLabel;


        container.addView(emojiContentFrame);

        boolean gifArabic = keyboardView == null || keyboardView.isArabic();
        gifPanel = new FrameLayout(this);
        gifPanel.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        gifPanel.setVisibility(View.GONE);

        LinearLayout gifCol = new LinearLayout(this);
        gifCol.setOrientation(LinearLayout.VERTICAL);
        gifCol.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final LinearLayout gifSearchRow = new LinearLayout(this);
        gifSearchRowView = gifSearchRow;
        gifSearchRow.setOrientation(LinearLayout.HORIZONTAL);
        gifSearchRow.setGravity(Gravity.CENTER_VERTICAL);
        gifSearchRow.setBackground(roundedBg(gifSearchFieldC(), 16));
        // Small oval magnifier button floating in the top-right corner of the GIF grid, so GIFs
        // scroll under it. Tapping it opens the real search field above the keyboard.
        FrameLayout.LayoutParams lpSearchRow = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32), Gravity.TOP | Gravity.RIGHT);
        lpSearchRow.setMargins(dp(8), dp(6), dp(8), dp(6));
        gifSearchRow.setLayoutParams(lpSearchRow);
        gifSearchRow.setMinimumWidth(dp(52));
        gifSearchRow.setGravity(Gravity.CENTER);

        // Kept only as the holder of the current query text (not shown).
        gifSearchBox = new TextView(this);

        gifSearchIconView = new ModernIconView(this, ModernIconView.ICON_SEARCH, labelC(), Color.TRANSPARENT);
        gifSearchIconView.setStyle(0.9f, 2.1f);
        LinearLayout.LayoutParams lpIc = new LinearLayout.LayoutParams(dp(22), dp(22));
        lpIc.setMargins(dp(14), 0, dp(14), 0);
        gifSearchIconView.setLayoutParams(lpIc);
        gifKlipyPillLabel = new TextView(this);
        gifKlipyPillLabel.setText(uiText("مقدَّم من KLIPY", "Powered by KLIPY", "Ofrecido por KLIPY"));
        gifKlipyPillLabel.setTextColor((labelC() & 0x00FFFFFF) | 0xE6000000);
        gifKlipyPillLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        gifKlipyPillLabel.setSingleLine(true);
        LinearLayout.LayoutParams lpKl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpKl.setMargins(dp(12), 0, 0, 0);
        gifKlipyPillLabel.setLayoutParams(lpKl);
        gifSearchRow.addView(gifKlipyPillLabel);
        gifSearchRow.addView(gifSearchIconView);
        gifSearchRow.setOnClickListener(v -> {
            soundController.playKeyClick();
            emojiSearchMode = false;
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
            gifLastQuery = "";
            updateGifSearchBoxDisplay("");
            loadGifResults(true, "");
        });
        gifSearchRow.addView(gifSearchClearBtn);


        gifStatusText = new TextView(this);
        gifStatusText.setGravity(Gravity.CENTER);
        gifStatusText.setTextColor(subC());
        gifStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        gifStatusText.setPadding(dp(16), dp(24 + 44), dp(16), dp(16));
        gifStatusText.setVisibility(View.GONE);
        gifCol.addView(gifStatusText);

        gifScroll = new ScrollView(this);
        gifScroll.setVerticalScrollBarEnabled(false);
        gifScroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        gifGrid = new LinearLayout(this);
        gifGrid.setOrientation(LinearLayout.VERTICAL);
        gifGrid.setPadding(dp(4), dp(44), dp(4), dp(6));
        gifScroll.addView(gifGrid);
        gifCol.addView(gifScroll);

        gifPanel.addView(gifCol);
        gifPanel.addView(gifSearchRow);
        // The KLIPY credit now lives inside the floating search pill (no bar over the GIFs).
        buildGifAttributionBar();
        container.addView(gifPanel);

        BottomBarRefs kaomojiBarRefs = buildBottomLettersBar(true);
        kaomojiAbcBackLabel = kaomojiBarRefs.abcLabel;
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
                kaomojiBarRefs.bar,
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

        rebuildEmojiSections();
        return container;
    }

    private void rebuildEmojiSections() {
        if (emojiSectionsHost == null) return;
        emojiSectionsHost.removeAllViews();
        emojiSectionHeaders.clear();

        String[] catTitles = emojiCatTitles();
        boolean frequentMode = keyboardPrefs != null && keyboardPrefs.isFrequentlyUsedEmojisEnabled();
        String firstTabTitle = frequentMode
                ? uiText("الأكثر استخداماً", "Frequently used", "Usados con frecuencia")
                : catTitles[0];
        for (int c = 0; c < catTitles.length; c++) {
            TextView title = new TextView(this);
            title.setText(c == 0 ? firstTabTitle : catTitles[c]);
            title.setTextColor(subC());
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setPadding(dp(8), dp(10), dp(8), dp(4));
            emojiSectionsHost.addView(title);
            emojiSectionHeaders.add(title);

            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(emojiGridCols);
            if (c == 0) emojiRecentGrid = grid;
            fillEmojiGrid(grid, c == 0 ? keyboardPrefs.getDisplayRecentEmojis() : Arrays.asList(EMOJI_CATEGORIES[c]), c == 0);
            emojiSectionsHost.addView(grid);
            if (c == 0) {
                TextView empty = new TextView(this);
                empty.setText(frequentMode
                        ? uiText("لا توجد إيموجي متكررة بعد", "No frequently used emojis yet", "Aún no hay emojis frecuentes")
                        : uiText("لا توجد إيموجي مستخدمة حديثاً", "No recent emojis yet", "Aún no hay emojis recientes"));
                empty.setTextColor(subC());
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(dp(8), dp(18), dp(8), dp(22));
                emojiRecentEmptyText = empty;
                emojiSectionsHost.addView(empty);
            }
        }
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
                    return false;
                }
                return true;
            }
        });
    }

    private int firstEmojiTab() {
        return keyboardPrefs.getDisplayRecentEmojis().isEmpty() && emojiTabViews.size() > 1 ? 1 : 0;
    }

    private void fillEmojiGrid(final GridLayout grid, List<String> emojis, final boolean recent) {
        grid.removeAllViews();
        int cellW = emojiGridCellW > 0 ? emojiGridCellW
                : Math.max(dp(38), (getResources().getDisplayMetrics().widthPixels - dp(20)) / 8);
        for (final String em : emojis) {
            final boolean toned = !recent && supportsSkinTone(em);
            final android.graphics.Paint markPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            markPaint.setColor(subC());
            final android.graphics.Path markPath = new android.graphics.Path();
            TextView tv = new TextView(this) {
                @Override protected void onDraw(android.graphics.Canvas canvas) {
                    super.onDraw(canvas);
                    if (!toned) return;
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
            } else if (supportsSkinTone(em)) {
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
            if (isSkinBase(cp)) {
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

    private void scrollToEmojiSection(int index) {
        if (gifPanelShown) hideGifPanel();
        if (kaomojiPanelShown) hideKaomojiPanel();
        if (emojiScroll == null || index < 0 || index >= emojiSectionHeaders.size()) return;
        updateEmojiTabHighlight(index);
        emojiScroll.smoothScrollTo(0, emojiSectionHeaders.get(index).getTop());
    }

    /** شريط إسناد "Powered by KLIPY" — ثابت وظاهر دائماً فوق نتائج/بحث الـ GIF، كما تشترط سياسة KLIPY.
     *  ملاحظة: نص فقط مؤقتاً بدون شعار KLIPY الرسمي — شوف إرشادات العلامة التجارية الخاصة بهم
     *  وأضف الشعار المناسب لاحقاً. */
    private View buildGifAttributionBar() {
        boolean arabic = keyboardView == null || keyboardView.isRtlScript();

        LinearLayout bar = new LinearLayout(this);
        gifAttributionBar = bar;
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL | (arabic ? Gravity.RIGHT : Gravity.LEFT));
        // ~25% transparent so GIFs scroll visibly behind it; the label stays fully readable.
        bar.setBackground(new android.graphics.drawable.ColorDrawable((sugBarC() & 0x00FFFFFF) | 0xBF000000));
        bar.setPadding(dp(10), 0, dp(10), 0);

        TextView label = new TextView(this);
        gifAttributionLabel = label;
        label.setText(uiText("مقدَّم من KLIPY", "Powered by KLIPY", "Ofrecido por KLIPY"));
        label.setTextColor((labelC() & 0x00FFFFFF) | 0xF2000000);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        label.setPadding(dp(6), 0, dp(6), 0);
        label.setIncludeFontPadding(false);
        bar.addView(label);

        return bar;
    }

    private void updateGifAttributionBar() {
        if (gifAttributionBar == null || gifAttributionLabel == null) return;
        boolean arabic = keyboardView == null || keyboardView.isRtlScript();
        gifAttributionBar.setGravity(Gravity.CENTER_VERTICAL | (arabic ? Gravity.RIGHT : Gravity.LEFT));
        gifAttributionLabel.setText(uiText("مقدَّم من KLIPY", "Powered by KLIPY", "Ofrecido por KLIPY"));
        if (gifKlipyPillLabel != null) gifKlipyPillLabel.setText(gifAttributionLabel.getText());
    }

    private void showGifPanel() {
        if (gifPanel == null) return;
        if (kaomojiPanelShown) hideKaomojiPanel();
        gifPanelShown = true;
        if (emojiContentFrameView != null) emojiContentFrameView.setVisibility(View.GONE);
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
        String activeLangCode = keyboardView != null ? keyboardView.getActiveLanguageCode() : KeyboardPreferences.LANG_EN;
        if (gifLastQuery == null) {
            gifLastQuery = "";
            updateGifSearchBoxDisplay("");
            loadGifResults(true, "");
        } else if (!gifLastLoadedLangCode.equals(activeLangCode)) {
            loadGifResults(gifLastQuery.isEmpty(), gifLastQuery);
        }
    }

    private void hideGifPanel() {
        if (gifSearchFocused) closeGifSearchKeyboard(false);
        if (!gifPanelShown) return;
        gifPanelShown = false;
        if (gifPanel != null) gifPanel.setVisibility(View.GONE);
        if (emojiContentFrameView != null && !kaomojiPanelShown) emojiContentFrameView.setVisibility(View.VISIBLE);
        if (gifTabView != null) {
            gifTabView.setAlpha(0.60f);
            gifTabView.setBackgroundColor(Color.TRANSPARENT);
        }
    }

    private void showKaomojiPanel() {
        if (kaomojiController == null) return;
        if (gifPanelShown) hideGifPanel();
        kaomojiPanelShown = true;
        if (emojiContentFrameView != null) emojiContentFrameView.setVisibility(View.GONE);
        kaomojiController.refresh(this);
        kaomojiController.root.setVisibility(View.VISIBLE);
        if (kaomojiTabView != null) {
            kaomojiTabView.setAlpha(1.0f);
            kaomojiTabView.setBackground(activeDrawerTabBg());
        }
        if (gifTabView != null) {
            gifTabView.setAlpha(0.60f);
            gifTabView.setBackgroundColor(Color.TRANSPARENT);
        }
        for (View t : emojiTabViews) {
            t.setAlpha(0.60f);
            t.setBackgroundColor(Color.TRANSPARENT);
        }
    }

    private void hideKaomojiPanel() {
        if (!kaomojiPanelShown) return;
        kaomojiPanelShown = false;
        if (kaomojiController != null) kaomojiController.root.setVisibility(View.GONE);
        if (emojiContentFrameView != null && !gifPanelShown) emojiContentFrameView.setVisibility(View.VISIBLE);
        if (kaomojiTabView != null) {
            kaomojiTabView.setAlpha(0.60f);
            kaomojiTabView.setBackgroundColor(Color.TRANSPARENT);
        }
    }

    // The search bar's colors used to be fixed once, when the keyboard view was first built, so
    // after any theme change the bar kept the old theme's background while its text followed the
    // current theme (dark text on a dark bar with the white theme, a leftover tint after
    // switching back to black). Re-applying them every time the bar opens keeps it in sync.
    private LinearLayout gifSearchRowView;
    private ModernIconView gifSearchIconView;

    /** The (non-typing) GIF search field: the suggestion-bar color at 85% opacity. */
    private int gifSearchFieldC() {
        return (sugBarC() & 0x00FFFFFF) | 0xC7000000;
    }

    private void refreshGifSearchBarColors() {
        if (gifSearchRowView != null) gifSearchRowView.setBackground(roundedBg(gifSearchFieldC(), 16));
        if (gifSearchIconView != null) gifSearchIconView.setColors(labelC(), Color.TRANSPARENT);
        if (gifKlipyPillLabel != null) gifKlipyPillLabel.setTextColor((labelC() & 0x00FFFFFF) | 0xE6000000);
        if (gifSearchClearBtn != null) gifSearchClearBtn.setTextColor(labelC());
        // The full-width strip behind the rounded search pill had no background of its own, so it
        // showed the window's old color (black) until the keyboard was closed and reopened.
        if (gifSearchBar != null) gifSearchBar.setBackgroundColor(Color.TRANSPARENT);
        if (gifBarRowView != null) gifBarRowView.setBackground(gifFloatingPillBg());
        if (gifCancelBtnView != null) gifCancelBtnView.setTextColor(labelC());
        updateGifQueryDisplay();
    }

    private void openGifSearchKeyboard() {
        if (keyboardView == null || gifSearchBar == null) return;
        gifSearchFocused = true;
        refreshGifSearchBarColors();
        gifQueryBuilder.setLength(0);
        if (!emojiSearchMode && gifLastQuery != null) gifQueryBuilder.append(gifLastQuery);
        updateGifQueryDisplay();

        keyboardView.exitSymbolsIfActive();
        if (emojiDrawerView != null) emojiDrawerView.setVisibility(View.GONE);
        keyboardView.setVisibility(View.VISIBLE);
        gifSearchBar.setVisibility(View.VISIBLE);
        syncKeyboardOverlaysAndMargins();
        applyNavigationBarColor();
        updateOneHandedSwitchButton();
        forceWindowRepaintAfterResize();
    }

    private void closeGifSearchKeyboard(boolean runSearch) {
        if (!gifSearchFocused) return;
        gifSearchFocused = false;
        final boolean wasEmojiSearch = emojiSearchMode;
        emojiSearchMode = false;
        applySearchBarMode();
        applyNavigationBarColor();
        String typed = gifQueryBuilder.toString().trim();
        if (gifSearchBar != null) gifSearchBar.setVisibility(View.GONE);
        if (keyboardView != null) {
            keyboardView.setVisibility(View.GONE);
        }
        syncKeyboardOverlaysAndMargins();
        if (emojiDrawerView != null) emojiDrawerView.setVisibility(View.VISIBLE);
        if (wasEmojiSearch) {
            gifQueryBuilder.setLength(0);
            // Emoji picked from the search show up in "Recently used" / "Frequently used" right away.
            if (emojiRecentGrid != null) {
                fillEmojiGrid(emojiRecentGrid, keyboardPrefs.getDisplayRecentEmojis(), true);
                applyRecentEmojiVisibility();
            }
        } else if (runSearch) {
            gifLastQuery = typed;
            loadGifResults(typed.isEmpty(), typed);
        }
        updateGifSearchBoxDisplay(gifLastQuery);
        updateOneHandedSwitchButton();
        forceWindowRepaintAfterResize();
    }

    private void updateGifQueryDisplay() {
        if (gifQueryDisplay == null) return;
        String q = gifQueryBuilder.toString();
        if (q.isEmpty()) {
            gifQueryDisplay.setText(emojiSearchMode
                    ? uiText("ابحث عن إيموجي...", "Search emoji...", "Buscar emoji...")
                    : uiText("ابحث في KLIPY...", "Search KLIPY...", "Buscar en KLIPY..."));
            gifQueryDisplay.setTextColor(subC());
        } else {
            gifQueryDisplay.setText(q);
            gifQueryDisplay.setTextColor(labelC());
        }
        if (emojiSearchMode) refreshEmojiSearchResults();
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
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) gifQueryDisplay.getLayoutParams();
        if (emojiSearchMode) {
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.weight = 0f;
            gifQueryDisplay.setMaxWidth(Math.round(getResources().getDisplayMetrics().widthPixels * 0.4f));
            gifQueryDisplay.setEllipsize(android.text.TextUtils.TruncateAt.START);
        } else {
            lp.width = 0;
            lp.weight = 1f;
            gifQueryDisplay.setMaxWidth(Integer.MAX_VALUE);
            gifQueryDisplay.setEllipsize(null);
        }
        gifQueryDisplay.setLayoutParams(lp);
        if (emojiSearchResultsScroll != null) {
            emojiSearchResultsScroll.setVisibility(emojiSearchMode ? View.VISIBLE : View.GONE);
        }
        if (!emojiSearchMode && emojiSearchResultsRow != null) emojiSearchResultsRow.removeAllViews();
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

    private void refreshEmojiSearchResults() {
        if (emojiSearchResultsRow == null) return;
        emojiSearchResultsRow.removeAllViews();
        String q = gifQueryBuilder.toString().trim();
        List<String> recents = keyboardPrefs.getDisplayRecentEmojis();
        List<String> results;
        if (q.isEmpty()) {
            // Nothing typed yet: show nothing, only the placeholder.
            results = java.util.Collections.emptyList();
        } else {
            List<EmojiSearch.Index> indexes = new ArrayList<>();
            for (String c : emojiSearchLangCodes()) indexes.add(emojiSearchIndex(c));
            String lang = keyboardView != null ? keyboardView.getActiveLanguageCode() : null;
            results = EmojiSearch.search(indexes, q, EmojiSuggester.suggestFor(q, lang), recents, 60);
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
            final String shown = (!q.isEmpty() && tone != 0 && supportsSkinTone(em)) ? withSkinTone(em, tone) : em;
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
            gifSearchBox.setText(uiText("ابحث في KLIPY...", "Search KLIPY...", "Buscar en KLIPY..."));
            gifSearchBox.setTextColor((labelC() & 0x00FFFFFF) | 0xD0000000);
        }
        if (gifSearchClearBtn != null) gifSearchClearBtn.setVisibility(hasQuery ? View.VISIBLE : View.GONE);
    }

    private void reloadGifPanelIfVisible() {
        if (!gifPanelShown) return;
        String q = gifLastQuery == null ? "" : gifLastQuery;
        loadGifResults(q.isEmpty(), q);
    }

    private void loadGifResults(boolean trending, String query) {
        gifLastLoadedLangCode = keyboardView != null ? keyboardView.getActiveLanguageCode() : KeyboardPreferences.LANG_EN;
        if (gifStatusText != null) {
            gifStatusText.setText(uiText("جاري التحميل...", "Loading...", "Cargando..."));
            gifStatusText.setVisibility(View.VISIBLE);
        }
        if (gifGrid != null) gifGrid.removeAllViews();
        boolean showRecents = trending || query.isEmpty();
        KlipyClient.Callback cb = (results, error) -> {
            if (gifGrid == null || gifStatusText == null) return;
            if (error != null) {
                if (KlipyClient.ERROR_MISSING_KEY.equals(error)) {
                    gifStatusText.setText(uiText(
                            "مفتاح GIF غير مُعدّ — أضف مفتاح KLIPY مجاني من الإعدادات",
                            KlipyClient.ERROR_MISSING_KEY,
                            "Clave de API de GIF no configurada — añade una clave gratuita de KLIPY en Ajustes"));
                    gifStatusText.setVisibility(View.VISIBLE);
                    gifGrid.removeAllViews();
                    LinearLayout ctaWrap = new LinearLayout(this);
                    ctaWrap.setOrientation(LinearLayout.VERTICAL);
                    ctaWrap.setGravity(Gravity.CENTER_HORIZONTAL);
                    ctaWrap.setPadding(dp(16), dp(4), dp(16), dp(16));
                    int accentFill = (keyboardView != null && keyboardView.isNeoRgbLedTheme())
                            ? neoDrawerAccentC(0xFF)
                            : Color.parseColor("#2563EB");
                    TextView openSettingsBtn = new TextView(this);
                    openSettingsBtn.setText(uiText("فتح الإعدادات", "Open Settings", "Abrir Ajustes"));
                    openSettingsBtn.setTextColor(KeyStylePreviewView.isLightColor(accentFill)
                            ? Color.parseColor("#0B1B3A") : Color.WHITE);
                    openSettingsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                    openSettingsBtn.setTypeface(Typeface.DEFAULT_BOLD);
                    openSettingsBtn.setPadding(dp(20), dp(10), dp(20), dp(10));
                    openSettingsBtn.setBackground(roundedBg(accentFill, 20));
                    openSettingsBtn.setOnClickListener(v -> {
                        soundController.playKeyClick();
                        openAdvancedSettingsFromKeyboard();
                    });
                    ctaWrap.addView(openSettingsBtn, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    gifGrid.addView(ctaWrap, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    return;
                }
                gifStatusText.setText(uiText("تعذّر التحميل: ", "Couldn't load: ", "No se pudo cargar: ") + error);
                gifStatusText.setVisibility(View.VISIBLE);
                return;
            }
            List<KlipyClient.GifResult> recents = new ArrayList<>();
            List<KlipyClient.GifResult> main = results;
            if (showRecents) {
                List<String[]> recentPairs = keyboardPrefs.getRecentGifs();

                int recentLimit = GIF_GRID_COLUMNS * 3;
                for (int i = 0; i < recentPairs.size() && i < recentLimit; i++) {
                    String[] g = recentPairs.get(i);
                    recents.add(new KlipyClient.GifResult(g[0], g[1]));
                }
                if (!recents.isEmpty()) {
                    main = new ArrayList<>();
                    for (KlipyClient.GifResult g : results) {
                        boolean dup = false;
                        for (KlipyClient.GifResult r : recents) {
                            if (r.fullUrl.equals(g.fullUrl)) { dup = true; break; }
                        }
                        if (!dup) main.add(g);
                    }
                }
            }
            if (recents.isEmpty() && main.isEmpty()) {
                gifStatusText.setText(uiText("ما فيه نتائج", "No results", "Sin resultados"));
                gifStatusText.setVisibility(View.VISIBLE);
                return;
            }
            gifStatusText.setVisibility(View.GONE);
            fillGifSections(recents, main, !showRecents);
        };
        String customKey = keyboardPrefs != null ? keyboardPrefs.getCustomKlipyApiKey() : "";
        if (showRecents) {
            KlipyClient.trending(customKey, cb);
        } else {
            KlipyClient.search(customKey, query, cb);
        }
    }

    private static final int GIF_GRID_COLUMNS = 4;

    private void fillGifSections(List<KlipyClient.GifResult> recents, List<KlipyClient.GifResult> main, boolean isSearch) {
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
            gifGrid.addView(buildGifRow(main, false));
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

    private GridLayout buildGifRow(List<KlipyClient.GifResult> results, boolean isRecent) {
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(GIF_GRID_COLUMNS);
        grid.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int panelW = (gifPanel != null && gifPanel.getWidth() > 0) ? gifPanel.getWidth()
                : (rootContainer != null && rootContainer.getWidth() > 0 ? rootContainer.getWidth() : getResources().getDisplayMetrics().widthPixels);
        // grid padding is dp(4) on each side, so subtract exactly that: equal gutters left and right
        int cellW = Math.max(dp(64), (panelW - dp(8)) / GIF_GRID_COLUMNS);
        for (final KlipyClient.GifResult gif : results) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            // Equal-weight columns that fill the row exactly, so left and right gutters match
            // regardless of rounding or the window width.
            lp.width = 0;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.height = dp(70);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            iv.setLayoutParams(lp);
            iv.setBackgroundColor(sugBarC());
            try {
                Glide.with(this).load(gif.previewUrl)
                        .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(160))
                        .into(iv);
            } catch (Exception e) {
                AppLogger.log("BlackBerryImeService", "buildGifRow()", e);
            }
            iv.setOnClickListener(v -> {
                keyboardPrefs.recordUsedGif(gif.previewUrl, gif.fullUrl);
                sendGif(gif.fullUrl);
            });
            if (isRecent) {
                iv.setOnLongClickListener(v -> {
                    soundController.playKeyClick();
                    keyboardPrefs.removeRecentGif(gif.fullUrl);
                    loadGifResults(true, "");
                    return true;
                });
            }
            grid.addView(iv);
        }
        // Invisible fillers so a short last row keeps the same four equal-width columns.
        int rem = results.size() % GIF_GRID_COLUMNS;
        if (rem != 0 && results.size() > 0) {
            for (int i = rem; i < GIF_GRID_COLUMNS; i++) {
                View filler = new View(this);
                GridLayout.LayoutParams flp = new GridLayout.LayoutParams();
                flp.width = 0;
                flp.height = dp(70);
                flp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
                flp.setMargins(dp(3), dp(3), dp(3), dp(3));
                filler.setLayoutParams(flp);
                filler.setVisibility(View.INVISIBLE);
                grid.addView(filler);
            }
        }
        return grid;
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
    }
}
