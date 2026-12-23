package com.bbgboard.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

public class ModernIconView extends View {

    public static final int ICON_BACK_KEYBOARD = 1;
    public static final int ICON_RESIZE_HEIGHT = 2;
    public static final int ICON_SETTINGS_GEAR = 3;
    public static final int ICON_THEME_PALETTE = 4;
    public static final int ICON_GLOBE_LANG = 5;
    public static final int ICON_SLIDERS_PREFS = 6;
    public static final int ICON_TEXT_CORRECTION = 7;
    public static final int ICON_GESTURE_SWIPE = 8;
    public static final int ICON_SOUND_WAVE = 9;
    public static final int ICON_EMOJI_SMILE = 10;
    public static final int ICON_CLIPBOARD_PAD = 11;
    public static final int ICON_DICTIONARY_BOOK = 12;
    public static final int ICON_BACK_ARROW = 13;
    public static final int ICON_PIN = 14;
    public static final int ICON_CLOSE = 15;
    public static final int ICON_FORWARD_ARROW = 16;
    public static final int ICON_BACKSPACE = 17;
    public static final int ICON_PUSHPIN = 18;
    public static final int ICON_TRASH = 19;
    public static final int ICON_MIC = 20;
    public static final int ICON_CLOCK_RECENT = 21;
    public static final int ICON_HEART = 22;
    public static final int ICON_CRESCENT_MOON = 23;
    public static final int ICON_PAW_PRINT = 24;
    public static final int ICON_CUP_DRINK = 25;
    public static final int ICON_CAR = 26;
    public static final int ICON_WARNING_SIGN = 27;
    public static final int ICON_SUN = 28;
    public static final int ICON_REFRESH_UPDATE = 29;
    public static final int ICON_MESSAGE_TEXT = 30;
    public static final int ICON_CHECK_CIRCLE = 31;
    public static final int ICON_SEARCH = 32;
    public static final int ICON_STATS = 33;
    public static final int ICON_BACKUP = 34;
    public static final int ICON_POWER = 35;
    public static final int ICON_SWITCH = 36;
    public static final int ICON_SHIELD_CHECK = 37;
    public static final int ICON_BOLT = 38;
    public static final int ICON_SPARKLE = 39;
    public static final int ICON_PALETTE_BRUSH = 40;
    public static final int ICON_HAND_SWIPE = 41;
    public static final int ICON_ONE_HAND = 42;
    public static final int ICON_EXPAND_CORNERS = 43;
    public static final int ICON_SHARE = 44;
    public static final int ICON_INFO = 45;
    public static final int ICON_KEYBOARD_CHECK = 46;
    public static final int ICON_CODE = 47;
    public static final int ICON_COLLAPSE_CORNERS = 48;
    public static final int ICON_TEXT_CURSOR = 49;
    public static final int ICON_HEART_OUTLINE = 50;
    public static final int ICON_EDIT_PENCIL = 51;
    public static final int ICON_CHECK = 52;
    public static final int ICON_GIF_BOX = 53;
    public static final int ICON_STICKER = 54;
    public static final int ICON_STAR = 55;
    public static final int ICON_CALL = 56;
    public static final int ICON_MAIL = 57;
    public static final int ICON_ADD = 58;
    public static final int ICON_TRANSLATE = 59;
    public static final int ICON_SWAP = 60;

    private boolean filled = false;
    private boolean bold = false;
    private float iconScale = 1f;
    private boolean pillBackground = false;
    /** Corner radius of the background in px; negative keeps the pill or default corners. */
    private float bgCornerRadiusPx = -1f;

    public void setBackgroundCornerRadius(float radiusPx) {
        this.bgCornerRadiusPx = radiusPx;
        invalidate();
    }

    public void setPillBackground(boolean pill) {
        this.pillBackground = pill;
        invalidate();
    }

    /** Icon size as a share of the view. The stroke width is part of each icon's art now, so strokeDp is not used. */
    public void setStyle(float scale, float strokeDp) {
        this.iconScale = scale;
        invalidate();
    }

    /** Weight 400 art, as in Gboard's toolbar, for the icons that have it. */
    public void setBold(boolean bold) {
        this.bold = bold;
        invalidate();
    }

    public void setFilled(boolean filled) {
        this.filled = filled;
        invalidate();
    }

    public void setIconType(int type) {
        this.iconType = type;
        invalidate();
    }

    private int iconType;
    private int iconColor;
    private int bgCircleColor;
    private final float density;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Drawable drawable;
    private int drawableRes = 0;
    private int drawableTint;
    private boolean tinted;

