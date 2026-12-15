package com.bbgboard.keyboard;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Dedicated Material 3 text editing pad for bkey:
 *   - Header bar: "←  Text editing"
 *   - 2D D-pad: Up / Down / Left / Right (with continuous long-press repeat), Line Start (|<), Line End (>|)
 *   - Center Select toggle (shift-extends cursor navigation while active)
 *   - Action column: Select all, Copy, Cut, Paste, and Backspace (with long-press repeat)
 *
 * Fully theme-aware across every bkey theme including THEME_NEO_RGB_LED.
 */
final class BkeyTextEditorPanel {

    interface Host {
        int getPanelHeightPx();
        int getThemeId();
        boolean isLightTheme();
        boolean isNeonTheme();
        int getSurfaceBgColor();
        int getKeySurfaceColor();
        int getAccentColor();
        int getPrimaryTextColor();
        void onBackRequested();
        void onDpadKey(int keyCode, boolean selecting);
        void onSelectAll();
        void onCopy();
        void onCut();
        void onPaste();
        void onBackspace();
        void onHapticTap();
    }

    private final Context context;
    private final Host host;
    private final Handler repeatHandler = new Handler(Looper.getMainLooper());
    private boolean selectMode = false;
    private TextView selectToggleBtn;
    private Runnable activeRepeat;

    BkeyTextEditorPanel(Context context, Host host) {
        this.context = context;
        this.host = host;
    }

    void resetSelectionMode() {
        selectMode = false;
        updateSelectToggleStyle();
    }

    void stopRepeat() {
        if (activeRepeat != null) {
            repeatHandler.removeCallbacks(activeRepeat);
            activeRepeat = null;
        }
    }

