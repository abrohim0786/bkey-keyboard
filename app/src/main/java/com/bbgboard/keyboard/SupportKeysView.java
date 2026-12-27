package com.bbgboard.keyboard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.BidiFormatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.UnaryOperator;

/**
 * The "Support bkey" choices: three amounts side by side, one of them chosen, and one button that
 * says how much will be paid. After a payment hearts float up from the chosen amount.
 */
final class SupportKeysView extends LinearLayout {

    interface OnKeyListener {
        void onKey(int index);
    }

    static final String HEART_RED = "#EF4444";
    private static final int COUNT = 3;

    // Shown until Google Play gives the real price in the person's own currency.
    private static final String[] DEFAULT_PRICES = {"$1", "$3", "$5"};

    private final UnaryOperator<String> colors;
    private final String[] prices = DEFAULT_PRICES.clone();
    private final LinearLayout[] tiles = new LinearLayout[COUNT];
    private final TextView[] amounts = new TextView[COUNT];
    private final TextView[] currencies = new TextView[COUNT];
    private final TextView[] names = new TextView[COUNT];
    private final TextView button;
    private String buttonText = "%s";
    private int selected = 1;
    private OnKeyListener listener;

    // Hearts after a purchase.
    private final Drawable heart;
    private int heartsTile = -1;
    private float heartsProgress = 0f;
    private ValueAnimator heartsAnim;

