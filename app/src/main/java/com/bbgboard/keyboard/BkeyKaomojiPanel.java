package com.bbgboard.keyboard;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * 100% offline Kaomoji, Fancy Symbols & Dividers panel (Feature 8) shown inside the Emoji/GIF drawer.
 */
public final class BkeyKaomojiPanel {

    public interface Callback {
        void onItemSelected(String item);
        void onBackToKeyboard();
        void onBackspace();
    }

    public static final String[] CATEGORY_NAMES_EN = {
            "Recent", "Happy & Cute", "Funny & Shrug", "Love & Hug", "Dividers", "Symbols"
    };

    public static final String[] CATEGORY_NAMES_AR = {
            "الأخيرة", "سعيد ولطيف", "مضحك ودهشة", "حب وعناق", "فواصل وزخارف", "رموز وأسهم"
    };

    public static final String[] HAPPY_CUTE = {
            "(｡♥‿♥｡)", "(◕‿◕✿)", "ヾ(≧▽≦*)o", "(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧",
            "(✿◠‿◠)", "(｡◕‿◕｡)", "(*^▽^*)", "(≧◡≦)",
            "(●'◡'●)", "╰(*°▽°*)╯", "(☆▽☆)", "(๑˃ᴗ˂)ﻭ",
            "(◠‿◠)", "(｡･ω･｡)", "٩(◕‿◕｡)۶", "(＾▽＾)"
    };

    public static final String[] FUNNY_SHRUG = {
            "¯\\_(ツ)_/¯", "(╯°□°)╯︵ ┻━┻", "┬─┬ノ( º _ ºノ)", "(☞ﾟヮﾟ)☞",
            "(¬_¬)", "(•_•)", "(ಠ_ಠ)", "(☉_☉)",
            "(；一_一)", "(T_T)", "(ಥ﹏ಥ)", "(ง •̀_•́)ง",
            "ʕ•ᴥ•ʔ", "(づ￣ ³￣)づ", "ಠ‿ಠ", "(⊙_⊙;)"
    };

    public static final String[] LOVE_HUG = {
            "(づ｡◕‿‿◕｡)づ", "(っ˘з(˘⌣˘ )", "♡(˃͈ દ ˂͈ ༶ )", "(♥ω♥*)",
            "(づ￣ ³￣)づ", "(っ´▽`)っ", "♥(ˆ⌣ˆԅ)", "(｡･ω･｡)ﾉ♡",
            "(ෆ˙ᵕ˙ෆ)♡", "⊂((・▽・))⊃", "(´｡• ᵕ •｡`) ♡", "(˘︶˘).｡.:*♡"
    };

    public static final String[] DIVIDERS = {
            "✦ ─────── ✦", "━━━━━━━━━━", "◈ ═══ ◈", "•°¯`••",
            "━━━━━━✦━━━━━━", "══════ ❀ ══════", "•───────────•", "✧･ﾟ: *✧･ﾟ:*",
            "──────────", "░▒▓█▓▒░", "⋆｡°✩ ⋆｡°✩", "═════ ★ ═════"
    };

    public static final String[] ARROWS_SYMBOLS = {
            "→", "←", "↑", "↓", "⇒", "✓", "✗", "★", "☆", "₹",
            "৳", "™", "©", "®", "°", "²", "³", "±", "≠", "≈",
            "∞", "€", "£", "¥", "₿", "•", "✦", "⚡", "♥", "♪"
    };

    private BkeyKaomojiPanel() {}

    public static String[][] allCategories() {
        return new String[][]{HAPPY_CUTE, FUNNY_SHRUG, LOVE_HUG, DIVIDERS, ARROWS_SYMBOLS};
    }

    public static final class Controller {
        public final FrameLayout root;
        private final LinearLayout contentList;
        private final ScrollView scrollView;
        private final TextView[] chipViews = new TextView[6];
        private final KeyboardPreferences prefs;
        private final Callback callback;
        private final float density;
        private final int labelColor;
        private final int subColor;
        private final int pillColor;
        private final int accentColor;
        private final boolean neoRgb;
        private final boolean arabicUi;
        private int selectedCategory = 1; // Default to Happy & Cute when Recent is empty

