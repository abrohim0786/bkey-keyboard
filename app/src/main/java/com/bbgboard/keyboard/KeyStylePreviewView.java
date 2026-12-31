package com.bbgboard.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

final class KeyStylePreviewView extends View {
    private final int style;
    private final int shell, keyBg, special, shadow, divider, outline, label;
    private final int enterColor;
    private final boolean light;
    private final boolean gradient;
    private final boolean rgbLed;
    private final int rgbPalette;
    private final int rgbSingleColor;
    private final boolean neo;
    private final boolean silver;
    private final float d;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final RectF r2 = new RectF();
    private android.graphics.LinearGradient rgbShader;
    private float rgbShaderW = -1f;

    KeyStylePreviewView(Context c, int style, int themeMode, int enterColor) {
        this(c, style, themeMode, enterColor, KeyboardPreferences.RGB_PALETTE_RAINBOW,
                KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR);
    }

    KeyStylePreviewView(Context c, int style, int themeMode, int enterColor, int rgbPalette) {
        this(c, style, themeMode, enterColor, rgbPalette, KeyboardPreferences.DEFAULT_RGB_SINGLE_COLOR);
    }

    KeyStylePreviewView(Context c, int style, int themeMode, int enterColor, int rgbPalette, int rgbSingleColor) {
        super(c);
        this.style = style;
        this.gradient = themeMode == KeyboardPreferences.THEME_GRADIENT;
        this.rgbLed = themeMode == KeyboardPreferences.THEME_NEO_RGB_LED;
        this.rgbPalette = rgbPalette;
        this.rgbSingleColor = rgbSingleColor;
        this.neo = themeMode == KeyboardPreferences.THEME_NEO;
        this.silver = themeMode == KeyboardPreferences.THEME_SILVER;
        boolean night = KeyboardPreferences.isNight(c);
        this.enterColor = enterColor == 0 && gradient ? BlackBerryKeyboardView.GRADIENT_ENTER
                : enterColor == 0 && rgbLed ? BlackBerryKeyboardView.NEO_RGB_ENTER
                : enterColor == 0 && themeMode == KeyboardPreferences.THEME_NEO ? BlackBerryKeyboardView.NEO_COLOR
                : enterColor == 0 && themeMode == KeyboardPreferences.THEME_DYNAMIC
                        ? DynamicTheme.colors(c, night)[DynamicTheme.ENTER] : enterColor;
        this.d = c.getResources().getDisplayMetrics().density;
        light = themeMode == KeyboardPreferences.THEME_GBOARD_WHITE || silver
                || (themeMode == KeyboardPreferences.THEME_DYNAMIC && !night);
        if (rgbLed) {
            shell = BlackBerryKeyboardView.NEO_RGB_SHELL;
            keyBg = BlackBerryKeyboardView.NEO_RGB_KEY_BG;
            special = BlackBerryKeyboardView.NEO_RGB_SPECIAL_BG;
            shadow = 0xFF040509; divider = 0xFF20253A; outline = 0xFF2D3652; label = 0xFFF8FAFC;
        } else if (themeMode == KeyboardPreferences.THEME_DYNAMIC) {
            int[] dc = DynamicTheme.colors(c, night);
            shell = dc[DynamicTheme.SHELL]; keyBg = dc[DynamicTheme.KEY]; special = dc[DynamicTheme.SPECIAL];
            shadow = dc[DynamicTheme.SHADOW]; divider = dc[DynamicTheme.LINE]; outline = dc[DynamicTheme.OUTLINE];
            label = dc[DynamicTheme.LABEL];
        } else if (themeMode == KeyboardPreferences.THEME_NEO) {
            // Dark navy keys with the neon blue rim as their outline.
            shell = BlackBerryKeyboardView.NEO_SHELL; keyBg = BlackBerryKeyboardView.NEO_KEY_BG; special = col("#0E111D");
            shadow = col("#040508"); divider = col("#181D2E"); outline = BlackBerryKeyboardView.NEO_COLOR; label = Color.WHITE;
        } else if (gradient) {
            // See-through keys over the navy-to-plum background, a little stronger for this small tile.
            shell = BlackBerryKeyboardView.GRADIENT_MID; keyBg = 0x33FFFFFF; special = 0x1FFFFFFF;
            shadow = 0x00000000; divider = 0x2EFFFFFF; outline = 0x80FFFFFF; label = Color.WHITE;
        } else if (light) {
            shell = col(silver ? "#EAEEF3" : "#E7EBF0"); keyBg = col(silver ? "#FAFBFC" : "#F7F8FA"); special = col(silver ? "#DCE2EA" : "#D8DEE7");
            shadow = col("#C5CDD8"); divider = col("#DCE2EA"); outline = col("#94A3B8"); label = col("#1E293B");
        } else if (themeMode == KeyboardPreferences.THEME_MIDNIGHT_SLATE) {
            // Lighter than the real keyboard so the navy shows in this small tile.
            shell = col("#1B2747"); keyBg = col("#33446E"); special = col("#28365A");
            shadow = col("#111A30"); divider = col("#2A3858"); outline = col("#475569"); label = Color.WHITE;
        } else if (themeMode == KeyboardPreferences.THEME_FOREST_GREEN) {
            // Lighter than the real keyboard so the green shows in this small tile.
            shell = col("#17301F"); keyBg = col("#2F5340"); special = col("#23402F");
            shadow = col("#0F2016"); divider = col("#26442F"); outline = col("#3F6B52"); label = Color.WHITE;
        } else {
            // Deliberately lighter (#3B3B3B/#2D2D2D) than the real keyboard's Matte black
            // (#313131/#232323, see BlackBerryKeyboardView.applyThemeColors): this small preview
            // tile needs stronger contrast so the key shapes stay legible at this size, even
            // though the real keyboard keeps its original, truer-to-black colors.
            shell = col("#111111"); keyBg = col("#3B3B3B"); special = col("#2D2D2D");
            shadow = col("#090909"); divider = col("#363636"); outline = col("#525B6C"); label = Color.WHITE;
        }
    }

