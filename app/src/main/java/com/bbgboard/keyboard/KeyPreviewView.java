package com.bbgboard.keyboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * The letter shown above a pressed key. A small view in the keyboard's own window, above the
 * keys: it may rise over the space above the keyboard, and there is no window to open and close at
 * each key. It is only moved, given its letter, and shown or hidden, with no layout pass; its
 * bubble and soft shadow are painted once and kept while size and color stay the same.
 */
final class KeyPreviewView extends View {
    private final Paint textPaint = new Paint();
    private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int shadowRoom;
    private Bitmap bubble;
    private int bubbleW, bubbleH, bubbleColor;
    private float bubbleR;
    private String label = "";
    private float textX, textY;

    KeyPreviewView(Context context) {
        super(context);
        shadowRoom = Math.round(12f * getResources().getDisplayMetrics().density);
        setVisibility(INVISIBLE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Shows a letter. box: the bubble's place in the view this one sits in; x, y: the letter's
     *  place from the bubble's corner; look: the letter's paint, as it is now. */
    void show(String letter, RectF box, float radius, int color, Paint look, float x, float y) {
        int w = Math.max(1, Math.round(box.width())), h = Math.max(1, Math.round(box.height()));
        if (!bubbleIs(w, h, radius, color)) {
            if (twin != null && twin.bubbleIs(w, h, radius, color)) takeBubble(twin.bubble, w, h, radius, color);
            else paintBubble(w, h, radius, color);
            layout(0, 0, 0, 0);
        }
        removeCallbacks(hideNow);
        shownAt = SystemClock.uptimeMillis();
        label = letter;
        textPaint.set(look);
        textX = shadowRoom + x;
        textY = shadowRoom + y;
        setTranslationX(Math.round(box.left) - shadowRoom);
        setTranslationY(Math.round(box.top) - shadowRoom);
        invalidate();
        setVisibility(VISIBLE);
    }

    /** The shortest time a letter shows, counted from when it came: a very quick tap would only
     *  flash it otherwise. A longer tap's letter goes with the finger. */
    static final long SHORTEST_MS = 60L;
    private long shownAt;
    private final Runnable hideNow = this::hide;

    long shownAt() {
        return shownAt;
    }

    void hide() {
        removeCallbacks(hideNow);
        setVisibility(INVISIBLE);
    }

    /** The finger is off the key: the letter goes now, or once its shortest time is up. */
    void letGo() {
        if (getVisibility() != VISIBLE) return;
        removeCallbacks(hideNow);
        long left = shownAt + SHORTEST_MS - SystemClock.uptimeMillis();
        if (left <= 0L) hide();
        else postDelayed(hideNow, left);
    }

    private KeyPreviewView twin;

    /** The two views show the same bubble, painted once for both. */
    void shareBubbleWith(KeyPreviewView other) {
        twin = other;
        other.twin = this;
    }

    private boolean bubbleIs(int w, int h, float radius, int color) {
        return bubble != null && w == bubbleW && h == bubbleH && radius == bubbleR && color == bubbleColor;
    }

    private void takeBubble(Bitmap b, int w, int h, float radius, int color) {
        bubble = b;
        bubbleW = w;
        bubbleH = h;
        bubbleR = radius;
        bubbleColor = color;
    }

    private void paintBubble(int w, int h, float radius, int color) {
        float dp = getResources().getDisplayMetrics().density;
        Bitmap painted = Bitmap.createBitmap(w + 2 * shadowRoom, h + 2 * shadowRoom, Bitmap.Config.ARGB_8888);
        bubblePaint.setColor(color);
        bubblePaint.setShadowLayer(8f * dp, 0f, 2f * dp, Color.argb(46, 15, 23, 42));
        new Canvas(painted).drawRoundRect(new RectF(shadowRoom, shadowRoom, shadowRoom + w, shadowRoom + h),
                radius, radius, bubblePaint);
        takeBubble(painted, w, h, radius, color);
    }

    /** Asks for no room: it never changes the keyboard's own size. */
    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(0, 0);
    }

    /** Always as big as its bubble, whatever room it is given. */
    @Override
    public void layout(int l, int t, int r, int b) {
        super.layout(0, 0, bubble == null ? 0 : bubble.getWidth(), bubble == null ? 0 : bubble.getHeight());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bubble == null) return;
        canvas.drawBitmap(bubble, 0f, 0f, null);
        canvas.drawText(label, textX, textY, textPaint);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