    /** colors gives the app's light or dark tone of a light color. */
    SupportKeysView(Context ctx, UnaryOperator<String> colors) {
        super(ctx);
        this.colors = colors;
        setOrientation(VERTICAL);
        setClipChildren(false);

        LinearLayout row = new LinearLayout(ctx);
        row.setBaselineAligned(false);
        for (int i = 0; i < COUNT; i++) {
            final int index = i;
            LinearLayout tile = new LinearLayout(ctx);
            tile.setOrientation(VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setMinimumHeight(dp(92));
            tile.setPadding(dp(6), dp(12), dp(6), dp(12));
            amounts[i] = text(19f, true);
            currencies[i] = text(12f, false);
            names[i] = text(12.5f, false);
            names[i].setPadding(0, dp(6), 0, 0);
            tile.addView(amounts[i], fullWidth());
            tile.addView(currencies[i], fullWidth());
            tile.addView(names[i], fullWidth());
            tile.setOnClickListener(v -> select(index));
            LayoutParams lp = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) lp.setMarginStart(dp(10));
            row.addView(tile, lp);
            tiles[i] = tile;
        }
        addView(row, fullWidth());

        button = text(16f, true);
        button.setTextColor(Color.WHITE);
        button.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable blue = new GradientDrawable();
        blue.setColor(Color.parseColor("#2563EB"));
        blue.setCornerRadius(dp(16));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), blue, null));
        button.setOnClickListener(v -> {
            if (listener != null) listener.onKey(selected);
        });
        LayoutParams lpButton = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        lpButton.topMargin = dp(16);
        addView(button, lpButton);

        heart = ctx.getDrawable(R.drawable.ms_favorite_fill1).mutate();
        heart.setTint(Color.parseColor(HEART_RED));
        select(selected);
        showPrices();
    }

    void setOnKeyListener(OnKeyListener l) {
        listener = l;
    }

    /** Names of the three amounts, and the button's text with %s where the price goes. */
    void setLabels(String[] labels, String buttonText) {
        for (int i = 0; i < COUNT; i++) names[i].setText(labels[i]);
        this.buttonText = buttonText;
        showPrices();
    }

    /** Prices as Google Play writes them; an amount without one shows the default $1 / $3 / $5. */
    void setPrices(String[] p) {
        for (int i = 0; i < COUNT; i++) {
            prices[i] = p != null && i < p.length && p[i] != null ? p[i] : DEFAULT_PRICES[i];
        }
        showPrices();
    }

    private void showPrices() {
        for (int i = 0; i < COUNT; i++) {
            String[] parts = splitPrice(prices[i]);
            amounts[i].setText(parts[0]);
            currencies[i].setText(parts[1]);
            currencies[i].setVisibility(parts[1].isEmpty() ? GONE : VISIBLE);
            tiles[i].setContentDescription(names[i].getText() + ", " + prices[i]);
        }
        showButton();
    }

    private void showButton() {
        button.setText(buttonText.replace("%s", BidiFormatter.getInstance().unicodeWrap(prices[selected])));
        requestLayout();
    }

    /**
     * "SAR 12.99" becomes the number and the currency under it. A price with a plain sign ("$3",
     * "4,99 €") stays whole.
     */
    static String[] splitPrice(String price) {
        String p = price.replaceAll("[\\u200E\\u200F\\u061C]", "").replace('\u00A0', ' ').trim();
        int first = -1;
        int last = -1;
        for (int i = 0; i < p.length(); i++) {
            if (Character.isDigit(p.charAt(i))) {
                if (first < 0) first = i;
                last = i;
            }
        }
        if (first < 0) return new String[]{p, ""};
        String currency = (p.substring(0, first) + p.substring(last + 1)).trim();
        if (currency.codePoints().noneMatch(Character::isLetter)) return new String[]{p, ""};
        return new String[]{p.substring(first, last + 1), currency};
    }

    private void select(int index) {
        selected = index;
        for (int i = 0; i < COUNT; i++) {
            boolean on = i == index;
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(color(on ? "#EFF6FF" : "#FFFFFF"));
            bg.setCornerRadius(dp(16));
            bg.setStroke(dp(on ? 2 : 1), color(on ? "#2563EB" : "#E2E8F0"));
            tiles[i].setBackground(new RippleDrawable(ColorStateList.valueOf(0x1A2563EB), bg, null));
            tiles[i].setSelected(on);
            amounts[i].setTextColor(color(on ? "#2563EB" : "#111827"));
            currencies[i].setTextColor(color("#6B7280"));
            names[i].setTextColor(color(on ? "#2563EB" : "#4B5563"));
        }
        showButton();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int inTile = (width - 2 * dp(10)) / COUNT - 2 * dp(6);
        fit(amounts, 19f, 8f, inTile, false);
        fit(currencies, 12f, 8f, inTile, false);
        // A name may take more than one line, but its words are never cut.
        if (!fit(names, 12.5f, 11f, inTile, false)) fit(names, 12.5f, 7f, inTile, true);
        fit(new TextView[]{button}, 16f, 9f, width - 2 * dp(12), false);
        for (TextView name : names) name.setMinLines(1);
        super.onMeasure(widthSpec, heightSpec);
        int lines = 1;
        for (TextView name : names) lines = Math.max(lines, name.getLineCount());
        if (lines > 1) { // the same height for the three names keeps the amounts on one line
            for (TextView name : names) name.setMinLines(lines);
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    /** One size for all the texts: the largest where each (or each word of it) fits the width. */
    private boolean fit(TextView[] texts, float maxSp, float minSp, int width, boolean byWord) {
        for (float size = maxSp; ; size -= 0.5f) {
            boolean fits = true;
            for (TextView t : texts) {
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
                String text = t.getText().toString();
                for (String part : byWord ? text.split(" ") : new String[]{text}) {
                    if (Math.ceil(t.getPaint().measureText(part)) > width) fits = false;
                }
            }
            if (fits || size <= minSp) return fits;
        }
    }

    void playThanks(int index) {
        if (heartsAnim != null) heartsAnim.cancel();
        heartsTile = index;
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
                heartsTile = -1;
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
    protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (heartsTile >= 0 && heartsTile < COUNT) drawFloatingHearts(c, tiles[heartsTile]);
    }

    /** Hearts that rise from the amount that was paid, grow a little, and fade. */
    private void drawFloatingHearts(Canvas c, View tile) {
        // dx (dp from the middle of the tile), start delay, rise (dp), size
        float[] dx = {-30f, 6f, 32f, -14f, 20f, -4f};
        float[] delay = {0f, 0.06f, 0.12f, 0.2f, 0.27f, 0.34f};
        float[] rise = {64f, 92f, 80f, 112f, 102f, 74f};
        float[] size = {1.3f, 1.7f, 1.15f, 1.5f, 1.25f, 1.0f};
        float cx = tile.getLeft() + tile.getWidth() / 2f;
        float startY = tile.getTop() + tile.getHeight() / 2f;
        for (int h = 0; h < dx.length; h++) {
            float t = (heartsProgress - delay[h]) / (1f - delay[h]);
            if (t <= 0f) continue;
            float x = cx + dp(dx[h]);
            float y = startY - t * dp(rise[h]);
            float r = dp(15) * size[h] * (0.6f + 0.4f * Math.min(1f, t * 2f));
            heart.setAlpha(Math.round(242 * (t < 0.65f ? 1f : 1f - (t - 0.65f) / 0.35f)));
            heart.setBounds((int) (x - r), (int) (y - r), (int) (x + r), (int) (y + r));
            heart.draw(c);
        }
    }

    private TextView text(float sp, boolean bold) {
        TextView t = new TextView(getContext());
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(3);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private static LayoutParams fullWidth() {
        return new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int color(String lightHex) {
        return Color.parseColor(colors.apply(lightHex));
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
