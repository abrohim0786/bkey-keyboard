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
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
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
        SYMBOLS_PAGE,
        /** On the listening screen: back to the keys. */
        KEYBOARD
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
        /** A key that is usually on a letter row, here on the bottom row (the listening screen's Backspace,
         *  Persian's half-space). */
        public boolean bottomRow = false;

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
        void onSwipeUpSuggestion(int zoneIndex);
        /** Long-press on the space bar: the system's keyboard picker. */
        default void onShowKeyboardPicker() {}
        /** A flick up from a key that shows a word above it (words above the letters). */
        default void onKeyWordFlick(int suggestionIndex) {}
        void onEnterKey();
        void onToggleClipboardMenu();
        /** The bar's left button: the tools panel. */
        default void onMenuButton() { onToggleClipboardMenu(); }
        /** A tap on one of the bar's tools (a StripTools id). */
        default void onStripTool(String tool) {}

        void onVoiceInputRequested();
        /** On the listening screen: the big mic (pause or go on), any other key as it is pressed, and back to the keys. */
        default void onListenMic() {}
        default void onListenKey() {}
        default void onListenClose() {}
        void onToggleEmoji();
        void onLanguageChanged(boolean isArabic);
        void onSuggestionLongPress(int slotIndex, String word);

        void onCursorStep(boolean moveRight);

        /** Space-bar cursor moved up or down a line, like BlackBerry's touch keyboard. */
        default void onCursorLine(boolean down) {}

        void onEmojiSuggestionAccepted(String emoji);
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
    // Greek: its own layout (as on Gboard), with capitals like Latin and the tonos on long-press.
    private boolean isGreek = false;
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
    /** The largest size the resize ever offers. */
    private static final float RESIZE_DRAG_MAX_SCALE = 1.45f;
    private boolean isNumericFieldMode = false;
    private long lastShiftTapTime = 0L;

    private List<String> suggestions = Arrays.asList("السلام", "بسم", "مرحبا");
    private final RectF menuButtonRect = new RectF();
    private final RectF[] suggestionRects = new RectF[]{new RectF(), new RectF(), new RectF()};
    private boolean menuButtonPressed = false;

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

    // The bar's tools (Gboard-style), drawn left-aligned after the left button while the bar has
    // no words. They come in only once no key is held and none was let go of for a moment, so
    // holding Backspace through an empty field, or typing on right after a quote or after deleting
    // the last letter, never makes them blink in and out.
    private static final long STRIP_TOOLS_SETTLE_MS = 250L;
    private final List<String> stripTools = new ArrayList<>();
    private final List<KeyIcon> stripToolIcons = new ArrayList<>();
    private final List<RectF> stripToolRects = new ArrayList<>();
    private boolean stripToolsShown = false;
    private int stripToolPressed = -1;
    private long lastKeyUpUptime = 0L;
    private final Runnable showStripToolsRunnable = this::showStripToolsWhenSettled;
    // The tools gather into the tools button when words come in, and come back out of it when
    // the bar empties. 1 = in place, 0 = inside the button; only the bar is redrawn meanwhile.
    private static final long STRIP_TOOLS_ANIM_MS = 180L;
    private float stripAnimFrom = 0f, stripAnimTo = 0f;
    private long stripAnimStart = -1L, stripAnimMs = 0L;

    /** Where picked words fly: a layer of the keyboard window above the keys (see flyingWordLayer()). */
    private TopOverlayCanvasView topOverlayView;

    /** The resize's frame and bar: a layer of the keyboard window, shown while resizing. */
    private ResizeLayer resizeLayer;
    private String flyingWordText = null;
    private float flyingWordCenterX = 0f;
    private long flyingStartTime = 0L;
    /** Where a word picked from above a letter starts flying (its baseline); NaN: from the suggestion bar. */
    private float flyingStartBaselineY = Float.NaN;
    /** The flying word keeps the size it had where it was picked, as on the BlackBerry keyboard. */
    private float flyingTextSize = 0f;
    private int animatingSlotIndex = -1;
    /** A picked word flies up in 0.8 seconds. */
    private static final long FLY_OUTSIDE_DURATION_MS = 800L;
    private static final float FLY_DISTANCE_DP = 78f;
    /**
     * Ease in and out like the BlackBerry keyboard's default curve, leaving a little faster at the
     * start (first control point 0.30 instead of 0.42); the end is unchanged.
     */
    private static final android.view.animation.Interpolator FLY_CURVE =
            new android.view.animation.PathInterpolator(0.30f, 0f, 0.58f, 1f);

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

    private final List<List<KeyDef>> rows = new ArrayList<>();

    private final List<KeyDef> splitDuplicateKeys = new ArrayList<>();

    private float tabletKeyGapX = 0f;
    private float tabletKeyGapY = 0f;
    private static final java.util.Set<String> SPLIT_GAP_DUPLICATE_LETTERS =
            new java.util.HashSet<>(Arrays.asList("ا", "غ", "ة", "g", "v", "G", "V", "گ", "ط"));

    private final float density;
    private final float scaledDensity;
    private float keyboardScale = 1.0f;
    private final boolean heightByScreen;
    /** Which saved size keyboardScale holds (see scaleMode()); null to read it again. */
    private String keyboardScaleMode = null;
    private float keyFontScale = 1.12f;
    private float suggestionBarScale = 0.85f;
    private float sugTextScale = 1f;
    private int themeMode = KeyboardPreferences.THEME_BLACKBERRY_DARK;
    private int keyboardStyle = KeyboardPreferences.STYLE_BLACKBERRY_FRETS;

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
    /** The key preview bubble's fill, with its shadow. */
    private final RectF previewRect = new RectF();
    /** One for each thumb: fast typing has two keys down at once. */
    private KeyPreviewView[] keyPreviews;
    private final int[] previewAt = new int[2], previewFrameAt = new int[2];
    private final Paint popupHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popupTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Rect previewTextBounds = new android.graphics.Rect();
    // The toolbar's icons, a step softer than the letters on dark themes.
    private int toolbarIconColor = Color.WHITE;
    private final Paint iconStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint enterArrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int enterActionId = android.view.inputmethod.EditorInfo.IME_ACTION_NONE;
    private final Paint enterFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stylePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean enterCustom = false;
    private final Paint shiftActiveAccentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeFrameBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint resizeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float startX = 0f;
    private float startY = 0f;
    private float lastTouchX = 0f;
    private float lastTouchY = 0f;
    // Long-press on the space bar opens the keyboard picker: only after a long, still hold, so a
    // cursor drag or a language swipe never opens it.
    private static final long SPACE_PICKER_HOLD_MS = 850L;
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
            showPreview(null);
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

    /** The keys held while fingers overlap: each looks pressed, with its preview, until its own
     *  finger lifts. For the look only: their letters are already typed. */
    private static final class HeldKey {
        final int pointerId;
        KeyDef key;
        final KeyPreviewView preview;
        HeldKey(int pointerId, KeyDef key, KeyPreviewView preview) {
            this.pointerId = pointerId;
            this.key = key;
            this.preview = preview;
        }
    }
    private final List<HeldKey> heldKeys = new ArrayList<>();

    private KeyDef touchDownKey = null;
    private KeyDef visualPressedKey = null;
    /** The first finger's preview (null when its key has none). */
    private KeyPreviewView touchDownPreview = null;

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
                    showPreview(null);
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
                    showPreview(null);
                    // The key already vibrated when pressed: no second vibration for the pop-up.
                    soundController.playKeyClick();
                    // A one-button emoji pop-up; lifting the finger opens the emoji panel.
                    KeyDef popupKey = new KeyDef("😀", "", Collections.singletonList("😀"), KeyType.EMOJI, 1.0f);
                    popupKey.rect.set(touchDownKey.rect);
                    popupKey.emojiHost = true;
                    openLongPressPopupForKey(popupKey);
                    return;
                }
                // No emoji in a password or a number pad: the comma (or globe) in the emoji
                // key's place opens no emoji pop-up there.
                boolean emojiOff = isEmojiHost(touchDownKey) && voiceEmojiDisabled;
                if ((touchDownKey.type == KeyType.CHAR || touchDownKey.type == KeyType.PERIOD || touchDownKey.type == KeyType.LANGUAGE)
                        && !touchDownKey.alts.isEmpty() && !emojiOff) {
                    longPressConsumed = true;
                    showPreview(null);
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
                // Holding Backspace is silent: only the first press clicks, in every sound style.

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
    private float spaceCursorStepBaseY = 0f;
    private boolean spaceCursorVertical = false;
    // Cursor acceleration, as on BlackBerry's touch keyboard: a slow slide moves one step per
    // step distance, a faster one up to 10 steps, rising with the finger's speed and reaching
    // the top at 10000dp/s.
    private static final float CURSOR_MAX_SPEED_MULTIPLIER = 10f;
    private static final float CURSOR_VELOCITY_FOR_MAX_DP = 10000f;
    private float spaceCursorLastX = 0f;
    private float spaceCursorLastY = 0f;
    private long spaceCursorLastTime = 0L;
    private float spaceCursorAccX = 0f;
    private float spaceCursorAccY = 0f;
    private final Runnable spaceCursorHoldRunnable = new Runnable() {
        @Override
        public void run() {

            if (touchDownKey != null && touchDownKey.type == KeyType.SPACE
                    && Math.abs(lastTouchX - startX) < 14f * density) {
                spaceCursorModeActive = true;
                spaceCursorStepBaseX = startX;
                spaceCursorStepBaseY = lastTouchY;
                spaceCursorVertical = false;
                spaceCursorLastX = startX;
                spaceCursorLastY = lastTouchY;
                spaceCursorLastTime = 0L;
                spaceCursorAccX = 0f;
                spaceCursorAccY = 0f;
            }
        }
    };

    /** The slide has moved the cursor: from here the touch is no space, and the first step is felt. */
    private void spaceCursorMoves() {
        if (!spaceCursorStepped) vibrateTap(true);
        spaceCursorStepped = true;
        handler.removeCallbacks(spacePickerRunnable);
    }

    /** BlackBerry's cursor speed: x1 for a slow slide, rising with speed up to x10. */
    private float cursorSpeedMultiplier(float distancePx, long dtMs) {
        if (dtMs <= 0) return 1f;
        float speed = Math.abs(distancePx * 1000f / dtMs);
        float m = CURSOR_MAX_SPEED_MULTIPLIER * speed / (CURSOR_VELOCITY_FOR_MAX_DP * density);
        return Math.min(CURSOR_MAX_SPEED_MULTIPLIER, Math.max(1f, m));
    }

    private class TopOverlayCanvasView extends View {
        public TopOverlayCanvasView(Context ctx) {
            super(ctx);
        }

        /** Never asks for height of its own: it only covers the space it is given exactly. */
        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int h = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(heightMeasureSpec) : 0;
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h);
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
                return;
            }

            // The keyboard's place inside this layer.
            int[] mine = new int[2];
            int[] kb = new int[2];
            getLocationInWindow(mine);
            BlackBerryKeyboardView.this.getLocationInWindow(kb);
            float dx = kb[0] - mine[0];
            float dy = kb[1] - mine[1];
            float progress = (float) elapsed / (float) FLY_OUTSIDE_DURATION_MS;
            float startY = dy + (Float.isNaN(flyingStartBaselineY) ? getSuggestionBarHeight() * 0.55f : flyingStartBaselineY);
            drawGhostFlyingWord(canvas, flyingWordText, flyingWordCenterX + dx, startY, progress);

            postInvalidateOnAnimation();
            BlackBerryKeyboardView.this.postInvalidateOnAnimation();
        }
    }

    /**
     * Resizing the keyboard: it is framed, with a bar on its top edge. Dragging the bar moves that
     * edge with the finger and the keyboard changes size under it. The window holds the tallest
     * size all the while (see resizeRoomAbovePx()), so only the keyboard inside it moves.
     */
    private class ResizeLayer extends View {
        private static final float BAR_DP = 40f;
        private final RectF bar = new RectF();
        private final RectF resetBtn = new RectF();
        private final RectF doneBtn = new RectF();
        private final android.graphics.Path barShape = new android.graphics.Path();
        private RectF pressed = null;
        private boolean dragging = false;
        private float dragStartY = 0f;
        private int dragStartHeight = 0;

        ResizeLayer(Context ctx) {
            super(ctx);
            setVisibility(GONE);
        }

        /** The keyboard's top edge in this layer: both sit in the same frame, so walk up to it. */
        private float keyboardTop() {
            float y = -getTop();
            View v = BlackBerryKeyboardView.this;
            while (v != null && v != getParent()) {
                y += v.getTop();
                v = v.getParent() instanceof View ? (View) v.getParent() : null;
            }
            return y;
        }

        private void placeBar() {
            float top = keyboardTop();
            float barH = BAR_DP * density;
            float w = getWidth(), hit = 56f * density;
            bar.set(0f, top - barH, w, top);
            resetBtn.set(0f, bar.top, hit, bar.bottom);
            doneBtn.set(w - hit, bar.top, w, bar.bottom);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            placeBar();
            int accent = RESIZE_COLOR;
            float bottom = bar.bottom + BlackBerryKeyboardView.this.getHeight();
            float half = resizeFrameBorderPaint.getStrokeWidth() / 2f;
            resizeFillPaint.setColor((accent & 0x00FFFFFF) | 0x1F000000);
            canvas.drawRect(0f, bar.bottom, getWidth(), bottom, resizeFillPaint);
            resizeFrameBorderPaint.setColor(accent);
            canvas.drawRect(half, bar.bottom, getWidth() - half, bottom - half, resizeFrameBorderPaint);

            float r = 14f * density;
            barShape.rewind();
            barShape.addRoundRect(bar, new float[]{r, r, r, r, 0f, 0f, 0f, 0f}, android.graphics.Path.Direction.CW);
            resizeFillPaint.setColor(accent);
            canvas.drawPath(barShape, resizeFillPaint);
            if (pressed != null) {
                resizeFillPaint.setColor(0x33FFFFFF);
                canvas.drawCircle(pressed.centerX(), pressed.centerY(), 18f * density, resizeFillPaint);
            }
            float cy = bar.centerY(), icon = 22f * density;
            msResizeReset.draw(canvas, resetBtn.centerX(), cy, icon, Color.WHITE, false);
            msResizeDone.draw(canvas, doneBtn.centerX(), cy, icon, Color.WHITE, false);
            // The grip and the size it is at now, as settings shows it.
            String size = Math.round(userScale() / KeyboardPreferences.DEFAULT_KEYBOARD_SCALE * 100f) + "%";
            resizeTextPaint.setTextSize(15f * scaledDensity);
            float gap = 4f * density, textW = resizeTextPaint.measureText(size);
            float x = bar.centerX() - (icon + gap + textW) / 2f;
            msResizeGrip.draw(canvas, x + icon / 2f, cy, icon, Color.WHITE, false);
            canvas.drawText(size, x + icon + gap,
                    cy - (resizeTextPaint.descent() + resizeTextPaint.ascent()) / 2f, resizeTextPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX(), y = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    placeBar();
                    pressed = resetBtn.contains(x, y) ? resetBtn : doneBtn.contains(x, y) ? doneBtn : null;
                    // The bar can be grabbed a little above and below it too.
                    float slop = 10f * density;
                    dragging = pressed == null && y >= bar.top - slop && y <= bar.bottom + slop;
                    dragStartY = y;
                    dragStartHeight = heightForScale(userScale());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging) resizeTo(scaleForHeight(dragStartHeight + Math.round(dragStartY - y)));
                    return true;
                case MotionEvent.ACTION_UP:
                    RectF tapped = pressed != null && pressed.contains(x, y) ? pressed : null;
                    endTouch();
                    if (tapped == null) return true;
                    soundController.playKeyClick();
                    if (tapped == doneBtn) setResizeDragMode(false);
                    else resizeTo(KeyboardPreferences.DEFAULT_KEYBOARD_SCALE);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    endTouch();
                    return true;
                default:
                    return true;
            }
        }

        private void endTouch() {
            boolean moved = dragging;
            pressed = null;
            dragging = false;
            invalidate();
            // The app below takes the keyboard's new edge now that it has settled.
            if (moved) BlackBerryKeyboardView.this.requestLayout();
        }
    }

    /** The resize's selection color, as the Shift accent. */
    private static final int RESIZE_COLOR = 0xFF2563EB;

    private void drawGhostFlyingWord(Canvas canvas, String word, float cx, float startBaselineY, float progress) {
        float p = Math.max(0f, Math.min(1f, progress));
        float eased = FLY_CURVE.getInterpolation(p);
        float y = startBaselineY - eased * FLY_DISTANCE_DP * density;

        // As on the BlackBerry keyboard: clear from the start, fading evenly to half by the end,
        // at a steady size. It starts at 70% here.
        int alpha = Math.max(0, Math.min(255, (int) (0.70f * (1f - 0.5f * p) * 255f)));
        float scale = 1.0f;

        flyingWordPaint.setTextSize((flyingTextSize > 0f ? flyingTextSize : 16.5f * scaledDensity) * scale);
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
        this.heightByScreen = prefs.isHeightByScreen();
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

        shiftActiveAccentPaint.setStrokeWidth(2.6f * density);
        shiftActiveAccentPaint.setStrokeCap(Paint.Cap.ROUND);

        resizeFrameBorderPaint.setStyle(Paint.Style.STROKE);
        resizeFrameBorderPaint.setStrokeWidth(2f * density);
        resizeTextPaint.setColor(Color.WHITE);
        resizeTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        fretLinePaint.setStrokeWidth(2.4f * density);
        keyDividerPaint.setStrokeWidth(0.8f * density);

        setHapticFeedbackEnabled(true);
        reloadAppearanceFromPrefs();
        rebuildKeys();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        disableParentClipping();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        // Hidden mid-touch, the lift never comes: no finger counts as down any more, and the bar's
        // tools waiting for the keys to go quiet come in when the keyboard shows again.
        if (visibility != View.VISIBLE) {
            fingerOnKeys = false;
            showPreview(null);
        } else if (toolbarIdleMode && !stripToolsShown) {
            showStripToolsWhenSettled();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        fingerOnKeys = false;
        // Defensive: if the view is torn down without Android first delivering an
        // ACTION_CANCEL (which is what normally cancels these), a self-rescheduling
        // runnable like the backspace-repeat timer could otherwise keep firing after
        // the view is gone.
        handler.removeCallbacksAndMessages(null);
        dismissFlyingPopup();
        if (keyLayer != null) {
            keyLayer.recycle();
            keyLayer = null;
        }
        if (keyNode != null) keyNode.discard();
        super.onDetachedFromWindow();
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
        showPreview(null);
        flyingWordText = null;
        animatingSlotIndex = -1;
        if (topOverlayView != null) topOverlayView.invalidate();
        invalidate();   // never comes back still faded
    }

    /**
     * The see-through layer above the keys where picked words fly. The keyboard service puts it
     * in the keyboard window, over the space above the keyboard, as the BlackBerry keyboard does:
     * no separate window, so Android never blocks taps on the app below it.
     */
    public View flyingWordLayer() {
        if (topOverlayView == null) topOverlayView = new TopOverlayCanvasView(getContext());
        return topOverlayView;
    }

    /** The letters shown above pressed keys; the keyboard service puts them above the keys. */
    public View[] keyPreviewLayers() {
        if (keyPreviews == null) {
            keyPreviews = new KeyPreviewView[]{new KeyPreviewView(getContext()), new KeyPreviewView(getContext())};
            keyPreviews[0].shareBubbleWith(keyPreviews[1]);
        }
        return keyPreviews;
    }

    /** The layer that frames the keyboard while it is being resized (see ResizeLayer). */
    public View resizeLayer() {
        if (resizeLayer == null) resizeLayer = new ResizeLayer(getContext());
        return resizeLayer;
    }

    private boolean flyingLayerShown() {
        return topOverlayView != null && topOverlayView.isAttachedToWindow();
    }

    public void reloadAppearanceFromPrefs() {
        this.keyboardScaleMode = null;
        this.bottomSpaceDp = prefs.getBottomSpaceDp();
        this.keyFontScale = prefs.getKeyFontScale();
        this.suggestionBarScale = prefs.getSuggestionBarScale();
        this.sugTextScale = 1f + 0.08f * prefs.getSuggestionTextLevel();
        this.themeMode = prefs.getThemeMode();
        this.keyboardStyle = prefs.getKeyboardStyle();
        mainTextPaint.setTypeface(loadKeyTypeface(getContext(), prefs.getKeyFont()));
        modeLabelScales.clear();
        sugTextPaint.setTypeface(mainTextPaint.getTypeface());
        popupTextPaint.setTypeface(popupTypefaceFor(prefs.getKeyFont()));
        applyLanguageMode();

        applyThemeColors();
        applyEnterColor();
        requestLayout();
        computeKeyBounds(getWidth());
        rebuildKeys();
    }

    private void applyEnterColor() {
        int c = prefs.getEnterColor();
        // The gradient theme's own Enter is pink when no color is picked.
        if (c == 0 && themeMode == KeyboardPreferences.THEME_GRADIENT) c = GRADIENT_ENTER;
        if (c == 0 && themeMode == KeyboardPreferences.THEME_NEO) c = NEO_COLOR;
        if (c == 0 && isDynamicTheme()) c = DynamicTheme.colors(getContext(), prefs.systemIsNight())[DynamicTheme.ENTER];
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
    private int gradientShaderHeight = -1;

    public boolean isGradientTheme() {
        return themeMode == KeyboardPreferences.THEME_GRADIENT;
    }

    // Silver theme: light grey at the top to slate at the bottom, white keys with a soft shadow.
    static final int SILVER_TOP = 0xFFD8DBE0;
    static final int SILVER_MID = 0xFFA3AAB4;
    static final int SILVER_BOTTOM = 0xFF636B77;
    static final int SILVER_PANEL = 0xFFDDE1E6;
    private final Paint softShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF softShadowRect = new RectF();

    /** How much darker the bottom of a raised key's face is on the silver theme. */
    private static final float SILVER_RAISED_SHADE = 0.10f;

    private static int darken(int color, float by) {
        float k = 1f - by;
        return Color.argb(Color.alpha(color), Math.round(Color.red(color) * k),
                Math.round(Color.green(color) * k), Math.round(Color.blue(color) * k));
    }

    public boolean isSilverTheme() {
        return themeMode == KeyboardPreferences.THEME_SILVER;
    }

    /** A soft shadow under a key: a few faint layers, each a little lower and wider. */
    private void drawSoftKeyShadow(Canvas canvas, RectF r, float radius) {
        if (!isSilverTheme()) return;
        softShadowPaint.setStyle(Paint.Style.FILL);
        final int[] alphas = {26, 16, 8};
        for (int i = 0; i < alphas.length; i++) {
            float dy = (0.8f + i * 0.9f) * density, grow = i * 0.6f * density;
            softShadowRect.set(r.left - grow, r.top + dy, r.right + grow, r.bottom + dy + grow);
            softShadowPaint.setColor(Color.argb(alphas[i], 15, 23, 42));
            canvas.drawRoundRect(softShadowRect, radius + grow, radius + grow, softShadowPaint);
        }
    }

    /**
     * The silver theme's thin corner lines on the space bar, top left and bottom right. They
     * follow the key's own outline, a little inside it, so they fit every key shape (a pill too).
     */
    private void drawSpaceCorners(Canvas canvas, KeyDef key) {
        RectF v = neoRimRect;
        float radius = neoKeyShape(key, v);
        float in = 5f * density;
        float l = v.left + in, t = v.top + in, rt = v.right - in, b = v.bottom - in;
        if (rt - l < 60f * density || b - t < 12f * density) return;
        float r = Math.max(2f * density, Math.min(radius - in, Math.min((b - t) / 2f, (rt - l) / 2f)));
        float cx = (l + rt) / 2f, cy = (t + b) / 2f;
        float run = Math.min(18f * density, (rt - l) * 0.12f), gap = 4f * density, dash = run * 0.9f;
        float side = Math.min(7f * density, (b - t) * 0.3f), sideDash = 3f * density;
        Paint p = softShadowPaint;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.1f * density);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFFC3C8D0);
        android.graphics.Path path = spaceCornerPath;
        path.reset();
        path.addRoundRect(l, t, rt, b, r, r, android.graphics.Path.Direction.CW);
        float pad = 2f * density;
        // Top left: the corner with a run along each edge, then one dash on each edge.
        int save = canvas.save();
        canvas.clipRect(l - pad, t - pad, Math.min(l + r + run, cx), Math.min(t + r + side, cy));
        canvas.drawPath(path, p);
        canvas.restoreToCount(save);
        if (l + r + run + gap + dash < cx) canvas.drawLine(l + r + run + gap, t, l + r + run + gap + dash, t, p);
        if (t + r + side + gap + sideDash < cy) canvas.drawLine(l, t + r + side + gap, l, t + r + side + gap + sideDash, p);
        // Bottom right, the same turned round.
        save = canvas.save();
        canvas.clipRect(Math.max(rt - r - run, cx), Math.max(b - r - side, cy), rt + pad, b + pad);
        canvas.drawPath(path, p);
        canvas.restoreToCount(save);
        if (rt - r - run - gap - dash > cx) canvas.drawLine(rt - r - run - gap, b, rt - r - run - gap - dash, b, p);
        if (b - r - side - gap - sideDash > cy) canvas.drawLine(rt, b - r - side - gap, rt, b - r - side - gap - sideDash, p);
        p.setStyle(Paint.Style.FILL);
    }

    private final android.graphics.Path spaceCornerPath = new android.graphics.Path();

    // Neo theme: dark navy keys with a static blue neon rim, glowing at 35%.
    static final int NEO_SHELL = 0xFF07080D;
    static final int NEO_KEY_BG = 0xFF131624;
    static final int NEO_COLOR = 0xFF2979FF;
    private static final float NEO_GLOW = 0.35f;
    private final Paint neoRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint neoGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF neoRimRect = new RectF();
    private int neoShaderWidth = -1;

    public boolean isNeoTheme() {
        return themeMode == KeyboardPreferences.THEME_NEO;
    }

    /** The neon light across the keyboard: darker at the edges, brightest in the middle. */
    static int[] neoBand(int c) {
        int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
        int dark = Color.rgb(Math.round(r * 0.42f), Math.round(g * 0.42f), Math.round(b * 0.42f));
        int light = Color.rgb(Math.round(r + (255 - r) * 0.52f), Math.round(g + (255 - g) * 0.52f),
                Math.round(b + (255 - b) * 0.52f));
        return new int[]{dark, c, light, c, dark};
    }

    /** A neon rim around the key's visible shape: a soft wide glow under a thin bright line. */
    private void drawNeoKeyRim(Canvas canvas, KeyDef key, boolean pressed) {
        if (keyboardStyle == KeyboardPreferences.STYLE_BLACKBERRY_FRETS) return;
        // Borderless draws no letter keys or space bar, so they get no rim either (only when pressed).
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_BORDERLESS && !pressed
                && (key.type == KeyType.CHAR || key.type == KeyType.SPACE)) return;
        int w = Math.max(1, getWidth());
        if (neoShaderWidth != w) {
            neoShaderWidth = w;
            LinearGradient band = new LinearGradient(0f, 0f, w, 0f, neoBand(NEO_COLOR), null, Shader.TileMode.CLAMP);
            neoRimPaint.setShader(band);
            neoGlowPaint.setShader(band);
            neoRimPaint.setStyle(Paint.Style.STROKE);
            neoGlowPaint.setStyle(Paint.Style.STROKE);
        }
        float radius = neoKeyShape(key, neoRimRect);
        neoGlowPaint.setStrokeWidth((pressed ? 5.6f : 3.2f) * density);
        neoGlowPaint.setAlpha(Math.round((pressed ? 120 : 56) * NEO_GLOW));
        canvas.drawRoundRect(neoRimRect, radius, radius, neoGlowPaint);
        neoRimPaint.setStrokeWidth((pressed ? 1.8f : 1.35f) * density);
        neoRimPaint.setAlpha(Math.round((pressed ? 255 : 225) * NEO_GLOW));
        canvas.drawRoundRect(neoRimRect, radius, radius, neoRimPaint);
    }

    /** The key's visible shape in the current key style, as drawStyledKeyCell() draws it; returns its corner radius. */
    private float neoKeyShape(KeyDef key, RectF out) {
        RectF raw = key.rect;
        boolean pillKey = key.type == KeyType.SYMBOLS || key.type == KeyType.KEYBOARD || key.type == KeyType.ENTER;
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {
            float[] v = visibleKeyBox(raw);
            out.set(v[0], v[1], v[2], v[3]);
            return v[4];
        }
        float[] in = keyVisibleInsetTopRight(shapeType(key));
        float bottom = in[1];
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL || keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND) {
            boolean soft = keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND;
            bottom = materialBottomInsetDp(shapeType(key), soft) * density + tabletKeyGapY + numericGapPx();
        }
        out.set(raw.left + in[0], raw.top + in[1], raw.right - in[0], raw.bottom - bottom);
        boolean roundSpecial = pillKey && (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL
                || keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND
                || keyboardStyle == KeyboardPreferences.STYLE_GBOARD_BORDERLESS);
        return roundSpecial ? out.height() / 2f : in[2];
    }

    /** The gradient theme's background for panels (clipboard, emoji) that cover the keyboard. */
    public static android.graphics.drawable.GradientDrawable newGradientShellDrawable() {
        return new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{GRADIENT_TOP, GRADIENT_MID, GRADIENT_BOTTOM});
    }

    /** Color for the navigation bar under the keyboard: the bottom of the gradient. */
    public int getNavBarColor() {
        // The bkey shape's bottom row reaches the bottom edge: the bar under it takes the color
        // of that row's keys (the strip below the row is painted the same, see drawShellBackground).
        if (fretsBottomStrip()) return keySpecialBgPaint.getColor();
        if (isSilverTheme()) return SILVER_BOTTOM;
        return isGradientTheme() ? GRADIENT_BOTTOM : bgShellPaint.getColor();
    }

    /** Color beside the keyboard (one-handed mode): the keyboard's own background, not the bottom row's. */
    public int getSideStripColor() {
        if (isSilverTheme()) return SILVER_BOTTOM;
        return isGradientTheme() ? GRADIENT_BOTTOM : bgShellPaint.getColor();
    }

    /** The bkey shape on a theme with solid keys: the bottom row's color runs on under it. */
    private boolean fretsBottomStrip() {
        return keyboardStyle == KeyboardPreferences.STYLE_BLACKBERRY_FRETS && !isGradientTheme();
    }

    private final Paint fretsStripPaint = new Paint();

    /** Under the bkey shape's bottom row, down to the edge: that row's key color, so the bar below matches. */
    private void drawFretsBottomStrip(Canvas canvas) {
        if (!fretsBottomStrip() || rows.isEmpty() || rows.get(rows.size() - 1).isEmpty()) return;
        float bottom = 0f;
        for (KeyDef k : rows.get(rows.size() - 1)) bottom = Math.max(bottom, k.rect.bottom);
        if (bottom <= 0f || bottom >= getHeight()) return;
        fretsStripPaint.setColor(keySpecialBgPaint.getColor());
        canvas.drawRect(0f, bottom, getWidth(), getHeight(), fretsStripPaint);
    }

    private void drawShellBackground(Canvas canvas) {
        if (!isGradientTheme() && !isSilverTheme()) {
            bgShellPaint.setShader(null);
            canvas.drawRect(0f, 0f, getWidth(), getHeight(), bgShellPaint);
            drawFretsBottomStrip(canvas);
            return;
        }
        int h = Math.max(1, getHeight());
        if (bgShellPaint.getShader() == null || gradientShaderHeight != h) {
            gradientShaderHeight = h;
            int[] colors = isSilverTheme() ? new int[]{SILVER_TOP, SILVER_MID, SILVER_BOTTOM}
                    : new int[]{GRADIENT_TOP, GRADIENT_MID, GRADIENT_BOTTOM};
            bgShellPaint.setShader(new LinearGradient(0f, 0f, 0f, h, colors, null, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), bgShellPaint);
        drawFretsBottomStrip(canvas);
    }

    public boolean isDynamicTheme() {
        return themeMode == KeyboardPreferences.THEME_DYNAMIC;
    }

    private void applyThemeColors() {
        bgShellPaint.setShader(null);
        // Dynamic starts from the white or Matte black theme and then takes the system palette.
        final int mode = !isDynamicTheme() ? themeMode
                : prefs.systemIsNight() ? KeyboardPreferences.THEME_BLACKBERRY_DARK : KeyboardPreferences.THEME_GBOARD_WHITE;
        applyThemeColors(mode);
        shiftActiveAccentPaint.setColor(TOOL_ACTIVE_ACCENT);
        if (isDynamicTheme()) applyDynamicColors(DynamicTheme.colors(getContext(), prefs.systemIsNight()));
    }

    private void applyDynamicColors(int[] c) {
        bgShellPaint.setColor(c[DynamicTheme.SHELL]);
        sugBarPaint.setColor(c[DynamicTheme.SHELL]);
        sugCenterHighlightPaint.setColor(c[DynamicTheme.KEY]);
        sugFlashPaint.setColor(c[DynamicTheme.SPECIAL]);
        keyBgPaint.setColor(c[DynamicTheme.KEY]);
        keyShadowPaint.setColor(c[DynamicTheme.SHADOW]);
        keySpecialBgPaint.setColor(c[DynamicTheme.SPECIAL]);
        keyPressedPaint.setColor(c[DynamicTheme.PRESSED]);
        fretLinePaint.setColor(c[DynamicTheme.LINE]);
        keyDividerPaint.setColor(c[DynamicTheme.LINE]);
        mainTextPaint.setColor(c[DynamicTheme.LABEL]);
        subTextPaint.setColor(c[DynamicTheme.SUB]);
        sugTextPaint.setColor(c[DynamicTheme.LABEL]);
        sugPrimaryTextPaint.setColor(c[DynamicTheme.LABEL]);
        flyingWordPaint.setColor(c[DynamicTheme.LABEL]);
        flyingBadgeBgPaint.setColor(c[DynamicTheme.KEY]);
        flyingBadgeBorderPaint.setColor(c[DynamicTheme.ENTER]);
        popupCardBgPaint.setColor(c[DynamicTheme.KEY]);
        popupCardBorderPaint.setColor(c[DynamicTheme.OUTLINE]);
        popupTextPaint.setColor(c[DynamicTheme.LABEL]);
        popupEdgePaint.setColor(c[DynamicTheme.SHADOW]);
        iconStrokePaint.setColor(c[DynamicTheme.LABEL]);
        toolbarIconColor = c[DynamicTheme.LABEL];
        enterArrowPaint.setColor(c[DynamicTheme.LABEL]);
        shiftActiveAccentPaint.setColor(c[DynamicTheme.ENTER]);
    }

    /** The letters, icons and bar words of every theme: one near-black on light themes, and one
     *  soft white on dark ones. */
    static final int LETTERS_ON_LIGHT = 0xFF1F1F1F, LETTERS_ON_DARK = 0xFFE3E3E3;

    private void applyThemeColors(int themeMode) {
        if (themeMode == KeyboardPreferences.THEME_NEO) {
            bgShellPaint.setColor(NEO_SHELL);
            sugBarPaint.setColor(Color.parseColor("#0C0E17"));
            sugCenterHighlightPaint.setColor(Color.parseColor("#161A2B"));
            sugFlashPaint.setColor(Color.parseColor("#1E293B"));
            keyBgPaint.setColor(NEO_KEY_BG);
            keyShadowPaint.setColor(Color.parseColor("#040508"));
            keySpecialBgPaint.setColor(Color.parseColor("#0E111D"));
            keyPressedPaint.setColor(Color.parseColor("#1D2238"));
            fretLinePaint.setColor(Color.parseColor("#20263B"));
            keyDividerPaint.setColor(Color.parseColor("#181D2E"));
            mainTextPaint.setColor(LETTERS_ON_DARK);
            subTextPaint.setColor(Color.parseColor("#94A3B8"));
            sugTextPaint.setColor(mainTextPaint.getColor());
            sugPrimaryTextPaint.setColor(mainTextPaint.getColor());
            flyingWordPaint.setColor(mainTextPaint.getColor());
            flyingBadgeBgPaint.setColor(NEO_KEY_BG);
            flyingBadgeBorderPaint.setColor(NEO_COLOR);
            popupCardBgPaint.setColor(NEO_KEY_BG);
            popupCardBorderPaint.setColor(Color.parseColor("#2E3754"));
            popupTextPaint.setColor(mainTextPaint.getColor());
            popupEdgePaint.setColor(Color.parseColor("#23293F"));
            iconStrokePaint.setColor(mainTextPaint.getColor());
            toolbarIconColor = iconStrokePaint.getColor();
            enterArrowPaint.setColor(mainTextPaint.getColor());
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
            mainTextPaint.setColor(LETTERS_ON_DARK);
            subTextPaint.setColor(Color.parseColor("#D8CFF2"));
            sugTextPaint.setColor(mainTextPaint.getColor());
            sugPrimaryTextPaint.setColor(mainTextPaint.getColor());
            flyingWordPaint.setColor(mainTextPaint.getColor());
            flyingBadgeBgPaint.setColor(Color.parseColor("#3B3C7E"));
            flyingBadgeBorderPaint.setColor(GRADIENT_ENTER);
            popupCardBgPaint.setColor(Color.parseColor("#3B3C7E"));
            popupCardBorderPaint.setColor(Color.parseColor("#8E7CC3"));
            popupTextPaint.setColor(mainTextPaint.getColor());
            popupEdgePaint.setColor(Color.parseColor("#5B4E9A"));
            iconStrokePaint.setColor(mainTextPaint.getColor());
            // Letters, key icons and toolbar icons share one white.
            toolbarIconColor = mainTextPaint.getColor();
            enterArrowPaint.setColor(mainTextPaint.getColor());
        } else if (themeMode == KeyboardPreferences.THEME_SILVER) {
            // The keyboard draws the gradient; panels that cover it use the plain light grey.
            bgShellPaint.setColor(SILVER_PANEL);
            sugBarPaint.setColor(SILVER_TOP);
            sugCenterHighlightPaint.setColor(Color.parseColor("#E8EBEF"));
            sugFlashPaint.setColor(Color.parseColor("#DBEAFE"));
            // Half a step off pure white, as the white theme.
            keyBgPaint.setColor(Color.parseColor("#FAFBFC"));
            keyShadowPaint.setColor(Color.parseColor("#8E97A4"));
            keySpecialBgPaint.setColor(Color.parseColor("#DCE2EA"));
            keyPressedPaint.setColor(Color.parseColor("#CBD5E1"));
            fretLinePaint.setColor(Color.parseColor("#C3CAD4"));
            keyDividerPaint.setColor(Color.parseColor("#C3CAD4"));
            mainTextPaint.setColor(LETTERS_ON_LIGHT);
            subTextPaint.setColor(Color.parseColor("#64748B"));
            sugTextPaint.setColor(mainTextPaint.getColor());
            sugPrimaryTextPaint.setColor(mainTextPaint.getColor());
            flyingWordPaint.setColor(mainTextPaint.getColor());
            flyingBadgeBgPaint.setColor(Color.parseColor("#FFFFFF"));
            flyingBadgeBorderPaint.setColor(Color.parseColor("#2563EB"));
            popupCardBgPaint.setColor(keyBgPaint.getColor());
            popupCardBorderPaint.setColor(Color.parseColor("#94A3B8"));
            popupTextPaint.setColor(mainTextPaint.getColor());
            popupEdgePaint.setColor(Color.parseColor("#C5CDD8"));
            iconStrokePaint.setColor(mainTextPaint.getColor());
            toolbarIconColor = iconStrokePaint.getColor();
            enterArrowPaint.setColor(mainTextPaint.getColor());
        } else if (themeMode == KeyboardPreferences.THEME_GBOARD_WHITE) {
            bgShellPaint.setColor(Color.parseColor("#EAEEF3"));
            sugBarPaint.setColor(bgShellPaint.getColor());
            sugCenterHighlightPaint.setColor(Color.parseColor("#E8EEF5"));
            sugFlashPaint.setColor(Color.parseColor("#DBEAFE"));
            // A touch off pure white: as clear, a little easier on the eyes.
            keyBgPaint.setColor(Color.parseColor("#FBFCFE"));
            keyShadowPaint.setColor(Color.parseColor("#C5CDD8"));
            keySpecialBgPaint.setColor(Color.parseColor("#D8DEE7"));
            keyPressedPaint.setColor(Color.parseColor("#CBD5E1"));
            fretLinePaint.setColor(Color.parseColor("#D5DCE6"));
            keyDividerPaint.setColor(Color.parseColor("#DCE2EA"));
            mainTextPaint.setColor(LETTERS_ON_LIGHT);
            subTextPaint.setColor(Color.parseColor("#64748B"));
            sugTextPaint.setColor(mainTextPaint.getColor());
            sugPrimaryTextPaint.setColor(mainTextPaint.getColor());
            flyingWordPaint.setColor(mainTextPaint.getColor());
            flyingBadgeBgPaint.setColor(Color.parseColor("#FFFFFF"));
            flyingBadgeBorderPaint.setColor(Color.parseColor("#2563EB"));
            popupCardBgPaint.setColor(keyBgPaint.getColor());
            popupCardBorderPaint.setColor(Color.parseColor("#94A3B8"));
            popupTextPaint.setColor(mainTextPaint.getColor());
            popupEdgePaint.setColor(Color.parseColor("#C5CDD8"));
            iconStrokePaint.setColor(mainTextPaint.getColor());
            toolbarIconColor = iconStrokePaint.getColor();
            enterArrowPaint.setColor(mainTextPaint.getColor());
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
            mainTextPaint.setColor(LETTERS_ON_DARK);
            subTextPaint.setColor(Color.parseColor("#94A3B8"));
            sugTextPaint.setColor(mainTextPaint.getColor());
            sugPrimaryTextPaint.setColor(mainTextPaint.getColor());
            flyingWordPaint.setColor(mainTextPaint.getColor());
            flyingBadgeBgPaint.setColor(Color.parseColor("#1E293B"));
            flyingBadgeBorderPaint.setColor(Color.parseColor("#38BDF8"));
            popupCardBgPaint.setColor(keyBgPaint.getColor());
            popupCardBorderPaint.setColor(Color.parseColor("#475569"));
            popupTextPaint.setColor(mainTextPaint.getColor());
            popupEdgePaint.setColor(Color.parseColor("#334155"));
            iconStrokePaint.setColor(mainTextPaint.getColor());
            // Letters, key icons and toolbar icons share one white.
            toolbarIconColor = mainTextPaint.getColor();
            enterArrowPaint.setColor(mainTextPaint.getColor());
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
            mainTextPaint.setColor(LETTERS_ON_DARK);
            subTextPaint.setColor(Color.parseColor("#86A896"));
            sugTextPaint.setColor(mainTextPaint.getColor());
            sugPrimaryTextPaint.setColor(mainTextPaint.getColor());
            flyingWordPaint.setColor(mainTextPaint.getColor());
            flyingBadgeBgPaint.setColor(Color.parseColor("#1B3126"));
            flyingBadgeBorderPaint.setColor(Color.parseColor("#34D399"));
            popupCardBgPaint.setColor(keyBgPaint.getColor());
            popupCardBorderPaint.setColor(Color.parseColor("#3F6B52"));
            popupTextPaint.setColor(mainTextPaint.getColor());
            popupEdgePaint.setColor(Color.parseColor("#2A4A39"));
            iconStrokePaint.setColor(mainTextPaint.getColor());
            // Letters, key icons and toolbar icons share one white.
            toolbarIconColor = mainTextPaint.getColor();
            enterArrowPaint.setColor(mainTextPaint.getColor());
        } else {
            bgShellPaint.setColor(Color.parseColor("#181818"));
            sugBarPaint.setColor(bgShellPaint.getColor());
            sugCenterHighlightPaint.setColor(Color.parseColor("#20232A"));
            sugFlashPaint.setColor(Color.parseColor("#2E2E2E"));
            keyBgPaint.setColor(Color.parseColor("#313131"));
            keyShadowPaint.setColor(Color.parseColor("#090909"));
            keySpecialBgPaint.setColor(Color.parseColor("#2A2A2A"));
            keyPressedPaint.setColor(Color.parseColor("#3A3A3A"));
            fretLinePaint.setColor(Color.parseColor("#3B3B3B"));
            keyDividerPaint.setColor(Color.parseColor("#363636"));
            mainTextPaint.setColor(LETTERS_ON_DARK);
            subTextPaint.setColor(Color.parseColor("#9CA3AF"));
            sugTextPaint.setColor(mainTextPaint.getColor());
            sugPrimaryTextPaint.setColor(mainTextPaint.getColor());
            flyingWordPaint.setColor(mainTextPaint.getColor());
            flyingBadgeBgPaint.setColor(Color.parseColor("#222631"));
            flyingBadgeBorderPaint.setColor(Color.parseColor("#10B981"));
            popupCardBgPaint.setColor(keyBgPaint.getColor());
            popupCardBorderPaint.setColor(Color.parseColor("#525B6C"));
            popupTextPaint.setColor(mainTextPaint.getColor());
            popupEdgePaint.setColor(Color.parseColor("#3A3A3A"));
            iconStrokePaint.setColor(mainTextPaint.getColor());
            // Letters, key icons and toolbar icons share one white.
            toolbarIconColor = mainTextPaint.getColor();
            enterArrowPaint.setColor(mainTextPaint.getColor());
        }
    }

    public int getShellColor() {
        return bgShellPaint.getColor();
    }

    public boolean isLightTheme() {
        return themeMode == KeyboardPreferences.THEME_GBOARD_WHITE || isSilverTheme()
                || (isDynamicTheme() && !prefs.systemIsNight());
    }

    private float getSuggestionBarHeight() {
        return 44f * density * suggestionBarScale;
    }

    /** The tallest a key's letter may be, as a share of the key's visible height. */
    private static final float MAX_LABEL_TO_KEY_HEIGHT = 0.78f;

    private final RectF letterKeyShape = new RectF();

    /** How tall a letter key looks (its drawn shape, not its touch area); unlimited before layout. */
    private float letterKeyVisibleHeight() {
        for (List<KeyDef> row : rows) {
            for (KeyDef k : row) {
                if (k.type == KeyType.CHAR && k.rect.height() > 0f) {
                    // The bkey style's keys fill their rows, lines between them.
                    if (keyboardStyle == KeyboardPreferences.STYLE_BLACKBERRY_FRETS) return k.rect.height();
                    neoKeyShape(k, letterKeyShape);
                    return letterKeyShape.height();
                }
            }
        }
        return Float.MAX_VALUE;
    }

    /** One letter row's height: the rows share the fixed key area (see keyAreaHeightForScale). */
    private float getKeyRowHeight() {
        return keyRowsHeightForScale(fittedScale()) / (letterRowCount() + (numberRowShown ? NUMBER_ROW_HEIGHT : 0f));
    }

    private float getBottomRowHeight() {
        return bottomRowHeightForScale(fittedScale());
    }

    /** The keys never take more than this part of the screen's height (LatinIME and BlackBerry: 46%). */
    private static final float MAX_KEYS_SCREEN_FRACTION = 0.46f;
    /** On a phone-sized screen held sideways, the whole keyboard (toolbar, keys, the gap under
     *  them) at most half the screen. */
    private static final float LANDSCAPE_MAX_SCREEN_FRACTION = 0.5f;

    /**
     * The chosen keyboard size, made smaller only when the keys would take more than 46% of the
     * screen's height (landscape, small screens), as LatinIME and the BlackBerry keyboard do.
     */
    private float fittedScale() {
        float largest = largestScaleHere();
        float scale = Math.min(userScale(), largest);
        // A small size picked upright stays big enough to tap on a screen with a lower height.
        if (heightByScreen) scale = Math.max(scale, Math.min(smallestResizeScale(), largest));
        // A field open over the keys on a short screen lowers it further.
        if (maxHeightPx > 0) scale = Math.min(scale, scaleForHeight(maxHeightPx));
        if (!oneHandedLayout) return scale;
        // Only the key rows give up the room, so the whole keyboard ends up 5% shorter.
        float keys = keyAreaHeightForScale(scale) + bottomRowHeightForScale(scale);
        float total = contentHeightForScale(scale) + bottomSafeDp * density;
        return keys <= 0f ? scale : scale * (1f - (1f - ONE_HANDED_HEIGHT) * total / keys);
    }

    /** The scale at which the whole keyboard (toolbar, keys, the gap under them) is this tall. */
    private float scaleForHeight(int height) {
        float extra = belowKeysPx();
        float atZero = contentHeightForScale(0f) + extra;
        float per = contentHeightForScale(1f) + extra - atZero;
        return per > 0f ? Math.max(MIN_SCALE, (height - atZero) / per) : Float.MAX_VALUE;
    }

    /** The saved size for this screen and way of holding it: the phone upright (""), sideways,
     *  and a large screen each keep their own, so resizing in one leaves the others alone. */
    private String scaleMode() {
        android.content.res.Configuration c = getResources().getConfiguration();
        return (c.smallestScreenWidthDp >= 600 ? "_wide" : "")
                + (c.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? "_land" : "");
    }

    /** The size picked for this screen, before the screen's own limits. */
    float userScale() {
        String mode = scaleMode();
        if (!mode.equals(keyboardScaleMode)) {
            keyboardScale = prefs.getKeyboardScale(mode);
            keyboardScaleMode = mode;
        }
        return keyboardScale;
    }

    /** The smallest size the resize offers here: the upright minimum, or a fifth below the
     *  largest where that is less, never so small the keys crowd together. */
    private static final float MIN_RESIZE_SCALE = 0.64f;
    float smallestResizeScale() {
        float largest = largestScaleHere();
        return Math.max(MIN_RESIZE_SCALE / Math.min(1f, screenHeightFactor()), Math.min(0.70f, largest * 0.8f));
    }

    /** The smallest size the keyboard is ever drawn at. */
    private static final float MIN_SCALE = 0.5f;

    /** The largest size this screen allows: the keys at most 46% of its height, and on a
     *  phone-sized screen held sideways the whole keyboard at most half of it, as on Gboard,
     *  so the app keeps the other half. */
    float largestScaleHere() {
        // The keys' height grows in a straight line with the scale (less a fixed gap cut on its side).
        // Measured without the number row: as on Gboard, it adds its room on top of these limits.
        float keysAtZero = keyAreaHeightForScale(0f, false) + bottomRowHeightForScale(0f);
        float perScale = keyAreaHeightForScale(1f, false) + bottomRowHeightForScale(1f) - keysAtZero;
        float maxKeys = getResources().getDisplayMetrics().heightPixels * MAX_KEYS_SCREEN_FRACTION;
        float scale = perScale <= 0f || maxKeys <= 0f ? RESIZE_DRAG_MAX_SCALE
                : Math.max(MIN_SCALE, (maxKeys - keysAtZero) / perScale);
        if (shortScreenSideways()) {
            int half = Math.round(getResources().getDisplayMetrics().heightPixels * LANDSCAPE_MAX_SCREEN_FRACTION);
            float extra = belowKeysPx();
            float atZero = getSuggestionBarHeight() + barKeyGapPx() + keyAreaHeightForScale(0f, false)
                    + bottomRowHeightForScale(0f) + extra;
            float per = keyAreaHeightForScale(1f, false) + bottomRowHeightForScale(1f) + getSuggestionBarHeight()
                    + barKeyGapPx() + extra - atZero;
            if (per > 0f) scale = Math.min(scale, Math.max(MIN_SCALE, (half - atZero) / per));
        }
        return Math.min(RESIZE_DRAG_MAX_SCALE, scale);
    }

    /** The keyboard's greatest height while a field (search or sticker) is open above
     *  it on a screen too short for both; 0 for none. */
    private int maxHeightPx = 0;

    /** The keyboard's height without that limit. */
    /** The whole keyboard's height at this scale: the content and the gap under the keys. */
    private int heightForScale(float scale) {
        return (int) contentHeightForScale(scale) + belowKeysPx();
    }

    public int naturalHeightPx() {
        int saved = maxHeightPx;
        maxHeightPx = 0;
        int h = (int) contentHeightForScale(fittedScale()) + belowKeysPx();
        maxHeightPx = saved;
        return h;
    }

    public void setMaxHeightPx(int px) {
        if (maxHeightPx == px) return;
        maxHeightPx = px;
        requestLayout();
        invalidate();
    }

    /** One-handed mode makes the narrower keyboard 5% shorter, so its keys keep their shape. */
    private static final float ONE_HANDED_HEIGHT = 0.95f;
    private boolean oneHandedLayout;

    public void setOneHandedLayout(boolean on) {
        if (oneHandedLayout == on) return;
        oneHandedLayout = on;
        requestLayout();
    }

    private float keyRowHeightForScale(float scale) {
        return 52f * density * scale * screenHeightFactor() - landscapeGapCutPx();
    }

    private float bottomRowHeightForScale(float scale) {
        return 50f * density * scale * screenHeightFactor() - landscapeGapCutPx();
    }

    /** What 100% means on this screen, against the one height every screen had before: the four
     *  rows' height as other keyboards set it for each screen size. New installs only. */
    private float screenHeightFactor() {
        if (!heightByScreen) return 1f;
        android.content.res.Configuration c = getResources().getConfiguration();
        int sw = c.smallestScreenWidthDp;
        if (sw >= 600) return isLargeTablet() ? 272f / 240f : 228f / 240f;
        // Sideways part of the height goes with the smaller row gaps (landscapeGapCutPx).
        if (c.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            return sw >= WIDE_PHONE_MIN_WIDTH_DP ? 0.819f : sw >= 350 ? 0.778f : 0.761f;
        }
        return sw >= WIDE_PHONE_MIN_WIDTH_DP ? 1f : sw >= 350 ? 207f / 240f : 197f / 240f;
    }

    private boolean isLargeTablet() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        if (m.xdpi <= 0f || m.ydpi <= 0f) return false;
        double w = m.widthPixels / m.xdpi, h = m.heightPixels / m.ydpi;
        return Math.min(w, h) >= 4.56 && Math.hypot(w, h) >= 9.3;
    }

    /** On a phone-sized screen held sideways the gap between key rows shrinks to this (from about
     *  11dp on the default shape) while the keys keep their height, as LatinIME and Gboard do. */
    private static final float LANDSCAPE_ROW_GAP_DP = 4f;
    /** What the round keys' rows give up sideways (their shape has its own spacing). */
    private static final float CIRCLES_LANDSCAPE_GAP_CUT_DP = 7f;

    private float landscapeGapCutPx() {
        // The bkey style's keys fill their rows with no gap between them, so it has nothing to cut.
        if (keyboardStyle == KeyboardPreferences.STYLE_BLACKBERRY_FRETS || !shortScreenSideways()) return 0f;
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) return CIRCLES_LANDSCAPE_GAP_CUT_DP * density;
        // Every shape keeps the same gap, whatever room its keys leave between rows upright.
        return Math.max(0f, styleRowGapPx() - LANDSCAPE_ROW_GAP_DP * density);
    }

    /** The number pad's rows sit closer than the letters' upright. Sideways the rows already have
     *  the small landscape gap, so nothing more is taken off it. */
    private float numericGapPx() {
        if (!isNumericFieldMode || shortScreenSideways()) return 0f;
        return (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL ? -1.4f : -1.9f) * density;
    }

    /** The gap a letter key's shape leaves between rows upright: the room above it and under it. */
    private float styleRowGapPx() {
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL || keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND) {
            boolean soft = keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND;
            return (materialTopInsetDp(KeyType.CHAR, soft) + materialBottomInsetDp(KeyType.CHAR, soft)) * density;
        }
        // The other shapes leave the same room above and under; the inset less the gap already applied.
        float applied = tabletKeyGapY + numericGapPx();
        return 2f * (keyVisibleInsetTopRight(KeyType.CHAR)[1] - applied);
    }

    /** A phone-sized screen (a phone, or a foldable's outer screen) held sideways. A large screen
     *  (a tablet, or a foldable opened) has room to spare on its side and keeps its usual layout. */
    private boolean shortScreenSideways() {
        android.content.res.Configuration c = getResources().getConfiguration();
        return c.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && c.smallestScreenWidthDp < 600;
    }

    private float extraBottomRowGapPx() {
        return 0f;
    }

    // A little room between the line under the suggestion bar and the first row of keys.
    private float barKeyGapPx() {
        return 3.3f * density;
    }

    /** The rows of letters (or symbols), without the number row and the bottom row. */
    private int letterRowCount() {
        return Math.max(3, rows.size() - 1 - (numberRowShown ? 1 : 0));
    }

    /** The number row's keys are a little shorter than the letter rows. */
    private static final float NUMBER_ROW_HEIGHT = 0.94f;
    private boolean numberRowShown;

    /** How much taller the keyboard gets with the number row, in letter rows: as on Gboard, a
     *  little over half a row, the rest of the number row's room coming from slightly shorter rows. */
    private static final float NUMBER_ROW_GROWTH = 0.6f;

    /** How much of the gap between rows goes with the number row on: the default 10dp becomes
     *  7dp, the same under every row (the number row's included), so the rows are evenly spaced. */
    private static final float MATERIAL_NUMBER_ROW_GAP_SHRINK = 3f / 10f;
    /** On a wide phone: 11dp becomes 8.3dp. */
    private static final float WIDE_PHONE_NUMBER_ROW_GAP_SHRINK = 8f / 33f;
    private static final float NUMBER_ROW_GAP_SHRINK = 4f / 11f;

    /** The number row keeps its room on every page (the symbols pages included) while it is on:
     *  always, or in a password field when it is only for passwords. */
    private boolean numberRowRoomKept() {
        return isNumberRowActive() && !isNumericFieldMode;
    }

    /**
     * The room above the bottom row, fixed as on Gboard and LatinIME: the keyboard keeps one height
     * whatever page it shows, and the rows share it. The always-on number row (or the one for
     * passwords) adds a little over half a row to it, as on Gboard.
     */
    private float keyAreaHeightForScale(float scale) {
        return keyAreaHeightForScale(scale, numberRowRoomKept());
    }

    private float keyAreaHeightForScale(float scale, boolean withNumberRow) {
        return keyRowHeightForScale(scale) * (letterRowCount() + (withNumberRow ? NUMBER_ROW_GROWTH : 0f));
    }

    /** All the rows above the bottom row, the number row's share included (the area less its gap). */
    private float keyRowsHeightForScale(float scale) {
        return keyAreaHeightForScale(scale);
    }

    // Total height the real (committed) keyboard content needs at the given scale --
    // same formula onMeasure() uses, just parameterized so the resize-preview overlay
    // can ask "where would the boundary be at scale X" without touching onMeasure.
    private float contentHeightForScale(float scale) {
        return getSuggestionBarHeight() + barKeyGapPx() + keyRowsHeightForScale(scale)
                + bottomRowHeightForScale(scale) + extraBottomRowGapPx();
    }

    /** The vibrator and what it can do, looked up once (as LatinIME's AudioAndHapticFeedbackManager does). */
    private android.os.Vibrator vibrator;
    private boolean vibratorChecked, vibratorPresent, vibratorClicks;

    private void vibrateTap(boolean longPress) {
        if (!prefs.isVibrationEnabled()) return;
        int ms = prefs.getVibrationMs();
        if (ms > 0) {
            try {
                if (!vibratorChecked) {
                    vibratorChecked = true;
                    vibrator = (android.os.Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
                    vibratorPresent = vibrator != null && vibrator.hasVibrator();
                    vibratorClicks = vibratorPresent && android.os.Build.VERSION.SDK_INT >= 30
                            && vibrator.areAllPrimitivesSupported(android.os.VibrationEffect.Composition.PRIMITIVE_CLICK);
                }
                android.os.Vibrator vib = vibrator;
                if (vibratorPresent) {
                    int d = longPress ? Math.min(60, ms * 3 / 2) : ms;
                    // Android 11+: a short, sharp "click" from the phone's haptics, its strength
                    // following the slider, instead of a buzz of that many milliseconds. Phones
                    // without it keep the buzz.
                    if (vibratorClicks) {
                        float scale = Math.max(0.3f, Math.min(1f, 0.3f + 0.7f * (Math.min(d, 30) - 5) / 25f));
                        vib.vibrate(android.os.VibrationEffect.startComposition()
                                .addPrimitive(android.os.VibrationEffect.Composition.PRIMITIVE_CLICK, longPress ? 1f : scale)
                                .compose());
                        return;
                    }
                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        vib.vibrate(android.os.VibrationEffect.createOneShot(d, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                    } else {
                        vib.vibrate(d);
                    }
                    return;
                }
            } catch (Exception ignored) {}
        }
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

    public boolean isGreek() {
        return isGreek;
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

    /** The space between the bottom row of keys and the bottom of this view. */
    public float getBelowBottomRowPx() {
        int h = getHeight() > 0 ? getHeight() : getMeasuredHeight();
        return Math.max(0f, h - contentHeightForScale(fittedScale()) + extraBottomRowGapPx());
    }

    public float getBottomRowEdgeInsetPx(int widthPx) {
        return isSplitKeyboardActive(widthPx) ? widthPx * 0.03f : sideMarginDp() * density;
    }

    /** The margin that puts each style's first key at SCREEN_EDGE_TO_KEY_DP from the screen edge. */
    private float sideMarginDp() {
        // The bkey style's keys fill their cells, edge to edge with lines; it keeps its own margin.
        if (keyboardStyle == KeyboardPreferences.STYLE_BLACKBERRY_FRETS) return BKEY_SIDE_MARGIN_DP;
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL && wideKeyGaps()) return WIDE_PHONE_EDGE_TO_KEY_DP - materialKeyInsetXDp();
        return Math.max(0f, SCREEN_EDGE_TO_KEY_DP - keyFaceInsetXDp());
    }

    /** How far each style draws its key face inside its cell, left and right (see drawStyledKeyCell). */
    private float keyFaceInsetXDp() {
        switch (keyboardStyle) {
            case KeyboardPreferences.STYLE_GBOARD_MATERIAL: return materialKeyInsetXDp();
            case KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND: return 2.6f;
            case KeyboardPreferences.STYLE_GBOARD_BORDERLESS: return 3.0f;
            case KeyboardPreferences.STYLE_OUTLINED: return 2.55f; // 3.2 less the outline stroke
            case KeyboardPreferences.STYLE_KEYCAP_3D: return 2.8f;
            case KeyboardPreferences.STYLE_SOFT_RAISED: return 2.6f;
            case KeyboardPreferences.STYLE_CIRCLES: return 3.0f;
            case KeyboardPreferences.STYLE_GLASS: return 2.15f; // 2.8 less the rim stroke
            case KeyboardPreferences.STYLE_GBOARD_ROUNDED: return 2.6f;
            case KeyboardPreferences.STYLE_MODERN_PILL: return 3.2f;
            default: return 0f;
        }
    }

    /** Half the gap between two Material keys. */
    private static final float MATERIAL_KEY_INSET_X_DP = 2.5f;
    /** The same on a phone's letter rows with eleven keys or more: 4.4dp between keys. */
    private static final float MATERIAL_NARROW_KEY_INSET_X_DP = 2.2f;
    /** On a wide phone screen Material rows sit 11dp apart instead of 10dp: this much more above
     *  and under each key. */
    private static final float WIDE_PHONE_EXTRA_INSET_DP = 0.5f;
    /** Half the gap between two Material keys there: 5.3dp between keys, and 4.7dp on the letter
     *  rows of a layout with eleven keys or more to a row (Arabic, Persian, Russian, German...). */
    private static final float WIDE_PHONE_KEY_INSET_X_DP = 8f / 3f;
    private static final float WIDE_PHONE_NARROW_KEY_INSET_X_DP = 7f / 3f;
    private static final int NARROW_KEYS_PER_ROW = 11;
    /** From the screen's edge to the first key there, on every row. */
    private static final float WIDE_PHONE_EDGE_TO_KEY_DP = 14f / 3f;
    private static final int WIDE_PHONE_MIN_WIDTH_DP = 400;

    /** A phone (or a foldable's outer screen) at least 400dp wide; a large screen has its own spacing. */
    private boolean wideKeyGaps() {
        int sw = getResources().getConfiguration().smallestScreenWidthDp;
        return sw >= WIDE_PHONE_MIN_WIDTH_DP && sw < 600 && !isNumericFieldMode;
    }

    /** Upright only: sideways the rows have one small gap for every screen. */
    private float wideRowGapInsetDp() {
        return wideKeyGaps() && !shortScreenSideways() ? WIDE_PHONE_EXTRA_INSET_DP : 0f;
    }

    private float materialKeyInsetXDp() {
        if (!wideKeyGaps()) return MATERIAL_KEY_INSET_X_DP;
        // Whole pixels, so the room is the same on both sides of a key and at both screen edges.
        return Math.round(WIDE_PHONE_KEY_INSET_X_DP * density) / density;
    }

    private float materialKeyInsetXDp(KeyType type) {
        boolean letterRowKey = type == KeyType.CHAR || type == KeyType.SHIFT || type == KeyType.BACKSPACE;
        if (!letterRowKey || !narrowKeys() || isNumericFieldMode
                || getResources().getConfiguration().smallestScreenWidthDp >= 600) return materialKeyInsetXDp();
        if (!wideKeyGaps()) return MATERIAL_NARROW_KEY_INSET_X_DP;
        return Math.round(WIDE_PHONE_NARROW_KEY_INSET_X_DP * density) / density;
    }

    /** The layout's first letter row has eleven keys or more. */
    private boolean narrowKeys() {
        int first = numberRowShown ? 1 : 0;
        return !isSymbols && rows.size() > first && rows.get(first).size() >= NARROW_KEYS_PER_ROW;
    }

    /** Screen edge to the first key's visible edge, the same for every key style. */
    private static final float SCREEN_EDGE_TO_KEY_DP = 4.6f;
    private static final float BKEY_SIDE_MARGIN_DP = 1.7f;

    private static final float ENGLISH_ROW2_INDENT_KEYS = 0.5f;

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
        if (resizeLayer != null) resizeLayer.setVisibility(enabled ? VISIBLE : GONE);
        if (enabled) {
            keyboardScale = Math.max(smallestResizeScale(), Math.min(largestScaleHere(), userScale()));
        } else if (scaleMode().equals(keyboardScaleMode)
                && Math.abs(prefs.getKeyboardScale(keyboardScaleMode) - keyboardScale) > 0.0005f) {
            // Saved once, for this screen and way of holding it only.
            prefs.setKeyboardScale(keyboardScaleMode, keyboardScale);
        }
        requestLayout();
        computeKeyBounds(getWidth());
        invalidate();
    }

    /** The bar is being dragged: the keyboard's edge has not settled yet. */
    public boolean isResizeDragging() {
        return isResizeDragMode && resizeLayer != null && resizeLayer.dragging;
    }

    /** The keyboard takes this size at once, within what the screen allows. */
    private void resizeTo(float scale) {
        scale = Math.max(smallestResizeScale(), Math.min(largestScaleHere(), scale));
        if (Math.abs(scale - userScale()) < 0.001f) return;
        keyboardScale = scale;
        requestLayout();
        computeKeyBounds(getWidth());
        invalidate();
        resizeLayer.invalidate();
    }

    /** How much room the resize needs above the keyboard for its tallest size; 0 when not resizing. */
    public int resizeRoomAbovePx() {
        if (!isResizeDragMode) return 0;
        return Math.max(0, heightForScale(largestScaleHere()) - getMeasuredHeight());
    }

    public boolean isResizeDragMode() {
        return isResizeDragMode;
    }

    public void setToolbarIdleMode(boolean idle) {
        if (this.toolbarIdleMode == idle) return;
        this.toolbarIdleMode = idle;
        heldWords = null;
        if (idle) {
            showStripToolsWhenSettled();
            // Deleting past a number or a mark has no words for a moment: the last ones stay in
            // view (they can't be tapped) until others come or the tools do, with no empty blink.
            if (!stripToolsShown && deleting && middleIconType == 0) heldWords = suggestions;
        } else {
            handler.removeCallbacks(showStripToolsRunnable);
            if (stripToolsShown) animateStripTools(0f);
            stripToolsShown = false;
            stripToolPressed = -1;
        }
        invalidate();
    }

    /** The last words, still drawn while the bar waits for deleting to settle; else null. */
    private List<String> heldWords;
    /** The last key touched is Backspace. */
    private boolean deleting;

    /** The bar shows its tools now. */
    boolean toolsOnShow() {
        return stripToolsShowing();
    }

    private float stripToolsAnim(long now) {
        if (stripAnimStart < 0) return stripAnimTo;
        long el = now - stripAnimStart;
        if (el >= stripAnimMs) {
            stripAnimStart = -1L;
            return stripAnimTo;
        }
        return stripAnimFrom + (stripAnimTo - stripAnimFrom) * (el / (float) stripAnimMs);
    }

    /** The keyboard was built again in place of one already showing (a setting changed): its
     *  tools are already on screen, so they appear without sliding in again. */
    private boolean stripAnimSkipOnce = false;

    public void showToolsWithoutAnimationOnce() {
        stripAnimSkipOnce = true;
    }

    /** Moves the tools toward {@code to} from wherever they are now; jumps when the bar isn't on screen
     *  or the toolbar animation is switched off. */
    private void animateStripTools(float to) {
        long now = SystemClock.uptimeMillis();
        float from = stripToolsAnim(now);
        stripAnimTo = to;
        boolean jump = stripAnimSkipOnce;
        stripAnimSkipOnce = false;
        if (jump || !isShown() || from == to || !prefs.isToolbarAnimationEnabled()) {
            stripAnimStart = -1L;
            return;
        }
        stripAnimFrom = from;
        stripAnimMs = Math.max(1L, Math.round(STRIP_TOOLS_ANIM_MS * Math.abs(to - from)));
        stripAnimStart = now;
    }

    /** The tools for the empty bar, as StripTools ids, in order. */
    private final java.util.Set<String> dimmedStripTools = new java.util.HashSet<>();

    /** A tool that can't be used here (one-handed on a big screen) is drawn greyed out. */
    public void setStripToolDimmed(String id, boolean dimmed) {
        if (dimmed ? dimmedStripTools.add(id) : dimmedStripTools.remove(id)) invalidate();
    }

    /** A tool that is switched on (incognito) keeps its pressed pill until it's switched off. */
    private final java.util.Set<String> activeStripTools = new java.util.HashSet<>();

    public void setStripToolActive(String id, boolean active) {
        if (active ? activeStripTools.add(id) : activeStripTools.remove(id)) invalidate();
    }

    /**
     * The fill of a switched-on tool over the given background: the keyboard's blue accent
     * (the dynamic theme's own accent) at 30%, so it reads as on in light and dark themes alike.
     */
    public int getToolActiveColor(int under) {
        int accent = isDynamicTheme()
                ? DynamicTheme.colors(getContext(), prefs.systemIsNight())[DynamicTheme.ENTER]
                : TOOL_ACTIVE_ACCENT;
        float f = 0.3f;
        int a = Math.round(Color.alpha(under) * (1 - f) + 255 * f);
        int r = Math.round(Color.red(under) * (1 - f) + Color.red(accent) * f);
        int g = Math.round(Color.green(under) * (1 - f) + Color.green(accent) * f);
        int b = Math.round(Color.blue(under) * (1 - f) + Color.blue(accent) * f);
        return Color.argb(a, r, g, b);
    }

    private static final int TOOL_ACTIVE_ACCENT = 0xFF3B82F6;
    private final Paint stripToolActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public void setStripTools(List<String> tools) {
        if (stripTools.equals(tools)) return;
        stripTools.clear();
        stripTools.addAll(tools);
        stripToolIcons.clear();
        stripToolRects.clear();
        for (String t : tools) {
            stripToolIcons.add(new KeyIcon(getContext(), ModernIconView.iconResBold(StripTools.iconType(t))));
            stripToolRects.add(new RectF());
        }
        stripToolPressed = -1;
        invalidate();
    }

    /** A finger is on the keyboard (a key held, a swipe to delete or a cursor drag going on). */
    private boolean fingerOnKeys;

    private boolean keyHeldNow() {
        return fingerOnKeys;
    }

    private void showStripToolsWhenSettled() {
        handler.removeCallbacks(showStripToolsRunnable);
        if (!toolbarIdleMode || stripToolsShown) return;
        long quiet = SystemClock.uptimeMillis() - lastKeyUpUptime;
        if (keyHeldNow() || quiet < STRIP_TOOLS_SETTLE_MS) {
            handler.postDelayed(showStripToolsRunnable, keyHeldNow() ? STRIP_TOOLS_SETTLE_MS : STRIP_TOOLS_SETTLE_MS - quiet);
            return;
        }
        stripToolsShown = true;
        heldWords = null;
        animateStripTools(1f);
        invalidate();
    }

    /** The bar looks like the toolbar only once its tools are in; while they wait for deleting to
     *  settle it keeps the plain bar, so it never shows a half-built toolbar. */
    private boolean toolbarLook() {
        return toolbarIdleMode && (stripToolsShown || stripTools.isEmpty());
    }

    private boolean stripToolsShowing() {
        return toolbarIdleMode && stripToolsShown && !stripTools.isEmpty();
    }

    private int stripToolAt(float x, float y) {
        for (int i = 0; i < stripToolRects.size(); i++) {
            if (stripToolRects.get(i).contains(x, y)) {
                return i < stripTools.size() && dimmedStripTools.contains(stripTools.get(i)) ? -1 : i;
            }
        }
        return -1;
    }

    /** The words' space between the tools button and the mic, for a keyboard {@code w} wide. */
    public float stripToolsLeft(int w) {
        return getBottomRowEdgeInsetPx(w) + 42f * density;
    }

    public float stripToolsRight(int w) {
        return w - getBottomRowEdgeInsetPx(w) - (voiceEnabled ? 42f * density : 0f);
    }

    /** Middles of the tools button and of the mic's place (used even when the mic is off). */
    private float menuCenterX(int w) {
        return getBottomRowEdgeInsetPx(w) + 21f * density;
    }

    private float micCenterX(int w) {
        return w - getBottomRowEdgeInsetPx(w) - 21f * density;
    }

    /** Every icon on the bar, the tools button and the mic included, sits the same distance
     *  from the next; with the mic off, the last tool takes the mic's place. */
    public float stripToolPitch(int count, int w) {
        int gaps = Math.max(1, voiceEnabled ? count + 1 : count);
        return (micCenterX(w) - menuCenterX(w)) / gaps;
    }

    /** Middle of tool {@code i} of {@code count}. The tools panel uses it too. */
    public float stripToolCenterX(int i, int count, int w) {
        return menuCenterX(w) + (i + 1) * stripToolPitch(count, w);
    }

    /** Whether the bar shows the mic (off in password fields and when turned off in settings). */
    public boolean isVoiceButtonShown() {
        return voiceEnabled;
    }

    public float getStripIconSizePx() {
        // 24dp at the default bar size, growing with the bar up to 27dp (smaller bars, smaller icons).
        return density * Math.min(27f, 24f * suggestionBarScale / KeyboardPreferences.DEFAULT_SUGGESTION_BAR_SCALE);
    }

    public int getToolbarIconColor() {
        return toolbarIconColor;
    }

    private void drawStripTools(Canvas canvas, float anim) {
        RectF first = suggestionRects[0];
        int n = stripTools.size();
        float slot = stripToolPitch(n, getWidth());
        float iconSize = getStripIconSizePx();
        int color = toolbarIconColor;
        // The tool next to the button goes in first and comes out last.
        float stagger = n > 1 ? 0.4f : 0f;
        for (int i = 0; i < n; i++) {
            RectF r = stripToolRects.get(i);
            float cx = stripToolCenterX(i, n, getWidth());
            r.set(cx - slot / 2f, first.top, cx + slot / 2f, first.bottom);
            if (anim < 1f) {
                float delay = n > 1 ? stagger * (n - 1 - i) / (n - 1) : 0f;
                float q = Math.max(0f, Math.min(1f, (anim - delay) / (1f - stagger)));
                float e = q * q * (3f - 2f * q);
                if (e <= 0f) continue;
                int c = dimmedStripTools.contains(stripTools.get(i)) ? (color & 0x00FFFFFF) | 0x66000000 : color;
                c = (c & 0x00FFFFFF) | (Math.round(Color.alpha(c) * e) << 24);
                // Each tool slides down out of its own place as it fades, and back up into it.
                float y = r.centerY() + (1f - e) * r.height() * 0.5f;
                int save = canvas.save();
                canvas.clipRect(r);
                stripToolIcons.get(i).draw(canvas, r.centerX(), y, iconSize, c, false);
                canvas.restoreToCount(save);
                continue;
            }
            boolean active = activeStripTools.contains(stripTools.get(i));
            if (i == stripToolPressed || active) {
                // A compact pill around the icon, not the whole slot.
                float ph = Math.min(r.height() - 8f * density, 30f * density);
                float pw = Math.min(r.width() - 8f * density, 64f * density);
                drawRectB.set(r.centerX() - pw / 2f, r.centerY() - ph / 2f, r.centerX() + pw / 2f, r.centerY() + ph / 2f);
                Paint pill = sugFlashPaint;
                if (active) {
                    stripToolActivePaint.setColor(getToolActiveColor(sugBarPaint.getColor()));
                    pill = stripToolActivePaint;
                }
                canvas.drawRoundRect(drawRectB, ph / 2f, ph / 2f, pill);
            }
            int c = dimmedStripTools.contains(stripTools.get(i)) ? (color & 0x00FFFFFF) | 0x66000000 : color;
            stripToolIcons.get(i).draw(canvas, r.centerX(), r.centerY(), iconSize, c, false);
        }
    }

    public boolean isToolbarIdleMode() {
        return toolbarIdleMode;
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

    private void launchWordOutsideKeyboard(int slotIndex) {
        if (!prefs.isSwipeUpAnimationEnabled()) return;
        if (slotIndex < 0 || slotIndex >= suggestions.size()) return;
        String word = suggestions.get(slotIndex);
        if (word == null || word.isEmpty()) return;

        disableParentClipping();
        flyingWordText = word;
        flyingWordCenterX = suggestionRects[slotIndex].centerX();
        flyingStartBaselineY = Float.NaN;
        flyingTextSize = sugTextPaint.getTextSize();   // as it shows
        flyingWordPaint.setTextScaleX(barWordScaleX(word, suggestionRects[slotIndex], sugTextPaint));
        flyingStartTime = SystemClock.uptimeMillis();
        animatingSlotIndex = slotIndex;

        showTopOverlay();
        postInvalidateOnAnimation();
    }

    /** A word picked from above a letter flies up from where it is shown, as on the BlackBerry keyboard. */
    private void launchWordFromKey(String word, KeyDef key) {
        if (!prefs.isSwipeUpAnimationEnabled() || word == null || word.isEmpty()) return;
        disableParentClipping();
        flyingWordText = word;
        float[] span = keyWords.labelSpan(key, word, getWidth(), 3f * density);
        flyingWordCenterX = (span[0] + span[1]) / 2f;
        // The word above a letter is centred on the key's top edge: start there.
        flyingTextSize = keyWords.paint.getTextSize();
        flyingWordPaint.setTextSize(flyingTextSize);
        flyingWordPaint.setTextScaleX(1f);
        flyingStartBaselineY = key.rect.top - (flyingWordPaint.ascent() + flyingWordPaint.descent()) / 2f;
        flyingStartTime = SystemClock.uptimeMillis();
        animatingSlotIndex = -1;
        showTopOverlay();
        postInvalidateOnAnimation();
    }

    /** Starts drawing the flying word in the layer above the keys. */
    private void showTopOverlay() {
        if (topOverlayView != null) topOverlayView.postInvalidateOnAnimation();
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
        // Low enough for the top row, narrower with many options (a shorter slide), and never wider
        // than the keyboard (nine options on a small phone).
        float cellH = 40f * density;
        float pad = 3f * density;
        float cellW = Math.min((count > 5 ? 40f : 48f) * density, (getWidth() - 12f * density - pad * 2f) / count);
        float totalW = count * cellW + pad * 2f;
        float totalH = cellH + pad * 2f;

        // The first option sits above the key, the next ones by turns to its right and left (the
        // whole pop-up moves over when one side has no room), as Gboard places them.
        float cx = key.rect.centerX();
        float edge = 6f * density;
        int roomLeft = Math.max(0, (int) ((cx - edge - pad) / cellW - 0.5f));
        int roomRight = Math.max(0, (int) ((getWidth() - edge - pad - cx) / cellW - 0.5f));
        int firstSlot = Math.min((count - 1) / 2, roomLeft);
        firstSlot = Math.max(firstSlot, count - 1 - roomRight);
        float left = cx - pad - (firstSlot + 0.5f) * cellW;
        left = Math.max(edge, Math.min(left, getWidth() - edge - totalW));
        // Moved in from the edge: the first option takes the place that is above the key now.
        firstSlot = Math.max(0, Math.min(count - 1, (int) ((cx - left - pad) / cellW)));

        // Inside the keyboard, so a little closer over the top row, where there is less room.
        float gapDp = !rows.isEmpty() && rows.get(0).contains(key) ? 5f : 5.5f;
        float top = Math.max(1f * density, popupBottom(key, gapDp) - totalH);

        longPressPopupBoxRect.set(left, top, left + totalW, top + totalH);
        for (int i = 0; i < count; i++) {
            int slot = longPressSlot(i, firstSlot, count);
            float cl = left + pad + slot * cellW;
            RectF cellRect = new RectF(cl, top + pad, cl + cellW, top + pad + cellH);
            longPressCellRects.add(cellRect);
        }

        invalidate();
    }

    /** The place, from the left, of option i when the first option is at firstSlot. */
    private static int longPressSlot(int i, int firstSlot, int count) {
        int bothSides = 2 * Math.min(firstSlot, count - 1 - firstSlot);
        if (i <= bothSides) return i % 2 == 1 ? firstSlot + (i + 1) / 2 : firstSlot - i / 2;
        return firstSlot < count - 1 - firstSlot ? i : count - 1 - i;
    }

    /** The option under the finger, or the nearest one when the finger is past either end. */
    private int findLongPressOptionIndexAtX(float x) {
        int nearest = -1;
        for (int i = 0; i < longPressCellRects.size(); i++) {
            if (nearest < 0 || Math.abs(x - longPressCellRects.get(i).centerX())
                    < Math.abs(x - longPressCellRects.get(nearest).centerX())) nearest = i;
        }
        return nearest;
    }

    private int lastRowCount = 0;
    private boolean passwordFieldMode = false;

    public void setPasswordFieldMode(boolean enabled) {
        if (this.passwordFieldMode == enabled) return;
        this.passwordFieldMode = enabled;
        // The number row for passwords is a row of keys of its own: build the keys again (which
        // also measures the keyboard again when the row comes or goes).
        rebuildKeys();
    }

    /** Password fields and number pads: the mic and the emoji key stay in place, greyed out. */
    private boolean voiceEmojiDisabled = false;

    public void setVoiceAndEmojiDisabled(boolean disabled) {
        if (this.voiceEmojiDisabled == disabled) return;
        this.voiceEmojiDisabled = disabled;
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

    /** Where the finger landed for the key being typed now (null otherwise). */
    private float[] tapPoint;
    /** The letter keys' places, for corrections; made again when the keys change. */
    private TapProximity.Keys keyGeometry;

    /** The touch point of the letter being typed right now, or null when it was not a tap. */
    public float[] tapPoint() {
        return tapPoint;
    }

    /** Where the letter keys are (LatinIME's ProximityInfo), for corrections. */
    public TapProximity.Keys keyGeometry() {
        if (keyGeometry == null) keyGeometry = TapProximity.Keys.of(rows);
        return keyGeometry;
    }

    private void rebuildKeys() {
        boolean numberRowAdded = false;
        keyGeometry = null;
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
            } else if (isGreek) {
                rows.addAll(buildGreekRows());
            } else if (isGerman) {
                rows.addAll(withLetterSymbols(buildGermanRows()));
            } else if (KeyboardPreferences.LANG_SV.equals(currentLangCode)) {
                rows.addAll(withLetterSymbols(buildSwedishRows()));
            } else if (isTurkish) {
                rows.addAll(withLetterSymbols(prefs.getTurkishLayout() == 1 ? buildTurkishQRows() : buildTurkishQwertyRows()));
            } else if (KeyboardPreferences.LANG_FR.equals(currentLangCode) && prefs.isFrenchAzerty()) {
                rows.addAll(withLetterSymbols(buildFrenchAzertyRows()));
            } else if (KeyboardPreferences.LANG_NL.equals(currentLangCode) && prefs.isDutchAzerty()) {
                // Dutch AZERTY (Belgium): the same keys as the French AZERTY, with Dutch accents.
                rows.addAll(withLetterSymbols(buildFrenchAzertyRows()));
            } else {
                // English, Spanish, Bangla and Hindi share the plain Latin QWERTY -- Bangla and
                // Hindi ("abc → हिन्दी") are typed in Latin and the service turns them into their script.
                rows.addAll(withLetterSymbols(buildEnglishQwertyRows()));
            }
            numberRowAdded = isNumberRowActive() && !isSymbols;
            if (numberRowAdded) {
                rows.add(0, buildNumberRow());
            }
            rows.add(buildBottomRow());
            // The listening screen keeps every row's room, so the keyboard's height stays the same.
            if (listenScreen) {
                for (int i = 0; i < rows.size() - 1; i++) rows.set(i, Collections.<KeyDef>emptyList());
                rows.set(rows.size() - 1, listenBottomRow(rows.get(rows.size() - 1)));
            }
        }
        if (rows.size() != lastRowCount || numberRowAdded != numberRowShown) {
            lastRowCount = rows.size();
            numberRowShown = numberRowAdded;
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
            new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1f)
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
    /** English, with "Symbols on long-press" on: the common accents, four a letter at most, so the
     *  options stay in one row. */
    private static final Map<String, String> ENGLISH_ALTS = new HashMap<>();
    static {
        ENGLISH_ALTS.put("a", "á,à,â,ä");
        ENGLISH_ALTS.put("e", "é,è,ê,ë");
        ENGLISH_ALTS.put("i", "í,ì,î,ï");
        ENGLISH_ALTS.put("o", "ó,ò,ô,ö");
        ENGLISH_ALTS.put("u", "ú,ù,û,ü");
        ENGLISH_ALTS.put("n", "ñ");
        ENGLISH_ALTS.put("c", "ç");
        ENGLISH_ALTS.put("s", "ß");
    }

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

    // Catalan: grave before acute on e and o (the more used first), and l·l on L; ç has its own key.
    private static final Map<String, String> CATALAN_ALTS = new HashMap<>();
    static {
        CATALAN_ALTS.put("a", "à");
        CATALAN_ALTS.put("e", "è,é");
        CATALAN_ALTS.put("i", "í,ï");
        CATALAN_ALTS.put("o", "ò,ó");
        CATALAN_ALTS.put("u", "ú,ü");
        CATALAN_ALTS.put("l", "l·l");
    }

    // Vietnamese: the marked letters, then the tones. With Telex both can also be typed.
    private static final Map<String, String> VIETNAMESE_ALTS = new HashMap<>();
    static {
        VIETNAMESE_ALTS.put("a", "ă,â,á,à,ả,ã,ạ");
        VIETNAMESE_ALTS.put("d", "đ");
        VIETNAMESE_ALTS.put("e", "ê,é,è,ẻ,ẽ,ẹ");
        VIETNAMESE_ALTS.put("i", "í,ì,ỉ,ĩ,ị");
        VIETNAMESE_ALTS.put("o", "ô,ơ,ó,ò,ỏ,õ,ọ");
        VIETNAMESE_ALTS.put("u", "ư,ú,ù,ủ,ũ,ụ");
        VIETNAMESE_ALTS.put("y", "ý,ỳ,ỷ,ỹ,ỵ");
    }

    // Hungarian: a long-press gives its own letters, the usual way on a phone.
    private static final Map<String, String> HUNGARIAN_ALTS = new HashMap<>();
    static {
        HUNGARIAN_ALTS.put("a", "á");
        HUNGARIAN_ALTS.put("e", "é");
        HUNGARIAN_ALTS.put("i", "í");
        HUNGARIAN_ALTS.put("o", "ó,ö,ő");
        HUNGARIAN_ALTS.put("u", "ú,ü,ű");
    }

    private List<String> latinAlts(String letter, List<String> raw) {
        boolean french = KeyboardPreferences.LANG_FR.equals(currentLangCode);
        boolean italian = KeyboardPreferences.LANG_IT.equals(currentLangCode);
        boolean polish = KeyboardPreferences.LANG_PL.equals(currentLangCode);
        boolean dutch = KeyboardPreferences.LANG_NL.equals(currentLangCode);
        boolean romanian = KeyboardPreferences.LANG_RO.equals(currentLangCode);
        boolean czech = KeyboardPreferences.LANG_CS.equals(currentLangCode);
        boolean catalan = KeyboardPreferences.LANG_CA.equals(currentLangCode);
        boolean vietnamese = KeyboardPreferences.LANG_VI.equals(currentLangCode);
        boolean hungarian = KeyboardPreferences.LANG_HU.equals(currentLangCode);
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
        if (italian || polish || dutch || romanian || czech || catalan || vietnamese || hungarian) {
            // Italian / Polish / Dutch / Romanian / Czech / Catalan / Vietnamese / Hungarian: its own letters, then the capital. Digits stay on the numbers/symbols page.
            List<String> it = new ArrayList<>();
            String acc = (polish ? POLISH_ALTS : dutch ? DUTCH_ALTS : romanian ? ROMANIAN_ALTS : czech ? CZECH_ALTS : catalan ? CATALAN_ALTS : vietnamese ? VIETNAMESE_ALTS : hungarian ? HUNGARIAN_ALTS : ITALIAN_ALTS).get(letter.toLowerCase(Locale.ROOT));
            if (acc != null) for (String a : acc.split(",")) it.add(shifted ? a.toUpperCase(Locale.ROOT) : a);
            if (!shifted) it.add(letter.toUpperCase(Locale.ROOT));
            return it;
        }
        if (KeyboardPreferences.LANG_EN.equals(currentLangCode) && prefs.isLetterSymbolsEnabled()) {
            // Its symbol goes first (withLetterSymbols), then these, then the capital.
            List<String> en = new ArrayList<>();
            String acc = ENGLISH_ALTS.get(letter.toLowerCase(Locale.ROOT));
            // ß has no one-letter capital in everyday use, so it stays ß with Shift on.
            if (acc != null) for (String a : acc.split(",")) en.add(shifted && !"ß".equals(a) ? a.toUpperCase(Locale.ROOT) : a);
            if (!shifted) en.add(letter.toUpperCase(Locale.ROOT));
            return en;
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
        // French é is typed far more often than 3: it comes first, the digit next to it.
        if (french && "E".equalsIgnoreCase(letter) && out.size() > 1) Collections.swap(out, 0, 1);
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
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.5f));
        for (String k : r3) {
            List<String> more = extra.get(k);
            row3.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.5f));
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
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1f));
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
                row.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1f));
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
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.5f));
        for (String k : r3) {
            List<String> more = extra.get(k);
            row3.add(new KeyDef(k, "", more != null ? more : Collections.<String>emptyList()));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.5f));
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
        } else if (KeyboardPreferences.LANG_CA.equals(currentLangCode)) {
            // Catalan keyboards give ç its own key at the end of the middle row.
            row2 = new ArrayList<>(row2);
            row2.add(new KeyDef(getTypedEnglishChar("Ç"), "", latinAlts("Ç", Collections.<String>emptyList())));
        }
        List<KeyDef> row3 = Arrays.asList(
            new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.5f),
            new KeyDef(getTypedEnglishChar("Z"), "", latinAlts("Z", Collections.singletonList("*"))),
            new KeyDef(getTypedEnglishChar("X"), "", latinAlts("X", Collections.singletonList("\""))),
            new KeyDef(getTypedEnglishChar("C"), "", latinAlts("C", Arrays.asList("'", "ç"))),
            new KeyDef(getTypedEnglishChar("V"), "", latinAlts("V", Collections.singletonList(":"))),
            new KeyDef(getTypedEnglishChar("B"), "", latinAlts("B", Collections.singletonList(";"))),
            new KeyDef(getTypedEnglishChar("N"), "", latinAlts("N", Arrays.asList("!", "ñ"))),
            new KeyDef(getTypedEnglishChar("M"), "", latinAlts("M", Collections.singletonList("?"))),
            new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.5f)
        );
        if ((KeyboardPreferences.LANG_CS.equals(currentLangCode) && prefs.getCzechLayout() == 0)
                || (KeyboardPreferences.LANG_HU.equals(currentLangCode) && prefs.getHungarianLayout() == 0)) {
            // Czech and Hungarian QWERTZ (their default): Z on the top row, Y on the bottom row.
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
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.5f));
        for (char c : "zxcvbnm".toCharArray()) row3.add(turkishKey(String.valueOf(c), TURKISH_QWERTY_ALTS));
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.5f));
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
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.3f));
        for (char c : "zxcvbnmöç".toCharArray()) row3.add(turkishKey(String.valueOf(c), TURKISH_Q_ALTS));
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.3f));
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
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.3f));
        for (char c : "ячсмитьбюґ".toCharArray()) {
            String l = String.valueOf(c);
            row3.add(new KeyDef(getTypedEnglishChar(l), "", Collections.<String>emptyList()));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.3f));
        return Arrays.asList(row1, row2, row3);
    }

    // Greek long-press letters as on Gboard: the tonos (and the dialytika on ι and υ).
    private static final Map<String, String> GREEK_ALTS = new HashMap<>();
    static {
        GREEK_ALTS.put("ε", "έ");
        GREEK_ALTS.put("υ", "ύ,ϋ,ΰ");
        GREEK_ALTS.put("ι", "ί,ϊ,ΐ");
        GREEK_ALTS.put("ο", "ό");
        GREEK_ALTS.put("α", "ά");
        GREEK_ALTS.put("η", "ή");
        GREEK_ALTS.put("ω", "ώ");
    }

    /** Greek as on Gboard: ; ς and 8 letters on top (digits on their long-press), 9 in the middle,
     *  then Shift, 7 letters and Backspace. Accented vowels are on the long-press. */
    private List<List<KeyDef>> buildGreekRows() {
        boolean up = isShift || isCapsLock;
        String[] letters = {";ςερτυθιοπ", "ασδφγηξκλ", "ζχψωβνμ"};
        String digits = "1234567890";
        List<List<KeyDef>> out = new ArrayList<>();
        for (int r = 0; r < letters.length; r++) {
            List<KeyDef> row = new ArrayList<>();
            if (r == 2) row.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.5f));
            for (int i = 0; i < letters[r].length(); i++) {
                String l = String.valueOf(letters[r].charAt(i));
                List<String> alts = new ArrayList<>();
                String list = GREEK_ALTS.get(l);
                if (list != null) for (String a : list.split(",")) alts.add(up ? a.toUpperCase(Locale.ROOT) : a);
                if (r == 0) alts.add(String.valueOf(digits.charAt(i)));
                // ; and ς keep their case: ς has no capital of its own (Σ is on the σ key), as on AOSP.
                row.add(new KeyDef(";".equals(l) || "ς".equals(l) ? l : getTypedEnglishChar(l), "", alts));
            }
            if (r == 2) row.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.5f));
            out.add(row);
        }
        return out;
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
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.3f));
        for (char c : "ячсмитьбю".toCharArray()) {
            String l = String.valueOf(c);
            List<String> alts = "ь".equals(l)
                    ? Collections.singletonList(up ? "Ъ" : "ъ") : Collections.<String>emptyList();
            row3.add(new KeyDef(getTypedEnglishChar(l), "", alts));
        }
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.3f));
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

    // Swedish long-press letters: é (idé, kafé) and the Nordic forms of ä and ö. Digits stay on the
    // numbers/symbols page.
    private static final Map<String, String> SWEDISH_ALTS = new HashMap<>();
    static {
        SWEDISH_ALTS.put("e", "é,è");
        SWEDISH_ALTS.put("a", "à");
        SWEDISH_ALTS.put("u", "ü");
        SWEDISH_ALTS.put("ä", "æ");
        SWEDISH_ALTS.put("ö", "ø");
    }

    /** Swedish QWERTY as on Gboard: q w e r t y u i o p å / a s d f g h j k l ö ä / Shift, z x c v
     *  b n m, Backspace. The same shape as the German keys, so Shift and Backspace are as wide. */
    private List<List<KeyDef>> buildSwedishRows() {
        boolean up = isShift || isCapsLock;
        String[] letters = {"qwertyuiopå", "asdfghjklöä", "zxcvbnm"};
        List<List<KeyDef>> out = new ArrayList<>();
        for (int r = 0; r < letters.length; r++) {
            List<KeyDef> row = new ArrayList<>();
            if (r == 2) row.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 2f));
            for (char c : letters[r].toCharArray()) {
                String l = String.valueOf(c);
                List<String> alts = new ArrayList<>();
                String list = SWEDISH_ALTS.get(l);
                if (list != null) for (String a : list.split(",")) alts.add(up ? a.toUpperCase(Locale.ROOT) : a);
                if (!up) alts.add(l.toUpperCase(Locale.ROOT));
                row.add(new KeyDef(getTypedEnglishChar(l), "", alts));
            }
            if (r == 2) row.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 2f));
            out.add(row);
        }
        return out;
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
        row3.add(new KeyDef("⬆", "", Collections.<String>emptyList(), KeyType.SHIFT, 1.5f));
        for (char c : "WXCVBN".toCharArray()) {
            String l = String.valueOf(c);
            row3.add(new KeyDef(getTypedEnglishChar(l), "", latinAlts(l, Collections.<String>emptyList())));
        }
        row3.add(new KeyDef("'", "", Arrays.asList("’", "\"")));
        row3.add(new KeyDef("⌫", "", Collections.<String>emptyList(), KeyType.BACKSPACE, 1.5f));
        return Arrays.asList(row1, row2, row3);
    }

    /** The symbols of the three letter rows, by the key's place in its row. */
    private static final String[] LETTER_SYMBOLS = {"1234567890", "@#$%&-+()", "*\"':;!?"};

    /**
     * With "Symbols on long-press" on, a Latin letter's long-press starts with its symbol, before
     * the language's own letters and the capital. The digits are left out while the number row is
     * shown.
     */
    private List<List<KeyDef>> withLetterSymbols(List<List<KeyDef>> rows) {
        if (!prefs.isLetterSymbolsEnabled()) return rows;
        List<List<KeyDef>> out = new ArrayList<>(rows.size());
        for (int r = 0; r < rows.size(); r++) {
            String symbols = r == 0 && isNumberRowActive() ? "" : LETTER_SYMBOLS[r];
            List<KeyDef> row = new ArrayList<>(rows.get(r).size());
            int i = 0;
            for (KeyDef k : rows.get(r)) {
                boolean letter = k.type == KeyType.CHAR && Character.isLetter(k.main.charAt(0));
                if (letter && i < symbols.length()) {
                    String symbol = String.valueOf(symbols.charAt(i++));
                    List<String> alts = new ArrayList<>(k.alts);
                    alts.remove(symbol);
                    alts.add(0, symbol);
                    k = new KeyDef(k.main, k.sub, alts, k.type, k.weight);
                }
                row.add(k);
            }
            out.add(row);
        }
        return out;
    }

    private List<List<KeyDef>> buildSymbolsRows() {
        List<List<KeyDef>> rows = buildSymbolsRowsPlain();
        return prefs.isSymbolHintsEnabled() ? withLongPressHints(rows) : rows;
    }

    /**
     * Each symbol key with long-press symbols and no hint of its own shows the first of them
     * small in its corner, as a reminder of what a long-press gives ("-" shows "—").
     */
    private static List<List<KeyDef>> withLongPressHints(List<List<KeyDef>> rows) {
        List<List<KeyDef>> out = new ArrayList<>(rows.size());
        for (List<KeyDef> row : rows) {
            List<KeyDef> r = new ArrayList<>(row.size());
            for (KeyDef k : row) {
                boolean hint = k.type == KeyType.CHAR && k.sub.isEmpty() && !k.alts.isEmpty()
                        && !k.alts.get(0).equals(k.main);
                r.add(hint ? new KeyDef(k.main, k.alts.get(0), k.alts, k.type, k.weight) : k);
            }
            out.add(r);
        }
        return out;
    }

    private List<List<KeyDef>> buildSymbolsRowsPlain() {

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
     * zł Kč kr Ft, € for German, Italian, Dutch and Catalan), otherwise $. The other signs are on its long-press,
     * with those of the other languages turned on.
     */
    private KeyDef currencyKey(boolean arabicEnabled, boolean hindiOn, boolean urduOn) {
        String own = null;
        if (isHindi || KeyboardPreferences.LANG_HI_LATN.equals(currentLangCode)) own = "₹";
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
        else if (KeyboardPreferences.LANG_SV.equals(currentLangCode)) own = "kr";
        else if (KeyboardPreferences.LANG_HU.equals(currentLangCode)) own = "Ft";
        else if (KeyboardPreferences.LANG_VI.equals(currentLangCode)) own = "₫";
        else if (isGerman || KeyboardPreferences.LANG_IT.equals(currentLangCode)
                || KeyboardPreferences.LANG_NL.equals(currentLangCode)
                || KeyboardPreferences.LANG_CA.equals(currentLangCode)
                || isGreek) own = "€";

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
                : (isBangla && prefs.getBanglaLayout() >= 1 ? "অআই" : (isRussian || isUkrainian) ? "АБВ" : isGreek ? "ΑΒΓ" : "ABC"))))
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
        // Extra keys beside the space bar (Persian's half-space) are as wide as the emoji and
        // period keys, and the space bar gives up exactly that width.
        int extraKeys = isFarsi ? 1 : 0;
        float extraW = emojiW;
        // The period key is a letter wide too, like the emoji key; the space bar takes the rest.
        float periodW = emojiW;
        float spaceW = 4.7f + (1.0f - periodW) - extraKeys * extraW;
        // ?123 and Enter are one width, as on other keyboards: they share what is left
        // after the emoji, space and period keys, so the space bar keeps its width.
        float sideW = (1.25f + (1.0f - emojiW) + 1.35f) / 2f;
        float symW = sideW;
        List<KeyDef> bottom = new ArrayList<>(Arrays.asList(
            new KeyDef(symLabel, "", Collections.<String>emptyList(), KeyType.SYMBOLS, symW),

            languageKeyShown()
                ? new KeyDef("🌐", "", Collections.singletonList("😀"), KeyType.LANGUAGE, emojiW)
                : (emojiKeyHidden()
                    ? makeEmojiHostKey(emojiW)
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
            new KeyDef("↵", "", Collections.<String>emptyList(), KeyType.ENTER, sideW)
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
        if (isFarsi) {
            KeyDef halfSpace = new KeyDef(ZWNJ, "", Collections.<String>emptyList(), KeyType.CHAR, extraW);
            halfSpace.bottomRow = true;
            bottom.add(3, halfSpace);
        }
        return bottom;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        // A little free space under the bottom row, so its lower edge stays clear of the
        // system's navigation-gesture zone (touches inside it never reach the keys).
        // Plus 1.3dp, so the keys sit a touch higher above the bottom of the screen, and the
        // empty space picked in settings.
        int totalHeight = (int) contentHeightForScale(fittedScale()) + belowKeysPx();
        setMeasuredDimension(w, totalHeight);
    }

    private static final float KEYS_LIFT_DP = 1.3f;
    /** The empty space under the keys picked in settings, 0 unless set. */
    private int bottomSpaceDp = 0;

    /** The room under the keys. A phone held sideways has none to spare for the picked space. */
    private int belowKeysPx() {
        return Math.round(bottomSafeDp * density) + Math.round(KEYS_LIFT_DP * density)
                + (shortScreenSideways() ? 0 : Math.round(bottomSpaceDp * density));
    }

    /** A keyboard built to replace one on screen keeps its gap over the gesture zone until
     *  the window's insets reach it. */
    public void takeBottomGapFrom(BlackBerryKeyboardView old) {
        if (old == null) return;
        bottomSafeDp = old.bottomSafeDp;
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
        if (insideDp <= 0f) return 0f; // no gesture zone reaching the keyboard: no extra space
        return Math.max(BOTTOM_SAFE_MIN_DP, Math.min(BOTTOM_SAFE_MAX_DP, insideDp * 0.35f));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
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
        keyGeometry = null;
        if (w <= 0) return;
        // Content is always anchored flush at the top of the view, whose height follows the
        // keyboard's size (see onMeasure()).
        float contentTopOffset = 0f;
        float sugH = getSuggestionBarHeight();
        float keyH = getKeyRowHeight();
        float botH = getBottomRowHeight();

        float sugEdge = getBottomRowEdgeInsetPx(w);
        float menuW = 42f * density;
        menuButtonRect.set(sugEdge, contentTopOffset, sugEdge + menuW, contentTopOffset + sugH);
        // The mic stays in password fields, greyed out and not tappable: what is said would go
        // to the speech service.
        voiceEnabled = prefs.isVoiceButtonEnabled();
        if (voiceEnabled) {
            micButtonRect.set(w - sugEdge - menuW, contentTopOffset, w - sugEdge, contentTopOffset + sugH);
        } else {
            micButtonRect.setEmpty();
        }

        float remW = w - sugEdge * 2f - menuW - (voiceEnabled ? menuW : 0f);
        float thirdW = remW / 3f;
        for (int i = 0; i < 3; i++) {
            suggestionRects[i].set(sugEdge + menuW + i * thirdW, contentTopOffset, sugEdge + menuW + (i + 1) * thirdW, contentTopOffset + sugH);
        }

        boolean splitActive = isSplitKeyboardActive(w);
        tabletKeyGapX = splitActive ? 2.2f * density : 0f;
        // Half of the landscape cut comes off the space above each key, half off the space below.
        tabletKeyGapY = (splitActive ? 0.8f * density : 0f) - landscapeGapCutPx() / 2f;
        // With the number row the gaps between rows get smaller (10dp to 7dp by default), the same
        // between every row, so the keys keep nearly their size and the rows' shared room comes
        // mostly from the gaps.
        if (numberRowShown && keyboardStyle != KeyboardPreferences.STYLE_BLACKBERRY_FRETS
                && keyboardStyle != KeyboardPreferences.STYLE_CIRCLES) {
            float shrink = keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL
                    ? (wideRowGapInsetDp() > 0f ? WIDE_PHONE_NUMBER_ROW_GAP_SHRINK : MATERIAL_NUMBER_ROW_GAP_SHRINK)
                    : NUMBER_ROW_GAP_SHRINK;
            tabletKeyGapY -= shrink * (styleRowGapPx() - landscapeGapCutPx()) / 2f;
        }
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
        // The asdf row: second letter row, one further down when the number row is on top. As on
        // Gboard, it sits half a key in from each side when it has one key fewer than the row above.
        final int asdfRow = numberRowShown ? 2 : 1;
        // Rows taller than usual (the symbols pages filling the number row's room): as on Gboard,
        // the keys take only part of the extra height and the rest goes to the gaps between rows,
        // so the keys don't turn huge. The bkey style has no gaps: its keys fill their rows.
        final float usualRowH = keyRowHeightForScale(fittedScale());
        final boolean stretchToGaps = keyboardStyle != KeyboardPreferences.STYLE_BLACKBERRY_FRETS;
        for (int rIdx = 0; rIdx < rows.size(); rIdx++) {
            List<KeyDef> row = rows.get(rIdx);
            float slotH = (rIdx == rows.size() - 1) ? botH
                    : (rIdx == 0 && numberRowShown) ? keyH * NUMBER_ROW_HEIGHT : keyH;
            if (rIdx == rows.size() - 1) topY += extraBottomRowGapPx();
            float rowH = slotH;
            float slotPad = 0f;
            if (stretchToGaps && rIdx != rows.size() - 1 && slotH > usualRowH + 0.5f) {
                rowH = usualRowH + (slotH - usualRowH) * STRETCH_KEY_SHARE;
                slotPad = (slotH - rowH) / 2f;
            }
            topY += slotPad;

            // The number pad is never cut in two: its four columns stay whole, the bottom row's too.
            if (splitActive && !isNumericFieldMode && rIdx != rows.size() - 1) {

                float indent = (rIdx == asdfRow && !isArabic && !isSymbols && row.size() == rows.get(rIdx - 1).size() - 1)
                        ? ENGLISH_ROW2_INDENT_KEYS * halfW / 5.5f : 0f;
                layoutSplitRow(row, topY, rowH, leftStartX + indent, halfW - indent, rightStartX, halfW - indent);
            } else {

                float rowEdge;
                if (splitActive) {
                    rowEdge = edgeW;
                } else if (isNumericFieldMode) {
                    rowEdge = 5f * density;
                } else {
                    rowEdge = sideMarginDp() * density;
                    // A letter row with a smaller gap still starts where the bottom row does.
                    if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL && rIdx != rows.size() - 1) {
                        rowEdge += (materialKeyInsetXDp() - materialKeyInsetXDp(KeyType.CHAR)) * density;
                    }
                }
                float availRowW = w - rowEdge * 2f;
                boolean bottomRowTablet = splitActive && !isNumericFieldMode && rIdx == rows.size() - 1;
                float totalWeight = 0f;
                for (KeyDef k : row) totalWeight += bottomRowWeight(k, bottomRowTablet);
                float leftX = rowEdge;
                // The bkey style fills this row to both edges, as the classic keyboard does.
                if (!splitActive && rIdx == asdfRow && !isArabic && !isSymbols && row.size() == rows.get(rIdx - 1).size() - 1
                        && keyboardStyle != KeyboardPreferences.STYLE_BLACKBERRY_FRETS) {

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
            topY += rowH + slotPad;
        }
    }

    /** How much of a stretched row's extra height its keys take; the gaps get the rest (Gboard: ~40%). */
    private static final float STRETCH_KEY_SHARE = 0.4f;

    private static float bottomRowWeight(KeyDef k, boolean tablet) {
        if (!tablet) return k.weight;
        // The comma key in the emoji key's place is as wide as the emoji key.
        if (k.emojiHost || k.bottomRow) return 0.80f;
        // if/else rather than a switch on the enum: javac 17 and 21 compile an enum switch
        // differently, which would stop F-Droid's build matching ours byte for byte.
        KeyType t = k.type;
        if (t == KeyType.SYMBOLS || t == KeyType.KEYBOARD) return 1.05f;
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

    /**
     * A tablet or an unfolded foldable held sideways: the keyboard is wider than the screen's
     * short side. Upright, the keyboard is only as wide as that side, so it doesn't count.
     */
    public boolean isLargeScreenLandscape(int widthPx) {
        int sw = getResources().getConfiguration().smallestScreenWidthDp;
        return sw >= 600 && widthPx > sw * density * 1.1f;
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
        drawShellBackground(canvas);

        float baseLetterSp = isHindi && !isSymbols ? 21.0f : ((!isRtlScript() && !isSymbols) ? 23.0f : 22.5f);
        // As LatinIME sizes labels from the key's height: where the keys are short (the number
        // row on a phone held sideways) the letters shrink with them instead of overflowing.
        mainTextPaint.setTextSize(Math.min(baseLetterSp * scaledDensity * keyFontScale,
                letterKeyVisibleHeight() * MAX_LABEL_TO_KEY_HEIGHT));
        subTextPaint.setTextSize(10.5f * scaledDensity * Math.min(1.25f, keyFontScale));
        sugTextPaint.setTextSize(14.5f * scaledDensity * sugTextScale);
        // The middle word's size: a word picked from it flies up at the size it shows in the bar.
        sugPrimaryTextPaint.setTextSize(14.5f * scaledDensity * sugTextScale);

        if (listenScreen) {
            drawListenScreen(canvas);
            return;
        }

        float sugTop = 0f;
        float sugBottom = sugTop + getSuggestionBarHeight();
        // The strip sits on the keyboard's own background (drawn above), as on Gboard.

        if (menuButtonPressed) {
            canvas.drawRect(menuButtonRect, sugFlashPaint);
        }

        drawToolbarIcon(canvas, menuButtonRect);
        // Like Gboard, no line beside the tools button (or the mic); lines only separate the suggestions.
        if (voiceEnabled) {
            long vNow = SystemClock.uptimeMillis();
            boolean voiceFading = !voiceListening && vNow - voiceStopTime < VOICE_FADE_MS;
            // The mic sits in a key-colored square with the search fields' 12dp corners.
            float micR = Math.min(16.5f * density, micButtonRect.height() / 2f - 2f * density);
            float micCorner = Math.min(12f * density, micR);
            canvas.drawRoundRect(micButtonRect.centerX() - micR, micButtonRect.centerY() - micR,
                    micButtonRect.centerX() + micR, micButtonRect.centerY() + micR, micCorner, micCorner,
                    micButtonPressed && !voiceListening && !voiceFading ? keyPressedPaint : keyBgPaint);
            if (voiceListening || voiceFading) {
                drawVoiceBars(canvas, micButtonRect, vNow);
                postInvalidateOnAnimation();
            }
            drawMicIcon(canvas, micButtonRect);
        }

        long now = SystemClock.uptimeMillis();
        boolean isFlyingActive = (flyingWordText != null && (now - flyingStartTime) < FLY_OUTSIDE_DURATION_MS);

        float stripAnim = stripToolsAnim(now);
        // While the tools gather into the button, the words fade in once most of them are in.
        int wordsSave = -1;
        if (!toolbarIdleMode && stripAnim > 0f) {
            float wordsAlpha = Math.max(0f, 1f - stripAnim * 1.5f);
            wordsSave = canvas.saveLayerAlpha(0f, sugTop, getWidth(), sugBottom, Math.round(255f * wordsAlpha));
        }
        for (int i = 0; i < 3; i++) {
            RectF r = suggestionRects[i];
            if (i < 2 && !toolbarLook()) {
                canvas.drawLine(r.right, sugTop + 5f * density, r.right, sugBottom - 5f * density, keyDividerPaint);
            }

            List<String> words = heldWords != null ? heldWords : suggestions;
            String word = (!toolbarIdleMode || heldWords != null) && i < words.size() ? words.get(i) : "";
            Paint paint = sugTextPaint;
            float textY = r.centerY() - (paint.descent() + paint.ascent()) / 2f;

            if (isFlyingActive && i == animatingSlotIndex) {
                float prog = (float) (now - flyingStartTime) / (float) FLY_OUTSIDE_DURATION_MS;
                int prevAlpha = paint.getAlpha();
                paint.setAlpha((int) (Math.min(1f, 0.35f + prog * 2.2f) * 255f));
                drawBarWord(canvas, word, r, textY, paint);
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
                drawBarWord(canvas, word, r, textY, paint);
            }

        }

        if (wordsSave >= 0) canvas.restoreToCount(wordsSave);
        if (!stripTools.isEmpty() && (stripToolsShowing() || stripAnim > 0f)) {
            drawStripTools(canvas, stripAnim);
        }
        if (stripAnimStart >= 0) postInvalidateOnAnimation();

        drawBarLine(canvas, sugBottom);

        drawKeyRows(canvas, now);
        if (bounceKey != null && now - bounceStartTime < KEY_BOUNCE_MS) {
            postInvalidateOnAnimation();
        } else {
            bounceKey = null;
        }

        cornerHint = "";   // the doubled keys of a split keyboard carry no hint
        for (KeyDef dup : splitDuplicateKeys) {
            Paint dupBg = looksPressed(dup) ? keyPressedPaint : keyBgPaint;
            drawStyledKeyCell(canvas, dup, dupBg);
            if (isNeoTheme()) drawNeoKeyRim(canvas, dup, dupBg == keyPressedPaint);
            float prevSize = mainTextPaint.getTextSize();
            String displayLabel = hindiDisplay(dup.main);
            if (!isArabic && !isHindi && !isUrdu && !isFarsi && !isBangla && !isRussian && !isUkrainian && !isGreek && !isSymbols && prefs.isAlwaysShowUppercaseKeycapsEn()) {
                displayLabel = dup.main.toUpperCase(isTurkish ? TURKISH : Locale.ROOT);
            }
            float textY = dup.rect.centerY() - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f + 1.5f * density;
            if (dup.type == KeyType.CHAR) textY = fitLabelInKey(dup, displayLabel, textY);
            canvas.drawText(displayLabel, dup.rect.centerX(), textY, mainTextPaint);
            mainTextPaint.setTextSize(prevSize);
            mainTextPaint.setTextScaleX(1f);
        }

        if (isLongPressPopupVisible && !longPressOptions.isEmpty()) {
            fadeKeyboard(canvas);
            drawLongPressPopupMenu(canvas);
        }

        drawDeleteTagAnimation(canvas, now);

        if (isFlyingActive && !flyingLayerShown()) {
            float progress = (float) (now - flyingStartTime) / (float) FLY_OUTSIDE_DURATION_MS;
            float startYCanvas = Float.isNaN(flyingStartBaselineY) ? sugTop + getSuggestionBarHeight() * 0.62f : flyingStartBaselineY;
            drawGhostFlyingWord(canvas, flyingWordText, flyingWordCenterX, startYCanvas, progress);
            postInvalidateOnAnimation();
        } else if (!isFlyingActive && flyingWordText != null) {
            flyingWordText = null;
            animatingSlotIndex = -1;
        }

        // The resize-drag preview (scrim/boundary/Reset/handle/Done) is no longer drawn
        // here at all -- it is drawn by the separate ResizePreviewOverlayView riding in
        // its own popup window above this one, so this view's own onDraw has nothing
        // left to do for resize-drag mode.
    }

    /** A faint hairline under the strip, much softer than the theme's line color, drawn 0.5dp up
     *  into the strip (only the line moves; the strip and the keys keep their places). */
    private void drawBarLine(Canvas canvas, float sugBottom) {
        int fretAlpha = fretLinePaint.getAlpha();
        float fretWidth = fretLinePaint.getStrokeWidth();
        fretLinePaint.setAlpha(Math.round(fretAlpha * 0.25f));
        fretLinePaint.setStrokeWidth(1.2f * density);
        float lineY = sugBottom - 0.5f * density;
        canvas.drawLine(0f, lineY, getWidth(), lineY, fretLinePaint);
        fretLinePaint.setAlpha(fretAlpha);
        fretLinePaint.setStrokeWidth(fretWidth);
    }

    // ---- The listening screen (voice typing) -------------------------------------------------
    // A big mic in the letters' place: a tap pauses or goes on. The bottom row keeps what is needed
    // while speaking: back to the keys, a question mark, space, Backspace and Enter.

    private boolean listenScreen;
    private String listenOnText = "", listenPausedText = "";
    private boolean listenMicPressed;
    private final Paint listenTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint listenFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Opens the listening screen, with the line under the mic while it listens and while it is paused. */
    public void openListenScreen(String onText, String pausedText) {
        listenOnText = onText;
        listenPausedText = pausedText;
        if (listenScreen) return;
        listenScreen = true;
        isSymbols = false;
        listenMicPressed = false;
        cancelPress();
        rebuildKeys();
    }

    public void closeListenScreen() {
        if (!listenScreen) return;
        listenScreen = false;
        cancelPress();
        rebuildKeys();
    }

    public boolean isListenScreenOpen() {
        return listenScreen;
    }

    private void cancelPress() {
        handler.removeCallbacks(longPressRunnable);
        handler.removeCallbacks(repeatBackspaceRunnable);
        handler.removeCallbacks(suggestionLongPressRunnable);
        handler.removeCallbacks(spaceCursorHoldRunnable);
        handler.removeCallbacks(spacePickerRunnable);
        isLongPressPopupVisible = false;
        longPressAwaitingTap = false;
        touchDownKey = null;
        visualPressedKey = null;
        backspaceHeld = false;
        showPreview(null);
    }

    /** The bottom row of the listening screen, its keys as wide as the ones they stand for. */
    private List<KeyDef> listenBottomRow(List<KeyDef> usual) {
        List<String> none = Collections.emptyList();
        float total = 0f, small = 0.8f;
        for (KeyDef k : usual) {
            total += k.weight;
            if (k.type == KeyType.PERIOD) small = k.weight;
        }
        float back = usual.get(0).weight, enter = usual.get(usual.size() - 1).weight;
        KeyDef delete = new KeyDef("⌫", "", none, KeyType.BACKSPACE, small);
        delete.bottomRow = true;
        return new ArrayList<>(Arrays.asList(
                new KeyDef("", "", none, KeyType.KEYBOARD, back),
                new KeyDef(isRtlScript() ? "؟" : "?", "", none, KeyType.PERIOD, small),
                new KeyDef("", "", none, KeyType.SPACE, total - back - enter - 2f * small),
                delete,
                new KeyDef("↵", "", none, KeyType.ENTER, enter)));
    }

    /** The mic's place on the listening screen: {centre x, centre y, radius, the text's baseline}. */
    private float[] listenMicPlace() {
        float top = getSuggestionBarHeight(), bottom = rows.get(rows.size() - 1).get(0).rect.top;
        listenTextPaint.setTextSize(15f * scaledDensity);
        float text = listenTextPaint.descent() - listenTextPaint.ascent();
        float room = bottom - top - text - 12f * density;
        float radius = Math.min(38f * density, room / 2f / LISTEN_RING);
        float used = radius * 2f * LISTEN_RING + 4f * density + text;
        float y = top + (bottom - top - used) / 2f;
        return new float[]{getWidth() / 2f, y + radius * LISTEN_RING, radius,
                y + radius * 2f * LISTEN_RING + 4f * density - listenTextPaint.ascent()};
    }

    /** The outer ring at its widest, against the mic's circle. */
    private static final float LISTEN_RING = 1.7f;

    private void drawListenScreen(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        float bar = getSuggestionBarHeight();
        int ink = mainTextPaint.getColor();
        listenTextPaint.setTextAlign(Paint.Align.CENTER);
        listenTextPaint.setTypeface(sugTextPaint.getTypeface());
        listenTextPaint.setTextSize(14f * scaledDensity);
        listenTextPaint.setColor((ink & 0x00FFFFFF) | 0xA0000000);
        canvas.drawText(languageDisplayName(currentLangCode), getWidth() / 2f,
                bar / 2f - (listenTextPaint.descent() + listenTextPaint.ascent()) / 2f, listenTextPaint);
        drawBarLine(canvas, bar);
        drawKeyRows(canvas, now);
        if (bounceKey != null && now - bounceStartTime < KEY_BOUNCE_MS) postInvalidateOnAnimation();
        else bounceKey = null;

        float[] p = listenMicPlace();
        float cx = p[0], cy = p[1], r = p[2];
        int accent = voiceBarColor() | 0xFF000000;
        if (voiceListening) {
            // The rings grow with the voice, and breathe a little while it is quiet.
            voiceLevelShown += (voiceLevelTarget - voiceLevelShown) * 0.25f;
            float breath = (float) (0.5 + 0.5 * Math.sin((now - voiceStartTime) / 1000d * 3d));
            float size = Math.min(1f, 0.3f + 0.12f * breath + 0.7f * voiceLevelShown);
            listenFillPaint.setColor((accent & 0x00FFFFFF) | 0x1C000000);
            canvas.drawCircle(cx, cy, r * (1f + (LISTEN_RING - 1f) * size), listenFillPaint);
            listenFillPaint.setColor((accent & 0x00FFFFFF) | 0x30000000);
            canvas.drawCircle(cx, cy, r * (1f + (LISTEN_RING - 1f) * size * 0.5f), listenFillPaint);
            postInvalidateOnAnimation();
        }
        listenFillPaint.setColor(voiceListening ? accent : listenMicPressed ? keyPressedPaint.getColor() : keySpecialBgPaint.getColor());
        canvas.drawCircle(cx, cy, r, listenFillPaint);
        int icon = !voiceListening ? ink
                : androidx.core.graphics.ColorUtils.calculateLuminance(accent) > 0.4 ? 0xFF111827 : Color.WHITE;
        msMicBig.draw(canvas, cx, cy, r * 0.95f, icon, false);

        String text = voiceListening ? listenOnText : listenPausedText;
        listenTextPaint.setColor(ink);
        listenTextPaint.setTextSize(15f * scaledDensity);
        float wide = listenTextPaint.measureText(text), room = getWidth() - 32f * density;
        if (wide > room) listenTextPaint.setTextSize(15f * scaledDensity * room / wide);
        canvas.drawText(text, cx, p[3], listenTextPaint);
    }

    private boolean onListenTouch(MotionEvent event) {
        float x = event.getX(), y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                cancelPress();
                isDragging = false;
                float[] p = listenMicPlace();
                listenMicPressed = Math.hypot(x - p[0], y - p[1]) <= p[2] * LISTEN_RING;
                if (!listenMicPressed) {
                    KeyDef k = y >= rows.get(rows.size() - 1).get(0).rect.top ? findKeyAt(x, y) : null;
                    if (k == null) return true;
                    touchDownKey = visualPressedKey = k;
                    if (prefs.isKeyBounceAnimationEnabled()) {
                        bounceKey = k;
                        bounceStartTime = SystemClock.uptimeMillis();
                    }
                    // Typing by hand pauses the listening: the words heard so far stay in the field.
                    if (k.type != KeyType.KEYBOARD && listener != null) listener.onListenKey();
                    if (k.type == KeyType.BACKSPACE) {
                        backspaceRepeatStartUptime = SystemClock.uptimeMillis();
                        backspaceRepeatDelayMs = BACKSPACE_REPEAT_BASE_MS;
                        handler.postDelayed(repeatBackspaceRunnable, 380L);
                    }
                }
                vibrateTap(false);
                if (touchDownKey != null && touchDownKey.type == KeyType.BACKSPACE) soundController.playBackspaceClick();
                else soundController.playKeyClick();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                KeyDef k = touchDownKey;
                boolean mic = listenMicPressed, held = backspaceHeld;
                listenMicPressed = false;
                cancelPress();
                invalidate();
                if (listener == null) return true;
                if (mic) listener.onListenMic();
                else if (k == null || held) return true;
                else if (k.type == KeyType.KEYBOARD) listener.onListenClose();
                else if (k.type == KeyType.PERIOD) listener.onCharacterTyped(k.main);
                else handleKeyTap(k);
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                listenMicPressed = false;
                cancelPress();
                invalidate();
                return true;
            default:
                return true;
        }
    }

    // ---- The keys, drawn every frame or kept as a ready picture ------------------------------
    // Every key press redraws the view, but only the pressed (or bouncing) key looks different.
    // So the keys in their resting state are drawn once into a picture of the key area and that
    // picture is shown on each frame; only the keys that changed are drawn on top, in their usual
    // way. The picture is drawn again whenever anything that shows on the keys changes (layout,
    // Shift, language, theme, style, sizes, the Enter icon, the emoji key...), which is checked
    // by a fingerprint of all of it. While the space bar's language-name slide runs, or if the
    // picture can't be made, the keys are simply drawn as before.
    // On Android 10+ with hardware drawing, the picture is kept as recorded GPU drawing commands
    // (a RenderNode) instead of a bitmap: no pixel buffer, and nothing to upload when it changes.
    // Older Android, software drawing, or a failed recording use the bitmap.
    private android.graphics.Bitmap keyLayer;
    private int keyLayerTop;
    private long keyLayerSig;
    private boolean keyLayerFailed;
    private KeyNodeApi29 keyNode;
    private boolean keyNodeFailed;
    private boolean keyLayerOnGpu;
    // Each drawing path is written to the error log once per app run, so it can be checked on a phone.
    private static int keyPathLogged;
    // The hint text's size and alignment as each key saw them while the picture was drawn, so a
    // key drawn again on top gets exactly the same hint (the space bar changes them mid-loop).
    private final java.util.IdentityHashMap<KeyDef, float[]> keyLayerSubState = new java.util.IdentityHashMap<>();

    private void drawKeyRows(Canvas canvas, long now) {
        boolean slide = langSlideOld != null && now - langSlideStart >= 0 && now - langSlideStart < LANG_SLIDE_MS;
        if (slide || rows.isEmpty() || getWidth() <= 0 || getHeight() <= 0 || !ensureKeyLayer(canvas, now)) {
            drawKeyRowsDirect(canvas, now, false);
            drawFretLines(canvas);
            drawKeyWords(canvas);
            return;
        }
        KeyDef pressed = (visualPressedKey != null && !isDragging && keyIsInRows(visualPressedKey)) ? visualPressedKey : null;
        findHeldKeysAgain();
        KeyDef bouncing = (bounceKey != null && now - bounceStartTime < KEY_BOUNCE_MS && keyIsInRows(bounceKey)) ? bounceKey : null;
        int save = canvas.save();
        if (pressed != null) clipOut(canvas, pressed.rect);
        for (HeldKey h : heldKeys) if (drawnAlone(h, pressed)) clipOut(canvas, h.key.rect);
        boolean bounceAlone = bouncing != null && !looksPressed(bouncing);
        if (bounceAlone) clipOut(canvas, bouncing.rect);
        if (keyLayerOnGpu) keyNode.draw(canvas);
        else canvas.drawBitmap(keyLayer, 0f, keyLayerTop, null);
        canvas.restoreToCount(save);
        if (pressed != null) drawKeyAgain(canvas, pressed, now);
        for (HeldKey h : heldKeys) if (drawnAlone(h, pressed)) drawKeyAgain(canvas, h.key, now);
        if (bounceAlone) drawKeyAgain(canvas, bouncing, now);
        drawFretLines(canvas);
        drawKeyWords(canvas);
    }

    private boolean looksPressed(KeyDef k) {
        if (k == visualPressedKey && !isDragging) return true;
        for (HeldKey h : heldKeys) if (h.key == k) return true;
        return false;
    }

    private boolean drawnAlone(HeldKey h, KeyDef pressed) {
        return h.key != null && h.key != pressed && keyIsInRows(h.key);
    }

    /** The keys were made again under a held finger (a capital typed, Shift going off): the one in
     *  the same place takes over its look. */
    private void findHeldKeysAgain() {
        for (HeldKey h : heldKeys) {
            if (h.key == null || keyIsInRows(h.key) || splitDuplicateKeys.contains(h.key)) continue;
            KeyDef now = findKeyAt(h.key.rect.centerX(), h.key.rect.centerY());
            h.key = now != null && now.type == h.key.type ? now : null;
        }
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
            canvas.drawLine(0f, rowBottom, getWidth(), rowBottom, fretLinePaint);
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
        h = mix(h, (long) keyboardStyle); h = mix(h, keyFontScale); h = mix(h, (long) themeMode);
        h = mix(h, (long) (isShift ? 1 : 0)); h = mix(h, (long) (isCapsLock ? 1 : 0));
        h = mix(h, (long) (isSymbols ? 1 : 0)); h = mix(h, (long) (isNumericFieldMode ? 1 : 0));
        h = mix(h, (long) (enterCustom ? 1 : 0)); h = mix(h, (long) enterActionId);
        h = mix(h, (long) (emojiKeySuggestion == null ? 0 : emojiKeySuggestion.hashCode()));
        h = mix(h, (long) (prefs.isAlwaysShowUppercaseKeycapsEn() ? 1 : 0));
        h = mix(h, (long) String.valueOf(currentLangCode).hashCode());
        h = mix(h, (long) getResources().getConfiguration().uiMode);
        // The paints never change identity, so the list is made once (this runs every frame).
        if (signaturePaints == null) {
            signaturePaints = new Paint[]{keyBgPaint, keyShadowPaint, keySpecialBgPaint, keyPressedPaint, fretLinePaint,
                    keyDividerPaint, mainTextPaint, subTextPaint, iconStrokePaint, enterArrowPaint, enterFillPaint,
                    stylePaint, shiftActiveAccentPaint, outlinePaint};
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

    private boolean ensureKeyLayer(Canvas target, long now) {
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
        keyLayerOnGpu = false;
        if (android.os.Build.VERSION.SDK_INT >= 29 && !keyNodeFailed && target.isHardwareAccelerated()) {
            try {
                if (keyNode == null) keyNode = new KeyNodeApi29();
                if (!keyNode.isCurrent(sig, layerTop, getWidth(), layerH)) {
                    Canvas c = keyNode.beginRecording(layerTop, getWidth(), layerH);
                    try {
                        drawKeyLayer(c, layerTop, now);
                    } finally {
                        keyNode.endRecording(keyLayerSignature());
                    }
                }
                keyLayerTop = layerTop;
                keyLayerOnGpu = true;
                logKeyPath(1, "keys drawn on the GPU (RenderNode)", null);
                return true;
            } catch (Throwable t) {
                if (keyNode != null) keyNode.discard();
                keyNodeFailed = true; // keep the bitmap from now on
                logKeyPath(4, "GPU key drawing failed, using the bitmap", t);
            }
        }
        if (keyLayerFailed) return false;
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
        drawKeyLayer(new Canvas(keyLayer), layerTop, now);
        logKeyPath(2, "keys drawn from the bitmap", null);
        keyLayerTop = layerTop;
        keyLayerSig = keyLayerSignature();
        return true;
    }

    private static void logKeyPath(int bit, String msg, Throwable t) {
        if ((keyPathLogged & bit) != 0) return;
        keyPathLogged |= bit;
        android.util.Log.e("bkey", msg, t);
    }

    /** Draws the keys in their resting state, with the key area's top at the canvas's top. */
    private void drawKeyLayer(Canvas c, int layerTop, long now) {
        c.translate(0f, -layerTop);
        float prevSub = subTextPaint.getTextSize();
        Paint.Align prevAlign = subTextPaint.getTextAlign();
        keyLayerSubState.clear();
        drawKeyRowsDirect(c, now, true);
        subTextPaint.setTextSize(prevSub);
        subTextPaint.setTextAlign(prevAlign);
    }

    /** The key picture as a RenderNode; its own class so older Android never loads RenderNode. */
    @android.annotation.TargetApi(29)
    private static final class KeyNodeApi29 {
        private final android.graphics.RenderNode node = new android.graphics.RenderNode("bkeyKeys");
        private long sig;
        private boolean recorded;

        boolean isCurrent(long s, int top, int w, int h) {
            // The system drops the recording when the keyboard window is hidden, as View does for its own.
            return recorded && node.hasDisplayList() && sig == s && node.getTop() == top && node.getWidth() == w && node.getHeight() == h;
        }

        Canvas beginRecording(int top, int w, int h) {
            recorded = false;
            node.setPosition(0, top, w, top + h);
            return node.beginRecording(w, h);
        }

        void endRecording(long s) {
            node.endRecording();
            sig = s;
            recorded = true;
        }

        void draw(Canvas canvas) {
            canvas.drawRenderNode(node);
        }

        void discard() {
            node.discardDisplayList();
            recorded = false;
        }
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
        if (!staticPass && looksPressed(k)) {
            bg = keyPressedPaint;
        } else if (k.type == KeyType.ENTER && enterCustom) {
            bg = enterFillPaint;
        } else if (isSpecial) {
            bg = keySpecialBgPaint;
        } else {
            bg = keyBgPaint;
        }

        drawStyledKeyCell(canvas, k, bg);
        if (isNeoTheme()) drawNeoKeyRim(canvas, k, bg == keyPressedPaint);
        // Not on the bkey shape (no gaps) or borderless (no space bar drawn).
        if (isSilverTheme() && k.type == KeyType.SPACE && keyboardStyle != KeyboardPreferences.STYLE_BLACKBERRY_FRETS
                && keyboardStyle != KeyboardPreferences.STYLE_GBOARD_BORDERLESS) {
            drawSpaceCorners(canvas, k);
        }

        final String subStr = k.sub;
        // On the round keys the riyal hint collides with the $, so it stays on long-press only.
        boolean hideRiyalHint = keyboardStyle == KeyboardPreferences.STYLE_CIRCLES && "\uFDFC".equals(subStr);
        cornerHint = "";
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
                float[] inset = keyVisibleInsetTopRight(shapeType(k));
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
            cornerHint = subStr;
            cornerHintSize = subFit[0];
            cornerHintX = x;
            cornerHintY = baselineY;
            Paint.Align prevAlign = subTextPaint.getTextAlign();
            subTextPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(subStr, x, baselineY, subTextPaint);
            subTextPaint.setTextAlign(prevAlign);
            subTextPaint.setTextSize(prevSubSize);
        }

        if (k.type == KeyType.EMOJI && emojiKeySuggestion != null && cornerMarkFits(k)) {
            // A suggestion is showing: tap accepts it, so the small smiley (the comma key's mark)
            // says the key still opens the full emoji list on a long-press.
            drawEmojiBadge(canvas, k.rect);
        }
        if (isEmojiHost(k) && cornerMarkFits(k)) {
            if (emojiKeySuggestion == null) drawEmojiBadge(canvas, k.rect);
            else drawCornerEmojiSuggestion(canvas, k.rect, emojiKeySuggestion);
        }
        if (k.type == KeyType.SPACE) {
            subTextPaint.setTextAlign(Paint.Align.CENTER);
            subTextPaint.setTextSize(11.5f * scaledDensity);
            // Text centred on the drawn key (the Material styles leave more room above
            // the bottom-row keys than below them).
            float bodyCenterY = keyBodyCenterY(k);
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
        } else if (k.type == KeyType.BACKSPACE) {
            drawBackspaceIcon(canvas, k.rect, iconSizeFor(k));
        } else if (k.type == KeyType.ENTER) {
            drawLargeEnterIcon(canvas, k.rect, keyBodyCenterY(k));
        } else if (k.type == KeyType.SHIFT) {
            drawShiftKeyIcon(canvas, k, iconSizeFor(k));
        } else if (k.type == KeyType.KEYBOARD) {
            msKeyboard.draw(canvas, k.rect.centerX(), keyBodyCenterY(k), iconSizeFor(k) * 0.85f, mainTextPaint.getColor(), false);
        } else if (k.type == KeyType.LANGUAGE) {
            drawGlobeIcon(canvas, k);
        } else if (k.type == KeyType.EMOJI && emojiKeySuggestion == null) {
            // The emoji key is always the outlined smiley.
            drawEmojiLineIcon(canvas, k.rect);
        } else if (k.type == KeyType.EMOJI) {
            // A suggested emoji for the word being typed shows on the key in colour.
            float prevSize = mainTextPaint.getTextSize();
            String glyph = emojiKeySuggestion;
            // An emoji is about 1.15 times its font size across; it keeps clear of the corner smiley.
            mainTextPaint.setTextSize(centreMarkSize(k) / 1.15f);
            float textY = k.rect.centerY() - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f + 1.0f * density;
            textY = fitLabelInKey(k, glyph, textY);
            canvas.drawText(glyph, k.rect.centerX(), textY, mainTextPaint);
            mainTextPaint.setTextSize(prevSize);
        } else {
            float prevSize = mainTextPaint.getTextSize();
            if (k.type == KeyType.SYMBOLS || k.type == KeyType.SYMBOLS_PAGE) {
                // ?123 / ABC / أبجد ...: 16sp, as tall on the key as the English ?123 (Arabic and
                // other digits draw smaller at the same size), a little smaller only if a label
                // would not fit its key.
                mainTextPaint.setTextSize(16f * scaledDensity * modeLabelScale(k.main));
                float fitW = k.rect.width() * 0.78f;
                float tw = mainTextPaint.measureText(k.main);
                if (tw > fitW && tw > 0f) mainTextPaint.setTextSize(16f * scaledDensity * fitW / tw);
            }
            // The listening screen's "?" stands beside icons, so it is a little smaller than a letter.
            if (listenScreen && k.type == KeyType.PERIOD) mainTextPaint.setTextSize(prevSize * 0.9f);
            String displayLabel = hindiDisplay(k.main);
            if (!isArabic && !isHindi && !isUrdu && !isFarsi && !isBangla && !isRussian && !isUkrainian && !isGreek && !isSymbols && k.type == KeyType.CHAR && prefs.isAlwaysShowUppercaseKeycapsEn()) {
                displayLabel = k.main.toUpperCase(isTurkish ? TURKISH : Locale.ROOT);
            }
            float textY = k.rect.centerY() - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f + 1.5f * density;
            textY = fitLabelInKey(k, displayLabel, textY);
            canvas.drawText(displayLabel, k.rect.centerX(), textY, mainTextPaint);
            mainTextPaint.setTextSize(prevSize);
            mainTextPaint.setTextScaleX(1f);
        }
        if (bounceActive) {
            canvas.restoreToCount(savedCount);
        }
    }

    private static final long DELETE_TAG_MS = 380L;
    private long deleteTagStart = 0L;
    private float deleteTagX0 = 0f, deleteTagY = 0f, deleteTagDir = 1f;
    // Their own copies of the delete icon: the key's copy keeps its tint while these change each frame.
    private final KeyIcon msBackspaceTagBody = new KeyIcon(getContext(), R.drawable.ms_backspace_body);
    private final KeyIcon msBackspaceTagX = new KeyIcon(getContext(), R.drawable.ms_backspace_x);
    private final KeyIcon msBackspaceHalo = new KeyIcon(getContext(), R.drawable.ms_backspace_body);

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

        // The delete key's icon filled in, its point leading the way it flies: black with a white
        // X on light themes, white with a black X on dark ones, with a thin halo of the X's shade
        // so it shows over keys and the gaps between them on every theme.
        float size = 26f * density * scale;
        boolean mirror = deleteTagDir > 0f;
        boolean lightTheme = !KeyStylePreviewView.isLightColor(mainTextPaint.getColor());
        int body = lightTheme ? Color.BLACK : Color.WHITE;
        int mark = lightTheme ? Color.WHITE : Color.BLACK;
        int haloColor = Color.argb((int) (150 * alpha), Color.red(mark), Color.green(mark), Color.blue(mark));
        float o = Math.max(1f, 1.2f * density * scale);
        msBackspaceHalo.draw(canvas, cx - o, deleteTagY, size, haloColor, mirror);
        msBackspaceHalo.draw(canvas, cx + o, deleteTagY, size, haloColor, mirror);
        msBackspaceHalo.draw(canvas, cx, deleteTagY - o, size, haloColor, mirror);
        msBackspaceHalo.draw(canvas, cx, deleteTagY + o, size, haloColor, mirror);
        int a255 = (int) (255 * alpha);
        msBackspaceTagBody.draw(canvas, cx, deleteTagY, size,
                Color.argb(a255, Color.red(body), Color.green(body), Color.blue(body)), mirror);
        msBackspaceTagX.draw(canvas, cx, deleteTagY, size,
                Color.argb(a255, Color.red(mark), Color.green(mark), Color.blue(mark)), mirror);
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
            float[] in = keyVisibleInsetTopRight(shapeType(k));
            float bottomIn = in[1];
            if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL) {
                bottomIn = materialBottomInsetDp(shapeType(k), false) * density + tabletKeyGapY;
            } else if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND) {
                bottomIn = materialBottomInsetDp(shapeType(k), true) * density + tabletKeyGapY;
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
        // Letters keep one size across the keyboard, as LatinIME draws key labels: a letter too
        // wide for its key (Bangla আ, ◌ো, ◌ৌ on Probhat's narrow keys) is narrowed with the
        // paint's text scale X instead of being drawn smaller than its neighbours.
        boolean squeezeWidth = k.type == KeyType.CHAR;
        if (squeezeWidth) cacheKey += "|x";
        float[] fit = keyLabelFitCache.get(cacheKey);
        if (fit == null) {
            mainTextPaint.getTextBounds(label, 0, label.length(), keyLabelBounds);
            float scale = 1f;
            float scaleX = 1f;
            if (keyLabelBounds.width() > cellW) {
                if (squeezeWidth) scaleX = cellW * 0.98f / keyLabelBounds.width();
                else scale = cellW * 0.98f / keyLabelBounds.width();
            }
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
            fit = new float[]{scale, inkTop, inkBottom, inkCenter, scaleX};
            if (keyLabelFitCache.size() > 600) keyLabelFitCache.clear();
            keyLabelFitCache.put(cacheKey, fit);
        }
        float y = textY;
        if (fit[4] < 1f) mainTextPaint.setTextScaleX(fit[4]);
        if (fit[0] < 1f) {
            mainTextPaint.setTextSize(size * fit[0]);
            y = k.rect.centerY() - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f + 1.5f * density;
        }
        y = nudgeInside(y, fit[1], fit[2], cellTop, cellTop + cellH);
        return k.type == KeyType.CHAR && !cornerHint.isEmpty() ? clearOfHint(k, label, y, cellTop + cellH) : y;
    }

    /** The corner hint drawn on the current key ("" when it has none), and where. */
    private String cornerHint = "";
    private float cornerHintSize, cornerHintX, cornerHintY;
    private final java.util.HashMap<String, float[]> hintClearCache = new java.util.HashMap<>();
    private static final float HINT_MIN_LETTER = 0.8f;

    /**
     * A letter whose ink meets the corner hint's ink (Bangla on short keys) goes down by up to 3dp,
     * and only when that isn't enough gets smaller, to 80% at most. Every other letter stays as it
     * was. Worked out once per letter, hint and key size.
     */
    private float clearOfHint(KeyDef k, String label, float y, float bottom) {
        float size = mainTextPaint.getTextSize();
        String key = label + '|' + cornerHint + '|' + Math.round(size * 10f) + '|' + Math.round(cornerHintSize * 10f)
                + '|' + Math.round(cornerHintX - k.rect.centerX()) + '|' + Math.round(y - cornerHintY)
                + '|' + Math.round(bottom - y) + '|' + Math.round(mainTextPaint.getTextScaleX() * 100f);
        float[] fit = hintClearCache.get(key);
        if (fit == null) {
            fit = findClearOfHint(k, label, y, bottom);
            if (hintClearCache.size() > 600) hintClearCache.clear();
            hintClearCache.put(key, fit);
        }
        if (fit[0] < 1f) mainTextPaint.setTextSize(size * fit[0]);
        return y + fit[1];
    }

    /** {size factor, move down} that keeps the letter's ink off the hint's. */
    private float[] findClearOfHint(KeyDef k, String label, float y, float bottom) {
        Path hint = new Path();
        Paint hintPaint = new Paint(subTextPaint);
        hintPaint.setTextAlign(Paint.Align.LEFT);
        hintPaint.setTextSize(cornerHintSize);
        hintPaint.getTextPath(cornerHint, 0, cornerHint.length(), cornerHintX, cornerHintY, hint);
        // A hairline of room around the hint.
        hintPaint.setStyle(Paint.Style.FILL_AND_STROKE);
        hintPaint.setStrokeWidth(1f * density);
        hintPaint.getFillPath(hint, hint);

        Paint letterPaint = new Paint(mainTextPaint);
        float size = mainTextPaint.getTextSize();
        Path letter = new Path();
        RectF ink = new RectF();
        float scale = 1f, room = 0f;
        while (true) {
            letterPaint.setTextSize(size * scale);
            letterPaint.getTextPath(label, 0, label.length(), k.rect.centerX(), y, letter);
            if (scale == 1f && !inkMeets(letter, hint, 0f)) return new float[]{1f, 0f};
            letter.computeBounds(ink, true);
            room = Math.max(0f, Math.min(3f * density, bottom - ink.bottom));
            if (!inkMeets(letter, hint, room)) break;
            if (scale <= HINT_MIN_LETTER) return new float[]{scale, room};
            scale = Math.max(HINT_MIN_LETTER, scale - 0.05f);
        }
        // No lower than it needs to go.
        for (float part = 0f; part < 1f; part += 0.25f) {
            if (!inkMeets(letter, hint, room * part)) return new float[]{scale, room * part};
        }
        return new float[]{scale, room};
    }

    private static boolean inkMeets(Path letter, Path hint, float down) {
        Path moved = new Path();
        letter.offset(0f, down, moved);
        return moved.op(hint, Path.Op.INTERSECT) && !moved.isEmpty();
    }

    // Moves a baseline only as far as needed for the ink (inkTop..inkBottom, relative to the
    // baseline) to sit between top and bottom, so letters keep their usual line where they can.
    private static float nudgeInside(float y, float inkTop, float inkBottom, float top, float bottom) {
        if (y + inkBottom > bottom) y = bottom - inkBottom;
        if (y + inkTop < top) y = top - inkTop;
        return y;
    }

    /** The letter preview's corners (and, when small or on the round keys, its size) against its key's. */
    private static final float PREVIEW_SCALE = 1.13f;
    /** How far above its key the preview ends. */
    private static final float PREVIEW_GAP_DP = 6f;
    /** How far the preview reaches over the keys beside it, and past the top of the row above. */
    private static final float PREVIEW_OVER_DP = 2f;
    /** The preview's letter against the same letter on its key. */
    private static final float PREVIEW_LETTER = 1.2f;

    /** From the top of the row above to the top of this key's own; a row like its own for the first one. */
    private float rowStepAbove(KeyDef key) {
        for (int i = 1; i < rows.size(); i++) {
            if (rows.get(i).contains(key) && !rows.get(i - 1).isEmpty()) return key.rect.top - rows.get(i - 1).get(0).rect.top;
        }
        return key.rect.height();
    }

    /** Where a key's pop-ups end: close above the key as drawn, not above its touch area. */
    private float popupBottom(KeyDef key, float gapDp) {
        float drawnTop;
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {
            drawnTop = key.rect.centerY() - Math.max(1f, Math.min(key.rect.width(), key.rect.height()) - 6f * density) / 2f;
        } else {
            float[] inset = keyVisibleInsetTopRight(shapeType(key));
            boolean flat = inset[0] == 0f && inset[1] == 0f;
            drawnTop = key.rect.top + (flat ? 4.2f * density + tabletKeyGapY : inset[1]);
        }
        return drawnTop - gapDp * density;
    }

    /** Shows the preview of a key as it is touched, in the same frame as the key's own pressed
     *  look, or ends every key's pressed look and preview at once (null). */
    private KeyPreviewView showPreview(KeyDef key) {
        activePreviewKey = key;
        if (key == null) heldKeys.clear();
        if (keyPreviews == null) return null;
        if (key == null) {
            for (KeyPreviewView p : keyPreviews) p.hide();
            return null;
        }
        KeyPreviewView p = freePreview();
        View frame = p.getParent() instanceof View ? (View) p.getParent() : null;
        if (frame == null || frame.getHeight() == 0) return null;
        placePreview(p, key, frame);
        return p;
    }

    /** The preview not in use, or else the one shown longest. */
    private KeyPreviewView freePreview() {
        KeyPreviewView a = keyPreviews[0], b = keyPreviews[1];
        KeyPreviewView free = a.getVisibility() != VISIBLE ? a : b.getVisibility() != VISIBLE ? b
                : a.shownAt() <= b.shownAt() ? a : b;
        KeyPreviewView other = free == a ? b : a;
        // Over the other one while both show: the letter typed last is never half covered.
        free.setTranslationZ(other.getVisibility() == VISIBLE ? other.getTranslationZ() + 1f : 0f);
        return free;
    }

    /** The finger lifted after a tap: a preview shown for less than its shortest time stays until then. */
    private void letGoOfPreviews() {
        activePreviewKey = null;
        if (keyPreviews != null) for (KeyPreviewView p : keyPreviews) p.letGo();
    }

    /** A finger landed on this key: how it looks from now on. */
    private KeyPreviewView showTouched(KeyDef key) {
        if (prefs.isKeyBounceAnimationEnabled()) {
            bounceKey = key;
            bounceStartTime = SystemClock.uptimeMillis();
        }
        // No pop-up on the number pad, as on other keyboards: its keys are big
        // enough to see under the finger.
        boolean letter = key.type == KeyType.CHAR || key.type == KeyType.PERIOD;
        return letter && !isNumericFieldMode && prefs.isKeyPreviewPopupEnabled() ? showPreview(key) : null;
    }

    private void placePreview(KeyPreviewView preview, KeyDef key, View frame) {
        // Bigger than the key drawn in the chosen key shape, with the same corners (a circle on
        // the round keys).
        float bubbleW, bubbleH, bubbleR;
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {
            float d = Math.max(1f, Math.min(key.rect.width(), key.rect.height()) - 6f * density);
            bubbleW = d;
            bubbleH = d;
            bubbleR = d / 2f;
        } else {
            float[] inset = keyVisibleInsetTopRight(shapeType(key));
            boolean flat = inset[0] == 0f && inset[1] == 0f;
            // The flat BlackBerry style has no gaps of its own: keep a small margin so the bubble reads as one key.
            float ix = flat ? 2.8f * density + tabletKeyGapX : inset[0];
            float iy = flat ? 4.2f * density + tabletKeyGapY : inset[1];
            bubbleW = Math.max(1f, key.rect.width() - 2f * ix);
            bubbleH = Math.max(1f, key.rect.height() - 2f * iy);
            bubbleR = Math.min(inset[2], Math.min(bubbleW, bubbleH) / 2f);
        }
        bubbleR *= PREVIEW_SCALE;
        float lowest = Math.min(bubbleW, bubbleH) * PREVIEW_SCALE;
        boolean small = prefs.getKeyPreviewSize() == 1;
        if (small || keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {
            bubbleW *= PREVIEW_SCALE;
            bubbleH *= PREVIEW_SCALE;
        } else {
            // The key and the gaps beside it, then a little over the keys next to it and the row above.
            bubbleW = key.rect.width() * 2f - bubbleW + 2f * PREVIEW_OVER_DP * density;
            bubbleH = Math.max(lowest, rowStepAbove(key) - (PREVIEW_GAP_DP - PREVIEW_OVER_DP) * density);
        }
        // It may rise above the keyboard, up to the top of the window's own space.
        getLocationInWindow(previewAt);
        frame.getLocationInWindow(previewFrameAt);
        float dx = previewAt[0] - previewFrameAt[0], dy = previewAt[1] - previewFrameAt[1];
        float cx = key.rect.centerX();
        float left = cx - bubbleW / 2f;
        if (left < 4f * density) left = 4f * density;
        if (left + bubbleW > getWidth() - 4f * density) left = getWidth() - 4f * density - bubbleW;
        float bottom = popupBottom(key, PREVIEW_GAP_DP), highest = 0.5f * density - dy;
        if (bottom - bubbleH < highest) {
            // On a screen too short for a tall bubble it is made shorter (never below the
            // key's own width), rather than coming down over its key.
            bubbleH = Math.max(Math.min(lowest, bubbleH), bottom - highest);
            bubbleR = Math.min(bubbleR, bubbleH / 2f);
        }
        float top = Math.max(highest, bottom - bubbleH);
        RectF bubbleRect = previewRect;
        bubbleRect.set(left, top, left + bubbleW, top + bubbleH);

        // The letter is bigger than the same letter on the keys (it follows the letter-size
        // setting) as long as the bubble has room. A letter too wide for that is never made smaller
        // than on its key: from there it is narrowed, as the keys do.
        String label = hindiDisplay(key.main);
        float prevSize = popupTextPaint.getTextSize();
        float keySize = mainTextPaint.getTextSize();
        float size = keySize * PREVIEW_LETTER;
        popupTextPaint.setTextSize(size);
        popupTextPaint.getTextBounds(label, 0, label.length(), previewTextBounds);
        float maxW = bubbleW * 0.86f, maxH = bubbleH * 0.86f;
        float fitW = maxW / Math.max(1f, previewTextBounds.width());
        float fitH = maxH / Math.max(1f, previewTextBounds.height());
        float fit = Math.min(1f, Math.min(fitH, Math.max(fitW, keySize / size)));
        if (fit < 1f) {
            popupTextPaint.setTextSize(size * fit);
            if (fitW < fit) popupTextPaint.setTextScaleX(fitW / fit);
            popupTextPaint.getTextBounds(label, 0, label.length(), previewTextBounds);
        }
        float ty = bubbleRect.centerY() - (popupTextPaint.descent() + popupTextPaint.ascent()) / 2f;
        // Tall or low letters (Hindi, Bangla, q, y) are moved just enough to stay inside.
        float pad = bubbleH * 0.07f;
        ty = nudgeInside(ty, previewTextBounds.top, previewTextBounds.bottom, bubbleRect.top + pad, bubbleRect.bottom - pad);
        // The same sideways, for a sign drawn beside its place (Bangla ূ).
        float half = popupTextPaint.measureText(label) / 2f;
        pad = bubbleW * 0.07f;
        float tx = nudgeInside(bubbleRect.centerX(), previewTextBounds.left - half, previewTextBounds.right - half,
                bubbleRect.left + pad, bubbleRect.right - pad);
        tx -= left;
        ty -= top;
        bubbleRect.offset(dx, dy);
        preview.show(label, bubbleRect, bubbleR, popupCardBgPaint.getColor(), popupTextPaint, tx, ty);
        popupTextPaint.setTextSize(prevSize);
        popupTextPaint.setTextScaleX(1f);
    }

    private String longPressLabel(int i) {
        String option = longPressOptions.get(i);
        return isHindi || isUrdu || isBangla ? hindiDisplay(option) : option;
    }

    /** How much of the keyboard still shows while the long-press options are open. */
    private static final float KEYS_SHOWN_UNDER_OPTIONS = 0.55f;

    /** The theme's own background, see-through, over the bar and the keys: the options stand out. */
    private void fadeKeyboard(Canvas canvas) {
        int save = canvas.saveLayerAlpha(0f, 0f, getWidth(), getHeight(), Math.round(255f * (1f - KEYS_SHOWN_UNDER_OPTIONS)));
        drawShellBackground(canvas);
        canvas.restoreToCount(save);
    }

    private void drawLongPressPopupMenu(Canvas canvas) {
        canvas.drawRoundRect(longPressPopupBoxRect, 12f * density, 12f * density, popupCardBgPaint);
        canvas.drawRoundRect(longPressPopupBoxRect, 12f * density, 12f * density, popupEdgePaint);

        // As big as the letters on the keys (never under 19.5sp), one size for all the options:
        // smaller together when one of them needs it to stay inside its cell.
        float prevSize = popupTextPaint.getTextSize();
        float size = Math.max(19.5f * scaledDensity, mainTextPaint.getTextSize());
        popupTextPaint.setTextSize(size);
        float fit = 1f;
        for (int i = 0; i < longPressOptions.size() && i < longPressCellRects.size(); i++) {
            RectF cell = longPressCellRects.get(i);
            String label = longPressLabel(i);
            popupTextPaint.getTextBounds(label, 0, label.length(), previewTextBounds);
            fit = Math.min(fit, Math.min(cell.width() * 0.86f / Math.max(1f, previewTextBounds.width()),
                    cell.height() * 0.86f / Math.max(1f, previewTextBounds.height())));
        }
        popupTextPaint.setTextSize(size * fit);

        for (int i = 0; i < longPressOptions.size() && i < longPressCellRects.size(); i++) {
            RectF cell = longPressCellRects.get(i);
            String label = longPressLabel(i);
            if (i == longPressHighlightedIndex) canvas.drawRoundRect(cell, 8f * density, 8f * density, keyPressedPaint);
            popupTextPaint.getTextBounds(label, 0, label.length(), previewTextBounds);
            float inset = cell.height() * 0.07f;
            float ty = cell.centerY() - (popupTextPaint.descent() + popupTextPaint.ascent()) / 2f;
            ty = nudgeInside(ty, previewTextBounds.top, previewTextBounds.bottom, cell.top + inset, cell.bottom - inset);
            canvas.drawText(label, cell.centerX(), ty, popupTextPaint);
        }
        popupTextPaint.setTextSize(prevSize);
    }

    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private RectF insetRect(RectF raw, float dx, float dy) {
        scratchKeyRect.set(raw.left + dx, raw.top + dy, raw.right - dx, raw.bottom - dy);
        snapX(scratchKeyRect, raw, dx);
        return scratchKeyRect;
    }

    /**
     * Puts the left and right edges of a key face on whole pixels, inset {@code insetPx} from
     * its cell, so the gap between any two neighbouring keys is the same number of pixels
     * (cells start at fractional x, which otherwise makes gaps alternate by a pixel or two).
     */
    private static void snapX(RectF face, RectF cell, float insetPx) {
        int gap = Math.round(2f * insetPx);
        int in = gap / 2;
        face.left = Math.round(cell.left) + in;
        face.right = Math.round(cell.right) - (gap - in);
    }

    private void drawStyledKeyCell(Canvas canvas, KeyDef key, Paint fillPaint) {
        RectF rawRect = key.rect;
        boolean pressed = (fillPaint == keyPressedPaint);
        boolean isSpecialKey = (key.type != KeyType.CHAR && key.type != KeyType.SPACE);
        boolean pillKey = (key.type == KeyType.SYMBOLS || key.type == KeyType.KEYBOARD || key.type == KeyType.ENTER);
        final float gx = tabletKeyGapX;

        final float gy = tabletKeyGapY + numericGapPx();

        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL
                || keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND) {

            boolean soft = (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND);
            float topInset = materialTopInsetDp(shapeType(key), soft) * density + gy;
            float bottomInset = materialBottomInsetDp(shapeType(key), soft) * density + gy;
            float hInset = (soft ? 2.6f : materialKeyInsetXDp(shapeType(key))) * density + gx;
            scratchKeyRect.set(rawRect.left + hInset, rawRect.top + topInset, rawRect.right - hInset, rawRect.bottom - bottomInset);
            snapX(scratchKeyRect, rawRect, hInset);
            RectF r = scratchKeyRect;
            float radius = pillKey ? r.height() / 2f : (soft ? 17f : 9.5f) * density;
            if (!pressed) drawSoftKeyShadow(canvas, r, radius);
            canvas.drawRoundRect(r, radius, radius, fillPaint);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_BORDERLESS) {

            RectF r = insetRect(rawRect, 3.0f * density + gx, 4.5f * density + gy);
            float radius = pillKey ? r.height() / 2f : 13f * density;
            if (pressed || isSpecialKey) {
                if (!pressed) drawSoftKeyShadow(canvas, r, radius);
                canvas.drawRoundRect(r, radius, radius, fillPaint);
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
            } else if (isSilverTheme()) {
                // Over the silver gradient the letter keys get a see-through white face.
                stylePaint.setStyle(Paint.Style.FILL);
                stylePaint.setColor(fillPaint.getColor());
                stylePaint.setAlpha(150);
                canvas.drawRoundRect(r, radius, radius, stylePaint);
            }
            outlinePaint.setStyle(Paint.Style.STROKE);
            outlinePaint.setStrokeWidth(1.3f * density);
            outlinePaint.setColor(popupCardBorderPaint.getColor());
            outlinePaint.setAlpha(150);
            canvas.drawRoundRect(r, radius, radius, outlinePaint);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_KEYCAP_3D) {

            float edge = pressed ? 1.2f * density : 3.4f * density;
            RectF cap = drawRectA;
            cap.set(rawRect.left + 2.8f * density + gx, rawRect.top + 3.2f * density + gy,
                    rawRect.right - 2.8f * density - gx, rawRect.bottom - 3.4f * density - edge + 3.4f * density - gy);
            snapX(cap, rawRect, 2.8f * density + gx);
            RectF base = drawRectB;
            base.set(cap.left, cap.top + edge, cap.right, cap.bottom + edge);
            float radius = 7.5f * density;
            canvas.drawRoundRect(base, radius, radius, keyShadowPaint);
            RectF top = drawRectC;
            top.set(cap.left, cap.top + (pressed ? edge : 0f), cap.right, cap.bottom + (pressed ? edge : 0f));
            canvas.drawRoundRect(top, radius, radius, fillPaint);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_SOFT_RAISED) {

            RectF r = insetRect(rawRect, 2.6f * density + gx, 5.0f * density + gy);
            float radius = 12f * density;
            RectF shadow = drawRectB;
            shadow.set(r.left, r.top + 1.6f * density, r.right, r.bottom + 1.6f * density);
            canvas.drawRoundRect(shadow, radius, radius, keyShadowPaint);
            if (isSilverTheme() && !pressed) {
                // On the silver theme's white keys a white top line does not show: the face shades
                // a little darker toward its bottom instead, so the key still reads as raised.
                int top = fillPaint.getColor();
                stylePaint.setStyle(Paint.Style.FILL);
                stylePaint.setShader(new LinearGradient(0f, r.top, 0f, r.bottom, top,
                        darken(top, SILVER_RAISED_SHADE), Shader.TileMode.CLAMP));
                canvas.drawRoundRect(r, radius, radius, stylePaint);
                stylePaint.setShader(null);
                return;
            }
            canvas.drawRoundRect(r, radius, radius, fillPaint);
            stylePaint.setStyle(Paint.Style.STROKE);
            stylePaint.setStrokeWidth(1f * density);
            stylePaint.setStrokeCap(Paint.Cap.ROUND);
            stylePaint.setColor(Color.WHITE);
            stylePaint.setAlpha(isLightTheme() ? 230 : 45);
            canvas.drawLine(r.left + radius * 0.7f, r.top + 1f * density, r.right - radius * 0.7f, r.top + 1f * density, stylePaint);
            return;
        }
        if (keyboardStyle == KeyboardPreferences.STYLE_CIRCLES) {

            float w = rawRect.width(), h = rawRect.height();
            float d = Math.min(w, h) - 6f * density;
            RectF r = drawRectA;
            if (w <= h * 1.1f) {
                r.set(rawRect.centerX() - d / 2f, rawRect.centerY() - d / 2f, rawRect.centerX() + d / 2f, rawRect.centerY() + d / 2f);
                snapX(r, rawRect, (w - d) / 2f);
            } else {
                r.set(rawRect.left + 3f * density + gx, rawRect.centerY() - d / 2f, rawRect.right - 3f * density - gx, rawRect.centerY() + d / 2f);
                snapX(r, rawRect, 3f * density + gx);
            }
            if (!pressed) drawSoftKeyShadow(canvas, r, r.height() / 2f);
            canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, fillPaint);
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
            snapX(cardRect, rawRect, insetX);
            RectF shadowRect = drawRectB;
            shadowRect.set(
                    cardRect.left,
                    cardRect.top + 1.5f * density,
                    cardRect.right,
                    cardRect.bottom + 1.5f * density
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
            snapX(pillRect, rawRect, insetX);
            float radius = 14f * density;
            if (!pressed) drawSoftKeyShadow(canvas, pillRect, radius);
            canvas.drawRoundRect(pillRect, radius, radius, fillPaint);
        } else {
            canvas.drawRect(rawRect, fillPaint);
            canvas.drawLine(rawRect.right, rawRect.top, rawRect.right, rawRect.bottom, keyDividerPaint);
        }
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

        shotChipFill.setStyle(Paint.Style.FILL);
        shotChipFill.setColor(keySpecialBgPaint.getColor());
        canvas.drawRoundRect(chipRect, radius, radius, shotChipFill);
        shotChipStroke.setStyle(Paint.Style.STROKE);
        shotChipStroke.setStrokeWidth(1f * density);
        shotChipStroke.setColor(getKeyOutlineColor());
        shotChipStroke.setAlpha(140);
        canvas.drawRoundRect(chipRect, radius, radius, shotChipStroke);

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

        shotChipFill.setStyle(Paint.Style.FILL);
        shotChipFill.setColor(keySpecialBgPaint.getColor());
        canvas.drawRoundRect(chip, radius, radius, shotChipFill);
        shotChipStroke.setStyle(Paint.Style.STROKE);
        shotChipStroke.setStrokeWidth(1f * density);
        shotChipStroke.setColor(getKeyOutlineColor());
        shotChipStroke.setAlpha(140);
        canvas.drawRoundRect(chip, radius, radius, shotChipStroke);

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

        shotChipFill.setStyle(Paint.Style.FILL);
        shotChipFill.setColor(keySpecialBgPaint.getColor());
        canvas.drawRoundRect(shotChipRect, radius, radius, shotChipFill);
        shotChipStroke.setStyle(Paint.Style.STROKE);
        shotChipStroke.setStrokeWidth(1f * density);
        shotChipStroke.setColor(getKeyOutlineColor());
        shotChipStroke.setAlpha(140);
        canvas.drawRoundRect(shotChipRect, radius, radius, shotChipStroke);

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

    /** The comma key in the emoji key's place, exactly as wide as the emoji key it replaces. */
    private KeyDef makeEmojiHostKey(float weight) {
        KeyDef k = new KeyDef(isRtlScript() ? "،" : ",", "", Collections.singletonList("😀"), KeyType.CHAR, weight);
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
        // "HI" is Hindi, so Hinglish is named in full.
        if (KeyboardPreferences.LANG_HI_LATN.equals(code)) return "Hinglish";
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
        if (KeyboardPreferences.LANG_CA.equals(code)) return "Català";
        if (KeyboardPreferences.LANG_SV.equals(code)) return "Svenska";
        if (KeyboardPreferences.LANG_HU.equals(code)) return "Magyar";
        if (KeyboardPreferences.LANG_SW.equals(code)) return "Kiswahili";
        if (KeyboardPreferences.LANG_UK.equals(code)) return "Українська";
        if (KeyboardPreferences.LANG_EL.equals(code)) return "Ελληνικά";
        if (KeyboardPreferences.LANG_VI.equals(code)) return "Tiếng Việt";
        if (KeyboardPreferences.LANG_HI_LATN.equals(code)) return "Hinglish";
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
        isGreek = KeyboardPreferences.LANG_EL.equals(code);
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

    /** Switches to an enabled language picked outside the keyboard (Android's keyboard picker). */
    public void switchToLanguage(String code) {
        if (code == null || code.equals(currentLangCode) || code.equals(prefs.multilingualPartner(currentLangCode))
                || !prefs.getEnabledLanguages().contains(code)) return;
        isSymbols = false;
        setCurrentLanguage(code);
        isShift = false;
        isCapsLock = false;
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

    private void drawGlobeIcon(Canvas canvas, KeyDef k) {
        msLanguage.draw(canvas, k.rect.centerX(), k.rect.centerY(), centreMarkSize(k),
                iconStrokePaint.getColor(), false);
    }

    /** A simple outlined smiley for the emoji key: ring, two dot eyes and a smile. */
    /** The emoji key's smiley. */
    private void drawEmojiLineIcon(Canvas canvas, RectF rect) {
        int color = iconStrokePaint.getColor();
        if (voiceEmojiDisabled) color = (color & 0x00FFFFFF) | 0x66000000;
        msEmoji.draw(canvas, rect.centerX(), rect.centerY(), 25f * density, color, false);
    }


    /** The key's visible surface inside its layout cell: {left, top, right, bottom, corner radius}. */
    private float[] visibleKeyBox(RectF rect) {
        float cx = rect.centerX();
        float cy = rect.centerY();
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
        return new float[]{visLeft, visTop, visRight, visBottom, cornerR};
    }

    /**
     * The face's centre, kept as far in from the corner as the ? hint on the period key: its
     * top-right lies the hint's margin (a share of the corner's rounding) inside the key.
     */
    private float[] emojiBadgeCenter(RectF rect, float badgeR) {
        float[] v = visibleKeyBox(rect);
        float margin = v[4] * 0.38f + 1.0f * density;
        return new float[]{v[2] - margin - badgeR, v[1] + margin + badgeR};
    }

    /** The emoji suggestion, drawn small and centred in the key's top-right corner, as wide as
     *  the corner smiley it replaces (so it shrinks with it on a short key). */
    private void drawCornerEmojiSuggestion(Canvas canvas, RectF rect, String emoji) {
        float size = emojiBadgeRadius(rect) * 2.4f / 1.15f;
        float prevSize = mainTextPaint.getTextSize();
        Paint.Align prevAlign = mainTextPaint.getTextAlign();
        mainTextPaint.setTextSize(size);
        mainTextPaint.setTextAlign(Paint.Align.CENTER);
        // Placed by the glyph's real size (an emoji is wider than its font size) and in the same
        // spot as the smiley mark it replaces, so it keeps clear of the key's edges.
        float half = Math.max(mainTextPaint.measureText(emoji), mainTextPaint.descent() - mainTextPaint.ascent()) / 2f;
        float[] pos = emojiBadgeCenter(rect, half);
        float baseline = pos[1] - (mainTextPaint.descent() + mainTextPaint.ascent()) / 2f;
        canvas.drawText(emoji, pos[0], baseline, mainTextPaint);
        mainTextPaint.setTextSize(prevSize);
        mainTextPaint.setTextAlign(prevAlign);
    }

    private void drawEmojiBadge(Canvas canvas, RectF rect) {
        // The emoji key's smiley drawn small, in the hint color like the small alt-character
        // hint (k.sub), so it reads as a subtle hint mark rather than a full icon.
        float badgeR = emojiBadgeRadius(rect);
        float[] badgePos = emojiBadgeCenter(rect, badgeR);
        msEmoji.draw(canvas, badgePos[0], badgePos[1], badgeR * 2.4f, subTextPaint.getColor(), false);
    }

    /** The corner smiley's radius: 5dp, smaller on a short key (sideways, the smallest keyboard)
     *  and on a round key whose corner sits close to its middle, so the mark in the middle (the
     *  globe, a suggested emoji) always keeps at least BADGE_CLEAR_CENTRE_DP of room. */
    private float emojiBadgeRadius(RectF rect) {
        float[] v = visibleKeyBox(rect);
        float r = Math.min(5.0f * density, (v[3] - v[1]) * 0.11f);
        float floor = 2.5f * density, centre = BADGE_CLEAR_CENTRE_DP * density;
        while (r > floor && !badgeClear(emojiBadgeCenter(rect, r), rect.centerX(), rect.centerY(),
                centre, r * 1.2f + 1.5f * density)) {
            r -= 0.25f * density;
        }
        return Math.max(floor, r);
    }

    /** The room (a square this wide, in dp) the corner smiley leaves in the middle of its key. */
    private static final float BADGE_CLEAR_CENTRE_DP = 17f;
    /** The smallest the globe or a suggested emoji gets to make room for the corner mark. */
    private static final float MIN_CENTRE_MARK_DP = 14f;

    /** The biggest a mark centred on the key (the globe, a suggested emoji) may be, up to want,
     *  and still keep clear of the corner smiley: on a short key it shrinks only as needed. */
    private float sizeClearOfBadge(RectF rect, float want) {
        float badgeR = emojiBadgeRadius(rect);
        float[] b = emojiBadgeCenter(rect, badgeR);
        float clear = badgeR * 1.2f + 1.5f * density;   // the face is drawn 2.4 radii across
        float cx = rect.centerX(), cy = rect.centerY();
        float lo = 0f, hi = want;
        if (badgeClear(b, cx, cy, want, clear)) return want;
        for (int i = 0; i < 12; i++) {
            float g = (lo + hi) / 2f;
            if (badgeClear(b, cx, cy, g, clear)) lo = g; else hi = g;
        }
        // Never below MIN_CENTRE_MARK_DP: where even that leaves no room (a small round key), the
        // corner mark is left out instead (see cornerMarkFits).
        return Math.max(lo, Math.min(want, MIN_CENTRE_MARK_DP * density));
    }

    /** The size the key's middle mark asks for (the globe, a suggested emoji); 0 for the comma,
     *  which sits low and small and never reaches the corner. */
    private float centreMarkWant(KeyDef k) {
        if (k.type == KeyType.LANGUAGE) return 25f * density;
        if (k.type == KeyType.EMOJI && emojiKeySuggestion != null) return 15.5f * scaledDensity * 1.15f;
        return 0f;
    }

    /** The size the middle mark is drawn at: room left by the corner mark, or its full size
     *  where the corner mark is left out. */
    private float centreMarkSize(KeyDef k) {
        float want = centreMarkWant(k);
        return cornerMarkFits(k) ? sizeClearOfBadge(k.rect, want) : want;
    }

    /** False where the corner mark can't keep clear of the middle one (a small round key): it is
     *  then left out, as the key still opens the emoji list on a long-press. */
    private boolean cornerMarkFits(KeyDef k) {
        float want = centreMarkWant(k);
        if (want <= 0f) return true;
        float badgeR = emojiBadgeRadius(k.rect);
        return badgeClear(emojiBadgeCenter(k.rect, badgeR), k.rect.centerX(), k.rect.centerY(),
                sizeClearOfBadge(k.rect, want), badgeR * 1.2f + 1.5f * density);
    }

    /** True if a square of side g centred at (cx, cy) stays at least clear away from b. */
    private static boolean badgeClear(float[] b, float cx, float cy, float g, float clear) {
        float nx = Math.max(cx - g / 2f, Math.min(b[0], cx + g / 2f));
        float ny = Math.max(cy - g / 2f, Math.min(b[1], cy + g / 2f));
        return Math.hypot(b[0] - nx, b[1] - ny) >= clear;
    }

    /**
     * The delete key as an icon rather than the ⌫ character, which most phone fonts lack (the
     * fallback font's glyph looked different on every phone). Its size does not follow the
     * "letter size" slider, like Shift and Enter.
     */
    /** Shift and Backspace icons: 32dp on their wide keys, 30dp where the key is one letter wide. */
    private float iconSizeFor(KeyDef k) {
        float size = (k.weight <= 1f ? 30f : 32f) * density;
        // Where the keys are short (sideways, the number row) the icon shrinks with its key, as
        // the letters do, instead of filling it.
        if (k.rect.height() <= 0f) return size;
        neoKeyShape(k, iconKeyShape);
        size = Math.min(size, iconKeyShape.height() * MAX_ICON_TO_KEY_HEIGHT);
        return k.bottomRow || k.type == KeyType.KEYBOARD ? Math.min(size, iconKeyShape.width()) : size;
    }

    /** How far above its centre the Shift arrow reaches, as a share of the icon's size. */
    private static final float SHIFT_ARROW_HALF_HEIGHT = 0.33f;

    /** The tallest a key's icon may be, as a share of the key's visible height. */
    private static final float MAX_ICON_TO_KEY_HEIGHT = 0.75f;
    private final RectF iconKeyShape = new RectF();

    private void drawBackspaceIcon(Canvas canvas, RectF rect, float size) {
        msBackspace.draw(canvas, rect.centerX(), rect.centerY(), size, mainTextPaint.getColor(), false);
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

    /** The middle of the key as drawn (the Material styles leave more room above the bottom-row
     *  keys than below them), so a label or icon sits in the centre of what the eye sees. */
    private float keyBodyCenterY(KeyDef k) {
        float cy = k.rect.centerY();
        if (keyboardStyle == KeyboardPreferences.STYLE_GBOARD_MATERIAL
                || keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND) {
            boolean soft = keyboardStyle == KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND;
            cy += (materialTopInsetDp(shapeType(k), soft) - materialBottomInsetDp(shapeType(k), soft)) * density / 2f;
        }
        return cy;
    }

    /** The type a key is shaped as: the comma key in the emoji key's place sits in the bottom
     *  row, so it takes the bottom row's gaps (as the period key), not a letter key's. */
    private static KeyType shapeType(KeyDef k) {
        if (k.type == KeyType.KEYBOARD) return KeyType.SYMBOLS;
        return k.emojiHost || k.bottomRow ? KeyType.PERIOD : k.type;
    }

    private float materialTopInsetDp(KeyType type, boolean soft) {
        if (soft) return 4.0f;
        boolean letterRowKey = type == KeyType.CHAR || type == KeyType.SHIFT || type == KeyType.BACKSPACE
                || type == KeyType.SYMBOLS_PAGE;
        boolean bottomRowKey = type == KeyType.SYMBOLS || type == KeyType.EMOJI || type == KeyType.LANGUAGE
                || type == KeyType.SPACE || type == KeyType.PERIOD || type == KeyType.ENTER;

        if (letterRowKey || bottomRowKey) return 5.0f + wideRowGapInsetDp();
        return 4.0f;
    }

    private float materialBottomInsetDp(KeyType type, boolean soft) {
        if (soft) return 4.0f;
        boolean letterRowKey = type == KeyType.CHAR || type == KeyType.SHIFT || type == KeyType.BACKSPACE
                || type == KeyType.SYMBOLS_PAGE;
        return letterRowKey ? 5.0f + wideRowGapInsetDp() : 4.0f;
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
        final float gy = tabletKeyGapY + numericGapPx();
        switch (keyboardStyle) {
            case KeyboardPreferences.STYLE_GBOARD_MATERIAL:
                return new float[]{materialKeyInsetXDp(type) * density + gx, materialTopInsetDp(type, false) * density + gy, 9.5f * density};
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
            default:
                // BlackBerry frets: square keys with no inset, so corner marks (the ? on the
                // period key, the emoji face, letter hints) keep a little room from the lines.
                return new float[]{3.5f * density + gx, 4f * density + gy, 0f};
        }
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

        voicePulsePaint.setColor(voiceBarColor());
        voicePulsePaint.setAlpha((int) (255 * a));
        for (int i = 0; i < 6; i++) {
            boolean left = i < 3;
            int k = left ? 2 - i : i - 3; // 0 = closest to the mic
            float wobble = 0.6f + 0.4f * (float) Math.sin(t * VOICE_BAR_SPEED[i] + i * 1.7f);
            float target = Math.min(1f, lvl * wobble * 1.15f) * VOICE_BAR_ENVELOPE[i];
            voiceBarShown[i] += (target - voiceBarShown[i]) * 0.3f;
            float h = minH + (maxH - minH) * voiceBarShown[i];
            float x = left ? cx - firstOffset - k * gap : cx + firstOffset + k * gap;
            voiceBarRect.set(x - barW / 2f, cy - h / 2f, x + barW / 2f, cy + h / 2f);
            canvas.drawRoundRect(voiceBarRect, barW / 2f, barW / 2f, voicePulsePaint);
        }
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
        int color = voiceEmojiDisabled ? (toolbarIconColor & 0x00FFFFFF) | 0x66000000 : toolbarIconColor;
        msMic.draw(canvas, rect.centerX(), rect.centerY(), getStripIconSizePx(), color, false);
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
        // Gboard's four-square tools button; a shield while incognito mode is on.
        if (incognitoIcon) {
            // Same weight and size as the other toolbar icons.
            msIncognito.draw(canvas, rect.centerX(), rect.centerY(), getStripIconSizePx(), toolbarIconColor, false);
        } else {
            msMenu.draw(canvas, rect.centerX(), rect.centerY(), getStripIconSizePx(), toolbarIconColor, false);
        }
    }

    private boolean incognitoIcon;

    public void setIncognitoIcon(boolean on) {
        if (incognitoIcon == on) return;
        incognitoIcon = on;
        invalidate();
    }

    // Reused by the icon drawing below instead of a new Path/Paint on every frame.
    private final Path iconScratchPath = new Path();

    // Key icons from Google's Material Symbols (Rounded, Apache 2.0), kept as vector drawables
    // and tinted with the theme's colors when drawn. Weight 300, except Enter's icons (400).
    private final KeyIcon msShift = new KeyIcon(getContext(), R.drawable.ms_shift);
    private final KeyIcon msResizeReset = new KeyIcon(getContext(), R.drawable.ms_refresh_w400);
    private final KeyIcon msResizeGrip = new KeyIcon(getContext(), R.drawable.ms_height_w400);
    private final KeyIcon msResizeDone = new KeyIcon(getContext(), R.drawable.ms_check_w400);
    private final KeyIcon msBackspace = new KeyIcon(getContext(), R.drawable.ms_backspace);
    private final KeyIcon msEmoji = new KeyIcon(getContext(), R.drawable.ms_sentiment_satisfied);
    private final KeyIcon msLanguage = new KeyIcon(getContext(), R.drawable.ms_language);
    private final KeyIcon msEnter = new KeyIcon(getContext(), R.drawable.ms_enter_return);
    private final KeyIcon msSearch = new KeyIcon(getContext(), R.drawable.ms_enter_search);
    private final KeyIcon msCheck = new KeyIcon(getContext(), R.drawable.ms_enter_check);
    private final KeyIcon msArrowForward = new KeyIcon(getContext(), R.drawable.ms_enter_arrow_forward);
    private final KeyIcon msSend = new KeyIcon(getContext(), R.drawable.ms_enter_send);
    private final KeyIcon msMenu = new KeyIcon(getContext(), R.drawable.ms_widgets_fill1);
    private final KeyIcon msIncognito = new KeyIcon(getContext(), R.drawable.ms_verified_user_w400);
    private final KeyIcon msMic = new KeyIcon(getContext(), R.drawable.ms_mic_w400);
    private final KeyIcon msMicBig = new KeyIcon(getContext(), R.drawable.ms_mic);
    private final KeyIcon msKeyboard = new KeyIcon(getContext(), R.drawable.ms_keyboard);

    /** One vector icon, drawn centred and square at a given size, tinted only when its color changes. */
    private static final class KeyIcon {
        private final Drawable drawable;
        private int tint;
        private boolean tinted;

        KeyIcon(Context context, int resId) {
            Drawable d = context.getDrawable(resId);
            drawable = d != null ? d.mutate() : null;
        }

        void draw(Canvas canvas, float cx, float cy, float sizePx, int color, boolean mirror) {
            if (drawable == null) return;
            if (!tinted || tint != color) {
                drawable.setTint(color);
                tint = color;
                tinted = true;
            }
            int half = Math.round(sizePx / 2f);
            int x = Math.round(cx), y = Math.round(cy);
            drawable.setBounds(x - half, y - half, x + half, y + half);
            if (mirror) {
                int saved = canvas.save();
                canvas.scale(-1f, 1f, x, y);
                drawable.draw(canvas);
                canvas.restoreToCount(saved);
            } else {
                drawable.draw(canvas);
            }
        }
    }

    private void drawShiftKeyIcon(Canvas canvas, KeyDef key, float size) {
        RectF rect = key.rect;
        int prevColor = mainTextPaint.getColor();
        int color = (isCapsLock || isShift) ? shiftActiveAccentPaint.getColor() : prevColor;
        float iconY = rect.centerY() + 1f * density;
        msShift.draw(canvas, rect.centerX(), iconY, size, color, false);

        // The mark sits between the key's top and the arrow: where the key is short (sideways)
        // it moves up with the smaller arrow instead of touching it.
        neoKeyShape(key, iconKeyShape);
        float arrowTop = iconY - size * SHIFT_ARROW_HALF_HEIGHT;
        float markY = Math.min(rect.top + 8f * density, (iconKeyShape.top + arrowTop) / 2f);
        if (isCapsLock) {
            float lineHalfW = 9f * density;
            canvas.drawLine(rect.centerX() - lineHalfW, markY, rect.centerX() + lineHalfW, markY, shiftActiveAccentPaint);
        } else if (isShift) {
            float dotR = 2.2f * density;
            canvas.drawCircle(rect.centerX(), markY, dotR, shiftActiveAccentPaint);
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
                + '|' + System.identityHashCode(paint.getTypeface()) + '|' + paint.getLetterSpacing()
                + '|' + paint.getTextScaleX();
        String cached = ellipsizeCache.get(key);
        if (cached != null) return cached;
        String fitted = ellipsizeWordMeasured(text, maxWidth, paint);
        if (ellipsizeCache.size() > 200) ellipsizeCache.clear();
        ellipsizeCache.put(key, fitted);
        return fitted;
    }

    /** A word too long for its slot is narrowed, its height kept, as far as this. */
    private static final float MIN_BAR_WORD_SCALE_X = 0.8f;

    /** How narrow a word shows in its slot: 1 when it fits as it is. */
    private float barWordScaleX(String word, RectF slot, Paint paint) {
        return barWordScaleX(word, slot.width() - 10f * density, paint);
    }

    private float barWordScaleX(String word, float room, Paint paint) {
        if (ellipsizeWord(word, room, paint).equals(word)) return 1f;
        return Math.max(MIN_BAR_WORD_SCALE_X, room / paint.measureText(word));
    }

    /** A suggestion in its slot. An email address takes two lines, the name above its "@…". */
    private void drawBarWord(Canvas canvas, String word, RectF slot, float textY, Paint paint) {
        if (word == null || word.isEmpty()) return;
        float room = slot.width() - 10f * density;
        int at = word.indexOf('@');
        if (at <= 0 || !PredictionEngine.looksLikeEmail(word)) {
            drawFitted(canvas, word, room, slot.centerX(), textY, paint);
            return;
        }
        float size = paint.getTextSize();
        // Both lines together get smaller only where the bar is too low for them.
        float line = paint.descent() - paint.ascent(), lines = line * (1f + EMAIL_SECOND_LINE);
        float name = size * Math.min(1f, (slot.height() - 2f * density) / lines);
        float top = slot.centerY() - lines * name / size / 2f;
        paint.setTextSize(name);
        drawFitted(canvas, word.substring(0, at), room, slot.centerX(), top - paint.ascent(), paint);
        top += paint.descent() - paint.ascent();
        paint.setTextSize(name * EMAIL_SECOND_LINE);
        drawFitted(canvas, word.substring(at), room, slot.centerX(), top - paint.ascent(), paint);
        paint.setTextSize(size);
    }

    private static final float EMAIL_SECOND_LINE = 0.78f;

    /** Narrowed to fit if need be; what still doesn't fit at its narrowest ends in "…". */
    private void drawFitted(Canvas canvas, String text, float room, float centerX, float y, Paint paint) {
        float scaleX = barWordScaleX(text, room, paint);
        paint.setTextScaleX(scaleX);
        String shown = scaleX > MIN_BAR_WORD_SCALE_X ? text : ellipsizeWord(text, room, paint);
        canvas.drawText(shown, centerX, y, paint);
        paint.setTextScaleX(1f);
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

    private final android.graphics.Rect modeLabelBounds = new android.graphics.Rect();
    private final java.util.HashMap<String, Float> modeLabelScales = new java.util.HashMap<>();

    /** How much larger a mode key's label is drawn so its letters stand as tall as the English
     *  ?123 (at most 18sp of the 16, never smaller). Measured once per label. */
    private float modeLabelScale(String label) {
        Float cached = modeLabelScales.get(label);
        if (cached != null) return cached;
        android.graphics.Paint p = new android.graphics.Paint(mainTextPaint);
        p.setTextSize(100f);
        // A label with digits is matched on its digits alone (the question mark is taller than
        // Arabic digits and would hide how small they draw); any other label as a whole.
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < label.length(); i++) if (Character.isDigit(label.charAt(i))) digits.append(label.charAt(i));
        String ref = digits.length() > 0 ? "123" : "?123";
        String measured = digits.length() > 0 ? digits.toString() : label;
        p.getTextBounds(ref, 0, ref.length(), modeLabelBounds);
        float refH = modeLabelBounds.height();
        p.getTextBounds(measured, 0, measured.length(), modeLabelBounds);
        float h = modeLabelBounds.height();
        float scale = h > 0f && refH > 0f ? Math.max(1f, Math.min(18f / 16f, refH / h)) : 1f;
        modeLabelScales.put(label, scale);
        return scale;
    }

    private void drawLargeEnterIcon(Canvas canvas, RectF rect, float cy) {
        // One step larger than the other key icons, centred on the drawn key.
        int color = enterArrowPaint.getColor();
        float cx = rect.centerX();
        switch (enterActionId) {
            case android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH:
                msSearch.draw(canvas, cx, cy, 30f * density, color, false); return;
            case android.view.inputmethod.EditorInfo.IME_ACTION_GO:
            case android.view.inputmethod.EditorInfo.IME_ACTION_NEXT:
                msArrowForward.draw(canvas, cx, cy, 30f * density, color, isRtlScript()); return;
            case android.view.inputmethod.EditorInfo.IME_ACTION_DONE:
                msCheck.draw(canvas, cx, cy, 30f * density, color, false); return;
            case android.view.inputmethod.EditorInfo.IME_ACTION_SEND:
                msSend.draw(canvas, cx, cy, 28f * density, color, isRtlScript()); return;
            default:
                break;
        }
        msEnter.draw(canvas, cx, cy, 33f * density, color, false);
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
    // Swipe thresholds of the BlackBerry keyboard (its defaults): a quick swipe (dp per second)
    // needs less length than a slow one. Swipes are not taken within 190 ms of a typed letter.
    private static final float SWIPE_UP_FAST_DP = 30f, SWIPE_UP_FAST_SPEED = 425f;
    private static final float SWIPE_UP_SLOW_DP = 35f, SWIPE_UP_SLOW_SPEED = 200f;
    private static final float DELETE_FAST_DP = 40f, DELETE_FAST_SPEED = 525f;
    private static final float DELETE_SLOW_DP = 80f, DELETE_SLOW_SPEED = 200f;
    private static final long SWIPE_SUPPRESSION_MS = 190L;
    /** A word above the letters is typed when the swipe starts this near it (and below it). */
    private static final float KEY_WORD_REACH_DP = 70f;
    private VelocityTracker velocityTracker;
    private long lastLetterUpTime = 0L;

    /** Length (px) and speed (dp/s) along the swipe's direction against the quick and slow limits. */
    private boolean isSwipe(float lengthPx, float speed, float fastDp, float fastSpeed, float slowDp, float slowSpeed) {
        float len = lengthPx / density;
        return (len >= fastDp && speed >= fastSpeed) || (len >= slowDp && speed >= slowSpeed);
    }

    /** No second word above the letters within this time of the last one, as on the BlackBerry keyboard. */
    private static final long KEY_WORD_PICK_COOLDOWN_MS = 200L;
    private long lastKeyWordPickTime = -KEY_WORD_PICK_COOLDOWN_MS;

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
        // Each word's span on its key is measured once per keystroke.
        final java.util.HashMap<String, float[]> spans = new java.util.HashMap<>();
        keyWords.set(words, slots, prefix, fold, rows, (k1, w1, k2, w2) -> {
            if (Math.abs(k1.rect.top - k2.rect.top) >= gapY) return false;
            String s1 = w1 + '\u0000' + System.identityHashCode(k1), s2 = w2 + '\u0000' + System.identityHashCode(k2);
            float[] a = spans.get(s1), b = spans.get(s2);
            if (a == null) { a = keyWords.labelSpan(k1, w1, viewW, pad); spans.put(s1, a); }
            if (b == null) { b = keyWords.labelSpan(k2, w2, viewW, pad); spans.put(s2, b); }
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
        // The number row's touch area overlaps the letter row under it by the room taken away
        // there: a touch in that strip goes to the nearer row (split halfway).
        if (numberRowShown && rows.size() > 1 && !rows.get(0).isEmpty() && !rows.get(1).isEmpty()) {
            float overlapTop = rows.get(1).get(0).rect.top, overlapBottom = rows.get(0).get(0).rect.bottom;
            if (y >= overlapTop && y <= overlapBottom) {
                boolean upper = y < (overlapTop + overlapBottom) / 2f;
                List<KeyDef> near = upper ? rows.get(0) : rows.get(1);
                float probeY = upper ? overlapTop - 1f : overlapBottom + 1f;
                for (KeyDef k : near) {
                    if (k.rect.contains(x, probeY)) return k;
                }
            }
        }
        for (List<KeyDef> row : rows) {
            for (KeyDef k : row) {
                if (k.rect.contains(x, y)) return k;
            }
        }
        // As in LatinIME, the first and last key of a row reach out to the keyboard's edges, so a
        // touch in the side margin (or beside the indented asdf row) still types A or L.
        for (List<KeyDef> row : rows) {
            if (row.isEmpty()) continue;
            KeyDef first = row.get(0), last = row.get(row.size() - 1);
            if (y < first.rect.top || y >= first.rect.bottom) continue;
            if (x < first.rect.left) return first;
            if (x >= last.rect.right) return last;
        }
        // Stretched rows (the symbols pages filling the number row's room) leave wider gaps between
        // their keys: a touch there goes to the nearest row, as in LatinIME.
        if (!rows.isEmpty() && !rows.get(0).isEmpty() && !rows.get(rows.size() - 1).isEmpty()
                && y >= rows.get(0).get(0).rect.top && y < rows.get(rows.size() - 1).get(0).rect.bottom) {
            KeyDef best = null;
            float bestD = Float.MAX_VALUE;
            for (List<KeyDef> row : rows) {
                if (row.isEmpty()) continue;
                KeyDef first = row.get(0), last = row.get(row.size() - 1);
                float d = y < first.rect.top ? first.rect.top - y : y - first.rect.bottom;
                if (d < 0f || d >= bestD) continue;
                KeyDef hit = x < first.rect.left ? first : x >= last.rect.right ? last : null;
                if (hit == null) {
                    for (KeyDef k : row) {
                        if (x >= k.rect.left && x < k.rect.right) { hit = k; break; }
                    }
                }
                if (hit != null) { best = hit; bestD = d; }
            }
            if (best != null) return best;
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
        if (listenScreen && !isResizeDragMode) return onListenTouch(event);
        float x = event.getX();
        float y = event.getY();
        float sugBottom = getSuggestionBarHeight();
        // The finger's speed, for telling a swipe from a slipping tap (Android's own tracker).
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) velocityTracker.clear();
        velocityTracker.addMovement(event);
        // The bar's tools wait while a finger is down and for a moment after it lifts (see
        // showStripToolsWhenSettled), whatever the touch does: a tap, Backspace held, a swipe to delete.
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            fingerOnKeys = true;
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            fingerOnKeys = false;
            lastKeyUpUptime = SystemClock.uptimeMillis();
            if (toolbarIdleMode && !stripToolsShown) showStripToolsWhenSettled();
        }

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
                menuButtonPressed = false;
                micButtonPressed = false;
                stripToolPressed = -1;
                touchDownKey = null;
                visualPressedKey = null;
                heldKeys.clear();
                letGoOfPreviews();
                spaceCursorModeActive = false;
                handler.removeCallbacks(spaceCursorHoldRunnable);
                handler.removeCallbacks(spacePickerRunnable);

                // While resizing nothing on the keyboard responds: its layer takes the touches.
                if (isResizeDragMode) {
                    return true;
                }

                if (voiceEnabled && micButtonRect.contains(x, y)) {
                    if (voiceEmojiDisabled) return true;
                    micButtonPressed = true;
                    vibrateTap(false);
                    soundController.playKeyClick();
                    invalidate();
                    return true;
                }

                if (menuButtonRect.contains(x, y)) {
                    menuButtonPressed = true;
                    vibrateTap(false);
                    soundController.playKeyClick();
                    invalidate();
                    return true;
                }

                if (y <= sugBottom && stripToolsShowing()) {
                    stripToolPressed = stripToolAt(x, y);
                    if (stripToolPressed >= 0) {
                        suggestionTouchDownTime = SystemClock.uptimeMillis();
                        vibrateTap(false);
                        soundController.playKeyClick();
                        invalidate();
                        return true;
                    }
                }

                if (y <= sugBottom) {
                    touchDownSuggestionSlot = getClickedSuggestionSlot(x);
                    suggestionTouchDownTime = SystemClock.uptimeMillis();
                    handler.postDelayed(suggestionLongPressRunnable, prefs.getLongPressDelayMs());
                    return true;
                }

                touchDownKey = findKeyAt(x, y);
                if (touchDownKey != null) touchDownKey = smartTouch(touchDownKey, x);
                // Inside the system's gesture zone a held press never reaches us (the system
                // delivers press and release together), so a key's long-press can't happen there;
                // its tap still works, as on any other part of the key.
                // No emoji in a password or a number pad: the emoji key is greyed out and does nothing.
                if (touchDownKey != null && touchDownKey.type == KeyType.EMOJI && voiceEmojiDisabled) {
                    touchDownKey = null;
                }
                deleting = touchDownKey != null && touchDownKey.type == KeyType.BACKSPACE;
                if (touchDownKey != null) {
                    visualPressedKey = touchDownKey;
                    touchDownPreview = showTouched(touchDownKey);
                    invalidate();
                    // Vibration and click the moment the finger lands, like other keyboards;
                    // the letter itself is still typed when the finger lifts. Holding Backspace
                    // only clicks: the repeated deletes do not vibrate.
                    vibrateTap(false);
                    if (touchDownKey.type == KeyType.BACKSPACE) {
                        soundController.playBackspaceClick();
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
                            heldKeys.add(new HeldKey(event.getPointerId(newIndex), newKey, showTouched(newKey)));
                            vibrateTap(false);
                            if (newKey.type == KeyType.BACKSPACE) {
                                soundController.playBackspaceClick();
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
                    // It is still down: it keeps its pressed look until it lifts.
                    if (visualPressedKey == primaryKey) {
                        heldKeys.add(new HeldKey(activePointerId, primaryKey, touchDownPreview));
                    }
                    handleKeyTap(primaryKey);
                }

                touchDownKey = null;
                visualPressedKey = null;
                isDragging = false;
                spaceCursorModeActive = false;

                int secondaryIndex = event.getActionIndex();
                float sx = event.getX(secondaryIndex);
                float sy = event.getY(secondaryIndex);
                if (sy > sugBottom) {
                    KeyDef secondaryKey = findKeyAt(sx, sy);
                    if (secondaryKey != null) {
                        heldKeys.add(new HeldKey(event.getPointerId(secondaryIndex), secondaryKey, showTouched(secondaryKey)));
                        vibrateTap(false);
                        if (secondaryKey.type == KeyType.BACKSPACE) {
                            soundController.playBackspaceClick();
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
                // risk the same pointer-index mixup this is meant to avoid. Only its key's look goes.
                liftHeldKey(event.getPointerId(event.getActionIndex()));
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
                    if (hasSlidDuringLongPress || Math.abs(dxMove) > 8f * density || longPressPopupBoxRect.contains(x, y)) {
                        hasSlidDuringLongPress = true;
                        int newIdx = findLongPressOptionIndexAtX(x);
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
                    isDragging = true;
                    menuButtonPressed = false;
                    micButtonPressed = false;
                    stripToolPressed = -1;
                    handler.removeCallbacks(longPressRunnable);
                    handler.removeCallbacks(repeatBackspaceRunnable);
                    handler.removeCallbacks(suggestionLongPressRunnable);
                    if (visualPressedKey != null || activePreviewKey != null) {
                        visualPressedKey = null;
                        showPreview(null);
                        invalidate();
                    }
                }

                if (spaceCursorModeActive && listener != null) {
                    float cursorStepPx = 10f * density;
                    // Up and down a line take a longer move, so a sideways slide never changes line.
                    float lineStepPx = 28f * density;
                    // Direction lock, as on a touchpad: a mostly up-or-down move ignores the finger's
                    // sideways drift (at a line's edge a stray letter step would wrap the cursor to the
                    // next line), and only a clear sideways slide goes back to letter steps.
                    float dxLock = x - spaceCursorStepBaseX;
                    float dyLock = y - spaceCursorStepBaseY;
                    long moveTime = event.getEventTime();
                    long dt = moveTime - spaceCursorLastTime;
                    float ddx = x - spaceCursorLastX, ddy = y - spaceCursorLastY;
                    spaceCursorLastX = x;
                    spaceCursorLastY = y;
                    spaceCursorLastTime = moveTime;
                    if (spaceCursorVertical) {
                        if (Math.abs(dxLock) >= 3f * cursorStepPx && Math.abs(dxLock) > 2f * Math.abs(dyLock)) {
                            spaceCursorVertical = false;
                            spaceCursorAccX = Math.signum(dxLock) * cursorStepPx;
                            spaceCursorAccY = 0f;
                            ddx = 0f;
                            spaceCursorStepBaseX = x;
                            spaceCursorStepBaseY = y;
                        }
                    } else if (Math.abs(dyLock) >= 0.5f * lineStepPx && Math.abs(dyLock) > 2f * Math.abs(dxLock)) {
                        spaceCursorVertical = true;
                        spaceCursorAccY = dyLock;
                        spaceCursorAccX = 0f;
                        ddy = 0f;
                        spaceCursorStepBaseX = x;
                    }
                    if (!spaceCursorVertical) spaceCursorAccX += ddx * cursorSpeedMultiplier(ddx, dt);
                    else spaceCursorAccY += ddy * cursorSpeedMultiplier(ddy, dt);
                    while (!spaceCursorVertical && spaceCursorAccX >= cursorStepPx) {
                        spaceCursorMoves();
                        listener.onCursorStep(true);
                        spaceCursorAccX -= cursorStepPx;
                        spaceCursorStepBaseX = x;
                        spaceCursorStepBaseY = y;
                    }
                    while (!spaceCursorVertical && spaceCursorAccX <= -cursorStepPx) {
                        spaceCursorMoves();
                        listener.onCursorStep(false);
                        spaceCursorAccX += cursorStepPx;
                        spaceCursorStepBaseX = x;
                        spaceCursorStepBaseY = y;
                    }
                    while (spaceCursorVertical && spaceCursorAccY >= lineStepPx) {
                        spaceCursorMoves();
                        listener.onCursorLine(true);
                        spaceCursorAccY -= lineStepPx;
                        spaceCursorStepBaseY = y;
                        spaceCursorStepBaseX = x;
                    }
                    while (spaceCursorVertical && spaceCursorAccY <= -lineStepPx) {
                        spaceCursorMoves();
                        listener.onCursorLine(false);
                        spaceCursorAccY += lineStepPx;
                        spaceCursorStepBaseY = y;
                        spaceCursorStepBaseX = x;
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
                    heldKeys.clear();
                    letGoOfPreviews();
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

                // A touch the system cancelled (palm, system gesture, screenshot) is dropped:
                // it types nothing and runs no swipe, as in LatinIME.
                if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    isLongPressPopupVisible = false;
                    longPressAwaitingTap = false;
                    backspaceHeld = false;
                    spaceCursorModeActive = false;
                    touchDownKey = null;
                    visualPressedKey = null;
                    showPreview(null);
                    menuButtonPressed = false;
                    micButtonPressed = false;
                    stripToolPressed = -1;
                    touchDownSuggestionSlot = -1;
                    isDragging = false;
                    invalidate();
                    return true;
                }

                // Held a little long without moving the cursor, it is still a space.
                boolean cursorMoved = spaceCursorModeActive && spaceCursorStepped;
                spaceCursorModeActive = false;
                if (cursorMoved) {
                    touchDownKey = null;
                    visualPressedKey = null;
                    showPreview(null);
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
                        showPreview(null);
                        vibrateTap(false);
                        soundController.playKeyClick();
                        commitLongPressChoice(chosen);
                        invalidate();
                        return true;
                    } else {

                        longPressAwaitingTap = true;
                        touchDownKey = null;
                        visualPressedKey = null;
                        showPreview(null);
                        invalidate();
                        return true;
                    }
                }

                float dx = x - startX;
                float dy = y - startY;
                // Swipe speed in dp per second, and whether swipes count yet: as on the
                // BlackBerry keyboard, none within 190 ms of a typed letter (fast typing).
                // As on the BlackBerry keyboard, each axis takes the larger of the speed at the end
                // and the average over the whole swipe, so a swipe that stops before the finger
                // lifts still counts.
                velocityTracker.computeCurrentVelocity(1000);
                float vx = velocityTracker.getXVelocity() / density;
                float vy = velocityTracker.getYVelocity() / density;
                long swipeMs = event.getEventTime() - event.getDownTime();
                if (swipeMs > 0) {
                    float avgX = dx * 1000f / swipeMs / density;
                    float avgY = dy * 1000f / swipeMs / density;
                    if (Math.abs(avgX) > Math.abs(vx)) vx = avgX;
                    if (Math.abs(avgY) > Math.abs(vy)) vy = avgY;
                }
                boolean swipesAllowed = event.getDownTime() - lastLetterUpTime >= SWIPE_SUPPRESSION_MS;
                KeyDef key = touchDownKey;
                boolean wasMenuPressed = menuButtonPressed;
                boolean wasMicPressed = micButtonPressed;
                int wasToolPressed = stripToolPressed;

                touchDownKey = null;
                visualPressedKey = null;
                letGoOfPreviews();
                menuButtonPressed = false;
                micButtonPressed = false;
                stripToolPressed = -1;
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
                    if (listener != null) listener.onMenuButton();
                    return true;
                }

                if (wasToolPressed >= 0) {
                    if (event.getActionMasked() == MotionEvent.ACTION_UP && stripToolsShowing()
                            && stripToolAt(x, y) == wasToolPressed && listener != null) {
                        listener.onStripTool(stripTools.get(wasToolPressed));
                    }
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
                    float spaceSwipeThreshold = 28f * density;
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

                boolean swipeUp = swipesAllowed && Math.abs(dy) > Math.abs(dx)
                        && isSwipe(-dy, -vy, SWIPE_UP_FAST_DP, SWIPE_UP_FAST_SPEED, SWIPE_UP_SLOW_DP, SWIPE_UP_SLOW_SPEED);
                if (swipeUp && !keyWords.isEmpty()) {
                    // Words above the letters, as on the BlackBerry keyboard: a swipe up types the
                    // word nearest to where it started, among those above that point, within 70dp.
                    KeyDef wordKey = keyWords.nearestAbove(startX, startY, KEY_WORD_REACH_DP * density,
                            getWidth(), 3f * density);
                    long now = SystemClock.uptimeMillis();
                    if (wordKey != null && now - lastKeyWordPickTime >= KEY_WORD_PICK_COOLDOWN_MS) {
                        lastKeyWordPickTime = now;
                        int idx = keyWords.indexFor(wordKey);
                        vibrateTap(false);
                        soundController.playSwipeUpSound();
                        // The same fly-out as a word picked from the suggestion bar, from its key.
                        launchWordFromKey(keyWords.wordFor(wordKey), wordKey);
                        keyWords.clear();
                        if (listener != null) listener.onKeyWordFlick(idx);
                    }
                    return true;
                }
                if (swipeUp) {
                    int zone = getHorizontalSuggestionZone(startX);
                    vibrateTap(false);
                    if (!(middleBlocked && zone == 1)) {
                        if (hasSuggestionInSlot(zone)) soundController.playSwipeUpSound();
                        launchWordOutsideKeyboard(zone);
                    }
                    if (listener != null) listener.onSwipeUpSuggestion(zone);
                    return true;
                }

                // Swipe down, as on the BlackBerry keyboard: the same length and speed as a swipe up.
                boolean swipeDown = swipesAllowed && Math.abs(dy) > Math.abs(dx)
                        && isSwipe(dy, vy, SWIPE_UP_FAST_DP, SWIPE_UP_FAST_SPEED, SWIPE_UP_SLOW_DP, SWIPE_UP_SLOW_SPEED);
                if (prefs.isSwipeDownSymbolsEnabled() && swipeDown) {
                    // Same switch the ?123 / ABC key makes, so it behaves identically for every
                    // language (each language has its own symbols layout) and swiping down again
                    // on the symbols layout returns to the letters.
                    vibrateTap(false);
                    soundController.playSwipeUpSound();
                    // Letters -> symbols -> second symbols page -> letters.
                    if (!isSymbols) { isSymbols = true; symbolsPage2 = false; }
                    else if (!symbolsPage2) symbolsPage2 = true;
                    else isSymbols = false;
                    rebuildKeys();
                    return true;
                }
                if (prefs.isSwipeDownCopyPasteEnabled() && swipeDown) {
                    boolean done = listener != null && listener.onSwipeDownCopyPaste();
                    if (done) {
                        vibrateTap(true);
                        soundController.playSwipeDeleteSound();
                    }
                    return true;
                }

                float swipeLeftThreshold = 75f * density;
                // Swipe to delete, as on the BlackBerry keyboard: a quick swipe needs less length
                // than a slow one, and a thumb's natural arc counts while it goes more sideways
                // than up or down.
                float deleteSign = prefs.getSwipeDeleteDirection() == 1 ? -1f : 1f;
                boolean deleteSwipe = swipesAllowed && Math.abs(dx) > Math.abs(dy)
                        && isSwipe(deleteSign * dx, deleteSign * vx, DELETE_FAST_DP, DELETE_FAST_SPEED, DELETE_SLOW_DP, DELETE_SLOW_SPEED);
                if (prefs.isSwipeDeleteWordEnabled() && deleteSwipe) {
                    boolean deleted = listener != null && listener.onSwipeLeftDeleteWord();
                    if (deleted) {
                        startDeleteTagAnimation(startX, startY, dx);
                        vibrateTap(true);
                        soundController.playSwipeDeleteSound();
                    }
                    return true;
                }

                boolean selectAllDirOk = (prefs.getSwipeDeleteDirection() == 1) ? (dx > swipeLeftThreshold) : (dx < -swipeLeftThreshold);
                if (prefs.isSwipeSelectAllEnabled() && selectAllDirOk && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    boolean selected = listener != null && listener.onSwipeSelectAll();
                    if (selected) {
                        vibrateTap(true);
                        soundController.playSwipeDeleteSound();
                    }
                    return true;
                }

                if (key != null) {
                    // Feedback was already given when the finger landed.
                    // The letter goes to the app at once, without waiting for the next frame.
                    lastLetterUpTime = event.getEventTime();
                    tapPoint = new float[]{startX, startY};
                    handleKeyTap(key);
                    tapPoint = null;
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    /** This finger lifted while others are down. */
    private void liftHeldKey(int pointerId) {
        for (int i = heldKeys.size() - 1; i >= 0; i--) {
            HeldKey h = heldKeys.get(i);
            if (h.pointerId != pointerId) continue;
            heldKeys.remove(i);
            // The preview may have gone on to another finger's key since.
            boolean reused = false;
            for (HeldKey other : heldKeys) reused |= other.preview == h.preview;
            if (h.preview != null && !reused) h.preview.letGo();
            invalidate();
        }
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