    private static int col(String h) { return Color.parseColor(h); }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        if (w <= 0f || h <= 0f) return;
        if (rgbLed && (rgbShader == null || rgbShaderW != w)) {
            rgbShaderW = w;
            rgbShader = new android.graphics.LinearGradient(0, 0, w, 0,
                    BlackBerryKeyboardView.paletteColorsFor(rgbPalette, rgbSingleColor), null,
                    android.graphics.Shader.TileMode.CLAMP);
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setAlpha(255);
        p.setColor(shell);
        if (gradient || silver) {
            int[] colors = silver
                    ? new int[]{BlackBerryKeyboardView.SILVER_TOP, BlackBerryKeyboardView.SILVER_MID, BlackBerryKeyboardView.SILVER_BOTTOM}
                    : new int[]{BlackBerryKeyboardView.GRADIENT_TOP, BlackBerryKeyboardView.GRADIENT_MID, BlackBerryKeyboardView.GRADIENT_BOTTOM};
            p.setShader(new android.graphics.LinearGradient(0, 0, 0, h, colors, null, android.graphics.Shader.TileMode.CLAMP));
        }
        canvas.drawRoundRect(0, 0, w, h, 14 * d, 14 * d, p);
        p.setShader(null);
        if (rgbLed) {
            p.setShader(rgbShader);
            p.setAlpha(18);
            canvas.drawRoundRect(0, 0, w, h, 14 * d, 14 * d, p);
            p.setShader(null);
            p.setAlpha(255);
        }

        float pad = 7 * d, gap = 0;
        // The bkey shape has no gaps between keys, so it fills the tile edge to edge; pull it in
        // a little so it sits at the same distance from the edges as the other shapes.
        float padX = pad, padY = pad;
        if (style == KeyboardPreferences.STYLE_BLACKBERRY_FRETS) { padX = 9.5f * d; padY = 10f * d; }
        float kw = (w - 2 * padX) / 2f, kh = (h - 2 * padY) * 0.52f;

        cell(canvas, padX, padY, kw, kh, false, "A");
        cell(canvas, padX + kw, padY, kw, kh, false, "B");

        cell(canvas, padX, padY + kh, w - 2 * padX, h - 2 * padY - kh, true, "↵");
    }