    View buildView() {
        selectMode = false;
        float d = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(8 * d);
        int gap = Math.round(6 * d);
        int bgColor = host.getSurfaceBgColor();
        int keyColor = host.getKeySurfaceColor();
        int accent = host.getAccentColor();
        int textColor = host.getPrimaryTextColor();
        boolean neon = host.isNeonTheme();
        int neonStroke = neon ? Color.argb(170, Color.red(accent), Color.green(accent), Color.blue(accent)) : 0;

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bgColor);
        root.setPadding(pad, pad, pad, pad);
        root.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, host.getPanelHeightPx()));

        // Header bar: ← Text editing
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Math.round(2 * d), 0, Math.round(2 * d), Math.round(6 * d));

        TextView backBtn = new TextView(context);
        backBtn.setText("←");
        backBtn.setTextSize(18f);
        backBtn.setTypeface(Typeface.DEFAULT_BOLD);
        backBtn.setTextColor(textColor);
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setBackground(pillDrawable(keyColor, 18 * d, neon ? Math.round(1.2f * d) : 0, neonStroke));
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(Math.round(40 * d), Math.round(34 * d));
        backLp.rightMargin = Math.round(10 * d);
        backBtn.setLayoutParams(backLp);
        backBtn.setOnClickListener(v -> {
            stopRepeat();
            host.onHapticTap();
            host.onBackRequested();
        });
        header.addView(backBtn);

        TextView title = new TextView(context);
        title.setText("Text editing");
        title.setTextSize(15f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(textColor);
        header.addView(title);
        root.addView(header);

        // Main content: left 3x3 D-pad grid + right action column
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        body.setLayoutParams(bodyLp);

        // Left 3x3 D-pad grid
        LinearLayout dpadCol = new LinearLayout(context);
        dpadCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams dpadLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 3f);
        dpadLp.rightMargin = gap;
        dpadCol.setLayoutParams(dpadLp);

        // Row 1: |<   ▲   >|
        LinearLayout row1 = newRow(gap, true);
        row1.addView(makeDpadButton("|<", KeyEvent.KEYCODE_MOVE_HOME, keyColor, textColor, neon, neonStroke, d, false));
        row1.addView(makeDpadButton("▲", KeyEvent.KEYCODE_DPAD_UP, keyColor, textColor, neon, neonStroke, d, true));
        row1.addView(makeDpadButton(">|", KeyEvent.KEYCODE_MOVE_END, keyColor, textColor, neon, neonStroke, d, false));
        dpadCol.addView(row1);

        // Row 2: ◀  Select  ▶
        LinearLayout row2 = newRow(gap, true);
        row2.addView(makeDpadButton("◀", KeyEvent.KEYCODE_DPAD_LEFT, keyColor, textColor, neon, neonStroke, d, true));

        selectToggleBtn = makeStyledButton("Select", keyColor, textColor, neon, neonStroke, d, 13.5f);
        selectToggleBtn.setOnClickListener(v -> {
            host.onHapticTap();
            selectMode = !selectMode;
            updateSelectToggleStyle();
        });
        row2.addView(selectToggleBtn);
        row2.addView(makeDpadButton("▶", KeyEvent.KEYCODE_DPAD_RIGHT, keyColor, textColor, neon, neonStroke, d, true));
        dpadCol.addView(row2);

        // Row 3: Cut   ▼   Copy
        LinearLayout row3 = newRow(gap, false);
        TextView cutBtn = makeStyledButton("Cut", keyColor, textColor, neon, neonStroke, d, 13.5f);
        cutBtn.setOnClickListener(v -> {
            host.onHapticTap();
            host.onCut();
        });
        row3.addView(cutBtn);
        row3.addView(makeDpadButton("▼", KeyEvent.KEYCODE_DPAD_DOWN, keyColor, textColor, neon, neonStroke, d, true));
        TextView copyBtn = makeStyledButton("Copy", keyColor, textColor, neon, neonStroke, d, 13.5f);
        copyBtn.setOnClickListener(v -> {
            host.onHapticTap();
            host.onCopy();
        });
        row3.addView(copyBtn);
        dpadCol.addView(row3);

        body.addView(dpadCol);

        // Right action column: Select all, Paste, Backspace
        LinearLayout actionsCol = new LinearLayout(context);
        actionsCol.setOrientation(LinearLayout.VERTICAL);
        actionsCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.35f));

        TextView selAllBtn = makeActionColumnButton("Select all", keyColor, textColor, neon, neonStroke, d, true);
        selAllBtn.setOnClickListener(v -> {
            host.onHapticTap();
            host.onSelectAll();
        });
        actionsCol.addView(selAllBtn);

        TextView pasteBtn = makeActionColumnButton("Paste", keyColor, textColor, neon, neonStroke, d, true);
        pasteBtn.setOnClickListener(v -> {
            host.onHapticTap();
            host.onPaste();
        });
        actionsCol.addView(pasteBtn);

        TextView bkspBtn = makeActionColumnButton("⌫", keyColor, textColor, neon, neonStroke, d, false);
        bkspBtn.setTextSize(18f);
        attachRepeatTouch(bkspBtn, () -> {
            host.onHapticTap();
            host.onBackspace();
        });
        actionsCol.addView(bkspBtn);

        body.addView(actionsCol);
        root.addView(body);
        return root;
    }

    private LinearLayout newRow(int gap, boolean addBottomMargin) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        if (addBottomMargin) lp.bottomMargin = gap;
        row.setLayoutParams(lp);
        return row;
    }

    private TextView makeDpadButton(String label, int keyCode, int keyColor, int textColor,
                                    boolean neon, int neonStroke, float d, boolean repeatable) {
        TextView btn = makeStyledButton(label, keyColor, textColor, neon, neonStroke, d, 16f);
        if (repeatable) {
            attachRepeatTouch(btn, () -> {
                host.onHapticTap();
                host.onDpadKey(keyCode, selectMode);
            });
        } else {
            btn.setOnClickListener(v -> {
                host.onHapticTap();
                host.onDpadKey(keyCode, selectMode);
            });
        }
        return btn;
    }

    private TextView makeStyledButton(String label, int bgColor, int textColor,
                                      boolean neon, int neonStroke, float d, float textSp) {
        int halfGap = Math.round(3 * d);
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextSize(textSp);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(textColor);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(pillDrawable(bgColor, 14 * d, neon ? Math.round(1.2f * d) : 0, neonStroke));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.leftMargin = halfGap;
        lp.rightMargin = halfGap;
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeActionColumnButton(String label, int bgColor, int textColor,
                                            boolean neon, int neonStroke, float d, boolean bottomMargin) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextSize(13.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(textColor);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(pillDrawable(bgColor, 14 * d, neon ? Math.round(1.2f * d) : 0, neonStroke));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        if (bottomMargin) lp.bottomMargin = Math.round(6 * d);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void attachRepeatTouch(View view, Runnable action) {
        view.setOnTouchListener((v, ev) -> {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                v.setPressed(true);
                stopRepeat();
                action.run();
                activeRepeat = new Runnable() {
                    @Override public void run() {
                        action.run();
                        repeatHandler.postDelayed(this, 75L);
                    }
                };
                repeatHandler.postDelayed(activeRepeat, 340L);
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                stopRepeat();
                return true;
            }
            return false;
        });
    }

    private void updateSelectToggleStyle() {
        if (selectToggleBtn == null) return;
        float d = context.getResources().getDisplayMetrics().density;
        int accent = host.getAccentColor();
        boolean neon = host.isNeonTheme();
        int neonStroke = neon ? Color.argb(190, Color.red(accent), Color.green(accent), Color.blue(accent)) : 0;
        if (selectMode) {
            selectToggleBtn.setBackground(pillDrawable(accent, 14 * d, 0, 0));
            selectToggleBtn.setTextColor(isDarkColor(accent) ? Color.WHITE : 0xFF111318);
        } else {
            selectToggleBtn.setBackground(pillDrawable(
                    host.getKeySurfaceColor(), 14 * d, neon ? Math.round(1.2f * d) : 0, neonStroke));
            selectToggleBtn.setTextColor(host.getPrimaryTextColor());
        }
    }

    private static boolean isDarkColor(int c) {
        double lum = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c);
        return lum < 150.0;
    }

    private static GradientDrawable pillDrawable(int color, float radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0 && strokeColor != 0) {
            gd.setStroke(strokeWidthPx, strokeColor);
        }
        return gd;
    }
}