    public ModernIconView(Context context, int iconType, int iconColor, int bgCircleColor) {
        super(context);
        this.iconType = iconType;
        this.iconColor = iconColor;
        this.bgCircleColor = bgCircleColor;
        this.density = context.getResources().getDisplayMetrics().density;

        bgPaint.setColor(bgCircleColor);
        bgPaint.setStyle(Paint.Style.FILL);
    }

    public void setColors(int newIconColor, int newBgColor) {
        this.iconColor = newIconColor;
        this.bgCircleColor = newBgColor;
        bgPaint.setColor(newBgColor);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) * 0.36f * iconScale;

        if (bgCircleColor != Color.TRANSPARENT) {
            RectF bgRect = new RectF(2f * density, 2f * density, w - 2f * density, h - 2f * density);
            float radius = bgCornerRadiusPx >= 0f ? bgCornerRadiusPx
                    : pillBackground ? bgRect.height() / 2f : 10f * density;
            canvas.drawRoundRect(bgRect, radius, radius, bgPaint);
        }

        Drawable icon = iconDrawable();
        if (icon == null) return;
        // Material Symbols art fills about 5/6 of its square, so this box keeps the visible
        // shape about as wide as the 2r the views around it were laid out for.
        int half = Math.round(r * 1.15f);
        int x = Math.round(cx), y = Math.round(cy);
        icon.setBounds(x - half, y - half, x + half, y + half);
        if (iconOffsetX != 0f || iconRotation != 0f) {
            canvas.save();
            canvas.translate(iconOffsetX, 0f);
            canvas.rotate(iconRotation, cx, cy);
            icon.draw(canvas);
            canvas.restore();
        } else {
            icon.draw(canvas);
        }
    }

    private float iconOffsetX = 0f, iconRotation = 0f;

    /** Moves and turns only the icon (not the background), e.g. to roll it into place. */
    public void setIconRoll(float offsetX, float degrees) {
        iconOffsetX = offsetX;
        iconRotation = degrees;
        invalidate();
    }

    /** The icon's vector drawable, loaded again only when the type, fill or color changed. */
    private Drawable iconDrawable() {
        int res = bold ? iconResBold(iconType) : iconRes(iconType, filled);
        if (res != drawableRes) {
            Drawable d = res != 0 ? getContext().getDrawable(res) : null;
            drawable = d != null ? d.mutate() : null;
            drawableRes = res;
            drawableTint = 0;
            tinted = false;
        }
        if (drawable != null && (!tinted || drawableTint != iconColor)) {
            drawable.setTint(iconColor);
            drawableTint = iconColor;
            tinted = true;
        }
        return drawable;
    }

    /** Google's Material Symbols (Rounded, Apache 2.0) for each icon type. */
    /** The toolbar's icons at weight 400, a little bolder than the rest of the keyboard's. */
    static int iconResBold(int type) {
        switch (type) {
            case ICON_SETTINGS_GEAR: return R.drawable.ms_settings_fill1_w400;
            case ICON_EMOJI_SMILE: return R.drawable.ms_sentiment_satisfied_w400;
            case ICON_CLIPBOARD_PAD: return R.drawable.ms_content_paste_w400;
            case ICON_ONE_HAND: return R.drawable.ms_mobile_hand_w400;
            case ICON_RESIZE_HEIGHT: return R.drawable.ms_height_w400;
            case ICON_THEME_PALETTE: return R.drawable.ms_palette_w400;
            case ICON_PALETTE_BRUSH: return R.drawable.ms_format_paint_w400;
            case ICON_GLOBE_LANG: return R.drawable.ms_language_w400;
            case ICON_TEXT_CURSOR: return R.drawable.ms_text_select_start_w400;
            case ICON_GIF_BOX: return R.drawable.ms_gif_box_w400;
            case ICON_STICKER: return R.drawable.ms_sticker_w400;
            case ICON_SLIDERS_PREFS: return R.drawable.ms_page_info_w400;
            case ICON_BOLT: return R.drawable.ms_bolt_w400;
            case ICON_CLOSE: return R.drawable.ms_close_w400;
            case ICON_EDIT_PENCIL: return R.drawable.ms_edit_w400;
            case ICON_CHECK: return R.drawable.ms_enter_check;
            case ICON_MIC: return R.drawable.ms_mic_w400;
            case ICON_SHIELD_CHECK: return R.drawable.ms_verified_user_w400;
            case ICON_SHARE: return R.drawable.ms_share_w400;
            case ICON_TRANSLATE: return R.drawable.ms_translate_w400;
            case ICON_SWAP: return R.drawable.ms_swap_horiz_w400;
            default: return iconRes(type, false);
        }
    }

    static int iconRes(int type, boolean filled) {
        switch (type) {
            case ICON_BACK_KEYBOARD: return R.drawable.ms_keyboard;
            case ICON_RESIZE_HEIGHT: return R.drawable.ms_height;
            case ICON_SETTINGS_GEAR: return R.drawable.ms_settings_fill1;
            case ICON_THEME_PALETTE: return R.drawable.ms_palette;
            case ICON_GLOBE_LANG: return R.drawable.ms_language;
            case ICON_SLIDERS_PREFS: return R.drawable.ms_page_info;
            case ICON_TEXT_CORRECTION: return R.drawable.ms_spellcheck;
            case ICON_GESTURE_SWIPE: return R.drawable.ms_gesture;
            case ICON_SOUND_WAVE: return R.drawable.ms_graphic_eq;
            case ICON_EMOJI_SMILE: return R.drawable.ms_sentiment_satisfied;
            case ICON_CLIPBOARD_PAD: return R.drawable.ms_content_paste;
            case ICON_DICTIONARY_BOOK: return R.drawable.ms_menu_book;
            case ICON_BACK_ARROW: return R.drawable.ms_arrow_back;
            case ICON_PIN:
            case ICON_PUSHPIN: return R.drawable.ms_push_pin;
            case ICON_CLOSE: return R.drawable.ms_close;
            case ICON_FORWARD_ARROW: return R.drawable.ms_arrow_forward;
            case ICON_BACKSPACE: return R.drawable.ms_backspace;
            case ICON_TRASH: return R.drawable.ms_delete;
            case ICON_MIC: return R.drawable.ms_mic;
            case ICON_CLOCK_RECENT: return R.drawable.ms_schedule;
            case ICON_HEART: return R.drawable.ms_favorite_fill1;
            case ICON_HEART_OUTLINE: return R.drawable.ms_favorite;
            // Outline-only in light mode, solid in dark mode.
            case ICON_CRESCENT_MOON: return filled ? R.drawable.ms_bedtime_fill1 : R.drawable.ms_bedtime;
            case ICON_PAW_PRINT: return R.drawable.ms_pets;
            case ICON_CUP_DRINK: return R.drawable.ms_local_cafe;
            case ICON_CAR: return R.drawable.ms_directions_car;
            case ICON_WARNING_SIGN: return R.drawable.ms_warning;
            case ICON_SUN: return R.drawable.ms_light_mode;
            case ICON_REFRESH_UPDATE: return R.drawable.ms_refresh;
            case ICON_MESSAGE_TEXT: return R.drawable.ms_chat;
            case ICON_CHECK_CIRCLE: return R.drawable.ms_check_circle;
            case ICON_SEARCH: return R.drawable.ms_search;
            case ICON_STATS: return R.drawable.ms_bar_chart;
            case ICON_BACKUP: return R.drawable.ms_backup;
            case ICON_POWER: return R.drawable.ms_power_settings_new;
            case ICON_SWITCH: return R.drawable.ms_swap_horiz;
            case ICON_SHIELD_CHECK: return R.drawable.ms_verified_user;
            case ICON_KEYBOARD_CHECK: return R.drawable.ms_keyboard;
            case ICON_CODE: return R.drawable.ms_code;
            case ICON_BOLT: return R.drawable.ms_bolt;
            case ICON_SPARKLE: return R.drawable.ms_auto_awesome;
            case ICON_PALETTE_BRUSH: return R.drawable.ms_format_paint;
            case ICON_HAND_SWIPE: return R.drawable.ms_swipe;
            case ICON_ONE_HAND: return R.drawable.ms_mobile_hand;
            case ICON_EXPAND_CORNERS: return R.drawable.ms_open_in_full;
            case ICON_COLLAPSE_CORNERS: return R.drawable.ms_close_fullscreen;
            case ICON_SHARE: return R.drawable.ms_share;
            case ICON_INFO: return R.drawable.ms_info;
            case ICON_TEXT_CURSOR: return R.drawable.ms_text_select_start;
            case ICON_EDIT_PENCIL: return R.drawable.ms_edit;
            case ICON_CHECK: return R.drawable.ms_check;
            case ICON_GIF_BOX: return R.drawable.ms_gif_box;
            case ICON_STICKER: return R.drawable.ms_sticker;
            case ICON_STAR: return R.drawable.ms_star;
            case ICON_CALL: return R.drawable.ms_call;
            case ICON_MAIL: return R.drawable.ms_mail;
            case ICON_ADD: return R.drawable.ms_add;
            case ICON_TRANSLATE: return R.drawable.ms_translate_w400;
            case ICON_SWAP: return R.drawable.ms_swap_horiz_w400;
            default: return 0;
        }
    }
}
