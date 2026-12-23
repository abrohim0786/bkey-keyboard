package com.bbgboard.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.PopupWindow;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

public class BlackBerryKeyboardView extends View {

    public enum KeyType {
        CHAR, BACKSPACE, SHIFT, SYMBOLS, EMOJI, LANGUAGE, SPACE, PERIOD, ENTER,
        /** "=\<" / "?123" on the symbols pages: flips between the first and second page. */
        SYMBOLS_PAGE
    }

    public static class KeyDef {
        public final String main;
        public final String sub;
        public final List<String> alts;
        public final KeyType type;
        public final float weight;
        public final RectF rect = new RectF();
        /** True for the comma key that takes the emoji key's place (long-press opens emoji). */
        public boolean emojiHost = false;

        public KeyDef(String main, String sub, List<String> alts, KeyType type, float weight) {
            this.main = main;
            this.sub = sub != null ? sub : "";
            this.alts = alts != null ? alts : Collections.<String>emptyList();
            this.type = type;
            this.weight = weight;
        }

        public KeyDef(String main, String sub, List<String> alts) {
            this(main, sub, alts, KeyType.CHAR, 1f);
        }

        public KeyDef(String main, String sub) {
            this(main, sub, Collections.<String>emptyList(), KeyType.CHAR, 1f);
        }

        public KeyDef(String main) {
            this(main, "", Collections.<String>emptyList(), KeyType.CHAR, 1f);
        }
    }

    public interface KeyboardActionListener {
        void onCharacterTyped(String text);
        /** @return true if something was actually deleted (or undone); false if there was
         *  nothing before the cursor to delete, so the caller should stop repeating instead
         *  of continuing to vibrate/click on an empty field as if still actively deleting. */
        boolean onBackspaceSingle();
        /** Same as onBackspaceSingle, but part of a press-and-hold (its text can be undone). */
        boolean onBackspaceRepeat();
        boolean onSwipeLeftDeleteWord();

        boolean onSwipeSelectAll();

        boolean onSwipeDownCopyPaste();
        default void onSwipeDownHideKeyboard() {}
        void onSwipeUpSuggestion(int zoneIndex);
        /** Long-press on the space bar: the system's keyboard picker. */
        default void onShowKeyboardPicker() {}
        /** A flick up from a key that shows a word above it (words above the letters). */
        default void onKeyWordFlick(int suggestionIndex) {}
        void onEnterKey();
        void onToggleClipboardMenu();

        void onVoiceInputRequested();
        void onToggleEmoji();
        void onLanguageChanged(boolean isArabic);
        void onSuggestionLongPress(int slotIndex, String word);

        void onCursorStep(boolean moveRight);

        void onEmojiSuggestionAccepted(String emoji);

        default void onGlideStrokeFinished(List<BkeyGlideDecoder.TouchPoint> path,
                                           Map<Character, BkeyGlideDecoder.KeyPoint> keyLayout) {}

        default void onContextChipClicked(String chipText) {}

        default void onFontBadgeResetClicked() {}
    }

    private final KeyboardPreferences prefs;
    private final SoundController soundController;
    private KeyboardActionListener listener;

    private boolean isArabic = true;
    // Hindi (Devanagari): left-to-right like Latin, but with its own letter layout, a Shift
    // layer instead of capitals, and no auto-capitalisation.
    private boolean isHindi = false;
    // Urdu: Arabic script (right-to-left text, ؟ ، ۔ punctuation) but its own layout and words.
    private boolean isUrdu = false;
    // Bangla: typed phonetically on the same plain Latin QWERTY as English (the service maps the
    // Latin letters to Bangla), so it only needs its own label, digits and danda.
    private boolean isBangla = false;
    // Russian: its own Cyrillic layout (ЙЦУКЕН, as on Gboard), with capitals like Latin.
    private boolean isRussian = false;
    private boolean isUkrainian = false;
    // German: its own QWERTZ layout with ü ö ä keys (as on Gboard).
    private boolean isGerman = false;
    // Persian: Arabic script (right-to-left, ، ؛ ؟) with its own Gboard layout and words.
    private boolean isFarsi = false;
    // Turkish: QWERTY (or Türkçe-Q) with Turkish capitals: i ↔ İ and ı ↔ I.
    private boolean isTurkish = false;
    private static final Locale TURKISH = new Locale("tr", "TR");
    // The single source of truth for which language is active; isArabic above is just
    // "== LANG_AR", kept as its own field since almost all RTL/UI logic already keys off it.
    private String currentLangCode = KeyboardPreferences.LANG_AR;

    public String getCurrentLangCode() {
        return currentLangCode;
    }
    private boolean isSymbols = false;
    // The second symbols page (~ ` | • √ π ...), opened with "=\<"; back to the first with "?123".
    private boolean symbolsPage2 = false;
    private boolean isShift = false;
    private boolean isCapsLock = false;
    private boolean isResizeDragMode = false;
    // Must match the Math.min() clamp on updatedScale in ACTION_MOVE below -- this is the
    // largest scale the resize-drag bar can ever reach.
    private static final float RESIZE_DRAG_MAX_SCALE = 1.45f;
    private boolean isNumericFieldMode = false;
    private long lastShiftTapTime = 0L;

    private List<String> suggestions = Arrays.asList("السلام", "بسم", "مرحبا");
    private final RectF menuButtonRect = new RectF();
    private final RectF[] suggestionRects = new RectF[]{new RectF(), new RectF(), new RectF()};
    private List<String> contextChips = Collections.emptyList();
    private final List<RectF> contextChipRects = new ArrayList<>();
    private int touchedContextChipIndex = -1;
    private String activeFontBadge = "";
    private final RectF fontBadgeRect = new RectF();
    private boolean fontBadgePressed = false;
    private boolean menuButtonPressed = false;
    private final float[] belkaTopRadii = new float[8];

    private final RectF micButtonRect = new RectF();
    private boolean micButtonPressed = false;
    private boolean voiceEnabled = true;

    private boolean voiceListening = false;
    private float voiceLevelTarget = 0f;
    private float voiceLevelShown = 0f;
    private long voiceStartTime = 0L;
    private long voiceStopTime = 0L;
    private static final long VOICE_FADE_MS = 220L;
    private final Paint voicePulsePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean toolbarIdleMode = false;

    private PopupWindow topOverlayPopup;
    private TopOverlayCanvasView topOverlayView;

    // The resize-drag preview: a genuinely separate floating popup window, matching
    // Gboard's own mechanism (see commitResizePreview()/showResizePreviewPopup() below)
    // rather than an overlay drawn inside this same view's window.
    private PopupWindow resizePreviewPopup;
    private ResizePreviewOverlayView resizePreviewView;
    private String flyingWordText = null;
    private float flyingWordCenterX = 0f;
    private float overlayOffsetX = 0f;
    private long flyingStartTime = 0L;
    private int animatingSlotIndex = -1;
    private static final long FLY_OUTSIDE_DURATION_MS = 820L;

    private KeyDef activePreviewKey = null;


    private boolean isLongPressPopupVisible = false;
    private boolean longPressAwaitingTap = false;

    private boolean longPressOpensEmoji = false;
    // Free space under the bottom row. Until the system reports its gesture zone this is a small
    // fixed value; afterwards it is 35% of how far that zone reaches into the keyboard, kept between 5 and 8dp (0 without a gesture zone).
    private static final float BOTTOM_SAFE_FALLBACK_DP = 3f;
    private static final float BOTTOM_SAFE_MIN_DP = 5f;
    private static final float BOTTOM_SAFE_MAX_DP = 8f;
    private float bottomSafeDp = BOTTOM_SAFE_FALLBACK_DP;
    // How far the system gesture zone reaches up into this view (dp); 0 when unknown.
    private float gestureInsideDp = 0f;
    private boolean longPressFromEmojiHost = false;
    private boolean hasSlidDuringLongPress = false;
    private List<String> longPressOptions = Collections.emptyList();
    private final List<RectF> longPressCellRects = new ArrayList<>();
    private final RectF longPressPopupBoxRect = new RectF();

    private final RectF scratchKeyRect = new RectF();

    private final RectF drawRectA = new RectF();
    private final RectF drawRectB = new RectF();
    private final RectF drawRectC = new RectF();
    private int longPressHighlightedIndex = 0;

    private float longPressCellW = 44f;
    private float longPressDragBaseX = 0f;
    private int longPressBaseIndex = 0;

    private final List<List<KeyDef>> rows = new ArrayList<>();

    private final List<KeyDef> splitDuplicateKeys = new ArrayList<>();

    private float tabletKeyGapX = 0f;
    private float tabletKeyGapY = 0f;
    private static final java.util.Set<String> SPLIT_GAP_DUPLICATE_LETTERS =
            new java.util.HashSet<>(Arrays.asList("ا", "غ", "ة", "g", "v", "G", "V", "گ", "ط"));

    private final float density;
    private final float scaledDensity;
    private float keyboardScale = 1.0f;
    private float keyFontScale = 1.12f;
    private float suggestionBarScale = 0.85f;
    private float sugTextScale = 1f;
    private int themeMode = KeyboardPreferences.THEME_BLACKBERRY_DARK;
    private int keyboardStyle = KeyboardPreferences.STYLE_BLACKBERRY_FRETS;

    private boolean customBgActive = false;
    private int customBgDim = 40;
    private int customBgBlur = 0;
    private int customBgKeyAlpha = 75;
    private long customBgVersion = -1L;
    private android.graphics.Bitmap cachedPhotoBg = null;
    private long cachedPhotoBgVersion = -1L;
    private int cachedPhotoW = -1;
    private int cachedPhotoH = -1;
    private String loadingPhotoBgKey = null;
    private final Paint photoBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final java.util.concurrent.ExecutorService photoBgExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    private final Paint bgShellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sugBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sugCenterHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sugFlashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint keyBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint keyShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint keySpecialBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint keyPressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fretLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint keyDividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mainTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect scratchSubBounds = new Rect();
    private final Paint sugTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sugPrimaryTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flyingWordPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flyingBadgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flyingBadgeBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popupCardBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popupCardBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint popupEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popupHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popupTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Rect previewTextBounds = new android.graphics.Rect();
    private final Paint iconStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint enterArrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int enterActionId = android.view.inputmethod.EditorInfo.IME_ACTION_NONE;
    private final Paint enterFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stylePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean enterCustom = false;
    private final Paint shiftActiveAccentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeBarPressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizePillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeResetBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeResetBarPressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    // The dim "wash" drawn over the whole frozen keyboard while resize-drag mode is on,
    // and the blue frame marking where the keyboard will actually end up once "Done" is
    // pressed -- the same two-layer look as the system resize overlay in the reference
    // video (dimmed/frozen content behind a live preview boundary).
    private final Paint resizeScrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeFrameBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float startX = 0f;
    private float startY = 0f;
    private float lastTouchX = 0f;
    private float lastTouchY = 0f;
    // Long-press on the space bar opens the keyboard picker: only after a long, still hold, so a
    // cursor drag or a language swipe never opens it.
    private static final long SPACE_PICKER_HOLD_MS = 650L;
    private boolean spaceCursorStepped = false;
    private final Runnable spacePickerRunnable = new Runnable() {
        @Override
        public void run() {
            if (touchDownKey == null || touchDownKey.type != KeyType.SPACE || spaceCursorStepped) return;
            if (Math.abs(lastTouchX - startX) > 8f * density || Math.abs(lastTouchY - startY) > 8f * density) return;
            spaceCursorModeActive = false;
            longPressConsumed = true;
            touchDownKey = null;
            visualPressedKey = null;
            activePreviewKey = null;
            vibrateTap(true);
            invalidate();
            if (listener != null) listener.onShowKeyboardPicker();
        }
    };
    private boolean isDragging = false;
    private boolean longPressConsumed = false;

    // Tracks the single finger that is allowed to drive the tap/swipe gesture state
    // (startX/startY/touchDownKey/isDragging...). When a second finger touches down
    // while the first is still on the screen -- which happens when typing fast with
    // two keys in the same row, the touches briefly overlapping -- both touches are
    // resolved as independent taps right away and multiTouchResolved is set so every
    // further move/lift from either finger is ignored until a fresh single-finger
    // press begins. Without this, Android can reassign pointer index 0 from the
    // finger that lifted to the finger still down, and the raw event.getX()/getY()
    // (no pointer index) used everywhere below would then jump from one key's
    // position to the other key's position with no matching ACTION_DOWN in between --
    // which reads exactly like one long swipe across the row, misfiring swipe-delete-
    // word or swipe-select-all and causing the random delete/selection.
    private int activePointerId = -1;
    private boolean multiTouchResolved = false;

    private KeyDef touchDownKey = null;
    private KeyDef visualPressedKey = null;

    private KeyDef bounceKey = null;
    private long bounceStartTime = 0L;
    private static final long KEY_BOUNCE_MS = 240L;
    // Space-swipe language switch: the old name slides out the way the finger went while the
    // new one slides in from the other side.
    private static final long LANG_SLIDE_MS = 40L;
    private String langSlideOld = null;
    private int langSlideDir = 0;
    private long langSlideStart = 0L;

    private int touchDownSuggestionSlot = -1;
    private boolean suggestionLongPressConsumed = false;
    private long suggestionTouchDownTime = 0L;
    // A touch landing on the suggestion bar for less than this is treated as the finger
    // grazing it in transit toward the top key row while typing fast, not a deliberate tap —
    // it's ignored instead of instantly committing the word. This also gates the OTP-code
    // and screenshot chips, which live in the same bar, so it's kept short enough that a
    // real tap on any of them still feels instant.
    private static final long MIN_SUGGESTION_TAP_HOLD_MS = 40L;

    private String emojiKeySuggestion = null;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable suggestionLongPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (touchDownSuggestionSlot >= 0 && !isDragging) {
                suggestionLongPressConsumed = true;
                vibrateTap(true);
                soundController.playKeyClick();
                if (listener != null && touchDownSuggestionSlot < suggestions.size()) {
                    listener.onSuggestionLongPress(touchDownSuggestionSlot, suggestions.get(touchDownSuggestionSlot));
                }
            }
        }
    };

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (touchDownKey != null && !isDragging) {
                if (touchDownKey.type == KeyType.SHIFT) {
                    longPressConsumed = true;
                    activePreviewKey = null;
                    isCapsLock = !isCapsLock;
                    isShift = isCapsLock;
                    vibrateTap(true);
                    soundController.playKeyClick();
                    rebuildKeys();
                    return;
                }
                if (touchDownKey.type == KeyType.EMOJI && emojiKeySuggestion != null) {
                    // A quick tap accepts the suggested emoji, but that leaves no way to
                    // reach the full picker while a suggestion is showing. A long-press
                    // opens the drawer instead, so a different emoji is always reachable.
                    longPressConsumed = true;
                    activePreviewKey = null;
                    // The key already vibrated when pressed: no second vibration for the pop-up.
                    soundController.playKeyClick();
                    // A one-button emoji pop-up; lifting the finger opens the emoji panel.
                    KeyDef popupKey = new KeyDef("😀", "", Collections.singletonList("😀"), KeyType.EMOJI, 1.0f);
                    popupKey.rect.set(touchDownKey.rect);
                    popupKey.emojiHost = true;
                    openLongPressPopupForKey(popupKey);
                    return;
                }
                if ((touchDownKey.type == KeyType.CHAR || touchDownKey.type == KeyType.PERIOD || touchDownKey.type == KeyType.LANGUAGE) && !touchDownKey.alts.isEmpty()) {
                    longPressConsumed = true;
                    activePreviewKey = null;
                    // The key already vibrated when pressed: the long-press pop-up opens without another one.
                    soundController.playKeyClick();
                    openLongPressPopupForKey(touchDownKey);
                }
            }
        }
    };

    private long backspaceRepeatStartUptime = 0L;
    private boolean backspaceHeld = false;
    // Repeat stays at a steady pace for a safe margin after it kicks in, so a normal
    // press-and-hold never feels like it's "running away" -- only a deliberately long
    // hold ramps up, and even then it eases toward a floor instead of jumping there.
    private static final long BACKSPACE_ACCEL_SAFE_PERIOD_MS = 1200L;
    private static final long BACKSPACE_ACCEL_STEP_MS = 40L;
    private static final long BACKSPACE_REPEAT_BASE_MS = 60L;
    private static final long BACKSPACE_REPEAT_FLOOR_MS = 15L;
    // Sound/vibration at full speed would fire every 15 ms and pile on top of each other.
    // They play at most this often; a slightly higher pitch tells the ear it sped up.
    private static final long BACKSPACE_FEEDBACK_MIN_MS = 40L;
    private long lastBackspaceFeedbackUptime = 0L;
    private long backspaceRepeatDelayMs = BACKSPACE_REPEAT_BASE_MS;
    private final Runnable repeatBackspaceRunnable = new Runnable() {
        @Override
        public void run() {
            if (touchDownKey != null && touchDownKey.type == KeyType.BACKSPACE && !isDragging) {
                backspaceHeld = true;
                boolean deleted = listener != null && listener.onBackspaceRepeat();
                if (!deleted) {
                    // Nothing left before the cursor -- stop repeating instead of carrying on
                    // with haptic/sound ticks every frame as if still actively deleting.
                    return;
                }
                long nowUp = SystemClock.uptimeMillis();
                if (nowUp - lastBackspaceFeedbackUptime >= BACKSPACE_FEEDBACK_MIN_MS) {
                    lastBackspaceFeedbackUptime = nowUp;
                    // 0 at the normal pace, 1 at full speed.
                    float speed = (BACKSPACE_REPEAT_BASE_MS - backspaceRepeatDelayMs)
                            / (float) (BACKSPACE_REPEAT_BASE_MS - BACKSPACE_REPEAT_FLOOR_MS);
                    soundController.playBackspaceClick(0.95f + 0.25f * speed);
                }

                long heldMs = SystemClock.uptimeMillis() - backspaceRepeatStartUptime;
                long nextDelay = BACKSPACE_REPEAT_BASE_MS;
                if (heldMs > BACKSPACE_ACCEL_SAFE_PERIOD_MS) {
                    long accelMs = heldMs - BACKSPACE_ACCEL_SAFE_PERIOD_MS;
                    nextDelay = Math.max(BACKSPACE_REPEAT_FLOOR_MS,
                            BACKSPACE_REPEAT_BASE_MS - (accelMs / BACKSPACE_ACCEL_STEP_MS));
                }
                backspaceRepeatDelayMs = nextDelay;
                handler.postDelayed(this, nextDelay);
            }
        }
    };

    private boolean spaceCursorModeActive = false;
    private float spaceCursorStepBaseX = 0f;
    private final Runnable spaceCursorHoldRunnable = new Runnable() {
        @Override
        public void run() {

            if (touchDownKey != null && touchDownKey.type == KeyType.SPACE
                    && Math.abs(lastTouchX - startX) < 14f * density) {
                spaceCursorModeActive = true;
                spaceCursorStepBaseX = startX;
                vibrateTap(true);
            }
        }
    };

    private class TopOverlayCanvasView extends View {
        public TopOverlayCanvasView(Context ctx) {
            super(ctx);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (flyingWordText == null) return;

            long elapsed = SystemClock.uptimeMillis() - flyingStartTime;
            if (elapsed >= FLY_OUTSIDE_DURATION_MS) {
                flyingWordText = null;
                animatingSlotIndex = -1;
                BlackBerryKeyboardView.this.invalidate();
                // Close the see-through window once the word has flown: left open above the
                // keyboard, newer Android blocks taps through it, such as an app's send button.
                post(BlackBerryKeyboardView.this::hideTopOverlay);
                return;
            }

            float progress = (float) elapsed / (float) FLY_OUTSIDE_DURATION_MS;
            float startYInPopup = getHeight() - (getSuggestionBarHeight() * 0.45f);
            drawGhostFlyingWord(canvas, flyingWordText, flyingWordCenterX + overlayOffsetX, startYInPopup, progress);

            postInvalidateOnAnimation();
            BlackBerryKeyboardView.this.postInvalidateOnAnimation();
        }
    }

    // The resize-drag preview, matching Gboard's real mechanism: a genuinely separate
    // floating window (see showResizePreviewPopup()/commitResizePreview() above) that
    // sits ON TOP of the real keyboard -- which never resizes or redraws for any of
    // this -- rather than an overlay drawn inside the keyboard's own view/window. Its
    // background is fully transparent, so the real keyboard underneath shows through
    // naturally below the dimmed/boundary area this draws, with no painted fill of its
    // own standing in for it.
    private class ResizePreviewOverlayView extends View {
        float previewScale = 1.0f;
        // The scale the current drag started from -- always previewScale's value at
        // ACTION_DOWN, never the committed keyboardScale directly.
        float resizeStartScale = 1.0f;
        boolean isResizingDrag = false;
        boolean resizeDoneButtonPressed = false;
        boolean resizeResetButtonPressed = false;
        float dragStartY = 0f;

        // The fixed height this popup was created at (the largest size the preview
        // could ever reach, reserved once up front -- see showResizePreviewPopup()).
        // Used instead of getHeight() for every rect/boundary calculation so none of it
        // depends on this view's own layout pass having already landed.
        int totalPreviewHeightPx = 0;

        final RectF resizeHandleBarRect = new RectF();
        final RectF resizeDoneButtonRect = new RectF();
        final RectF resizeResetButtonRect = new RectF();
        final RectF resizeDragHandlePillRect = new RectF();

        ResizePreviewOverlayView(Context ctx) {
            super(ctx);
        }

        // Positions the floating boundary band (the handle bar represented by
        // resizeHandleBarRect, with Reset/move-handle/Done riding on it) at the height
        // the keyboard would be at `scale`. Cheap, pure arithmetic off
        // totalPreviewHeightPx -- safe to call on every single ACTION_MOVE of a drag.
        void computeOverlayRects(int w, float scale) {
            float barH = 36f * density;
            float boundaryTopY = Math.max(0f, totalPreviewHeightPx - contentHeightForScale(scale));

            resizeHandleBarRect.set(0f, boundaryTopY, w, boundaryTopY + barH);

            float btnH = barH - 8f * density;
            // Reset and Done are deliberately the exact same width -- not sized to fit
            // their own label -- so the two pills always read as a matched pair however
            // long either language's word for "Reset" turns out to be (Arabic
            // "استعادة" is much longer than "تم").
            float btnW = 78f * density;
            float btnTop = boundaryTopY + (barH - btnH) / 2f;

            resizeResetButtonRect.set(8f * density, btnTop, 8f * density + btnW, btnTop + btnH);
            resizeDoneButtonRect.set(w - 8f * density - btnW, btnTop, w - 8f * density, btnTop + btnH);

            float pillSize = 34f * density;
            float pillTop = boundaryTopY + (barH - pillSize) / 2f;
            resizeDragHandlePillRect.set((w - pillSize) / 2f, pillTop, (w + pillSize) / 2f, pillTop + pillSize);
        }

        // One modern pill: rounded fill, hairline ring and a bold label centred in it. Text
        // shrinks if a language's word is long.
        private void drawResizePill(Canvas canvas, RectF r, Paint fill, String label) {
            float rad = r.height() / 2f;
            canvas.drawRoundRect(r, rad, rad, fill);
            resizeRingPaint.setStrokeWidth(1f * density);
            canvas.drawRoundRect(r, rad, rad, resizeRingPaint);

            float maxText = r.width() - 18f * density;
            float size = 11.5f * scaledDensity;
            sugPrimaryTextPaint.setTextSize(size);
            float tw = sugPrimaryTextPaint.measureText(label);
            if (tw > maxText) {
                size = size * maxText / tw;
                sugPrimaryTextPaint.setTextSize(size);
                tw = sugPrimaryTextPaint.measureText(label);
            }
            float ty = r.centerY() - (sugPrimaryTextPaint.descent() + sugPrimaryTextPaint.ascent()) / 2f;
            canvas.drawText(label, r.centerX() - tw / 2f, ty, sugPrimaryTextPaint);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float boundaryTop = resizeHandleBarRect.top;
            float w = getWidth();
            float h = totalPreviewHeightPx;

            // Dim everything ABOVE the preview boundary only -- never below it. Below
            // the line is the real keyboard showing through this popup's transparent
            // background, which must stay at full brightness; above the line is either
            // bare space the keyboard hasn't grown into yet (growing) or the part about
            // to be cut off (shrinking) -- dimming it either way is the "frozen/inactive"
            // look the reference video has.
            canvas.drawRect(0f, 0f, w, boundaryTop, resizeScrimPaint);

            canvas.drawLine(0f, boundaryTop, w, boundaryTop, resizeFrameBorderPaint);
            canvas.drawLine(0f, boundaryTop, 0f, h, resizeFrameBorderPaint);
            canvas.drawLine(w, boundaryTop, w, h, resizeFrameBorderPaint);

            int prevHandleColor = sugPrimaryTextPaint.getColor();
            Paint.Align prevHandleAlign = sugPrimaryTextPaint.getTextAlign();
            float prevHandleSize = sugPrimaryTextPaint.getTextSize();
            Typeface prevHandleFace = sugPrimaryTextPaint.getTypeface();
            sugPrimaryTextPaint.setTextAlign(Paint.Align.LEFT);
            sugPrimaryTextPaint.setColor(Color.WHITE);
            sugPrimaryTextPaint.setTypeface(Typeface.DEFAULT_BOLD);

            String resetLabel = isArabic ? "استعادة"
                    : KeyboardPreferences.LANG_ES.equals(currentLangCode) ? "Restablecer"
                    : KeyboardPreferences.LANG_FR.equals(currentLangCode) ? "Réinitialiser"
                    : KeyboardPreferences.LANG_HI.equals(currentLangCode) ? "रीसेट"
                    : KeyboardPreferences.LANG_UR.equals(currentLangCode) ? "ری سیٹ"
                    : KeyboardPreferences.LANG_FA.equals(currentLangCode) ? "بازنشانی"
                    : KeyboardPreferences.LANG_ID.equals(currentLangCode) ? "Atur ulang"
                    : KeyboardPreferences.LANG_PT.equals(currentLangCode) ? "Repor"
                    : KeyboardPreferences.LANG_PT_BR.equals(currentLangCode) ? "Redefinir"
                    : KeyboardPreferences.LANG_RU.equals(currentLangCode) ? "Сбросить"
                    : KeyboardPreferences.LANG_DE.equals(currentLangCode) ? "Zurücksetzen"
                    : KeyboardPreferences.LANG_TR.equals(currentLangCode) ? "Sıfırla"
                    : KeyboardPreferences.LANG_FIL.equals(currentLangCode) ? "I-reset"
                    : KeyboardPreferences.LANG_IT.equals(currentLangCode) ? "Ripristina"
                    : KeyboardPreferences.LANG_MS.equals(currentLangCode) ? "Tetap semula"
                    : KeyboardPreferences.LANG_PL.equals(currentLangCode) ? "Resetuj"
                    : KeyboardPreferences.LANG_NL.equals(currentLangCode) ? "Resetten"
                    : KeyboardPreferences.LANG_RO.equals(currentLangCode) ? "Resetează"
                    : KeyboardPreferences.LANG_CS.equals(currentLangCode) ? "Obnovit"
                    : KeyboardPreferences.LANG_UK.equals(currentLangCode) ? "Скинути"
                    : KeyboardPreferences.LANG_BN.equals(currentLangCode) ? "রিসেট"
                    : KeyboardPreferences.LANG_EN_IN.equals(currentLangCode) ? "Reset"
                    : "Reset";
            drawResizePill(canvas, resizeResetButtonRect, resizeResetButtonPressed ? resizeResetBarPressedPaint : resizeResetBarPaint,
                    resetLabel);

            String doneLabel = isArabic ? "تم"
                    : KeyboardPreferences.LANG_ES.equals(currentLangCode) ? "Listo"
                    : KeyboardPreferences.LANG_FR.equals(currentLangCode) ? "Terminé"
                    : KeyboardPreferences.LANG_HI.equals(currentLangCode) ? "हो गया"
                    : KeyboardPreferences.LANG_UR.equals(currentLangCode) ? "ہو گیا"
                    : KeyboardPreferences.LANG_FA.equals(currentLangCode) ? "تمام"
                    : KeyboardPreferences.LANG_ID.equals(currentLangCode) ? "Selesai"
                    : KeyboardPreferences.LANG_PT.equals(currentLangCode) ? "Concluído"
                    : KeyboardPreferences.LANG_PT_BR.equals(currentLangCode) ? "Concluído"
                    : KeyboardPreferences.LANG_RU.equals(currentLangCode) ? "Готово"
                    : KeyboardPreferences.LANG_DE.equals(currentLangCode) ? "Fertig"
                    : KeyboardPreferences.LANG_TR.equals(currentLangCode) ? "Bitti"
                    : KeyboardPreferences.LANG_FIL.equals(currentLangCode) ? "Tapos na"
                    : KeyboardPreferences.LANG_IT.equals(currentLangCode) ? "Fine"
                    : KeyboardPreferences.LANG_MS.equals(currentLangCode) ? "Selesai"
                    : KeyboardPreferences.LANG_PL.equals(currentLangCode) ? "Gotowe"
                    : KeyboardPreferences.LANG_NL.equals(currentLangCode) ? "Klaar"
                    : KeyboardPreferences.LANG_RO.equals(currentLangCode) ? "Gata"
                    : KeyboardPreferences.LANG_CS.equals(currentLangCode) ? "Hotovo"
                    : KeyboardPreferences.LANG_UK.equals(currentLangCode) ? "Готово"
                    : KeyboardPreferences.LANG_BN.equals(currentLangCode) ? "হয়ে গেছে"
                    : KeyboardPreferences.LANG_EN_IN.equals(currentLangCode) ? "Done"
                    : "Done";
            drawResizePill(canvas, resizeDoneButtonRect, resizeDoneButtonPressed ? resizeBarPressedPaint : resizeBarPaint,
                    doneLabel);

            // Centre grip: glass pill with an up/down chevron pair (drawn, not a text glyph).
            float gr = resizeDragHandlePillRect.height() / 2f;
            canvas.drawRoundRect(resizeDragHandlePillRect, gr, gr, resizePillPaint);
            resizeRingPaint.setStrokeWidth(1f * density);
            canvas.drawRoundRect(resizeDragHandlePillRect, gr, gr, resizeRingPaint);
            float gx = resizeDragHandlePillRect.centerX(), gy = resizeDragHandlePillRect.centerY();
            float cw = 5f * density, ch = 3f * density, gap = 2.2f * density;
            resizeIconPaint.setStrokeWidth(1.8f * density);
            canvas.drawLine(gx - cw, gy - gap, gx, gy - gap - ch, resizeIconPaint);
            canvas.drawLine(gx, gy - gap - ch, gx + cw, gy - gap, resizeIconPaint);
            canvas.drawLine(gx - cw, gy + gap, gx, gy + gap + ch, resizeIconPaint);
            canvas.drawLine(gx, gy + gap + ch, gx + cw, gy + gap, resizeIconPaint);

            sugPrimaryTextPaint.setTypeface(prevHandleFace);
            sugPrimaryTextPaint.setColor(prevHandleColor);
            sugPrimaryTextPaint.setTextAlign(prevHandleAlign);
            sugPrimaryTextPaint.setTextSize(prevHandleSize);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX();
            float y = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    resizeDoneButtonPressed = false;
                    resizeResetButtonPressed = false;
                    isResizingDrag = false;
                    if (y >= resizeHandleBarRect.top && y <= resizeHandleBarRect.bottom) {
                        if (resizeDoneButtonRect.contains(x, y)) {
                            resizeDoneButtonPressed = true;
                            invalidate();
                            return true;
                        }
                        if (resizeResetButtonRect.contains(x, y)) {
                            resizeResetButtonPressed = true;
                            invalidate();
                            return true;
                        }
                        isResizingDrag = true;
                        dragStartY = y;
                        resizeStartScale = previewScale;
                        return true;
                    }
                    // A touch anywhere else in the popup (above the boundary, on the
                    // dimmed area) is still swallowed here so it can never reach the
                    // real keyboard window underneath -- the whole point of this being
                    // a separate, touchable popup on top of it.
                    return true;

                case MotionEvent.ACTION_MOVE:
                    if (isResizingDrag) {
                        float dyMove = y - dragStartY;
                        float deltaScale = -dyMove / (220f * density);
                        float updatedScale = Math.max(0.70f, Math.min(RESIZE_DRAG_MAX_SCALE, resizeStartScale + deltaScale));
                        if (Math.abs(updatedScale - previewScale) > 0.004f) {
                            // Nothing here ever touches the real keyboard's window or
                            // key bounds -- only this popup's own previewScale and the
                            // lightweight boundary/controls rects computed from it,
                            // which is what keeps even a fast drag completely free of
                            // any flicker. The real resize happens exactly once, only
                            // when Done is pressed (see commitResizePreview()).
                            previewScale = updatedScale;
                            computeOverlayRects(getWidth(), previewScale);
                            invalidate();
                        }
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean wasDonePressed = resizeDoneButtonPressed;
                    boolean wasResetPressed = resizeResetButtonPressed;
                    boolean wasResizing = isResizingDrag;
                    resizeDoneButtonPressed = false;
                    resizeResetButtonPressed = false;
                    isResizingDrag = false;
                    invalidate();

                    if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                        return true;
                    }

                    if (wasDonePressed && resizeDoneButtonRect.contains(x, y)) {
                        BlackBerryKeyboardView.this.commitResizePreview(previewScale);
                        return true;
                    }
                    if (wasResetPressed && resizeResetButtonRect.contains(x, y)) {
                        // Resets the live preview back to the default size -- same as
                        // the reference video's "Reset" pill -- but stays open so the
                        // new size is only actually applied once Done is pressed, like
                        // every other change made while this popup is open.
                        previewScale = KeyboardPreferences.DEFAULT_KEYBOARD_SCALE;
                        computeOverlayRects(getWidth(), previewScale);
                        soundController.playKeyClick();
                        invalidate();
                        return true;
                    }
                    if (wasResizing) {
                        // Committing is reserved for "Done" alone -- lifting the finger
                        // (or a tap on the handle itself) just ends this particular drag
                        // gesture and leaves the preview exactly where it is, so the
                        // user can keep adjusting before pressing Done.
                        return true;
                    }
                    return true;
                }

                default:
                    return true;
            }
        }
    }

    private void drawGhostFlyingWord(Canvas canvas, String word, float cx, float startBaselineY, float progress) {
        float p = Math.max(0f, Math.min(1f, progress));
        float inv = 1f - p;
        float eased = 1f - (inv * inv * inv);
        float y = startBaselineY - eased * 78f * density;

        float alphaFactor;
        if (p < 0.12f) {
            alphaFactor = p / 0.12f;
        } else {
            float t = (p - 0.12f) / 0.88f;
            alphaFactor = 1f - t * t;
        }
        int alpha = Math.max(0, Math.min(255, (int) (alphaFactor * 0.62f * 255f)));
        float scale = 1.0f + 0.10f * eased;

        flyingWordPaint.setTextSize(16.5f * scaledDensity * scale);
        flyingWordPaint.setAlpha(alpha);
        flyingWordPaint.setShadowLayer(3f * density, 0f, 1f * density, Color.argb((int) (alpha * 0.5f), 0, 0, 0));
        canvas.drawText(word, cx, y, flyingWordPaint);
        flyingWordPaint.clearShadowLayer();
        flyingWordPaint.setAlpha(255);
    }

    private static Typeface loadKeyTypeface(Context context, int fontId) {
        String assetPath;
        switch (fontId) {
            case KeyboardPreferences.FONT_TAJAWAL: assetPath = "fonts/tajawal_bold.ttf"; break;
            case KeyboardPreferences.FONT_ALMARAI: assetPath = "fonts/almarai_bold.ttf"; break;
            case KeyboardPreferences.FONT_TAJAWAL_REGULAR: assetPath = "fonts/tajawal_regular.ttf"; break;
            case KeyboardPreferences.FONT_ALMARAI_REGULAR: assetPath = "fonts/almarai_regular.ttf"; break;
            case KeyboardPreferences.FONT_INTER: assetPath = "fonts/inter_semibold.ttf"; break;
            case KeyboardPreferences.FONT_POPPINS: assetPath = "fonts/poppins_medium.ttf"; break;
            case KeyboardPreferences.FONT_OPEN_SANS: assetPath = "fonts/opensans_semibold.ttf"; break;
            case KeyboardPreferences.FONT_LATO: assetPath = "fonts/lato_bold.ttf"; break;
            case KeyboardPreferences.FONT_SYSTEM_DEFAULT_BOLD:
                return Typeface.create(Typeface.DEFAULT, Typeface.BOLD);
            default: return Typeface.create(Typeface.DEFAULT, Typeface.NORMAL);
        }
        try {
            return Typeface.createFromAsset(context.getAssets(), assetPath);
        } catch (Exception e) {
            return Typeface.create(Typeface.DEFAULT, Typeface.NORMAL);
        }
    }

    private Typeface popupTypefaceFor(int fontId) {
        return loadKeyTypeface(getContext(), fontId);
    }

    public BlackBerryKeyboardView(Context context, KeyboardPreferences prefs, SoundController soundController) {
        super(context);
        this.prefs = prefs;
        this.soundController = soundController;
        this.density = getResources().getDisplayMetrics().density;
        this.scaledDensity = getResources().getDisplayMetrics().scaledDensity;

        mainTextPaint.setTextAlign(Paint.Align.CENTER);
        mainTextPaint.setTypeface(loadKeyTypeface(context, prefs.getKeyFont()));
        sugTextPaint.setTypeface(mainTextPaint.getTypeface());

        subTextPaint.setTextAlign(Paint.Align.RIGHT);

        sugTextPaint.setTextAlign(Paint.Align.CENTER);

        sugPrimaryTextPaint.setTextAlign(Paint.Align.CENTER);
        sugPrimaryTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        flyingWordPaint.setTextAlign(Paint.Align.CENTER);
        flyingWordPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        flyingBadgeBorderPaint.setStyle(Paint.Style.STROKE);
        flyingBadgeBorderPaint.setStrokeWidth(1.6f * density);

        popupCardBorderPaint.setStyle(Paint.Style.STROKE);
        popupCardBorderPaint.setStrokeWidth(1.5f * density);
        popupEdgePaint.setStyle(Paint.Style.STROKE);
        popupEdgePaint.setStrokeWidth(1f * density);

        popupHighlightPaint.setStyle(Paint.Style.FILL);
        popupHighlightPaint.setColor(Color.parseColor("#2563EB"));

        popupTextPaint.setTextAlign(Paint.Align.CENTER);
        popupTextPaint.setTypeface(popupTypefaceFor(prefs.getKeyFont()));

        iconStrokePaint.setStyle(Paint.Style.STROKE);
        iconStrokePaint.setStrokeWidth(2.1f * density);
        iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);

        enterArrowPaint.setStyle(Paint.Style.STROKE);
        enterArrowPaint.setStrokeWidth(3.0f * density);
        enterArrowPaint.setStrokeCap(Paint.Cap.ROUND);
        enterArrowPaint.setStrokeJoin(Paint.Join.ROUND);

        shiftActiveAccentPaint.setColor(Color.parseColor("#3B82F6"));
        shiftActiveAccentPaint.setStrokeWidth(2.6f * density);
        shiftActiveAccentPaint.setStrokeCap(Paint.Cap.ROUND);

        resizeRingPaint.setStyle(Paint.Style.STROKE);
        resizeRingPaint.setColor(Color.argb(90, 255, 255, 255));
        resizeIconPaint.setStyle(Paint.Style.STROKE);
        resizeIconPaint.setColor(Color.WHITE);
        resizeIconPaint.setStrokeCap(Paint.Cap.ROUND);
        resizeIconPaint.setStrokeJoin(Paint.Join.ROUND);
        resizeBarPaint.setColor(Color.parseColor("#059669"));
        resizeBarPressedPaint.setColor(Color.parseColor("#047857"));
        resizePillPaint.setColor(Color.parseColor("#B34B5563"));
        resizeResetBarPaint.setColor(Color.parseColor("#4B5563"));
        resizeResetBarPressedPaint.setColor(Color.parseColor("#374151"));
        // The area above the keyboard stays fully clear while resizing.
        resizeScrimPaint.setColor(Color.TRANSPARENT);
        resizeFrameBorderPaint.setStyle(Paint.Style.STROKE);
        resizeFrameBorderPaint.setStrokeWidth(2.4f * density);
        resizeFrameBorderPaint.setColor(Color.parseColor("#3B82F6"));
        fretLinePaint.setStrokeWidth(2.4f * density);
        keyDividerPaint.setStrokeWidth(0.8f * density);

        rgbStrokePaint.setStyle(Paint.Style.STROKE);
        rgbStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        rgbStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        rgbGlowPaint.setStyle(Paint.Style.STROKE);
        rgbGlowPaint.setStrokeJoin(Paint.Join.ROUND);
        rgbGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        rgbStripPaint.setStyle(Paint.Style.FILL);
        rgbAmbientPaint.setStyle(Paint.Style.FILL);
        rgbTapRingPaint.setStyle(Paint.Style.STROKE);
        rgbTapGlowPaint.setStyle(Paint.Style.STROKE);
        rgbTapFillPaint.setStyle(Paint.Style.FILL);
        rgbNeighborPaint.setStyle(Paint.Style.STROKE);
        rgbNeighborPaint.setStrokeJoin(Paint.Join.ROUND);
        rgbNeighborPaint.setStrokeCap(Paint.Cap.ROUND);
        rgbTrailGlowPaint.setStyle(Paint.Style.STROKE);
        rgbTrailGlowPaint.setStrokeJoin(Paint.Join.ROUND);
        rgbTrailGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        rgbTrailCorePaint.setStyle(Paint.Style.STROKE);
        rgbTrailCorePaint.setStrokeJoin(Paint.Join.ROUND);
        rgbTrailCorePaint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < MAX_TAP_WAVES; i++) {
            tapWaves[i] = new TapWave();
        }

        // Pre-allocate Visual FX Studio paints (zero allocations inside onDraw).
        fxParticleFillPaint.setStyle(Paint.Style.FILL);
        fxParticleStrokePaint.setStyle(Paint.Style.STROKE);
        fxParticleStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        fxMusicColPaint.setStyle(Paint.Style.FILL);
        fxMusicBorderPaint.setStyle(Paint.Style.STROKE);
        fxMusicBorderPaint.setStrokeJoin(Paint.Join.ROUND);
        fxTurboEdgePaint.setStyle(Paint.Style.STROKE);
        fxGlassFillPaint.setStyle(Paint.Style.FILL);
        fxGlassRimPaint.setStyle(Paint.Style.STROKE);
        fxGlassRimPaint.setStrokeWidth(1.0f * density);
        fxGlassSheenPaint.setStyle(Paint.Style.FILL);
        fxGlassSheenShader = new LinearGradient(
                0f, 0f, 100f, 100f,
                new int[]{0x55FFFFFF, 0x16FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP);
        fxGlassSheenPaint.setShader(fxGlassSheenShader);
        gyroGlassController = new BkeyGyroGlassController(context, (tx, ty) -> {
            if ((fxGyroParallaxEnabled || fxLiquidGlassKeysEnabled)
                    && imeWindowVisible && isAttachedToWindow()
                    && !isBatteryPaused(SystemClock.uptimeMillis())) {
                invalidate();
            }
        });

        setHapticFeedbackEnabled(true);
        reloadAppearanceFromPrefs();
        rebuildKeys();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        disableParentClipping();
        updateRgbAnimationState();
        updateFxLifecycleState();
    }

    @Override
    protected void onDetachedFromWindow() {
        // Defensive: if the view is torn down without Android first delivering an
        // ACTION_CANCEL (which is what normally cancels these), a self-rescheduling
        // runnable like the backspace-repeat timer could otherwise keep firing after
        // the view is gone.
        stopRgbAnimation();
        stopAllFx();
        handler.removeCallbacksAndMessages(null);
        dismissFlyingPopup();
        dismissResizePreviewPopup();
        if (keyLayer != null) {
            keyLayer.recycle();
            keyLayer = null;
        }
        if (cachedPhotoBg != null) {
            cachedPhotoBg.recycle();
            cachedPhotoBg = null;
        }
        cachedPhotoBgVersion = -1L;
        cachedPhotoW = -1;
        cachedPhotoH = -1;
        loadingPhotoBgKey = null;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            updateRgbAnimationState();
            updateFxLifecycleState();
        } else {
            stopRgbAnimation();
            stopAllFx();
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            updateRgbAnimationState();
            updateFxLifecycleState();
        } else {
            stopRgbAnimation();
            stopAllFx();
        }
    }

    private void disableParentClipping() {
        ViewParent p = getParent();
        while (p instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) p;
            vg.setClipChildren(false);
            vg.setClipToPadding(false);
            p = vg.getParent();
        }
    }

    public void dismissFlyingPopup() {
        isLongPressPopupVisible = false;
        longPressAwaitingTap = false;
        activePreviewKey = null;
        if (topOverlayPopup != null) {
            try {
                if (topOverlayPopup.isShowing()) {
                    topOverlayPopup.dismiss();
                }
            } catch (Exception e) {
                AppLogger.log("BlackBerryKeyboardView", "dismissFlyingPopup()", e);
            }
        }
    }

    public void reloadAppearanceFromPrefs() {
        this.keyboardScale = prefs.getKeyboardScale();
        this.keyFontScale = prefs.getKeyFontScale();
        this.suggestionBarScale = prefs.getSuggestionBarScale();
        this.sugTextScale = 1f + 0.08f * prefs.getSuggestionTextLevel();
        this.themeMode = prefs.getThemeMode();
        this.rgbLedMode = prefs.getRgbLedMode();
        this.rgbLedPalette = prefs.getRgbLedPalette();
        this.rgbSingleColor = prefs.getRgbSingleColor();
        this.rgbLedSpeed = prefs.getRgbLedSpeed();
        this.rgbLedBrightness = prefs.getRgbLedBrightness();
        this.rgbTapWaveEnabled = prefs.isRgbTapWaveEnabled();
        this.rgbSwipeTrailEnabled = prefs.isRgbSwipeTrailEnabled();
        this.rgbAutoBatterySaverEnabled = prefs.isRgbAutoBatterySaverEnabled();
        this.fxTurboRgbEnabled = prefs.isFxTurboRgbEnabled();
        this.fxTurboRgbSensitivity = prefs.getFxTurboRgbSensitivity();
        this.fxGyroParallaxEnabled = prefs.isFxGyroParallaxEnabled();
        this.fxLiquidGlassKeysEnabled = prefs.isFxLiquidGlassKeysEnabled();
        this.fxGyroIntensity = prefs.getFxGyroIntensity();
        this.fxParticleStyle = prefs.getFxParticleStyle();
        this.fxParticleIntensity = prefs.getFxParticleIntensity();
        this.fxMusicSyncEnabled = prefs.isFxMusicSyncEnabled();
        this.fxMusicSyncStyle = prefs.getFxMusicSyncStyle();
        this.fxMusicSyncSensitivity = prefs.getFxMusicSyncSensitivity();
        turboRgbEngine.setEnabled(this.fxTurboRgbEnabled);
        turboRgbEngine.setSensitivity(this.fxTurboRgbSensitivity);
        musicVisualizerEngine.setSensitivity(this.fxMusicSyncSensitivity);
        if (this.fxParticleStyle == KeyboardPreferences.FX_PARTICLE_OFF) {
            particleFxEngine.clear();
        }
        this.lastBatteryCheckMs = 0L;
        this.keyboardStyle = prefs.getKeyboardStyle();
        this.customBgActive = prefs.isCustomBgEnabled() && BkeyPhotoThemeHelper.hasSavedPhoto(getContext());
        this.customBgDim = prefs.getCustomBgDim();
        this.customBgBlur = prefs.getCustomBgBlur();
        this.customBgKeyAlpha = prefs.getCustomBgKeyAlpha();
        this.customBgVersion = prefs.getCustomBgVersion();
        if (!this.customBgActive) {
            if (cachedPhotoBg != null) {
                cachedPhotoBg.recycle();
                cachedPhotoBg = null;
            }
            cachedPhotoBgVersion = -1L;
            cachedPhotoW = -1;
            cachedPhotoH = -1;
            loadingPhotoBgKey = null;
        } else {
            maybeEnsureCustomBgBitmap(getWidth(), getHeight());
        }
        mainTextPaint.setTypeface(loadKeyTypeface(getContext(), prefs.getKeyFont()));
        sugTextPaint.setTypeface(mainTextPaint.getTypeface());
        popupTextPaint.setTypeface(popupTypefaceFor(prefs.getKeyFont()));
        applyLanguageMode();

        applyThemeColors();
        applyEnterColor();
        if (!isNeoRgbLedTheme()) {
            stopRgbAnimation();
            clearTapWaves();
            clearSwipeTrail();
            rgbStrokePaint.setShader(null);
            rgbGlowPaint.setShader(null);
            rgbStripPaint.setShader(null);
            rgbAmbientPaint.setShader(null);
            rgbTrailGlowPaint.setShader(null);
            rgbTrailCorePaint.setShader(null);
            voicePulsePaint.setShader(null);
        } else {
            if (!rgbTapWaveEnabled) clearTapWaves();
            if (!rgbSwipeTrailEnabled) clearSwipeTrail();
            updateRgbAnimationState();
        }
        updateFxLifecycleState();
        requestLayout();
        computeKeyBounds(getWidth());
        rebuildKeys();
    }

    private void applyEnterColor() {
        int c = prefs.getEnterColor();
        // The gradient theme's own Enter is pink and Neo RGB LED's is Neo Cyan when no color is picked.
        if (c == 0 && themeMode == KeyboardPreferences.THEME_GRADIENT) c = GRADIENT_ENTER;
        else if (c == 0 && themeMode == KeyboardPreferences.THEME_NEO_RGB_LED) c = NEO_RGB_ENTER;
        enterCustom = c != 0;
        if (enterCustom) {
            enterFillPaint.setColor(c);
            enterArrowPaint.setColor(KeyStylePreviewView.isLightColor(c) ? Color.parseColor("#0B1B3A") : Color.WHITE);
        }
    }

    // Gradient theme: navy at the top to plum at the bottom, with see-through keys.
    static final int GRADIENT_TOP = 0xFF1E3A70;
    static final int GRADIENT_MID = 0xFF4A4A92;
    static final int GRADIENT_BOTTOM = 0xFF7A3F86;
    static final int GRADIENT_ENTER = 0xFFE58BE8;
    private final Paint gradientGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int gradientShaderHeight = -1;

    // Neo RGB LED gaming theme: deep obsidian AMOLED base with neon RGB lighting & tap wave ripples.
    static final int NEO_RGB_SHELL = 0xFF07080D;
    static final int NEO_RGB_SUG_BAR = 0xFF0C0E17;
    static final int NEO_RGB_KEY_BG = 0xFF131624;
    static final int NEO_RGB_SPECIAL_BG = 0xFF0E111D;
    static final int NEO_RGB_PRESSED_BG = 0xFF1D2238;
    static final int NEO_RGB_ENTER = 0xFF00F0FF;
    static final int[] NEO_PALETTE_RAINBOW = {
            0xFFFF0055, 0xFFFF7A00, 0xFFFFE600, 0xFF00FF87,
            0xFF00F0FF, 0xFF3B82F6, 0xFFA855F7, 0xFFFF0055
    };
    static final int[] NEO_PALETTE_CYBER = {
            0xFF00F0FF, 0xFF3B82F6, 0xFF8B5CF6, 0xFFFF00AA, 0xFF00F0FF
    };
    static final int[] NEO_PALETTE_PLASMA = {
            0xFF00FF94, 0xFF00E5FF, 0xFF7C3AED, 0xFFF43F5E, 0xFF00FF94
    };

    static int[] paletteColorsFor(int palette) {
        return paletteColorsFor(palette, KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR);
    }

    static int[] paletteColorsFor(int palette, int singleColor) {
        if (palette == KeyboardPreferences.RGB_PALETTE_CYBER_NEO) return NEO_PALETTE_CYBER;
        if (palette == KeyboardPreferences.RGB_PALETTE_HYPER_PLASMA) return NEO_PALETTE_PLASMA;
        if (palette == KeyboardPreferences.RGB_PALETTE_SINGLE) {
            int[] out = new int[5];
            fillSingleNeoPalette(singleColor, out);
            return out;
        }
        return NEO_PALETTE_RAINBOW;
    }

    /** Builds a rich 5-stop monochromatic neon gradient (darker -> base -> bright core -> base -> darker). */
    private static void fillSingleNeoPalette(int singleColor, int[] out) {
        int base = singleColor | 0xFF000000;
        int r = (base >> 16) & 0xFF;
        int g = (base >> 8) & 0xFF;
        int b = base & 0xFF;
        int dark = (0xFF << 24)
                | (Math.round(r * 0.42f) << 16)
                | (Math.round(g * 0.42f) << 8)
                | Math.round(b * 0.42f);
        int bright = (0xFF << 24)
                | (Math.min(255, Math.round(r + (255 - r) * 0.52f)) << 16)
                | (Math.min(255, Math.round(g + (255 - g) * 0.52f)) << 8)
                | Math.min(255, Math.round(b + (255 - b) * 0.52f));
        out[0] = dark;
        out[1] = base;
        out[2] = bright;
        out[3] = base;
        out[4] = dark;
    }

    /** Primary accent color for drawer borders, active indicators, and fallback tinting. */
    static int primaryNeoAccentColor(int palette, int singleColor) {
        if (palette == KeyboardPreferences.RGB_PALETTE_SINGLE) return singleColor | 0xFF000000;
        if (palette == KeyboardPreferences.RGB_PALETTE_HYPER_PLASMA) return 0xFF00FF94;
        return NEO_RGB_ENTER;
    }

    private final int[] rgbSinglePaletteCache = new int[5];
    private int rgbSinglePaletteCacheColor = 0;

    private int[] activeNeoPaletteColors() {
        if (rgbLedPalette == KeyboardPreferences.RGB_PALETTE_CYBER_NEO) return NEO_PALETTE_CYBER;
        if (rgbLedPalette == KeyboardPreferences.RGB_PALETTE_HYPER_PLASMA) return NEO_PALETTE_PLASMA;
        if (rgbLedPalette == KeyboardPreferences.RGB_PALETTE_SINGLE) {
            int col = rgbSingleColor | 0xFF000000;
            if (rgbSinglePaletteCacheColor != col) {
                rgbSinglePaletteCacheColor = col;
                fillSingleNeoPalette(col, rgbSinglePaletteCache);
            }
            return rgbSinglePaletteCache;
        }
        return NEO_PALETTE_RAINBOW;
    }

    private static final int MAX_TAP_WAVES = 8;
    private static final class TapWave {
        float cx;
        float cy;
        long startTimeMs;
        int color;
        boolean active;
    }
    private final TapWave[] tapWaves = new TapWave[MAX_TAP_WAVES];
    private int tapWaveCursor = 0;

    // Pre-allocated ring buffer for tapering neon swipe/glide light trail (zero per-frame allocations).
    private static final int MAX_TRAIL_PTS = 32;
    private static final float TRAIL_BASE_MS = 280f;
    private final float[] trailX = new float[MAX_TRAIL_PTS];
    private final float[] trailY = new float[MAX_TRAIL_PTS];
    private final long[] trailTime = new long[MAX_TRAIL_PTS];
    private int trailHead = 0;
    private int trailCount = 0;

    // Glide / Swipe-to-Type stroke tracker (activates only on 2+ distinct CHAR keys without breaking vertical/delete swipes).
    private static final int MAX_GLIDE_PTS = 128;
    private final List<BkeyGlideDecoder.TouchPoint> glidePoints = new ArrayList<>(64);
    private final java.util.Set<String> glideDistinctKeys = new java.util.HashSet<>();
    private boolean glideEligible = false;
    private boolean glideTrailActive = false;
    private float glideMinX = 0f;
    private float glideMaxX = 0f;
    private float glideMinY = 0f;
    private float glideMaxY = 0f;
    private float glideLastAnchorX = 0f;
    private int glideLastDirX = 0;
    private boolean glideHasXReversal = false;
    private final Paint accentTrailGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentTrailCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // Cached battery/power-saver check (refreshed at most every 10s; zero extra permissions).
    private static final long BATTERY_CHECK_INTERVAL_MS = 10_000L;
    private final android.content.IntentFilter batteryIntentFilter =
            new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED);
    private boolean cachedBatteryConstrained = false;
    private long lastBatteryCheckMs = 0L;

    private static final long RGB_FRAME_INTERVAL_MS = 33L;
    private static final float RGB_WAVE_CYCLE_MS = 4600f;
    private static final float RGB_BREATH_CYCLE_MS = 5800f;
    private static final float TAP_WAVE_BASE_MS = 420f;
    private int rgbLedMode = KeyboardPreferences.RGB_MODE_WAVE;
    private int rgbLedPalette = KeyboardPreferences.RGB_PALETTE_RAINBOW;
    private int rgbSingleColor = KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR;
    private int rgbLedSpeed = 100;
    private int rgbLedBrightness = 100;
    private boolean rgbTapWaveEnabled = true;
    private boolean rgbSwipeTrailEnabled = true;
    private boolean rgbAutoBatterySaverEnabled = true;
    private boolean imeWindowVisible = true;
    private boolean rgbAnimScheduled = false;
    private long rgbLastAnimTimeMs = 0L;
    private float rgbPhase = 0f;
    private float rgbBreathPhase = 0f;
    private LinearGradient rgbSpectrumShader;
    private int rgbShaderWidth = -1;
    private int rgbShaderPalette = -1;
    private int rgbShaderSingleColor = 0;
    private boolean rgbShaderDiagonal = false;
    private final android.graphics.Matrix rgbMatrix = new android.graphics.Matrix();
    private final Paint rgbStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rgbGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rgbStripPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rgbAmbientPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rgbTapRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rgbTapGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rgbTapFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rgbNeighborPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rgbTrailGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rgbTrailCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rgbKeyRect = new RectF();
    private final Runnable rgbTickRunnable = new Runnable() {
        @Override
        public void run() {
            rgbAnimScheduled = false;
            if (!shouldAnimateContinuousRgb()) return;
            invalidate();
        }
    };

    // Visual FX Studio engines and pre-allocated paints/caches (zero per-frame allocations).
    private final BkeyTurboRgbEngine turboRgbEngine = new BkeyTurboRgbEngine();
    private BkeyGyroGlassController gyroGlassController;
    private final BkeyParticleFxEngine particleFxEngine = new BkeyParticleFxEngine();
    private final BkeyMusicVisualizerEngine musicVisualizerEngine = new BkeyMusicVisualizerEngine();

    private boolean fxTurboRgbEnabled = true;
    private int fxTurboRgbSensitivity = KeyboardPreferences.TURBO_RGB_BALANCED;
    private boolean fxGyroParallaxEnabled = false;
    private boolean fxLiquidGlassKeysEnabled = false;
    private int fxGyroIntensity = 65;
    private int fxParticleStyle = KeyboardPreferences.FX_PARTICLE_OFF;
    private int fxParticleIntensity = 70;
    private boolean fxMusicSyncEnabled = false;
    private int fxMusicSyncStyle = KeyboardPreferences.FX_MUSIC_STYLE_SPECTRUM;
    private int fxMusicSyncSensitivity = 75;
    private long fxLastParticleTimeMs = 0L;
    private boolean fxMusicAnimating = false;
    private float fxParallaxShadowDx = 0f;
    private float fxParallaxShadowDy = 0f;

    private final Paint fxParticleFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxParticleStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxMusicColPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxMusicBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxTurboEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxGlassFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxGlassRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxGlassSheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Matrix fxSheenMatrix = new android.graphics.Matrix();
    private LinearGradient fxGlassSheenShader;
    private final RectF fxScratchRect = new RectF();

    private int scaleRgbAlpha(int alpha) {
        return Math.max(0, Math.min(255, Math.round(alpha * (rgbLedBrightness / 100f))));
    }

    private boolean isBatteryConstrained(long now) {
        if (lastBatteryCheckMs != 0L && (now - lastBatteryCheckMs) < BATTERY_CHECK_INTERVAL_MS) {
            return cachedBatteryConstrained;
        }
        lastBatteryCheckMs = now;
        boolean constrained = false;
        try {
            Context ctx = getContext();
            android.os.PowerManager pm = (android.os.PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isPowerSaveMode()) {
                constrained = true;
            }
            if (!constrained) {
                android.content.Intent bi = ctx.registerReceiver(null, batteryIntentFilter);
                if (bi != null) {
                    int status = bi.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
                    boolean charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                            || status == android.os.BatteryManager.BATTERY_STATUS_FULL;
                    if (!charging) {
                        int level = bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
                        int scale = bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1);
                        if (level >= 0 && scale > 0 && ((level * 100) / scale) < 15) {
                            constrained = true;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        cachedBatteryConstrained = constrained;
        return constrained;
    }

    private boolean isBatteryPaused(long now) {
        return rgbAutoBatterySaverEnabled && isBatteryConstrained(now);
    }

    public boolean isGradientTheme() {
        return themeMode == KeyboardPreferences.THEME_GRADIENT;
    }

    public boolean isNeoRgbLedTheme() {
        return themeMode == KeyboardPreferences.THEME_NEO_RGB_LED;
    }

    /** Called from BlackBerryImeService onWindowShown/onWindowHidden so RGB animation never runs while hidden. */
    public void setImeWindowVisible(boolean visible) {
        if (this.imeWindowVisible == visible) return;
        this.imeWindowVisible = visible;
        if (visible) {
            lastBatteryCheckMs = 0L;
            if (isNeoRgbLedTheme()) {
                rgbLastAnimTimeMs = SystemClock.uptimeMillis();
                updateRgbAnimationState();
            }
            updateFxLifecycleState();
            invalidate();
        } else {
            stopRgbAnimation();
            stopAllFx();
            clearTapWaves();
            clearSwipeTrail();
        }
    }

    /** Stops all sensors, audio visualizers, and particle/turbo FX immediately (0% background drain). */
    public void stopAllFx() {
        if (gyroGlassController != null) {
            gyroGlassController.stop();
        }
        musicVisualizerEngine.stop();
        particleFxEngine.clear();
        turboRgbEngine.reset();
        fxLastParticleTimeMs = 0L;
        fxMusicAnimating = false;
        fxParallaxShadowDx = 0f;
        fxParallaxShadowDy = 0f;
    }

    /** Pauses/resumes Audio Visualizer cleanly around Voice Typing so mic capture never conflicts. */
    public void setVoiceTypingActive(boolean active) {
        musicVisualizerEngine.setVoiceTypingPaused(active, getContext());
        if (!active) {
            updateFxLifecycleState();
        }
    }

    public boolean isLiveMusicFftActive() {
        return musicVisualizerEngine.isLiveFftActive();
    }

    private void updateFxLifecycleState() {
        boolean visible = imeWindowVisible
                && isAttachedToWindow()
                && getWindowVisibility() == VISIBLE
                && getVisibility() == VISIBLE;
        boolean batteryPaused = isBatteryPaused(SystemClock.uptimeMillis());

        if (gyroGlassController != null) {
            if (visible && (fxGyroParallaxEnabled || fxLiquidGlassKeysEnabled) && !batteryPaused) {
                gyroGlassController.start();
            } else {
                gyroGlassController.stop();
                fxParallaxShadowDx = 0f;
                fxParallaxShadowDy = 0f;
            }
        }

        if (visible && fxMusicSyncEnabled && !batteryPaused && !voiceListening) {
            musicVisualizerEngine.setSensitivity(fxMusicSyncSensitivity);
            musicVisualizerEngine.start(getContext(), true);
        } else {
            musicVisualizerEngine.stop();
            fxMusicAnimating = false;
        }
    }

    private void triggerTapFx(KeyDef key) {
        if (key == null) return;
        long now = SystemClock.uptimeMillis();
        if (isBatteryPaused(now)) return;
        if (fxTurboRgbEnabled) {
            turboRgbEngine.recordKeyPress(now);
            postInvalidateOnAnimation();
        }
        if (fxParticleStyle != KeyboardPreferences.FX_PARTICLE_OFF && areSystemAnimatorsEnabled()) {
            int accent = isNeoRgbLedTheme()
                    ? BkeyTurboRgbEngine.blendWarmColor(
                            sampleNeoColorAt(key.rect.centerX(), key.rect.centerY()),
                            turboRgbEngine.getWarmthShift())
                    : (enterCustom ? enterFillPaint.getColor() : 0xFF00F0FF);
            particleFxEngine.spawn(
                    key.rect.centerX(),
                    key.rect.centerY(),
                    fxParticleStyle,
                    fxParticleIntensity,
                    accent,
                    density);
            if (fxLastParticleTimeMs == 0L) fxLastParticleTimeMs = now;
            postInvalidateOnAnimation();
        }
    }

    private int activeFxAccentColor() {
        int base = isNeoRgbLedTheme()
                ? primaryNeoAccentColor(rgbLedPalette, rgbSingleColor)
                : (enterCustom ? enterFillPaint.getColor() : 0xFF00F0FF);
        return fxTurboRgbEnabled
                ? BkeyTurboRgbEngine.blendWarmColor(base, turboRgbEngine.getWarmthShift())
                : base;
    }

    private void drawMusicSyncOverlay(Canvas canvas, float sugBottom, long now) {
        if (!fxMusicSyncEnabled || isBatteryPaused(now)) return;
        boolean active = musicVisualizerEngine.updateFrame(getContext(), now);
        fxMusicAnimating = active;
        if (!active) return;

        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= sugBottom) return;
        float kbH = h - sugBottom;
        int accent = activeFxAccentColor();
        int style = fxMusicSyncStyle;

        if (style == BkeyMusicVisualizerEngine.STYLE_SPECTRUM_COLUMNS) {
            float colW = w / BkeyMusicVisualizerEngine.BAND_COUNT;
            float gap = 3f * density;
            for (int i = 0; i < BkeyMusicVisualizerEngine.BAND_COUNT; i++) {
                float mag = musicVisualizerEngine.smoothBands[i];
                if (mag <= 0.02f) continue;
                float barH = kbH * (0.12f + 0.72f * mag);
                float left = i * colW + gap * 0.5f;
                float right = (i + 1) * colW - gap * 0.5f;
                float top = h - barH;
                int col = BkeyTurboRgbEngine.blendWarmColor(accent, i / (float) (BkeyMusicVisualizerEngine.BAND_COUNT - 1));
                fxMusicColPaint.setColor(col);
                fxMusicColPaint.setAlpha(scaleRgbAlpha(Math.round(32f + 92f * mag)));
                fxScratchRect.set(left, top, right, h);
                canvas.drawRoundRect(fxScratchRect, 5f * density, 5f * density, fxMusicColPaint);
            }
        } else if (style == BkeyMusicVisualizerEngine.STYLE_BASS_PULSE_BORDER) {
            float bass = musicVisualizerEngine.smoothBass;
            if (bass > 0.02f) {
                fxMusicBorderPaint.setColor(accent);
                fxMusicBorderPaint.setStrokeWidth((2.5f + 7f * bass) * density);
                fxMusicBorderPaint.setAlpha(scaleRgbAlpha(Math.round(45f + 165f * bass)));
                float inset = 2f * density;
                fxScratchRect.set(inset, sugBottom + inset, w - inset, h - inset);
                canvas.drawRoundRect(fxScratchRect, 8f * density, 8f * density, fxMusicBorderPaint);
            }
        } else if (style == BkeyMusicVisualizerEngine.STYLE_FULL_KEY_WAVE) {
            int rowCount = rows.size();
            for (int r = 0; r < rowCount; r++) {
                float bandVal = (r == 0)
                        ? musicVisualizerEngine.smoothTreble
                        : (r == rowCount - 1 ? musicVisualizerEngine.smoothBass : musicVisualizerEngine.smoothMid);
                if (bandVal <= 0.03f) continue;
                float warmth = (r == 0) ? 0.1f : (r == rowCount - 1 ? 0.9f : 0.45f);
                fxMusicColPaint.setColor(BkeyTurboRgbEngine.blendWarmColor(accent, warmth));
                fxMusicColPaint.setAlpha(scaleRgbAlpha(Math.round(28f + 78f * bandVal)));
                List<KeyDef> row = rows.get(r);
                for (int kIdx = 0; kIdx < row.size(); kIdx++) {
                    KeyDef k = row.get(kIdx);
                    float radius = computeRgbKeyShape(k, false, fxScratchRect);
                    canvas.drawRoundRect(fxScratchRect, radius, radius, fxMusicColPaint);
                }
            }
        }
        postInvalidateOnAnimation();
    }

    private void drawTurboNonNeoEdgeGlow(Canvas canvas, float sugBottom) {
        if (!fxTurboRgbEnabled || isNeoRgbLedTheme()) return;
        float energy = turboRgbEngine.getEnergy();
        if (energy <= 0.02f) return;
        int accent = activeFxAccentColor();
        float w = getWidth();
        float h = getHeight();
        fxTurboEdgePaint.setColor(accent);
        fxTurboEdgePaint.setStrokeWidth((1.5f + 3.5f * energy) * density);
        fxTurboEdgePaint.setAlpha(Math.round((isLightTheme() ? 48f : 120f) * energy));
        float inset = 1.5f * density;
        fxScratchRect.set(inset, sugBottom + inset, w - inset, h - inset);
        canvas.drawRoundRect(fxScratchRect, 6f * density, 6f * density, fxTurboEdgePaint);
    }

    private boolean areSystemAnimatorsEnabled() {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            return android.animation.ValueAnimator.areAnimatorsEnabled();
        }
        try {
            return android.provider.Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f;
        } catch (Exception e) {
            return true;
        }
    }

    private boolean isContinuousRgbMode() {
        return rgbLedMode == KeyboardPreferences.RGB_MODE_WAVE
                || rgbLedMode == KeyboardPreferences.RGB_MODE_BREATHING
                || rgbLedMode == KeyboardPreferences.RGB_MODE_DIAGONAL;
    }

    private boolean isRgbRenderable() {
        return isNeoRgbLedTheme()
                && imeWindowVisible
                && isAttachedToWindow()
                && getWindowVisibility() == VISIBLE
                && getVisibility() == VISIBLE
                && areSystemAnimatorsEnabled();
    }

    private boolean shouldAnimateContinuousRgb() {
        return isRgbRenderable() && isContinuousRgbMode() && !isBatteryPaused(SystemClock.uptimeMillis());
    }

    private boolean hasActiveTapWaves() {
        for (int i = 0; i < MAX_TAP_WAVES; i++) {
            TapWave w = tapWaves[i];
            if (w != null && w.active) return true;
        }
        return false;
    }

    private void clearTapWaves() {
        for (int i = 0; i < MAX_TAP_WAVES; i++) {
            if (tapWaves[i] != null) tapWaves[i].active = false;
        }
    }

    private void clearSwipeTrail() {
        trailCount = 0;
        trailHead = 0;
        glideTrailActive = false;
    }

    private boolean hasActiveSwipeTrail(long now) {
        if (trailCount <= 0) return false;
        float speedFactor = rgbLedSpeed / 100f;
        float durationMs = TRAIL_BASE_MS / speedFactor;
        int newestIdx = (trailHead - 1 + MAX_TRAIL_PTS) % MAX_TRAIL_PTS;
        long age = now - trailTime[newestIdx];
        if (age < 0L || age >= durationMs) {
            trailCount = 0;
            glideTrailActive = false;
            return false;
        }
        return true;
    }

    private void appendSwipeTrailPoint(float x, float y, long now) {
        boolean neoTrail = isNeoRgbLedTheme() && rgbSwipeTrailEnabled && areSystemAnimatorsEnabled();
        boolean glideTrail = glideEligible && prefs.isGlideTypingEnabled();
        if (!neoTrail && !glideTrail) return;
        if (trailCount > 0) {
            int lastIdx = (trailHead - 1 + MAX_TRAIL_PTS) % MAX_TRAIL_PTS;
            float dx = x - trailX[lastIdx];
            float dy = y - trailY[lastIdx];
            float minStep = 4f * density;
            if (dx * dx + dy * dy < minStep * minStep && (now - trailTime[lastIdx]) < 90L) {
                return;
            }
        }
        trailX[trailHead] = x;
        trailY[trailHead] = y;
        trailTime[trailHead] = now;
        trailHead = (trailHead + 1) % MAX_TRAIL_PTS;
        if (trailCount < MAX_TRAIL_PTS) trailCount++;
        postInvalidateOnAnimation();
    }

    private void spawnTapWave(KeyDef key) {
        if (key == null) return;
        spawnTapWaveAt(key.rect.centerX(), key.rect.centerY());
    }

    private void spawnTapWaveAt(float cx, float cy) {
        if (!isNeoRgbLedTheme() || !rgbTapWaveEnabled || !areSystemAnimatorsEnabled()) return;
        TapWave w = tapWaves[tapWaveCursor];
        if (w == null) return;
        tapWaveCursor = (tapWaveCursor + 1) % MAX_TAP_WAVES;
        w.cx = cx;
        w.cy = cy;
        w.startTimeMs = SystemClock.uptimeMillis();
        w.color = sampleNeoColorAt(cx, cy);
        w.active = true;
        postInvalidateOnAnimation();
    }

    private int sampleNeoColorAt(float x, float y) {
        int[] pal = activeNeoPaletteColors();
        if (rgbLedMode == KeyboardPreferences.RGB_MODE_BREATHING) {
            return samplePaletteColor(pal, rgbPhase);
        }
        float viewW = Math.max(1f, getWidth());
        float pos;
        if (rgbLedMode == KeyboardPreferences.RGB_MODE_DIAGONAL) {
            pos = ((x + y) / (viewW * 1.4142f)) - rgbPhase;
        } else {
            pos = (x / viewW) - rgbPhase;
        }
        return samplePaletteColor(pal, pos);
    }

    private static int samplePaletteColor(int[] pal, float t) {
        float wrapped = t - (float) Math.floor(t);
        int segs = pal.length - 1;
        if (segs <= 0) return NEO_RGB_ENTER;
        float scaled = wrapped * segs;
        int idx = Math.min(segs - 1, Math.max(0, (int) scaled));
        float f = scaled - idx;
        int c0 = pal[idx];
        int c1 = pal[idx + 1];
        int r = Math.round(((c0 >> 16) & 0xFF) + (((c1 >> 16) & 0xFF) - ((c0 >> 16) & 0xFF)) * f);
        int g = Math.round(((c0 >> 8) & 0xFF) + (((c1 >> 8) & 0xFF) - ((c0 >> 8) & 0xFF)) * f);
        int b = Math.round((c0 & 0xFF) + ((c1 & 0xFF) - (c0 & 0xFF)) * f);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private void scheduleNextRgbFrame() {
        if (!isRgbRenderable()) {
            stopRgbAnimation();
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (hasActiveTapWaves() || hasActiveSwipeTrail(now)) {
            // Smooth 60fps animation strictly while reactive TapWave ripples or swipe trails are active.
            postInvalidateOnAnimation();
            return;
        }
        if (rgbAnimScheduled || !isContinuousRgbMode() || isBatteryPaused(now)) return;
        rgbAnimScheduled = true;
        postDelayed(rgbTickRunnable, RGB_FRAME_INTERVAL_MS);
    }

    private void stopRgbAnimation() {
        if (rgbTickRunnable != null) removeCallbacks(rgbTickRunnable);
        rgbAnimScheduled = false;
        clearSwipeTrail();
    }

    private void updateRgbAnimationState() {
        if (shouldAnimateContinuousRgb()) {
            rgbLastAnimTimeMs = SystemClock.uptimeMillis();
            scheduleNextRgbFrame();
        } else {
            stopRgbAnimation();
            if (!isRgbRenderable()) clearTapWaves();
        }
    }

    private void prepareRgbPaints(long now) {
        int w = Math.max(1, getWidth());
        boolean batteryPaused = isBatteryPaused(now);
        boolean diagonal = (!batteryPaused && rgbLedMode == KeyboardPreferences.RGB_MODE_DIAGONAL);
        int[] pal = activeNeoPaletteColors();
        if (rgbSpectrumShader == null || rgbShaderWidth != w || rgbShaderPalette != rgbLedPalette
                || rgbShaderSingleColor != rgbSingleColor || rgbShaderDiagonal != diagonal) {
            rgbShaderWidth = w;
            rgbShaderPalette = rgbLedPalette;
            rgbShaderSingleColor = rgbSingleColor;
            rgbShaderDiagonal = diagonal;
            if (diagonal) {
                float span = w * 0.7071f;
                rgbSpectrumShader = new LinearGradient(0f, 0f, span, span, pal, null, Shader.TileMode.REPEAT);
            } else {
                rgbSpectrumShader = new LinearGradient(0f, 0f, w, 0f, pal, null, Shader.TileMode.REPEAT);
            }
        }

        boolean animEnabled = areSystemAnimatorsEnabled() && !batteryPaused;
        float turboEnergy = (fxTurboRgbEnabled && animEnabled) ? turboRgbEngine.step(now) : 0f;
        float speedFactor = (rgbLedSpeed / 100f) * (fxTurboRgbEnabled && animEnabled ? turboRgbEngine.getSpeedMultiplier() : 1f);
        if (animEnabled && isContinuousRgbMode()) {
            if (rgbLastAnimTimeMs == 0L || now < rgbLastAnimTimeMs) {
                rgbLastAnimTimeMs = now;
            }
            long dt = Math.min(120L, now - rgbLastAnimTimeMs);
            rgbLastAnimTimeMs = now;
            float cycleMs = (rgbLedMode == KeyboardPreferences.RGB_MODE_BREATHING) ? RGB_BREATH_CYCLE_MS : RGB_WAVE_CYCLE_MS;
            rgbPhase = (rgbPhase + (dt * speedFactor) / cycleMs) % 1f;
            rgbBreathPhase = (rgbBreathPhase + (dt * speedFactor) / 1800f) % 1f;
        } else {
            rgbLastAnimTimeMs = now;
        }

        int glowBoostAlpha = Math.round(48f * turboEnergy);
        int strokeBoostAlpha = Math.round(30f * turboEnergy);

        if (rgbLedMode == KeyboardPreferences.RGB_MODE_BREATHING && animEnabled) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(rgbBreathPhase * Math.PI * 2.0);
            int breathColor = samplePaletteColor(pal, rgbPhase);
            if (turboEnergy > 0.15f) {
                breathColor = BkeyTurboRgbEngine.blendWarmColor(breathColor, turboRgbEngine.getWarmthShift() * 0.65f);
            }
            rgbStrokePaint.setShader(null);
            rgbStrokePaint.setColor(breathColor);
            rgbStrokePaint.setAlpha(scaleRgbAlpha(Math.min(255, Math.round(155 + 100 * pulse) + strokeBoostAlpha)));
            rgbGlowPaint.setShader(null);
            rgbGlowPaint.setColor(breathColor);
            rgbGlowPaint.setAlpha(scaleRgbAlpha(Math.min(255, Math.round(32 + 40 * pulse) + glowBoostAlpha)));
            rgbStripPaint.setShader(null);
            rgbStripPaint.setColor(breathColor);
            rgbStripPaint.setAlpha(scaleRgbAlpha(Math.min(255, Math.round(175 + 80 * pulse) + strokeBoostAlpha)));
            rgbAmbientPaint.setShader(null);
            rgbAmbientPaint.setColor(breathColor);
            rgbAmbientPaint.setAlpha(scaleRgbAlpha(Math.min(255, Math.round(10 + 12 * pulse + 14 * turboEnergy))));
            rgbTrailGlowPaint.setShader(null);
            rgbTrailGlowPaint.setColor(breathColor);
            rgbTrailCorePaint.setShader(null);
            rgbTrailCorePaint.setColor(breathColor);
        } else if (rgbLedMode == KeyboardPreferences.RGB_MODE_TAP_REACTIVE) {
            rgbMatrix.setTranslate(0f, 0f);
            rgbSpectrumShader.setLocalMatrix(rgbMatrix);
            rgbStrokePaint.setShader(rgbSpectrumShader);
            rgbStrokePaint.setAlpha(scaleRgbAlpha(Math.min(255, 88 + strokeBoostAlpha)));
            rgbGlowPaint.setShader(rgbSpectrumShader);
            rgbGlowPaint.setAlpha(scaleRgbAlpha(Math.min(255, 18 + glowBoostAlpha)));
            rgbStripPaint.setShader(rgbSpectrumShader);
            rgbStripPaint.setAlpha(scaleRgbAlpha(Math.min(255, 145 + strokeBoostAlpha)));
            rgbAmbientPaint.setShader(rgbSpectrumShader);
            rgbAmbientPaint.setAlpha(scaleRgbAlpha(Math.min(255, Math.round(8 + 14 * turboEnergy))));
            rgbTrailGlowPaint.setShader(rgbSpectrumShader);
            rgbTrailCorePaint.setShader(rgbSpectrumShader);
        } else {
            float phasePx = 0f;
            if (animEnabled && (rgbLedMode == KeyboardPreferences.RGB_MODE_WAVE || diagonal)) {
                phasePx = rgbPhase * w;
            }
            if (diagonal) {
                float dOff = phasePx * 0.7071f;
                rgbMatrix.setTranslate(dOff, dOff);
            } else {
                rgbMatrix.setTranslate(phasePx, 0f);
            }
            rgbSpectrumShader.setLocalMatrix(rgbMatrix);
            rgbStrokePaint.setShader(rgbSpectrumShader);
            rgbStrokePaint.setAlpha(scaleRgbAlpha(Math.min(255, 225 + strokeBoostAlpha)));
            rgbGlowPaint.setShader(rgbSpectrumShader);
            rgbGlowPaint.setAlpha(scaleRgbAlpha(Math.min(255, 56 + glowBoostAlpha)));
            rgbStripPaint.setShader(rgbSpectrumShader);
            rgbStripPaint.setAlpha(scaleRgbAlpha(Math.min(255, 245 + strokeBoostAlpha)));
            rgbAmbientPaint.setShader(rgbSpectrumShader);
            rgbAmbientPaint.setAlpha(scaleRgbAlpha(Math.min(255, Math.round(18 + 16 * turboEnergy))));
            rgbTrailGlowPaint.setShader(rgbSpectrumShader);
            rgbTrailCorePaint.setShader(rgbSpectrumShader);
        }
    }

    /** The gradient theme's background for panels (clipboard, emoji) that cover the keyboard. */
    public static android.graphics.drawable.GradientDrawable newGradientShellDrawable() {
        return new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{GRADIENT_TOP, GRADIENT_MID, GRADIENT_BOTTOM});
    }

    /** Sleek static horizontal rainbow accent bar for Neo RGB LED theme drawers/dividers. */
    public static android.graphics.drawable.GradientDrawable newNeoRgbAccentStripDrawable(int palette) {
        return newNeoRgbAccentStripDrawable(palette, KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR);
    }

    public static android.graphics.drawable.GradientDrawable newNeoRgbAccentStripDrawable(int palette, int singleColor) {
        return new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                paletteColorsFor(palette, singleColor));
    }

    /** Color for the navigation bar under the keyboard: the bottom of the gradient. */
    public int getNavBarColor() {
        if (customBgActive) {
            return isNeoRgbLedTheme() ? NEO_RGB_SHELL : Color.rgb(12, 14, 20);
        }
        if (isGradientTheme()) return GRADIENT_BOTTOM;
        if (isNeoRgbLedTheme()) return NEO_RGB_SHELL;
        return bgShellPaint.getColor();
    }

    private void maybeEnsureCustomBgBitmap(final int w, final int h) {
        if (!customBgActive || w <= 0 || h <= 0) return;
        if (cachedPhotoBg != null && !cachedPhotoBg.isRecycled()
                && cachedPhotoBgVersion == customBgVersion
                && cachedPhotoW == w && cachedPhotoH == h) {
            return;
        }
        final long reqVer = customBgVersion;
        final int reqDim = customBgDim;
        final int reqBlur = customBgBlur;
        final String reqKey = reqVer + "_" + w + "x" + h;
        if (reqKey.equals(loadingPhotoBgKey)) return;
        loadingPhotoBgKey = reqKey;
        final Context appCtx = getContext().getApplicationContext();
        try {
            photoBgExecutor.execute(() -> {
                final android.graphics.Bitmap bmp = BkeyPhotoThemeHelper.loadProcessedBitmap(
                        appCtx, w, h, reqDim, reqBlur);
                post(() -> {
                    if (!reqKey.equals(loadingPhotoBgKey)) {
                        if (bmp != null && !bmp.isRecycled()) bmp.recycle();
                        return;
                    }
                    loadingPhotoBgKey = null;
                    if (!customBgActive || customBgVersion != reqVer || getWidth() != w || getHeight() != h) {
                        if (bmp != null && !bmp.isRecycled()) bmp.recycle();
                        if (customBgActive && getWidth() > 0 && getHeight() > 0) {
                            maybeEnsureCustomBgBitmap(getWidth(), getHeight());
                        }
                        return;
                    }
                    if (cachedPhotoBg != null && cachedPhotoBg != bmp && !cachedPhotoBg.isRecycled()) {
                        cachedPhotoBg.recycle();
                    }
                    cachedPhotoBg = bmp;
                    cachedPhotoBgVersion = reqVer;
                    cachedPhotoW = w;
                    cachedPhotoH = h;
                    invalidate();
                });
            });
        } catch (Throwable t) {
            loadingPhotoBgKey = null;
        }
    }

    private void drawShellBackground(Canvas canvas, long now) {
        // Compute subtle 3D gyroscope parallax offsets (clamped +-4dp..8dp) before drawing shell/keys.
        if (fxGyroParallaxEnabled && gyroGlassController != null && !isBatteryPaused(now)) {
            float maxShiftPx = (4f + 4f * (fxGyroIntensity / 100f)) * density;
            fxParallaxShadowDx = gyroGlassController.getTiltX() * maxShiftPx * 0.35f;
            fxParallaxShadowDy = gyroGlassController.getTiltY() * maxShiftPx * 0.35f;
        } else {
            fxParallaxShadowDx = 0f;
            fxParallaxShadowDy = 0f;
        }

        if (customBgActive) {
            int w = getWidth();
            int h = getHeight();
            maybeEnsureCustomBgBitmap(w, h);
            if (cachedPhotoBg != null && !cachedPhotoBg.isRecycled()) {
                if (fxGyroParallaxEnabled && gyroGlassController != null && !isBatteryPaused(now)) {
                    float maxShiftPx = (4f + 4f * (fxGyroIntensity / 100f)) * density;
                    float pad = maxShiftPx + 2f * density;
                    float sx = -gyroGlassController.getTiltX() * maxShiftPx;
                    float sy = -gyroGlassController.getTiltY() * maxShiftPx;
                    drawRectA.set(-pad + sx, -pad + sy, w + pad + sx, h + pad + sy);
                } else {
                    drawRectA.set(0f, 0f, w, h);
                }
                canvas.drawBitmap(cachedPhotoBg, null, drawRectA, photoBgPaint);
            } else {
                bgShellPaint.setShader(null);
                int prevC = bgShellPaint.getColor();
                bgShellPaint.setColor(Color.rgb(16, 18, 24));
                canvas.drawRect(0f, 0f, w, h, bgShellPaint);
                bgShellPaint.setColor(prevC);
            }
            if (isNeoRgbLedTheme()) {
                prepareRgbPaints(now);
                int prevA = rgbAmbientPaint.getAlpha();
                rgbAmbientPaint.setAlpha(Math.min(prevA, 22));
                canvas.drawRect(0f, getSuggestionBarHeight(), w, h, rgbAmbientPaint);
                rgbAmbientPaint.setAlpha(prevA);
            }
            return;
        }
        if (isNeoRgbLedTheme()) {
            bgShellPaint.setShader(null);
            canvas.drawRect(0f, 0f, getWidth(), getHeight(), bgShellPaint);
            prepareRgbPaints(now);
            canvas.drawRect(0f, getSuggestionBarHeight(), getWidth(), getHeight(), rgbAmbientPaint);
            return;
        }
        if (!isGradientTheme()) {
            bgShellPaint.setShader(null);
            canvas.drawRect(0f, 0f, getWidth(), getHeight(), bgShellPaint);
            return;
        }
        int h = Math.max(1, getHeight());
        if (bgShellPaint.getShader() == null || gradientShaderHeight != h) {
            gradientShaderHeight = h;
            bgShellPaint.setShader(new LinearGradient(0f, 0f, 0f, h,
                    new int[]{GRADIENT_TOP, GRADIENT_MID, GRADIENT_BOTTOM}, null, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), bgShellPaint);
        // A large soft circle of light on the left, like a glow behind the keys.
        gradientGlowPaint.setStyle(Paint.Style.FILL);
        gradientGlowPaint.setColor(0x0FFFFFFF);
        float r = Math.max(getWidth(), h) * 0.62f;
        canvas.drawCircle(getWidth() * 0.86f, h * 0.55f, r, gradientGlowPaint);
    }

    private void applyThemeColors() {
        bgShellPaint.setShader(null);
        if (themeMode == KeyboardPreferences.THEME_NEO_RGB_LED) {
            bgShellPaint.setColor(NEO_RGB_SHELL);
            sugBarPaint.setColor(NEO_RGB_SUG_BAR);
            sugCenterHighlightPaint.setColor(0xFF161A2B);
            sugFlashPaint.setColor(0xFF1E293B);
            keyBgPaint.setColor(NEO_RGB_KEY_BG);
            keyShadowPaint.setColor(0xFF040508);
            keySpecialBgPaint.setColor(NEO_RGB_SPECIAL_BG);
            keyPressedPaint.setColor(NEO_RGB_PRESSED_BG);
            fretLinePaint.setColor(0xFF20263B);
            keyDividerPaint.setColor(0xFF181D2E);
            mainTextPaint.setColor(0xFFF8FAFC);
            subTextPaint.setColor(0xFF94A3B8);
            sugTextPaint.setColor(0xFFE2E8F0);
            sugPrimaryTextPaint.setColor(Color.WHITE);
            flyingWordPaint.setColor(Color.WHITE);
            flyingBadgeBgPaint.setColor(NEO_RGB_KEY_BG);
            flyingBadgeBorderPaint.setColor(NEO_RGB_ENTER);
            popupCardBgPaint.setColor(NEO_RGB_KEY_BG);
            popupCardBorderPaint.setColor(0xFF2E3754);
            popupTextPaint.setColor(0xFFF8FAFC);
            popupEdgePaint.setColor(0xFF23293F);
            iconStrokePaint.setColor(0xFFE2E8F0);
            enterArrowPaint.setColor(0xFFF8FAFC);
        } else if (themeMode == KeyboardPreferences.THEME_GRADIENT) {
            bgShellPaint.setColor(GRADIENT_MID);
            sugBarPaint.setColor(0xFF243C74);
            sugCenterHighlightPaint.setColor(0x1FFFFFFF);
            sugFlashPaint.setColor(0x40FFFFFF);
            keyBgPaint.setColor(0x26FFFFFF);
            keyShadowPaint.setColor(0x00000000);
            keySpecialBgPaint.setColor(0x14FFFFFF);
            keyPressedPaint.setColor(0x4DFFFFFF);
            fretLinePaint.setColor(0x26FFFFFF);
            keyDividerPaint.setColor(0x24FFFFFF);
            mainTextPaint.setColor(Color.WHITE);
            subTextPaint.setColor(Color.parseColor("#D8CFF2"));
            sugTextPaint.setColor(Color.parseColor("#E9E4FF"));
            sugPrimaryTextPaint.setColor(Color.WHITE);
            flyingWordPaint.setColor(Color.WHITE);
            flyingBadgeBgPaint.setColor(Color.parseColor("#3B3C7E"));
            flyingBadgeBorderPaint.setColor(GRADIENT_ENTER);
            popupCardBgPaint.setColor(Color.parseColor("#3B3C7E"));
            popupCardBorderPaint.setColor(Color.parseColor("#8E7CC3"));
            popupTextPaint.setColor(Color.WHITE);
            popupEdgePaint.setColor(Color.parseColor("#5B4E9A"));
            iconStrokePaint.setColor(Color.parseColor("#EDE9FE"));
            enterArrowPaint.setColor(Color.WHITE);
        } else if (themeMode == KeyboardPreferences.THEME_GBOARD_WHITE) {
            bgShellPaint.setColor(Color.parseColor("#EAEEF3"));
            sugBarPaint.setColor(Color.parseColor("#F5F7FA"));
            sugCenterHighlightPaint.setColor(Color.parseColor("#E8EEF5"));
            sugFlashPaint.setColor(Color.parseColor("#DBEAFE"));
            keyBgPaint.setColor(Color.parseColor("#FFFFFF"));
            keyShadowPaint.setColor(Color.parseColor("#C5CDD8"));
            keySpecialBgPaint.setColor(Color.parseColor("#DCE2EA"));
            keyPressedPaint.setColor(Color.parseColor("#CBD5E1"));
            fretLinePaint.setColor(Color.parseColor("#D5DCE6"));
            keyDividerPaint.setColor(Color.parseColor("#DCE2EA"));
            mainTextPaint.setColor(Color.parseColor("#1E293B"));
            subTextPaint.setColor(Color.parseColor("#64748B"));
            sugTextPaint.setColor(Color.parseColor("#334155"));
            sugPrimaryTextPaint.setColor(Color.parseColor("#0F172A"));
            flyingWordPaint.setColor(Color.parseColor("#0F172A"));
            flyingBadgeBgPaint.setColor(Color.parseColor("#FFFFFF"));
            flyingBadgeBorderPaint.setColor(Color.parseColor("#2563EB"));
            popupCardBgPaint.setColor(keyBgPaint.getColor());
            popupCardBorderPaint.setColor(Color.parseColor("#94A3B8"));
            popupTextPaint.setColor(Color.parseColor("#0F172A"));
            popupEdgePaint.setColor(Color.parseColor("#C5CDD8"));
            iconStrokePaint.setColor(Color.parseColor("#334155"));
            enterArrowPaint.setColor(Color.parseColor("#1E293B"));
        } else if (themeMode == KeyboardPreferences.THEME_MIDNIGHT_SLATE) {
            bgShellPaint.setColor(Color.parseColor("#0B1120"));
            sugBarPaint.setColor(Color.parseColor("#111827"));
            sugCenterHighlightPaint.setColor(Color.parseColor("#1E293B"));
            sugFlashPaint.setColor(Color.parseColor("#1E3A8A"));
            keyBgPaint.setColor(Color.parseColor("#1E293B"));
            keyShadowPaint.setColor(Color.parseColor("#090D16"));
            keySpecialBgPaint.setColor(Color.parseColor("#151F32"));
            keyPressedPaint.setColor(Color.parseColor("#334155"));
            fretLinePaint.setColor(Color.parseColor("#26334D"));
            keyDividerPaint.setColor(Color.parseColor("#172236"));
            mainTextPaint.setColor(Color.parseColor("#F8FAFC"));
            subTextPaint.setColor(Color.parseColor("#94A3B8"));
            sugTextPaint.setColor(Color.parseColor("#E2E8F0"));
            sugPrimaryTextPaint.setColor(Color.WHITE);
            flyingWordPaint.setColor(Color.WHITE);
            flyingBadgeBgPaint.setColor(Color.parseColor("#1E293B"));
            flyingBadgeBorderPaint.setColor(Color.parseColor("#38BDF8"));
            popupCardBgPaint.setColor(keyBgPaint.getColor());
            popupCardBorderPaint.setColor(Color.parseColor("#475569"));
            popupTextPaint.setColor(Color.WHITE);
            popupEdgePaint.setColor(Color.parseColor("#334155"));
            iconStrokePaint.setColor(Color.parseColor("#E2E8F0"));
            enterArrowPaint.setColor(Color.WHITE);
        } else if (themeMode == KeyboardPreferences.THEME_FOREST_GREEN) {
            bgShellPaint.setColor(Color.parseColor("#0A1511"));
            sugBarPaint.setColor(Color.parseColor("#0F1D17"));
            sugCenterHighlightPaint.setColor(Color.parseColor("#17291F"));
            sugFlashPaint.setColor(Color.parseColor("#14532D"));
            keyBgPaint.setColor(Color.parseColor("#1B3126"));
            keyShadowPaint.setColor(Color.parseColor("#07100C"));
            keySpecialBgPaint.setColor(Color.parseColor("#12231B"));
            keyPressedPaint.setColor(Color.parseColor("#2A4A39"));
            fretLinePaint.setColor(Color.parseColor("#264034"));
            keyDividerPaint.setColor(Color.parseColor("#16281F"));
            mainTextPaint.setColor(Color.parseColor("#F0FDF4"));
            subTextPaint.setColor(Color.parseColor("#86A896"));
            sugTextPaint.setColor(Color.parseColor("#DCFCE7"));
            sugPrimaryTextPaint.setColor(Color.WHITE);
            flyingWordPaint.setColor(Color.WHITE);
            flyingBadgeBgPaint.setColor(Color.parseColor("#1B3126"));
            flyingBadgeBorderPaint.setColor(Color.parseColor("#34D399"));
            popupCardBgPaint.setColor(keyBgPaint.getColor());
            popupCardBorderPaint.setColor(Color.parseColor("#3F6B52"));
            popupTextPaint.setColor(Color.WHITE);
            popupEdgePaint.setColor(Color.parseColor("#2A4A39"));
            iconStrokePaint.setColor(Color.parseColor("#DCFCE7"));
            enterArrowPaint.setColor(Color.WHITE);
        } else {
            bgShellPaint.setColor(Color.parseColor("#111111"));
            sugBarPaint.setColor(Color.parseColor("#171717"));
            sugCenterHighlightPaint.setColor(Color.parseColor("#20232A"));
            sugFlashPaint.setColor(Color.parseColor("#2E2E2E"));
            keyBgPaint.setColor(Color.parseColor("#303030"));
            keyShadowPaint.setColor(Color.parseColor("#090909"));
            keySpecialBgPaint.setColor(Color.parseColor("#222222"));
            keyPressedPaint.setColor(Color.parseColor("#3A3A3A"));
            fretLinePaint.setColor(Color.parseColor("#3B3B3B"));
            keyDividerPaint.setColor(Color.parseColor("#363636"));
            mainTextPaint.setColor(Color.WHITE);
            subTextPaint.setColor(Color.parseColor("#9CA3AF"));
            sugTextPaint.setColor(Color.parseColor("#E5E7EB"));
            sugPrimaryTextPaint.setColor(Color.WHITE);
            flyingWordPaint.setColor(Color.WHITE);
            flyingBadgeBgPaint.setColor(Color.parseColor("#222631"));
            flyingBadgeBorderPaint.setColor(Color.parseColor("#10B981"));
            popupCardBgPaint.setColor(keyBgPaint.getColor());
            popupCardBorderPaint.setColor(Color.parseColor("#525B6C"));
            popupTextPaint.setColor(Color.WHITE);
            popupEdgePaint.setColor(Color.parseColor("#3A3A3A"));
            iconStrokePaint.setColor(Color.parseColor("#E5E7EB"));
            enterArrowPaint.setColor(Color.WHITE);
        }
        if (customBgActive) {
            int keyAlpha = Math.max(64, Math.min(255, Math.round(customBgKeyAlpha * 255f / 100f)));
            int baseKeyA = Color.alpha(keyBgPaint.getColor());
            int baseSpecA = Color.alpha(keySpecialBgPaint.getColor());
            int basePressA = Color.alpha(keyPressedPaint.getColor());
            int baseShadowA = Color.alpha(keyShadowPaint.getColor());
            keyBgPaint.setAlpha(Math.min(baseKeyA, keyAlpha));
            keySpecialBgPaint.setAlpha(Math.min(baseSpecA, Math.max(48, Math.round(keyAlpha * 0.90f))));
            keyPressedPaint.setAlpha(Math.min(basePressA, Math.min(255, keyAlpha + 35)));
            keyShadowPaint.setAlpha(Math.round(baseShadowA * keyAlpha / 255f));
            sugBarPaint.setAlpha(Math.max(125, Math.min(235, keyAlpha + 35)));
        }
    }

    public int getShellColor() {
        return bgShellPaint.getColor();
    }

    public boolean isLightTheme() {
        return themeMode == KeyboardPreferences.THEME_GBOARD_WHITE;
    }

    private float getSuggestionBarHeight() {
        return 36f * density * suggestionBarScale;
    }

    private float getKeyRowHeight() {
        return keyRowHeightForScale(keyboardScale);
    }

    private float getBottomRowHeight() {
        return bottomRowHeightForScale(keyboardScale);
    }

    private float keyRowHeightForScale(float scale) {
        return 52f * density * scale;
    }

    private float bottomRowHeightForScale(float scale) {
        return 50f * density * scale;
    }

    private float extraBottomRowGapPx() {
        return 0f;
    }

    // A little room between the line under the suggestion bar and the first row of keys.
    private float barKeyGapPx() {
        return 4f * density;
    }

    private int keyRowCount() {
        return Math.max(3, rows.size() - 1);
    }

    // Total height the real (committed) keyboard content needs at the given scale --
    // same formula onMeasure() uses, just parameterized so the resize-preview overlay
    // can ask "where would the boundary be at scale X" without touching onMeasure.
    private float contentHeightForScale(float scale) {
        return getSuggestionBarHeight() + barKeyGapPx() + keyRowHeightForScale(scale) * keyRowCount() + bottomRowHeightForScale(scale) + extraBottomRowGapPx();
    }

    private void vibrateTap(boolean longPress) {
        if (!prefs.isVibrationEnabled()) return;
        if (SoundController.triggerHaptic(getContext(), prefs, longPress)) return;
        performHapticFeedback(longPress ? HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.KEYBOARD_TAP);
    }

    public void setKeyboardActionListener(KeyboardActionListener l) {
        this.listener = l;
    }

    public boolean isArabic() {
        return isArabic;
    }

    public boolean isUrdu() {
        return isUrdu;
    }

    public boolean isFarsi() {
        return isFarsi;
    }

    /** Right-to-left script (Arabic, Urdu or Persian): arrows and chip icons point the other way. */
    public boolean isRtlScript() {
        return isArabic || isUrdu || isFarsi;
    }

    public boolean isHindi() {
        return isHindi;
    }

    public boolean isBangla() {
        return isBangla;
    }

    public boolean isRussian() {
        return isRussian || isUkrainian;
    }

    public boolean isTurkish() {
        return isTurkish;
    }

    public int getActiveKeyboardStyle() {
        return keyboardStyle;
    }

    public int getSuggestionBarColor() {
        return sugBarPaint.getColor();
    }

    public int getKeySpecialBgColor() {
        return keySpecialBgPaint.getColor();
    }

    public int getKeyShadowColor() {
        return keyShadowPaint.getColor();
    }

    public int getKeyBgColor() {
        return keyBgPaint.getColor();
    }

    public int getKeyPressedColor() {
        return keyPressedPaint.getColor();
    }

    public int getKeyDividerColor() {
        return keyDividerPaint.getColor();
    }

    public int getKeyOutlineColor() {
        return popupCardBorderPaint.getColor();
    }

    public int getKeyLabelColor() {
        return mainTextPaint.getColor();
    }

    public float getSuggestionBarHeightPx() {
        return getSuggestionBarHeight();
    }

    public float getSuggestionBarTopPx() {
        return 0f;
    }

    public float getBottomRowHeightPx() {
        return getBottomRowHeight();
    }

    public float getBottomRowEdgeInsetPx(int widthPx) {
        return isSplitKeyboardActive(widthPx) ? widthPx * 0.03f : SIDE_MARGIN_DP * density;
    }

    private static final float SIDE_MARGIN_DP = 1.6f;

    private static final float ENGLISH_ROW2_INDENT_KEYS = 0.35f;

    public float getSymbolsKeyWidthPx(int widthPx) {
        List<KeyDef> bottomRow = buildBottomRow();
        if (bottomRow.isEmpty()) return 0f;
        boolean tablet = isSplitKeyboardActive(widthPx);
        float totalWeight = 0f;
        for (KeyDef k : bottomRow) totalWeight += bottomRowWeight(k, tablet);
        float rowEdge = getBottomRowEdgeInsetPx(widthPx);
        float availRowW = widthPx - rowEdge * 2f;
        return totalWeight > 0f ? (bottomRowWeight(bottomRow.get(0), tablet) / totalWeight) * availRowW : 0f;
    }

    public void setResizeDragMode(boolean enabled) {
        if (this.isResizeDragMode == enabled) return;
        this.isResizeDragMode = enabled;
        // Unlike every earlier version of this feature, turning resize-drag mode on or
        // off never touches this view's own size or layout any more -- the live preview
        // lives entirely in a separate floating popup window (see
        // showResizePreviewPopup()/dismissResizePreviewPopup()), which can sit above the
        // real keyboard without it (or the real IME window behind it) ever resizing.
        // The real content stays exactly as it was: still fully visible, still its own
        // real size -- only now something else floats above it while this is open.
        if (enabled) {
            showResizePreviewPopup();
        } else {
            dismissResizePreviewPopup();
        }
    }

    public boolean isResizeDragMode() {
        return isResizeDragMode;
    }

    // Commits the final chosen scale -- the single moment the real keyboard window ever
    // actually resizes in this whole feature, called only when "Done" is pressed in the
    // resize-preview popup.
    void commitResizePreview(float finalScale) {
        keyboardScale = Math.max(0.70f, Math.min(RESIZE_DRAG_MAX_SCALE, finalScale));
        prefs.setKeyboardScale(keyboardScale);
        isResizeDragMode = false;
        dismissResizePreviewPopup();
        requestLayout();
        computeKeyBounds(getWidth());
        invalidate();
        soundController.playKeyClick();
    }

    private void showResizePreviewPopup() {
        try {
            int w = Math.max(getWidth(), getResources().getDisplayMetrics().widthPixels);
            int maxPreviewHeight = (int) contentHeightForScale(RESIZE_DRAG_MAX_SCALE);
            if (resizePreviewView == null) {
                resizePreviewView = new ResizePreviewOverlayView(getContext());
            }
            resizePreviewView.totalPreviewHeightPx = maxPreviewHeight;
            resizePreviewView.previewScale = keyboardScale;
            resizePreviewView.resizeStartScale = keyboardScale;
            resizePreviewView.isResizingDrag = false;
            resizePreviewView.resizeDoneButtonPressed = false;
            resizePreviewView.resizeResetButtonPressed = false;
            resizePreviewView.computeOverlayRects(w, keyboardScale);

            if (resizePreviewPopup == null) {
                resizePreviewPopup = new PopupWindow(resizePreviewView, w, maxPreviewHeight, false);
                resizePreviewPopup.setTouchable(true);
                resizePreviewPopup.setFocusable(false);
                resizePreviewPopup.setClippingEnabled(false);
                resizePreviewPopup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            } else {
                resizePreviewPopup.setWidth(w);
                resizePreviewPopup.setHeight(maxPreviewHeight);
            }

            if (!resizePreviewPopup.isShowing() && getWindowToken() != null) {
                int[] loc = new int[2];
                getLocationInWindow(loc);
                int kbBottomInWindow = loc[1] + getHeight();
                int popupTopY = kbBottomInWindow - maxPreviewHeight;
                resizePreviewPopup.showAtLocation(this, Gravity.NO_GRAVITY, 0, popupTopY);
            }
            resizePreviewView.invalidate();
        } catch (Exception e) {
            AppLogger.log("BlackBerryKeyboardView", "showResizePreviewPopup()", e);
        }
    }

    private void dismissResizePreviewPopup() {
        if (resizePreviewPopup != null) {
            try {
                if (resizePreviewPopup.isShowing()) {
                    resizePreviewPopup.dismiss();
                }
            } catch (Exception e) {
                AppLogger.log("BlackBerryKeyboardView", "dismissResizePreviewPopup()", e);
            }
        }
    }

    public void setToolbarIdleMode(boolean idle) {
        if (this.toolbarIdleMode == idle) return;
        this.toolbarIdleMode = idle;
        invalidate();
    }

    public boolean isToolbarIdleMode() {
        return toolbarIdleMode;
    }

    public boolean isShift() {
        return isShift;
    }

    public boolean isCapsLock() {
        return isCapsLock;
    }

    public void resetShiftState() {
        if (!isShift && !isCapsLock) return;
        isShift = false;
        isCapsLock = false;
        rebuildKeys();
    }

    public void updateAutoCapitalization(boolean shouldCapitalizeNext) {
        if (isArabic || isHindi || isUrdu || isFarsi || isBangla || isSymbols || isCapsLock) return;
        if (prefs.isAutoCapitalizeSentences() && shouldCapitalizeNext != isShift) {
            isShift = shouldCapitalizeNext;
            rebuildKeys();
        }
    }

    public void setContextChips(List<String> chips) {
        List<String> clean = new ArrayList<>();
        if (chips != null) {
            for (String c : chips) {
                if (c != null && !c.trim().isEmpty()) clean.add(c.trim());
            }
        }
        if (clean.equals(contextChips)) return;
        contextChips = clean;
        if (getWidth() > 0) layoutSuggestionStripBounds(getWidth());
        invalidate();
    }

    public void setActiveFontBadge(String badge) {
        String clean = badge == null ? "" : badge.trim();
        if (clean.equals(activeFontBadge)) return;
        activeFontBadge = clean;
        if (getWidth() > 0) layoutSuggestionStripBounds(getWidth());
        invalidate();
    }

    public void setSuggestions(List<String> newSuggestions) {
        setSuggestions(newSuggestions, false);
    }

    public void setSuggestions(List<String> newSuggestions, boolean clipIcon) {
        setSuggestions(newSuggestions, clipIcon ? 1 : 0);
    }

    public void setSuggestions(List<String> newSuggestions, int iconType) {

        List<String> padded = new ArrayList<>(3);
        for (int i = 0; i < 3; i++) {
            padded.add((newSuggestions != null && i < newSuggestions.size()) ? newSuggestions.get(i) : "");
        }
        suggestions = padded;
        // A code, copied text or screenshot chip that wasn't showing a moment ago slides in once.
        String chipKey = (iconType == 2 || iconType == 3 || iconType == 4) && !padded.get(1).isEmpty()
                ? iconType + "|" + padded.get(1) : null;
        if (chipKey != null && !chipKey.equals(shownChipKey) && systemAnimationsOn()) {
            chipAppearStart = SystemClock.uptimeMillis();
        }
        shownChipKey = chipKey;
        middleIconType = iconType;
        invalidate();
    }

    private int middleIconType = 0;
    // The chip entrance: a short slide up with a fade, played only when a chip first appears, so
    // typing never waits on it.
    private static final long CHIP_APPEAR_MS = 260L;
    private String shownChipKey;
    private long chipAppearStart = -1L;

    private boolean systemAnimationsOn() {
        return android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    // The middle chip can't be used (e.g. a screenshot in an app that takes no images): tapping it
    // must not play the "fly out" animation or the accept sound.
    private boolean middleBlocked = false;

    public void setMiddleBlocked(boolean blocked) {
        middleBlocked = blocked;
    }

    // The Undo card in a side slot (left, or right for Arabic script) while a code, copied-text or
    // screenshot card holds the middle, so both can be used. -1 when it isn't there.
    private int undoSideSlot = -1;

    public void setUndoSideSlot(int slot) {
        if (undoSideSlot == slot) return;
        undoSideSlot = slot;
        invalidate();
    }

    // The swipe-up sound should only play when there is actually something in the slot to
    // accept -- tapping or swiping an empty suggestion bar (nothing typed, no suggestions)
    // must stay silent.
    private boolean hasSuggestionInSlot(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= suggestions.size()) return false;
        String w = suggestions.get(slotIndex);
        return w != null && !w.isEmpty();
    }

    private boolean hasAnySuggestion() {
        if (undoSideSlot >= 0) return true;
        for (int i = 0; i < suggestions.size(); i++) {
            String w = suggestions.get(i);
            if (w != null && !w.isEmpty()) return true;
        }
        return false;
    }

    private void toggleSymbolsPageFromSwipeDown() {
        vibrateTap(false);
        soundController.playSwipeUpSound();
        // Letters -> symbols -> second symbols page -> letters.
        if (!isSymbols) {
            isSymbols = true;
            symbolsPage2 = false;
        } else if (!symbolsPage2) {
            symbolsPage2 = true;
        } else {
            isSymbols = false;
        }
        rebuildKeys();
        invalidate();
    }

    private void toggleShiftFromSwipeUp() {
        vibrateTap(false);
        soundController.playSwipeUpSound();
        if (isSymbols) {
            isSymbols = false;
            symbolsPage2 = false;
        } else if (isCapsLock) {
            isCapsLock = false;
            isShift = false;
        } else {
            isShift = !isShift;
        }
        rebuildKeys();
        invalidate();
    }

    private void launchWordOutsideKeyboard(int slotIndex) {
        if (!prefs.isSwipeUpAnimationEnabled()) return;
        if (slotIndex < 0 || slotIndex >= suggestions.size()) return;
        String word = suggestions.get(slotIndex);
        if (word == null || word.isEmpty()) return;

        disableParentClipping();
        flyingWordText = word;
        flyingWordCenterX = suggestionRects[slotIndex].centerX();
        flyingStartTime = SystemClock.uptimeMillis();
        animatingSlotIndex = slotIndex;

        showTopOverlay();
        postInvalidateOnAnimation();
    }

    private void hideTopOverlay() {
        if (flyingWordText != null || topOverlayPopup == null) return;
        try {
            if (topOverlayPopup.isShowing()) topOverlayPopup.dismiss();
        } catch (Exception e) {
            AppLogger.log("BlackBerryKeyboardView", "hideTopOverlay()", e);
        }
    }

    private void launchWordFromKey(String word, float centerX) {
        if (!prefs.isSwipeUpAnimationEnabled() || word == null || word.isEmpty()) return;
        disableParentClipping();
        flyingWordText = word;
        flyingWordCenterX = centerX;
        flyingStartTime = SystemClock.uptimeMillis();
        animatingSlotIndex = -1;
        showTopOverlay();
        postInvalidateOnAnimation();
    }

    /** Shows the see-through window above the keyboard that flying words use. */
    private void showTopOverlay() {
        try {
            int popupH = (int) (135f * density);
            int w = Math.max(getWidth(), getResources().getDisplayMetrics().widthPixels);
            if (topOverlayView == null) {
                topOverlayView = new TopOverlayCanvasView(getContext());
            }
            if (topOverlayPopup == null) {
                topOverlayPopup = new PopupWindow(topOverlayView, w, popupH, false);
                topOverlayPopup.setTouchable(false);
                topOverlayPopup.setFocusable(false);
                topOverlayPopup.setClippingEnabled(false);
                topOverlayPopup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            } else {
                topOverlayPopup.setWidth(w);
                topOverlayPopup.setHeight(popupH);
            }

            if (!topOverlayPopup.isShowing() && getWindowToken() != null) {
                int[] loc = new int[2];
                getLocationInWindow(loc);
                overlayOffsetX = loc[0];
                int sugBottomY = loc[1] + (int) getSuggestionBarHeight();
                int popupTopY = sugBottomY - popupH;
                topOverlayPopup.showAtLocation(this, Gravity.NO_GRAVITY, 0, popupTopY);
            }
            topOverlayView.invalidate();
        } catch (Exception e) {
            AppLogger.log("BlackBerryKeyboardView", "showTopOverlay()", e);
        }
    }

    private void openLongPressPopupForKey(KeyDef key) {
        if (key == null || key.alts == null || key.alts.isEmpty()) return;
        longPressOptions = new ArrayList<>(key.alts);
        longPressFromEmojiHost = isEmojiHost(key);
        if (isEmojiHost(key) && key.type != KeyType.EMOJI && emojiKeySuggestion != null) longPressOptions.add(0, emojiKeySuggestion);
        longPressOpensEmoji = false;
        longPressCellRects.clear();
        isLongPressPopupVisible = true;
        longPressAwaitingTap = false;
        hasSlidDuringLongPress = false;
        longPressHighlightedIndex = 0;

        int count = longPressOptions.size();
        float cellW = Math.max(38f * density, Math.min(48f * density, (getWidth() - 20f * density) / count));
        float cellH = 44f * density;
        float pad = 4f * density;
        float totalW = count * cellW + pad * 2f;
        float totalH = cellH + pad * 2f;

        float left = key.rect.centerX() - totalW / 2f;
        if (left < 6f * density) left = 6f * density;
        // A key at the right edge (")" on the symbols page) leaves no room to slide right, so its
        // options run the other way: the first one under the finger, the next ones to the left.
        longPressMirror = count > 1
                && getWidth() - 24f * density - startX < (count - 1) * longPressMinStepPx();
        if (left + totalW > getWidth() - 6f * density) left = getWidth() - 6f * density - totalW;

        float top = key.rect.top - totalH - 4f * density;
        if (top < 2f * density) {
            top = 2f * density;
        }

        longPressPopupBoxRect.set(left, top, left + totalW, top + totalH);
        for (int i = 0; i < count; i++) {
            int slot = longPressMirror ? count - 1 - i : i;
            float cl = left + pad + slot * cellW;
            RectF cellRect = new RectF(cl, top + pad, cl + cellW, top + pad + cellH);
            longPressCellRects.add(cellRect);
        }

        longPressCellW = cellW;
        // Drag is measured from where the finger is now, starting at the highlighted (first)
        // option, so sliding steps through the options one by one. Starting from the cell under
        // the key's centre while the highlight sat on the first one made the first move skip ahead.
        longPressHighlightedIndex = 0;
        longPressBaseIndex = 0;
        longPressDragBaseX = startX;
        invalidate();
    }

    private boolean longPressMirror = false;

    private float longPressMinStepPx() {
        return 20f * density;
    }

    private int findLongPressOptionIndexAtX(float x) {
        if (longPressCellRects.isEmpty()) return -1;
        for (int i = 0; i < longPressCellRects.size(); i++) {
            RectF r = longPressCellRects.get(i);
            if (x >= r.left && x <= r.right) {
                return i;
            }
        }
        if (x < longPressCellRects.get(0).left) return 0;
        return longPressCellRects.size() - 1;
    }

    private int lastRowCount = 0;
    private boolean passwordFieldMode = false;

    public void setPasswordFieldMode(boolean enabled) {
        if (this.passwordFieldMode == enabled) return;
        this.passwordFieldMode = enabled;
        // The mic is hidden in password fields, so the suggestion slots are laid out again.
        computeKeyBounds(getWidth());
        invalidate();
    }

    public void setNumericFieldMode(boolean enabled) {
        if (this.isNumericFieldMode == enabled) return;
        this.isNumericFieldMode = enabled;
        if (enabled) {

            suggestions = Arrays.asList("", "", "");
            emojiKeySuggestion = null;
        }
        rebuildKeys();
    }

    public void setEmojiKeySuggestion(String emoji) {
        if (java.util.Objects.equals(emojiKeySuggestion, emoji)) return;
        emojiKeySuggestion = emoji;
        invalidate();
    }

    private boolean isNumberRowActive() {
        return prefs.isNumberRowEnabled() || (passwordFieldMode && prefs.isNumberRowForPasswords());
    }

    private List<KeyDef> buildNumberRow() {
        boolean indic = isArabic && prefs.isArabicIndicDigits() && !passwordFieldMode;
        String western = "1234567890";
        String eastern = "١٢٣٤٥٦٧٨٩٠";
        // Bangla, Hindi, Urdu and Farsi: 123 with the language's own digit shown small on each
        // key and typed on long-press (Arabic has its own setting above).
        String localDigits = passwordFieldMode ? null
                : isBangla ? "১২৩৪৫৬৭৮৯০"
                : isHindi ? "१२३४५६७८९०"
                : (isUrdu || isFarsi) ? "۱۲۳۴۵۶۷۸۹۰" : null;
        List<KeyDef> row = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            if (localDigits != null) {
                String b = String.valueOf(localDigits.charAt(i));
                String w = String.valueOf(western.charAt(i));
                // The Bangla BSTI layout types its own digits (১২৩) with 123 small and on long-press;
                // every other layout the reverse.
                if (isBangla && prefs.getBanglaLayout() >= 1) row.add(new KeyDef(b, w, Collections.singletonList(w)));
                else row.add(new KeyDef(w, b, Collections.singletonList(b)));
                continue;
            }
            String d = String.valueOf((indic ? eastern : western).charAt(i));
            row.add(new KeyDef(d));
        }
        return row;
    }

    private void rebuildKeys() {
        keyWords.clear();   // the keys are made again; the service puts the words back on them
        rows.clear();
        if (!isSymbols) symbolsPage2 = false;
        if (isNumericFieldMode) {
            rows.addAll(buildNumericFieldRows());
        } else {
            if (isSymbols) {
                rows.addAll(buildSymbolsRows());
            } else if (isArabic) {
                rows.addAll(buildArabicGboardRows());
            } else if (isBangla && prefs.getBanglaLayout() == 2) {
                rows.addAll(ProbhatLayout.rows(isShift || isCapsLock));
            } else if (isBangla && prefs.getBanglaLayout() >= 1) {
                rows.addAll(BstiLayout.rows(isShift || isCapsLock));
            } else if (isHindi && prefs.getHindiLayout() == 1) {
                rows.addAll(buildHindiInscriptRows());
            } else if (isUrdu) {
                rows.addAll(prefs.getUrduLayout() == 1 ? buildUrduAlphabeticRows() : buildUrduRows());
            } else if (isFarsi) {
                rows.addAll(buildFarsiRows());
            } else if (isRussian) {
                rows.addAll(buildRussianRows());
            } else if (isUkrainian) {
                rows.addAll(buildUkrainianRows());
            } else if (isGerman) {
                rows.addAll(buildGermanRows());
            } else if (isTurkish) {
                rows.addAll(prefs.getTurkishLayout() == 1 ? buildTurkishQRows() : buildTurkishQwertyRows());
            } else if (KeyboardPreferences.LANG_FR.equals(currentLangCode) && prefs.isFrenchAzerty()) {
                rows.addAll(buildFrenchAzertyRows());
            } else if (KeyboardPreferences.LANG_NL.equals(currentLangCode) && prefs.isDutchAzerty()) {
                // Dutch AZERTY (Belgium): the same keys as the French AZERTY, with Dutch accents.
                rows.addAll(buildFrenchAzertyRows());
            } else {
                // English, Spanish, Bangla and Hindi share the plain Latin QWERTY -- Bangla and
                // Hindi ("abc → हिन्दी") are typed in Latin and the service turns them into their script.
                rows.addAll(buildEnglishQwertyRows());
            }
            if (isNumberRowActive() && !isSymbols) {
                rows.add(0, buildNumberRow());
            }
            rows.add(buildBottomRow());
        }
        if (rows.size() != lastRowCount) {
            lastRowCount = rows.size();
            requestLayout();
        }
        computeKeyBounds(getWidth());
        invalidate();
    }

    private List<List<KeyDef>> buildNumericFieldRows() {
        List<KeyDef> row1 = Arrays.asList(
            new KeyDef("1"),
            new KeyDef("2"),
            new KeyDef("3"),
            new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1f)
        );
        List<KeyDef> row2 = Arrays.asList(
            new KeyDef("4"),
            new KeyDef("5"),
            new KeyDef("6"),
            new KeyDef("-", "", Arrays.asList("_", "/"))
        );
        List<KeyDef> row3 = Arrays.asList(
            new KeyDef("7"),
            new KeyDef("8"),
            new KeyDef("9"),
            new KeyDef(",", "#", Arrays.asList("#", "(", ")"))
        );
        List<KeyDef> row4 = Arrays.asList(
            new KeyDef(".", "*", Arrays.asList("*", ":", ";")),
            new KeyDef("0", "+", Collections.singletonList("+")),
            new KeyDef("00"),
            new KeyDef("↵", "", Collections.<String>emptyList(), KeyType.ENTER, 1f)
        );
        return Arrays.asList(row1, row2, row3, row4);
    }

    private List<List<KeyDef>> buildArabicGboardRows() {
        List<KeyDef> row1 = Arrays.asList(
            new KeyDef("ض"),
            new KeyDef("ص"),
            new KeyDef("ث"),
            new KeyDef("ق"),
            new KeyDef("ف"),
            new KeyDef("غ"),
            new KeyDef("ع"),
            new KeyDef("ه", "", Arrays.asList("ـ")),
            new KeyDef("خ"),
            new KeyDef("ح"),
            new KeyDef("ج")
        );
        List<KeyDef> row2 = Arrays.asList(
            new KeyDef("ش"),
            new KeyDef("س"),
            new KeyDef("ي"),
            new KeyDef("ب"),
            new KeyDef("ل", "", Arrays.asList("لأ", "لإ")),
            new KeyDef("ا", "", Arrays.asList("أ", "إ", "آ")),
            new KeyDef("ت"),
            new KeyDef("ن"),
            new KeyDef("م"),
            new KeyDef("ك", "", Arrays.asList("گ")),
            new KeyDef("ط")
        );
        List<KeyDef> row3 = Arrays.asList(
            new KeyDef("ذ"),
            new KeyDef("ء"),
            new KeyDef("ؤ"),
            new KeyDef("ر"),
            new KeyDef("ى", "", Arrays.asList("ئ")),
            new KeyDef("ة"),
            new KeyDef("و"),
            new KeyDef("ز"),
            new KeyDef("ظ"),
            new KeyDef("د"),
            new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.35f)
        );
        return Arrays.asList(row1, row2, row3);
    }

    private String getTypedEnglishChar(String letter) {
        return (isShift || isCapsLock) ? letter.toUpperCase(Locale.ROOT) : letter.toLowerCase(Locale.ROOT);
    }

    /** Symbols that already live on the numbers/symbols page: not repeated in letter long-presses. */
    private static final String SYMBOL_PAGE_CHARS = "@#$%&-+()*\"':;!?";

    /**
     * Long-press options for a Latin letter key: digits stay; symbols already on the symbols page
     * are dropped; accented letters only appear on the Spanish layout; and while Shift/Caps is
     * off, the capital version of the letter is offered (so it never conflicts with Shift).
     */
    private static final Map<String, String> FRENCH_ALTS = new HashMap<>();
    static {
        FRENCH_ALTS.put("a", "à,â,æ");
        FRENCH_ALTS.put("e", "é,è,ê,ë");
        FRENCH_ALTS.put("i", "î,ï");
        FRENCH_ALTS.put("o", "ô,œ");
        FRENCH_ALTS.put("u", "ù,û,ü");
        FRENCH_ALTS.put("c", "ç");
        FRENCH_ALTS.put("y", "ÿ");
    }

    private static final Map<String, String> SPANISH_ALTS = new HashMap<>();
    static {
        SPANISH_ALTS.put("a", "á");
        SPANISH_ALTS.put("e", "é");
        SPANISH_ALTS.put("i", "í");
        SPANISH_ALTS.put("o", "ó");
        SPANISH_ALTS.put("u", "ú,ü");
        // ñ has its own key on the Spanish layout, so it is not repeated on N.
    }

    // Portuguese (Portugal and Brazil): its own accents only.
    private static final Map<String, String> PORTUGUESE_ALTS = new HashMap<>();
    static {
        PORTUGUESE_ALTS.put("a", "á,à,â,ã");
        PORTUGUESE_ALTS.put("e", "é,ê");
        PORTUGUESE_ALTS.put("i", "í");
        PORTUGUESE_ALTS.put("o", "ó,ô,õ");
        PORTUGUESE_ALTS.put("u", "ú");
        PORTUGUESE_ALTS.put("c", "ç");
    }

    // Italian: à è é ì ò ù, as on an Italian keyboard.
    private static final Map<String, String> ITALIAN_ALTS = new HashMap<>();
    static {
        ITALIAN_ALTS.put("a", "à");
        ITALIAN_ALTS.put("e", "è,é");
        ITALIAN_ALTS.put("i", "ì");
        ITALIAN_ALTS.put("o", "ò");
        ITALIAN_ALTS.put("u", "ù");
    }

    // Polish: ą ć ę ł ń ó ś ź ż, each on the plain letter it is written from, as on Gboard.
    private static final Map<String, String> POLISH_ALTS = new HashMap<>();
    static {
        POLISH_ALTS.put("a", "ą");
        POLISH_ALTS.put("c", "ć");
        POLISH_ALTS.put("e", "ę");
        POLISH_ALTS.put("l", "ł");
        POLISH_ALTS.put("n", "ń");
        POLISH_ALTS.put("o", "ó");
        POLISH_ALTS.put("s", "ś");
        POLISH_ALTS.put("z", "ż,ź");
    }

    // Dutch: é ë è on E, ï on I, ü on U (één, ideeën, café, geïnteresseerd, reünie).
    private static final Map<String, String> DUTCH_ALTS = new HashMap<>();
    static {
        DUTCH_ALTS.put("e", "é,ë,è");
        DUTCH_ALTS.put("i", "ï");
        DUTCH_ALTS.put("u", "ü");
    }

    // Romanian: ă â on A, î on I, ș on S, ț on T (comma-below forms, as Gboard types them).
    private static final Map<String, String> ROMANIAN_ALTS = new HashMap<>();
    static {
        ROMANIAN_ALTS.put("a", "ă,â");
        ROMANIAN_ALTS.put("i", "î");
        ROMANIAN_ALTS.put("s", "ș");
        ROMANIAN_ALTS.put("t", "ț");
    }

    // Czech: háček and čárka letters on their base letter (ě before é, ů before ú: the more used first).
    private static final Map<String, String> CZECH_ALTS = new HashMap<>();
    static {
        CZECH_ALTS.put("a", "á");
        CZECH_ALTS.put("c", "č");
        CZECH_ALTS.put("d", "ď");
        CZECH_ALTS.put("e", "ě,é");
        CZECH_ALTS.put("i", "í");
        CZECH_ALTS.put("n", "ň");
        CZECH_ALTS.put("o", "ó");
        CZECH_ALTS.put("r", "ř");
        CZECH_ALTS.put("s", "š");
        CZECH_ALTS.put("t", "ť");
        CZECH_ALTS.put("u", "ů,ú");
        CZECH_ALTS.put("y", "ý");
        CZECH_ALTS.put("z", "ž");
    }

    private List<String> latinAlts(String letter, List<String> raw) {
        boolean french = KeyboardPreferences.LANG_FR.equals(currentLangCode);
        boolean italian = KeyboardPreferences.LANG_IT.equals(currentLangCode);
        boolean polish = KeyboardPreferences.LANG_PL.equals(currentLangCode);
        boolean dutch = KeyboardPreferences.LANG_NL.equals(currentLangCode);
        boolean romanian = KeyboardPreferences.LANG_RO.equals(currentLangCode);
        boolean czech = KeyboardPreferences.LANG_CS.equals(currentLangCode);
        boolean portuguese = KeyboardPreferences.LANG_PT.equals(currentLangCode)
                || KeyboardPreferences.LANG_PT_BR.equals(currentLangCode);
        boolean spanish = KeyboardPreferences.LANG_ES.equals(currentLangCode) || french || portuguese;
        boolean shifted = isShift || isCapsLock;
        if (KeyboardPreferences.LANG_FIL.equals(currentLangCode)) {
            // Filipino: only ñ on N, and the capital. Digits stay on the numbers/symbols page.
            List<String> fil = new ArrayList<>();
            if ("N".equalsIgnoreCase(letter)) fil.add(shifted ? "Ñ" : "ñ");
            if (!shifted) fil.add(letter.toUpperCase(Locale.ROOT));
            return fil;
        }
        if (italian || polish || dutch || romanian || czech) {
            // Italian / Polish / Dutch / Romanian / Czech: its own letters, then the capital. Digits stay on the numbers/symbols page.
            List<String> it = new ArrayList<>();
            String acc = (polish ? POLISH_ALTS : dutch ? DUTCH_ALTS : romanian ? ROMANIAN_ALTS : czech ? CZECH_ALTS : ITALIAN_ALTS).get(letter.toLowerCase(Locale.ROOT));
            if (acc != null) for (String a : acc.split(",")) it.add(shifted ? a.toUpperCase(Locale.ROOT) : a);
            if (!shifted) it.add(letter.toUpperCase(Locale.ROOT));
            return it;
        }
        // English: lowercase keys long-press to their capital only; the numbers show up only
        // while Shift/Caps is on.
        if (!spanish && !shifted) {
            List<String> only = new ArrayList<>();
            only.add(letter.toUpperCase(Locale.ROOT));
            return only;
        }
        List<String> out = new ArrayList<>();
        for (String a : raw) {
            if (a.length() == 1 && SYMBOL_PAGE_CHARS.indexOf(a.charAt(0)) >= 0) continue;
            // English gets no accents; French and Spanish each get only their own (from the maps
            // below), so no German/other letters from the shared list leak in.
            if (a.length() > 0 && Character.isLetter(a.charAt(0))) continue;
            out.add(a);
        }
        if (spanish) {
            String fr = (french ? FRENCH_ALTS : portuguese ? PORTUGUESE_ALTS : SPANISH_ALTS).get(letter.toLowerCase(Locale.ROOT));
            if (fr != null) {
                boolean up = isShift || isCapsLock;
                for (String f : fr.split(",")) out.add(up ? f.toUpperCase(Locale.ROOT) : f);
            }
        }
        if (!isShift && !isCapsLock) out.add(letter.toUpperCase(Locale.ROOT));
        return out;
    }

    /** Marks that can't stand alone get a dotted-circle base so their key doesn't look empty or
     *  render oddly; what is typed is still the bare mark. */
    private static String hindiDisplay(String s) {
        if (s == null || s.isEmpty()) return s;
        if (ZWNJ.equals(s)) return "‹¦›";
        char c = s.charAt(0);
        boolean combining = (c >= 0x0900 && c <= 0x0903) || (c >= 0x093A && c <= 0x093C)
                || (c >= 0x093E && c <= 0x094F) || (c >= 0x0951 && c <= 0x0957)
                || c == 0x0962 || c == 0x0963
                // Bengali vowel signs, hasanta and nukta on the BSTI keyboard
                || (c >= 0x09BE && c <= 0x09CD) || c == 0x09D7 || c == 0x09BC
                // Arabic-script marks on the Urdu keyboard (zabar, zer, pesh, shadd, sukun...)
                || (c >= 0x064B && c <= 0x065F) || c == 0x0670;
        return combining ? "◌" + s : s;
    }

    /** Long-press options for a Hindi key: the extra letters/conjuncts given, plus the Western and
     *  Devanagari digit on the top row. */
    private static List<String> hi(String... alts) {
        return Arrays.asList(alts);
    }

    /**
     * Devanagari layout following the standard InScript arrangement (the one Windows, macOS and
     * Android's built-in Hindi keyboards use), so existing muscle memory carries over. Shift
     * switches to the second layer (the aspirated/long forms); conjuncts and nukta letters live
     * on long-press.
     */
    private List<List<KeyDef>> buildHindiInscriptRows() {
        final boolean up = isShift || isCapsLock;
        final String[] r1 = up ? new String[]{"औ", "ऐ", "आ", "ई", "ऊ", "भ", "ङ", "घ", "ध", "झ", "ढ"}
                : new String[]{"ौ", "ै", "ा", "ी", "ू", "ब", "ह", "ग", "द", "ज", "ड"};
        final String[] r2 = up ? new String[]{"ओ", "ए", "अ", "इ", "उ", "फ", "ऱ", "ख", "थ", "छ", "ठ"}
                : new String[]{"ो", "े", "्", "ि", "ु", "प", "र", "क", "त", "च", "ट"};
        final String[] r3 = up ? new String[]{"ँ", "ण", "ऩ", "ऴ", "ळ", "श", "ष", "ञ"}
                : new String[]{"ं", "म", "न", "व", "ल", "स", "य", "़"};
        final String[] western = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
        final String[] devanagari = {"१", "२", "३", "४", "५", "६", "७", "८", "९", "०"};
        final java.util.Map<String, List<String>> extra = new java.util.HashMap<>();
        extra.put("क", hi("क्ष", "क़")); extra.put("त", hi("त्र")); extra.put("ज", hi("ज्ञ", "ज़"));
        extra.put("श", hi("श्र")); extra.put("ड", hi("ड़")); extra.put("ढ", hi("ढ़"));
        extra.put("फ", hi("फ़")); extra.put("ख", hi("ख़")); extra.put("ग", hi("ग़"));
        extra.put("र", hi("ऋ", "ृ", "्र")); extra.put("ो", hi("ॉ")); extra.put("ओ", hi("ऑ"));
        extra.put("े", hi("ॅ")); extra.put("ए", hi("ऍ")); extra.put("ं", hi("ः", "ँ"));
        extra.put("्", hi("ॐ", "ऽ")); extra.put("अ", hi("ॐ"));

        List<KeyDef> row1 = new ArrayList<>();
        for (int i = 0; i < r1.length; i++) {
            List<String> alts = new ArrayList<>();
            if (i < 10) { alts.add(western[i]); alts.add(devanagari[i]); }
            List<String> more = extra.get(r1[i]);
            if (more != null) alts.addAll(more);
            row1.add(new KeyDef(r1[i], "", alts));
        }
        List<KeyDef> row2 = new ArrayList<>();
        for (String k : r2) {
            List<String> more = extra.get(k);
            row2.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
        }
        List<KeyDef> row3 = new ArrayList<>();
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.35f));
        for (String k : r3) {
            List<String> more = extra.get(k);
            row3.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.35f));
        return Arrays.asList(row1, row2, row3);
    }

    /** Persian half-space (zero-width non-joiner): typed by the key next to the space bar. */
    static final String ZWNJ = "\u200C";

    /**
     * Persian layout: the letters sit where Gboard puts them (the Android/ISIRI arrangement), with
     * the Arabic forms of letters (ي ك ة أ إ ؤ ئ) on long-press of the Persian letters they look
     * like.
     */
    private List<List<KeyDef>> buildFarsiRows() {
        final String[] r1 = {"ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج"};
        final String[] r2 = {"ش", "س", "ی", "ب", "ل", "ا", "ت", "ن", "م", "ک", "گ"};
        final String[] r3 = {"ظ", "ط", "ژ", "ز", "ر", "ذ", "د", "پ", "و", "چ"};
        final java.util.Map<String, List<String>> extra = new java.util.HashMap<>();
        extra.put("ه", hi("هٔ", "ة"));
        extra.put("ی", hi("ئ", "ي", "ى"));
        extra.put("ا", hi("ٱ", "ء", "آ", "أ", "إ"));
        extra.put("ت", hi("ة"));
        extra.put("ک", hi("ك"));
        extra.put("و", hi("ؤ"));

        // Letters only, like the Arabic layout: digits live on the numbers/symbols page.
        List<KeyDef> row1 = new ArrayList<>();
        for (String k : r1) {
            List<String> more = extra.get(k);
            row1.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
        }
        List<KeyDef> row2 = new ArrayList<>();
        for (String k : r2) {
            List<String> more = extra.get(k);
            row2.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
        }
        List<KeyDef> row3 = new ArrayList<>();
        for (String k : r3) {
            List<String> more = extra.get(k);
            row3.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.35f));
        return Arrays.asList(row1, row2, row3);
    }

    /**
     * Urdu alphabetical layout, where Gboard puts the letters: all of them in alphabetical order
     * (right to left) over four rows, so there is no Shift layer. Digits stay on the numbers page.
     */
    private List<List<KeyDef>> buildUrduAlphabeticRows() {
        final String[][] rows = {
                {"ح", "چ", "ج", "ث", "ٹ", "ت", "پ", "ب", "ا", "آ"},
                {"ص", "ش", "س", "ز", "ڑ", "ر", "ذ", "ڈ", "د", "خ"},
                {"ل", "گ", "ک", "ق", "ف", "غ", "ع", "ظ", "ط", "ض"},
                {"ے", "ی", "ء", "ھ", "ہ", "و", "ں", "ن", "م"}};
        final java.util.Map<String, List<String>> extra = new java.util.HashMap<>();
        extra.put("و", hi("ؤ")); extra.put("ی", hi("ئ")); extra.put("ہ", hi("ۂ", "ۃ"));
        extra.put("ء", hi("ئ", "ؤ")); extra.put("ے", hi("ۓ"));
        List<List<KeyDef>> out = new ArrayList<>();
        for (int r = 0; r < rows.length; r++) {
            List<KeyDef> row = new ArrayList<>();
            for (String k : rows[r]) {
                List<String> more = extra.get(k);
                row.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
            }
            if (r == rows.length - 1) {
                row.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.35f));
            }
            out.add(row);
        }
        return out;
    }

    /**
     * Urdu phonetic layout (the CRULP / Windows "Urdu phonetic" arrangement that Android Urdu
     * keyboards follow): each letter sits on the Latin key it sounds like. Shift gives the second
     * letter of the pair (ٹ ڈ ڑ ں ھ ...) and the vowel marks; related letters are also on long-press,
     * with the digits (Western and Urdu) on the top row.
     */
    private List<List<KeyDef>> buildUrduRows() {
        final boolean up = isShift || isCapsLock;
        final String[] r1 = up ? new String[]{"\u0652", "\u0651", "\u0670", "ڑ", "ٹ", "\u064E", "ئ", "\u0650", "ۃ", "\u064F"}
                : new String[]{"ق", "و", "ع", "ر", "ت", "ے", "ء", "ی", "ہ", "پ"};
        final String[] r2 = up ? new String[]{"آ", "ص", "ڈ", "ف", "غ", "ھ", "ض", "خ", "ل"}
                : new String[]{"ا", "س", "د", "ف", "گ", "ح", "ج", "ک", "ل"};
        final String[] r3 = up ? new String[]{"ذ", "ژ", "ث", "ظ", "ب", "ں", "م"}
                : new String[]{"ز", "ش", "چ", "ط", "ب", "ن", "م"};
        final String[] western = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
        final String[] urduDigits = {"۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹", "۰"};
        final java.util.Map<String, List<String>> extra = new java.util.HashMap<>();
        extra.put("و", hi("ؤ")); extra.put("ع", hi("غ")); extra.put("ر", hi("ڑ", "ز"));
        extra.put("ت", hi("ٹ", "ث", "ط")); extra.put("ے", hi("ۓ")); extra.put("ء", hi("ئ", "ؤ"));
        extra.put("ی", hi("ئ")); extra.put("ہ", hi("ھ", "ۃ", "ۂ"));
        extra.put("ا", hi("آ")); extra.put("س", hi("ص", "ث", "ش")); extra.put("د", hi("ڈ", "ذ"));
        extra.put("گ", hi("غ")); extra.put("ح", hi("ھ", "خ")); extra.put("ج", hi("ض", "چ"));
        extra.put("ک", hi("خ", "گ")); extra.put("ز", hi("ذ", "ض", "ظ", "ژ"));
        extra.put("ط", hi("ظ", "ت")); extra.put("ب", hi("پ")); extra.put("ن", hi("ں"));

        List<KeyDef> row1 = new ArrayList<>();
        for (int i = 0; i < r1.length; i++) {
            List<String> alts = new ArrayList<>();
            alts.add(western[i]);
            alts.add(urduDigits[i]);
            List<String> more = extra.get(r1[i]);
            if (more != null) alts.addAll(more);
            row1.add(new KeyDef(r1[i], "", alts));
        }
        List<KeyDef> row2 = new ArrayList<>();
        for (String k : r2) {
            List<String> more = extra.get(k);
            row2.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
        }
        List<KeyDef> row3 = new ArrayList<>();
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.35f));
        for (String k : r3) {
            List<String> more = extra.get(k);
            row3.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.35f));
        return Arrays.asList(row1, row2, row3);
    }

    private List<List<KeyDef>> buildEnglishQwertyRows() {
        boolean showNums = false;
        // Spanish and Filipino (QWERTY Ñ on Gboard) give ñ its own key.
        boolean spanishLayout = KeyboardPreferences.LANG_ES.equals(currentLangCode)
                || KeyboardPreferences.LANG_FIL.equals(currentLangCode);
        List<KeyDef> row1 = Arrays.asList(
            new KeyDef(getTypedEnglishChar("Q"), showNums ? "1" : "", latinAlts("Q", Collections.singletonList("1"))),
            new KeyDef(getTypedEnglishChar("W"), showNums ? "2" : "", latinAlts("W", Collections.singletonList("2"))),
            new KeyDef(getTypedEnglishChar("E"), showNums ? "3" : "", latinAlts("E", Arrays.asList("3", "é", "è", "ê"))),
            new KeyDef(getTypedEnglishChar("R"), showNums ? "4" : "", latinAlts("R", Collections.singletonList("4"))),
            new KeyDef(getTypedEnglishChar("T"), showNums ? "5" : "", latinAlts("T", Collections.singletonList("5"))),
            new KeyDef(getTypedEnglishChar("Y"), showNums ? "6" : "", latinAlts("Y", Collections.singletonList("6"))),
            new KeyDef(getTypedEnglishChar("U"), showNums ? "7" : "", latinAlts("U", Arrays.asList("7", "ú", "ü", "û"))),
            new KeyDef(getTypedEnglishChar("I"), showNums ? "8" : "", latinAlts("I", Arrays.asList("8", "í", "î"))),
            new KeyDef(getTypedEnglishChar("O"), showNums ? "9" : "", latinAlts("O", Arrays.asList("9", "ó", "ö", "ô"))),
            new KeyDef(getTypedEnglishChar("P"), showNums ? "0" : "", latinAlts("P", Collections.singletonList("0")))
        );
        List<KeyDef> row2 = Arrays.asList(
            new KeyDef(getTypedEnglishChar("A"), "", latinAlts("A", Arrays.asList("@", "á", "ä", "â"))),
            new KeyDef(getTypedEnglishChar("S"), "", latinAlts("S", Arrays.asList("#", "ß", "$"))),
            new KeyDef(getTypedEnglishChar("D"), "", latinAlts("D", Collections.singletonList("$"))),
            new KeyDef(getTypedEnglishChar("F"), "", latinAlts("F", Collections.singletonList("%"))),
            new KeyDef(getTypedEnglishChar("G"), "", latinAlts("G", Collections.singletonList("&"))),
            new KeyDef(getTypedEnglishChar("H"), "", latinAlts("H", Collections.singletonList("-"))),
            new KeyDef(getTypedEnglishChar("J"), "", latinAlts("J", Collections.singletonList("+"))),
            new KeyDef(getTypedEnglishChar("K"), "", latinAlts("K", Collections.singletonList("("))),
            new KeyDef(getTypedEnglishChar("L"), "", latinAlts("L", Collections.singletonList(")")))
        );
        if (spanishLayout) {
            // Spanish keyboards give ñ its own key at the end of the middle row.
            row2 = new ArrayList<>(row2);
            row2.add(new KeyDef(getTypedEnglishChar("Ñ"), "", latinAlts("Ñ", Collections.<String>emptyList())));
        }
        List<KeyDef> row3 = Arrays.asList(
            new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.35f),
            new KeyDef(getTypedEnglishChar("Z"), "", latinAlts("Z", Collections.singletonList("*"))),
            new KeyDef(getTypedEnglishChar("X"), "", latinAlts("X", Collections.singletonList("\""))),
            new KeyDef(getTypedEnglishChar("C"), "", latinAlts("C", Arrays.asList("'", "ç"))),
            new KeyDef(getTypedEnglishChar("V"), "", latinAlts("V", Collections.singletonList(":"))),
            new KeyDef(getTypedEnglishChar("B"), "", latinAlts("B", Collections.singletonList(";"))),
            new KeyDef(getTypedEnglishChar("N"), "", latinAlts("N", Arrays.asList("!", "ñ"))),
            new KeyDef(getTypedEnglishChar("M"), "", latinAlts("M", Collections.singletonList("?"))),
            new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.35f)
        );
        if (KeyboardPreferences.LANG_CS.equals(currentLangCode) && prefs.getCzechLayout() == 0) {
            // Czech QWERTZ (the default on Gboard): Z on the top row, Y on the bottom row.
            row1.set(5, new KeyDef(getTypedEnglishChar("Z"), "", latinAlts("Z", Collections.<String>emptyList())));
            row3.set(1, new KeyDef(getTypedEnglishChar("Y"), "", latinAlts("Y", Collections.<String>emptyList())));
        }
        return Arrays.asList(row1, row2, row3);
    }

    // Turkish long-press letters. Digits stay on the numbers/symbols page.
    private static final Map<String, String> TURKISH_QWERTY_ALTS = new HashMap<>();
    static {
        TURKISH_QWERTY_ALTS.put("a", "â");
        TURKISH_QWERTY_ALTS.put("c", "ç");
        TURKISH_QWERTY_ALTS.put("g", "ğ");
        TURKISH_QWERTY_ALTS.put("i", "ı,î");
        TURKISH_QWERTY_ALTS.put("o", "ö");
        TURKISH_QWERTY_ALTS.put("s", "ş");
        TURKISH_QWERTY_ALTS.put("u", "ü,û");
    }
    private static final Map<String, String> TURKISH_Q_ALTS = new HashMap<>();
    static {
        TURKISH_Q_ALTS.put("a", "â");
        TURKISH_Q_ALTS.put("i", "î");
        TURKISH_Q_ALTS.put("u", "û");
    }

    /** A Turkish letter as typed now: with Shift, i → İ and ı → I. */
    private String turkishCase(String letter) {
        return (isShift || isCapsLock) ? letter.toUpperCase(TURKISH) : letter;
    }

    private KeyDef turkishKey(String letter, Map<String, String> altsMap) {
        List<String> alts = new ArrayList<>();
        String list = altsMap.get(letter);
        if (list != null) {
            for (String a : list.split(",")) alts.add(turkishCase(a));
        }
        // With Shift off, the capital is offered last (as on the English keys).
        if (!isShift && !isCapsLock) alts.add(letter.toUpperCase(TURKISH));
        return new KeyDef(turkishCase(letter), "", alts);
    }

    /** Turkish QWERTY, the Gboard default for Turkish: the English letters, with ç ğ ı ö ş ü on
     *  the long-press of c g i o s u. */
    private List<List<KeyDef>> buildTurkishQwertyRows() {
        List<KeyDef> row1 = new ArrayList<>();
        for (char c : "qwertyuiop".toCharArray()) row1.add(turkishKey(String.valueOf(c), TURKISH_QWERTY_ALTS));
        List<KeyDef> row2 = new ArrayList<>();
        for (char c : "asdfghjkl".toCharArray()) row2.add(turkishKey(String.valueOf(c), TURKISH_QWERTY_ALTS));
        List<KeyDef> row3 = new ArrayList<>();
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.35f));
        for (char c : "zxcvbnm".toCharArray()) row3.add(turkishKey(String.valueOf(c), TURKISH_QWERTY_ALTS));
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.35f));
        return Arrays.asList(row1, row2, row3);
    }

    /** Türkçe-Q as on Gboard: q w e r t y u ı o p ğ ü / a s d f g h j k l ş i / Shift, z x c v b
     *  n m ö ç, Backspace. */
    private List<List<KeyDef>> buildTurkishQRows() {
        List<KeyDef> row1 = new ArrayList<>();
        for (char c : "qwertyuıopğü".toCharArray()) row1.add(turkishKey(String.valueOf(c), TURKISH_Q_ALTS));
        List<KeyDef> row2 = new ArrayList<>();
        for (char c : "asdfghjklşi".toCharArray()) row2.add(turkishKey(String.valueOf(c), TURKISH_Q_ALTS));
        List<KeyDef> row3 = new ArrayList<>();
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.5f));
        for (char c : "zxcvbnmöç".toCharArray()) row3.add(turkishKey(String.valueOf(c), TURKISH_Q_ALTS));
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.5f));
        return Arrays.asList(row1, row2, row3);
    }

    /** Russian ЙЦУКЕН as on Gboard: 11 + 11 letters, then Shift, 9 letters and Backspace.
     *  ё is on е's long-press and ъ on ь's; the top row's long-press gives the digits. */
    // Ukrainian ЙЦУКЕН, as on Gboard: ї and є at the ends of the first two rows, ґ on г, the
    // apostrophe (п'ять) on ь. Digits stay on the numbers/symbols page.
    private List<List<KeyDef>> buildUkrainianRows() {
        boolean up = isShift || isCapsLock;
        List<KeyDef> row1 = new ArrayList<>();
        for (char c : "йцукенгшщзхї".toCharArray()) {
            String l = String.valueOf(c);
            List<String> alts = "г".equals(l)
                    ? Collections.singletonList(up ? "Ґ" : "ґ") : Collections.<String>emptyList();
            row1.add(new KeyDef(getTypedEnglishChar(l), "", alts));
        }
        List<KeyDef> row2 = new ArrayList<>();
        for (char c : "фівапролджє".toCharArray()) {
            row2.add(new KeyDef(getTypedEnglishChar(String.valueOf(c)), "", Collections.<String>emptyList()));
        }
        // The Ukrainian apostrophe (ʼ, U+02BC) is part of many words (мʼясо, пʼять, імʼя).
        row2.add(new KeyDef("\u02BC", "", Collections.singletonList("'")));
        List<KeyDef> row3 = new ArrayList<>();
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.25f));
        for (char c : "ячсмитьбюґ".toCharArray()) {
            String l = String.valueOf(c);
            row3.add(new KeyDef(getTypedEnglishChar(l), "", Collections.<String>emptyList()));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.25f));
        return Arrays.asList(row1, row2, row3);
    }

    private List<List<KeyDef>> buildRussianRows() {
        boolean up = isShift || isCapsLock;
        String top = "йцукенгшщзх";
        String digits = "1234567890";
        List<KeyDef> row1 = new ArrayList<>();
        for (int i = 0; i < top.length(); i++) {
            String l = String.valueOf(top.charAt(i));
            List<String> alts = new ArrayList<>();
            if ("е".equals(l)) alts.add(up ? "Ё" : "ё");
            if (i < digits.length()) alts.add(String.valueOf(digits.charAt(i)));
            row1.add(new KeyDef(getTypedEnglishChar(l), "", alts));
        }
        List<KeyDef> row2 = new ArrayList<>();
        for (char c : "фывапролджэ".toCharArray()) {
            row2.add(new KeyDef(getTypedEnglishChar(String.valueOf(c)), "", Collections.<String>emptyList()));
        }
        List<KeyDef> row3 = new ArrayList<>();
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.25f));
        for (char c : "ячсмитьбю".toCharArray()) {
            String l = String.valueOf(c);
            List<String> alts = "ь".equals(l)
                    ? Collections.singletonList(up ? "Ъ" : "ъ") : Collections.<String>emptyList();
            row3.add(new KeyDef(getTypedEnglishChar(l), "", alts));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.25f));
        return Arrays.asList(row1, row2, row3);
    }

    // German long-press letters as on Gboard (AOSP German more-keys); the digit of a top-row key
    // comes right after the umlaut on u and o, and first on the other top-row keys.
    private static final Map<String, String> GERMAN_ALTS = new HashMap<>();
    static {
        GERMAN_ALTS.put("a", "ä,â,à,á,æ,ã,å,ā");
        GERMAN_ALTS.put("e", "é,è,ê,ë,ė");
        GERMAN_ALTS.put("o", "ö,%,ô,ò,ó,õ,œ,ø,ō");
        GERMAN_ALTS.put("u", "ü,%,û,ù,ú,ū");
        GERMAN_ALTS.put("s", "ß,ś,š");
        GERMAN_ALTS.put("n", "ñ,ń");
    }

    private List<String> germanAlts(String letter, String digit) {
        boolean up = isShift || isCapsLock;
        List<String> out = new ArrayList<>();
        String list = GERMAN_ALTS.get(letter);
        boolean digitPlaced = digit == null || (list != null && list.contains("%"));
        if (!digitPlaced) out.add(digit);
        if (list != null) {
            for (String a : list.split(",")) {
                if ("%".equals(a)) { if (digit != null) out.add(digit); continue; }
                // ß has no one-letter capital in everyday use, so it stays ß with Shift on.
                out.add(up && !"ß".equals(a) ? a.toUpperCase(Locale.ROOT) : a);
            }
        }
        return out;
    }

    /** German QWERTZ as on Gboard: q w e r t z u i o p ü / a s d f g h j k l ö ä / Shift, y x c v
     *  b n m, Backspace. Shift and Backspace are wide so the 7 bottom letters keep the same width. */
    private List<List<KeyDef>> buildGermanRows() {
        String top = "qwertzuiopü";
        String digits = "1234567890";
        List<KeyDef> row1 = new ArrayList<>();
        for (int i = 0; i < top.length(); i++) {
            String l = String.valueOf(top.charAt(i));
            String d = i < digits.length() ? String.valueOf(digits.charAt(i)) : null;
            row1.add(new KeyDef(getTypedEnglishChar(l), "", germanAlts(l, d)));
        }
        List<KeyDef> row2 = new ArrayList<>();
        for (char c : "asdfghjklöä".toCharArray()) {
            String l = String.valueOf(c);
            row2.add(new KeyDef(getTypedEnglishChar(l), "", germanAlts(l, null)));
        }
        List<KeyDef> row3 = new ArrayList<>();
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 2f));
        for (char c : "yxcvbnm".toCharArray()) {
            String l = String.valueOf(c);
            row3.add(new KeyDef(getTypedEnglishChar(l), "", germanAlts(l, null)));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 2f));
        return Arrays.asList(row1, row2, row3);
    }

    /** French AZERTY, as used in France and Belgium: 10 + 10 letters, then w x c v b n and an
     *  apostrophe key (French needs it all the time: l', d', j', qu'). Digits on the top row's
     *  long-press by position; accents come from FRENCH_ALTS. */
    private List<List<KeyDef>> buildFrenchAzertyRows() {
        String top = "AZERTYUIOP";
        String digits = "1234567890";
        List<KeyDef> row1 = new ArrayList<>();
        for (int i = 0; i < top.length(); i++) {
            String l = String.valueOf(top.charAt(i));
            row1.add(new KeyDef(getTypedEnglishChar(l), "",
                    latinAlts(l, Collections.singletonList(String.valueOf(digits.charAt(i))))));
        }
        List<KeyDef> row2 = new ArrayList<>();
        for (char c : "QSDFGHJKLM".toCharArray()) {
            String l = String.valueOf(c);
            row2.add(new KeyDef(getTypedEnglishChar(l), "", latinAlts(l, Collections.<String>emptyList())));
        }
        List<KeyDef> row3 = new ArrayList<>();
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.2f));
        for (char c : "WXCVBN".toCharArray()) {
            String l = String.valueOf(c);
            row3.add(new KeyDef(getTypedEnglishChar(l), "", latinAlts(l, Collections.<String>emptyList())));
        }
        row3.add(new KeyDef("'", "", Arrays.asList("’", "\"")));
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.2f));
        return Arrays.asList(row1, row2, row3);
    }

    private List<List<KeyDef>> buildSymbolsRows() {

        boolean arabicOff = !prefs.getEnabledLanguages().contains(KeyboardPreferences.LANG_AR);
        final boolean hindiOn = isHindi || prefs.getEnabledLanguages().contains(KeyboardPreferences.LANG_HI);
        final boolean urduOn = isUrdu || prefs.getEnabledLanguages().contains(KeyboardPreferences.LANG_UR);
        final boolean farsiOn = isFarsi || prefs.getEnabledLanguages().contains(KeyboardPreferences.LANG_FA);
        final boolean banglaOn = isBangla || prefs.getEnabledLanguages().contains(KeyboardPreferences.LANG_BN);
        // Long-press digits follow the language being typed: ١٢٣ for Arabic, १२३ for Hindi, ۱۲۳ for
        // Urdu, ১২৩ for Bangla. A Latin language shows the digits of whichever of those is also
        // turned on.
        String localDigits = isArabic ? "١٢٣٤٥٦٧٨٩٠" : isHindi ? "१२३४५६७८९०" : (isUrdu || isFarsi) ? "۱۲۳۴۵۶۷۸۹۰"
                : isBangla ? "১২৩৪৫৬৭৮৯০"
                : !arabicOff ? "١٢٣٤٥٦٧٨٩٠" : hindiOn ? "१२३४५६७८९०" : urduOn ? "۱۲۳۴۵۶۷۸۹۰"
                : banglaOn ? "১২৩৪৫৬৭৮৯০" : farsiOn ? "۱۲۳۴۵۶۷۸۹۰" : null;
        List<KeyDef> row1 = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String d = String.valueOf("1234567890".charAt(i));
            if (localDigits == null) {
                row1.add(new KeyDef(d));
            } else if (isBangla && prefs.getBanglaLayout() >= 1) {
                // The Bangla BSTI layout types its own digits here too, with 123 small and on long-press.
                String l = String.valueOf(localDigits.charAt(i));
                row1.add(new KeyDef(l, d, Collections.singletonList(d)));
            } else {
                String l = String.valueOf(localDigits.charAt(i));
                row1.add(new KeyDef(d, l, Collections.singletonList(l)));
            }
        }
        // Arabic-only symbols (﷼, ؟) are offered only when Arabic is an enabled language.
        final boolean arabicEnabled = isArabic
                || prefs.getEnabledLanguages().contains(KeyboardPreferences.LANG_AR);
        // ؟ ، ؛ are shared by Arabic and Urdu; ﷼ stays Arabic-only.
        final boolean arabicScriptOn = arabicEnabled || urduOn || farsiOn;
        final boolean rtl = isRtlScript();
        final List<String> none = Collections.<String>emptyList();
        // Two pages laid out as on Gboard. The first keeps bkey's number row (local digits,
        // BSTI) and the language's own currency key; "=\<" opens the second page.
        if (symbolsPage2) {
            KeyDef cur = currencyKey(arabicEnabled || farsiOn, hindiOn, urduOn);
            List<String> money = secondPageMoney(cur.main);
            List<KeyDef> p1 = Arrays.asList(
                new KeyDef("~"), new KeyDef("`"), new KeyDef("|"), new KeyDef("•"), new KeyDef("√"),
                new KeyDef("π", "", Arrays.asList("Ω", "Π", "μ")),
                new KeyDef("÷"), new KeyDef("×"),
                new KeyDef("§", "", Collections.singletonList("¶")),
                new KeyDef("Δ"));
            List<KeyDef> p2 = Arrays.asList(
                new KeyDef(money.get(0)), new KeyDef(money.get(1)), new KeyDef(money.get(2)), new KeyDef(money.get(3)),
                new KeyDef("^", "", Arrays.asList("←", "↑", "↓", "→")),
                new KeyDef("°", "", Arrays.asList("′", "″")),
                new KeyDef("=", "", Arrays.asList("∞", "≠", "≈")),
                new KeyDef("{"), new KeyDef("}"), new KeyDef("\\"));
            // Gboard: the Arabic-script pages type the Arabic percent sign ٪, the others %.
            List<String> pct = new ArrayList<>();
            if (rtl) pct.add("%");
            else if (arabicScriptOn) pct.add("٪");
            pct.add("‰");
            List<KeyDef> p3 = Arrays.asList(
                new KeyDef(symbolsKeyLabel(), "", none, KeyType.SYMBOLS_PAGE, 1.35f),
                new KeyDef(rtl ? "٪" : "%", "", pct),
                new KeyDef("©"), new KeyDef("®"), new KeyDef("™"), new KeyDef("\u2713"),
                new KeyDef("["), new KeyDef("]"),
                new KeyDef("⌫", "", none, KeyType.BACKSPACE, 1.35f));
            return Arrays.asList(p1, p2, p3);
        }
        List<KeyDef> row2 = Arrays.asList(
            new KeyDef("@"),
            new KeyDef("#"),
            currencyKey(arabicEnabled || farsiOn, hindiOn, urduOn),
            new KeyDef("_"),
            new KeyDef("&"),
            new KeyDef("-", "", Arrays.asList("—", "–", "·")),
            new KeyDef("+", "", Collections.singletonList("±")),
            arabicScriptOn ? new KeyDef("(", "", Arrays.asList("[", "{", "\uFD3E", "<"))
                           : new KeyDef("(", "", Arrays.asList("[", "{", "<")),
            arabicScriptOn ? new KeyDef(")", "", Arrays.asList("]", "}", ">", "\uFD3F"))
                           : new KeyDef(")", "", Arrays.asList("]", "}", ">")),
            new KeyDef("/")
        );
        List<KeyDef> row3 = Arrays.asList(
            new KeyDef("=\\<", "", none, KeyType.SYMBOLS_PAGE, 1.35f),
            rtl ? new KeyDef("،", "", Arrays.asList(",", "*"))
                : arabicScriptOn ? new KeyDef("*", "", Collections.singletonList("،"))
                : new KeyDef("*"),
            new KeyDef("\"", "", Arrays.asList("„", "“", "”", "«", "»")),
            new KeyDef("'", "", Arrays.asList("‚", "‘", "’", "‹", "›")),
            new KeyDef(":"),
            rtl ? new KeyDef("؛", "", Collections.singletonList(";"))
                : arabicScriptOn ? new KeyDef(";", "", Collections.singletonList("؛"))
                : new KeyDef(";"),
            new KeyDef("!", "", Collections.singletonList("¡")),
            questionMarkKey(arabicScriptOn),
            new KeyDef("⌫", "", none, KeyType.BACKSPACE, 1.35f)
        );
        return Arrays.asList(row1, row2, row3);
    }

    private boolean spanishOn() {
        return KeyboardPreferences.LANG_ES.equals(currentLangCode)
                || prefs.getEnabledLanguages().contains(KeyboardPreferences.LANG_ES);
    }

    /**
     * The currency key: the typed language's own currency sign when it has one (₹ ৳ ₨ ₽ ₴ ₺ ₱ ﷼
     * zł Kč, € for German, Italian and Dutch), otherwise $. The other signs are on its long-press,
     * with those of the other languages turned on.
     */
    private KeyDef currencyKey(boolean arabicEnabled, boolean hindiOn, boolean urduOn) {
        String own = null;
        if (isHindi || KeyboardPreferences.LANG_EN_IN.equals(currentLangCode)) own = "₹";
        else if (isBangla) own = "৳";
        else if (isUrdu) own = "₨";
        else if (isRussian) own = "₽";
        else if (isUkrainian) own = "₴";
        else if (isTurkish) own = "₺";
        else if (isFarsi) own = "﷼";   // the Iranian rial
        else if (isArabic) own = "\uFDFC";   // the riyal, as on Gboard ($ on its long-press)
        else if (KeyboardPreferences.LANG_FIL.equals(currentLangCode)) own = "₱";
        else if (KeyboardPreferences.LANG_PL.equals(currentLangCode)) own = "zł";
        else if (KeyboardPreferences.LANG_CS.equals(currentLangCode)) own = "Kč";
        else if (isGerman || KeyboardPreferences.LANG_IT.equals(currentLangCode)
                || KeyboardPreferences.LANG_NL.equals(currentLangCode)) own = "€";

        List<String> alts = new ArrayList<>();
        if (own != null) alts.add("$");
        alts.add("€"); alts.add("£"); alts.add("¥");
        // Romanian: $ stays the key, as on Gboard; "lei" is in its long-press.
        if (KeyboardPreferences.LANG_RO.equals(currentLangCode)) alts.add("lei");
        if (hindiOn) alts.add("₹");
        if (urduOn) alts.add("₨");
        if (arabicEnabled) alts.add("﷼");
        if (own != null) alts.remove(own);
        List<String> unique = new ArrayList<>();
        for (String a : alts) if (!unique.contains(a)) unique.add(a);
        // No corner hint, as on Gboard: the other currencies are on its long-press.
        return new KeyDef(own != null ? own : "$", "", unique);
    }

    /**
     * The four currencies on the second symbols page, in Gboard's order for each language,
     * never repeating the first page's currency.
     */
    private List<String> secondPageMoney(String firstPage) {
        String[] g;
        if (isArabic || isFarsi) g = new String[]{"£", "¥", "$", "¢"};
        else if (isUrdu) g = new String[]{"£", "¢", "€", "₹"};
        else if ("$".equals(firstPage)) g = new String[]{"£", "¢", "€", "¥"};
        else if ("€".equals(firstPage)) g = new String[]{"£", "¥", "$", "¢"};
        else g = new String[]{"£", "€", "$", "¢"};
        List<String> out = new ArrayList<>(Arrays.asList(g));
        int i = out.indexOf(firstPage);
        if (i >= 0) {
            String repl = null;
            for (String c : new String[]{"€", "¥", "£", "¢", "$"}) if (!out.contains(c)) { repl = c; break; }
            out.set(i, repl);
        }
        return out;
    }

    /** "?" on the symbols page: the Arabic ؟ when Arabic is on, and the Spanish ¿ when Spanish is on. */
    private KeyDef questionMarkKey(boolean arabicEnabled) {
        boolean spanishOn = spanishOn();
        List<String> alts = new ArrayList<>();
        if (isRtlScript()) alts.add("?");
        else if (arabicEnabled) alts.add("؟");
        if (spanishOn) alts.add("¿");
        // No corner hint, as on Gboard: the other question marks are on its long-press.
        return new KeyDef(isRtlScript() ? "؟" : "?", "", alts);
    }

    /** The ?123 key in the language's own digits, for the languages that have them. */
    private String symbolsKeyLabel() {
        if (isArabic) return "؟١٢٣";
        if (isUrdu || isFarsi) return "؟۱۲۳";
        if (isHindi) return "?१२३";
        if (isBangla) return "?১২৩";
        return isRtlScript() ? "؟123" : "?123";
    }

    private List<KeyDef> buildBottomRow() {
        String symLabel = isSymbols ? (isArabic ? "أبجد" : (isHindi && prefs.getHindiLayout() == 1 ? "अआइ" : ((isUrdu || isFarsi) ? "ابپ"
                : (isBangla && prefs.getBanglaLayout() >= 1 ? "অআই" : (isRussian || isUkrainian) ? "АБВ" : "ABC"))))
                : symbolsKeyLabel();

        boolean showSwipeArrows = prefs.isSpaceSwipeLangEnabled() && languageEntryCount() >= 2;
        // Typing in two languages: one keyboard for both, named "EN • FR" as on Gboard.
        String partner = prefs.multilingualPartner(currentLangCode);
        String currentLangName = partner != null
                ? shortLangCode(currentLangCode) + " • " + shortLangCode(partner)
                : languageDisplayName(currentLangCode);
        // One language only: there is nothing to switch to, so the spacebar stays blank.
        boolean singleLanguage = prefs.getEnabledLanguages().size() < 2;
        String spaceLabel = singleLanguage ? ""
                : (showSwipeArrows ? ("‹  " + currentLangName + "  ›") : currentLangName);
        // The emoji key (or the globe key in its place) is exactly as wide as an English letter
        // key: a tenth of the row. The width it gives up goes to the ?123 key.
        float rowTotal = 1.25f + 1.0f + 4.7f + 1.0f + 1.35f;
        float emojiW = rowTotal / 10f;
        // Extra keys beside the space bar (Persian's half-space) have one fixed size, three
        // quarters of a letter key, and the space bar gives up exactly that width.
        int extraKeys = isFarsi ? 1 : 0;
        float extraW = emojiW * 0.75f;
        // The period key is a letter wide too, like the emoji key; the space bar takes the rest.
        float periodW = emojiW;
        float spaceW = 4.7f + (1.0f - periodW) - extraKeys * extraW;
        float symW = 1.25f + (1.0f - emojiW);
        List<KeyDef> bottom = new ArrayList<>(Arrays.asList(
            new KeyDef(symLabel, "", Collections.<String>emptyList(), KeyType.SYMBOLS, symW),

            languageKeyShown()
                ? new KeyDef("🌐", "", Collections.singletonList("😀"), KeyType.LANGUAGE, emojiW)
                : (emojiKeyHidden()
                    ? makeEmojiHostKey()
                    : new KeyDef("😀", "", Collections.<String>emptyList(), KeyType.EMOJI, emojiW)),
            new KeyDef(spaceLabel, "", Collections.<String>emptyList(), KeyType.SPACE, spaceW),
            // On the symbols pages the ? key is right there, so the period shows no ? of its own.
            new KeyDef(isHindi ? "।" : (isUrdu ? "۔" : (isBangla ? "।" : ".")), isSymbols ? "" : (isRtlScript() ? "؟" : "?"),
                    (isArabic || isFarsi) ? Arrays.asList("؟", "،", "!", "؛", ":", "…")
                            : isUrdu ? Arrays.asList("؟", "،", "!", "؛", ":", "…", ".")
                            : isBangla ? Arrays.asList("?", ".", ",", "!", ";", ":", "…", "।।")
                            : (isHindi ? Arrays.asList("?", ".", ",", "!", ";", ":", "…", "॥")
                            : KeyboardPreferences.LANG_ES.equals(currentLangCode)
                                    ? Arrays.asList("?", "¿", ",", "!", "¡", ";", ":", "…")
                                    : Arrays.asList("?", ",", "!", ";", ":", "…")),
                    KeyType.PERIOD, periodW),
            new KeyDef("↵", "", Collections.<String>emptyList(), KeyType.ENTER, 1.35f)
        ));
        // Second symbols page, as on Gboard: the comma and period keys give way to < and >
        // (« and » for Arabic script).
        if (isSymbols && symbolsPage2) {
            boolean rtlPage = isRtlScript();
            for (int i = 0; i < bottom.size(); i++) {
                KeyDef k = bottom.get(i);
                // Same kind of key as the period key, so they keep its colour and size.
                if (k.type == KeyType.PERIOD) {
                    bottom.set(i, new KeyDef(rtlPage ? "»" : ">", "", Collections.<String>emptyList(), KeyType.PERIOD, k.weight));
                } else if (k.emojiHost) {
                    bottom.set(i, new KeyDef(rtlPage ? "«" : "<", "", Collections.<String>emptyList(), KeyType.PERIOD, k.weight));
                }
            }
        }
        // Persian: a half-space key (zero-width non-joiner) next to the space bar, as on Gboard.
        // Its fixed width comes out of the space bar's, so the row keeps its total width.
        if (isFarsi) bottom.add(3, new KeyDef(ZWNJ, "", Collections.<String>emptyList(), KeyType.CHAR, extraW));
        return bottom;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        // The real keyboard window is never resized just by turning resize-drag mode on
        // or off: the live preview now lives entirely in its own separate floating popup
        // (see ResizePreviewOverlayView/resizePreviewPopup below), which can grow above
        // the keyboard's own bounds without this view -- or the real IME window behind
        // it -- changing size at all. This view's own height only ever changes once,
        // when commitResizePreview() applies the final chosen scale.
        // A little free space under the bottom row, so its lower edge stays clear of the
        // system's navigation-gesture zone (touches inside it never reach the keys).
        int totalHeight = (int) contentHeightForScale(keyboardScale) + Math.round(bottomSafeDp * density);
        setMeasuredDimension(w, totalHeight);
    }

    @Override
    public android.view.WindowInsets onApplyWindowInsets(android.view.WindowInsets insets) {
        try {
            float v = computeBottomSafeDp(insets);
            if (v >= 0f && Math.abs(v - bottomSafeDp) > 0.01f) {
                bottomSafeDp = v;
                requestLayout();
            }
        } catch (Exception e) {
            AppLogger.log("BlackBerryKeyboardView", "onApplyWindowInsets()", e);
        }
        return super.onApplyWindowInsets(insets);
    }

    /** Returns -1 when the system gives no usable numbers (keep the current value). */
    private float computeBottomSafeDp(android.view.WindowInsets insets) {
        if (insets == null || android.os.Build.VERSION.SDK_INT < 29) return -1f;
        float gesture, nav;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            gesture = insets.getInsets(android.view.WindowInsets.Type.systemGestures()).bottom;
            nav = insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
        } else {
            gesture = insets.getSystemGestureInsets().bottom;
            nav = insets.getStableInsetBottom();
        }
        float insideDp = Math.max(0f, gesture - nav) / density;
        gestureInsideDp = insideDp;
        if (insideDp <= 0f) return 0f; // no gesture zone reaching the keyboard: no extra space
        return Math.max(BOTTOM_SAFE_MIN_DP, Math.min(BOTTOM_SAFE_MAX_DP, insideDp * 0.35f));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (customBgActive) {
            maybeEnsureCustomBgBitmap(w, h);
        }
        computeKeyBounds(w);
    }

    // Turning the phone can resize this view before the new orientation is known, so the split
    // gap (wide in landscape, small in portrait) is laid out again once the change arrives.
    @Override
    protected void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        post(() -> {
            computeKeyBounds(getWidth());
            invalidate();
        });
    }

    private void computeKeyBounds(int w) {
        if (w <= 0) return;
        // Content is always anchored flush at the top of the view, at the committed
        // keyboardScale -- this view's own height always matches that scale exactly now
        // (see onMeasure()), since the resize-drag preview lives entirely in its own
        // separate floating popup and never grows this view itself.
        float contentTopOffset = 0f;
        float sugH = getSuggestionBarHeight();
        float keyH = getKeyRowHeight();
        float botH = getBottomRowHeight();

        float sugEdge = getBottomRowEdgeInsetPx(w);
        float menuW = 42f * density;
        menuButtonRect.set(sugEdge, contentTopOffset, sugEdge + menuW, contentTopOffset + sugH);
        // No voice typing in password fields: what is said would go to the speech service.
        voiceEnabled = prefs.isVoiceButtonEnabled() && !passwordFieldMode;
        if (voiceEnabled) {
            micButtonRect.set(w - sugEdge - menuW, contentTopOffset, w - sugEdge, contentTopOffset + sugH);
        } else {
            micButtonRect.setEmpty();
        }

        float sugStartX = sugEdge + menuW;
        layoutSuggestionStripBounds(w, sugEdge, menuW, sugStartX, contentTopOffset, sugH);

        boolean splitActive = isSplitKeyboardActive(w);
        tabletKeyGapX = splitActive ? 2.2f * density : 0f;
        tabletKeyGapY = splitActive ? 0.8f * density : 0f;
        splitDuplicateKeys.clear();

        // Landscape (a wide screen): a wide gap between the two halves. Portrait (an unfolded
        // phone held upright): only a small gap in the middle, as Gboard does there.
        // Decided from the keyboard's own width, not the reported orientation, so turning the
        // phone with the keyboard open changes the gap right away: upright, the keyboard is only
        // as wide as the screen's short side.
        int shortSidePx = Math.round(getResources().getConfiguration().smallestScreenWidthDp * density);
        boolean splitPortrait = splitActive && shortSidePx > 0 && w <= shortSidePx * 1.1f;
        float gapW = splitActive ? w * (splitPortrait ? 0.085f : 0.25f) : 0f;
        float edgeW = splitActive ? w * (splitPortrait ? 0.05f : 0.03f) : 0f;
        float halfW = (w - gapW - edgeW * 2f) / 2f;
        float leftStartX = edgeW;
        float rightStartX = edgeW + halfW + gapW;

        float topY = contentTopOffset + sugH + barKeyGapPx();
        for (int rIdx = 0; rIdx < rows.size(); rIdx++) {
            List<KeyDef> row = rows.get(rIdx);
            float rowH = (rIdx == rows.size() - 1) ? botH : keyH;
            if (rIdx == rows.size() - 1) topY += extraBottomRowGapPx();

            if (splitActive && rIdx != rows.size() - 1) {

                float indent = (rIdx == 1 && !isArabic && !isSymbols && row.size() == 9)
                        ? ENGLISH_ROW2_INDENT_KEYS * halfW / 5.5f : 0f;
                layoutSplitRow(row, topY, rowH, leftStartX + indent, halfW - indent, rightStartX, halfW - indent);
            } else {

                float rowEdge;
                if (splitActive) {
                    rowEdge = edgeW;
                } else if (isNumericFieldMode) {
                    rowEdge = 5f * density;
                } else {
                    rowEdge = SIDE_MARGIN_DP * density;
                }
                float availRowW = w - rowEdge * 2f;
                boolean bottomRowTablet = splitActive && rIdx == rows.size() - 1;
                float totalWeight = 0f;
                for (KeyDef k : row) totalWeight += bottomRowWeight(k, bottomRowTablet);
                float leftX = rowEdge;
                if (!splitActive && rIdx == 1 && !isArabic && !isSymbols && row.size() == 9) {

                    float pad = availRowW * ENGLISH_ROW2_INDENT_KEYS / (totalWeight + 2f * ENGLISH_ROW2_INDENT_KEYS);
                    leftX += pad;
                    availRowW -= 2f * pad;
                }
                for (KeyDef k : row) {
                    float kw = (bottomRowWeight(k, bottomRowTablet) / totalWeight) * availRowW;
                    k.rect.set(leftX, topY, leftX + kw, topY + rowH);
                    leftX += kw;
                }
            }
            topY += rowH;
        }
    }

    private static float bottomRowWeight(KeyDef k, boolean tablet) {
        if (!tablet) return k.weight;
        // if/else rather than a switch on the enum: javac 17 and 21 compile an enum switch
        // differently, which would stop F-Droid's build matching ours byte for byte.
        KeyType t = k.type;
        if (t == KeyType.SYMBOLS) return 1.05f;
        if (t == KeyType.EMOJI) return 0.80f;
        if (t == KeyType.LANGUAGE) return 0.80f;
        if (t == KeyType.SPACE) return 6.10f;
        if (t == KeyType.PERIOD) return 0.80f;
        if (t == KeyType.ENTER) return 1.10f;
        return k.weight;
    }

    public float getTabletKeyGapXPx(int widthPx) {
        return isSplitKeyboardActive(widthPx) ? 2.2f * density : 0f;
    }

    public float getTabletKeyGapYPx(int widthPx) {
        return isSplitKeyboardActive(widthPx) ? 0.8f * density : 0f;
    }

    private boolean isSplitKeyboardActive(int widthPx) {
        // smallestScreenWidthDp is the device's shorter axis, which stays the same
        // across rotation -- unlike a live widthPx check, which on a tall-and-narrow
        // screen (a regular phone, or a foldable's outer/cover screen) can exceed
        // 600dp in landscape simply because that's the screen's long dimension, not
        // because the device is actually tablet-sized. A real tablet (or a
        // foldable's inner screen when unfolded) stays >= 600dp either way.
        int mode = prefs.getSplitKeyboardMode();
        if (mode == 1) return true;
        if (mode == 2) return false;
        return getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    private static boolean isLatinDupLetter(KeyDef k) {
        return k.main != null && k.main.length() == 1 && Character.isLetter(k.main.charAt(0))
                && k.main.charAt(0) < 0x0600;
    }

    private void layoutSplitRow(List<KeyDef> row, float topY, float rowH, float leftStartX, float leftW, float rightStartX, float rightW) {
        float totalWeight = 0f;
        for (KeyDef k : row) totalWeight += k.weight;
        float half = totalWeight / 2f;
        int splitIndex = row.size();
        float running = 0f;
        for (int i = 0; i < row.size(); i++) {
            running += row.get(i).weight;
            if (running >= half) { splitIndex = i + 1; break; }
        }
        List<KeyDef> leftKeys = new ArrayList<>(row.subList(0, splitIndex));
        List<KeyDef> rightKeys = new ArrayList<>(row.subList(splitIndex, row.size()));

        KeyDef dupForRight = null;
        KeyDef dupForLeft = null;
        float lw0 = 0f, rw0 = 0f;
        for (KeyDef k : leftKeys) lw0 += k.weight;
        for (KeyDef k : rightKeys) rw0 += k.weight;
        boolean evenHalves = Math.abs(lw0 - rw0) < 0.01f;
        if (!leftKeys.isEmpty() && !(evenHalves && isLatinDupLetter(leftKeys.get(leftKeys.size() - 1)))) {
            KeyDef edge = leftKeys.get(leftKeys.size() - 1);
            if (edge.type == KeyType.CHAR && SPLIT_GAP_DUPLICATE_LETTERS.contains(edge.main)) {
                dupForRight = new KeyDef(edge.main, edge.sub, edge.alts, edge.type, edge.weight);
            }
        }
        if (!rightKeys.isEmpty() && !(evenHalves && isLatinDupLetter(rightKeys.get(0)))) {
            KeyDef edge = rightKeys.get(0);
            if (edge.type == KeyType.CHAR && SPLIT_GAP_DUPLICATE_LETTERS.contains(edge.main)) {
                dupForLeft = new KeyDef(edge.main, edge.sub, edge.alts, edge.type, edge.weight);
            }
        }
        if (dupForRight != null) rightKeys.add(0, dupForRight);
        if (dupForLeft != null) leftKeys.add(dupForLeft);

        float leftWeight = 0f;
        for (KeyDef k : leftKeys) leftWeight += k.weight;
        float rightWeight = 0f;
        for (KeyDef k : rightKeys) rightWeight += k.weight;

        float leftX = leftStartX;
        for (KeyDef k : leftKeys) {
            float kw = leftWeight > 0f ? (k.weight / leftWeight) * leftW : 0f;
            k.rect.set(leftX, topY, leftX + kw, topY + rowH);
            leftX += kw;
            if (k == dupForLeft) splitDuplicateKeys.add(k);
        }
        float rightX = rightStartX;
        for (KeyDef k : rightKeys) {
            float kw = rightWeight > 0f ? (k.weight / rightWeight) * rightW : 0f;
            k.rect.set(rightX, topY, rightX + kw, topY + rowH);
            rightX += kw;
            if (k == dupForRight) splitDuplicateKeys.add(k);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final long now = SystemClock.uptimeMillis();
        drawShellBackground(canvas, now);

        float baseLetterSp = isHindi && !isSymbols ? 21.0f : ((!isRtlScript() && !isSymbols) ? 23.0f : 22.5f);
        mainTextPaint.setTextSize(baseLetterSp * scaledDensity * keyFontScale);
        subTextPaint.setTextSize(10.5f * scaledDensity * Math.min(1.25f, keyFontScale));
        sugTextPaint.setTextSize(14.5f * scaledDensity * sugTextScale);
        sugPrimaryTextPaint.setTextSize(15.5f * scaledDensity * sugTextScale);

        float sugTop = 0f;
        float sugBottom = sugTop + getSuggestionBarHeight();
        boolean belkaStyle = keyboardStyle == KeyboardPreferences.STYLE_M3_BELKA_ROUNDED;
        if (belkaStyle) {
            // Subtle rounded top corners for M3 Belka without any exposed top margin bands.
            float rTop = 16f * density;
            belkaTopRadii[0] = rTop; belkaTopRadii[1] = rTop;
            belkaTopRadii[2] = rTop; belkaTopRadii[3] = rTop;
            belkaTopRadii[4] = 0f; belkaTopRadii[5] = 0f;
            belkaTopRadii[6] = 0f; belkaTopRadii[7] = 0f;
            drawRectA.set(0f, sugTop, getWidth(), sugBottom);
            iconScratchPath.reset();
            iconScratchPath.addRoundRect(drawRectA, belkaTopRadii, Path.Direction.CW);
            canvas.drawPath(iconScratchPath, sugBarPaint);
        } else {
            canvas.drawRect(0f, sugTop, getWidth(), sugBottom, sugBarPaint);
        }
        if (isNeoRgbLedTheme()) {
            // Live Neo RGB ambient sheen shared seamlessly across the suggestion/top toolbar.
            canvas.drawRect(0f, sugTop, getWidth(), sugBottom, rgbAmbientPaint);
            // Top Neo RGB LED edge (1.2dp crisp strip + subtle 2.5dp glow halo) matching the bottom divider.
            int prevTopAlpha = rgbStripPaint.getAlpha();
            rgbStripPaint.setAlpha(Math.round(prevTopAlpha * 0.24f));
            canvas.drawRect(0f, sugTop, getWidth(), sugTop + 2.5f * density, rgbStripPaint);
            rgbStripPaint.setAlpha(prevTopAlpha);
            canvas.drawRect(0f, sugTop, getWidth(), sugTop + 1.2f * density, rgbStripPaint);
        }

        if (belkaStyle && !isNeoRgbLedTheme()) {
            drawBelkaToolbarBadge(canvas, menuButtonRect, menuButtonPressed);
        } else if (menuButtonPressed) {
            if (isNeoRgbLedTheme()) {
                drawNeoToolbarButtonPress(canvas, menuButtonRect);
            } else {
                canvas.drawRect(menuButtonRect, sugFlashPaint);
            }
        }

        drawToolbarIcon(canvas, menuButtonRect);
        drawToolbarDivider(canvas, menuButtonRect.right, sugTop + 5f * density, sugBottom - 5f * density);

        if (voiceEnabled) {
            long vNow = now;
            boolean voiceFading = !voiceListening && vNow - voiceStopTime < VOICE_FADE_MS;
            if (belkaStyle && !isNeoRgbLedTheme() && !voiceListening && !voiceFading) {
                drawBelkaToolbarBadge(canvas, micButtonRect, micButtonPressed);
            } else if (micButtonPressed && !voiceListening && !voiceFading) {
                if (isNeoRgbLedTheme()) {
                    drawNeoToolbarButtonPress(canvas, micButtonRect);
                } else {
                    canvas.drawRect(micButtonRect, sugFlashPaint);
                }
            }
            if (voiceListening || voiceFading) {
                drawVoiceBars(canvas, micButtonRect, vNow);
                postInvalidateOnAnimation();
            }
            drawMicIcon(canvas, micButtonRect);
            drawToolbarDivider(canvas, micButtonRect.left, sugTop + 5f * density, sugBottom - 5f * density);
        }

        boolean isFlyingActive = (flyingWordText != null && (now - flyingStartTime) < FLY_OUTSIDE_DURATION_MS);

        if (!contextChips.isEmpty()) {
            drawContextChipsRow(canvas, sugTop, sugBottom);
        } else {
            for (int i = 0; i < 3; i++) {
                RectF r = suggestionRects[i];
                if (i < 2 && !toolbarIdleMode) {
                    drawToolbarDivider(canvas, r.right, sugTop + 5f * density, sugBottom - 5f * density);
                }

                String word = (!toolbarIdleMode && i < suggestions.size()) ? suggestions.get(i) : "";
                Paint paint = sugTextPaint;
                float textY = r.centerY() - (paint.descent() + paint.ascent()) / 2f;

                if (isFlyingActive && i == animatingSlotIndex) {
                    float prog = (float) (now - flyingStartTime) / (float) FLY_OUTSIDE_DURATION_MS;
                    int prevAlpha = paint.getAlpha();
                    paint.setAlpha((int) (Math.min(1f, 0.35f + prog * 2.2f) * 255f));
                    canvas.drawText(ellipsizeWord(word, r.width() - 10f * density, paint), r.centerX(), textY, paint);
                    paint.setAlpha(prevAlpha);
                } else if (i == undoSideSlot && !word.isEmpty()) {
                    int sideSave = canvas.save();
                    canvas.scale(0.9f, 0.9f, r.centerX(), r.centerY());
                    drawUndoChip(canvas, r, word, paint);
                    canvas.restoreToCount(sideSave);
                } else if (i == 1 && (middleIconType == 2 && shotThumb != null || middleIconType == 3
                        || middleIconType == 4) && !word.isEmpty()) {
                    long el = chipAppearStart < 0 ? CHIP_APPEAR_MS : now - chipAppearStart;
                    int chipSave = -1;
                    if (el >= 0 && el < CHIP_APPEAR_MS) {
                        float t = el / (float) CHIP_APPEAR_MS;
                        float ease = 1f - (1f - t) * (1f - t) * (1f - t);
                        float scale = 0.9f + 0.1f * ease;
                        chipSave = canvas.saveLayerAlpha(r.left, r.top - 10f * density, r.right, r.bottom + 10f * density,
                                Math.round(255f * Math.min(1f, t * 1.6f)));
                        canvas.translate(0f, (1f - ease) * 10f * density);
                        canvas.scale(scale, scale, r.centerX(), r.centerY());
                        postInvalidateOnAnimation();
                    } else {
                        chipAppearStart = -1L;
                    }
                    if (middleIconType == 2) drawScreenshotChip(canvas, r, word, paint);
                    else if (middleIconType == 4) drawClipTextChip(canvas, r, word, paint);
                    else drawTextChip(canvas, r, word, paint);
                    if (chipSave >= 0) canvas.restoreToCount(chipSave);
                } else if (i == 1 && middleIconType == 5 && !word.isEmpty()) {
                    drawUndoChip(canvas, r, word, paint);
                } else if (i == 1 && middleIconType != 0 && !word.isEmpty()) {

                    float iconW = 18f * density;
                    float gap = 6f * density;
                    String shown = ellipsizeWord(word, r.width() - 14f * density - iconW - gap, paint);
                    float textW = paint.measureText(shown);
                    float startX = r.centerX() - (iconW + gap + textW) / 2f;
                    drawRectB.set(startX, r.top, startX + iconW, r.bottom);
                    if (middleIconType == 2) drawImageIcon(canvas, drawRectB); else drawClipboardMenuIcon(canvas, drawRectB);
                    Paint.Align prevAlign = paint.getTextAlign();
                    paint.setTextAlign(Paint.Align.LEFT);
                    canvas.drawText(shown, startX + iconW + gap, textY, paint);
                    paint.setTextAlign(prevAlign);
                } else {
                    if (isNeoRgbLedTheme() && i == 1 && !word.isEmpty()) {
                        drawNeoPrimarySuggestionAccent(canvas, r);
                    }
                    canvas.drawText(ellipsizeWord(word, r.width() - 10f * density, paint), r.centerX(), textY, paint);
                }
            }
        }
        if (!fontBadgeRect.isEmpty() && !activeFontBadge.isEmpty()) {
            drawActiveFontBadge(canvas);
        }

        if (isNeoRgbLedTheme()) {
            // Sleek 2dp flowing Neo LED divider + soft low-alpha glow halo below the suggestion bar.
            int prevStripAlpha = rgbStripPaint.getAlpha();
            rgbStripPaint.setAlpha(Math.round(prevStripAlpha * 0.24f));
            canvas.drawRect(0f, sugBottom - 2.5f * density, getWidth(), sugBottom + 2.5f * density, rgbStripPaint);
            rgbStripPaint.setAlpha(prevStripAlpha);
            canvas.drawRect(0f, sugBottom - 1f * density, getWidth(), sugBottom + 1f * density, rgbStripPaint);
        } else {
            // The line under the suggestion bar is a touch softer than the theme's line color.
            int fretAlpha = fretLinePaint.getAlpha();
            fretLinePaint.setAlpha(Math.round(fretAlpha * 0.4f));
            canvas.drawLine(0f, sugBottom, getWidth(), sugBottom, fretLinePaint);
            fretLinePaint.setAlpha(fretAlpha);
        }

        if (fxTurboRgbEnabled && !isNeoRgbLedTheme() && !isBatteryPaused(now)) {
            turboRgbEngine.step(now);
        }

        drawMusicSyncOverlay(canvas, sugBottom, now);
        drawKeyRows(canvas, now);
        drawTurboNonNeoEdgeGlow(canvas, sugBottom);
        if (bounceKey != null && now - bounceStartTime < KEY_BOUNCE_MS) {
            postInvalidateOnAnimation();
        } else {
            bounceKey = null;
        }

        for (KeyDef dup : splitDuplicateKeys) {
            boolean dupPressed = (dup == visualPressedKey && !isDragging);
            Paint dupBg = dupPressed ? keyPressedPaint : keyBgPaint;
            drawStyledKeyCell(canvas, dup, dupBg);
            if (isNeoRgbLedTheme()) {
                drawRgbKeyRim(canvas, dup, dupPressed, false, now);
            }
            float prevSize = mainTextPaint.getTextSize();
            String displayLabel = hindiDisplay(dup.main);
            if (!isArabic && !isHindi && !isUrdu && !isFarsi && !isBangla && !isRussian && !isUkrainian && !isSymbols && prefs.isAlwaysShowUppercaseKeycapsEn()) {
                displayLabel = dup.main.toUpperCase(isTurkish ? TURKISH : Locale.ROOT);
            }
            float textY = dup.rect.centerY() - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f + 1.5f * density;
            if (dup.type == KeyType.CHAR) textY = fitLabelInKey(dup, displayLabel, textY);
            canvas.drawText(displayLabel, dup.rect.centerX(), textY, mainTextPaint);
            mainTextPaint.setTextSize(prevSize);
        }

        if (isNeoRgbLedTheme()) {
            drawNeoTapWaveRings(canvas, sugBottom, now);
            drawNeoSwipeTrail(canvas, now);
        } else if (glideTrailActive || trailCount >= 2) {
            drawAccentGlideTrail(canvas, now);
        }

        // Custom Particle Tap FX Studio overlay (sleeps automatically when activeCount == 0).
        if (particleFxEngine.getActiveCount() > 0) {
            float dtSec = (fxLastParticleTimeMs == 0L || now < fxLastParticleTimeMs)
                    ? 0.016f
                    : (now - fxLastParticleTimeMs) / 1000f;
            fxLastParticleTimeMs = now;
            boolean moreParticles = particleFxEngine.step(dtSec, density);
            particleFxEngine.draw(canvas, fxParticleFillPaint, fxParticleStrokePaint, density);
            if (moreParticles) {
                postInvalidateOnAnimation();
            } else {
                fxLastParticleTimeMs = 0L;
            }
        } else {
            fxLastParticleTimeMs = 0L;
        }

        if (activePreviewKey != null) {
            drawKeyPreviewBubble(canvas, activePreviewKey);
        }

        if (isLongPressPopupVisible && !longPressOptions.isEmpty()) {
            drawLongPressPopupMenu(canvas);
        }

        drawDeleteTagAnimation(canvas, now);

        if (isFlyingActive && (topOverlayPopup == null || !topOverlayPopup.isShowing())) {
            float progress = (float) (now - flyingStartTime) / (float) FLY_OUTSIDE_DURATION_MS;
            float startYCanvas = sugTop + getSuggestionBarHeight() * 0.62f;
            drawGhostFlyingWord(canvas, flyingWordText, flyingWordCenterX, startYCanvas, progress);
            postInvalidateOnAnimation();
        } else if (!isFlyingActive && flyingWordText != null) {
            flyingWordText = null;
            animatingSlotIndex = -1;
        }

        if (fxTurboRgbEnabled && !isNeoRgbLedTheme() && turboRgbEngine.isActive() && !isBatteryPaused(now)) {
            postInvalidateOnAnimation();
        }

        if (isNeoRgbLedTheme()) {
            scheduleNextRgbFrame();
        }

        // The resize-drag preview (scrim/boundary/Reset/handle/Done) is no longer drawn
        // here at all -- it is drawn by the separate ResizePreviewOverlayView riding in
        // its own popup window above this one, so this view's own onDraw has nothing
        // left to do for resize-drag mode.
    }

    // ---- The keys, drawn every frame or kept as a ready picture ------------------------------
    // Every key press redraws the view, but only the pressed (or bouncing) key looks different.
    // So the keys in their resting state are drawn once into a picture of the key area and that
    // picture is shown on each frame; only the keys that changed are drawn on top, in their usual
    // way. The picture is drawn again whenever anything that shows on the keys changes (layout,
    // Shift, language, theme, style, sizes, the Enter icon, the emoji key...), which is checked
    // by a fingerprint of all of it. While the space bar's language-name slide runs, or if the
    // picture can't be made, the keys are simply drawn as before.
    private android.graphics.Bitmap keyLayer;
    private int keyLayerTop;
    private long keyLayerSig;
    private boolean keyLayerFailed;
    // The hint text's size and alignment as each key saw them while the picture was drawn, so a
    // key drawn again on top gets exactly the same hint (the space bar changes them mid-loop).
    private final java.util.IdentityHashMap<KeyDef, float[]> keyLayerSubState = new java.util.IdentityHashMap<>();

    private void drawKeyRows(Canvas canvas, long now) {
        KeyDef pressed = (visualPressedKey != null && !isDragging && keyIsInRows(visualPressedKey)) ? visualPressedKey : null;
        KeyDef bouncing = (bounceKey != null && now - bounceStartTime < KEY_BOUNCE_MS && keyIsInRows(bounceKey)) ? bounceKey : null;
        boolean slide = langSlideOld != null && now - langSlideStart >= 0 && now - langSlideStart < LANG_SLIDE_MS;
        boolean liveFxBypass = fxLiquidGlassKeysEnabled || fxGyroParallaxEnabled || fxMusicAnimating;
        if (slide || liveFxBypass || keyLayerFailed || rows.isEmpty() || getWidth() <= 0 || getHeight() <= 0 || !ensureKeyLayer(now)) {
            drawKeyRowsDirect(canvas, now, false);
            if (isNeoRgbLedTheme()) drawRgbKeyOverlay(canvas, now, pressed, bouncing);
            drawFretLines(canvas);
            drawKeyWords(canvas);
            return;
        }
        int save = canvas.save();
        if (pressed != null) clipOut(canvas, pressed.rect);
        if (bouncing != null && bouncing != pressed) clipOut(canvas, bouncing.rect);
        canvas.drawBitmap(keyLayer, 0f, keyLayerTop, null);
        canvas.restoreToCount(save);
        if (pressed != null) drawKeyAgain(canvas, pressed, now);
        if (bouncing != null && bouncing != pressed) drawKeyAgain(canvas, bouncing, now);
        if (isNeoRgbLedTheme()) drawRgbKeyOverlay(canvas, now, pressed, bouncing);
        drawFretLines(canvas);
        drawKeyWords(canvas);
    }

    private void drawRgbKeyOverlay(Canvas canvas, long now, KeyDef pressed, KeyDef bouncing) {
        // Expire finished tap waves up front so neighbor key illumination only checks active fronts.
        float speedFactor = rgbLedSpeed / 100f;
        float durationMs = TAP_WAVE_BASE_MS / speedFactor;
        float maxR = Math.max(getWidth(), getHeight()) * 0.42f;
        float band = 26f * density;
        boolean anyWave = false;
        for (int i = 0; i < MAX_TAP_WAVES; i++) {
            TapWave w = tapWaves[i];
            if (w == null || !w.active) continue;
            long el = now - w.startTimeMs;
            if (el < 0L || el >= durationMs) {
                w.active = false;
            } else {
                anyWave = true;
            }
        }

        for (int rIdx = 0; rIdx < rows.size(); rIdx++) {
            List<KeyDef> row = rows.get(rIdx);
            for (int kIdx = 0; kIdx < row.size(); kIdx++) {
                KeyDef k = row.get(kIdx);
                if (k == pressed || k == bouncing) continue;
                drawRgbKeyRim(canvas, k, false, false, now);
                if (anyWave) {
                    drawNeighborWaveBoost(canvas, k, now, durationMs, maxR, band);
                }
            }
        }
        // Draw reactive glowing keys last so their neon aura sits cleanly above adjacent edges.
        if (bouncing != null && bouncing != pressed) {
            drawRgbKeyRim(canvas, bouncing, false, true, now);
        }
        if (pressed != null) {
            drawRgbKeyRim(canvas, pressed, true, pressed == bouncing, now);
        }
    }

    /** Briefly illuminates neighboring key rims as an expanding TapWave front sweeps across them. */
    private void drawNeighborWaveBoost(Canvas canvas, KeyDef key, long now,
                                       float durationMs, float maxR, float band) {
        float kx = key.rect.centerX();
        float ky = key.rect.centerY();
        float bestBoost = 0f;
        int bestColor = NEO_RGB_ENTER;
        for (int i = 0; i < MAX_TAP_WAVES; i++) {
            TapWave w = tapWaves[i];
            if (w == null || !w.active) continue;
            float t = (now - w.startTimeMs) / durationMs;
            float inv = 1f - t;
            float ease = 1f - inv * inv * inv;
            float curR = 10f * density + ease * maxR;
            float dx = kx - w.cx;
            float dy = ky - w.cy;
            float dist = (float) Math.hypot(dx, dy);
            float diff = Math.abs(dist - curR);
            if (diff < band) {
                float fade = (1f - t) * (1f - t * 0.35f);
                float boost = (1f - diff / band) * fade;
                if (boost > bestBoost) {
                    bestBoost = boost;
                    bestColor = w.color;
                }
            }
        }
        if (bestBoost <= 0.04f) return;
        float radius = computeRgbKeyShape(key, false, rgbKeyRect);
        rgbNeighborPaint.setColor(bestColor);
        rgbNeighborPaint.setStrokeWidth(3.4f * density);
        rgbNeighborPaint.setAlpha(scaleRgbAlpha(Math.min(255, Math.round(95f * bestBoost))));
        canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbNeighborPaint);
        rgbNeighborPaint.setStrokeWidth(1.55f * density);
        rgbNeighborPaint.setAlpha(scaleRgbAlpha(Math.min(255, Math.round(235f * bestBoost))));
        canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbNeighborPaint);
    }

    /** Draws a toolbar separator using the live Neo RGB spectrum stroke when Neo RGB LED is active. */
    private void drawToolbarDivider(Canvas canvas, float x, float top, float bottom) {
        if (isNeoRgbLedTheme()) {
            float prevW = rgbStrokePaint.getStrokeWidth();
            int prevAlpha = rgbStrokePaint.getAlpha();
            rgbStrokePaint.setStrokeWidth(1.0f * density);
            rgbStrokePaint.setAlpha(Math.max(scaleRgbAlpha(75), Math.min(scaleRgbAlpha(170), Math.round(prevAlpha * 0.68f))));
            canvas.drawLine(x, top, x, bottom, rgbStrokePaint);
            rgbStrokePaint.setStrokeWidth(prevW);
            rgbStrokePaint.setAlpha(prevAlpha);
        } else {
            canvas.drawLine(x, top, x, bottom, keyDividerPaint);
        }
    }

    /** Draws a reactive Neo RGB pressed pill fill and glowing rim on the menu or mic toolbar button. */
    private void drawNeoToolbarButtonPress(Canvas canvas, RectF rect) {
        float insetX = 4.0f * density;
        float insetY = 5.0f * density;
        rgbKeyRect.set(rect.left + insetX, rect.top + insetY, rect.right - insetX, rect.bottom - insetY);
        float radius = rgbKeyRect.height() / 2f;
        canvas.drawRoundRect(rgbKeyRect, radius, radius, sugFlashPaint);

        float prevGlowW = rgbGlowPaint.getStrokeWidth();
        int prevGlowA = rgbGlowPaint.getAlpha();
        float prevStrokeW = rgbStrokePaint.getStrokeWidth();
        int prevStrokeA = rgbStrokePaint.getAlpha();

        rgbGlowPaint.setStrokeWidth(4.0f * density);
        rgbGlowPaint.setAlpha(Math.min(scaleRgbAlpha(220), Math.round(prevGlowA * 1.8f + scaleRgbAlpha(42))));
        canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbGlowPaint);

        rgbStrokePaint.setStrokeWidth(1.45f * density);
        rgbStrokePaint.setAlpha(scaleRgbAlpha(245));
        canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbStrokePaint);

        rgbGlowPaint.setStrokeWidth(prevGlowW);
        rgbGlowPaint.setAlpha(prevGlowA);
        rgbStrokePaint.setStrokeWidth(prevStrokeW);
        rgbStrokePaint.setAlpha(prevStrokeA);
    }

    /** Subtle live Neo RGB pill backdrop + bottom neon accent underline for the center primary suggestion. */
    private void drawNeoPrimarySuggestionAccent(Canvas canvas, RectF slot) {
        float insetX = 6.0f * density;
        float insetY = 5.0f * density;
        rgbKeyRect.set(slot.left + insetX, slot.top + insetY, slot.right - insetX, slot.bottom - insetY);
        float radius = 9.0f * density;

        int prevFillA = sugCenterHighlightPaint.getAlpha();
        sugCenterHighlightPaint.setAlpha(135);
        canvas.drawRoundRect(rgbKeyRect, radius, radius, sugCenterHighlightPaint);
        sugCenterHighlightPaint.setAlpha(prevFillA);

        float prevGlowW = rgbGlowPaint.getStrokeWidth();
        int prevGlowA = rgbGlowPaint.getAlpha();
        float prevStrokeW = rgbStrokePaint.getStrokeWidth();
        int prevStrokeA = rgbStrokePaint.getAlpha();

        // Very subtle neon pill outline + crisp bottom accent bar so primary suggestion stands out cleanly.
        rgbStrokePaint.setStrokeWidth(0.95f * density);
        rgbStrokePaint.setAlpha(Math.max(scaleRgbAlpha(48), Math.round(prevStrokeA * 0.42f)));
        canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbStrokePaint);

        float lineHalf = Math.min(rgbKeyRect.width() * 0.28f, 24f * density);
        float lineY = rgbKeyRect.bottom - 0.8f * density;
        rgbGlowPaint.setStrokeWidth(3.2f * density);
        rgbGlowPaint.setAlpha(Math.min(scaleRgbAlpha(130), Math.round(prevGlowA * 1.25f + scaleRgbAlpha(16))));
        canvas.drawLine(slot.centerX() - lineHalf, lineY, slot.centerX() + lineHalf, lineY, rgbGlowPaint);

        rgbStrokePaint.setStrokeWidth(1.5f * density);
        rgbStrokePaint.setAlpha(Math.max(scaleRgbAlpha(125), Math.min(scaleRgbAlpha(235), prevStrokeA)));
        canvas.drawLine(slot.centerX() - lineHalf, lineY, slot.centerX() + lineHalf, lineY, rgbStrokePaint);

        rgbGlowPaint.setStrokeWidth(prevGlowW);
        rgbGlowPaint.setAlpha(prevGlowA);
        rgbStrokePaint.setStrokeWidth(prevStrokeW);
        rgbStrokePaint.setAlpha(prevStrokeA);
    }

    /** Draws clipped expanding Neo RGB ripple rings and localized impact flashes across keys and suggestion bar. */
    private void drawNeoTapWaveRings(Canvas canvas, float sugBottom, long now) {
        if (!hasActiveTapWaves()) return;
        float speedFactor = rgbLedSpeed / 100f;
        float durationMs = TAP_WAVE_BASE_MS / speedFactor;
        float maxR = Math.max(getWidth(), getHeight()) * 0.42f;
        int save = canvas.save();
        canvas.clipRect(0f, 0f, getWidth(), getHeight());
        for (int i = 0; i < MAX_TAP_WAVES; i++) {
            TapWave w = tapWaves[i];
            if (w == null || !w.active) continue;
            float el = now - w.startTimeMs;
            if (el < 0f || el >= durationMs) {
                w.active = false;
                continue;
            }
            float t = el / durationMs;
            float inv = 1f - t;
            float ease = 1f - inv * inv * inv;
            float curR = 10f * density + ease * maxR;
            float fade = (1f - t) * (1f - t * 0.35f);

            // Brief soft localized flash on impact (first 38% of ripple duration).
            if (t < 0.38f) {
                float flashFade = 1f - (t / 0.38f);
                rgbTapFillPaint.setColor(w.color);
                rgbTapFillPaint.setAlpha(scaleRgbAlpha(Math.round(52f * flashFade * flashFade)));
                canvas.drawCircle(w.cx, w.cy, 22f * density + ease * 18f * density, rgbTapFillPaint);
            }

            // Soft outer neon glow ring (hardware-accelerated, zero BlurMaskFilter).
            rgbTapGlowPaint.setColor(w.color);
            rgbTapGlowPaint.setStrokeWidth(8.5f * density);
            rgbTapGlowPaint.setAlpha(scaleRgbAlpha(Math.round(76f * fade)));
            canvas.drawCircle(w.cx, w.cy, curR, rgbTapGlowPaint);

            // Crisp sharp inner neon wave ring.
            rgbTapRingPaint.setColor(w.color);
            rgbTapRingPaint.setStrokeWidth(2.0f * density);
            rgbTapRingPaint.setAlpha(scaleRgbAlpha(Math.round(235f * fade)));
            canvas.drawCircle(w.cx, w.cy, curR, rgbTapRingPaint);
        }
        canvas.restoreToCount(save);
    }

    private void layoutSuggestionStripBounds(int w) {
        float sugEdge = getBottomRowEdgeInsetPx(w);
        float sugH = getSuggestionBarHeight();
        float menuW = 42f * density;
        float sugStartX = sugEdge + menuW;
        layoutSuggestionStripBounds(w, sugEdge, menuW, sugStartX, 0f, sugH);
    }

    private void layoutSuggestionStripBounds(int w, float sugEdge, float menuW,
                                             float sugStartX, float contentTopOffset, float sugH) {
        float rightEdge = w - sugEdge - (voiceEnabled ? menuW : 0f);
        float badgeW = 0f;
        if (!activeFontBadge.isEmpty()) {
            String badgeLabel = activeFontBadge + " ✕";
            float prevSz = sugTextPaint.getTextSize();
            sugTextPaint.setTextSize(11.5f * scaledDensity);
            float measured = sugTextPaint.measureText(badgeLabel) + 16f * density;
            sugTextPaint.setTextSize(prevSz);
            badgeW = Math.min(92f * density, Math.max(54f * density, measured));
            float badgeTop = contentTopOffset + 6f * density;
            float badgeBot = contentTopOffset + sugH - 6f * density;
            fontBadgeRect.set(rightEdge - badgeW - 4f * density, badgeTop, rightEdge - 2f * density, badgeBot);
            rightEdge -= (badgeW + 6f * density);
        } else {
            fontBadgeRect.setEmpty();
        }

        float remW = Math.max(0f, rightEdge - sugStartX);
        float thirdW = remW / 3f;
        for (int i = 0; i < 3; i++) {
            suggestionRects[i].set(sugStartX + i * thirdW, contentTopOffset,
                    sugStartX + (i + 1) * thirdW, contentTopOffset + sugH);
        }

        contextChipRects.clear();
        if (!contextChips.isEmpty() && remW > 20f * density) {
            int n = contextChips.size();
            float gap = 4f * density;
            float padSide = 4f * density;
            float avail = Math.max(10f * density, remW - padSide * 2f - gap * (n - 1));
            float chipW = avail / n;
            float top = contentTopOffset + 6f * density;
            float bot = contentTopOffset + sugH - 6f * density;
            float x = sugStartX + padSide;
            for (int i = 0; i < n; i++) {
                contextChipRects.add(new RectF(x, top, x + chipW, bot));
                x += chipW + gap;
            }
        }
    }

    private void drawContextChipsRow(Canvas canvas, float sugTop, float sugBottom) {
        float prevSize = sugTextPaint.getTextSize();
        float chipTextSp = contextChips.size() >= 6 ? 12.0f : 12.8f;
        sugTextPaint.setTextSize(chipTextSp * scaledDensity);
        float radius = 10f * density;
        for (int i = 0; i < contextChips.size() && i < contextChipRects.size(); i++) {
            RectF r = contextChipRects.get(i);
            String label = contextChips.get(i);
            drawChipPillFrame(canvas, r, radius);
            if (i == touchedContextChipIndex) {
                canvas.drawRoundRect(r, radius, radius, sugFlashPaint);
            }
            String shown = ellipsizeWord(label, Math.max(8f * density, r.width() - 8f * density), sugTextPaint);
            float ty = r.centerY() - (sugTextPaint.descent() + sugTextPaint.ascent()) / 2f;
            canvas.drawText(shown, r.centerX(), ty, sugTextPaint);
        }
        sugTextPaint.setTextSize(prevSize);
    }

    private void drawActiveFontBadge(Canvas canvas) {
        float radius = 10f * density;
        drawChipPillFrame(canvas, fontBadgeRect, radius);
        if (fontBadgePressed) {
            canvas.drawRoundRect(fontBadgeRect, radius, radius, sugFlashPaint);
        }
        float prevSize = sugTextPaint.getTextSize();
        sugTextPaint.setTextSize(11.2f * scaledDensity);
        String label = activeFontBadge + " ✕";
        String shown = ellipsizeWord(label, Math.max(8f * density, fontBadgeRect.width() - 8f * density), sugTextPaint);
        float ty = fontBadgeRect.centerY() - (sugTextPaint.descent() + sugTextPaint.ascent()) / 2f;
        canvas.drawText(shown, fontBadgeRect.centerX(), ty, sugTextPaint);
        sugTextPaint.setTextSize(prevSize);
    }

    private boolean isGlideModeEligible() {
        return prefs.isGlideTypingEnabled()
                && !isSymbols
                && !isNumericFieldMode
                && !isArabic
                && !isHindi
                && !isUrdu
                && !isFarsi
                && !isRussian
                && !isUkrainian
                && !isBangla;
    }

    private Map<Character, BkeyGlideDecoder.KeyPoint> buildGlideKeyLayout() {
        Map<Character, BkeyGlideDecoder.KeyPoint> layout = new HashMap<>(40);
        for (List<KeyDef> row : rows) {
            for (KeyDef k : row) {
                if (k.type != KeyType.CHAR || k.main == null || k.main.isEmpty()) continue;
                String low = k.main.toLowerCase(isTurkish ? TURKISH : Locale.ROOT);
                if (low.length() == 1) {
                    char ch = low.charAt(0);
                    if (!layout.containsKey(ch) && !k.rect.isEmpty()) {
                        layout.put(ch, new BkeyGlideDecoder.KeyPoint(ch, k.rect.centerX(), k.rect.centerY()));
                    }
                }
            }
        }
        return layout;
    }

    private void drawAccentGlideTrail(Canvas canvas, long now) {
        if (trailCount < 2) return;
        float durationMs = TRAIL_BASE_MS;
        int newestIdx = (trailHead - 1 + MAX_TRAIL_PTS) % MAX_TRAIL_PTS;
        long newestAge = now - trailTime[newestIdx];
        if (newestAge < 0L || newestAge >= durationMs) {
            trailCount = 0;
            glideTrailActive = false;
            return;
        }
        int accentCol = enterCustom ? enterFillPaint.getColor() : Color.parseColor("#3B82F6");
        accentTrailGlowPaint.setStyle(Paint.Style.STROKE);
        accentTrailGlowPaint.setStrokeJoin(Paint.Join.ROUND);
        accentTrailGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        accentTrailGlowPaint.setColor(accentCol);

        accentTrailCorePaint.setStyle(Paint.Style.STROKE);
        accentTrailCorePaint.setStrokeJoin(Paint.Join.ROUND);
        accentTrailCorePaint.setStrokeCap(Paint.Cap.ROUND);
        accentTrailCorePaint.setColor(Color.WHITE);

        int save = canvas.save();
        canvas.clipRect(0f, 0f, getWidth(), getHeight());
        int startPos = (trailHead - trailCount + MAX_TRAIL_PTS) % MAX_TRAIL_PTS;
        int segCount = trailCount - 1;
        for (int i = 1; i < trailCount; i++) {
            int i0 = (startPos + i - 1) % MAX_TRAIL_PTS;
            int i1 = (startPos + i) % MAX_TRAIL_PTS;
            long dtSeg = trailTime[i1] - trailTime[i0];
            if (dtSeg < 0L || dtSeg > 140L) continue;
            long age = now - trailTime[i1];
            if (age < 0L || age >= durationMs) continue;
            float ageFade = 1f - (age / durationMs);
            float taper = i / (float) segCount;
            float life = taper * ageFade;
            if (life <= 0.02f) continue;

            float x0 = trailX[i0], y0 = trailY[i0];
            float x1 = trailX[i1], y1 = trailY[i1];
            accentTrailGlowPaint.setStrokeWidth((1.5f + 5.0f * life) * density);
            accentTrailGlowPaint.setAlpha(Math.round(135f * life));
            canvas.drawLine(x0, y0, x1, y1, accentTrailGlowPaint);

            accentTrailCorePaint.setStrokeWidth((0.6f + 1.7f * life) * density);
            accentTrailCorePaint.setAlpha(Math.round(210f * life));
            canvas.drawLine(x0, y0, x1, y1, accentTrailCorePaint);
        }
        canvas.restoreToCount(save);
        postInvalidateOnAnimation();
    }

    /** Draws a tapering hardware-accelerated Neo RGB beam along recent drag/swipe touch points (zero allocs). */
    private void drawNeoSwipeTrail(Canvas canvas, long now) {
        if ((!rgbSwipeTrailEnabled && !glideTrailActive) || trailCount < 2) return;
        float speedFactor = rgbLedSpeed / 100f;
        float durationMs = TRAIL_BASE_MS / speedFactor;
        int newestIdx = (trailHead - 1 + MAX_TRAIL_PTS) % MAX_TRAIL_PTS;
        long newestAge = now - trailTime[newestIdx];
        if (newestAge < 0L || newestAge >= durationMs) {
            trailCount = 0;
            glideTrailActive = false;
            return;
        }
        int save = canvas.save();
        canvas.clipRect(0f, 0f, getWidth(), getHeight());
        int startPos = (trailHead - trailCount + MAX_TRAIL_PTS) % MAX_TRAIL_PTS;
        int segCount = trailCount - 1;
        for (int i = 1; i < trailCount; i++) {
            int i0 = (startPos + i - 1) % MAX_TRAIL_PTS;
            int i1 = (startPos + i) % MAX_TRAIL_PTS;
            long dtSeg = trailTime[i1] - trailTime[i0];
            if (dtSeg < 0L || dtSeg > 140L) continue; // separate gestures
            long age = now - trailTime[i1];
            if (age < 0L || age >= durationMs) continue;
            float ageFade = 1f - (age / durationMs);
            float taper = i / (float) segCount;
            float life = taper * ageFade;
            if (life <= 0.02f) continue;

            float x0 = trailX[i0], y0 = trailY[i0];
            float x1 = trailX[i1], y1 = trailY[i1];
            rgbTrailGlowPaint.setStrokeWidth((0.5f + 5.0f * life) * density);
            rgbTrailGlowPaint.setAlpha(scaleRgbAlpha(Math.round(105f * life)));
            canvas.drawLine(x0, y0, x1, y1, rgbTrailGlowPaint);

            rgbTrailCorePaint.setStrokeWidth((0.5f + 1.7f * life) * density);
            rgbTrailCorePaint.setAlpha(scaleRgbAlpha(Math.round(240f * life)));
            canvas.drawLine(x0, y0, x1, y1, rgbTrailCorePaint);
        }
        canvas.restoreToCount(save);
    }

    private void drawRgbKeyRim(Canvas canvas, KeyDef key, boolean pressed, boolean bouncing, long now) {
        int savedCount = -1;
        if (bouncing) {
            long el = now - bounceStartTime;
            float scale = keyBounceScale(el);
            float lift = keyBounceLiftPx(el);
            savedCount = canvas.save();
            canvas.translate(0f, lift);
            canvas.scale(scale, scale, key.rect.centerX(), key.rect.centerY());
        }

        float radius = computeRgbKeyShape(key, pressed, rgbKeyRect);
        int baseStrokeAlpha = rgbStrokePaint.getAlpha();
        int baseGlowAlpha = rgbGlowPaint.getAlpha();

        boolean isSpecialKey = (key.type != KeyType.CHAR && key.type != KeyType.SPACE);
        boolean borderlessSoft = (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_BORDERLESS && !isSpecialKey && !pressed && !bouncing);
        boolean reactive = pressed || bouncing;

        if (reactive) {
            // Pure hardware-accelerated multi-pass neon reactive glow (zero BlurMaskFilter / software layer).
            rgbGlowPaint.setStrokeWidth(5.6f * density);
            rgbGlowPaint.setAlpha(Math.min(scaleRgbAlpha(255), Math.round(baseGlowAlpha * 1.45f + scaleRgbAlpha(28))));
            canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbGlowPaint);

            rgbGlowPaint.setStrokeWidth(3.2f * density);
            rgbGlowPaint.setAlpha(Math.min(scaleRgbAlpha(255), Math.round(baseGlowAlpha * 2.2f + scaleRgbAlpha(56))));
            canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbGlowPaint);

            rgbStrokePaint.setStrokeWidth(1.8f * density);
            rgbStrokePaint.setAlpha(scaleRgbAlpha(255));
            canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbStrokePaint);
        } else {
            rgbGlowPaint.setStrokeWidth(3.2f * density);
            rgbGlowPaint.setAlpha(borderlessSoft ? Math.round(baseGlowAlpha * 0.55f) : baseGlowAlpha);
            canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbGlowPaint);

            rgbStrokePaint.setStrokeWidth((borderlessSoft ? 1.15f : 1.35f) * density);
            rgbStrokePaint.setAlpha(borderlessSoft ? Math.round(baseStrokeAlpha * 0.62f) : baseStrokeAlpha);
            canvas.drawRoundRect(rgbKeyRect, radius, radius, rgbStrokePaint);
        }

        rgbStrokePaint.setAlpha(baseStrokeAlpha);
        rgbGlowPaint.setAlpha(baseGlowAlpha);
        if (savedCount >= 0) {
            canvas.restoreToCount(savedCount);
        }
    }

    /** Computes the exact visible key surface bounds and corner radius across all keyboardStyle modes. */
    private float computeRgbKeyShape(KeyDef key, boolean pressed, RectF out) {
        RectF rawRect = key.rect;
        boolean pillKey = (key.type == KeyType.SYMBOLS || key.type == KeyType.ENTER);
        final float gx = tabletKeyGapX;
        final float gy = tabletKeyGapY + (isNumericFieldMode ? -1.9f * density : 0f);

        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL
                || keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND) {
            boolean soft = (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND);
            float hInset = (soft ? 2.6f : 2.5f) * density + gx;
            float topInset = materialTopInsetDp(key.type, soft) * density + gy;
            float bottomInset = materialBottomInsetDp(key.type, soft) * density + gy;
            out.set(rawRect.left + hInset, rawRect.top + topInset, rawRect.right - hInset, rawRect.bottom - bottomInset);
            return pillKey ? out.height() / 2f : (soft ? 17f : 9.5f) * density;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_BORDERLESS) {
            float dx = 3.0f * density + gx;
            float dy = 4.5f * density + gy;
            out.set(rawRect.left + dx, rawRect.top + dy, rawRect.right - dx, rawRect.bottom - dy);
            return pillKey ? out.height() / 2f : 13f * density;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_OUTLINED) {
            float dx = 3.2f * density + gx;
            float dy = 5.0f * density + gy;
            out.set(rawRect.left + dx, rawRect.top + dy, rawRect.right - dx, rawRect.bottom - dy);
            return 11f * density;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_KEYCAP_3D) {
            float edge = pressed ? 1.2f * density : 3.4f * density;
            float yOff = pressed ? edge : 0f;
            out.set(rawRect.left + 2.8f * density + gx,
                    rawRect.top + 3.2f * density + gy + yOff,
                    rawRect.right - 2.8f * density - gx,
                    rawRect.bottom - edge - gy + yOff);
            return 7.5f * density;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_SOFT_RAISED) {
            float dx = 2.6f * density + gx;
            float dy = 5.0f * density + gy;
            out.set(rawRect.left + dx, rawRect.top + dy, rawRect.right - dx, rawRect.bottom - dy);
            return 12f * density;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {
            float w = rawRect.width(), h = rawRect.height();
            float d = Math.min(w, h) - 6f * density;
            if (w <= h * 1.1f) {
                out.set(rawRect.centerX() - d / 2f, rawRect.centerY() - d / 2f,
                        rawRect.centerX() + d / 2f, rawRect.centerY() + d / 2f);
            } else {
                out.set(rawRect.left + 3f * density + gx, rawRect.centerY() - d / 2f,
                        rawRect.right - 3f * density - gx, rawRect.centerY() + d / 2f);
            }
            return out.height() / 2f;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_GLASS) {
            float dx = 2.8f * density + gx;
            float dy = 5.0f * density + gy;
            out.set(rawRect.left + dx, rawRect.top + dy, rawRect.right - dx, rawRect.bottom - dy);
            return 10f * density;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_ROUNDED) {
            float dx = 2.6f * density + gx;
            float dy = 5.0f * density + gy;
            out.set(rawRect.left + dx, rawRect.top + dy, rawRect.right - dx, rawRect.bottom - dy);
            return 6.5f * density;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_MODERN_PILL) {
            float dx = 3.2f * density + gx;
            float dy = 4.5f * density + gy;
            out.set(rawRect.left + dx, rawRect.top + dy, rawRect.right - dx, rawRect.bottom - dy);
            return 14f * density;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_M3_BELKA_ROUNDED) {
            float dx = 2.8f * density + gx;
            float dy = 3.4f * density + gy;
            out.set(rawRect.left + dx, rawRect.top + dy, rawRect.right - dx, rawRect.bottom - dy);
            boolean belkaPill = (key.type == KeyType.ENTER || key.type == KeyType.SYMBOLS
                    || key.type == KeyType.SHIFT || key.type == KeyType.BACKSPACE
                    || key.type == KeyType.SPACE);
            return belkaPill ? out.height() / 2f : Math.min(15f * density, out.height() / 2f);
        }
        // STYLE_BLACKBERRY_FRETS: crisp backlit perimeter tucked inside each fret cell.
        float inset = 1.4f * density;
        out.set(rawRect.left + inset, rawRect.top + inset, rawRect.right - inset, rawRect.bottom - inset);
        return 2.5f * density;
    }

    private void drawKeyAgain(Canvas canvas, KeyDef k, long now) {
        float prevSize = subTextPaint.getTextSize();
        Paint.Align prevAlign = subTextPaint.getTextAlign();
        float[] st = keyLayerSubState.get(k);
        if (st != null) {
            subTextPaint.setTextSize(st[0]);
            subTextPaint.setTextAlign(Paint.Align.values()[(int) st[1]]);
        }
        drawOneKey(canvas, k, now, false);
        subTextPaint.setTextSize(prevSize);
        subTextPaint.setTextAlign(prevAlign);
    }

    private static void clipOut(Canvas canvas, RectF r) {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            canvas.clipOutRect(r);
        } else {
            canvas.clipRect(r, android.graphics.Region.Op.DIFFERENCE);
        }
    }

    private boolean keyIsInRows(KeyDef key) {
        for (List<KeyDef> row : rows) for (KeyDef k : row) if (k == key) return true;
        return false;
    }

    private void drawKeyRowsDirect(Canvas canvas, long now, boolean staticPass) {
        for (List<KeyDef> row : rows) {
            for (KeyDef k : row) {
                if (staticPass) keyLayerSubState.put(k, new float[]{subTextPaint.getTextSize(), subTextPaint.getTextAlign().ordinal()});
                drawOneKey(canvas, k, now, staticPass);
            }
        }
    }

    private void drawFretLines(Canvas canvas) {
        if (keyboardStyle != KeyboardPreferences.STYLE_BLACKBERRY_FRETS) return;
        for (int rIdx = 0; rIdx < rows.size() - 1; rIdx++) {
            List<KeyDef> row = rows.get(rIdx);
            if (row.isEmpty()) continue;
            float rowBottom = row.get(0).rect.bottom;
            if (isNeoRgbLedTheme()) {
                int prevAlpha = rgbStrokePaint.getAlpha();
                float prevW = rgbStrokePaint.getStrokeWidth();
                rgbStrokePaint.setStrokeWidth(1.6f * density);
                rgbStrokePaint.setAlpha(Math.round(prevAlpha * 0.72f));
                canvas.drawLine(0f, rowBottom, getWidth(), rowBottom, rgbStrokePaint);
                rgbStrokePaint.setStrokeWidth(prevW);
                rgbStrokePaint.setAlpha(prevAlpha);
            } else {
                canvas.drawLine(0f, rowBottom, getWidth(), rowBottom, fretLinePaint);
            }
        }
    }

    private static long mix(long h, long v) {
        return (h ^ v) * 0x100000001B3L;
    }

    private static long mix(long h, float v) {
        return mix(h, (long) Float.floatToIntBits(v));
    }

    private static long mixPaint(long h, Paint p) {
        h = mix(h, (long) p.getColor());
        h = mix(h, p.getTextSize());
        h = mix(h, p.getStrokeWidth());
        h = mix(h, (long) p.getTextAlign().ordinal());
        h = mix(h, (long) System.identityHashCode(p.getShader()));
        h = mix(h, (long) System.identityHashCode(p.getTypeface()));
        return h;
    }

    private Paint[] signaturePaints;

    /** Everything that shows on the keys in their resting state. */
    private long keyLayerSignature() {
        long h = 0xcbf29ce484222325L;
        h = mix(h, (long) getWidth()); h = mix(h, (long) getHeight());
        h = mix(h, (long) keyboardStyle); h = mix(h, keyFontScale);
        h = mix(h, (long) (isShift ? 1 : 0)); h = mix(h, (long) (isCapsLock ? 1 : 0));
        h = mix(h, (long) (isSymbols ? 1 : 0)); h = mix(h, (long) (isNumericFieldMode ? 1 : 0));
        h = mix(h, (long) (enterCustom ? 1 : 0)); h = mix(h, (long) enterActionId);
        h = mix(h, (long) (emojiKeySuggestion == null ? 0 : emojiKeySuggestion.hashCode()));
        h = mix(h, (long) (prefs.isEmojiKeyLineIcon() ? 1 : 0));
        h = mix(h, (long) (prefs.isAlwaysShowUppercaseKeycapsEn() ? 1 : 0));
        h = mix(h, (long) (fxLiquidGlassKeysEnabled ? 1 : 0));
        h = mix(h, (long) (fxGyroParallaxEnabled ? 1 : 0));
        h = mix(h, (long) String.valueOf(currentLangCode).hashCode());
        h = mix(h, (long) getResources().getConfiguration().uiMode);
        // The paints never change identity, so the list is made once (this runs every frame).
        if (signaturePaints == null) {
            signaturePaints = new Paint[]{keyBgPaint, keyShadowPaint, keySpecialBgPaint, keyPressedPaint, fretLinePaint,
                    keyDividerPaint, mainTextPaint, subTextPaint, iconStrokePaint, enterArrowPaint, enterFillPaint,
                    stylePaint, shiftActiveAccentPaint, gradientGlowPaint, outlinePaint, shiftArrowPaint};
        }
        for (Paint p : signaturePaints) {
            h = mixPaint(h, p);
        }
        for (List<KeyDef> row : rows) {
            for (KeyDef k : row) {
                h = mix(h, (long) System.identityHashCode(k));
                h = mix(h, k.rect.left); h = mix(h, k.rect.top); h = mix(h, k.rect.right); h = mix(h, k.rect.bottom);
                h = mix(h, (long) String.valueOf(k.main).hashCode());
                h = mix(h, (long) String.valueOf(k.sub).hashCode());
                h = mix(h, (long) k.type.ordinal());
            }
        }
        return h;
    }

    private boolean ensureKeyLayer(long now) {
        float top = Float.MAX_VALUE, bottom = 0f;
        for (List<KeyDef> row : rows) for (KeyDef k : row) {
            top = Math.min(top, k.rect.top);
            bottom = Math.max(bottom, k.rect.bottom);
        }
        if (top >= bottom) return false;
        int layerTop = Math.max(0, (int) Math.floor(top));
        int layerH = Math.min(getHeight(), (int) Math.ceil(bottom)) - layerTop;
        if (layerH <= 0) return false;
        long sig = keyLayerSignature();
        if (keyLayer != null && keyLayerSig == sig && keyLayerTop == layerTop
                && keyLayer.getWidth() == getWidth() && keyLayer.getHeight() == layerH) {
            return true;
        }
        try {
            if (keyLayer == null || keyLayer.getWidth() != getWidth() || keyLayer.getHeight() != layerH) {
                if (keyLayer != null) keyLayer.recycle();
                keyLayer = android.graphics.Bitmap.createBitmap(getWidth(), layerH, android.graphics.Bitmap.Config.ARGB_8888);
            } else {
                keyLayer.eraseColor(Color.TRANSPARENT);
            }
        } catch (Throwable t) {
            keyLayer = null;
            keyLayerFailed = true; // not enough memory: draw the keys directly from now on
            return false;
        }
        Canvas c = new Canvas(keyLayer);
        c.translate(0f, -layerTop);
        float prevSub = subTextPaint.getTextSize();
        Paint.Align prevAlign = subTextPaint.getTextAlign();
        keyLayerSubState.clear();
        drawKeyRowsDirect(c, now, true);
        subTextPaint.setTextSize(prevSub);
        subTextPaint.setTextAlign(prevAlign);
        keyLayerTop = layerTop;
        keyLayerSig = keyLayerSignature();
        return true;
    }

    private void drawOneKey(Canvas canvas, KeyDef k, long now, boolean staticPass) {
        boolean bounceActive = !staticPass && (k == bounceKey) && (now - bounceStartTime < KEY_BOUNCE_MS);
        int savedCount = -1;
        if (bounceActive) {
            long el = now - bounceStartTime;
            float scale = keyBounceScale(el);
            float lift = keyBounceLiftPx(el);
            savedCount = canvas.save();
            canvas.translate(0f, lift);
            canvas.scale(scale, scale, k.rect.centerX(), k.rect.centerY());
        }
        // The comma key that carries the emoji face sits in the bottom row like the period key,
        // so it takes the same color as the period key.
        boolean isSpecial = (k.type != KeyType.CHAR && k.type != KeyType.SPACE) || k.emojiHost;
        Paint bg;
        if (!staticPass && k == visualPressedKey && !isDragging) {
            bg = keyPressedPaint;
        } else if (k.type == KeyType.ENTER && enterCustom) {
            bg = enterFillPaint;
        } else if (isSpecial) {
            bg = keySpecialBgPaint;
        } else {
            bg = keyBgPaint;
        }

        drawStyledKeyCell(canvas, k, bg);

        final String subStr = k.sub;
        // On the round keys the riyal hint collides with the $, so it stays on long-press only.
        boolean hideRiyalHint = keyboardStyle == KeyboardPreferences.STYLE_CIRCLES && "\uFDFC".equals(subStr);
        if (!subStr.isEmpty() && !hideRiyalHint) {
            // Same style-aware corner math as the globe key's badge: the old fallback for
            // every style except Material/Soft-round just offset from the RAW cell corner,
            // ignoring each style's own inset and corner rounding — so on Pill, Glass,
            // Outline, Soft raised, Circles and the rest, this little alt-char hint was
            // drawn outside the key's actual visible edge almost every time.
            float visLeft, visTop, visRight, visBottom, cornerRadius;
            if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {
                float w = k.rect.width(), h = k.rect.height();
                float d = Math.min(w, h) - 6f * density;
                cornerRadius = d / 2f;
                float cx2 = k.rect.centerX(), cy2 = k.rect.centerY();
                if (w <= h * 1.1f) {
                    visLeft = cx2 - d / 2f; visTop = cy2 - d / 2f;
                    visRight = cx2 + d / 2f; visBottom = cy2 + d / 2f;
                } else {
                    float hpad = 3f * density;
                    visLeft = k.rect.left + hpad; visTop = cy2 - d / 2f;
                    visRight = k.rect.right - hpad; visBottom = cy2 + d / 2f;
                }
            } else {
                float[] inset = keyVisibleInsetTopRight(k.type);
                visLeft = k.rect.left + inset[0]; visTop = k.rect.top + inset[1];
                visRight = k.rect.right - inset[0]; visBottom = k.rect.bottom - inset[1];
                cornerRadius = inset[2];
            }

            float safeMargin = cornerRadius * 0.38f + 1.0f * density;
            float visibleRight = visRight;
            float visibleTop = visTop;

            float prevSubSize = subTextPaint.getTextSize();
            // The hint's size and ink box are measured once per hint, size and key width,
            // then reused on every redraw (each key press redraws the whole keyboard).
            boolean periodHint = k.type == KeyType.PERIOD;
            String subKey = subStr + '|' + Math.round(prevSubSize * 10f) + '|' + (isNumericFieldMode ? 1 : 0) + (periodHint ? "|p" : "")
                    + '|' + keyboardStyle + '|' + Math.round(visRight - visLeft)
                    + '|' + System.identityHashCode(subTextPaint.getTypeface());
            float[] subFit = subHintFitCache.get(subKey);
            if (subFit == null) {
                if (isNumericFieldMode) subTextPaint.setTextSize(prevSubSize + 2f * scaledDensity);
                // The ? on the period key is a little bigger, so it reads at a glance.
                if (periodHint) subTextPaint.setTextSize(prevSubSize * 1.25f);
                subTextPaint.getTextBounds(subStr, 0, subStr.length(), scratchSubBounds);
                float shrunk = 0f;
                // Wide hints (﷼ ‰) reach into the main symbol on the Pill and Circles keys.
                if ((keyboardStyle == KeyboardPreferences.STYLE_MODERN_PILL
                        || keyboardStyle == KeyboardPreferences.STYLE_CIRCLES)
                        && scratchSubBounds.width() > 0.28f * (visRight - visLeft)) {
                    subTextPaint.setTextSize(subTextPaint.getTextSize() * ("\uFDFC".equals(subStr) ? 0.62f : 0.75f));
                    subTextPaint.getTextBounds(subStr, 0, subStr.length(), scratchSubBounds);
                    shrunk = 1f;
                }
                subFit = new float[]{subTextPaint.getTextSize(), scratchSubBounds.right, scratchSubBounds.top, shrunk};
                if (subHintFitCache.size() > 400) subHintFitCache.clear();
                subHintFitCache.put(subKey, subFit);
            }
            subTextPaint.setTextSize(subFit[0]);
            if (subFit[3] > 0f) {
                safeMargin = "\uFDFC".equals(subStr) ? cornerRadius * 0.24f + 0.6f * density
                        : cornerRadius * 0.28f + 0.8f * density;
            }
            float desiredInkRight = visibleRight - safeMargin;
            float desiredInkTop = visibleTop + safeMargin;
            float x = desiredInkRight - subFit[1];
            float baselineY = desiredInkTop - subFit[2];
            Paint.Align prevAlign = subTextPaint.getTextAlign();
            subTextPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(subStr, x, baselineY, subTextPaint);
            subTextPaint.setTextAlign(prevAlign);
            subTextPaint.setTextSize(prevSubSize);
        }

        if (k.type == KeyType.EMOJI && emojiKeySuggestion != null) {
            // A suggestion is showing: tap accepts it, so this dot says the key still
            // opens the full emoji list on a long-press.
            float dotR = 2.2f * density;
            float[] dp0 = emojiCornerCenter(k.rect, dotR);
            int prevDotColor = iconStrokePaint.getColor();
            Paint.Style prevDotStyle = iconStrokePaint.getStyle();
            iconStrokePaint.setColor(subTextPaint.getColor());
            iconStrokePaint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(dp0[0], dp0[1], dotR, iconStrokePaint);
            iconStrokePaint.setStyle(prevDotStyle);
            iconStrokePaint.setColor(prevDotColor);
        }
        if (isEmojiHost(k)) {
            if (emojiKeySuggestion == null) drawEmojiBadge(canvas, k.rect);
            else drawCornerEmojiSuggestion(canvas, k.rect, emojiKeySuggestion);
        }
        if (k.type == KeyType.SPACE) {
            subTextPaint.setTextAlign(Paint.Align.CENTER);
            subTextPaint.setTextSize(11.5f * scaledDensity);
            // Text centred on the drawn key (the Material styles leave more room above
            // the bottom-row keys than below them).
            float bodyCenterY = k.rect.centerY();
            if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL
                    || keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND) {
                boolean soft = keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND;
                bodyCenterY += (materialTopInsetDp(k.type, soft) - materialBottomInsetDp(k.type, soft)) * density / 2f;
            }
            float spaceY = bodyCenterY - (subTextPaint.descent() + subTextPaint.ascent()) / 2f;
            long slideEl = now - langSlideStart;
            if (langSlideOld != null && slideEl >= 0 && slideEl < LANG_SLIDE_MS) {
                float sp = slideEl / (float) LANG_SLIDE_MS;
                float se = 1f - (1f - sp) * (1f - sp) * (1f - sp);
                float shift = k.rect.width() * 0.5f;
                int slideSave = canvas.save();
                canvas.clipRect(k.rect);
                int baseAlpha = subTextPaint.getAlpha();
                subTextPaint.setAlpha(Math.round(baseAlpha * (1f - se)));
                canvas.drawText(langSlideOld, k.rect.centerX() + langSlideDir * shift * se, spaceY, subTextPaint);
                subTextPaint.setAlpha(Math.round(baseAlpha * se));
                canvas.drawText(k.main, k.rect.centerX() - langSlideDir * shift * (1f - se), spaceY, subTextPaint);
                subTextPaint.setAlpha(baseAlpha);
                canvas.restoreToCount(slideSave);
                postInvalidateOnAnimation();
            } else {
                langSlideOld = null;
                if (k.main.isEmpty()) {
                    // One language only: a space mark (⎵) instead of an empty bar.
                    float half = Math.min(k.rect.width() * 0.14f, 34f * density);
                    float ly = bodyCenterY + 4f * density;
                    float tick = 4f * density;
                    float cx = k.rect.centerX();
                    int prevC = iconStrokePaint.getColor();
                    float prevW = iconStrokePaint.getStrokeWidth();
                    Paint.Style prevS = iconStrokePaint.getStyle();
                    Paint.Cap prevCap = iconStrokePaint.getStrokeCap();
                    iconStrokePaint.setColor(subTextPaint.getColor());
                    iconStrokePaint.setStrokeWidth(1.6f * density);
                    iconStrokePaint.setStyle(Paint.Style.STROKE);
                    iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);
                    canvas.drawLine(cx - half, ly, cx + half, ly, iconStrokePaint);
                    canvas.drawLine(cx - half, ly, cx - half, ly - tick, iconStrokePaint);
                    canvas.drawLine(cx + half, ly, cx + half, ly - tick, iconStrokePaint);
                    iconStrokePaint.setColor(prevC);
                    iconStrokePaint.setStrokeWidth(prevW);
                    iconStrokePaint.setStyle(prevS);
                    iconStrokePaint.setStrokeCap(prevCap);
                } else {
                    canvas.drawText(k.main, k.rect.centerX(), spaceY, subTextPaint);
                }
            }
            subTextPaint.setTextAlign(Paint.Align.RIGHT);
        } else if (k.type == KeyType.ENTER) {
            drawLargeEnterIcon(canvas, k.rect);
        } else if (k.type == KeyType.SHIFT) {
            drawShiftKeyIcon(canvas, k.rect);
        } else if (k.type == KeyType.LANGUAGE) {
            drawGlobeIcon(canvas, k.rect);
        } else if (k.type == KeyType.EMOJI && emojiKeySuggestion == null && prefs.isEmojiKeyLineIcon()) {
            drawEmojiLineIcon(canvas, k.rect);
        } else if (k.type == KeyType.EMOJI) {
            float prevSize = mainTextPaint.getTextSize();
            int prevAlpha = mainTextPaint.getAlpha();
            String glyph = (k.type == KeyType.EMOJI) ? "😀" : k.main;
            if (emojiKeySuggestion != null) glyph = emojiKeySuggestion;
            mainTextPaint.setAlpha(255);
            mainTextPaint.setTextSize(15.5f * scaledDensity);
            float textY = k.rect.centerY() - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f + 1.0f * density;
            textY = fitLabelInKey(k, glyph, textY);
            canvas.drawText(glyph, k.rect.centerX(), textY, mainTextPaint);
            mainTextPaint.setTextSize(prevSize);
            mainTextPaint.setAlpha(prevAlpha);
        } else {
            float prevSize = mainTextPaint.getTextSize();
            if (k.type == KeyType.SYMBOLS || k.type == KeyType.SYMBOLS_PAGE) {
                // ?123 / ABC / أبجد ...: 16sp, a little smaller only if a label would not fit its key.
                mainTextPaint.setTextSize(16f * scaledDensity);
                float fitW = k.rect.width() * 0.78f;
                float tw = mainTextPaint.measureText(k.main);
                if (tw > fitW && tw > 0f) mainTextPaint.setTextSize(16f * scaledDensity * fitW / tw);
            } else if (k.type == KeyType.BACKSPACE) {
                // An icon like Shift, Enter and ?123: the "letter size" slider changes the
                // letters only, so the icon keeps the size it has at the default (100%).
                float letterScale = keyFontScale > 0f ? KeyboardPreferences.DEFAULT_KEY_FONT_SCALE / keyFontScale : 1f;
                mainTextPaint.setTextSize(prevSize * 0.97f * letterScale);
            }
            String displayLabel = hindiDisplay(k.main);
            if (!isArabic && !isHindi && !isUrdu && !isFarsi && !isBangla && !isRussian && !isUkrainian && !isSymbols && k.type == KeyType.CHAR && prefs.isAlwaysShowUppercaseKeycapsEn()) {
                displayLabel = k.main.toUpperCase(isTurkish ? TURKISH : Locale.ROOT);
            }
            float textY = k.rect.centerY() - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f + 1.5f * density;
            if (k.type != KeyType.BACKSPACE) textY = fitLabelInKey(k, displayLabel, textY);
            canvas.drawText(displayLabel, k.rect.centerX(), textY, mainTextPaint);
            mainTextPaint.setTextSize(prevSize);
        }
        if (bounceActive) {
            canvas.restoreToCount(savedCount);
        }
    }

    private static final long DELETE_TAG_MS = 380L;
    private long deleteTagStart = 0L;
    private float deleteTagX0 = 0f, deleteTagY = 0f, deleteTagDir = 1f;
    private final android.graphics.Path deleteTagPath = new android.graphics.Path();
    private final Paint deleteTagFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint deleteTagCross = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float keyBounceScale(long elapsedMs) {
        float t = Math.max(0f, Math.min(1f, elapsedMs / (float) KEY_BOUNCE_MS));
        if (t < 0.3f) {

            float u = t / 0.3f;
            return 1f - 0.26f * u;
        }

        float u = (t - 0.3f) / 0.7f;
        float tension = 4.2f;
        float um1 = u - 1f;
        float overshoot = um1 * um1 * ((tension + 1f) * um1 + tension) + 1f;
        return 0.74f + 0.26f * overshoot;
    }

    private float keyBounceLiftPx(long elapsedMs) {
        float t = Math.max(0f, Math.min(1f, elapsedMs / (float) KEY_BOUNCE_MS));
        float maxDown = 4.0f * density;
        float maxUp = 13.0f * density;
        if (t < 0.3f) {
            float u = t / 0.3f;
            return maxDown * u;
        }
        float u = (t - 0.3f) / 0.7f;
        float tension = 4.2f;
        float um1 = u - 1f;
        float overshoot = um1 * um1 * ((tension + 1f) * um1 + tension) + 1f;

        return maxDown * (1f - overshoot) - maxUp * Math.max(0f, overshoot - 1f);
    }

    private void startDeleteTagAnimation(float x, float y, float dx) {
        deleteTagStart = SystemClock.uptimeMillis();
        deleteTagX0 = x;
        deleteTagY = y;
        deleteTagDir = dx >= 0f ? 1f : -1f;
        invalidate();
    }

    private void drawDeleteTagAnimation(Canvas canvas, long now) {
        if (deleteTagStart == 0L) return;
        float t = (now - deleteTagStart) / (float) DELETE_TAG_MS;
        if (t >= 1f) {
            deleteTagStart = 0L;
            return;
        }
        float w = getWidth();
        float smooth = t * t * (3f - 2f * t);
        float x1 = Math.max(0.04f * w, Math.min(0.96f * w, deleteTagX0 + deleteTagDir * 0.5f * w));
        float cx = deleteTagX0 + (x1 - deleteTagX0) * smooth;
        float scale = 0.4f + 0.6f * t;
        float alpha;
        if (t < 0.55f) alpha = 0.4f + 0.6f * (t / 0.55f);
        else if (t < 0.7f) alpha = 1f;
        else alpha = 1f - (t - 0.7f) / 0.3f;

        float tw = 30f * density * scale;
        float th = 14f * density * scale;
        float tip = th * 0.5f;
        float d = deleteTagDir;
        float left = cx - d * tw / 2f;
        float right = cx + d * tw / 2f;
        float top = deleteTagY - th / 2f;
        float bottom = deleteTagY + th / 2f;
        deleteTagPath.reset();
        deleteTagPath.moveTo(left, top);
        deleteTagPath.lineTo(right - d * tip, top);
        deleteTagPath.lineTo(right, deleteTagY);
        deleteTagPath.lineTo(right - d * tip, bottom);
        deleteTagPath.lineTo(left, bottom);
        deleteTagPath.close();

        deleteTagFill.setStyle(Paint.Style.FILL);
        deleteTagFill.setColor(Color.argb((int) (230 * alpha), 232, 232, 232));
        canvas.drawPath(deleteTagPath, deleteTagFill);

        deleteTagCross.setStyle(Paint.Style.STROKE);
        deleteTagCross.setStrokeCap(Paint.Cap.ROUND);
        deleteTagCross.setStrokeWidth(Math.max(1f, 1.6f * density * scale));
        deleteTagCross.setColor(Color.argb((int) (255 * alpha), 40, 40, 40));
        float ccx = cx - d * tip * 0.25f;
        float r = th * 0.2f;
        canvas.drawLine(ccx - r, deleteTagY - r, ccx + r, deleteTagY + r, deleteTagCross);
        canvas.drawLine(ccx - r, deleteTagY + r, ccx + r, deleteTagY - r, deleteTagCross);
        postInvalidateOnAnimation();
    }

    // At the largest letter size on the smallest keyboard a letter can be bigger than its key.
    // Only then: the letter is made smaller until it fits the key as drawn and, if its ink
    // would cross the key's top or bottom edge, centred on its own ink. At ordinary sizes
    // nothing changes. Results are cached per letter, size and key size, so drawing stays fast.
    private final java.util.HashMap<String, float[]> keyLabelFitCache = new java.util.HashMap<>();
    private final android.graphics.Rect keyLabelBounds = new android.graphics.Rect();
    private final java.util.HashMap<String, float[]> subHintFitCache = new java.util.HashMap<>();

    private float fitLabelInKey(KeyDef k, String label, float textY) {
        if (label == null || label.isEmpty()) return textY;
        float size = mainTextPaint.getTextSize();
        float cellW = k.rect.width() - 2f * (3.2f * density + tabletKeyGapX);
        float cellH = k.rect.height() - 2f * (5.0f * density + tabletKeyGapY);
        // Never past the key as this style draws it (the biggest letters on the smallest keyboard).
        float cellCy = k.rect.centerY();
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {
            float d = Math.min(k.rect.width(), k.rect.height()) - 6f * density;
            boolean round = k.rect.width() <= k.rect.height() * 1.1f;
            cellH = Math.min(cellH, d * (round ? 0.78f : 0.86f));
            if (round) cellW = Math.min(cellW, d * 0.78f);
        } else {
            float[] in = keyVisibleInsetTopRight(k.type);
            float bottomIn = in[1];
            if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL) {
                bottomIn = materialBottomInsetDp(k.type, false) * density + tabletKeyGapY;
            } else if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND) {
                bottomIn = materialBottomInsetDp(k.type, true) * density + tabletKeyGapY;
            }
            float visTop = k.rect.top + in[1], visBottom = k.rect.bottom - bottomIn;
            float pad = 1.5f * density;
            float visH = visBottom - visTop - 2f * pad;
            if (visH < cellH) { cellH = visH; cellCy = (visTop + visBottom) / 2f; }
            cellW = Math.min(cellW, k.rect.width() - 2f * (in[0] + pad));
        }
        if (cellW <= 0f || cellH <= 0f) return textY;
        // A key with a small corner hint (a Latin letter, a digit, a symbol): a tall letter whose
        // ink would reach under that hint (ী ৌ ঁ on short keys) keeps below the hint's band.
        // Letters that don't reach the corner are left exactly as they were.
        float topBand = 0f;
        if (!k.sub.isEmpty() && !isNumericFieldMode
                && !(keyboardStyle == KeyboardPreferences.STYLE_CIRCLES && "\uFDFC".equals(k.sub))) {
            mainTextPaint.getTextBounds(label, 0, label.length(), keyLabelBounds);
            float inkRight = k.rect.centerX() - mainTextPaint.measureText(label) / 2f + keyLabelBounds.right;
            float band = subTextPaint.getTextSize() * 0.9f;
            float hintLeft = k.rect.centerX() + cellW / 2f - subTextPaint.measureText(k.sub) - 2f * density;
            float inkTopY = textY + keyLabelBounds.top;
            if (inkRight > hintLeft && inkTopY < cellCy - cellH / 2f + band) topBand = band;
        }
        float cellTop = cellCy - cellH / 2f + topBand;
        cellH -= topBand;
        String cacheKey = label + '|' + Math.round(size * 10f) + '|' + Math.round(cellW) + '|' + Math.round(cellH);
        float[] fit = keyLabelFitCache.get(cacheKey);
        if (fit == null) {
            mainTextPaint.getTextBounds(label, 0, label.length(), keyLabelBounds);
            float scale = 1f;
            if (keyLabelBounds.width() > cellW) scale = cellW * 0.98f / keyLabelBounds.width();
            if (keyLabelBounds.height() > cellH) scale = Math.min(scale, cellH * 0.98f / keyLabelBounds.height());
            float inkTop, inkBottom, inkCenter;
            if (scale < 1f) {
                mainTextPaint.setTextSize(size * scale);
                mainTextPaint.getTextBounds(label, 0, label.length(), keyLabelBounds);
                mainTextPaint.setTextSize(size);
            }
            inkTop = keyLabelBounds.top;
            inkBottom = keyLabelBounds.bottom;
            inkCenter = keyLabelBounds.exactCenterY();
            fit = new float[]{scale, inkTop, inkBottom, inkCenter};
            if (keyLabelFitCache.size() > 600) keyLabelFitCache.clear();
            keyLabelFitCache.put(cacheKey, fit);
        }
        float y = textY;
        if (fit[0] < 1f) {
            mainTextPaint.setTextSize(size * fit[0]);
            y = k.rect.centerY() - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f + 1.5f * density;
        }
        return nudgeInside(y, fit[1], fit[2], cellTop, cellTop + cellH);
    }

    // Moves a baseline only as far as needed for the ink (inkTop..inkBottom, relative to the
    // baseline) to sit between top and bottom, so letters keep their usual line where they can.
    private static float nudgeInside(float y, float inkTop, float inkBottom, float top, float bottom) {
        if (y + inkBottom > bottom) y = bottom - inkBottom;
        if (y + inkTop < top) y = top - inkTop;
        return y;
    }

    private static final float PREVIEW_BUBBLE_SCALE = 1.15f;

    private void drawKeyPreviewBubble(Canvas canvas, KeyDef key) {
        // The key as drawn in the chosen key shape, with the same corners (a circle on the round keys).
        float bubbleW, bubbleH, bubbleR;
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {
            float d = Math.max(1f, Math.min(key.rect.width(), key.rect.height()) - 6f * density);
            bubbleW = d;
            bubbleH = d;
            bubbleR = d / 2f;
        } else {
            float[] inset = keyVisibleInsetTopRight(key.type);
            boolean flat = inset[0] == 0f && inset[1] == 0f;
            // The flat BlackBerry style has no gaps of its own: keep a small margin so the bubble reads as one key.
            float ix = flat ? 2.8f * density + tabletKeyGapX : inset[0];
            float iy = flat ? 4.2f * density + tabletKeyGapY : inset[1];
            bubbleW = Math.max(1f, key.rect.width() - 2f * ix);
            bubbleH = Math.max(1f, key.rect.height() - 2f * iy);
            bubbleR = Math.min(inset[2], Math.min(bubbleW, bubbleH) / 2f);
        }
        // A little bigger than the key (15%), in the same shape, so it reads clearly above the finger.
        bubbleW *= PREVIEW_BUBBLE_SCALE;
        bubbleH *= PREVIEW_BUBBLE_SCALE;
        bubbleR *= PREVIEW_BUBBLE_SCALE;
        float cx = key.rect.centerX();
        float left = cx - bubbleW / 2f;
        if (left < 4f * density) left = 4f * density;
        if (left + bubbleW > getWidth() - 4f * density) left = getWidth() - 4f * density - bubbleW;
        float top = key.rect.top - bubbleH - 2f * density;
        if (top < 2f * density) top = 2f * density;
        RectF bubbleRect = drawRectA;
        bubbleRect.set(left, top, left + bubbleW, top + bubbleH);

        drawPopupCardFrame(canvas, bubbleRect, bubbleR);

        // The letter is two steps (2%) bigger than the same letter on the keys, and never
        // bigger than the bubble, so no letter of any language sticks out at the largest sizes.
        String label = hindiDisplay(key.main);
        float prevSize = popupTextPaint.getTextSize();
        float keySize = mainTextPaint.getTextSize();
        float size = keyFontScale > 0f ? keySize * (keyFontScale + 0.02f) / keyFontScale : keySize;
        popupTextPaint.setTextSize(size);
        popupTextPaint.getTextBounds(label, 0, label.length(), previewTextBounds);
        float maxW = bubbleW * 0.86f, maxH = bubbleH * 0.86f;
        float fit = 1f;
        if (previewTextBounds.width() > maxW) fit = maxW / previewTextBounds.width();
        if (previewTextBounds.height() > maxH) fit = Math.min(fit, maxH / previewTextBounds.height());
        if (fit < 1f) {
            popupTextPaint.setTextSize(size * fit);
            popupTextPaint.getTextBounds(label, 0, label.length(), previewTextBounds);
        }
        float ty = bubbleRect.centerY() - (popupTextPaint.descent() + popupTextPaint.ascent()) / 2f;
        // Tall or low letters (Hindi, Bangla, q, y) are moved just enough to stay inside.
        float pad = bubbleH * 0.07f;
        ty = nudgeInside(ty, previewTextBounds.top, previewTextBounds.bottom, bubbleRect.top + pad, bubbleRect.bottom - pad);
        canvas.drawText(label, bubbleRect.centerX(), ty, popupTextPaint);
        popupTextPaint.setTextSize(prevSize);
    }

    /** Draws key-press & long-press popup card with obsidian fill and live 2-pass Neo RGB neon border. */
    private void drawPopupCardFrame(Canvas canvas, RectF rect, float radius) {
        if (isNeoRgbLedTheme()) {
            int prevBg = popupCardBgPaint.getColor();
            popupCardBgPaint.setColor(NEO_RGB_KEY_BG);
            canvas.drawRoundRect(rect, radius, radius, popupCardBgPaint);
            popupCardBgPaint.setColor(prevBg);

            float prevGlowW = rgbGlowPaint.getStrokeWidth();
            int prevGlowA = rgbGlowPaint.getAlpha();
            float prevStrokeW = rgbStrokePaint.getStrokeWidth();
            int prevStrokeA = rgbStrokePaint.getAlpha();

            rgbGlowPaint.setStrokeWidth(4.4f * density);
            rgbGlowPaint.setAlpha(Math.min(scaleRgbAlpha(220), Math.round(prevGlowA * 1.75f + scaleRgbAlpha(38))));
            canvas.drawRoundRect(rect, radius, radius, rgbGlowPaint);

            rgbStrokePaint.setStrokeWidth(1.6f * density);
            rgbStrokePaint.setAlpha(scaleRgbAlpha(245));
            canvas.drawRoundRect(rect, radius, radius, rgbStrokePaint);

            rgbGlowPaint.setStrokeWidth(prevGlowW);
            rgbGlowPaint.setAlpha(prevGlowA);
            rgbStrokePaint.setStrokeWidth(prevStrokeW);
            rgbStrokePaint.setAlpha(prevStrokeA);
        } else {
            canvas.drawRoundRect(rect, radius, radius, popupCardBgPaint);
            canvas.drawRoundRect(rect, radius, radius, popupEdgePaint);
        }
    }

    private void drawLongPressPopupMenu(Canvas canvas) {
        drawPopupCardFrame(canvas, longPressPopupBoxRect, 12f * density);

        popupTextPaint.setTextSize(19.5f * scaledDensity);
        int normalTextColor = popupTextPaint.getColor();

        for (int i = 0; i < longPressOptions.size() && i < longPressCellRects.size(); i++) {
            RectF cell = longPressCellRects.get(i);
            String opt = longPressOptions.get(i);
            if (i == longPressHighlightedIndex) {
                canvas.drawRoundRect(cell, 8f * density, 8f * density, keyPressedPaint);
                if (isNeoRgbLedTheme()) {
                    float prevStrokeW = rgbStrokePaint.getStrokeWidth();
                    int prevStrokeA = rgbStrokePaint.getAlpha();
                    rgbStrokePaint.setStrokeWidth(1.25f * density);
                    rgbStrokePaint.setAlpha(scaleRgbAlpha(220));
                    canvas.drawRoundRect(cell, 8f * density, 8f * density, rgbStrokePaint);
                    rgbStrokePaint.setStrokeWidth(prevStrokeW);
                    rgbStrokePaint.setAlpha(prevStrokeA);
                }
            } else {
                popupTextPaint.setColor(normalTextColor);
            }
            float ty = cell.centerY() - (popupTextPaint.descent() + popupTextPaint.ascent()) / 2f;
            canvas.drawText(isHindi || isUrdu || isBangla ? hindiDisplay(opt) : opt, cell.centerX(), ty, popupTextPaint);
        }
        popupTextPaint.setColor(normalTextColor);
    }

    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private RectF insetRect(RectF raw, float dx, float dy) {
        scratchKeyRect.set(raw.left + dx, raw.top + dy, raw.right - dx, raw.bottom - dy);
        return scratchKeyRect;
    }

    private void drawStyledKeyCell(Canvas canvas, KeyDef key, Paint fillPaint) {
        RectF rawRect = key.rect;
        boolean pressed = (fillPaint == keyPressedPaint);
        boolean isSpecialKey = (key.type != KeyType.CHAR && key.type != KeyType.SPACE);
        boolean pillKey = (key.type == KeyType.SYMBOLS || key.type == KeyType.ENTER);
        final float gx = tabletKeyGapX;

        final float gy = tabletKeyGapY + (isNumericFieldMode ? -1.9f * density : 0f);

        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL
                || keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND) {

            boolean soft = (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND);
            float hInset = (soft ? 2.6f : 2.5f) * density + gx;
            float topInset = materialTopInsetDp(key.type, soft) * density + gy;
            float bottomInset = materialBottomInsetDp(key.type, soft) * density + gy;
            scratchKeyRect.set(rawRect.left + hInset, rawRect.top + topInset, rawRect.right - hInset, rawRect.bottom - bottomInset);
            RectF r = scratchKeyRect;
            float radius = pillKey ? r.height() / 2f : (soft ? 17f : 9.5f) * density;
            canvas.drawRoundRect(r, radius, radius, fillPaint);
            if (fxLiquidGlassKeysEnabled) drawLiquidGlassOverlay(canvas, key, pressed);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_BORDERLESS) {

            RectF r = insetRect(rawRect, 3.0f * density + gx, 4.5f * density + gy);
            float radius = pillKey ? r.height() / 2f : 13f * density;
            if (pressed || isSpecialKey) {
                canvas.drawRoundRect(r, radius, radius, fillPaint);
                if (fxLiquidGlassKeysEnabled) drawLiquidGlassOverlay(canvas, key, pressed);
            }
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_OUTLINED) {
            RectF r = insetRect(rawRect, 3.2f * density + gx, 5.0f * density + gy);
            float radius = 11f * density;
            if (pressed) {
                canvas.drawRoundRect(r, radius, radius, fillPaint);
            } else if (isSpecialKey) {
                canvas.drawRoundRect(r, radius, radius, fillPaint);
            }
            outlinePaint.setStyle(Paint.Style.STROKE);
            outlinePaint.setStrokeWidth(1.3f * density);
            outlinePaint.setColor(popupCardBorderPaint.getColor());
            outlinePaint.setAlpha(150);
            canvas.drawRoundRect(r, radius, radius, outlinePaint);
            if (fxLiquidGlassKeysEnabled) drawLiquidGlassOverlay(canvas, key, pressed);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_KEYCAP_3D) {

            float edge = pressed ? 1.2f * density : 3.4f * density;
            RectF cap = drawRectA;
            cap.set(rawRect.left + 2.8f * density + gx, rawRect.top + 3.2f * density + gy,
                    rawRect.right - 2.8f * density - gx, rawRect.bottom - 3.4f * density - edge + 3.4f * density - gy);
            RectF base = drawRectB;
            base.set(cap.left + fxParallaxShadowDx, cap.top + edge + fxParallaxShadowDy,
                    cap.right + fxParallaxShadowDx, cap.bottom + edge + fxParallaxShadowDy);
            float radius = 7.5f * density;
            canvas.drawRoundRect(base, radius, radius, keyShadowPaint);
            RectF top = drawRectC;
            top.set(cap.left, cap.top + (pressed ? edge : 0f), cap.right, cap.bottom + (pressed ? edge : 0f));
            canvas.drawRoundRect(top, radius, radius, fillPaint);
            if (fxLiquidGlassKeysEnabled) drawLiquidGlassOverlay(canvas, key, pressed);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_SOFT_RAISED) {

            RectF r = insetRect(rawRect, 2.6f * density + gx, 5.0f * density + gy);
            float radius = 12f * density;
            RectF shadow = drawRectB;
            shadow.set(r.left + fxParallaxShadowDx, r.top + 1.6f * density + fxParallaxShadowDy,
                    r.right + fxParallaxShadowDx, r.bottom + 1.6f * density + fxParallaxShadowDy);
            canvas.drawRoundRect(shadow, radius, radius, keyShadowPaint);
            canvas.drawRoundRect(r, radius, radius, fillPaint);
            stylePaint.setStyle(Paint.Style.STROKE);
            stylePaint.setStrokeWidth(1f * density);
            stylePaint.setStrokeCap(Paint.Cap.ROUND);
            stylePaint.setColor(Color.WHITE);
            stylePaint.setAlpha(isLightTheme() ? 230 : 45);
            canvas.drawLine(r.left + radius * 0.7f, r.top + 1f * density, r.right - radius * 0.7f, r.top + 1f * density, stylePaint);
            if (fxLiquidGlassKeysEnabled) drawLiquidGlassOverlay(canvas, key, pressed);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {

            float w = rawRect.width(), h = rawRect.height();
            float d = Math.min(w, h) - 6f * density;
            RectF r = drawRectA;
            if (w <= h * 1.1f) {
                r.set(rawRect.centerX() - d / 2f, rawRect.centerY() - d / 2f, rawRect.centerX() + d / 2f, rawRect.centerY() + d / 2f);
            } else {
                r.set(rawRect.left + 3f * density + gx, rawRect.centerY() - d / 2f, rawRect.right - 3f * density - gx, rawRect.centerY() + d / 2f);
            }
            canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, fillPaint);
            if (fxLiquidGlassKeysEnabled) drawLiquidGlassOverlay(canvas, key, pressed);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_GLASS) {

            RectF r = insetRect(rawRect, 2.8f * density + gx, 5.0f * density + gy);
            float radius = 10f * density;
            int fillColor = fillPaint.getColor();
            stylePaint.setStyle(Paint.Style.FILL);
            stylePaint.setColor(fillColor);
            stylePaint.setAlpha(pressed ? Color.alpha(fillColor) : Color.alpha(fillColor) * 190 / 255);
            canvas.drawRoundRect(r, radius, radius, stylePaint);
            stylePaint.setStyle(Paint.Style.STROKE);
            stylePaint.setStrokeWidth(1f * density);
            stylePaint.setColor(isLightTheme() ? Color.parseColor("#94A3B8") : Color.WHITE);
            stylePaint.setAlpha(isLightTheme() ? 150 : 70);
            canvas.drawRoundRect(r, radius, radius, stylePaint);
            stylePaint.setStrokeCap(Paint.Cap.ROUND);
            stylePaint.setColor(Color.WHITE);
            stylePaint.setAlpha(isLightTheme() ? 230 : 90);
            canvas.drawLine(r.left + radius * 0.8f, r.top + 1.6f * density, r.right - radius * 0.8f, r.top + 1.6f * density, stylePaint);
            if (fxLiquidGlassKeysEnabled) drawLiquidGlassOverlay(canvas, key, pressed);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_ROUNDED) {
            float insetX = 2.6f * density + gx;
            float insetY = 5.0f * density + gy;
            RectF cardRect = drawRectA;
            cardRect.set(
                    rawRect.left + insetX,
                    rawRect.top + insetY,
                    rawRect.right - insetX,
                    rawRect.bottom - insetY
            );
            RectF shadowRect = drawRectB;
            shadowRect.set(
                    cardRect.left + fxParallaxShadowDx,
                    cardRect.top + 1.5f * density + fxParallaxShadowDy,
                    cardRect.right + fxParallaxShadowDx,
                    cardRect.bottom + 1.5f * density + fxParallaxShadowDy
            );
            float radius = 6.5f * density;
            canvas.drawRoundRect(shadowRect, radius, radius, keyShadowPaint);
            canvas.drawRoundRect(cardRect, radius, radius, fillPaint);
        } else if (keyboardStyle == KeyboardPreferences.STYLE_MODERN_PILL) {
            float insetX = 3.2f * density + gx;
            float insetY = 4.5f * density + gy;
            RectF pillRect = drawRectA;
            pillRect.set(
                    rawRect.left + insetX,
                    rawRect.top + insetY,
                    rawRect.right - insetX,
                    rawRect.bottom - insetY
            );
            float radius = 14f * density;
            canvas.drawRoundRect(pillRect, radius, radius, fillPaint);
        } else if (keyboardStyle == KeyboardPreferences.STYLE_M3_BELKA_ROUNDED) {
            float insetX = 2.8f * density + gx;
            float insetY = 3.4f * density + gy;
            RectF belkaRect = drawRectA;
            belkaRect.set(
                    rawRect.left + insetX,
                    rawRect.top + insetY,
                    rawRect.right - insetX,
                    rawRect.bottom - insetY
            );
            boolean belkaPill = (key.type == KeyType.ENTER || key.type == KeyType.SYMBOLS
                    || key.type == KeyType.SHIFT || key.type == KeyType.BACKSPACE
                    || key.type == KeyType.SPACE);
            float radius = belkaPill ? belkaRect.height() / 2f
                    : Math.min(15f * density, belkaRect.height() / 2f);
            canvas.drawRoundRect(belkaRect, radius, radius, fillPaint);
        } else {
            canvas.drawRect(rawRect, fillPaint);
            canvas.drawLine(rawRect.right, rawRect.top, rawRect.right, rawRect.bottom, keyDividerPaint);
        }
        if (fxLiquidGlassKeysEnabled) {
            drawLiquidGlassOverlay(canvas, key, pressed);
        }
    }

    /** Zero-allocation Liquid Glass frosted overlay + tilt-reactive specular sheen & 1dp inner rim. */
    private void drawLiquidGlassOverlay(Canvas canvas, KeyDef key, boolean pressed) {
        if (fxGlassSheenShader == null) return;
        float radius = computeRgbKeyShape(key, pressed, fxScratchRect);
        float w = fxScratchRect.width();
        float h = fxScratchRect.height();
        if (w <= 2f || h <= 2f) return;

        float tx = (gyroGlassController != null) ? gyroGlassController.getTiltX() : 0f;
        float ty = (gyroGlassController != null) ? gyroGlassController.getTiltY() : 0f;
        float strength = 0.45f + 0.55f * (fxGyroIntensity / 100f);

        // Translucent frosted body glaze keeping high key label contrast on light & dark themes.
        fxGlassFillPaint.setColor(Color.WHITE);
        fxGlassFillPaint.setAlpha(pressed ? (isLightTheme() ? 65 : 42) : (isLightTheme() ? 48 : 22));
        canvas.drawRoundRect(fxScratchRect, radius, radius, fxGlassFillPaint);

        // Tilt-reactive specular sheen gradient via cached shader + Matrix (zero allocations).
        fxSheenMatrix.setScale(w / 100f, h / 100f);
        fxSheenMatrix.postRotate((tx * 28f - ty * 14f) * strength, w * 0.5f, h * 0.5f);
        fxSheenMatrix.postTranslate(fxScratchRect.left + tx * w * 0.14f, fxScratchRect.top + ty * h * 0.10f);
        fxGlassSheenShader.setLocalMatrix(fxSheenMatrix);
        fxGlassSheenPaint.setAlpha(Math.round((pressed ? 140f : 195f) * strength));
        canvas.drawRoundRect(fxScratchRect, radius, radius, fxGlassSheenPaint);

        // Crisp 1dp inner glass rim highlight.
        fxGlassRimPaint.setColor(isLightTheme() ? Color.parseColor("#CBD5E1") : Color.WHITE);
        fxGlassRimPaint.setAlpha(isLightTheme() ? 155 : 68);
        canvas.drawRoundRect(fxScratchRect, radius, radius, fxGlassRimPaint);
    }

    private android.graphics.Bitmap shotThumb = null;
    private android.graphics.BitmapShader shotShader = null;
    private final Paint shotThumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shotChipFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shotChipStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Matrix shotMatrix = new android.graphics.Matrix();
    private final RectF shotChipRect = new RectF();
    private final RectF shotThumbRect = new RectF();

    public boolean hasScreenshotThumb() {
        return shotThumb != null;
    }

    public void setScreenshotThumb(android.graphics.Bitmap b) {
        shotThumb = b;
        shotShader = b == null ? null
                : new android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
        invalidate();
    }

    /** Draws a suggestion/clipboard/undo/screenshot chip pill, with live Neo RGB rim when Neo RGB LED is active. */
    private void drawChipPillFrame(Canvas canvas, RectF rect, float radius) {
        shotChipFill.setStyle(Paint.Style.FILL);
        shotChipFill.setColor(isNeoRgbLedTheme() ? NEO_RGB_KEY_BG : keySpecialBgPaint.getColor());
        canvas.drawRoundRect(rect, radius, radius, shotChipFill);
        if (isNeoRgbLedTheme()) {
            float prevGlowW = rgbGlowPaint.getStrokeWidth();
            int prevGlowA = rgbGlowPaint.getAlpha();
            float prevStrokeW = rgbStrokePaint.getStrokeWidth();
            int prevStrokeA = rgbStrokePaint.getAlpha();

            rgbGlowPaint.setStrokeWidth(3.0f * density);
            rgbGlowPaint.setAlpha(Math.min(180, Math.round(prevGlowA * 1.15f + 12f)));
            canvas.drawRoundRect(rect, radius, radius, rgbGlowPaint);

            rgbStrokePaint.setStrokeWidth(1.25f * density);
            rgbStrokePaint.setAlpha(Math.max(125, prevStrokeA));
            canvas.drawRoundRect(rect, radius, radius, rgbStrokePaint);

            rgbGlowPaint.setStrokeWidth(prevGlowW);
            rgbGlowPaint.setAlpha(prevGlowA);
            rgbStrokePaint.setStrokeWidth(prevStrokeW);
            rgbStrokePaint.setAlpha(prevStrokeA);
        } else {
            shotChipStroke.setStyle(Paint.Style.STROKE);
            shotChipStroke.setStrokeWidth(1f * density);
            shotChipStroke.setColor(getKeyOutlineColor());
            shotChipStroke.setAlpha(140);
            canvas.drawRoundRect(rect, radius, radius, shotChipStroke);
        }
    }

    private void drawTextChip(Canvas canvas, RectF slot, String label, Paint textPaint) {
        float chipH = Math.min(slot.height() - 12f * density, 38f * density);
        float padH = 14f * density;
        String shown = ellipsizeWord(label, slot.width() - 2f * padH, textPaint);
        float textW = textPaint.measureText(shown);
        float chipW = textW + 2f * padH;
        float cx = slot.centerX();
        float cy = slot.centerY();
        RectF chipRect = drawRectA;
        chipRect.set(cx - chipW / 2f, cy - chipH / 2f, cx + chipW / 2f, cy + chipH / 2f);
        float radius = 11f * density;

        drawChipPillFrame(canvas, chipRect, radius);

        float textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f;
        canvas.drawText(shown, cx, textY, textPaint);
    }

    /** Copied-text chip: same card as the screenshot chip, with a small clipboard icon in place of the thumbnail. */
    private void drawClipTextChip(Canvas canvas, RectF slot, String label, Paint textPaint) {
        drawIconTextChip(canvas, slot, label, textPaint, false);
    }

    /** Undo card: same card as the copied-text chip, with a drawn undo arrow. */
    private void drawUndoChip(Canvas canvas, RectF slot, String label, Paint textPaint) {
        drawIconTextChip(canvas, slot, label, textPaint, true);
    }

    private void drawIconTextChip(Canvas canvas, RectF slot, String label, Paint textPaint, boolean undoIcon) {
        float chipH = Math.min(slot.height() - 12f * density, 38f * density);
        float iconW = 14f * density;
        float pad = 10f * density;
        float gap = 7f * density;
        float prevSize = textPaint.getTextSize();
        textPaint.setTextSize(Math.max(8f * scaledDensity, prevSize - 2f * scaledDensity));
        String shown = ellipsizeWord(label, slot.width() - 2f * pad - iconW - gap - 10f * density, textPaint);
        float textW = textPaint.measureText(shown);
        float chipW = pad + iconW + gap + textW + pad;
        float cx = slot.centerX();
        float cy = slot.centerY();
        RectF chip = drawRectA;
        chip.set(cx - chipW / 2f, cy - chipH / 2f, cx + chipW / 2f, cy + chipH / 2f);
        float radius = 11f * density;

        drawChipPillFrame(canvas, chip, radius);

        boolean iconRight = isRtlScript();
        float iconLeft = iconRight ? chip.right - pad - iconW : chip.left + pad;
        float textX = iconRight ? iconLeft - gap - textW : iconLeft + iconW + gap;
        drawRectB.set(iconLeft, chip.top, iconLeft + iconW, chip.bottom);
        int save = canvas.save();
        if (undoIcon) {
            drawUndoIcon(canvas, drawRectB.centerX(), drawRectB.centerY(), iconW, false);
        } else {
            canvas.scale(0.82f, 0.82f, drawRectB.centerX(), drawRectB.centerY());
            drawClipboardMenuIcon(canvas, drawRectB);
        }
        canvas.restoreToCount(save);

        Paint.Align prevAlign = textPaint.getTextAlign();
        textPaint.setTextAlign(Paint.Align.LEFT);
        float textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f;
        canvas.drawText(shown, textX, textY, textPaint);
        textPaint.setTextAlign(prevAlign);
        textPaint.setTextSize(prevSize);
    }

    private void drawScreenshotChip(Canvas canvas, RectF slot, String label, Paint textPaint) {
        float chipH = Math.min(slot.height() - 12f * density, 38f * density);
        float thumbW = chipH - 8f * density;
        float pad = 6f * density;
        float gap = 8f * density;
        String shown = ellipsizeWord(label, slot.width() - 2f * pad - thumbW - gap - 10f * density, textPaint);
        float textW = textPaint.measureText(shown);
        float chipW = pad + thumbW + gap + textW + pad + 4f * density;
        float cx = slot.centerX();
        float cy = slot.centerY();
        shotChipRect.set(cx - chipW / 2f, cy - chipH / 2f, cx + chipW / 2f, cy + chipH / 2f);
        float radius = 11f * density;

        drawChipPillFrame(canvas, shotChipRect, radius);

        boolean thumbRight = isRtlScript();
        float thumbLeft = thumbRight ? shotChipRect.right - pad - thumbW : shotChipRect.left + pad;
        shotThumbRect.set(thumbLeft, cy - thumbW * 0.5f - (chipH - 8f * density - thumbW) / 2f, thumbLeft + thumbW, cy + chipH / 2f - 4f * density);
        shotThumbRect.top = shotChipRect.top + 4f * density;
        shotThumbRect.bottom = shotChipRect.bottom - 4f * density;

        float sw = shotThumb.getWidth(), sh = shotThumb.getHeight();
        float tw = shotThumbRect.width(), th = shotThumbRect.height();
        float scale = Math.max(tw / sw, th / sh);
        shotMatrix.reset();
        shotMatrix.setScale(scale, scale);
        shotMatrix.postTranslate(shotThumbRect.left + (tw - sw * scale) / 2f, shotThumbRect.top + (th - sh * scale) / 2f);
        shotShader.setLocalMatrix(shotMatrix);
        shotThumbPaint.setShader(shotShader);
        float tr = 7f * density;
        canvas.drawRoundRect(shotThumbRect, tr, tr, shotThumbPaint);

        float textX = thumbRight ? shotThumbRect.left - gap - textW : shotThumbRect.right + gap;
        Paint.Align prevAlign = textPaint.getTextAlign();
        textPaint.setTextAlign(Paint.Align.LEFT);
        float textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f;
        canvas.drawText(shown, textX, textY, textPaint);
        textPaint.setTextAlign(prevAlign);
    }

    /** The option only applies while the space-swipe language switch is on (otherwise the
     *  language key already hosts the emoji long-press). */
    private boolean emojiKeyHidden() {
        return prefs.isHideEmojiKey() && prefs.isSpaceSwipeLangEnabled();
    }

    /** The two keys that stand in for the emoji key: the comma key and the language key. */
    private static boolean isEmojiHost(KeyDef k) {
        return k != null && (k.emojiHost || k.type == KeyType.LANGUAGE);
    }

    /** Keys whose long-press opens emoji: the host keys, and the emoji key while a suggestion shows. */
    private boolean forgivingLongPress(KeyDef k) {
        return isEmojiHost(k) || (k != null && k.type == KeyType.EMOJI && emojiKeySuggestion != null);
    }

    private KeyDef makeEmojiHostKey() {
        KeyDef k = new KeyDef(isRtlScript() ? "،" : ",", "", Collections.singletonList("😀"), KeyType.CHAR, 1.0f);
        k.emojiHost = true;
        return k;
    }

    private boolean languageKeyShown() {
        return !prefs.isSpaceSwipeLangEnabled() && languageEntryCount() >= 2;
    }

    /** Keyboards to switch between: the two languages typed together count as one. */
    private int languageEntryCount() {
        List<String> enabled = prefs.getEnabledLanguages();
        int n = enabled.size();
        for (String c : enabled) {
            if (prefs.multilingualPartner(c) != null) return n - 1;
        }
        return n;
    }

    /** "EN", "FR", "PT"... for the spacebar of two languages typed together. */
    private static String shortLangCode(String code) {
        if (code == null) return "";
        int u = code.indexOf('_');
        return (u > 0 ? code.substring(0, u) : code).toUpperCase(Locale.ROOT);
    }

    public void exitSymbolsIfActive() {
        if (isSymbols) {
            isSymbols = false;
            rebuildKeys();
        }
    }

    /** The language currently active ("ar"/"en"/"es"), for anything that needs the actual
     *  code rather than just the Arabic/not-Arabic split isArabic() gives. */
    public String getActiveLanguageCode() {
        return currentLangCode;
    }

    private String languageDisplayName(String code) {
        if (KeyboardPreferences.LANG_AR.equals(code)) return "العربية";
        if (KeyboardPreferences.LANG_ES.equals(code)) return "Español";
        if (KeyboardPreferences.LANG_FR.equals(code)) return "Français";
        if (KeyboardPreferences.LANG_HI.equals(code)) return "हिन्दी";
        if (KeyboardPreferences.LANG_UR.equals(code)) return "اردو";
        if (KeyboardPreferences.LANG_ID.equals(code)) return "Indonesia";
        if (KeyboardPreferences.LANG_BN.equals(code)) return "বাংলা";
        if (KeyboardPreferences.LANG_PT.equals(code)) return "Português (P)";
        if (KeyboardPreferences.LANG_PT_BR.equals(code)) return "Português (B)";
        if (KeyboardPreferences.LANG_RU.equals(code)) return "Русский";
        if (KeyboardPreferences.LANG_DE.equals(code)) return "Deutsch";
        if (KeyboardPreferences.LANG_FA.equals(code)) return "فارسی";
        if (KeyboardPreferences.LANG_TR.equals(code)) return "Türkçe";
        if (KeyboardPreferences.LANG_FIL.equals(code)) return "Filipino";
        if (KeyboardPreferences.LANG_IT.equals(code)) return "Italiano";
        if (KeyboardPreferences.LANG_MS.equals(code)) return "Melayu";
        if (KeyboardPreferences.LANG_PL.equals(code)) return "Polski";
        if (KeyboardPreferences.LANG_NL.equals(code)) return "Nederlands";
        if (KeyboardPreferences.LANG_RO.equals(code)) return "Română";
        if (KeyboardPreferences.LANG_CS.equals(code)) return "Čeština";
        if (KeyboardPreferences.LANG_UK.equals(code)) return "Українська";
        if (KeyboardPreferences.LANG_EN_IN.equals(code)) return "English (IN)";
        return "English";
    }

    private void setCurrentLanguage(String code) {
        currentLangCode = code;
        isArabic = KeyboardPreferences.LANG_AR.equals(code);
        isHindi = KeyboardPreferences.LANG_HI.equals(code);
        isUrdu = KeyboardPreferences.LANG_UR.equals(code);
        isBangla = KeyboardPreferences.LANG_BN.equals(code);
        isRussian = KeyboardPreferences.LANG_RU.equals(code);
        isUkrainian = KeyboardPreferences.LANG_UK.equals(code);
        isGerman = KeyboardPreferences.LANG_DE.equals(code);
        isFarsi = KeyboardPreferences.LANG_FA.equals(code);
        isTurkish = KeyboardPreferences.LANG_TR.equals(code);
    }

    private void toggleLanguage() {
        toggleLanguage(1);
    }

    /** direction: +1 cycles forward, -1 cycles backward through the enabled-languages order.
     *  With only two languages enabled both directions land on the same (other) language, so
     *  this only matters once three or more are enabled. */
    private void toggleLanguage(int direction) {
        List<String> enabled = prefs.getEnabledLanguages();
        int idx = enabled.indexOf(currentLangCode);
        int size = enabled.size();
        int base = idx < 0 ? 0 : idx;
        // The language typed together with this one is the same keyboard: it is skipped.
        String partner = prefs.multilingualPartner(currentLangCode);
        String next = null;
        for (int step = 1; step < size; step++) {
            String c = enabled.get(((base + direction * step) % size + size) % size);
            if (!c.equals(currentLangCode) && !c.equals(partner)) { next = c; break; }
        }
        if (next == null) return;

        isSymbols = false;
        setCurrentLanguage(next);
        isShift = false;
        isCapsLock = false;
        vibrateTap(false);
        soundController.playLanguageSwitchSound();
        rebuildKeys();
        if (listener != null) listener.onLanguageChanged(isArabic);
    }

    private void commitLongPressChoice(String chosen) {
        if (listener == null) return;
        if (longPressOpensEmoji) {
            listener.onToggleEmoji();
        } else if (longPressFromEmojiHost && "😀".equals(chosen)) {
            listener.onToggleEmoji();
        } else if (longPressFromEmojiHost && chosen.equals(emojiKeySuggestion)) {
            emojiKeySuggestion = null;
            listener.onEmojiSuggestionAccepted(chosen);
            invalidate();
        } else {
            listener.onCharacterTyped(chosen);
        }
    }

    private void drawGlobeIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float r = 8.2f * density;
        float prevW = iconStrokePaint.getStrokeWidth();
        Paint.Style prevStyle = iconStrokePaint.getStyle();
        iconStrokePaint.setStrokeWidth(1.7f * density);
        iconStrokePaint.setStyle(Paint.Style.STROKE);

        canvas.drawCircle(cx, cy, r, iconStrokePaint);
        RectF meridian = drawRectA;
        meridian.set(cx - r * 0.42f, cy - r, cx + r * 0.42f, cy + r);
        canvas.drawOval(meridian, iconStrokePaint);
        canvas.drawLine(cx - r, cy, cx + r, cy, iconStrokePaint);

        iconStrokePaint.setStrokeWidth(prevW);
        iconStrokePaint.setStyle(prevStyle);
    }

    /** A simple outlined smiley for the emoji key: ring, two dot eyes and a smile. */
    private void drawEmojiLineIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float r = 8.2f * density;
        float prevW = iconStrokePaint.getStrokeWidth();
        Paint.Style prevStyle = iconStrokePaint.getStyle();
        Paint.Cap prevCap = iconStrokePaint.getStrokeCap();
        iconStrokePaint.setStrokeWidth(1.7f * density);
        iconStrokePaint.setStyle(Paint.Style.STROKE);
        iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawCircle(cx, cy, r, iconStrokePaint);
        RectF smile = drawRectA;
        smile.set(cx - r * 0.5f, cy - r * 0.42f, cx + r * 0.5f, cy + r * 0.5f);
        canvas.drawArc(smile, 25f, 130f, false, iconStrokePaint);
        iconStrokePaint.setStyle(Paint.Style.FILL);
        float eyeR = 1.1f * density;
        canvas.drawCircle(cx - r * 0.36f, cy - r * 0.26f, eyeR, iconStrokePaint);
        canvas.drawCircle(cx + r * 0.36f, cy - r * 0.26f, eyeR, iconStrokePaint);
        iconStrokePaint.setStrokeWidth(prevW);
        iconStrokePaint.setStyle(prevStyle);
        iconStrokePaint.setStrokeCap(prevCap);
    }

    /** Centre of a corner mark of the given radius, following each key style's own corner curve. */
    private float[] emojiCornerCenter(RectF rect, float badgeR) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        // Tiny drawn face in the corner hints that a long-press on this key opens the emoji panel
        // — a small drawing like the key's other corner marks, not a real emoji character.
        // Placed in the top-right corner, well inside the key's edges so it never pokes outside it.
        // rect is the key's raw layout cell, before the per-style gap/inset AND corner rounding
        // that the visible key surface actually draws with — several styles (Pill, Glass, Outline,
        // Soft raised, Circles) round that corner enough that just clearing the straight edges
        // isn't enough; badgeCornerPos() follows the corner's own curve instead.
        float marginIn = 1.6f * density;
        float visLeft, visTop, visRight, visBottom, cornerR;
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {
            float w = rect.width(), h = rect.height();
            float d = Math.min(w, h) - 6f * density;
            cornerR = d / 2f;
            if (w <= h * 1.1f) {
                visLeft = cx - d / 2f; visTop = cy - d / 2f; visRight = cx + d / 2f; visBottom = cy + d / 2f;
            } else {
                float hpad = 3f * density;
                visLeft = rect.left + hpad; visTop = cy - d / 2f; visRight = rect.right - hpad; visBottom = cy + d / 2f;
            }
        } else {
            float[] inset = keyVisibleInsetTopRight(KeyType.LANGUAGE);
            visLeft = rect.left + inset[0]; visTop = rect.top + inset[1];
            visRight = rect.right - inset[0]; visBottom = rect.bottom - inset[1];
            cornerR = inset[2];
        }
        return badgeCornerPos(visLeft, visTop, visRight, visBottom, cornerR, badgeR, marginIn);
    }

    /** The emoji suggestion, drawn vibrant at full opacity in the key's top-right corner. */
    private void drawCornerEmojiSuggestion(Canvas canvas, RectF rect, String emoji) {
        float size = 9.8f * scaledDensity;
        float[] pos = emojiCornerCenter(rect, size * 0.5f);
        float prevSize = mainTextPaint.getTextSize();
        Paint.Align prevAlign = mainTextPaint.getTextAlign();
        int prevAlpha = mainTextPaint.getAlpha();
        mainTextPaint.setAlpha(255);
        mainTextPaint.setTextSize(size);
        mainTextPaint.setTextAlign(Paint.Align.CENTER);
        float baseline = pos[1] - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f;
        canvas.drawText(emoji, pos[0], baseline, mainTextPaint);
        mainTextPaint.setTextSize(prevSize);
        mainTextPaint.setTextAlign(prevAlign);
        mainTextPaint.setAlpha(prevAlpha);
    }

    private void drawEmojiBadge(Canvas canvas, RectF rect) {
        float badgeR = 4.5f * density;
        float[] badgePos = emojiCornerCenter(rect, badgeR);
        float bcx = badgePos[0], bcy = badgePos[1];
        float prevBadgeW = iconStrokePaint.getStrokeWidth();
        Paint.Style prevBadgeStyle = iconStrokePaint.getStyle();
        int prevBadgeColor = iconStrokePaint.getColor();
        // Colored like the small alt-character hint (k.sub) instead of the main key-glyph
        // color, so this badge reads as a subtle hint mark rather than a full icon.
        iconStrokePaint.setColor(subTextPaint.getColor());
        iconStrokePaint.setStrokeWidth(1.25f * density);
        iconStrokePaint.setStyle(Paint.Style.STROKE);
        canvas.drawCircle(bcx, bcy, badgeR, iconStrokePaint);

        // Same face as the emoji key's line icon (drawEmojiLineIcon), drawn small.
        Paint.Cap prevBadgeCap = iconStrokePaint.getStrokeCap();
        iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        RectF smileRect = drawRectA;
        smileRect.set(bcx - badgeR * 0.5f, bcy - badgeR * 0.42f, bcx + badgeR * 0.5f, bcy + badgeR * 0.5f);
        canvas.drawArc(smileRect, 25f, 130f, false, iconStrokePaint);
        iconStrokePaint.setStrokeCap(prevBadgeCap);

        iconStrokePaint.setStyle(Paint.Style.FILL);
        float eyeR = 0.6f * density;
        canvas.drawCircle(bcx - badgeR * 0.36f, bcy - badgeR * 0.26f, eyeR, iconStrokePaint);
        canvas.drawCircle(bcx + badgeR * 0.36f, bcy - badgeR * 0.26f, eyeR, iconStrokePaint);

        iconStrokePaint.setStrokeWidth(prevBadgeW);
        iconStrokePaint.setStyle(prevBadgeStyle);
        iconStrokePaint.setColor(prevBadgeColor);
    }

    /**
     * Drawn arrow-box + small "x" instead of the plain ⌫ glyph, so the box stays full key size
     * while only the x mark (a fixed small fraction of it) stays small — the two can't be sized
     * independently when it's a single rendered character.
     */
    private void drawBackspaceIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float r = 10.2f * density;
        float prevW = iconStrokePaint.getStrokeWidth();
        Paint.Style prevStyle = iconStrokePaint.getStyle();
        iconStrokePaint.setStrokeWidth(2.0f * density);
        iconStrokePaint.setStyle(Paint.Style.STROKE);

        Path body = iconScratchPath;
        body.reset();
        body.moveTo(cx + r * 0.72f, cy - r * 0.55f);
        body.lineTo(cx - r * 0.05f, cy - r * 0.55f);
        body.lineTo(cx - r * 0.75f, cy);
        body.lineTo(cx - r * 0.05f, cy + r * 0.55f);
        body.lineTo(cx + r * 0.72f, cy + r * 0.55f);
        body.close();
        canvas.drawPath(body, iconStrokePaint);

        float k = 1.2f * density;
        float xc = cx + r * 0.18f;
        canvas.drawLine(xc - k, cy - k, xc + k, cy + k, iconStrokePaint);
        canvas.drawLine(xc - k, cy + k, xc + k, cy - k, iconStrokePaint);

        iconStrokePaint.setStrokeWidth(prevW);
        iconStrokePaint.setStyle(prevStyle);
    }

    private void drawEmojiIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float r = 8.2f * density;
        float prevW = iconStrokePaint.getStrokeWidth();
        Paint.Style prevStyle = iconStrokePaint.getStyle();
        iconStrokePaint.setStrokeWidth(1.7f * density);
        iconStrokePaint.setStyle(Paint.Style.STROKE);

        canvas.drawCircle(cx, cy, r, iconStrokePaint);

        iconStrokePaint.setStyle(Paint.Style.FILL);
        float eyeR = 0.9f * density;
        float eyeOffsetX = r * 0.42f;
        float eyeOffsetY = r * 0.28f;
        canvas.drawCircle(cx - eyeOffsetX, cy - eyeOffsetY, eyeR, iconStrokePaint);
        canvas.drawCircle(cx + eyeOffsetX, cy - eyeOffsetY, eyeR, iconStrokePaint);

        iconStrokePaint.setStyle(Paint.Style.FILL);
        RectF smile = drawRectA;
        float smileR = r * 0.62f;
        smile.set(cx - smileR, cy - smileR * 0.35f, cx + smileR, cy + smileR * 1.15f);
        canvas.drawArc(smile, 25f, 130f, false, iconStrokePaint);

        iconStrokePaint.setStrokeWidth(prevW);
        iconStrokePaint.setStyle(prevStyle);
    }

    private float materialTopInsetDp(KeyType type, boolean soft) {
        if (soft) return 4.0f;
        boolean letterRowKey = type == KeyType.CHAR || type == KeyType.SHIFT || type == KeyType.BACKSPACE
                || type == KeyType.SYMBOLS_PAGE;
        boolean bottomRowKey = type == KeyType.SYMBOLS || type == KeyType.EMOJI || type == KeyType.LANGUAGE
                || type == KeyType.SPACE || type == KeyType.PERIOD || type == KeyType.ENTER;

        if (letterRowKey) return 5.5f;
        if (bottomRowKey) return 5.5f;
        return 4.0f;
    }

    private float materialBottomInsetDp(KeyType type, boolean soft) {
        if (soft) return 4.0f;
        boolean letterRowKey = type == KeyType.CHAR || type == KeyType.SHIFT || type == KeyType.BACKSPACE
                || type == KeyType.SYMBOLS_PAGE;
        return letterRowKey ? 5.5f : 4.0f;
    }

    /**
     * How far the key's actually-drawn surface sits inside its raw layout cell for the current
     * keyboard style, as {horizontalInset, topInset, cornerRadius} — mirrors the per-style insets
     * AND corner radius used in drawStyledKeyCell(). The radius matters on its own: several styles
     * (Pill, Glass, Outline, Soft raised) round their corners enough that a badge sitting just
     * inside the straight inset bounds can still fall outside the actual curved corner, since the
     * visible surface cuts inward near the corner by more than the plain edge margin. Not valid
     * for STYLE_CIRCLES, whose visible shape is a circle/pill rather than an inset rect — that
     * style is handled separately by its caller.
     */
    private float[] keyVisibleInsetTopRight(KeyType type) {
        final float gx = tabletKeyGapX;
        final float gy = tabletKeyGapY + (isNumericFieldMode ? -1.9f * density : 0f);
        switch (keyboardStyle) {
            case KeyboardPreferences.STYLE_GBOARD_MATERIAL:
                return new float[]{2.5f * density + gx, materialTopInsetDp(type, false) * density + gy, 9.5f * density};
            case KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND:
                return new float[]{2.6f * density + gx, materialTopInsetDp(type, true) * density + gy, 17f * density};
            case KeyboardPreferences.STYLE_GBOARD_BORDERLESS:
                return new float[]{3.0f * density + gx, 4.5f * density + gy, 13f * density};
            case KeyboardPreferences.STYLE_OUTLINED:
                return new float[]{3.2f * density + gx, 5.0f * density + gy, 11f * density};
            case KeyboardPreferences.STYLE_KEYCAP_3D:
                return new float[]{2.8f * density + gx, 3.2f * density + gy, 7.5f * density};
            case KeyboardPreferences.STYLE_SOFT_RAISED:
                return new float[]{2.6f * density + gx, 5.0f * density + gy, 12f * density};
            case KeyboardPreferences.STYLE_GLASS:
                return new float[]{2.8f * density + gx, 5.0f * density + gy, 10f * density};
            case KeyboardPreferences.STYLE_GBOARD_ROUNDED:
                return new float[]{2.6f * density + gx, 5.0f * density + gy, 6.5f * density};
            case KeyboardPreferences.STYLE_MODERN_PILL:
                return new float[]{3.2f * density + gx, 4.5f * density + gy, 14f * density};
            case KeyboardPreferences.STYLE_M3_BELKA_ROUNDED:
                return new float[]{2.8f * density + gx, 3.4f * density + gy, 15f * density};
            default:
                // BlackBerry frets: square keys with no inset, so corner marks (the ? on the
                // period key, the emoji face, letter hints) keep a little room from the lines.
                return new float[]{3.5f * density + gx, 4f * density + gy, 0f};
        }
    }

    /**
     * Where to center a circular badge of radius badgeR so it sits just inside the top-right
     * corner of a rounded rect [visLeft,visTop,visRight,visBottom] with corner radius cornerR —
     * following the corner's own curve (via its arc center) rather than just the straight edges,
     * so it works whether the corner is barely rounded or the shape is almost a full circle.
     */
    private float[] badgeCornerPos(float visLeft, float visTop, float visRight, float visBottom,
                                    float cornerR, float badgeR, float marginIn) {
        float visW = visRight - visLeft, visH = visBottom - visTop;
        float r = Math.min(cornerR, Math.min(visW, visH) / 2f);
        float bx, by;
        if (r <= badgeR + marginIn) {
            bx = visRight - badgeR - marginIn;
            by = visTop + badgeR + marginIn;
        } else {
            float arcCx = visRight - r, arcCy = visTop + r;
            float dist = r - badgeR - marginIn;
            float k = 0.70710678f; // sin(45°) == cos(45°)
            bx = arcCx + dist * k;
            by = arcCy - dist * k;
        }
        return new float[]{bx, by};
    }

    public void setVoiceListening(boolean listening) {
        if (voiceListening == listening) return;
        voiceListening = listening;
        long now = SystemClock.uptimeMillis();
        if (listening) {
            voiceStartTime = now;
            voiceLevelShown = 0f;
            java.util.Arrays.fill(voiceBarShown, 0f);
        } else {
            voiceStopTime = now;
            voiceLevelTarget = 0f;
        }
        invalidate();
    }

    public void setVoiceLevel(float level) {
        voiceLevelTarget = level;
    }

    // Voice typing: equalizer bars either side of the mic icon. They rise and fall with the
    // voice, ease toward their target so they never jitter, and never get taller than the
    // suggestion bar minus 4dp top and bottom (so they don't touch the keyboard's edges).
    private static final float[] VOICE_BAR_ENVELOPE = {0.55f, 0.8f, 1f, 1f, 0.8f, 0.55f};
    private static final float[] VOICE_BAR_SPEED = {5.1f, 6.3f, 7.4f, 6.7f, 5.6f, 4.8f};
    private final float[] voiceBarShown = new float[6];
    private final RectF voiceBarRect = new RectF();

    /** Bar color per theme: the theme's accent; grey like the letter keys on Matte black. */
    private int voiceBarColor() {
        if (themeMode == KeyboardPreferences.THEME_BLACKBERRY_DARK) return Color.parseColor("#8A8A8A");
        if (themeMode == KeyboardPreferences.THEME_NEO_RGB_LED) return primaryNeoAccentColor(rgbLedPalette, rgbSingleColor);
        return flyingBadgeBorderPaint.getColor();
    }

    private void drawVoiceBars(Canvas canvas, RectF rect, long now) {
        voiceLevelShown += (voiceLevelTarget - voiceLevelShown) * 0.25f;
        float t = (now - voiceStartTime) / 1000f;
        float breath = (float) (0.5 + 0.5 * Math.sin(t * 4.83f));
        float lvl = Math.max(voiceLevelShown, breath * 0.18f);
        float a;
        if (voiceListening) a = Math.min(1f, (now - voiceStartTime) / 150f);
        else a = Math.max(0f, 1f - (now - voiceStopTime) / (float) VOICE_FADE_MS);
        if (a <= 0f) return;

        float barW = 2.5f * density;
        float gap = 4.5f * density;
        float firstOffset = 8f * density;
        float minH = 3f * density;
        float maxH = Math.max(minH, rect.height() - 8f * density);
        float cx = rect.centerX(), cy = rect.centerY();

        boolean neo = isNeoRgbLedTheme();
        voicePulsePaint.setShader(null);
        if (!neo) {
            voicePulsePaint.setColor(voiceBarColor());
            voicePulsePaint.setAlpha((int) (255 * a));
        }
        for (int i = 0; i < 6; i++) {
            boolean left = i < 3;
            int k = left ? 2 - i : i - 3; // 0 = closest to the mic
            float wobble = 0.6f + 0.4f * (float) Math.sin(t * VOICE_BAR_SPEED[i] + i * 1.7f);
            float target = Math.min(1f, lvl * wobble * 1.15f) * VOICE_BAR_ENVELOPE[i];
            voiceBarShown[i] += (target - voiceBarShown[i]) * 0.3f;
            float h = minH + (maxH - minH) * voiceBarShown[i];
            float x = left ? cx - firstOffset - k * gap : cx + firstOffset + k * gap;
            if (neo) {
                int barCol = sampleNeoColorAt(x, cy);
                float glowPad = 1.4f * density;
                voiceBarRect.set(x - barW / 2f - glowPad, cy - h / 2f - glowPad, x + barW / 2f + glowPad, cy + h / 2f + glowPad);
                voicePulsePaint.setColor(barCol);
                voicePulsePaint.setAlpha(scaleRgbAlpha(Math.round(88f * a)));
                canvas.drawRoundRect(voiceBarRect, (barW / 2f) + glowPad, (barW / 2f) + glowPad, voicePulsePaint);

                voiceBarRect.set(x - barW / 2f, cy - h / 2f, x + barW / 2f, cy + h / 2f);
                voicePulsePaint.setAlpha(scaleRgbAlpha(Math.round(255f * a)));
                canvas.drawRoundRect(voiceBarRect, barW / 2f, barW / 2f, voicePulsePaint);
            } else {
                voiceBarRect.set(x - barW / 2f, cy - h / 2f, x + barW / 2f, cy + h / 2f);
                canvas.drawRoundRect(voiceBarRect, barW / 2f, barW / 2f, voicePulsePaint);
            }
        }
        voicePulsePaint.setShader(null);
    }

    private void applyLanguageMode() {
        List<String> enabled = prefs.getEnabledLanguages();
        // Only one language enabled -- it must be that one, however many languages used to
        // be enabled. Otherwise, if the active language got disabled from under it (settings
        // changed while the keyboard was open), fall back to the first enabled one; if the
        // active language is still enabled, leave it exactly as the user left it.
        String want = enabled.size() == 1 ? enabled.get(0)
                : (enabled.contains(currentLangCode) ? currentLangCode : enabled.get(0));
        if (want.equals(currentLangCode)) return;
        setCurrentLanguage(want);
        isShift = false;
        isCapsLock = false;
        if (listener != null) listener.onLanguageChanged(isArabic);
    }

    private void drawMicIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        RectF body = drawRectA;
        body.set(cx - 3.5f * density, cy - 9.2f * density, cx + 3.5f * density, cy + 2.6f * density);
        RectF arc = drawRectC;
        arc.set(cx - 6.8f * density, cy - 5.4f * density, cx + 6.8f * density, cy + 8.0f * density);

        if (isNeoRgbLedTheme()) {
            float prevGlowW = rgbGlowPaint.getStrokeWidth();
            int prevGlowA = rgbGlowPaint.getAlpha();
            Paint.Cap prevCap = rgbGlowPaint.getStrokeCap();
            rgbGlowPaint.setStrokeCap(Paint.Cap.ROUND);
            rgbGlowPaint.setStrokeWidth(3.4f * density);
            rgbGlowPaint.setAlpha(Math.min(135, Math.round(prevGlowA * 1.45f + 22f)));
            canvas.drawRoundRect(body, 3.5f * density, 3.5f * density, rgbGlowPaint);
            canvas.drawArc(arc, 0f, 180f, false, rgbGlowPaint);
            canvas.drawLine(cx, cy + 8.0f * density, cx, cy + 9.8f * density, rgbGlowPaint);
            canvas.drawLine(cx - 3.6f * density, cy + 9.8f * density, cx + 3.6f * density, cy + 9.8f * density, rgbGlowPaint);
            rgbGlowPaint.setStrokeCap(prevCap);
            rgbGlowPaint.setStrokeWidth(prevGlowW);
            rgbGlowPaint.setAlpha(prevGlowA);
        }

        float prevW = iconStrokePaint.getStrokeWidth();
        Paint.Style prevStyle = iconStrokePaint.getStyle();
        iconStrokePaint.setStrokeWidth(1.7f * density);
        iconStrokePaint.setStyle(Paint.Style.STROKE);

        canvas.drawRoundRect(body, 3.5f * density, 3.5f * density, iconStrokePaint);
        canvas.drawArc(arc, 0f, 180f, false, iconStrokePaint);

        canvas.drawLine(cx, cy + 8.0f * density, cx, cy + 9.8f * density, iconStrokePaint);
        canvas.drawLine(cx - 3.6f * density, cy + 9.8f * density, cx + 3.6f * density, cy + 9.8f * density, iconStrokePaint);

        iconStrokePaint.setStrokeWidth(prevW);
        iconStrokePaint.setStyle(prevStyle);
    }

    private void drawImageIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float hw = 8.2f * density;
        float hh = 6.6f * density;
        float prevW = iconStrokePaint.getStrokeWidth();
        Paint.Style prevStyle = iconStrokePaint.getStyle();
        iconStrokePaint.setStrokeWidth(1.7f * density);
        iconStrokePaint.setStyle(Paint.Style.STROKE);
        RectF frame = drawRectA;
        frame.set(cx - hw, cy - hh, cx + hw, cy + hh);
        canvas.drawRoundRect(frame, 2.4f * density, 2.4f * density, iconStrokePaint);
        iconStrokePaint.setStrokeWidth(1.4f * density);
        canvas.drawCircle(cx - hw * 0.42f, cy - hh * 0.35f, 1.5f * density, iconStrokePaint);
        canvas.drawLine(cx - hw + 1.5f * density, cy + hh - 1.8f * density, cx - hw * 0.1f, cy - 0.2f * density, iconStrokePaint);
        canvas.drawLine(cx - hw * 0.1f, cy - 0.2f * density, cx + hw * 0.35f, cy + hh * 0.4f, iconStrokePaint);
        canvas.drawLine(cx + hw * 0.1f, cy + hh * 0.1f, cx + hw * 0.5f, cy - hh * 0.2f, iconStrokePaint);
        canvas.drawLine(cx + hw * 0.5f, cy - hh * 0.2f, cx + hw - 1.5f * density, cy + hh - 1.8f * density, iconStrokePaint);
        iconStrokePaint.setStrokeWidth(prevW);
        iconStrokePaint.setStyle(prevStyle);
    }

    private final RectF undoArcRect = new RectF();

    /** Undo arrow: arrowhead pointing back, a short shaft and a rounded hook (same direction in every language). */
    private void drawUndoIcon(Canvas canvas, float cx, float cy, float size, boolean mirror) {
        if (mirror) canvas.scale(-1f, 1f, cx, cy);
        float s = size;
        float prevW = iconStrokePaint.getStrokeWidth();
        Paint.Style prevStyle = iconStrokePaint.getStyle();
        Paint.Cap prevCap = iconStrokePaint.getStrokeCap();
        Paint.Join prevJoin = iconStrokePaint.getStrokeJoin();
        iconStrokePaint.setStyle(Paint.Style.STROKE);
        iconStrokePaint.setStrokeWidth(1.7f * density);
        iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        iconStrokePaint.setStrokeJoin(Paint.Join.ROUND);

        float tipX = cx - 0.40f * s, shaftY = cy - 0.16f * s;
        float hookX = cx + 0.12f * s, r = 0.24f * s;
        Path p = iconScratchPath;
        p.reset();
        p.moveTo(tipX, shaftY);
        p.lineTo(hookX, shaftY);
        undoArcRect.set(hookX - r, shaftY, hookX + r, shaftY + 2f * r);
        p.arcTo(undoArcRect, -90f, 180f, false);
        p.lineTo(cx - 0.14f * s, shaftY + 2f * r);
        canvas.drawPath(p, iconStrokePaint);

        float head = 0.20f * s;
        p.reset();
        p.moveTo(tipX + head, shaftY - head);
        p.lineTo(tipX, shaftY);
        p.lineTo(tipX + head, shaftY + head);
        canvas.drawPath(p, iconStrokePaint);

        iconStrokePaint.setStrokeWidth(prevW);
        iconStrokePaint.setStyle(prevStyle);
        iconStrokePaint.setStrokeCap(prevCap);
        iconStrokePaint.setStrokeJoin(prevJoin);
    }

    private void drawClipboardMenuIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float hw = 7.6f * density;
        float hh = 9.2f * density;
        float prevW = iconStrokePaint.getStrokeWidth();
        iconStrokePaint.setStrokeWidth(1.7f * density);

        RectF board = drawRectA;
        board.set(cx - hw, cy - hh + 2f * density, cx + hw, cy + hh);
        canvas.drawRoundRect(board, 2.6f * density, 2.6f * density, iconStrokePaint);

        Paint.Style prevStyle = iconStrokePaint.getStyle();
        iconStrokePaint.setStyle(Paint.Style.FILL);
        RectF clip = drawRectA;
        clip.set(cx - 3.6f * density, cy - hh, cx + 3.6f * density, cy - hh + 4.6f * density);
        canvas.drawRoundRect(clip, 1.8f * density, 1.8f * density, iconStrokePaint);
        iconStrokePaint.setStyle(prevStyle);

        iconStrokePaint.setStrokeWidth(1.4f * density);
        canvas.drawLine(cx - 3.8f * density, cy + 0.2f * density, cx + 3.8f * density, cy + 0.2f * density, iconStrokePaint);
        canvas.drawLine(cx - 3.8f * density, cy + 3.6f * density, cx + 1.8f * density, cy + 3.6f * density, iconStrokePaint);
        iconStrokePaint.setStrokeWidth(prevW);
    }

    private void drawToolbarIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float halfW = 8f * density;
        float gap = 4.6f * density;
        if (isNeoRgbLedTheme()) {
            float prevGlowW = rgbGlowPaint.getStrokeWidth();
            int prevGlowA = rgbGlowPaint.getAlpha();
            Paint.Cap prevCap = rgbGlowPaint.getStrokeCap();
            rgbGlowPaint.setStrokeCap(Paint.Cap.ROUND);
            rgbGlowPaint.setStrokeWidth(3.3f * density);
            rgbGlowPaint.setAlpha(Math.min(135, Math.round(prevGlowA * 1.45f + 22f)));
            canvas.drawLine(cx - halfW, cy - gap, cx + halfW, cy - gap, rgbGlowPaint);
            canvas.drawLine(cx - halfW, cy, cx + halfW, cy, rgbGlowPaint);
            canvas.drawLine(cx - halfW, cy + gap, cx + halfW, cy + gap, rgbGlowPaint);
            rgbGlowPaint.setStrokeCap(prevCap);
            rgbGlowPaint.setStrokeWidth(prevGlowW);
            rgbGlowPaint.setAlpha(prevGlowA);
        }
        float prevW = iconStrokePaint.getStrokeWidth();
        iconStrokePaint.setStrokeWidth(1.6f * density);
        canvas.drawLine(cx - halfW, cy - gap, cx + halfW, cy - gap, iconStrokePaint);
        canvas.drawLine(cx - halfW, cy, cx + halfW, cy, iconStrokePaint);
        canvas.drawLine(cx - halfW, cy + gap, cx + halfW, cy + gap, iconStrokePaint);
        iconStrokePaint.setStrokeWidth(prevW);
    }

    /** M3 Belka soft pill badge behind toolbar icons (zero allocations). */
    private void drawBelkaToolbarBadge(Canvas canvas, RectF rect, boolean pressed) {
        float padX = 5f * density;
        float padY = 5f * density;
        drawRectA.set(rect.left + padX, rect.top + padY, rect.right - padX, rect.bottom - padY);
        float r = drawRectA.height() / 2f;
        Paint p = pressed ? sugFlashPaint : keySpecialBgPaint;
        int prevAlpha = p.getAlpha();
        if (!pressed) p.setAlpha(Math.min(210, prevAlpha));
        canvas.drawRoundRect(drawRectA, r, r, p);
        p.setAlpha(prevAlpha);
    }

    // Reused by the icon drawing below instead of a new Path/Paint on every frame.
    private final Path iconScratchPath = new Path();
    private final Paint shiftArrowPaint = newShiftArrowPaint();

    private static Paint newShiftArrowPaint() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        return p;
    }

    private void drawShiftKeyIcon(Canvas canvas, RectF rect) {
        int prevColor = mainTextPaint.getColor();
        int color = (isCapsLock || isShift) ? 0xFF3B82F6 : prevColor;
        float u = density * 1.08f;
        float cx = rect.centerX();
        float cy = rect.centerY() + 1f * density;
        Path arrow = iconScratchPath;
        arrow.reset();
        arrow.moveTo(cx, cy - 7.5f * u);
        arrow.lineTo(cx + 7.5f * u, cy + 0.5f * u);
        arrow.lineTo(cx + 3.8f * u, cy + 0.5f * u);
        arrow.lineTo(cx + 3.8f * u, cy + 6.6f * u);
        arrow.lineTo(cx - 3.8f * u, cy + 6.6f * u);
        arrow.lineTo(cx - 3.8f * u, cy + 0.5f * u);
        arrow.lineTo(cx - 7.5f * u, cy + 0.5f * u);
        arrow.close();
        Paint ap = shiftArrowPaint;
        ap.setStrokeWidth(2.0f * density);
        ap.setColor(color);
        canvas.drawPath(arrow, ap);

        if (isCapsLock) {
            float lineHalfW = 9f * density;
            canvas.drawLine(rect.centerX() - lineHalfW, rect.top + 8f * density, rect.centerX() + lineHalfW, rect.top + 8f * density, shiftActiveAccentPaint);
        } else if (isShift) {
            float dotR = 2.2f * density;
            canvas.drawCircle(rect.centerX(), rect.top + 8f * density, dotR, shiftActiveAccentPaint);
        }

    }

    // The suggestion bar is redrawn on every key press while its words rarely change, so the
    // fitted (shortened) words are kept and measured again only when the word, the room or the
    // text style changes.
    private final java.util.HashMap<String, String> ellipsizeCache = new java.util.HashMap<>();

    private String ellipsizeWord(String text, float maxWidth, Paint paint) {
        if (text == null) return "";
        if (text.isEmpty()) return text;
        String key = text + '\u0000' + Math.round(maxWidth) + '|' + Math.round(paint.getTextSize() * 10f)
                + '|' + System.identityHashCode(paint.getTypeface()) + '|' + paint.getLetterSpacing();
        String cached = ellipsizeCache.get(key);
        if (cached != null) return cached;
        String fitted = ellipsizeWordMeasured(text, maxWidth, paint);
        if (ellipsizeCache.size() > 200) ellipsizeCache.clear();
        ellipsizeCache.put(key, fitted);
        return fitted;
    }

    private String ellipsizeWordMeasured(String text, float maxWidth, Paint paint) {
        if (paint.measureText(text) <= maxWidth) return text;
        String ellipsis = "…";
        int len = text.length();
        while (len > 1 && paint.measureText(text.substring(0, len) + ellipsis) > maxWidth) {
            len--;
        }
        return text.substring(0, len) + ellipsis;
    }

    public void setEnterActionIcon(int actionId) {
        if (this.enterActionId != actionId) {
            this.enterActionId = actionId;
            invalidate();
        }
    }

    private void drawLargeEnterIcon(Canvas canvas, RectF rect) {
        switch (enterActionId) {
            case android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH:
                drawSearchIcon(canvas, rect); return;
            case android.view.inputmethod.EditorInfo.IME_ACTION_GO:
                drawArrowRightIcon(canvas, rect); return;
            case android.view.inputmethod.EditorInfo.IME_ACTION_DONE:
                drawCheckIcon(canvas, rect); return;
            case android.view.inputmethod.EditorInfo.IME_ACTION_SEND:
                drawSendIcon(canvas, rect); return;
            case android.view.inputmethod.EditorInfo.IME_ACTION_NEXT:
                drawArrowRightIcon(canvas, rect); return;
            default:
                break;
        }
        float cx = rect.centerX();
        float cy = rect.centerY();
        float halfW = 12.0f * density;
        float halfH = 7.8f * density;
        float arrowHead = 5.8f * density;

        Path path = iconScratchPath;
        path.reset();
        path.moveTo(cx + halfW, cy - halfH);
        path.lineTo(cx + halfW, cy + 2f * density);
        path.lineTo(cx - halfW, cy + 2f * density);

        path.moveTo(cx - halfW + arrowHead, cy + 2f * density - arrowHead);
        path.lineTo(cx - halfW, cy + 2f * density);
        path.lineTo(cx - halfW + arrowHead, cy + 2f * density + arrowHead);

        canvas.drawPath(path, enterArrowPaint);
    }

    private void drawSearchIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX() - 1.5f * density;
        float cy = rect.centerY() - 1.5f * density;
        float r = 6.2f * density;
        canvas.drawCircle(cx, cy, r, enterArrowPaint);
        float hx1 = cx + r * 0.72f, hy1 = cy + r * 0.72f;
        canvas.drawLine(hx1, hy1, hx1 + 5.5f * density, hy1 + 5.5f * density, enterArrowPaint);
    }

    private void drawCheckIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        Path path = iconScratchPath;
        path.reset();
        path.moveTo(cx - 9f * density, cy);
        path.lineTo(cx - 2.5f * density, cy + 6.5f * density);
        path.lineTo(cx + 9f * density, cy - 7f * density);
        canvas.drawPath(path, enterArrowPaint);
    }

    private void drawArrowRightIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float halfW = 9f * density;
        float head = 6f * density;
        boolean rtl = isRtlScript();
        float dir = rtl ? -1f : 1f;
        Path path = iconScratchPath;
        path.reset();
        path.moveTo(cx - dir * halfW, cy);
        path.lineTo(cx + dir * halfW, cy);
        path.moveTo(cx + dir * (halfW - head), cy - head);
        path.lineTo(cx + dir * halfW, cy);
        path.lineTo(cx + dir * (halfW - head), cy + head);
        canvas.drawPath(path, enterArrowPaint);
    }

    private void drawSendIcon(Canvas canvas, RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        boolean rtl = isRtlScript();
        float dir = rtl ? -1f : 1f;
        Path path = iconScratchPath;
        path.reset();
        path.moveTo(cx - dir * 8.5f * density, cy - 6.5f * density);
        path.lineTo(cx + dir * 9f * density, cy);
        path.lineTo(cx - dir * 8.5f * density, cy + 6.5f * density);
        path.lineTo(cx - dir * 2.5f * density, cy);
        path.close();
        Paint.Style prevStyle = enterArrowPaint.getStyle();
        enterArrowPaint.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, enterArrowPaint);
        enterArrowPaint.setStyle(prevStyle);
    }

    // Letters that can follow the word being typed (folded), and how to fold a key's letter the
    // same way. Set by the service after each prediction; cleared on every key tap.
    private volatile java.util.Set<String> touchHintLetters;
    private volatile java.util.function.Function<String, String> touchHintFold;
    // A touch this close to the edge shared with the next key (part of the key width) can go to
    // that key when only its letter continues a known word. Kept narrow so a clear touch on a
    // key always types that key.
    private static final float SMART_TOUCH_EDGE = 0.08f;
    // After a moved touch is deleted with Backspace, the next letter is typed exactly where it is
    // touched, so the person can always type the letter they meant.
    private boolean smartTouchJustMoved = false;
    private boolean lastTapWasSmartTouch = false;
    private boolean smartTouchOffOnce = false;

    public void setTouchHint(java.util.Set<String> letters, java.util.function.Function<String, String> fold) {
        touchHintFold = fold;
        touchHintLetters = letters;
    }

    public void clearTouchHint() {
        touchHintLetters = null;
    }

    // Words above the letters (optional). Kept in its own class and drawn over the picture of the
    // keys, so it never touches the suggestion bar or makes the keys be drawn again.
    private final KeyWordOverlay keyWords = new KeyWordOverlay();
    /** How far up a flick must go to type a word above the letters. */
    private static final float KEY_WORD_FLICK_DP = 65f;
    /** As on the BlackBerry keyboard: words in the same row keep this much space between them. */
    private static final float KEY_WORD_MIN_GAP_X_DP = 20.8f;
    private static final float KEY_WORD_MIN_GAP_Y_DP = 27.5f;

    /** words: the three slots first, then the next-best words (slots = how many are slots). */
    public void setKeyWords(List<String> words, int slots, String prefix, java.util.function.Function<String, String> fold) {
        if (isSymbols || isNumericFieldMode) {
            if (!keyWords.isEmpty()) { keyWords.clear(); invalidate(); }
            return;
        }
        setupKeyWordPaint();
        final Paint wp = keyWords.paint;
        final int viewW = getWidth() > 0 ? getWidth() : Integer.MAX_VALUE / 2;
        final float pad = 3f * density;
        final float gapX = KEY_WORD_MIN_GAP_X_DP * density, gapY = KEY_WORD_MIN_GAP_Y_DP * density;
        // Two words clash when their labels (as drawn) come closer than the BlackBerry minimum.
        keyWords.set(words, slots, prefix, fold, rows, (k1, w1, k2, w2) -> {
            if (Math.abs(k1.rect.top - k2.rect.top) >= gapY) return false;
            float[] a = keyWords.labelSpan(k1, w1, viewW, pad), b = keyWords.labelSpan(k2, w2, viewW, pad);
            float gap = Math.max(a[0], b[0]) - Math.min(a[1], b[1]);
            return gap < gapX;
        });
        invalidate();
    }

    public void clearKeyWords() {
        if (keyWords.isEmpty()) return;
        keyWords.clear();
        invalidate();
    }

    private void setupKeyWordPaint() {
        Paint p = keyWords.paint;
        // 14sp at the default suggestion text level (2, x1.16), growing and shrinking with that setting.
        p.setTextSize(14f * scaledDensity * sugTextScale / 1.16f);
        p.setTypeface(mainTextPaint.getTypeface());
    }

    private void drawKeyWords(Canvas canvas) {
        if (keyWords.isEmpty() || isSymbols || isNumericFieldMode) return;
        setupKeyWordPaint();
        Paint p = keyWords.paint;
        // As on the BlackBerry keyboard: light beige words, the typed part white, on a soft black
        // shadow so they read over any key (a touch lighter than its 3dp shadow).
        // Light themes (dark letters) get the same look turned over: grey words, the typed part
        // black, on a soft white glow, since beige and white do not read on light keys.
        boolean lightTheme = KeyWordOverlay.isDark(mainTextPaint.getColor());
        keyWords.setLightTheme(lightTheme);
        p.setColor(lightTheme ? KeyWordOverlay.WORD_COLOR_LIGHT : KeyWordOverlay.WORD_COLOR);
        p.setShadowLayer(2.5f * density, 0f, 0f, lightTheme ? 0xE6FFFFFF : 0xE6000000);
        p.setTextAlign(Paint.Align.LEFT);
        keyWords.draw(canvas, getWidth(), 3f * density);
    }

    private static String singleLetter(KeyDef k) {
        if (k == null || k.type != KeyType.CHAR || k.main == null || k.main.isEmpty()) return null;
        int cp = k.main.codePointAt(0);
        if (Character.charCount(cp) != k.main.length() || !Character.isLetter(cp)) return null;
        return k.main;
    }

    /**
     * A touch on the edge between two letter keys goes to the neighbour only when the touched
     * letter continues no known word and the neighbour's letter does (e.g. "th" + a touch on the
     * edge of r and e gives "the"). Every other touch is left exactly where it landed.
     */
    private KeyDef smartTouch(KeyDef k, float x) {
        smartTouchJustMoved = false;
        if (smartTouchOffOnce && singleLetter(k) != null) {
            smartTouchOffOnce = false;
            return k;
        }
        java.util.Set<String> ok = touchHintLetters;
        java.util.function.Function<String, String> fold = touchHintFold;
        if (ok == null || ok.isEmpty() || fold == null || isSymbols || splitDuplicateKeys.contains(k)) return k;
        String kl = singleLetter(k);
        if (kl == null || ok.contains(fold.apply(kl))) return k;
        float w = k.rect.width();
        if (w <= 0f) return k;
        float rel = (x - k.rect.left) / w;
        int dir = rel < SMART_TOUCH_EDGE ? -1 : rel > 1f - SMART_TOUCH_EDGE ? 1 : 0;
        if (dir == 0) return k;
        for (List<KeyDef> row : rows) {
            int i = row.indexOf(k);
            if (i < 0) continue;
            int j = i + dir;
            if (j < 0 || j >= row.size()) return k;
            KeyDef n = row.get(j);
            String nl = singleLetter(n);
            if (nl != null && ok.contains(fold.apply(nl))) {
                smartTouchJustMoved = true;
                return n;
            }
            return k;
        }
        return k;
    }

    private KeyDef findKeyAt(float x, float y) {
        for (KeyDef dup : splitDuplicateKeys) {
            if (dup.rect.contains(x, y)) return dup;
        }
        for (List<KeyDef> row : rows) {
            for (KeyDef k : row) {
                if (k.rect.contains(x, y)) return k;
            }
        }
        // A touch in the small gap under the suggestion bar belongs to the top row of keys.
        float sugB = getSuggestionBarHeight();
        if (y > sugB && y <= sugB + barKeyGapPx() + 0.5f && !rows.isEmpty()) {
            for (KeyDef dup : splitDuplicateKeys) {
                if (dup.rect.contains(x, dup.rect.top + 1f)) return dup;
            }
            for (KeyDef k : rows.get(0)) {
                if (k.rect.contains(x, k.rect.top + 1f)) return k;
            }
        }
        return null;
    }

    private int getHorizontalSuggestionZone(float x) {
        if (getWidth() <= 0) return 1;
        float ratio = Math.max(0f, Math.min(0.999f, x / (float) getWidth()));
        return (int) Math.floor(ratio * 3f);
    }

    private int getClickedSuggestionSlot(float x) {
        for (int i = 0; i < 3; i++) {
            if (x >= suggestionRects[i].left && x <= suggestionRects[i].right) {
                return i;
            }
        }

        return x < suggestionRects[0].left ? 0 : (x > suggestionRects[2].right ? 2 : 1);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        float sugBottom = getSuggestionBarHeight();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:

                activePointerId = event.getPointerId(0);
                multiTouchResolved = false;

                if (isLongPressPopupVisible && longPressAwaitingTap) {
                    if (longPressPopupBoxRect.contains(x, y)) {
                        int idx = findLongPressOptionIndexAtX(x);
                        if (idx >= 0 && idx < longPressOptions.size()) {
                            String chosenAlt = longPressOptions.get(idx);
                            vibrateTap(false);
                            soundController.playKeyClick();
                            commitLongPressChoice(chosenAlt);
                        }
                        isLongPressPopupVisible = false;
                        longPressAwaitingTap = false;
                        invalidate();
                        return true;
                    } else {

                        isLongPressPopupVisible = false;
                        longPressAwaitingTap = false;
                        invalidate();
                    }
                }

                startX = x;
                startY = y;
                lastTouchX = x;
                lastTouchY = y;
                isDragging = false;
                longPressConsumed = false;
                suggestionLongPressConsumed = false;
                touchDownSuggestionSlot = -1;
                touchedContextChipIndex = -1;
                fontBadgePressed = false;
                menuButtonPressed = false;
                micButtonPressed = false;
                touchDownKey = null;
                visualPressedKey = null;
                activePreviewKey = null;
                spaceCursorModeActive = false;
                glidePoints.clear();
                glideDistinctKeys.clear();
                glideEligible = false;
                glideTrailActive = false;
                glideMinX = x;
                glideMaxX = x;
                glideMinY = y;
                glideMaxY = y;
                glideLastAnchorX = x;
                glideLastDirX = 0;
                glideHasXReversal = false;
                handler.removeCallbacks(spaceCursorHoldRunnable);
                handler.removeCallbacks(spacePickerRunnable);

                if (isResizeDragMode) {
                    return true;
                }

                if (voiceEnabled && micButtonRect.contains(x, y)) {
                    micButtonPressed = true;
                    spawnTapWaveAt(micButtonRect.centerX(), micButtonRect.centerY());
                    vibrateTap(false);
                    soundController.playKeyClick();
                    invalidate();
                    return true;
                }

                if (menuButtonRect.contains(x, y)) {
                    menuButtonPressed = true;
                    spawnTapWaveAt(menuButtonRect.centerX(), menuButtonRect.centerY());
                    vibrateTap(false);
                    soundController.playKeyClick();
                    invalidate();
                    return true;
                }

                if (!fontBadgeRect.isEmpty() && !activeFontBadge.isEmpty() && fontBadgeRect.contains(x, y)) {
                    fontBadgePressed = true;
                    spawnTapWaveAt(fontBadgeRect.centerX(), fontBadgeRect.centerY());
                    vibrateTap(false);
                    soundController.playKeyClick();
                    invalidate();
                    return true;
                }

                if (!contextChips.isEmpty() && y <= sugBottom) {
                    for (int ci = 0; ci < contextChipRects.size() && ci < contextChips.size(); ci++) {
                        if (contextChipRects.get(ci).contains(x, y)) {
                            touchedContextChipIndex = ci;
                            spawnTapWaveAt(contextChipRects.get(ci).centerX(), contextChipRects.get(ci).centerY());
                            vibrateTap(false);
                            soundController.playKeyClick();
                            invalidate();
                            return true;
                        }
                    }
                    return true;
                }

                if (y <= sugBottom) {
                    touchDownSuggestionSlot = getClickedSuggestionSlot(x);
                    if (touchDownSuggestionSlot >= 0 && touchDownSuggestionSlot < suggestionRects.length) {
                        RectF sr = suggestionRects[touchDownSuggestionSlot];
                        spawnTapWaveAt(sr.centerX(), sr.centerY());
                    }
                    suggestionTouchDownTime = SystemClock.uptimeMillis();
                    handler.postDelayed(suggestionLongPressRunnable, prefs.getLongPressDelayMs());
                    return true;
                }

                touchDownKey = findKeyAt(x, y);
                if (touchDownKey != null) touchDownKey = smartTouch(touchDownKey, x);
                if (touchDownKey != null && forgivingLongPress(touchDownKey) && gestureInsideDp > 0f
                        && y > getHeight() - gestureInsideDp * density) {
                    touchDownKey = null;
                }
                if (touchDownKey != null) {
                    if (touchDownKey.type == KeyType.CHAR && isGlideModeEligible() && touchDownKey.main != null) {
                        glideEligible = true;
                        glidePoints.add(new BkeyGlideDecoder.TouchPoint(x, y));
                        glideDistinctKeys.add(touchDownKey.main.toLowerCase(isTurkish ? TURKISH : Locale.ROOT));
                    }
                    visualPressedKey = touchDownKey;
                    spawnTapWave(touchDownKey);
                    triggerTapFx(touchDownKey);
                    if (prefs.isKeyBounceAnimationEnabled()) {
                        bounceKey = touchDownKey;
                        bounceStartTime = SystemClock.uptimeMillis();
                    }
                    if (prefs.isKeyPreviewPopupEnabled()
                            && (touchDownKey.type == KeyType.CHAR || touchDownKey.type == KeyType.PERIOD)) {

                        activePreviewKey = touchDownKey;
                    }
                    invalidate();
                    vibrateTap(false);
                    if (touchDownKey.type == KeyType.BACKSPACE) {
                        soundController.playBackspaceClick();
                    } else if (touchDownKey.type == KeyType.ENTER) {
                        soundController.playEnterKeyClick();
                    } else {
                        soundController.playKeyClick();
                    }

                    if (touchDownKey.type == KeyType.BACKSPACE) {
                        backspaceHeld = false;
                        backspaceRepeatStartUptime = SystemClock.uptimeMillis();
                        backspaceRepeatDelayMs = BACKSPACE_REPEAT_BASE_MS;
                        lastBackspaceFeedbackUptime = 0L;
                        handler.postDelayed(repeatBackspaceRunnable, 380L);
                    } else if (touchDownKey.type == KeyType.CHAR || touchDownKey.type == KeyType.PERIOD || touchDownKey.type == KeyType.SHIFT || touchDownKey.type == KeyType.LANGUAGE || touchDownKey.type == KeyType.EMOJI) {
                        long lpDelay = prefs.getLongPressDelayMs();
                        if (forgivingLongPress(touchDownKey)) lpDelay = Math.min(lpDelay, 220L);
                        handler.postDelayed(longPressRunnable, lpDelay);
                    } else if (touchDownKey.type == KeyType.SPACE && prefs.isSpaceCursorDragEnabled()) {
                        spaceCursorModeActive = false;

                        handler.postDelayed(spaceCursorHoldRunnable, 180L);
                    }
                    if (touchDownKey != null && touchDownKey.type == KeyType.SPACE) {
                        spaceCursorStepped = false;
                        handler.postDelayed(spacePickerRunnable, SPACE_PICKER_HOLD_MS);
                    }
                }
                return true;

            case MotionEvent.ACTION_POINTER_DOWN: {
                if (isResizeDragMode) {
                    return true;
                }
                if (multiTouchResolved) {
                    // Fast typing can keep a finger down the whole time, so a third (or later)
                    // overlapping touch is typed right away at its own position. Moves and lifts
                    // stay ignored, so this never turns into a swipe.
                    int newIndex = event.getActionIndex();
                    float nx = event.getX(newIndex);
                    float ny = event.getY(newIndex);
                    if (ny > sugBottom) {
                        KeyDef newKey = findKeyAt(nx, ny);
                        if (newKey != null) {
                            spawnTapWave(newKey);
                            triggerTapFx(newKey);
                            bounceKey = newKey;
                            bounceStartTime = SystemClock.uptimeMillis();
                            vibrateTap(false);
                            if (newKey.type == KeyType.BACKSPACE) {
                                soundController.playBackspaceClick();
                            } else if (newKey.type == KeyType.ENTER) {
                                soundController.playEnterKeyClick();
                            } else {
                                soundController.playKeyClick();
                            }
                            handleKeyTap(newKey);
                            invalidate();
                        }
                    }
                    return true;
                }

                handler.removeCallbacks(longPressRunnable);
                handler.removeCallbacks(repeatBackspaceRunnable);
                handler.removeCallbacks(suggestionLongPressRunnable);
                handler.removeCallbacks(spaceCursorHoldRunnable);
                handler.removeCallbacks(spacePickerRunnable);

                if (isLongPressPopupVisible) {
                    isLongPressPopupVisible = false;
                    longPressAwaitingTap = false;
                } else if (touchDownKey != null && !isDragging && !longPressConsumed) {
                    // Its vibration and click already played when that finger landed.
                    KeyDef primaryKey = touchDownKey;
                    handleKeyTap(primaryKey);
                }

                touchDownKey = null;
                visualPressedKey = null;
                activePreviewKey = null;
                isDragging = false;
                spaceCursorModeActive = false;

                int secondaryIndex = event.getActionIndex();
                float sx = event.getX(secondaryIndex);
                float sy = event.getY(secondaryIndex);
                if (sy > sugBottom) {
                    KeyDef secondaryKey = findKeyAt(sx, sy);
                    if (secondaryKey != null) {
                        spawnTapWave(secondaryKey);
                        triggerTapFx(secondaryKey);
                        bounceKey = secondaryKey;
                        bounceStartTime = SystemClock.uptimeMillis();
                        vibrateTap(false);
                        if (secondaryKey.type == KeyType.BACKSPACE) {
                            soundController.playBackspaceClick();
                        } else if (secondaryKey.type == KeyType.ENTER) {
                            soundController.playEnterKeyClick();
                        } else {
                            soundController.playKeyClick();
                        }
                        handleKeyTap(secondaryKey);
                    }
                }

                multiTouchResolved = true;
                invalidate();
                return true;
            }

            case MotionEvent.ACTION_POINTER_UP:
                // The lifted finger was already resolved as its own tap the moment the
                // overlap was first detected (ACTION_POINTER_DOWN above); there is
                // nothing left to do for it now, and reading its position here would
                // risk the same pointer-index mixup this is meant to avoid.
                return true;

            case MotionEvent.ACTION_MOVE:
                if (multiTouchResolved) {
                    return true;
                }
                lastTouchX = x;
                lastTouchY = y;
                float dxMove = x - startX;
                float dyMove = y - startY;

                if (isLongPressPopupVisible && !longPressAwaitingTap) {
                    if (Math.abs(dxMove) > 8f * density || longPressPopupBoxRect.contains(x, y)) {
                        hasSlidDuringLongPress = true;

                        // One option per ~0.8 cell of finger travel, shrunk when needed so the last
                        // option is always reachable before the screen edge (either side).
                        int last = Math.max(1, longPressOptions.size() - 1);
                        float stepW = longPressCellW * 0.8f;
                        // Mirrored (right-edge key): sliding left moves to the next option.
                        float dir = longPressMirror ? -1f : 1f;
                        float d = (x - longPressDragBaseX) * dir;
                        boolean towardRight = (x >= longPressDragBaseX);
                        float room = towardRight
                                ? (getWidth() - 24f * density - longPressDragBaseX)
                                : (longPressDragBaseX - 24f * density);
                        if (room > 0f) stepW = Math.min(stepW, room / last);
                        stepW = Math.max(stepW, 8f * density);
                        int steps = Math.round(d / stepW);
                        int newIdx = Math.max(0, Math.min(longPressOptions.size() - 1, longPressBaseIndex + steps));
                        if (newIdx != longPressHighlightedIndex) {
                            longPressHighlightedIndex = newIdx;
                            vibrateTap(false);
                            invalidate();
                        }
                    }
                    return true;
                }

                float dragSlop = forgivingLongPress(touchDownKey) ? 18f : 9f; // these keys need a forgiving long-press
                if (Math.hypot(dxMove, dyMove) > dragSlop * density) {
                    boolean newlyDragging = !isDragging;
                    isDragging = true;
                    menuButtonPressed = false;
                    micButtonPressed = false;
                    handler.removeCallbacks(longPressRunnable);
                    handler.removeCallbacks(repeatBackspaceRunnable);
                    handler.removeCallbacks(suggestionLongPressRunnable);
                    if (visualPressedKey != null || activePreviewKey != null) {
                        visualPressedKey = null;
                        activePreviewKey = null;
                        invalidate();
                    }
                    if (newlyDragging) {
                        long dragNow = SystemClock.uptimeMillis();
                        appendSwipeTrailPoint(startX, startY, dragNow);
                    }
                }
                if (isDragging) {
                    appendSwipeTrailPoint(x, y, SystemClock.uptimeMillis());
                    if (glideEligible && !spaceCursorModeActive) {
                        if (x < glideMinX) glideMinX = x;
                        if (x > glideMaxX) glideMaxX = x;
                        if (y < glideMinY) glideMinY = y;
                        if (y > glideMaxY) glideMaxY = y;
                        float stepDx = x - glideLastAnchorX;
                        if (Math.abs(stepDx) >= 16f * density) {
                            int dir = stepDx > 0f ? 1 : -1;
                            if (glideLastDirX != 0 && dir != glideLastDirX) {
                                glideHasXReversal = true;
                            }
                            glideLastDirX = dir;
                            glideLastAnchorX = x;
                        }
                        if (glidePoints.size() < MAX_GLIDE_PTS) {
                            BkeyGlideDecoder.TouchPoint prevPt = glidePoints.isEmpty() ? null : glidePoints.get(glidePoints.size() - 1);
                            if (prevPt == null || Math.hypot(x - prevPt.x, y - prevPt.y) >= 3f * density) {
                                glidePoints.add(new BkeyGlideDecoder.TouchPoint(x, y));
                            }
                        }
                        KeyDef movedKey = findKeyAt(x, y);
                        if (movedKey != null && movedKey.type == KeyType.CHAR && movedKey.main != null) {
                            glideDistinctKeys.add(movedKey.main.toLowerCase(isTurkish ? TURKISH : Locale.ROOT));
                            if (glideDistinctKeys.size() >= 2) {
                                glideTrailActive = true;
                            }
                        }
                    }
                }

                if (spaceCursorModeActive && listener != null) {
                    float cursorStepPx = 10f * density;
                    while (x - spaceCursorStepBaseX >= cursorStepPx) {
                        spaceCursorStepped = true;
                        handler.removeCallbacks(spacePickerRunnable);
                        listener.onCursorStep(true);
                        spaceCursorStepBaseX += cursorStepPx;
                    }
                    while (x - spaceCursorStepBaseX <= -cursorStepPx) {
                        spaceCursorStepped = true;
                        handler.removeCallbacks(spacePickerRunnable);
                        listener.onCursorStep(false);
                        spaceCursorStepBaseX -= cursorStepPx;
                    }
                    return true;
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (multiTouchResolved) {
                    // Both touches of the overlap were already committed as their own
                    // taps in ACTION_POINTER_DOWN. This final lift (now the only pointer
                    // left) carries no gesture info we can trust -- its x/y may belong to
                    // whichever finger Android kept, not to a matching ACTION_DOWN -- so
                    // it is swallowed here instead of being run through the swipe checks.
                    multiTouchResolved = false;
                    touchDownKey = null;
                    visualPressedKey = null;
                    activePreviewKey = null;
                    isDragging = false;
                    spaceCursorModeActive = false;
                    invalidate();
                    return true;
                }
                handler.removeCallbacks(longPressRunnable);
                handler.removeCallbacks(repeatBackspaceRunnable);
                handler.removeCallbacks(suggestionLongPressRunnable);
                handler.removeCallbacks(spaceCursorHoldRunnable);
                handler.removeCallbacks(spacePickerRunnable);

                if (spaceCursorModeActive) {

                    spaceCursorModeActive = false;
                    touchDownKey = null;
                    visualPressedKey = null;
                    activePreviewKey = null;
                    isDragging = false;
                    invalidate();
                    return true;
                }

                if (isLongPressPopupVisible && !longPressAwaitingTap) {
                    if (longPressHighlightedIndex >= 0 && longPressHighlightedIndex < longPressOptions.size()) {
                        String chosen = longPressOptions.get(longPressHighlightedIndex);
                        isLongPressPopupVisible = false;
                        longPressAwaitingTap = false;
                        touchDownKey = null;
                        visualPressedKey = null;
                        activePreviewKey = null;
                        vibrateTap(false);
                        soundController.playKeyClick();
                        commitLongPressChoice(chosen);
                        invalidate();
                        return true;
                    } else {

                        longPressAwaitingTap = true;
                        touchDownKey = null;
                        visualPressedKey = null;
                        activePreviewKey = null;
                        invalidate();
                        return true;
                    }
                }

                float dx = x - startX;
                float dy = y - startY;
                KeyDef key = touchDownKey;
                boolean wasMenuPressed = menuButtonPressed;
                boolean wasMicPressed = micButtonPressed;
                boolean wasFontBadgePressed = fontBadgePressed;
                int wasContextChipIdx = touchedContextChipIndex;

                touchDownKey = null;
                visualPressedKey = null;
                activePreviewKey = null;
                menuButtonPressed = false;
                micButtonPressed = false;
                fontBadgePressed = false;
                touchedContextChipIndex = -1;
                isDragging = false;
                invalidate();

                if (longPressConsumed) return true;

                if (suggestionLongPressConsumed) {
                    suggestionLongPressConsumed = false;
                    touchDownSuggestionSlot = -1;
                    return true;
                }
                touchDownSuggestionSlot = -1;

                if (wasMicPressed && micButtonRect.contains(x, y)) {
                    if (listener != null) listener.onVoiceInputRequested();
                    return true;
                }

                if (wasMenuPressed && menuButtonRect.contains(x, y)) {
                    if (listener != null) listener.onToggleClipboardMenu();
                    return true;
                }

                if (wasFontBadgePressed && !fontBadgeRect.isEmpty() && fontBadgeRect.contains(x, y)) {
                    if (listener != null) listener.onFontBadgeResetClicked();
                    return true;
                }

                if (wasContextChipIdx >= 0 && wasContextChipIdx < contextChips.size()
                        && wasContextChipIdx < contextChipRects.size()
                        && contextChipRects.get(wasContextChipIdx).contains(x, y)) {
                    if (listener != null) listener.onContextChipClicked(contextChips.get(wasContextChipIdx));
                    return true;
                }

                if (startY > 0f && startY <= sugBottom && Math.abs(dx) < 22f * density && Math.abs(dy) < 22f * density) {
                    if (SystemClock.uptimeMillis() - suggestionTouchDownTime >= MIN_SUGGESTION_TAP_HOLD_MS) {
                        int slot = getClickedSuggestionSlot(x);
                        vibrateTap(false);
                        if (!(middleBlocked && slot == 1)) {
                            if (hasSuggestionInSlot(slot)) soundController.playSwipeUpSound();
                            launchWordOutsideKeyboard(slot);
                        }
                        if (listener != null) listener.onSwipeUpSuggestion(slot);
                    }
                    return true;
                }

                if (key != null && key.type == KeyType.SPACE && prefs.isSpaceSwipeLangEnabled()
                        && languageEntryCount() >= 2) {
                    float spaceSwipeThreshold = 27f * density;
                    if (Math.abs(dx) > spaceSwipeThreshold && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        String oldSpaceLabel = key.main;
                        toggleLanguage(dx > 0 ? 1 : -1);
                        if (oldSpaceLabel != null && !oldSpaceLabel.isEmpty()) {
                            langSlideOld = oldSpaceLabel;
                            langSlideDir = dx > 0 ? 1 : -1;
                            langSlideStart = SystemClock.uptimeMillis();
                            invalidate();
                        }
                        return true;
                    }
                }

                boolean multiKeyGlideCandidate = glideEligible && glideDistinctKeys.size() >= 2 && glidePoints.size() >= 3;
                boolean straightVerticalBand = !multiKeyGlideCandidate
                        || (!glideHasXReversal && (glideMaxX - glideMinX) < 38f * density);
                boolean straightHorizontalBand = !multiKeyGlideCandidate
                        || (!glideHasXReversal && (glideMaxY - glideMinY) < 26f * density);

                float swipeUpThreshold = 32f * density;
                if (dy < -swipeUpThreshold && Math.abs(dy) > Math.abs(dx) * 1.05f && straightVerticalBand) {
                    if (!keyWords.isEmpty()) {
                        int idx = keyWords.indexFor(key);
                        if (idx >= 0 && dy <= -KEY_WORD_FLICK_DP * density) {
                            vibrateTap(false);
                            soundController.playSwipeUpSound();
                            launchWordFromKey(keyWords.wordFor(key), key.rect.centerX());
                            keyWords.clear();
                            if (listener != null) listener.onKeyWordFlick(idx);
                            return true;
                        }
                    }
                    if (hasAnySuggestion()) {
                        int zone = getHorizontalSuggestionZone(startX);
                        vibrateTap(false);
                        if (!(middleBlocked && zone == 1)) {
                            if (hasSuggestionInSlot(zone)) soundController.playSwipeUpSound();
                            launchWordOutsideKeyboard(zone);
                        }
                        if (listener != null) listener.onSwipeUpSuggestion(zone);
                    } else {
                        toggleShiftFromSwipeUp();
                    }
                    return true;
                }

                float swipeDownThreshold = 32f * density;
                if (dy > swipeDownThreshold && Math.abs(dy) > Math.abs(dx) * 1.05f && straightVerticalBand) {
                    int downMode = prefs.getSwipeDownMode();
                    if (downMode == KeyboardPreferences.SWIPE_DOWN_HIDE_KEYBOARD) {
                        vibrateTap(false);
                        soundController.playSwipeUpSound();
                        if (listener != null) listener.onSwipeDownHideKeyboard();
                    } else if (downMode == KeyboardPreferences.SWIPE_DOWN_COPY_PASTE) {
                        boolean done = listener != null && listener.onSwipeDownCopyPaste();
                        if (done) {
                            vibrateTap(true);
                            soundController.playSwipeDeleteSound();
                        } else {
                            // Fall back cleanly to toggling symbols when nothing is selected and clipboard is empty.
                            toggleSymbolsPageFromSwipeDown();
                        }
                    } else {
                        toggleSymbolsPageFromSwipeDown();
                    }
                    return true;
                }

                float swipeLeftThreshold = 75f * density;
                // Swipe to delete: 65dp, and a thumb's natural arc still counts as long as the
                // swipe goes more sideways than up or down (unless gliding across multiple rows/turning).
                float deleteThreshold = 65f * density;
                boolean deleteDirOk = (prefs.getSwipeDeleteDirection() == 1) ? (dx < -deleteThreshold) : (dx > deleteThreshold);
                if (prefs.isSwipeDeleteWordEnabled() && deleteDirOk && Math.abs(dx) > Math.abs(dy)
                        && (!multiKeyGlideCandidate || (straightHorizontalBand && Math.abs(dx) > Math.abs(dy) * 2.0f))) {
                    boolean deleted = listener != null && listener.onSwipeLeftDeleteWord();
                    if (deleted) {
                        startDeleteTagAnimation(startX, startY, dx);
                        vibrateTap(true);
                        soundController.playSwipeDeleteSound();
                    }
                    return true;
                }

                boolean selectAllDirOk = (prefs.getSwipeDeleteDirection() == 1) ? (dx > swipeLeftThreshold) : (dx < -swipeLeftThreshold);
                if (prefs.isSwipeSelectAllEnabled() && selectAllDirOk && Math.abs(dx) > Math.abs(dy) * 1.5f
                        && straightHorizontalBand) {
                    boolean selected = listener != null && listener.onSwipeSelectAll();
                    if (selected) {
                        vibrateTap(true);
                        soundController.playSwipeDeleteSound();
                    }
                    return true;
                }

                if (multiKeyGlideCandidate && listener != null) {
                    glidePoints.add(new BkeyGlideDecoder.TouchPoint(x, y));
                    Map<Character, BkeyGlideDecoder.KeyPoint> layout = buildGlideKeyLayout();
                    if (layout.size() >= 4) {
                        vibrateTap(false);
                        listener.onGlideStrokeFinished(new ArrayList<>(glidePoints), layout);
                        return true;
                    }
                }

                // The finger travelled well away but made no gesture: type nothing, rather than
                // the letter it started on.
                if (Math.hypot(dx, dy) > 40f * density) return true;

                if (key != null) {
                    // Feedback was already given when the finger landed.
                    // The letter goes to the app at once, without waiting for the next frame.
                    handleKeyTap(key);
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void handleKeyTap(KeyDef key) {
        touchHintLetters = null;   // the word changes; the service sends new letters after predicting
        boolean moved = smartTouchJustMoved;
        smartTouchJustMoved = false;
        if (key != null && key.type == KeyType.BACKSPACE && lastTapWasSmartTouch) smartTouchOffOnce = true;
        lastTapWasSmartTouch = moved;
        if (listener == null) return;
        // if/else rather than a switch on the enum (see bottomRowWeight).
        KeyType type = key.type;
        if (type == KeyType.CHAR) {
            listener.onCharacterTyped(key.main);
            if (isSymbols && prefs.isAutoSwitchAfterApostrophe()
                    && ("'".equals(key.main) || "\u2019".equals(key.main))) {
                isSymbols = false;
                rebuildKeys();
            } else if (!isArabic && isShift && !isCapsLock) {
                isShift = false;
                rebuildKeys();
            }
        } else if (type == KeyType.SPACE) {
            listener.onCharacterTyped(" ");
        } else if (type == KeyType.PERIOD) {
            // On the second symbols page these keys type their own sign (< > « »).
            if (isSymbols && symbolsPage2) listener.onCharacterTyped(key.main);
            else listener.onCharacterTyped(isHindi ? "।" : (isUrdu ? "۔" : (isBangla ? "।" : ".")));
        } else if (type == KeyType.BACKSPACE) {
            if (backspaceHeld) {
                backspaceHeld = false;
                listener.onBackspaceRepeat();
            } else {
                listener.onBackspaceSingle();
            }
        } else if (type == KeyType.ENTER) {
            listener.onEnterKey();
        } else if (type == KeyType.SHIFT) {
            long now = SystemClock.uptimeMillis();
            if (now - lastShiftTapTime < 340L) {
                isCapsLock = true;
                isShift = true;
            } else if (isCapsLock) {
                isCapsLock = false;
                isShift = false;
            } else {
                isShift = !isShift;
            }
            lastShiftTapTime = now;
            rebuildKeys();
        } else if (type == KeyType.SYMBOLS) {
            isSymbols = !isSymbols;
            rebuildKeys();
        } else if (type == KeyType.SYMBOLS_PAGE) {
            symbolsPage2 = !symbolsPage2;
            rebuildKeys();
        } else if (type == KeyType.LANGUAGE) {
            toggleLanguage();
        } else if (type == KeyType.EMOJI) {
            if (emojiKeySuggestion != null) {
                String chosen = emojiKeySuggestion;
                emojiKeySuggestion = null;
                listener.onEmojiSuggestionAccepted(chosen);
                invalidate();
            } else {
                listener.onToggleEmoji();
            }
        }
    }
}