        public Controller(Context ctx,
                          KeyboardPreferences prefs,
                          int labelColor,
                          int subColor,
                          int pillColor,
                          int accentColor,
                          boolean neoRgb,
                          boolean arabicUi,
                          View bottomBar,
                          Callback callback) {
            this.prefs = prefs;
            this.callback = callback;
            this.density = ctx.getResources().getDisplayMetrics().density;
            this.labelColor = labelColor;
            this.subColor = subColor;
            this.pillColor = pillColor;
            this.accentColor = accentColor;
            this.neoRgb = neoRgb;
            this.arabicUi = arabicUi;

            this.root = new FrameLayout(ctx);
            this.root.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            this.root.setVisibility(View.GONE);

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            HorizontalScrollView chipScroll = new HorizontalScrollView(ctx);
            chipScroll.setHorizontalScrollBarEnabled(false);
            chipScroll.setPadding(dp(8), dp(6), dp(8), dp(4));
            LinearLayout chipRow = new LinearLayout(ctx);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            String[] names = arabicUi ? CATEGORY_NAMES_AR : CATEGORY_NAMES_EN;
            for (int i = 0; i < names.length; i++) {
                final int idx = i;
                TextView chip = new TextView(ctx);
                chip.setText(names[i]);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                chip.setTypeface(Typeface.DEFAULT_BOLD);
                chip.setSingleLine(true);
                chip.setPadding(dp(12), dp(6), dp(12), dp(6));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = dp(6);
                chip.setLayoutParams(clp);
                chip.setOnClickListener(v -> {
                    selectedCategory = idx;
                    refresh(ctx);
                });
                chipViews[i] = chip;
                chipRow.addView(chip);
            }
            chipScroll.addView(chipRow);
            col.addView(chipScroll);

            scrollView = new ScrollView(ctx);
            scrollView.setVerticalScrollBarEnabled(false);
            scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            contentList = new LinearLayout(ctx);
            contentList.setOrientation(LinearLayout.VERTICAL);
            contentList.setPadding(dp(8), dp(4), dp(8), dp(58));
            scrollView.addView(contentList);
            col.addView(scrollView);

            this.root.addView(col);
            if (bottomBar != null) {
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.gravity = Gravity.BOTTOM;
                bottomBar.setLayoutParams(blp);
                this.root.addView(bottomBar);
            }

            if (prefs != null && !prefs.getRecentKaomojis().isEmpty()) {
                selectedCategory = 0;
            }
            refresh(ctx);
        }

        public void refresh(Context ctx) {
            for (int i = 0; i < chipViews.length; i++) {
                TextView chip = chipViews[i];
                if (chip == null) continue;
                boolean active = (i == selectedCategory);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(14));
                if (active) {
                    bg.setColor(pillColor);
                    bg.setStroke(dp(1), neoRgb ? accentColor : (accentColor & 0x00FFFFFF) | 0x99000000);
                    chip.setTextColor(labelColor);
                    chip.setAlpha(1f);
                } else {
                    bg.setColor(Color.TRANSPARENT);
                    bg.setStroke(dp(1), (subColor & 0x00FFFFFF) | 0x44000000);
                    chip.setTextColor(subColor);
                    chip.setAlpha(0.85f);
                }
                chip.setBackground(bg);
            }

            contentList.removeAllViews();
            String[] items;
            boolean compactGrid = false;
            if (selectedCategory == 0) {
                List<String> rec = prefs != null ? prefs.getRecentKaomojis() : java.util.Collections.emptyList();
                if (rec.isEmpty()) {
                    TextView empty = new TextView(ctx);
                    empty.setText(arabicUi
                            ? "لا توجد رموز مستخدمة حديثاً بعد"
                            : "No recent Kaomojis or symbols yet");
                    empty.setTextColor(subColor);
                    empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    empty.setGravity(Gravity.CENTER);
                    empty.setPadding(dp(12), dp(32), dp(12), dp(24));
                    contentList.addView(empty);
                    return;
                }
                items = rec.toArray(new String[0]);
            } else if (selectedCategory == 1) {
                items = HAPPY_CUTE;
            } else if (selectedCategory == 2) {
                items = FUNNY_SHRUG;
            } else if (selectedCategory == 3) {
                items = LOVE_HUG;
            } else if (selectedCategory == 4) {
                items = DIVIDERS;
            } else {
                items = ARROWS_SYMBOLS;
                compactGrid = true;
            }

            int cols = compactGrid ? 6 : 2;
            GridLayout grid = new GridLayout(ctx);
            grid.setColumnCount(cols);
            grid.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            for (final String item : items) {
                TextView btn = new TextView(ctx);
                btn.setText(item);
                btn.setGravity(Gravity.CENTER);
                btn.setSingleLine(true);
                btn.setEllipsize(TextUtils.TruncateAt.END);
                btn.setTextColor(labelColor);
                btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, compactGrid ? 18f : 14f);
                btn.setPadding(dp(6), dp(compactGrid ? 8 : 10), dp(6), dp(compactGrid ? 8 : 10));

                GradientDrawable card = new GradientDrawable();
                card.setCornerRadius(dp(10));
                card.setColor((pillColor & 0x00FFFFFF) | 0xB0000000);
                if (neoRgb) {
                    card.setStroke(Math.max(1, dp(1)), (accentColor & 0x00FFFFFF) | 0x66000000);
                }
                btn.setBackground(card);

                GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
                glp.width = 0;
                glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
                glp.setMargins(dp(3), dp(3), dp(3), dp(3));
                btn.setLayoutParams(glp);

                btn.setOnClickListener(v -> {
                    if (prefs != null) prefs.recordUsedKaomoji(item);
                    if (callback != null) callback.onItemSelected(item);
                });
                grid.addView(btn);
            }
            contentList.addView(grid);
            scrollView.scrollTo(0, 0);
        }

        private int dp(int v) {
            return Math.round(v * density);
        }
    }
}
