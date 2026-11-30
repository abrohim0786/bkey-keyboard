package com.bbgboard.keyboard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Three full-width rows for the "Support bkey" screen, like the tip lists in other apps:
 * a colored tile with one, two or three hearts, a name, and the price on a colored button.
 * A row shrinks a little when pressed, and after a payment hearts float up from its tile.
 */
final class SupportKeysView extends View {

    interface OnKeyListener {
        void onKey(int index);
    }

    private static final int COUNT = 3;

    // Layout (dp). The top HEAD_DP of the view is empty room for the hearts that float up after
    // a payment; OVERLAP_DP of it is pulled over the text above (negative margin set by the
    // screen), so the hearts are drawn in front of the text without a big gap.
    static final int HEAD_DP = 64;
    static final int OVERLAP_DP = 46;
    private static final int ROW_H_DP = 66;
    private static final int ROW_GAP_DP = 10;
    private static final int BOTTOM_DP = 2;

    // Light and dark tone of each row: rose, amber, violet.
    private static final int[] FACE = {0xFFFB7185, 0xFFFBA83C, 0xFFA78BFA};
    private static final int[] BODY = {0xFFE11D48, 0xFFD97706, 0xFF7C3AED};

    // Shown until Google Play gives the real price in the person's own currency.
    private static final String[] DEFAULT_PRICES = {"$1", "$3", "$5"};

    private final String[] prices = new String[COUNT];
    private final String[] labels = {"Small thanks", "Big thanks", "Huge thanks"};
    private int titleColor = 0xFF111827;

    private final float density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF[] rowRects = new RectF[COUNT];
    private final float[] press = new float[COUNT];
    private final Path heartPath = new Path();
    private final RectF tmp = new RectF();

    private OnKeyListener listener;
    private int downIndex = -1;

    // Hearts after a purchase.
    private int heartsKey = -1;
    private float heartsProgress = 0f;
    private ValueAnimator heartsAnim;

    SupportKeysView(Context ctx) {
        super(ctx);
        this.density = ctx.getResources().getDisplayMetrics().density;
        for (int i = 0; i < COUNT; i++) rowRects[i] = new RectF();
        // The same heart as the "Support bkey" icon in settings, at radius 1 around (0, 0).
        heartPath.moveTo(0f, 0.935f);
        heartPath.lineTo(-0.145f, 0.803f);
        heartPath.cubicTo(-0.66f, 0.336f, -1.0f, 0.028f, -1.0f, -0.35f);
        heartPath.cubicTo(-1.0f, -0.658f, -0.758f, -0.9f, -0.45f, -0.9f);
        heartPath.cubicTo(-0.276f, -0.9f, -0.109f, -0.819f, 0f, -0.691f);
        heartPath.cubicTo(0.109f, -0.819f, 0.276f, -0.9f, 0.45f, -0.9f);
        heartPath.cubicTo(0.758f, -0.9f, 1.0f, -0.658f, 1.0f, -0.35f);
        heartPath.cubicTo(1.0f, 0.028f, 0.66f, 0.336f, 0.145f, 0.803f);
        heartPath.lineTo(0f, 0.935f);
        heartPath.close();
    }

    void setOnKeyListener(OnKeyListener l) {
        listener = l;
    }

    /** Row names, and the color of the names (it follows the app's light or dark mode). */
    void setLabels(String[] l, int color) {
        for (int i = 0; i < COUNT && l != null && i < l.length; i++) labels[i] = l[i];
        titleColor = color;
        invalidate();
    }

    /** Prices for the three rows; a row without one shows the default $1 / $3 / $5. */
    void setPrices(String[] p) {
        for (int i = 0; i < COUNT; i++) {
            prices[i] = (p != null && i < p.length) ? p[i] : null;
        }
        invalidate();
    }