    private void cell(Canvas c, float x, float y, float cw, float ch, boolean isSpecial, String txt) {
        float s = 0.8f;
        int fill = isSpecial ? (enterColor != 0 ? enterColor : special) : keyBg;
        RectF raw = r2; raw.set(x, y, x + cw, y + ch);
        float ix, iy, radius = 0f;
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setAlpha(255);
        switch (style) {
            case KeyboardPreferences.STYLE_GBOARD_ROUNDED: {
                ix = 2.6f * d * s; iy = 3.6f * d * s; radius = 6.5f * d * s;
                inset(raw, ix, iy);
                p.setColor(shadow); c.drawRoundRect(r.left, r.top + 1.5f * d * s, r.right, r.bottom + 1.5f * d * s, radius, radius, p);
                p.setColor(fill); c.drawRoundRect(r, radius, radius, p); break;
            }
            case KeyboardPreferences.STYLE_MODERN_PILL: {
                inset(raw, 3.2f * d * s, 4.5f * d * s); radius = 14f * d * s;
                p.setColor(fill); c.drawRoundRect(r, radius, radius, p); break;
            }
            case KeyboardPreferences.STYLE_M3_BELKA_ROUNDED: {
                inset(raw, 2.8f * d * s, 3.4f * d * s);
                radius = isSpecial ? r.height() / 2f : 15f * d * s;
                p.setColor(fill); c.drawRoundRect(r, radius, radius, p); break;
            }
            case KeyboardPreferences.STYLE_GBOARD_MATERIAL: {
                inset(raw, 3f * d * s, 4f * d * s);
                radius = isSpecial ? r.height() / 2f : 9.5f * d * s;
                p.setColor(fill); c.drawRoundRect(r, radius, radius, p); break;
            }
            case KeyboardPreferences.STYLE_GBOARD_BORDERLESS: {
                inset(raw, 3f * d * s, 4.5f * d * s);
                radius = isSpecial ? r.height() / 2f : 11f * d * s;
                if (isSpecial) { p.setColor(fill); c.drawRoundRect(r, radius, radius, p); }
                break;
            }
            case KeyboardPreferences.STYLE_OUTLINED: {
                inset(raw, 3.2f * d * s, 4.2f * d * s); radius = 11f * d * s;
                if (isSpecial) { p.setColor(fill); c.drawRoundRect(r, radius, radius, p); }
                // Silver: a see-through white face on the letter keys, as on the keyboard.
                else if (silver) { p.setColor(fill); p.setAlpha(150); c.drawRoundRect(r, radius, radius, p); p.setAlpha(255); }
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, 1.3f * d * s)); p.setColor(outline); p.setAlpha(190);
                c.drawRoundRect(r, radius, radius, p); p.setAlpha(255); break;
            }
            case KeyboardPreferences.STYLE_KEYCAP_3D: {
                float edge = 3.4f * d * s;
                r.set(raw.left + 2.8f * d * s, raw.top + 3.2f * d * s, raw.right - 2.8f * d * s, raw.bottom - 3.4f * d * s - edge);
                radius = 7.5f * d * s;
                p.setColor(shadow); c.drawRoundRect(r.left, r.top + edge, r.right, r.bottom + edge, radius, radius, p);
                p.setColor(fill); c.drawRoundRect(r, radius, radius, p); break;
            }
            case KeyboardPreferences.STYLE_SOFT_RAISED: {
                inset(raw, 2.6f * d * s, 3.6f * d * s); radius = 12f * d * s;
                p.setColor(shadow); c.drawRoundRect(r.left, r.top + 1.6f * d * s, r.right, r.bottom + 1.6f * d * s, radius, radius, p);
                p.setColor(fill); c.drawRoundRect(r, radius, radius, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, d * s)); p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(Color.WHITE); p.setAlpha(light ? 230 : 70);
                c.drawLine(r.left + radius * 0.7f, r.top + d * s, r.right - radius * 0.7f, r.top + d * s, p); p.setAlpha(255); break;
            }
            case KeyboardPreferences.STYLE_CIRCLES: {
                float dia = Math.min(raw.width(), raw.height()) - 6f * d * s;
                if (!isSpecial) r.set(raw.centerX() - dia / 2f, raw.centerY() - dia / 2f, raw.centerX() + dia / 2f, raw.centerY() + dia / 2f);
                else r.set(raw.left + 3f * d * s, raw.centerY() - dia / 2f, raw.right - 3f * d * s, raw.centerY() + dia / 2f);
                radius = r.height() / 2f;
                p.setColor(fill); c.drawRoundRect(r, radius, radius, p); break;
            }
            case KeyboardPreferences.STYLE_GLASS: {
                inset(raw, 2.8f * d * s, 3.8f * d * s); radius = 10f * d * s;
                p.setColor(fill); p.setAlpha(Color.alpha(fill) * 190 / 255); c.drawRoundRect(r, radius, radius, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, d * s));
                p.setColor(light ? col("#94A3B8") : Color.WHITE); p.setAlpha(light ? 150 : 90); c.drawRoundRect(r, radius, radius, p);
                p.setStrokeCap(Paint.Cap.ROUND); p.setColor(Color.WHITE); p.setAlpha(light ? 230 : 110);
                c.drawLine(r.left + radius * 0.8f, r.top + 1.6f * d * s, r.right - radius * 0.8f, r.top + 1.6f * d * s, p); p.setAlpha(255); break;
            }
            default: {
                r.set(raw);
                radius = 2f * d * s;
                p.setColor(fill); c.drawRect(r, p);
                p.setColor(divider); p.setStrokeWidth(Math.max(1f, d)); c.drawLine(r.right, r.top, r.right, r.bottom, p);
                inset(raw, 1.2f * d * s, 1.2f * d * s);
                break;
            }
        }
        // Neon theme: the blue rim around every key shape, as on the keyboard.
        if (neo && style != KeyboardPreferences.STYLE_BLACKBERRY_FRETS
                && !(style == KeyboardPreferences.STYLE_GBOARD_BORDERLESS && !isSpecial)) {
            float rr = neoRimRadius(isSpecial, s);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, 1.2f * d * s));
            p.setColor(BlackBerryKeyboardView.NEO_COLOR); p.setAlpha(170);
            c.drawRoundRect(r, rr, rr, p); p.setAlpha(255);
        }

        if (rgbLed && rgbShader != null) {
            boolean softBorderless = (style == KeyboardPreferences.STYLE_GBOARD_BORDERLESS && !isSpecial);
            p.setStyle(Paint.Style.STROKE);
            p.setShader(rgbShader);
            p.setStrokeWidth(Math.max(1.5f, 2.6f * d * s));
            p.setAlpha(softBorderless ? 40 : 65);
            c.drawRoundRect(r, radius, radius, p);
            p.setStrokeWidth(Math.max(1f, 1.25f * d * s));
            p.setAlpha(softBorderless ? 155 : 230);
            c.drawRoundRect(r, radius, radius, p);
            p.setShader(null);
            p.setAlpha(255);
        }

        p.setStyle(Paint.Style.FILL); p.setColor(isSpecial && enterColor != 0 ? (isLightColor(enterColor) ? Color.parseColor("#0B1B3A") : Color.WHITE) : label);
        p.setTextAlign(Paint.Align.CENTER); p.setTextSize((isSpecial ? 13f : 15f) * d);
        c.drawText(txt, raw.centerX(), raw.centerY() - (p.descent() + p.ascent()) / 2f, p);
        p.setAlpha(255);
    }

    /** The corner radius of this style's key in the tile, as cell() draws it. */
    private float neoRimRadius(boolean isSpecial, float s) {
        switch (style) {
            case KeyboardPreferences.STYLE_CIRCLES: return r.height() / 2f;
            case KeyboardPreferences.STYLE_GBOARD_MATERIAL:
            case KeyboardPreferences.STYLE_GBOARD_BORDERLESS:
                if (isSpecial) return r.height() / 2f;
                return (style == KeyboardPreferences.STYLE_GBOARD_MATERIAL ? 9.5f : 13f) * d * s;
            case KeyboardPreferences.STYLE_MODERN_PILL: return 14f * d * s;
            case KeyboardPreferences.STYLE_OUTLINED: return 11f * d * s;
            case KeyboardPreferences.STYLE_KEYCAP_3D: return 7.5f * d * s;
            case KeyboardPreferences.STYLE_SOFT_RAISED: return 12f * d * s;
            case KeyboardPreferences.STYLE_GLASS: return 10f * d * s;
            case KeyboardPreferences.STYLE_GBOARD_ROUNDED: return 6.5f * d * s;
            default: return 10f * d * s;
        }
    }

        static boolean isLightColor(int c) {
        return (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f > 0.62f;
    }

    private void inset(RectF raw, float dx, float dy) {
        r.set(raw.left + dx, raw.top + dy, raw.right - dx, raw.bottom - dy);
    }
}