    void playThanks(int index) {
        heartsKey = index;
        if (heartsAnim != null) heartsAnim.cancel();
        heartsAnim = ValueAnimator.ofFloat(0f, 1f);
        heartsAnim.setDuration(1400);
        heartsAnim.setInterpolator(new DecelerateInterpolator());
        heartsAnim.addUpdateListener(a -> {
            heartsProgress = (float) a.getAnimatedValue();
            invalidate();
        });
        heartsAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                heartsKey = -1;
                invalidate();
            }
        });
        heartsAnim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (heartsAnim != null) heartsAnim.cancel();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = HEAD_DP + COUNT * ROW_H_DP + (COUNT - 1) * ROW_GAP_DP + BOTTOM_DP;
        setMeasuredDimension(w, (int) (h * density));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float rowH = ROW_H_DP * density;
        float gap = ROW_GAP_DP * density;
        float top = HEAD_DP * density;
        for (int i = 0; i < COUNT; i++) {
            float t = top + i * (rowH + gap);
            rowRects[i].set(0f, t, w, t + rowH);
        }
    }

    private boolean rtl() {
        return getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    /** x measured from the start edge (left in LTR, right in RTL). */
    private float sx(float fromStart) {
        return rtl() ? getWidth() - fromStart : fromStart;
    }

    @Override
    protected void onDraw(Canvas c) {
        boolean rtl = rtl();
        float w = getWidth();
        float pad = 12 * density;
        float tile = 44 * density;
        float pillH = 38 * density;
        float pillPadX = 16 * density;

        for (int i = 0; i < COUNT; i++) {
            RectF r = rowRects[i];
            float s = 1f - 0.03f * press[i];
            c.save();
            c.scale(s, s, r.centerX(), r.centerY());

            // Row: a soft tint of its color.
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(FACE[i], 0.16f + 0.08f * press[i]));
            c.drawRoundRect(r, 20 * density, 20 * density, paint);

            float cy = r.centerY();

            // Tile with one, two or three hearts.
            float tileL = rtl ? w - pad - tile : pad;
            tmp.set(tileL, cy - tile / 2f, tileL + tile, cy + tile / 2f);
            paint.setColor(withAlpha(BODY[i], 0.16f));
            c.drawRoundRect(tmp, 13 * density, 13 * density, paint);
            drawTileHearts(c, tmp.centerX(), cy, i);

            // Price button at the end of the row.
            String price = prices[i] != null ? prices[i] : DEFAULT_PRICES[i];
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextSize(15 * density);
            text.setTextAlign(Paint.Align.CENTER);
            float pillW = Math.max(72 * density, text.measureText(price) + pillPadX * 2);
            float pillL = rtl ? pad : w - pad - pillW;
            tmp.set(pillL, cy - pillH / 2f, pillL + pillW, cy + pillH / 2f);
            paint.setColor(BODY[i]);
            c.drawRoundRect(tmp, pillH / 2f, pillH / 2f, paint);
            text.setColor(0xFFFFFFFF);
            c.drawText(price, tmp.centerX(), cy - (text.ascent() + text.descent()) / 2f, text);

            // Name between the tile and the button.
            float nameStart = pad + tile + 14 * density;
            float nameAvail = w - nameStart - pad - pillW - 10 * density;
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextSize(16 * density);
            text.setColor(titleColor);
            text.setTextAlign(rtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
            CharSequence name = TextUtils.ellipsize(labels[i], text, Math.max(0f, nameAvail), TextUtils.TruncateAt.END);
            c.drawText(name, 0, name.length(), sx(nameStart), cy - (text.ascent() + text.descent()) / 2f, text);

            c.restore();
        }

        if (heartsKey >= 0 && heartsKey < COUNT) drawFloatingHearts(c, rowRects[heartsKey]);
    }

    /** One heart in the middle, two side by side, or three in a small triangle, like the settings icon. */
    private void drawTileHearts(Canvas c, float cx, float cy, int i) {
        float d = density;
        int color = BODY[i];
        if (i == 0) {
            drawHeart(c, cx, cy, 9.4f * d, color, 1f);
        } else if (i == 1) {
            drawHeart(c, cx - 7.5f * d, cy, 6.6f * d, color, 1f);
            drawHeart(c, cx + 7.5f * d, cy, 6.6f * d, color, 1f);
        } else {
            drawHeart(c, cx, cy - 6.5f * d, 5.6f * d, color, 1f);
            drawHeart(c, cx - 7f * d, cy + 6f * d, 5.6f * d, color, 1f);
            drawHeart(c, cx + 7f * d, cy + 6f * d, 5.6f * d, color, 1f);
        }
    }

    /** Hearts that rise from the tile of the row that was bought, grow a little, and fade. */
    private void drawFloatingHearts(Canvas c, RectF row) {
        float pad = 12 * density;
        float tile = 44 * density;
        float tileCx = rtl() ? getWidth() - pad - tile / 2f : pad + tile / 2f;
        // dx (dp from the tile), start delay, rise (dp), size
        float[] dx = {-16f, 18f, 44f, -4f, 30f, 62f};
        float[] delay = {0f, 0.06f, 0.12f, 0.2f, 0.27f, 0.34f};
        float[] rise = {44f, 72f, 60f, 92f, 82f, 54f};
        float[] size = {1.3f, 1.7f, 1.15f, 1.5f, 1.25f, 1.0f};
        float startY = row.centerY();
        float dir = rtl() ? -1f : 1f;
        for (int h = 0; h < dx.length; h++) {
            float t = (heartsProgress - delay[h]) / (1f - delay[h]);
            if (t <= 0f) continue;
            if (t > 1f) t = 1f;
            float x = tileCx + dir * dx[h] * density;
            float y = startY - t * rise[h] * density;
            float a = t < 0.65f ? 1f : 1f - (t - 0.65f) / 0.35f;
            float s = 13f * size[h] * density * (0.6f + 0.4f * Math.min(1f, t * 2f));
            drawHeart(c, x, y, s, BODY[heartsKey], 0.95f * a);
        }
    }

    private void drawHeart(Canvas c, float cx, float cy, float radius, int color, float alpha) {
        c.save();
        c.translate(cx, cy);
        c.scale(radius, radius);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(color, alpha));
        c.drawPath(heartPath, paint);
        c.restore();
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, alpha)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    private int keyAt(float x, float y) {
        for (int i = 0; i < COUNT; i++) {
            RectF r = rowRects[i];
            if (x >= r.left && x <= r.right && y >= r.top && y <= r.bottom) return i;
        }
        return -1;
    }

    private void animatePress(final int i, float to) {
        if (i < 0) return;
        ValueAnimator a = ValueAnimator.ofFloat(press[i], to);
        a.setDuration(90);
        a.addUpdateListener(v -> {
            press[i] = (float) v.getAnimatedValue();
            invalidate();
        });
        a.start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                int i = keyAt(e.getX(), e.getY());
                if (i < 0) return false;
                downIndex = i;
                animatePress(i, 1f);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (downIndex >= 0 && keyAt(e.getX(), e.getY()) != downIndex) {
                    animatePress(downIndex, 0f);
                    downIndex = -1;
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int i = downIndex;
                downIndex = -1;
                if (i >= 0) {
                    animatePress(i, 0f);
                    performClick();
                    if (listener != null) listener.onKey(i);
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                if (downIndex >= 0) animatePress(downIndex, 0f);
                downIndex = -1;
                return true;
            }
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
