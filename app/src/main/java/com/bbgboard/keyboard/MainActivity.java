package com.bbgboard.keyboard;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {

    private KeyboardPreferences prefs;
    private SoundController soundController;
    private PredictionEngine predictionEngine;
    private ClipboardRepository clipboardRepo;

    private FrameLayout mainFrame;
    private View homeMenuView;
    private EditText floatingTestEdit;
    private View floatingTestFab;
    private EditText quickTestEdit;
    private boolean floatingTesterKeyboardConfirmedOpen = false;
    private java.lang.ref.WeakReference<LinearLayout> activeThemeRootRef;

    private static final int REQ_MUSIC_SYNC_MIC = 78;

    private final java.util.ArrayDeque<Integer> scrollStack = new java.util.ArrayDeque<>();
    private boolean returningBack = false;
    private int pendingScrollY = 0;
    private Runnable currentBack = null;

    private int currentScrollY() {
        View v = mainFrame != null && mainFrame.getChildCount() > 0 ? mainFrame.getChildAt(0) : null;
        ScrollView sv = v != null ? findScrollViewIn(v) : null;
        return sv != null ? sv.getScrollY() : 0;
    }

    // The home menu wraps its ScrollView inside a container alongside a fixed
    // (non-scrolling) header, unlike sub-screens where the ScrollView is the
    // direct child of mainFrame -- so this looks one level deeper when needed.
    private ScrollView findScrollViewIn(View v) {
        if (v instanceof ScrollView) return (ScrollView) v;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                ScrollView sv = findScrollViewIn(vg.getChildAt(i));
                if (sv != null) return sv;
            }
        }
        return null;
    }

    private void reopenKeepingScroll(Runnable open) {
        pendingScrollY = currentScrollY();
        returningBack = true;
        skipNavAnim = true;
        open.run();
    }

    private void goBack(Runnable parent) {
        pendingScrollY = scrollStack.isEmpty() ? 0 : scrollStack.pop();
        returningBack = true;
        parent.run();
    }

    private boolean skipNavAnim = false;

    private void restoreScroll(final ScrollView scroll) {
        final int y = pendingScrollY;
        final int dir = returningBack ? -1 : 1;
        final boolean animate = !skipNavAnim;
        pendingScrollY = 0;
        returningBack = false;
        skipNavAnim = false;
        if (animate) {
            float from = (isRtlUi() ? -1 : 1) * dir * dp(36);
            scroll.setAlpha(0f);
            scroll.setTranslationX(from);
            scroll.animate().alpha(1f).translationX(0f).setDuration(340)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        if (y > 0) {
            scroll.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                    scroll.scrollTo(0, y);
                    return true;
                }
            });
        }
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    /** The settings language: the phone's language, or the one chosen for bkey under the
     *  system's per-app language setting (Android 13+). ar / es / fr / hi / ur, else en. */
    private String uiLang() {
        return SettingsText.languageOf(this);
    }

    /** Right-to-left settings pages (Arabic, Urdu, and Farsi). All their text reads right-to-left, so a
     *  line that starts with a Latin word ("bkey Plus سیٹنگز") or is only Latin ("bkey Plus")
     *  still sits on the right. Fields and texts the user wrote (or English notes) keep their
     *  own direction through TEXT_DIRECTION_FIRST_STRONG. */
    private boolean isRtlUi() {
        String l = uiLang();
        return "ar".equals(l) || "ur".equals(l) || "fa".equals(l);
    }

    private String tr(String ar, String en) {
        String l = uiLang();
        if ("ar".equals(l)) return ar;
        if ("en".equals(l)) return en;
        return SettingsText.get(l, en);
    }

    /** tr() for text with values in it: the %s placeholders are filled in after translating. */
    private String trf(String ar, String en, Object... args) {
        return String.format(java.util.Locale.ROOT, tr(ar, en), args);
    }

    private boolean isNotificationAccessGranted() {
        String enabled = android.provider.Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return enabled != null && enabled.contains(getPackageName());
    }

    private String[] tr(String[] ar, String[] en) {
        String l = uiLang();
        if ("ar".equals(l)) return ar;
        if ("en".equals(l)) return en;
        String[] out = new String[en.length];
        for (int i = 0; i < en.length; i++) out[i] = SettingsText.get(l, en[i]);
        return out;
    }

    /**
     * Maps a light-mode UI-chrome hex color to its dark-mode equivalent when the app's own
     * dark mode is on (unrelated to the keyboard's own color theme). Hex values that represent
     * an actual selectable keyboard color (theme swatches, capsule colors, enter-key colors)
     * are never passed through this — only backgrounds/borders/text of the settings screens.
     */
    /** Cards, rows and fields on the light settings pages: half a step off pure white. */
    private static final String CARD_WHITE = "#F6F7F9";
    /** The light settings pages' background: one step darker than #F2F4F8, as the keyboard's. */
    private static final String PAGE_BG = "#EBEDEF";

    private String dm(String lightHex) {
        if (lightHex == null || prefs == null || !prefs.isAppDarkMode()) return lightHex;
        switch (lightHex.toUpperCase(java.util.Locale.US)) {
            case "#111827": case "#1F2937": case "#1E293B": return "#F1F2F4";
            case "#374151": return "#D7DAE0";
            case "#4B5563": case "#475569": return "#B7BBC2";
            case "#44474E": return "#C4C7C5";
            case "#6B7280": case "#5F6368": return "#9AA0AC";
            case "#9CA3AF": case "#7D8492": return "#868C97";
            case "#C4C8CF": return "#4A4C56";
            case "#D1D5DB": return "#3A3B44";
            case "#E2E8F0": case "#E5E7EB": case "#D2D9E3": return "#33343C";
            case "#FFFFFF": case CARD_WHITE:
            case "#F9FAFB": case "#F8FAFC": case "#FAFAFA": case "#F8F9FA": return "#1E1F24";
            case "#F4F6F9": case "#F5F6F8": case "#EDF0F5": return "#1C1D22";
            case "#EFF0F3": case "#EDEFF2":
            case "#F3F4F6": case "#F1F5F9": case "#EEF0F3": return "#24252B";
            case "#F2F4F8": case PAGE_BG: return "#121318";
            case "#2563EB": return "#3B82F6";
            case "#1D4ED8": return "#60A5FA";
            case "#1E3A8A": return "#93C5FD";
            case "#DC2626": return "#F87171";
            case "#FEE2E2": return "#3B1E1E";
            case "#B91C1C": return "#FCA5A5";
            case "#059669": case "#047857": return "#34D399";
            case "#16A34A": return "#4ADE80";
            case "#E5F0EA": case "#DCFCE7": case "#D1FAE5": return "#1C2E22";
            case "#EFF6FF": case "#EAF1FF": return "#1B2A3F";
            case "#DBEAFE": return "#24406B";
            case "#FEF3C7": case "#FDE68A": return "#332A14";
            case "#78350F": case "#B45309": return "#FBBF24";
            case "#33FFFFFF": return "#33FFFFFF";
            default: return lightHex;
        }
    }

    /**
     * The Activity's own window theme (Theme.DeviceDefault.Light.NoActionBar) has a plain white
     * windowBackground, which otherwise flashes through for an instant during screen-switch
     * animations — most noticeable in dark mode, since it's a bright white flash against dark
     * screens. Overriding it at runtime keeps that gap the same color as the current mode.
     */
    private void applyWindowBackground() {
        int color = Color.parseColor(dm(PAGE_BG));
        getWindow().setBackgroundDrawable(new ColorDrawable(color));

        // The system navigation bar (gesture/button bar) at the very bottom of the screen is
        // drawn by the Window itself, outside our view hierarchy, so it stays its default light
        // color unless we color it to match -- otherwise it shows as a bright strip under dark
        // mode. Same fix already applied to the keyboard's own window in applyNavigationBarColor().
        getWindow().setNavigationBarColor(color);
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (prefs.isAppDarkMode()) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        // Edge-to-edge: the status bar is see-through, so its icons must contrast with the page.
        if (isEdgeToEdge()) {
            if (prefs.isAppDarkMode()) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    /** True only when Android draws this app edge-to-edge: Android 15+ and the build targets 15+. */
    private boolean isEdgeToEdge() {
        return android.os.Build.VERSION.SDK_INT >= 35 && getApplicationInfo().targetSdkVersion >= 35;
    }

    /** API 30+ code kept in its own class so older phones never load it. */
    @android.annotation.TargetApi(30)
    private static final class SystemBars {
        static void padForSystemBars(View root, java.util.function.Consumer<Boolean> onKeyboardShown) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = insets.getInsets(android.view.WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
                onKeyboardShown.accept(insets.isVisible(android.view.WindowInsets.Type.ime()));
                return insets;
            });
        }
    }

    private GradientDrawable roundedCard(String fillHex, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(fillHex));
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private GradientDrawable borderedBox(String fillHex, String borderHex, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(fillHex));
        gd.setCornerRadius(dp(radiusDp));
        gd.setStroke(dp(1), Color.parseColor(borderHex));
        return gd;
    }

    /** Flat, rounded, ripple-feedback button background — the one consistent button look across every settings screen. */
    private android.graphics.drawable.Drawable rippleRounded(String fillHex, int radiusDp) {
        GradientDrawable base = roundedCard(fillHex, radiusDp);
        android.content.res.ColorStateList rippleColor =
                android.content.res.ColorStateList.valueOf(Color.argb(55, 255, 255, 255));
        return new android.graphics.drawable.RippleDrawable(rippleColor, base, base);
    }

    /** Applies the app's single modern flat-button style (no shadow, ripple feedback, consistent radius/typeface). */
    private void styleModernButton(Button btn, String fillHex) {
        btn.setBackground(rippleRounded(fillHex, 14));
        btn.setAllCaps(false);
        btn.setTextColor(Color.WHITE);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setStateListAnimator(null);
        btn.setElevation(0f);
    }

    static final String EXTRA_OPEN_ADVANCED_SETTINGS = "open_advanced_settings";
    static final String EXTRA_OPEN_THEME_SETTINGS = "open_theme_settings";
    static final String EXTRA_OPEN_SCREEN = "open_screen";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLogger.init(this);
        prefs = new KeyboardPreferences(this);
        prefs.autoSetupLanguagesOnFirstRun(this);
        soundController = new SoundController(this, prefs);
        predictionEngine = new PredictionEngine(this, prefs, true);
        clipboardRepo = new ClipboardRepository(this);
        applyWindowBackground();

        mainFrame = new FrameLayout(this);
        mainFrame.setBackgroundColor(Color.parseColor(dm(PAGE_BG)));
        mainFrame.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        showHomeGboardSettingsMenu();
        openRequestedScreen(getIntent());

        FrameLayout rootContainer = new FrameLayout(this);
        rootContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        toastHost = rootContainer; // outside mainFrame, so rebuilding a page never removes a toast
        rootContainer.addView(mainFrame);
        addFloatingKeyboardTester(rootContainer);
        // Android 15+ draws apps that target it under the status and navigation bars: keep the
        // pages (and the typing area above the keyboard) clear of them. Older builds and older
        // phones are not edge-to-edge, so nothing changes there.
        if (isEdgeToEdge()) SystemBars.padForSystemBars(rootContainer, shown -> {
            if (shown == keyboardShown) return;
            keyboardShown = shown;
            updateBackCallback();
        });
        // Android 16 no longer calls onBackPressed() for apps that target it: back from a
        // sub-page is handled by a back callback, registered only while a sub-page is shown.
        mainFrame.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) { mainFrame.post(MainActivity.this::updateBackCallback); }
            @Override public void onChildViewRemoved(View parent, View child) { }
        });
        setContentView(rootContainer);
        updateBackCallback();
        checkFlavorSwitch();
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_OPEN_ADVANCED_SETTINGS, false)) {
            openAdvancedSettingsScreen();
        } else if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_OPEN_THEME_SETTINGS, false)) {
            openThemeAndStyleScreen();
        }
    }

    /** The keyboard's tools panel can open a page straight away (Themes, Languages, Preferences). */
    private void openRequestedScreen(Intent intent) {
        if (intent == null) return;
        String openScreen = intent.getStringExtra(EXTRA_OPEN_SCREEN);
        if ("themes".equals(openScreen)) openAppearanceScreen();
        else if ("languages".equals(openScreen)) openLanguagesScreen();
        else if ("preferences".equals(openScreen)) openPreferencesScreen();
        else if ("shortcuts".equals(openScreen)) openShortcutsScreen();
        else if (intent.getBooleanExtra(EXTRA_OPEN_ADVANCED_SETTINGS, false)) openAdvancedSettingsScreen();
        else if (intent.getBooleanExtra(EXTRA_OPEN_THEME_SETTINGS, false)) openThemeAndStyleScreen();
    }

    /** Opening the settings while they are open arrives here instead of adding a second copy
     *  (singleTop; singleTask would cancel a Google Play purchase left half way). The app icon
     *  returns to the page that was left; the keyboard opens the home page or its own page. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.hasCategory(Intent.CATEGORY_LAUNCHER)) return;
        closeFloatingTester();
        scrollStack.clear();
        showHomeGboardSettingsMenu();
        openRequestedScreen(intent);
    }

    /** bkey and Plus share one applicationId, so sideloading one over the other replaces the
     *  same installed app rather than adding a second one -- settings/learned words/clipboard
     *  are kept across that replace, but a user doing it might not realize that happened on
     *  purpose. Moving to Plus says so once; moving to bkey shows nothing. */
    private void checkFlavorSwitch() {
        String currentFlavor = BuildConfig.OTP_FEATURES_ENABLED ? "full" : "lite";
        String lastFlavor = prefs.getLastKnownFlavor();
        if (lastFlavor != null && !lastFlavor.equals(currentFlavor) && BuildConfig.OTP_FEATURES_ENABLED) {
            String switchedToName = "bkey Plus";
            // Kept short on purpose so it fits on one line on the toast instead of
            // wrapping to two.
            showCoolToast(trf("تحوّلت إلى %s — إعداداتك وكلماتك محفوظة",
                            "Switched to %s — settings and words kept", switchedToName), true);
        }
        prefs.setLastKnownFlavor(currentFlavor);
    }

    private void addFloatingKeyboardTester(FrameLayout root) {
        floatingTestEdit = new EditText(this);
        floatingTestEdit.setHint(tr("جرّب الكيبورد هنا...", "Try the keyboard here..."));
        floatingTestEdit.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        floatingTestEdit.setHintTextColor(Color.parseColor(dm("#9CA3AF")));
        floatingTestEdit.setTextColor(Color.parseColor(dm("#111827")));
        floatingTestEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        floatingTestEdit.setBackground(borderedBox(dm(CARD_WHITE), dm("#D1D5DB"), 14));
        floatingTestEdit.setPadding(dp(14), dp(10), dp(14), dp(10));
        floatingTestEdit.setElevation(dp(6));
        floatingTestEdit.setVisibility(View.GONE);
        FrameLayout.LayoutParams lpEdit = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpEdit.gravity = Gravity.BOTTOM;
        lpEdit.setMargins(dp(16), 0, dp(16), dp(8));
        floatingTestEdit.setLayoutParams(lpEdit);
        root.addView(floatingTestEdit);

        FrameLayout fab = new FrameLayout(this);
        GradientDrawable fabBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#3B82F6"), Color.parseColor("#2563EB")});
        fabBg.setShape(GradientDrawable.OVAL);
        fabBg.setStroke(dp(1), Color.argb(70, 255, 255, 255));
        fab.setBackground(fabBg);
        fab.setElevation(dp(4));
        fab.setAlpha(0.74f);
        ModernIconView fabIcon = new ModernIconView(this, ModernIconView.ICON_TRY_KEYBOARD, Color.WHITE, Color.TRANSPARENT);
        fabIcon.setStyle(1f, 1.7f);
        FrameLayout.LayoutParams lpFabIcon = new FrameLayout.LayoutParams(dp(34), dp(34));   // a 28dp icon
        lpFabIcon.gravity = Gravity.CENTER;
        fab.addView(fabIcon, lpFabIcon);
        FrameLayout.LayoutParams lpFab = new FrameLayout.LayoutParams((int) (dp(56) * 0.93f), (int) (dp(56) * 0.93f));
        lpFab.gravity = Gravity.BOTTOM | (isRtlUi() ? Gravity.START : Gravity.END);
        lpFab.setMargins(dp(16), 0, dp(16), dp(10));
        fab.setLayoutParams(lpFab);
        fab.setOnClickListener(v -> openFloatingTester());
        root.addView(fab);
        floatingTestFab = fab;

        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (floatingTestEdit.getVisibility() != View.VISIBLE) return;
            Rect visibleFrame = new Rect();
            root.getWindowVisibleDisplayFrame(visibleFrame);
            int screenHeight = root.getRootView().getHeight();
            if (screenHeight <= 0) return;
            int keypadHeight = screenHeight - visibleFrame.bottom;
            boolean keyboardOpen = keypadHeight > screenHeight * 0.15f;

            if (keyboardOpen) {
                // The Activity already uses android:windowSoftInputMode="adjustResize", so the
                // window itself shrinks to end exactly above the keyboard — our view, anchored
                // with gravity=BOTTOM and a small fixed margin, is already glued to it with no
                // extra math needed. (Adding keypadHeight again here used to double-compensate
                // and push the box a whole keyboard-height too high.)
                floatingTesterKeyboardConfirmedOpen = true;
            } else if (floatingTesterKeyboardConfirmedOpen) {
                // The keyboard was genuinely open before and just closed for real
                // (back button or back gesture) — close the tester along with it.
                closeFloatingTester();
            }
            // else: keyboardOpen is false but we never confirmed it open yet — this is just
            // the brief moment right after opening, before the IME reports its real frame.
            // Ignoring it here is what fixes the "box never shows up" race.
        });
    }

    // Turning the phone resizes the window, and for a moment the keyboard looks closed: the try-it
    // box would close itself and take the keyboard with it. After a turn it waits to see the
    // keyboard open again before it closes on its own.
    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        floatingTesterKeyboardConfirmedOpen = false;
    }

    private void openFloatingTester() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        floatingTesterKeyboardConfirmedOpen = false;
        if (quickTestEdit != null) quickTestEdit.setVisibility(View.GONE);
        if (floatingTestFab != null) floatingTestFab.setVisibility(View.GONE);
        floatingTestEdit.setVisibility(View.VISIBLE);
        floatingTestEdit.requestFocus();
        floatingTestEdit.post(() -> {
            if (imm != null) imm.showSoftInput(floatingTestEdit, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    // The try-it button only makes sense once bkey is both enabled and the selected keyboard.
    private void updateFloatingFab() {
        if (floatingTestFab == null || floatingTestEdit == null) return;
        if (floatingTestEdit.getVisibility() == View.VISIBLE) return;
        floatingTestFab.setVisibility(!layoutScreenOpen && isOwnImeEnabled() && isOwnImeSelected() ? View.VISIBLE : View.GONE);
    }

    // The layout page has Done/Cancel in the corner where the floating button sits, and the stats,
    // Support and About pages (with Backup and Error log) have nothing to type: the button is hidden on those pages.
    private boolean layoutScreenOpen = false;

    private void closeFloatingTester() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        floatingTestEdit.setText("");
        floatingTestEdit.setVisibility(View.GONE);
        floatingTestEdit.clearFocus();
        if (imm != null) imm.hideSoftInputFromWindow(floatingTestEdit.getWindowToken(), 0);
        floatingTesterKeyboardConfirmedOpen = false;
        updateFloatingFab();
        if (quickTestEdit != null) quickTestEdit.setVisibility(View.VISIBLE);
    }

    private Object backCallback;
    private boolean backCallbackOn = false;
    private boolean keyboardShown = false;

    /** Registers the back callback while a sub-page is shown and removes it on the home page, so
     *  back on the home page still leaves the app normally. Only where onBackPressed() is no
     *  longer called (Android 16+ with a build that targets it); everywhere else nothing changes.
     *  It is also off while the keyboard is up: a callback registered after the keyboard's own
     *  would get back first and change the page instead of closing the keyboard. */
    private void updateBackCallback() {
        if (android.os.Build.VERSION.SDK_INT < 36 || getApplicationInfo().targetSdkVersion < 36 || mainFrame == null) return;
        boolean onSubPage = mainFrame.getChildCount() > 0 && mainFrame.getChildAt(0) != homeMenuView;
        boolean want = onSubPage && !keyboardShown;
        if (want == backCallbackOn) return;
        if (backCallback == null) backCallback = BackCallbacks.create(this::backFromSubPage);
        if (want) BackCallbacks.register(this, backCallback);
        else BackCallbacks.unregister(this, backCallback);
        backCallbackOn = want;
    }

    private void backFromSubPage() {
        if (mainFrame != null && mainFrame.getChildCount() > 0 && mainFrame.getChildAt(0) != homeMenuView) {
            goBack(currentBack != null ? currentBack : this::showHomeGboardSettingsMenu);
        }
    }

    /** API 33+ back-callback code kept in its own class so older phones never load it. */
    @android.annotation.TargetApi(33)
    private static final class BackCallbacks {
        static Object create(Runnable action) {
            return (android.window.OnBackInvokedCallback) action::run;
        }
        static void register(Activity a, Object cb) {
            a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, (android.window.OnBackInvokedCallback) cb);
        }
        static void unregister(Activity a, Object cb) {
            a.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) cb);
        }
    }

    @Override
    public void onBackPressed() {
        if (mainFrame != null && mainFrame.getChildCount() > 0 && mainFrame.getChildAt(0) != homeMenuView) {
            goBack(currentBack != null ? currentBack : this::showHomeGboardSettingsMenu);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (prefs.isPendingReturnToOtpScreen()) {
            prefs.setPendingReturnToOtpScreen(false);
            if (!BuildConfig.OTP_FEATURES_ENABLED) return;
            openOtpSettingsScreen();
            if (isNotificationAccessGranted()) {
                showCoolToast(tr("تم تفعيل اقتراح رمز التحقق", "Verification code suggestions are on"), false);
            } else {
                showCoolToast(tr("لم يُفعَّل الوصول للإشعارات، فالميزة مطفأة", "Notification access is off, so this feature is off"), true);
            }
            return;
        }

        String accessOff = prefs.takePendingAccessOffCheck();
        if ("otp".equals(accessOff) && BuildConfig.OTP_FEATURES_ENABLED) {
            openOtpSettingsScreen();
            showCoolToast(isNotificationAccessGranted()
                    ? tr("الوصول للإشعارات ما زال مفعّلاً، لكن الميزة مطفأة ولا تُقرأ أي إشعارات", "Notification access is still on, but the feature is off and no notifications are read")
                    : tr("تم إيقاف الوصول للإشعارات", "Notification access is off"), true);
            return;
        }
        if ("photos".equals(accessOff)) {
            // Back from Android settings on the same page: redraw in place, without the slide.
            reopenKeepingScroll(this::openClipboardScreen);
            showCoolToast(ScreenshotClip.hasPermission(this)
                    ? tr("الوصول للصور ما زال مفعّلاً، لكن لقطات الشاشة لم تعد تُحفظ", "Photos access is still on, but screenshots are no longer saved")
                    : tr("تم إيقاف الوصول للصور", "Photos access is off"), true);
            return;
        }

        updateFloatingFab();
        if (mainFrame != null && mainFrame.getChildCount() > 0 && mainFrame.getChildAt(0) == homeMenuView) {
            reopenKeepingScroll(this::showHomeGboardSettingsMenu);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // The system's "choose input method" picker is a dialog window, not a
        // separate Activity, so dismissing it regains focus here without ever
        // calling onResume(). Without this, the enabled/selected state on the
        // home screen stayed stale until the page was closed and reopened.
        if (hasFocus) updateFloatingFab();
        // Rebuilt only when bkey was switched on or off as the current keyboard (that shows or
        // hides the training field); any other return, like pulling down the notifications,
        // keeps the page and whatever is typed in it.
        if (hasFocus && trainScreenView != null && mainFrame != null && mainFrame.getChildCount() > 0
                && mainFrame.getChildAt(0) == trainScreenView && isOwnImeSelected() != trainScreenImeOn) {
            reopenKeepingScroll(this::openCorrectionsAndMemoryScreen);
            return;
        }
        // The home page is already rebuilt in onResume; here only when bkey was enabled or
        // picked from the system's keyboard picker (a dialog, so onResume doesn't run). Pulling
        // down the notifications and back no longer rebuilds the whole page.
        if (hasFocus && mainFrame != null && mainFrame.getChildCount() > 0
                && mainFrame.getChildAt(0) == homeMenuView && currentImeState() != homeImeState) {
            reopenKeepingScroll(this::showHomeGboardSettingsMenu);
        }
    }

    // What the home page showed: bit 1 = bkey enabled, bit 2 = bkey is the current keyboard.
    private int homeImeState = -1;

    private int currentImeState() {
        boolean enabled = isOwnImeEnabled();
        return (enabled ? 1 : 0) + (enabled && isOwnImeSelected() ? 2 : 0);
    }

    private String ownImeId() {
        return new ComponentName(this, BlackBerryImeService.class).flattenToShortString();
    }

    private boolean isOwnImeEnabled() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm == null) return false;
        String myId = ownImeId();
        for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
            if (myId.equals(info.getId())) return true;
        }
        return false;
    }

    private boolean isOwnImeSelected() {
        String current = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return ownImeId().equals(current);
    }

    private void showHomeGboardSettingsMenu() {
        mainFrame.removeAllViews();
        layoutScreenOpen = false;
        updateFloatingFab();

        // The title row is a fixed header outside the ScrollView (like Gboard's own
        // "Gboard settings" header), so it stays in place while the list below scrolls.
        LinearLayout pageContainer = new LinearLayout(this);
        pageContainer.setOrientation(LinearLayout.VERTICAL);
        pageContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        pageContainer.setLayoutDirection(isRtlUi() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        if (isRtlUi()) pageContainer.setTextDirection(View.TEXT_DIRECTION_RTL);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor(dm(PAGE_BG)));
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(6), dp(16), dp(36));

        root.setLayoutDirection(isRtlUi() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        if (isRtlUi()) root.setTextDirection(View.TEXT_DIRECTION_RTL);

        LinearLayout titleRowTop = new LinearLayout(this);
        titleRowTop.setOrientation(LinearLayout.HORIZONTAL);
        titleRowTop.setGravity(Gravity.CENTER_VERTICAL);
        titleRowTop.setBackgroundColor(Color.parseColor(dm(PAGE_BG)));
        // A little lower than the sub-page titles, with the settings below it (Edge-to-edge,
        // the Android 15+ Play build, starts 6dp higher as before).
        titleRowTop.setPadding(dp(16), dp(isEdgeToEdge() ? 30 : 36), dp(16), dp(0));
        titleRowTop.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView pageTitle = new TextView(this);
        pageTitle.setText(BuildConfig.OTP_FEATURES_ENABLED
                ? tr("إعدادات bkey Plus", "bkey Plus settings")
                : tr("إعدادات bkey", "bkey settings"));
        pageTitle.setTextColor(Color.parseColor(dm("#111827")));
        pageTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        pageTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pageTitle.setPadding(dp(6), dp(6), dp(6), dp(16));
        pageTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRowTop.addView(pageTitle);

        boolean darkNow = prefs.isAppDarkMode();
        // A more saturated chip background than the very-pale "#EFF6FF" used for selection
        // highlights elsewhere -- that tint barely differed from the page's own light-gray
        // background, so this button didn't read as a tappable chip at all in light mode.
        ModernIconView themeToggleBtn = new ModernIconView(this,
                ModernIconView.ICON_CRESCENT_MOON,
                Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#DBEAFE")));
        themeToggleBtn.setFilled(darkNow);
        themeToggleBtn.setStyle(0.78f, 2.0f);
        LinearLayout.LayoutParams lpToggle = new LinearLayout.LayoutParams(dp(42), dp(42));
        lpToggle.leftMargin = dp(6);
        lpToggle.rightMargin = dp(6);
        themeToggleBtn.setLayoutParams(lpToggle);
        themeToggleBtn.setTranslationY(-dp(4));
        titleRowTop.setClipChildren(false);
        themeToggleBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            prefs.setAppDarkMode(!prefs.isAppDarkMode());
            applyWindowBackground();
            mainFrame.setBackgroundColor(Color.parseColor(dm(PAGE_BG)));
            reopenKeepingScroll(this::showHomeGboardSettingsMenu);
        });

        // Settings search: the same chip as the dark mode button, just to its left.
        ModernIconView searchBtn = new ModernIconView(this,
                ModernIconView.ICON_SEARCH,
                Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#DBEAFE")));
        searchBtn.setStyle(0.78f, 2.0f);
        LinearLayout.LayoutParams lpSearch = new LinearLayout.LayoutParams(dp(42), dp(42));
        lpSearch.leftMargin = dp(6);
        searchBtn.setLayoutParams(lpSearch);
        searchBtn.setTranslationY(-dp(4));
        searchBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            settingsSearchQuery = "";
            openSettingsSearchScreen();
        });
        if (isRtlUi()) {
            titleRowTop.addView(themeToggleBtn);
            titleRowTop.addView(searchBtn);
        } else {
            titleRowTop.addView(searchBtn);
            titleRowTop.addView(themeToggleBtn);
        }

        pageContainer.addView(titleRowTop);

        boolean imeEnabled = isOwnImeEnabled();
        boolean imeSelected = imeEnabled && isOwnImeSelected();
        homeImeState = (imeEnabled ? 1 : 0) + (imeSelected ? 2 : 0);
        // Step 2: the system keyboard picker opens only from the "Choose keyboard" button, so the
        // page's text stays readable instead of being covered right away.
        updateFloatingFab();

        // Not ready yet: a full setup page instead of the settings (step 1 enable, step 2 choose).
        if (!imeSelected) {
            showSetupPage(imeEnabled ? 2 : 1);
            return;
        }
        lastSetupStep = 0;

        // The in-page test field is gone: the floating button opens the tester instead.
        quickTestEdit = null;
        // Set up already: no status card. The first group sits a little lower in its place.
        View setupGap = new View(this);
        setupGap.setLayoutParams(new LinearLayout.LayoutParams(1, dp(12)));
        root.addView(setupGap);

        LinearLayout group1 = createGroupedWhiteCard();
        group1.addView(createMenuRow(
                ModernIconView.ICON_GLOBE_LANG,
                tr("اللغة", "Language"),
                null,
                true,
                this::openLanguagesScreen
        ));
        group1.addView(createMenuRow(
                ModernIconView.ICON_PALETTE_BRUSH,
                tr("الثيمات", "Themes"),
                null,
                true,
                this::openAppearanceScreen
        ));
        group1.addView(createMenuRow(
                ModernIconView.ICON_EXPAND_CORNERS,
                tr("الحجم والمقاسات", "Size & height"),
                null,
                false,
                this::openSizeScreen
        ));
        root.addView(group1);

        LinearLayout group2 = createGroupedWhiteCard();
        group2.addView(createMenuRow(
                ModernIconView.ICON_SLIDERS_PREFS,
                tr("التفضيلات", "Preferences"),
                null,
                true,
                this::openPreferencesScreen
        ));
        group2.addView(createMenuRow(
                ModernIconView.ICON_TEXT_CORRECTION,
                tr("التصحيح والاقتراحات", "Corrections & suggestions"),
                null,
                true,
                this::openCorrectionsAndMemoryScreen
        ));
        group2.addView(createMenuRow(
                ModernIconView.ICON_HAND_SWIPE,
                tr("إيماءات السحب والأنميشن", "Swipe gestures & animation"),
                null,
                true,
                this::openGesturesScreen
        ));
        group2.addView(createMenuRow(
                ModernIconView.ICON_SOUND_WAVE,
                tr("الصوت والاهتزاز", "Sound & vibration"),
                null,
                true,
                this::openSoundAndVibrationScreen
        ));
        group2.addView(createMenuRow(
                ModernIconView.ICON_EMOJI_SMILE,
                tr("الإيموجي والرموز", "Emojis & symbols"),
                null,
                false,
                this::openEmojiScreen
        ));
        root.addView(group2);

        LinearLayout group3 = createGroupedWhiteCard();
        group3.addView(createMenuRow(
                ModernIconView.ICON_CLIPBOARD_PAD,
                tr("الحافظة الذكية", "Smart clipboard"),
                null,
                true,
                this::openClipboardScreen
        ));
        group3.addView(createMenuRow(
                ModernIconView.ICON_BOLT,
                tr("اختصارات الكلمات", "Word shortcuts"),
                null,
                false,
                this::openShortcutsScreen
        ));
        root.addView(group3);

        LinearLayout groupAdvanced = createGroupedWhiteCard();
        groupAdvanced.addView(createMenuRow(
                ModernIconView.ICON_SETTINGS_GEAR,
                tr("إعدادات متقدمة", "Advanced settings"),
                getAdvancedSettingsSummary(),
                false,
                this::openAdvancedSettingsScreen
        ));
        root.addView(groupAdvanced);

        // Typing stats: its own card, separate from the dictionary and clipboard rows.
        LinearLayout groupStats = createGroupedWhiteCard();
        groupStats.addView(createMenuRow(
                ModernIconView.ICON_STATS,
                tr("إحصائيات الكتابة", "Typing stats"),
                null,
                false,
                this::openStatsScreen
        ));
        root.addView(groupStats);

        LinearLayout group4 = createGroupedWhiteCard();
        group4.addView(createMenuRow(
                ModernIconView.ICON_INFO,
                tr("حول التطبيق والنسخ الاحتياطي", "About & backup"),
                null,
                false,
                this::openAboutScreen
        ));
        root.addView(group4);

        // "Support bkey": only the Google Play build has it (the other builds have no billing).
        if (SupportBilling.isAvailable()) {
            LinearLayout groupSupport = createGroupedWhiteCard();
            groupSupport.addView(createMenuRow(
                    ModernIconView.ICON_HEART,
                    tr("ادعم bkey", "Support bkey"),
                    null,
                    false,
                    this::openSupportScreen
            ));
            root.addView(groupSupport);
        }

        int copyrightYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
        TextView copyrightTv = new TextView(this);
        // The Google Play build names itself and its version on a line of its own ("bkey Play v349").
        String buildLine = "play".equals(BuildConfig.FLAVOR)
                ? "bkey Play v" + BuildConfig.VERSION_NAME.replaceFirst("\\.0$", "") + "\n" : "";
        copyrightTv.setText(buildLine + "© bkey " + copyrightYear + tr(" — مرخّص بموجب GPL-3.0-or-later", " — Licensed under GPL-3.0-or-later"));
        copyrightTv.setTextColor(Color.parseColor(dm("#7D8492")));
        copyrightTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        copyrightTv.setGravity(Gravity.CENTER);
        copyrightTv.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams lpCopyright = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpCopyright.topMargin = dp(18);
        copyrightTv.setLayoutParams(lpCopyright);
        root.addView(copyrightTv);

        scroll.addView(root);
        pageContainer.addView(scroll);
        homeMenuView = pageContainer;
        mainFrame.addView(pageContainer);
        currentBack = null;
        restoreScroll(scroll);
    }

    // ---- Settings search: option titles only (see SettingsSearch), like Android's own Settings.

    // The words in the search field, kept so back from an opened option returns to the results.
    private String settingsSearchQuery = "";

    private void openSettingsSearchScreen() {
        final LinearLayout root = createSubScreenTemplate(tr("البحث في الإعدادات", "Search settings"));

        EditText[] out = new EditText[1];
        LinearLayout field = createFieldPill(ModernIconView.ICON_SEARCH, tr("اسم الإعداد", "Setting name"),
                Color.parseColor(dm("#6B7280")), out);
        field.setBackground(roundedCard(dm(CARD_WHITE), 26));
        LinearLayout.LayoutParams lpF = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpF.bottomMargin = dp(10);
        field.setLayoutParams(lpF);
        root.addView(field);
        final EditText et = out[0];
        et.setSingleLine(true);
        et.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);

        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        final Runnable fill = () -> {
            list.removeAllViews();
            String q = et.getText().toString();
            if (q.trim().isEmpty()) return;
            List<SettingsSearch.Entry> found = SettingsSearch.search(q, this::tr,
                    BuildConfig.OTP_FEATURES_ENABLED, SupportBilling.isAvailable());
            if (found.isEmpty()) {
                TextView none = languageSectionLabel(tr("لا توجد إعدادات بهذا الاسم", "No settings found"));
                none.setGravity(Gravity.CENTER);
                none.setPadding(dp(4), dp(24), dp(4), dp(24));
                list.addView(none);
                return;
            }
            for (SettingsSearch.Entry e : found) list.addView(createSettingsSearchRow(e, et));
        };
        et.setText(settingsSearchQuery);
        et.setSelection(et.length());
        fill.run();
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                settingsSearchQuery = s.toString();
                fill.run();
            }
        });
        if (settingsSearchQuery.isEmpty()) {
            et.requestFocus();
            et.post(() -> {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT);
            });
        }
    }

    /** One result: the option's title, and under it the page it is on. */
    private View createSettingsSearchRow(final SettingsSearch.Entry e, final EditText field) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(roundedCard(dm(CARD_WHITE), 16));
        row.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);
        TextView title = new TextView(this);
        title.setText(SettingsSearch.shownTitle(tr(e.ar, e.en)));
        styleOptionTitle(title);
        row.addView(title);
        if (!e.page) {
            TextView where = new TextView(this);
            where.setText(SettingsSearch.screenTitle(e.screen, this::tr));
            styleOptionSummary(where);
            row.addView(where);
        }
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        row.setForeground(getDrawable(ripple.resourceId));
        row.setClipToOutline(true);
        row.setOnClickListener(v -> {
            soundController.playKeyClick();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(field.getWindowToken(), 0);
            openSettingsSearchResult(e);
        });
        return row;
    }

    private void openSettingsSearchResult(SettingsSearch.Entry e) {
        switch (e.screen) {
            case SettingsSearch.LANGUAGE: openLanguagesScreen(); break;
            case SettingsSearch.THEME: openAppearanceScreen(); break;
            case SettingsSearch.SIZE: openSizeScreen(); break;
            case SettingsSearch.PREFERENCES: openPreferencesScreen(); break;
            case SettingsSearch.CORRECTIONS: openCorrectionsAndMemoryScreen(); break;
            case SettingsSearch.OTP: openOtpSettingsScreen(); break;
            case SettingsSearch.GESTURES: openGesturesScreen(); break;
            case SettingsSearch.SOUND: openSoundAndVibrationScreen(); break;
            case SettingsSearch.EMOJI: openEmojiScreen(); break;
            case SettingsSearch.CLIPBOARD: openClipboardScreen(); break;
            case SettingsSearch.SHORTCUTS: openShortcutsScreen(); break;
            case SettingsSearch.STATS: openStatsScreen(); break;
            case SettingsSearch.ABOUT: openAboutScreen(); break;
            case SettingsSearch.BACKUP: openBackupScreen(); break;
            case SettingsSearch.SUPPORT: openSupportScreen(); break;
            default: return;
        }
        // Back from the opened page returns to the search results, as in Android's Settings.
        currentBack = this::openSettingsSearchScreen;
        if (!e.page) {
            highlightSettingOption(tr(e.ar, e.en), e.foldEn == null ? null : tr(e.foldAr, e.foldEn));
        }
    }

    /** Scrolls the page just opened to the searched option and makes it glow for a moment. An
     *  option inside a folded section opens the fold first. */
    private void highlightSettingOption(final String title, final String foldTitle) {
        if (mainFrame.getChildCount() == 0) return;
        final ScrollView scroll = findScrollViewIn(mainFrame.getChildAt(0));
        if (scroll == null) return;
        scroll.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                View header = foldTitle == null ? null : findOptionTitle(scroll, foldTitle, null);
                while (header != null && !header.hasOnClickListeners()) {
                    header = header.getParent() instanceof View && header.getParent() != scroll
                            ? (View) header.getParent() : null;
                }
                if (header != null && header.getParent() instanceof ViewGroup) {
                    ViewGroup parent = (ViewGroup) header.getParent();
                    int i = parent.indexOfChild(header);
                    View box = i + 1 < parent.getChildCount() ? parent.getChildAt(i + 1) : null;
                    if (box != null && box.getVisibility() != View.VISIBLE) {
                        header.performClick();
                        final View h = header;
                        scroll.postDelayed(() -> glowSettingOption(scroll, title, h), 300);
                        return true;
                    }
                }
                glowSettingOption(scroll, title, header);
                return true;
            }
        });
    }

    private void glowSettingOption(final ScrollView scroll, String title, View foldHeader) {
        View tv = findOptionTitle(scroll, title, foldHeader);
        if (tv == null) tv = foldHeader;
        if (tv == null) return;
        // The option's own card or row: the nearest view around the title that draws a background.
        final View content = scroll.getChildAt(0);
        View row = tv;
        while (row.getBackground() == null && row.getParent() instanceof View && row.getParent() != content) {
            row = (View) row.getParent();
        }
        Rect r = new Rect(0, 0, row.getWidth(), row.getHeight());
        scroll.offsetDescendantRectToMyCoords(row, r);
        scroll.smoothScrollTo(0, Math.max(0, r.top - scroll.getHeight() / 4));

        final View target = row;
        final GradientDrawable glow = new GradientDrawable();
        glow.setColor(Color.parseColor(dm("#2563EB")));
        glow.setCornerRadius(dp(16));
        glow.setBounds(0, 0, target.getWidth(), target.getHeight());
        glow.setAlpha(0);
        target.getOverlay().add(glow);
        android.animation.ValueAnimator pulse = android.animation.ValueAnimator.ofFloat(0f, 1f);
        pulse.setStartDelay(250);
        pulse.setDuration(1600);
        // Two soft pulses, then gone.
        pulse.addUpdateListener(a -> glow.setAlpha((int) (60 * Math.abs(Math.sin(a.getAnimatedFraction() * Math.PI * 2)))));
        pulse.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { target.getOverlay().remove(glow); }
        });
        pulse.start();
    }

    /** The first shown text on the page that is the given title (or starts with it, for a slider
     *  label with its value or a title with a tag after it), skipping one part of the page. */
    private View findOptionTitle(View page, String title, View skip) {
        View exact = findOptionTitle(page, title, skip, true);
        return exact != null ? exact : findOptionTitle(page, title, skip, false);
    }

    private View findOptionTitle(View v, String title, View skip, boolean exact) {
        if (v == skip || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView && !(v instanceof EditText)) {
            String s = ((TextView) v).getText().toString();
            if (exact ? s.equals(title) : s.startsWith(title)) return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findOptionTitle(g.getChildAt(i), title, skip, exact);
                if (found != null) return found;
            }
        }
        return null;
    }

    // The setup step shown last (0 = settings), so the page only plays its entrance once per step.
    private int lastSetupStep = 0;

    /** Full-screen setup page: step 1 turns bkey on, step 2 picks it as the keyboard. */
    private void showSetupPage(final int step) {
        final boolean entrance = lastSetupStep != step;
        final boolean fromStep1 = lastSetupStep == 1 && step == 2;
        lastSetupStep = step;
        pendingScrollY = 0;
        returningBack = false;
        skipNavAnim = false;

        FrameLayout page = new FrameLayout(this);
        page.setBackgroundColor(Color.parseColor(dm(PAGE_BG)));
        page.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.setLayoutDirection(isRtlUi() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(22), dp(isEdgeToEdge() ? 18 : 26), dp(22), dp(28));
        col.setLayoutDirection(isRtlUi() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        if (isRtlUi()) col.setTextDirection(View.TEXT_DIRECTION_RTL);
        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Step label and a two-part progress bar.
        TextView kicker = new TextView(this);
        kicker.setText(step == 1 ? tr("الخطوة 1 من 2", "Step 1 of 2") : tr("الخطوة 2 من 2", "Step 2 of 2"));
        kicker.setTextColor(Color.parseColor(dm("#2563EB")));
        kicker.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        kicker.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(kicker);

        LinearLayout bars = new LinearLayout(this);
        bars.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpBars = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        lpBars.topMargin = dp(10);
        lpBars.bottomMargin = dp(22);
        View[] fills = new View[2];
        for (int i = 0; i < 2; i++) {
            FrameLayout track = new FrameLayout(this);
            track.setBackground(roundedCard(dm("#D2D9E3"), 3));
            LinearLayout.LayoutParams lpT = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i == 0) lpT.setMarginEnd(dp(6));
            View f = new View(this);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{Color.parseColor("#2563EB"), Color.parseColor("#3B82F6")});
            g.setCornerRadius(dp(3));
            f.setBackground(g);
            f.setVisibility(i < step ? View.VISIBLE : View.INVISIBLE);
            track.addView(f, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            fills[i] = f;
            bars.addView(track, lpT);
        }
        col.addView(bars, lpBars);

        // The picture, text and button sit together in the middle of the page, as on Gboard.
        col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        final SetupHeroView hero = new SetupHeroView(this, step);
        LinearLayout.LayoutParams lpHero = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(250));
        hero.setElevation(dp(6));
        col.addView(hero, lpHero);

        TextView title = new TextView(this);
        title.setText(step == 1 ? tr("فعّل bkey", "Turn on bkey") : tr("اختر bkey", "Choose bkey"));
        title.setTextColor(Color.parseColor(dm("#111827")));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lpTitle = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpTitle.topMargin = dp(22);
        col.addView(title, lpTitle);

        TextView sub = new TextView(this);
        sub.setText(step == 1
                ? tr("شغّل bkey من قائمة لوحات المفاتيح في جهازك. لن يستغرق ذلك سوى لحظة.",
                     "Switch bkey on in your phone's keyboard list. It only takes a moment.")
                : tr("تم تفعيل bkey. اختره الآن كلوحة المفاتيح لتبدأ الكتابة به.",
                     "bkey is on. Now pick it as your keyboard to start typing with it."));
        sub.setTextColor(Color.parseColor(dm("#6B7280")));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        sub.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams lpSub = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpSub.topMargin = dp(8);
        col.addView(sub, lpSub);

        final TextView cta = createSetupButton(step == 1 ? tr("تفعيل الكيبورد", "Enable keyboard") : tr("اختيار الكيبورد", "Choose keyboard"));
        LinearLayout.LayoutParams lpCta = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lpCta.topMargin = dp(24);
        col.addView(cta, lpCta);
        // Same actions as the old setup card.
        cta.setOnClickListener(v -> {
            soundController.playKeyClick();
            if (step == 1) {
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
            } else {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showInputMethodPicker();
            }
        });

        TextView note = new TextView(this);
        note.setText(step == 1
                ? tr("يعرض أندرويد تنبيهاً قياسياً عند تفعيل أي لوحة مفاتيح.", "Android shows a standard notice when you turn on any keyboard.")
                : tr("يمكنك التبديل بين لوحات المفاتيح في أي وقت.", "You can switch keyboards anytime."));
        note.setTextColor(Color.parseColor(dm("#7D8492")));
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        note.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpNote = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpNote.topMargin = dp(12);
        col.addView(note, lpNote);

        col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        homeMenuView = page;
        mainFrame.addView(page);
        currentBack = null;

        boolean animOn = true;
        try {
            animOn = Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
        } catch (Exception ignored) {
        }
        if (!entrance || !animOn) return;

        android.view.animation.Interpolator out = new android.view.animation.DecelerateInterpolator(2.2f);
        if (fromStep1) {
            // Coming from step 1: the second part of the bar fills in from the start.
            final View f2 = fills[1];
            f2.setPivotX(isRtlUi() ? Float.MAX_VALUE : 0f);
            f2.setScaleX(0f);
            f2.post(() -> {
                f2.setPivotX(isRtlUi() ? f2.getWidth() : 0f);
                f2.animate().scaleX(1f).setStartDelay(250).setDuration(650).setInterpolator(out).start();
            });
        }
        hero.setAlpha(0f);
        hero.setScaleX(0.9f);
        hero.setScaleY(0.9f);
        hero.setTranslationY(dp(18));
        hero.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setStartDelay(60).setDuration(620)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();
        View[] rise = {kicker, bars, title, sub, cta, note};
        long[] delays = {0, 40, 200, 270, 360, 430};
        for (int i = 0; i < rise.length; i++) {
            rise[i].setAlpha(0f);
            rise[i].setTranslationY(dp(22));
            rise[i].animate().alpha(1f).translationY(0f).setStartDelay(delays[i]).setDuration(520)
                    .setInterpolator(out).start();
        }
    }

    /** The big setup button: a blue pill with a small press-in when touched. */
    private TextView createSetupButton(String label) {
        final float density = getResources().getDisplayMetrics().density;
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.parseColor("#2563EB"), Color.parseColor("#3B82F6")});
        g.setCornerRadius(dp(29));
        b.setBackground(g);
        b.setElevation(4f * density);
        b.setClickable(true);
        b.setOnTouchListener((v, e) -> {
            if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
            } else if (e.getAction() == android.view.MotionEvent.ACTION_UP
                    || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(160)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
            }
            return false;
        });
        return b;
    }

    private String getThemeAndStyleSummary() {
        String th = prefs.getRawThemeMode() == KeyboardPreferences.THEME_AUTO ? tr("الثيم التلقائي", "Auto theme")
                : prefs.getThemeMode() == KeyboardPreferences.THEME_GBOARD_WHITE ? tr("الثيم الافتراضي", "Default theme")
                : prefs.getThemeMode() == KeyboardPreferences.THEME_MIDNIGHT_SLATE ? tr("الثيم الكحلي", "Midnight theme")
                : prefs.getThemeMode() == KeyboardPreferences.THEME_FOREST_GREEN ? tr("الثيم الأخضر", "Forest theme")
                : prefs.getThemeMode() == KeyboardPreferences.THEME_GRADIENT ? tr("الثيم المتدرج", "Gradient theme")
                : prefs.getThemeMode() == KeyboardPreferences.THEME_NEO_RGB_LED ? tr("ثيم Neo RGB LED", "Neo RGB LED theme")
                : prefs.getThemeMode() == KeyboardPreferences.THEME_NEO ? tr("ثيم النيون", "Neon theme")
                : prefs.getThemeMode() == KeyboardPreferences.THEME_DYNAMIC ? tr("الثيم الديناميكي", "Dynamic theme")
                : prefs.getThemeMode() == KeyboardPreferences.THEME_SILVER ? tr("الثيم الفضي", "Silver theme")
                : tr("ثيم bkey الأسود", "bkey black theme");
        String[] styleSummariesAr = {"شكل bkey الكلاسيكي", "شكل bkey الحديث", "شكل كبسولات عصرية",
                "الشكل الافتراضي", "شكل bkey بدون إطار", "شكل كبسولات عصرية", "شكل بإطار خفيف", "شكل أزرار ثلاثية الأبعاد",
                "شكل بارز ناعم", "شكل دوائر", "شكل زجاجي", "شكل دائري Belka"};
        String[] styleSummariesEn = {"Classic bkey", "bkey modern", "Modern pill",
                "Default shape", "bkey borderless", "Modern pill", "Light outline", "3D keycaps",
                "Soft raised", "Circles", "Glass", "Belka rounded"};
        String[] styleSummaries = tr(styleSummariesAr, styleSummariesEn);
        int styleIdx = prefs.getKeyboardStyle();
        String st = (styleIdx >= 0 && styleIdx < styleSummaries.length) ? styleSummaries[styleIdx] : styleSummaries[0];
        return th + " • " + st;
    }

    private String getAdvancedSettingsSummary() {
        List<String> active = new ArrayList<>();
        if (prefs.isAdvancedVoiceTypingEnabled()) active.add(tr("إملاء صوتي متقدم", "Advanced voice"));
        if (prefs.isRoundedKeysBelkaEnabled()) active.add(tr("أزرار دائرية", "Rounded keys"));
        if (prefs.isFrequentlyUsedEmojisEnabled()) active.add(tr("إيموجي متكررة", "Frequent emojis"));
        if (active.isEmpty()) return tr("الوضع الأساسي", "Standard mode");
        return String.join(" • ", active);
    }

    /** Rounded input pill with a leading icon, shared by the training, shortcut and search fields. */
    private LinearLayout createFieldPill(int iconType, String hint, int accent, EditText[] out) {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(borderedBox(dm("#EDF0F5"), dm("#D2D9E3"), 22));
        pill.setPadding(dp(14), dp(2), dp(14), dp(2));
        ModernIconView ic = new ModernIconView(this, iconType, accent, Color.TRANSPARENT);
        ic.setStyle(0.9f, 1.4f);
        ic.setLayoutParams(new LinearLayout.LayoutParams(dp(22), dp(22)));
        pill.addView(ic);
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        et.setHintTextColor(Color.parseColor(dm("#7D8492")));
        et.setTextColor(Color.parseColor(dm("#111827")));
        et.setBackground(null);
        et.setPadding(dp(10), dp(12), dp(4), dp(12));
        et.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pill.addView(et);
        out[0] = et;
        return pill;
    }

    /** Full-width gradient button with a white icon, the same shape language as the action cards. */
    private View createGradientButton(int iconType, String text, int from, int to, View.OnClickListener onClick) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{from, to});
        bg.setCornerRadius(dp(22));
        b.setBackground(bg);
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        ModernIconView ic = new ModernIconView(this, iconType, Color.WHITE, Color.TRANSPARENT);
        ic.setStyle(0.9f, 1.4f);
        LinearLayout.LayoutParams lpi = new LinearLayout.LayoutParams(dp(22), dp(22));
        lpi.setMarginEnd(dp(8));
        ic.setLayoutParams(lpi);
        b.addView(ic);
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        b.addView(t);
        b.setOnClickListener(onClick);
        return b;
    }

    /** Title line of a settings option row: one size and colour on every screen. */
    private void styleOptionTitle(TextView t) {
        t.setTextColor(Color.parseColor(dm("#1F2937")));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
    }

    /** Grey line under an option's title: darker, larger and more open than before, for clarity. */
    private void styleOptionSummary(TextView t) {
        t.setTextColor(Color.parseColor(dm("#4B5563")));
        styleOptionSummarySize(t);
    }

    /** Size, line spacing and tracking of a summary line, for lines that keep their own colour. */
    private void styleOptionSummarySize(TextView t) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setLineSpacing(0f, 1.2f);
        t.setLetterSpacing(0.018f);
        t.setPadding(0, dp(2), 0, 0);
    }

    /**
     * A group like Gboard's settings: a blue title, then the tiles that belong together joined
     * into one card (round corners only at the top of the first and the bottom of the last, a
     * thin gap between them).
     */
    private void addGroup(LinearLayout root, String title, View... tiles) {
        TextView header = new TextView(this);
        header.setText(title);
        header.setTextColor(Color.parseColor(dm("#2563EB")));
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        header.setPaddingRelative(dp(16), dp(14), dp(16), dp(8));
        root.addView(header);
        int n = tiles.length;
        for (int i = 0; i < n; i++) {
            View t = tiles[i];
            float top = i == 0 ? dp(16) : dp(4);
            float bottom = i == n - 1 ? dp(16) : dp(4);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor(dm(CARD_WHITE)));
            bg.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
            t.setBackground(bg);
            ViewGroup.LayoutParams raw = t.getLayoutParams();
            LinearLayout.LayoutParams lp = raw instanceof LinearLayout.LayoutParams
                    ? (LinearLayout.LayoutParams) raw
                    : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = 0;
            lp.leftMargin = 0;
            lp.rightMargin = 0;
            lp.setMarginStart(0);
            lp.setMarginEnd(0);
            lp.bottomMargin = i == n - 1 ? dp(8) : dp(2);
            t.setLayoutParams(lp);
            root.addView(t);
        }
    }

    /** Rounds a group row's top and/or bottom corners like {@link #addGroup} does. */
    private void setGroupTileCorners(View t, boolean roundTop, boolean roundBottom) {
        float top = roundTop ? dp(16) : dp(4);
        float bottom = roundBottom ? dp(16) : dp(4);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(dm(CARD_WHITE)));
        bg.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
        t.setBackground(bg);
    }

    private LinearLayout createGroupedWhiteCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedCard(dm(CARD_WHITE), 20));
        // Clips each row's press ripple to the card's own rounded corners
        // (so the first/last row's highlight doesn't stick out past them).
        card.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(16);
        card.setLayoutParams(lp);
        return card;
    }

    private int menuAccent(int iconType) {
        switch (iconType) {
            case ModernIconView.ICON_GLOBE_LANG: return Color.parseColor("#0EA5E9");
            case ModernIconView.ICON_PALETTE_BRUSH:
            case ModernIconView.ICON_THEME_PALETTE: return Color.parseColor("#EC4899");
            case ModernIconView.ICON_TEXT_CORRECTION: return Color.parseColor("#10B981");
            case ModernIconView.ICON_HAND_SWIPE:
            case ModernIconView.ICON_GESTURE_SWIPE: return Color.parseColor("#8B5CF6");
            case ModernIconView.ICON_SOUND_WAVE: return Color.parseColor("#6366F1");
            case ModernIconView.ICON_EMOJI_SMILE: return Color.parseColor("#F59E0B");
            case ModernIconView.ICON_SLIDERS_PREFS: return Color.parseColor("#64748B");
            case ModernIconView.ICON_CLIPBOARD_PAD: return Color.parseColor("#14B8A6");
            case ModernIconView.ICON_BOLT: return Color.parseColor("#F97316");
            case ModernIconView.ICON_STATS: return Color.parseColor("#3B82F6");
            case ModernIconView.ICON_EXPAND_CORNERS:
            case ModernIconView.ICON_REFRESH_UPDATE: return Color.parseColor("#22C55E");
            case ModernIconView.ICON_BACKUP: return Color.parseColor("#0891B2");
            case ModernIconView.ICON_SHARE: return Color.parseColor("#0EA5E9");
            case ModernIconView.ICON_INFO: return Color.parseColor("#64748B");
            case ModernIconView.ICON_HEART: return Color.parseColor("#EF4444");
            case ModernIconView.ICON_SHIELD_CHECK: return Color.parseColor("#10B981");
            case ModernIconView.ICON_STAR: return Color.parseColor("#F59E0B");
            case ModernIconView.ICON_SPARKLE: return Color.parseColor("#8B5CF6");
            case ModernIconView.ICON_SETTINGS_GEAR: return Color.parseColor("#EF4444");
            default: return Color.parseColor(dm("#5F6368"));
        }
    }

    private View createMenuRow(int iconType, String title, String subtitle, boolean showBottomDivider, final Runnable onClick) {
        return createMenuRow(iconType, title, subtitle, showBottomDivider, onClick, null);
    }

    /** Same as the 5-arg overload, but with an optional out-param to grab a live reference to
     *  the subtitle TextView (e.g. to update a word count in place after a clear action,
     *  instead of rebuilding the whole row/screen). Pass null to behave exactly like before. */
    private View createMenuRow(int iconType, String title, String subtitle, boolean showBottomDivider, final Runnable onClick, TextView[] subtitleOut) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // No-subtitle rows get extra vertical padding (vs. the subtitle rows'
        // dp(16)) so they read as a comfortably tall row with the title
        // centered in it, not just a cramped single line. Padding stays
        // symmetric top/bottom either way, so the title keeps centering
        // exactly in the middle of the row.
        int vPad = (subtitle != null && !subtitle.isEmpty()) ? dp(16) : dp(24);
        row.setPadding(dp(18), vPad, dp(18), vPad);

        // Soft tinted tile behind each icon: one accent per feature, drawn in that
        // accent over a ~16% tint of it, so rows are easy to tell apart at a glance.
        int accent = menuAccent(iconType);
        ModernIconView iconInner = new ModernIconView(this, iconType, accent, Color.TRANSPARENT);
        iconInner.setStyle(1f, 1.5f);
        iconInner.setLayoutParams(new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        FrameLayout icon = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable tile = new android.graphics.drawable.GradientDrawable();
        tile.setColor(Color.argb(42, Color.red(accent), Color.green(accent), Color.blue(accent)));
        tile.setCornerRadius(dp(13));
        icon.setBackground(tile);
        icon.addView(iconInner);
        LinearLayout.LayoutParams lpIcon = new LinearLayout.LayoutParams(dp(44), dp(44));
        lpIcon.setMarginStart(0);
        lpIcon.setMarginEnd(dp(14));
        icon.setLayoutParams(lpIcon);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        styleOptionTitle(titleTv);

        textCol.addView(titleTv);
        if (subtitle != null && !subtitle.isEmpty()) {
            // Omitted entirely (not just left blank) when there's no subtitle text,
            // so the title sits vertically centered in the row instead of leaving
            // an empty gap below it.
            TextView subTv = new TextView(this);
            subTv.setText(subtitle);
            styleOptionSummary(subTv);
            textCol.addView(subTv);
            if (subtitleOut != null) subtitleOut[0] = subTv;
        }

        row.addView(icon);
        row.addView(textCol);
        row.setClickable(true);
        row.setFocusable(true);
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        row.setBackgroundResource(ripple.resourceId);
        row.setOnClickListener(v -> {
            captureTitleForTransition(titleTv);
            onClick.run();
        });
        wrapper.addView(row);

        if (showBottomDivider) {
            View div = new View(this);
            div.setBackgroundColor(Color.parseColor(dm("#EDEFF2")));
            div.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
            wrapper.addView(div);
        }

        return wrapper;
    }

    /** A group tile that opens another screen: title, optional grey line, and a chevron. */
    private View createNavTile(String title, String subtitle, final Runnable onClick) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView titleTv = new TextView(this);
        titleTv.setText(title);
        styleOptionTitle(titleTv);
        textCol.addView(titleTv);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(this);
            sub.setText(subtitle);
            styleOptionSummary(sub);
            textCol.addView(sub);
        }
        card.addView(textCol);

        View chevron = greyIcon(R.drawable.ms_expand_more);
        boolean rtl = getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        chevron.setRotation(rtl ? 90f : -90f);
        LinearLayout.LayoutParams lpChevron = new LinearLayout.LayoutParams(dp(24), dp(24));
        lpChevron.setMarginStart(dp(16));
        chevron.setLayoutParams(lpChevron);
        card.addView(chevron);

        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        card.setForeground(getDrawable(ripple.resourceId));
        card.setClipToOutline(true);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> {
            captureTitleForTransition(titleTv);
            onClick.run();
        });
        return card;
    }

    private LinearLayout createSubScreenTemplate(String screenTitle) {
        return createSubScreenTemplate(screenTitle, this::showHomeGboardSettingsMenu);
    }

    private LinearLayout createSubScreenTemplate(String screenTitle, final Runnable onBack) {
        if (!returningBack) scrollStack.push(currentScrollY());
        currentBack = onBack;
        mainFrame.removeAllViews();
        if (layoutScreenOpen) {
            layoutScreenOpen = false;
            updateFloatingFab();
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor(dm(PAGE_BG)));
        scroll.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(18), dp(16), dp(36));
        root.setLayoutDirection(isRtlUi() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        if (isRtlUi()) root.setTextDirection(View.TEXT_DIRECTION_RTL);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(4), dp(4), dp(4), dp(16));

        TextView titleTv = new TextView(this);
        titleTv.setText(screenTitle);
        titleTv.setTextColor(Color.parseColor(dm("#111827")));
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lpTitle = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpTitle.leftMargin = dp(12);
        titleTv.setLayoutParams(lpTitle);

        topBar.addView(titleTv);
        root.addView(topBar);

        scroll.addView(root);
        mainFrame.addView(scroll);
        restoreScroll(scroll);
        playScreenEnter(root, titleTv);
        return root;
    }

    // ---- Screen-enter transition: the row title glides into the new screen's header
    // and the cards rise in one after another. Text only; icons stay put.
    private float[] pendingTitleSrc; // left, right, top (window px), text size px
    private CharSequence pendingTitleText;
    private long pendingTitleTime;

    private void captureTitleForTransition(TextView tv) {
        try {
            int[] loc = new int[2];
            tv.getLocationInWindow(loc);
            pendingTitleSrc = new float[]{loc[0], loc[0] + tv.getWidth(), loc[1], tv.getTextSize()};
            pendingTitleText = tv.getText();
            pendingTitleTime = android.os.SystemClock.uptimeMillis();
        } catch (Exception e) {
            pendingTitleSrc = null;
        }
    }

    private void playScreenEnter(final LinearLayout root, final TextView titleTv) {
        final float[] src = pendingTitleSrc;
        final CharSequence srcText = pendingTitleText;
        final boolean fresh = src != null
                && android.os.SystemClock.uptimeMillis() - pendingTitleTime < 800;
        pendingTitleSrc = null;
        if (returningBack || !fresh) return;

        // Cards rise in, one after another (the first child is the title bar). The caller adds
        // the cards after this template returns, so wait for the first draw to see them.
        root.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                final android.view.animation.Interpolator decel = new android.view.animation.DecelerateInterpolator(1.6f);
                for (int i = 1; i < root.getChildCount(); i++) {
                    View c = root.getChildAt(i);
                    // Fade back to the card's own alpha, so a greyed-out (disabled) card stays grey.
                    // A card at 0 is waiting for its own fade-in, which this one replaces: show it fully.
                    float target = c.getAlpha() > 0f ? c.getAlpha() : 1f;
                    c.setAlpha(0f);
                    c.setTranslationY(dp(26));
                    c.animate().alpha(target).translationY(0f)
                            .setStartDelay(70L + 45L * Math.min(i - 1, 7))
                            .setDuration(300).setInterpolator(decel).start();
                }
                return true;
            }
        });

        titleTv.setAlpha(0f);
        titleTv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                titleTv.getViewTreeObserver().removeOnPreDrawListener(this);
                try {
                    final boolean rtl = titleTv.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                    int[] tl = new int[2];
                    titleTv.getLocationInWindow(tl);
                    int[] ml = new int[2];
                    mainFrame.getLocationInWindow(ml);
                    final int w = Math.max(titleTv.getWidth(), 1);
                    final TextView ghost = new TextView(MainActivity.this);
                    ghost.setText(srcText);
                    ghost.setTextColor(titleTv.getCurrentTextColor());
                    ghost.setTextSize(TypedValue.COMPLEX_UNIT_PX, titleTv.getTextSize());
                    ghost.setTypeface(titleTv.getTypeface());
                    ghost.setLayoutDirection(titleTv.getLayoutDirection());
                    ghost.setTextDirection(titleTv.getTextDirection());
                    ghost.setSingleLine(true);
                    // Pinned to the frame's top-left: in a right-to-left page the default START
                    // gravity would place it at the right edge, and the translations below (which
                    // count from the left) would push it off-screen before it snaps into place.
                    ghost.setLayoutParams(new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP | Gravity.LEFT));
                    ghost.setPivotX(rtl ? w : 0f);
                    ghost.setPivotY(0f);
                    float tgtStartX = rtl ? tl[0] + w : tl[0];
                    float srcStartX = rtl ? src[1] : src[0];
                    float endX = tgtStartX - (rtl ? w : 0f) - ml[0];
                    float startX = srcStartX - (rtl ? w : 0f) - ml[0];
                    float endY = tl[1] - ml[1];
                    float startY = src[2] - ml[1];
                    float scale0 = Math.max(0.5f, Math.min(1f, src[3] / Math.max(titleTv.getTextSize(), 1f)));
                    ghost.setTranslationX(startX);
                    ghost.setTranslationY(startY);
                    ghost.setScaleX(scale0);
                    ghost.setScaleY(scale0);
                    mainFrame.addView(ghost);
                    // The destination is re-read on every frame, so a late layout change (insets,
                    // scroll, cards being added) can't leave the ghost off by a few pixels when it lands.
                    final float fStartX = startX, fStartY = startY, fScale0 = scale0;
                    final boolean fRtl = rtl;
                    android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
                    va.setDuration(340);
                    va.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0.4f, 1f));
                    final int[] liveT = new int[2];
                    final int[] liveM = new int[2];
                    va.addUpdateListener(anim -> {
                        float f = (float) anim.getAnimatedValue();
                        titleTv.getLocationInWindow(liveT);
                        mainFrame.getLocationInWindow(liveM);
                        float ex = liveT[0] - liveM[0];
                        float ey = liveT[1] - liveM[1];
                        ghost.setTranslationX(fStartX + (ex - fStartX) * f);
                        ghost.setTranslationY(fStartY + (ey - fStartY) * f);
                        float sc = fScale0 + (1f - fScale0) * f;
                        ghost.setScaleX(sc);
                        ghost.setScaleY(sc);
                    });
                    va.addListener(new android.animation.AnimatorListenerAdapter() {
                        @Override public void onAnimationEnd(android.animation.Animator a) {
                            titleTv.setAlpha(1f);
                            mainFrame.removeView(ghost);
                        }
                    });
                    va.start();
                    // Safety net: never leave the real title hidden.
                    titleTv.postDelayed(() -> titleTv.setAlpha(1f), 800);
                } catch (Exception e) {
                    titleTv.setAlpha(1f);
                }
                return true;
            }
        });
    }

    private void openErrorLogScreen() {
        LinearLayout root = createSubScreenTemplate(tr("سجل الأخطاء", "Error log"), this::openAboutScreen);
        layoutScreenOpen = true;
        updateFloatingFab();

        String logText = AppLogger.readLog(this);
        boolean empty = logText == null || logText.trim().isEmpty();

        TextView bodyTv = new TextView(this);
        bodyTv.setText(empty
                ? tr("ولا خطأ مسجّل لحد الآن", "No errors logged yet")
                : logText);
        bodyTv.setTextIsSelectable(true);
        bodyTv.setTextColor(Color.parseColor(dm("#1F2937")));
        bodyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        bodyTv.setTypeface(Typeface.MONOSPACE);
        bodyTv.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bodyTv.setTextDirection(View.TEXT_DIRECTION_LTR);
        bodyTv.setBackground(roundedCard(dm(CARD_WHITE), 16));
        bodyTv.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams lpBody = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpBody.bottomMargin = dp(14);
        bodyTv.setLayoutParams(lpBody);
        root.addView(bodyTv);

        if (!empty) {
            LinearLayout btnRow = new LinearLayout(this);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);

            TextView shareBtn = new TextView(this);
            shareBtn.setText(tr("📧 إرسال للمطوّر", "📧 Email developer"));
            shareBtn.setTextColor(Color.WHITE);
            shareBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            shareBtn.setGravity(Gravity.CENTER);
            shareBtn.setBackground(roundedCard(dm("#2563EB"), 12));
            shareBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams lpShare = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lpShare.setMarginEnd(dp(8));
            shareBtn.setLayoutParams(lpShare);
            shareBtn.setOnClickListener(v -> {
                try {
                    Intent send = new Intent(Intent.ACTION_SENDTO);
                    send.setData(android.net.Uri.parse("mailto:"));
                    send.putExtra(Intent.EXTRA_EMAIL, new String[]{"lvl60me@gmail.com"});
                    send.putExtra(Intent.EXTRA_SUBJECT, "bkey - " + tr("تقرير خطأ", "Error report"));
                    send.putExtra(Intent.EXTRA_TEXT, AppLogger.readLog(this));
                    startActivity(Intent.createChooser(send, tr("إرسال سجل الأخطاء", "Send error log")));
                } catch (Exception e) {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT, AppLogger.readLog(this));
                    startActivity(Intent.createChooser(send, tr("مشاركة سجل الأخطاء", "Share error log")));
                }
            });
            btnRow.addView(shareBtn);

            TextView clearBtn = new TextView(this);
            clearBtn.setText(tr("🗑️ مسح", "🗑️ Clear"));
            clearBtn.setTextColor(Color.parseColor(dm("#B91C1C")));
            clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            clearBtn.setGravity(Gravity.CENTER);
            clearBtn.setBackground(roundedCard(dm("#FEE2E2"), 12));
            clearBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams lpClear = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lpClear.setMarginStart(dp(8));
            clearBtn.setLayoutParams(lpClear);
            clearBtn.setOnClickListener(v -> {
                AppLogger.clearLog(this);
                openErrorLogScreen();
            });
            btnRow.addView(clearBtn);

            root.addView(btnRow);
        }
    }

    private interface SwitchListener {
        void onToggle(boolean checked);
    }

    private View createClipRetentionTile() {
        final int[] values = {1, 24, 168, 720, KeyboardPreferences.CLIP_RETENTION_NEVER};
        final String[] labels = {
                tr("ساعة واحدة", "1 hour"),
                tr("24 ساعة", "24 hours"),
                tr("7 أيام", "7 days"),
                tr("30 يوماً", "30 days"),
                tr("أبداً", "Never")};
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedCard(dm(CARD_WHITE), 16));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);

        TextView title = new TextView(this);
        // The screenshot-to-clipboard feature doesn't exist at all in the
        // bkey (lite) build (no photos/storage permission there), so its
        // retention-settings title shouldn't mention it either.
        title.setText(BuildConfig.OTP_FEATURES_ENABLED
                ? tr("حذف نصوص الحافظة ولقطة الشاشة تلقائياً", "Auto-delete old clipboard items & screenshot")
                : tr("حذف نصوص الحافظة تلقائياً", "Auto-delete old clipboard items"));
        styleOptionTitle(title);
        card.addView(title);

        final TextView value = new TextView(this);
        styleOptionSummary(value);
        card.addView(value);
        final Runnable refresh = () -> {
            int cur = prefs.getClipRetentionHours();
            String label = labels[1];
            for (int i = 0; i < values.length; i++) if (values[i] == cur) label = labels[i];
            value.setText(tr("المدة: ", "Keep for: ") + label
                    + tr("  (المثبّت لا يُحذف)", "  (pinned items are kept)"));
        };
        refresh.run();

        card.setOnClickListener(v -> {
            int cur = prefs.getClipRetentionHours();
            int sel = 1;
            for (int i = 0; i < values.length; i++) if (values[i] == cur) sel = i;
            new android.app.AlertDialog.Builder(this)
                    .setTitle(BuildConfig.OTP_FEATURES_ENABLED
                            ? tr("حذف النصوص ولقطة الشاشة القديمة", "Auto-delete old items & screenshot")
                            : tr("حذف النصوص القديمة", "Auto-delete old items"))
                    .setSingleChoiceItems(labels, sel, (d, which) -> {
                        prefs.setClipRetentionHours(values[which]);
                        refresh.run();
                        d.dismiss();
                    })
                    .show();
        });
        return card;
    }

    private void setAutoCorrectStrongTileEnabled(View tile, boolean enabled) {
        tile.setAlpha(enabled ? 1f : 0.5f);
        if (tile instanceof ViewGroup && ((ViewGroup) tile).getChildCount() > 1) {
            ((ViewGroup) tile).getChildAt(1).setEnabled(enabled);
        }
    }

    private View createSwitchTile(String title, String subtitle, boolean checked, final SwitchListener listener) {
        return createSwitchTile(title, subtitle, checked, true, listener);
    }

    private View createSwitchTile(String title, String subtitle, boolean checked, boolean enabled, final SwitchListener listener) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundedCard(dm(CARD_WHITE), 16));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(6);
        card.setLayoutParams(lp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        styleOptionTitle(titleTv);
        textCol.addView(titleTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(this);
            sub.setText(subtitle);
            styleOptionSummary(sub);
            textCol.addView(sub);
        }

        ModernToggleSwitch sw = new ModernToggleSwitch(this);
        sw.setColors(
                Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#D1D5DB")),
                Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#9CA3AF")));
        sw.setChecked(checked);
        sw.setEnabled(enabled);
        sw.setOnToggleListener(listener::onToggle);
        LinearLayout.LayoutParams lpSw = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        // Clear room between the text and the switch (on the correct side in RTL too).
        lpSw.setMarginStart(dp(48)); // room between the text and the switch, like Android's own settings
        sw.setLayoutParams(lpSw);

        card.addView(textCol);
        card.addView(sw);
        if (!enabled) card.setAlpha(0.5f);
        return card;
    }

    public interface SingleChoiceCallback {
        void onSelected(int index);
    }

    /** Modern selectable-card list (highlighted card + check-circle) — replaces plain radio buttons everywhere they were used. */
    private LinearLayout createExclusiveRadioList(String[] options, int selectedIndex, final SingleChoiceCallback callback) {
        return createExclusiveRadioList(options, selectedIndex, callback, false);
    }

    /** compact: tighter rows, for long lists that belong together (the sound tones). */
    private LinearLayout createExclusiveRadioList(String[] options, int selectedIndex, final SingleChoiceCallback callback,
                                                  boolean compact) {
        LinearLayout listLayout = new LinearLayout(this);
        listLayout.setOrientation(LinearLayout.VERTICAL);
        final List<LinearLayout> rows = new ArrayList<>();
        final List<TextView> labels = new ArrayList<>();
        final List<RadioCheckView> checks = new ArrayList<>();

        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            boolean sel = (i == selectedIndex);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(roundedCard(sel ? dm("#EFF6FF") : dm(CARD_WHITE), 12));
            row.setPadding(dp(14), dp(compact ? 9 : 12), dp(14), dp(compact ? 9 : 12));
            LinearLayout.LayoutParams lpRow = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpRow.bottomMargin = dp(compact ? 4 : 8);
            row.setLayoutParams(lpRow);

            TextView label = new TextView(this);
            label.setText(options[i]);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            label.setTextColor(Color.parseColor(sel ? dm("#2563EB") : dm("#1F2937")));
            label.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            label.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(label);

            RadioCheckView check = new RadioCheckView(this, Color.parseColor(dm("#2563EB")),
                    Color.parseColor(dm("#D1D5DB")), Color.WHITE);
            check.setOn(sel);
            LinearLayout.LayoutParams lpCheck = new LinearLayout.LayoutParams(dp(22), dp(22));
            lpCheck.leftMargin = dp(10);
            check.setLayoutParams(lpCheck);
            row.addView(check);

            row.setOnClickListener(v -> {
                for (int j = 0; j < rows.size(); j++) {
                    boolean s = (j == idx);
                    rows.get(j).setBackground(roundedCard(s ? dm("#EFF6FF") : dm(CARD_WHITE), 12));
                    labels.get(j).setTextColor(Color.parseColor(s ? dm("#2563EB") : dm("#1F2937")));
                    labels.get(j).setTypeface(s ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                    checks.get(j).setOn(s);
                }
                callback.onSelected(idx);
            });

            rows.add(row);
            labels.add(label);
            checks.add(check);
            listLayout.addView(row);
        }
        return listLayout;
    }

    private String languageDisplayName(String code) {
        if (KeyboardPreferences.LANG_AR.equals(code)) return tr("العربية", "Arabic");
        if (KeyboardPreferences.LANG_EN_IN.equals(code)) return tr("الإنجليزية (الهند)", "English (India)");
        if (KeyboardPreferences.LANG_ES.equals(code)) return tr("الإسبانية", "Spanish");
        if (KeyboardPreferences.LANG_HI.equals(code)) return tr("الهندية", "Hindi");
        if (KeyboardPreferences.LANG_FR.equals(code)) return tr("الفرنسية", "French");
        if (KeyboardPreferences.LANG_UR.equals(code)) return tr("الأردية", "Urdu");
        if (KeyboardPreferences.LANG_ID.equals(code)) return tr("الإندونيسية", "Indonesian");
        if (KeyboardPreferences.LANG_BN.equals(code)) return tr("البنغالية", "Bangla");
        if (KeyboardPreferences.LANG_PT.equals(code)) return tr("البرتغالية (البرتغال)", "Portuguese (Portugal)");
        if (KeyboardPreferences.LANG_PT_BR.equals(code)) return tr("البرتغالية (البرازيل)", "Portuguese (Brazil)");
        if (KeyboardPreferences.LANG_RU.equals(code)) return tr("الروسية", "Russian");
        if (KeyboardPreferences.LANG_DE.equals(code)) return tr("الألمانية", "German");
        if (KeyboardPreferences.LANG_FA.equals(code)) return tr("الفارسية", "Persian");
        if (KeyboardPreferences.LANG_TR.equals(code)) return tr("التركية", "Turkish");
        if (KeyboardPreferences.LANG_FIL.equals(code)) return tr("الفلبينية", "Filipino");
        if (KeyboardPreferences.LANG_IT.equals(code)) return tr("الإيطالية", "Italian");
        if (KeyboardPreferences.LANG_MS.equals(code)) return tr("الماليزية", "Malay");
        if (KeyboardPreferences.LANG_PL.equals(code)) return tr("البولندية", "Polish");
        if (KeyboardPreferences.LANG_NL.equals(code)) return tr("الهولندية", "Dutch");
        if (KeyboardPreferences.LANG_UK.equals(code)) return tr("الأوكرانية", "Ukrainian");
        if (KeyboardPreferences.LANG_RO.equals(code)) return tr("الرومانية", "Romanian");
        if (KeyboardPreferences.LANG_CS.equals(code)) return tr("التشيكية", "Czech");
        if (KeyboardPreferences.LANG_CA.equals(code)) return tr("الكتالونية", "Catalan");
        if (KeyboardPreferences.LANG_SV.equals(code)) return tr("السويدية", "Swedish");
        if (KeyboardPreferences.LANG_HU.equals(code)) return tr("الهنغارية", "Hungarian");
        if (KeyboardPreferences.LANG_SW.equals(code)) return tr("السواحيلية", "Swahili");
        if (KeyboardPreferences.LANG_EL.equals(code)) return tr("اليونانية", "Greek");
        if (KeyboardPreferences.LANG_VI.equals(code)) return tr("الفيتنامية", "Vietnamese");
        if (KeyboardPreferences.LANG_HI_LATN.equals(code)) return tr("الهنجلش", "Hinglish");
        return tr("الإنجليزية", "English");
    }

    private void setLanguageEnabled(String code, boolean on) {
        List<String> enabled = new ArrayList<>(prefs.getEnabledLanguages());
        if (on) {
            if (!enabled.contains(code)) enabled.add(code);
        } else {
            if (enabled.size() <= 1) return; // always keep at least one language active
            enabled.remove(code);
        }
        prefs.setEnabledLanguages(enabled);
    }

    private TextView languageSectionLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(Color.parseColor(dm("#6B7280")));
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        label.setPadding(dp(4), dp(10), dp(4), dp(6));
        return label;
    }

    /** Languages worth offering: the phone's own languages and the SIM/network/region country's,
     *  that are not on yet. At most two, so the list stays short. */
    private List<String> suggestedLanguages(List<String> enabled) {
        List<String> out = new ArrayList<>();
        List<String> supported = java.util.Arrays.asList(KeyboardPreferences.ALL_LANGUAGES);
        try {
            android.os.LocaleList locales = android.content.res.Resources.getSystem().getConfiguration().getLocales();
            for (int i = 0; i < locales.size(); i++) {
                String code = locales.get(i).getLanguage();
                if ("in".equals(code)) code = KeyboardPreferences.LANG_ID;
                if ("tl".equals(code)) code = KeyboardPreferences.LANG_FIL;
                if (KeyboardPreferences.LANG_PT.equals(code) && "BR".equalsIgnoreCase(locales.get(i).getCountry())) {
                    code = KeyboardPreferences.LANG_PT_BR;
                }
                if (KeyboardPreferences.LANG_EN.equals(code) && "IN".equalsIgnoreCase(locales.get(i).getCountry())) {
                    code = KeyboardPreferences.LANG_EN_IN;
                } else if (KeyboardPreferences.LANG_HI.equals(code) && "Latn".equalsIgnoreCase(locales.get(i).getScript())) {
                    code = KeyboardPreferences.LANG_HI_LATN;
                }
                if (supported.contains(code) && !enabled.contains(code) && !out.contains(code)) out.add(code);
            }
        } catch (Exception e) {
            AppLogger.log("MainActivity", "suggestedLanguages() locales", e);
        }
        List<String> countries = new ArrayList<>();
        try {
            android.telephony.TelephonyManager tm =
                    (android.telephony.TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                countries.add(tm.getSimCountryIso());
                countries.add(tm.getNetworkCountryIso());
            }
        } catch (Exception e) {
            AppLogger.log("MainActivity", "suggestedLanguages() country", e);
        }
        countries.add(java.util.Locale.getDefault().getCountry());
        for (String c : countries) {
            if ("IN".equalsIgnoreCase(c) && !enabled.contains(KeyboardPreferences.LANG_EN_IN)
                    && !out.contains(KeyboardPreferences.LANG_EN_IN)) {
                out.add(KeyboardPreferences.LANG_EN_IN);
            }
            String code = languageForCountry(c);
            if (code != null && !enabled.contains(code) && !out.contains(code)) out.add(code);
        }
        return out.size() > 2 ? new ArrayList<>(out.subList(0, 2)) : out;
    }

    private static String languageForCountry(String country) {
        if (country == null || country.isEmpty()) return null;
        String c = country.toUpperCase(java.util.Locale.ROOT);
        if (java.util.Arrays.asList("SA", "AE", "KW", "QA", "BH", "OM", "YE", "IQ", "JO", "SY", "LB", "PS",
                "EG", "SD", "LY", "TN", "DZ", "MA", "MR", "SO", "DJ", "KM").contains(c)) return KeyboardPreferences.LANG_AR;
        if (java.util.Arrays.asList("ES", "MX", "AR", "CO", "PE", "VE", "CL", "EC", "GT", "CU", "BO", "DO",
                "HN", "PY", "SV", "NI", "CR", "PA", "UY", "PR", "GQ").contains(c)) return KeyboardPreferences.LANG_ES;
        if (java.util.Arrays.asList("FR", "BE", "LU", "MC", "SN", "CI", "CM", "CD", "ML", "BF", "NE", "TG",
                "BJ", "GN", "GA", "CG", "MG", "HT").contains(c)) return KeyboardPreferences.LANG_FR;
        if ("IN".equals(c)) return KeyboardPreferences.LANG_HI;
        if ("PK".equals(c)) return KeyboardPreferences.LANG_UR;
        if ("ID".equals(c)) return KeyboardPreferences.LANG_ID;
        if ("BD".equals(c)) return KeyboardPreferences.LANG_BN;
        if ("BR".equals(c)) return KeyboardPreferences.LANG_PT_BR;
        if (java.util.Arrays.asList("RU", "BY", "KZ", "KG").contains(c)) return KeyboardPreferences.LANG_RU;
        if (java.util.Arrays.asList("DE", "AT", "CH", "LI").contains(c)) return KeyboardPreferences.LANG_DE;
        if ("IR".equals(c)) return KeyboardPreferences.LANG_FA;
        if ("TR".equals(c)) return KeyboardPreferences.LANG_TR;
        if ("PH".equals(c)) return KeyboardPreferences.LANG_FIL;
        if (java.util.Arrays.asList("IT", "SM", "VA").contains(c)) return KeyboardPreferences.LANG_IT;
        if ("MY".equals(c) || "BN".equals(c)) return KeyboardPreferences.LANG_MS;
        if ("PL".equals(c)) return KeyboardPreferences.LANG_PL;
        if (java.util.Arrays.asList("NL", "SR", "AW", "CW", "SX").contains(c)) return KeyboardPreferences.LANG_NL;
        if ("UA".equals(c)) return KeyboardPreferences.LANG_UK;
        if ("RO".equals(c) || "MD".equals(c)) return KeyboardPreferences.LANG_RO;
        if ("CZ".equals(c)) return KeyboardPreferences.LANG_CS;
        if ("AD".equals(c)) return KeyboardPreferences.LANG_CA;
        if ("SE".equals(c)) return KeyboardPreferences.LANG_SV;
        if ("HU".equals(c)) return KeyboardPreferences.LANG_HU;
        if ("TZ".equals(c)) return KeyboardPreferences.LANG_SW;
        if ("GR".equals(c) || "CY".equals(c)) return KeyboardPreferences.LANG_EL;
        if ("VN".equals(c)) return KeyboardPreferences.LANG_VI;
        if (java.util.Arrays.asList("PT", "AO", "MZ", "CV", "GW", "ST", "TL").contains(c)) return KeyboardPreferences.LANG_PT;
        if (java.util.Arrays.asList("US", "GB", "CA", "AU", "NZ", "IE").contains(c)) return KeyboardPreferences.LANG_EN;
        return null;
    }

    /** Slides a block open or closed by animating its height, with a light fade. */
    private void animateFold(final View box, final boolean open) {
        View parent = (View) box.getParent();
        int width = parent != null ? parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight() : 0;
        if (width <= 0) {
            box.setVisibility(open ? View.VISIBLE : View.GONE);
            return;
        }
        box.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int full = box.getMeasuredHeight();
        final int from = open ? 0 : box.getHeight();
        final int to = open ? full : 0;
        final ViewGroup.LayoutParams lp = box.getLayoutParams();
        lp.height = from;
        box.setLayoutParams(lp);
        box.setAlpha(open ? 0f : 1f);
        box.setVisibility(View.VISIBLE);
        android.animation.ValueAnimator anim = android.animation.ValueAnimator.ofInt(from, to);
        anim.setDuration(240);
        anim.setInterpolator(new android.view.animation.DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            lp.height = (int) a.getAnimatedValue();
            box.setLayoutParams(lp);
            float f = full == 0 ? 1f : (float) lp.height / full;
            box.setAlpha(f);
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                box.setLayoutParams(lp);
                box.setAlpha(1f);
                if (!open) box.setVisibility(View.GONE);
            }
        });
        anim.start();
    }

    private void openLanguagesScreen() {
        LinearLayout root = createSubScreenTemplate(tr("اللغة", "Language"));
        fillLanguagesScreen(root);
    }

    private void refreshLanguagesScreen(LinearLayout root) {
        // clearFocus() first works around a known Android framework bug: bulk-removing
        // children with removeViews() while one of them still holds input focus throws a
        // NullPointerException inside ViewGroup.removeViewsInternal; guarded with a
        // one-at-a-time fallback too.
        root.clearFocus();
        try {
            root.removeViews(1, root.getChildCount() - 1);
        } catch (Exception e) {
            AppLogger.log("MainActivity", "refreshLanguagesScreen() removeViews", e);
            while (root.getChildCount() > 1) {
                try {
                    root.removeViewAt(root.getChildCount() - 1);
                } catch (Exception e2) {
                    AppLogger.log("MainActivity", "refreshLanguagesScreen() removeViewAt fallback", e2);
                    break;
                }
            }
        }
        fillLanguagesScreen(root);
    }

    // ---- Keyboard layouts per language (names, and three letter rows for the preview) ----

    private String[] layoutNames(String code) {
        if (KeyboardPreferences.LANG_FR.equals(code)) {
            return tr(new String[]{"AZERTY", "QWERTY"}, new String[]{"AZERTY", "QWERTY"});
        }
        if (KeyboardPreferences.LANG_BN.equals(code)) {
            return tr(new String[]{"صوتي", "BSTI", "Probhat", "أبجدي (অআই)"},
                    new String[]{"Phonetic", "BSTI", "Probhat", "Alphabetical (অআই)"});
        }
        if (KeyboardPreferences.LANG_AR.equals(code)) return new String[]{"العربية"};
        if (KeyboardPreferences.LANG_HI.equals(code)) return new String[]{"abc → हिन्दी", "InScript"};
        if (KeyboardPreferences.LANG_UR.equals(code)) {
            return tr(new String[]{"صوتي", "أبجدي"}, new String[]{"Phonetic", "Alphabetical"});
        }
        if (KeyboardPreferences.LANG_RU.equals(code)) return new String[]{"ЙЦУКЕН"};
        if (KeyboardPreferences.LANG_UK.equals(code)) return new String[]{"ЙЦУКЕН"};
        if (KeyboardPreferences.LANG_EL.equals(code)) return new String[]{"Ελληνικά"};
        if (KeyboardPreferences.LANG_VI.equals(code)) return new String[]{"Telex"};
        if (KeyboardPreferences.LANG_DE.equals(code)) return new String[]{"QWERTZ"};
        if (KeyboardPreferences.LANG_FA.equals(code)) return new String[]{"فارسی"};
        if (KeyboardPreferences.LANG_TR.equals(code)) return new String[]{"QWERTY", "Türkçe-Q"};
        if (KeyboardPreferences.LANG_FIL.equals(code) || KeyboardPreferences.LANG_ES.equals(code)) return new String[]{"QWERTY (Ñ)"};
        if (KeyboardPreferences.LANG_NL.equals(code)) return new String[]{"QWERTY", "AZERTY"};
        if (KeyboardPreferences.LANG_CS.equals(code) || KeyboardPreferences.LANG_HU.equals(code)) return new String[]{"QWERTZ", "QWERTY"};
        if (KeyboardPreferences.LANG_CA.equals(code)) return new String[]{"QWERTY (Ç)"};
        if (KeyboardPreferences.LANG_SV.equals(code)) return new String[]{"QWERTY (Å Ä Ö)"};
        return new String[]{"QWERTY"};
    }

    private int layoutIndex(String code) {
        if (KeyboardPreferences.LANG_FR.equals(code)) return prefs.getFrenchLayout();
        if (KeyboardPreferences.LANG_BN.equals(code)) return prefs.getBanglaLayout();
        if (KeyboardPreferences.LANG_UR.equals(code)) return prefs.getUrduLayout();
        if (KeyboardPreferences.LANG_HI.equals(code)) return prefs.getHindiLayout();
        if (KeyboardPreferences.LANG_TR.equals(code)) return prefs.getTurkishLayout();
        if (KeyboardPreferences.LANG_NL.equals(code)) return prefs.getDutchLayout();
        if (KeyboardPreferences.LANG_CS.equals(code)) return prefs.getCzechLayout();
        if (KeyboardPreferences.LANG_HU.equals(code)) return prefs.getHungarianLayout();
        return 0;
    }

    private void setLayoutIndex(String code, int idx) {
        if (KeyboardPreferences.LANG_FR.equals(code)) prefs.setFrenchLayout(idx);
        else if (KeyboardPreferences.LANG_BN.equals(code)) prefs.setBanglaLayout(idx);
        else if (KeyboardPreferences.LANG_UR.equals(code)) prefs.setUrduLayout(idx);
        else if (KeyboardPreferences.LANG_HI.equals(code)) prefs.setHindiLayout(idx);
        else if (KeyboardPreferences.LANG_TR.equals(code)) prefs.setTurkishLayout(idx);
        else if (KeyboardPreferences.LANG_NL.equals(code)) prefs.setDutchLayout(idx);
        else if (KeyboardPreferences.LANG_CS.equals(code)) prefs.setCzechLayout(idx);
        else if (KeyboardPreferences.LANG_HU.equals(code)) prefs.setHungarianLayout(idx);
    }

    private static String[][] layoutRows(String code, int idx) {
        if ((KeyboardPreferences.LANG_FR.equals(code) && idx == 0)
                || (KeyboardPreferences.LANG_NL.equals(code) && idx == 1)) {
            return new String[][]{"azertyuiop".split(""), "qsdfghjklm".split(""), "wxcvbn".split("")};
        }
        if (KeyboardPreferences.LANG_BN.equals(code) && idx == 1) {
            return new String[][]{{"ঙ", "য", "ড", "প", "ট", "চ", "জ", "হ", "গ", "ড়"},
                    {"◌ৃ", "◌ু", "◌ি", "◌া", "◌্", "ব", "ক", "ত", "দ"},
                    {"◌ো", "◌ে", "র", "ন", "স", "ম"}};
        }
        if (KeyboardPreferences.LANG_BN.equals(code) && idx == 2) {
            return new String[][]{{"দ", "◌ূ", "◌ী", "র", "ট", "এ", "◌ু", "◌ি", "ও", "প", "◌ে", "◌ো"},
                    {"◌া", "স", "ড", "ত", "গ", "হ", "জ", "ক", "ল"},
                    {"য়", "শ", "চ", "আ", "ব", "ন", "ম"}};
        }
        if (KeyboardPreferences.LANG_BN.equals(code) && idx == KeyboardPreferences.BANGLA_LAYOUT_ALPHABETICAL) {
            return new String[][]{{"অ", "আ", "ই", "ঈ", "উ", "ঊ", "এ", "ঐ", "ও", "ঔ"},
                    {"ক", "খ", "গ", "ঘ", "ঙ", "চ", "ছ", "জ", "ঝ", "ঞ"},
                    {"ট", "ঠ", "ড", "ঢ", "ণ", "ত", "থ", "দ", "ধ", "ন"}};
        }
        if (KeyboardPreferences.LANG_AR.equals(code)) {
            return new String[][]{{"ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج"},
                    {"ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط"},
                    {"ذ", "ء", "ؤ", "ر", "ى", "ة", "و", "ز", "ظ", "د"}};
        }
        if (KeyboardPreferences.LANG_HI.equals(code) && idx == 1) {
            return new String[][]{{"◌ौ", "◌ै", "◌ा", "◌ी", "◌ू", "ब", "ह", "ग", "द", "ज", "ड"},
                    {"◌ो", "◌े", "◌्", "◌ि", "◌ु", "प", "र", "क", "त", "च", "ट"},
                    {"◌ं", "म", "न", "व", "ल", "स", "य"}};
        }
        if (KeyboardPreferences.LANG_UR.equals(code) && idx == 1) {
            return new String[][]{{"ح", "چ", "ج", "ث", "ٹ", "ت", "پ", "ب", "ا", "آ"},
                    {"ص", "ش", "س", "ز", "ڑ", "ر", "ذ", "ڈ", "د", "خ"},
                    {"ل", "گ", "ک", "ق", "ف", "غ", "ع", "ظ", "ط", "ض"},
                    {"ے", "ی", "ء", "ھ", "ہ", "و", "ں", "ن", "م"}};
        }
        if (KeyboardPreferences.LANG_UR.equals(code)) {
            return new String[][]{{"ق", "و", "ع", "ر", "ت", "ے", "ء", "ی", "ہ", "پ"},
                    {"ا", "س", "د", "ف", "گ", "ح", "ج", "ک", "ل"},
                    {"ز", "ش", "چ", "ط", "ب", "ن", "م"}};
        }
        if ((KeyboardPreferences.LANG_CS.equals(code) || KeyboardPreferences.LANG_HU.equals(code)) && idx == 0) {
            return new String[][]{"qwertzuiop".split(""), "asdfghjkl".split(""), "yxcvbnm".split("")};
        }
        if (KeyboardPreferences.LANG_RU.equals(code)) {
            return new String[][]{"йцукенгшщзх".split(""), "фывапролджэ".split(""), "ячсмитьбю".split("")};
        }
        if (KeyboardPreferences.LANG_UK.equals(code)) {
            return new String[][]{"йцукенгшщзхї".split(""), "фівапролджє".split(""), "ячсмитьбю".split("")};
        }
        if (KeyboardPreferences.LANG_DE.equals(code)) {
            return new String[][]{"qwertzuiopü".split(""), "asdfghjklöä".split(""), "yxcvbnm".split("")};
        }
        if (KeyboardPreferences.LANG_SV.equals(code)) {
            return new String[][]{"qwertyuiopå".split(""), "asdfghjklöä".split(""), "zxcvbnm".split("")};
        }
        if (KeyboardPreferences.LANG_EL.equals(code)) {
            return new String[][]{";ςερτυθιοπ".split(""), "ασδφγηξκλ".split(""), "ζχψωβνμ".split("")};
        }
        if (KeyboardPreferences.LANG_TR.equals(code) && idx == 1) {
            return new String[][]{"qwertyuıopğü".split(""), "asdfghjklşi".split(""), "zxcvbnmöç".split("")};
        }
        if (KeyboardPreferences.LANG_FA.equals(code)) {
            return new String[][]{{"ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج"},
                    {"ش", "س", "ی", "ب", "ل", "ا", "ت", "ن", "م", "ک", "گ"},
                    {"ظ", "ط", "ژ", "ز", "ر", "ذ", "د", "پ", "و", "چ"}};
        }
        if (KeyboardPreferences.LANG_ES.equals(code) || KeyboardPreferences.LANG_FIL.equals(code)) {
            // Spanish and Filipino give ñ its own key at the end of the middle row, as the keyboard does.
            return new String[][]{"qwertyuiop".split(""), "asdfghjklñ".split(""), "zxcvbnm".split("")};
        }
        if (KeyboardPreferences.LANG_CA.equals(code)) {
            // Catalan gives ç its own key at the end of the middle row, as the keyboard does.
            return new String[][]{"qwertyuiop".split(""), "asdfghjklç".split(""), "zxcvbnm".split("")};
        }
        return new String[][]{"qwertyuiop".split(""), "asdfghjkl".split(""), "zxcvbnm".split("")};
    }

    /** Layout name shown under a language in the list. */
    private String layoutLabel(String code) {
        String[] names = layoutNames(code);
        int i = layoutIndex(code);
        return names[Math.max(0, Math.min(names.length - 1, i))];
    }

    private void fillLanguagesScreen(final LinearLayout root) {
        final List<String> enabled = prefs.getEnabledLanguages();

        TextView header = new TextView(this);
        header.setText(tr("لغات وتخطيطات لوحة المفاتيح", "Keyboard languages & layouts"));
        header.setTextColor(Color.parseColor(dm("#2563EB")));
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        header.setPaddingRelative(dp(16), dp(4), dp(16), dp(8));
        root.addView(header);

        // The languages that are on, in switching order. Hold one and drag to reorder.
        LinearLayout orderContainer = new LinearLayout(this);
        orderContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(orderContainer);
        for (int i = 0; i < enabled.size(); i++) {
            orderContainer.addView(createLanguageOrderRow(root, orderContainer, enabled.get(i), i));
        }
        if (enabled.size() >= 2) {
            TextView orderHint = new TextView(this);
            orderHint.setText(tr("اضغط مطولاً على بطاقة اللغة ثم اسحبها لتغيير ترتيبها",
                    "Press and hold a language card, then drag to reorder it"));
            orderHint.setTextColor(Color.parseColor(dm("#9CA3AF")));
            orderHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            orderHint.setPaddingRelative(dp(16), dp(2), dp(16), dp(4));
            root.addView(orderHint);
        }

        // "+ Add language" on its own, under the list.
        boolean anyLeft = enabled.size() < KeyboardPreferences.ALL_LANGUAGES.length;
        if (anyLeft) {
            LinearLayout add = new LinearLayout(this);
            add.setOrientation(LinearLayout.HORIZONTAL);
            add.setGravity(Gravity.CENTER_VERTICAL);
            add.setBackground(roundedCard(prefs.isAppDarkMode() ? "#2A2C34" : "#D9DEE8", 28));
            add.setPadding(dp(20), dp(14), dp(26), dp(14));
            TextView plus = new TextView(this);
            plus.setText("+");
            plus.setTextColor(Color.parseColor(dm("#374151")));
            plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
            plus.setIncludeFontPadding(false);
            add.addView(plus);
            TextView addTv = new TextView(this);
            addTv.setText(tr("إضافة لغة", "Add language"));
            addTv.setTextColor(Color.parseColor(dm("#374151")));
            addTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            LinearLayout.LayoutParams lpAt = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpAt.setMarginStart(dp(14));
            add.addView(addTv, lpAt);
            LinearLayout.LayoutParams lpAdd = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpAdd.topMargin = dp(14);
            lpAdd.bottomMargin = dp(18);
            add.setLayoutParams(lpAdd);
            add.setOnClickListener(v -> {
                soundController.playKeyClick();
                captureTitleForTransition(addTv);
                openAddLanguageScreen();
            });
            root.addView(add);
        }

        boolean multiLangOn = enabled.size() >= 2;
        root.addView(createSwitchTile(
                tr("إظهار مفتاح تبديل اللغة", "Show language switch key"),
                multiLangOn
                        ? tr("إظهار زر 🌐 بجانب المسافة (اضغط مطولاً لمنتقي اللغات)",
                                "Show a dedicated 🌐 key next to space (long-press for picker)")
                        : tr("يحتاج تفعيل لغتين أو أكثر حتى يشتغل", "Needs two or more languages enabled to work"),
                prefs.isShowLanguageSwitchKey(),
                multiLangOn,
                checked -> prefs.setShowLanguageSwitchKey(checked)
        ));
        root.addView(createSwitchTile(
                tr("التبديل بسحب زر المسافة", "Switch by swiping the space bar"),
                multiLangOn
                        ? tr("اسحب زر المسافة للتبديل بين اللغات المفعّلة",
                                "Swipe the space bar to switch between enabled languages")
                        : tr("يحتاج تفعيل لغتين أو أكثر حتى يشتغل", "Needs two or more languages enabled to work"),
                prefs.isSpaceSwipeLangEnabled(),
                multiLangOn,
                checked -> prefs.setSpaceSwipeLangEnabled(checked)
        ));
    }

    private View createLanguageOrderRow(final LinearLayout root, final LinearLayout container, final String code, final int initialIndex) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(roundedCard(dm(CARD_WHITE), 16));
        row.setPadding(dp(18), dp(14), dp(6), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);
        row.setTag(code);
        // Not focusable: the drag OnTouchListener handles everything this row needs.
        row.setFocusable(false);
        row.setFocusableInTouchMode(false);

        // Name and layout. (A layout, not a TextView, first: the drag code renumbers a first
        // TextView child, and this list shows no numbers.)
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView name = new TextView(this);
        name.setText(languageDisplayName(code));
        styleOptionTitle(name);
        texts.addView(name);
        TextView layout = new TextView(this);
        layout.setText(layoutLabel(code));
        layout.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        styleOptionSummary(layout);
        texts.addView(layout);
        row.addView(texts);

        // ⋮ : change layout (when there's a choice) or remove the language.
        final boolean manyLayouts = layoutNames(code).length > 1;
        final boolean canRemove = prefs.getEnabledLanguages().size() > 1;
        if (manyLayouts || canRemove) {
            View more = greyIcon(R.drawable.ms_more_vert);
            more.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
            more.setBackground(roundedCard(dm(CARD_WHITE), 22));
            more.setClickable(true);
            more.setOnClickListener(v -> {
                android.widget.PopupMenu menu = new android.widget.PopupMenu(this, v);
                if (manyLayouts) menu.getMenu().add(0, 1, 0, tr("تغيير التخطيط", "Change layout"));
                if (canRemove) menu.getMenu().add(0, 2, 1, tr("إزالة", "Remove"));
                menu.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1) {
                        captureTitleForTransition(name);
                        openLayoutScreen(code, false);
                    } else if (item.getItemId() == 2) {
                        setLanguageEnabled(code, false);
                        refreshLanguagesScreen(root);
                    }
                    return true;
                });
                menu.show();
            });
            row.addView(more);
        }

        setupLanguageOrderDrag(root, container, row);
        return row;
    }

    /** The phone's spell checker page (its place differs between phone makers), or the closest one. */
    private void openSpellCheckerSettings() {
        Intent[] tries = {
                new Intent().setClassName("com.android.settings", "com.android.settings.Settings$SpellCheckersSettingsActivity"),
                new Intent("android.settings.SPELL_CHECKER_SETTINGS"),
                new Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS),
                new Intent(android.provider.Settings.ACTION_SETTINGS)};
        for (Intent i : tries) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            } catch (Exception ignored) {
                // Not on this phone: try the next page.
            }
        }
    }

    /**
     * Typing in two languages (like Gboard): one switch, then the other language from the ones
     * already turned on in Latin letters. Only one pair: choosing a language here replaces any
     * pair made before.
     */
    // While a language is being added, the pair chosen on its page waits here until Done.
    private String pendingPair;

    private void fillMultilingualSection(final LinearLayout box, final String code, final boolean adding) {
        box.removeAllViews();
        final List<String> others = new ArrayList<>();
        for (String c : prefs.getEnabledLanguages()) {
            if (!c.equals(code) && Multilingual.isEligible(c)) others.add(c);
        }
        // While a language is being added it is not on yet: count it as on here, so the pair can
        // be chosen now (it only works once Done adds the language; Cancel leaves it unused).
        List<String> withThis = new ArrayList<>(prefs.getEnabledLanguages());
        if (!withThis.contains(code)) withThis.add(code);
        final String partner = Multilingual.partnerOf(adding ? pendingPair : prefs.getMultilingualPair(), code, withThis);
        final boolean on = partner != null;
        final boolean canTurnOn = !others.isEmpty();

        View sw = createSwitchTile(
                tr("الكتابة بلغتين", "Multilingual typing"),
                canTurnOn
                        ? tr("يعرض اقتراحات الكلمات تلقائياً وأنت تكتب باللغة:",
                                "Automatically display word suggestions while you type with:")
                        : tr("فعّل أولاً لغة ثانية بالحروف اللاتينية",
                                "First turn on a second Latin-letter language"),
                on,
                canTurnOn,
                checked -> {
                    setPair(adding, checked ? code : null, checked ? others.get(0) : null);
                    box.post(() -> fillMultilingualSection(box, code, adding));
                });
        addGroup(box, tr("إعدادات اللغة", "Language settings"), sw);

        if (on) {
            LinearLayout card = createGroupedWhiteCard();
            for (final String c : others) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(18), dp(18), dp(18), dp(18));
                TextView name = new TextView(this);
                name.setText(languageDisplayName(c));
                styleOptionTitle(name);
                row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(createChoiceCircle(c.equals(partner)), new LinearLayout.LayoutParams(dp(28), dp(28)));
                row.setOnClickListener(v -> {
                    soundController.playKeyClick();
                    setPair(adding, code, c);
                    fillMultilingualSection(box, code, adding);
                });
                card.addView(row);
            }
            box.addView(card);
        }
    }

    private void setPair(boolean adding, String a, String b) {
        if (adding) pendingPair = (a == null || b == null) ? "" : a + "," + b;
        else prefs.setMultilingualPair(a, b);
    }

    /**
     * The choice mark: a filled blue circle with the same drawn tick as the layout pills (two
     * round-capped strokes), or the same empty grey ring as an unchosen layout pill.
     */
    /** A Material Symbols icon in the grey used for row chevrons and menus. */
    private View greyIcon(int resId) {
        android.widget.ImageView v = new android.widget.ImageView(this);
        v.setImageResource(resId);
        v.setImageTintList(android.content.res.ColorStateList.valueOf(Color.parseColor(dm("#6B7280"))));
        v.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        return v;
    }

    private View createChoiceCircle(final boolean selected) {
        final float d = getResources().getDisplayMetrics().density;
        final int blue = Color.parseColor(dm("#2563EB"));
        final int grey = Color.parseColor(dm("#6B7280"));
        return new View(this) {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas c) {
                float cx = getWidth() / 2f, cy = getHeight() / 2f;
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                if (selected) {
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    p.setColor(blue);
                    c.drawCircle(cx, cy, Math.min(cx, cy), p);
                    float r = 6f * d;
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(2.4f * d);
                    p.setColor(Color.WHITE);
                    c.drawLine(cx - r, cy + r * 0.05f, cx - r * 0.1f, cy + r * 0.85f, p);
                    c.drawLine(cx - r * 0.1f, cy + r * 0.85f, cx + r, cy - r * 0.6f, p);
                } else {
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(1.8f * d);
                    p.setColor(grey);
                    c.drawCircle(cx, cy, 8.5f * d, p);
                }
            }
        };
    }

    /** "Add language": a search field and every language not added yet (suggested ones first). */
    private void openAddLanguageScreen() {
        final LinearLayout root = createSubScreenTemplate(tr("إضافة لغة", "Add language"), this::openLanguagesScreen);
        final List<String> enabled = prefs.getEnabledLanguages();
        final List<String> suggested = suggestedLanguages(enabled);
        final List<String> rest = new ArrayList<>();
        for (String code : KeyboardPreferences.ALL_LANGUAGES) {
            if (!enabled.contains(code) && !suggested.contains(code)) rest.add(code);
        }
        // "All languages" in alphabetical order of the names shown.
        final java.text.Collator collator = java.text.Collator.getInstance(new java.util.Locale(uiLang()));
        java.util.Collections.sort(rest, (a, b) -> collator.compare(languageDisplayName(a), languageDisplayName(b)));

        EditText[] searchOut = new EditText[1];
        LinearLayout search = createFieldPill(ModernIconView.ICON_SEARCH, tr("ابحث عن لغة", "Search language"),
                Color.parseColor(dm("#6B7280")), searchOut);
        search.setBackground(roundedCard(dm(CARD_WHITE), 26));
        LinearLayout.LayoutParams lpS = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpS.bottomMargin = dp(10);
        search.setLayoutParams(lpS);
        root.addView(search);

        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        final Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            String q = searchOut[0].getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            list.removeAllViews();
            List<String> sug = new ArrayList<>(), others = new ArrayList<>();
            for (String c : suggested) if (matchesLanguage(c, q)) sug.add(c);
            for (String c : rest) if (matchesLanguage(c, q)) others.add(c);
            if (!sug.isEmpty()) {
                list.addView(languageSectionLabel(tr("مقترحة لك", "Suggested for you")));
                for (String c : sug) list.addView(createAddLanguageRow(c));
            }
            if (!others.isEmpty()) {
                if (!sug.isEmpty()) list.addView(languageSectionLabel(tr("كل اللغات", "All languages")));
                for (String c : others) list.addView(createAddLanguageRow(c));
            }
            if (sug.isEmpty() && others.isEmpty()) {
                TextView none = languageSectionLabel(q.isEmpty()
                        ? tr("كل اللغات المدعومة مضافة بالفعل", "All supported languages are already added")
                        : tr("لا توجد نتائج", "No languages found"));
                none.setGravity(Gravity.CENTER);
                none.setPadding(dp(4), dp(24), dp(4), dp(24));
                list.addView(none);
            }
        };
        fill[0].run();
        searchOut[0].addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) { fill[0].run(); }
        });
    }

    private boolean matchesLanguage(String code, String q) {
        if (q.isEmpty()) return true;
        String shown = languageDisplayName(code).toLowerCase(java.util.Locale.ROOT);
        return shown.contains(q) || code.toLowerCase(java.util.Locale.ROOT).startsWith(q);
    }

    private View createAddLanguageRow(final String code) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(roundedCard(dm(CARD_WHITE), 16));
        row.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);
        final TextView name = new TextView(this);
        name.setText(languageDisplayName(code));
        styleOptionTitle(name);
        row.addView(name);
        row.setOnClickListener(v -> {
            soundController.playKeyClick();
            captureTitleForTransition(name);
            openLayoutScreen(code, true);
        });
        return row;
    }

    /**
     * The layouts of one language, each as a small keyboard picture with a choice under it, and
     * Done/Cancel at the bottom. Adding: Done turns the language on with that layout. Changing:
     * Done just saves the layout.
     */
    private void openLayoutScreen(final String code, final boolean adding) {
        final Runnable back = adding ? this::openAddLanguageScreen : this::openLanguagesScreen;
        final LinearLayout root = createSubScreenTemplate(languageDisplayName(code), back);
        root.setPadding(root.getPaddingLeft(), root.getPaddingTop(), root.getPaddingRight(), dp(120));
        final String[] names = layoutNames(code);
        final int[] sel = {Math.max(0, Math.min(names.length - 1, layoutIndex(code)))};
        layoutScreenOpen = true;
        updateFloatingFab();

        LinearLayout card = createGroupedWhiteCard();
        card.setPadding(dp(14), dp(18), dp(14), dp(18));
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(strip);
        card.addView(hs);
        root.addView(card);

        final TextView[] pills = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lpItem = new LinearLayout.LayoutParams(dp(names.length == 1 ? 290 : 232), ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lpItem.setMarginStart(dp(12));
            item.setLayoutParams(lpItem);

            item.addView(createLayoutPreview(code, i, languageDisplayName(code)),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(names.length == 1 ? 168 : 136)));

            TextView pill = new TextView(this);
            pill.setText(names[i]);
            pill.setGravity(Gravity.CENTER);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            LinearLayout.LayoutParams lpP = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
            lpP.topMargin = dp(14);
            item.addView(pill, lpP);
            pills[i] = pill;
            item.setOnClickListener(v -> {
                sel[0] = idx;
                soundController.playKeyClick();
                for (int k = 0; k < pills.length; k++) styleLayoutPill(pills[k], names[k], k == sel[0]);
            });
            strip.addView(item);
        }
        for (int k = 0; k < pills.length; k++) styleLayoutPill(pills[k], names[k], k == sel[0]);

        // Language settings: typing in two languages (Latin letters only), like Gboard's page.
        if (Multilingual.isEligible(code)) {
            final LinearLayout mlBox = new LinearLayout(this);
            mlBox.setOrientation(LinearLayout.VERTICAL);
            root.addView(mlBox);
            pendingPair = adding ? prefs.getMultilingualPair() : null;
            fillMultilingualSection(mlBox, code, adding);
        }

        // Done / Cancel bar fixed at the bottom of the page.
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        bar.setBackgroundColor(Color.parseColor(dm(PAGE_BG)));
        bar.setPadding(dp(16), dp(12), dp(16), dp(16));
        bar.setLayoutDirection(isRtlUi() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        TextView cancel = new TextView(this);
        cancel.setText(tr("إلغاء", "Cancel"));
        cancel.setGravity(Gravity.CENTER);
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        cancel.setTextColor(Color.parseColor(dm("#2563EB")));
        cancel.setBackground(borderedBox(dm(PAGE_BG), dm("#9CA3AF"), 26));
        LinearLayout.LayoutParams lpC = new LinearLayout.LayoutParams(dp(120), dp(50));
        lpC.setMarginEnd(dp(12));
        bar.addView(cancel, lpC);
        TextView done = new TextView(this);
        done.setText(tr("تم", "Done"));
        done.setGravity(Gravity.CENTER);
        done.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        done.setTypeface(Typeface.DEFAULT_BOLD);
        done.setTextColor(Color.WHITE);
        done.setBackground(roundedCard("#2563EB", 26));
        bar.addView(done, new LinearLayout.LayoutParams(dp(120), dp(50)));
        FrameLayout.LayoutParams lpBar = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        mainFrame.addView(bar, lpBar);
        bar.setTranslationY(dp(90));
        bar.animate().translationY(0f).setDuration(320).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();

        cancel.setOnClickListener(v -> {
            soundController.playKeyClick();
            goBack(back);
        });
        done.setOnClickListener(v -> {
            soundController.playKeyClick();
            setLayoutIndex(code, sel[0]);
            if (adding) {
                setLanguageEnabled(code, true);
                // A pair chosen while adding is kept only now, with the language really added.
                if (pendingPair != null && !pendingPair.equals(prefs.getMultilingualPair())) {
                    String[] pp = pendingPair.split(",");
                    if (pp.length == 2) prefs.setMultilingualPair(pp[0], pp[1]);
                    else prefs.setMultilingualPair(null, null);
                }
                pendingPair = null;
                // Back to the list, past the "Add language" page.
                if (!scrollStack.isEmpty()) scrollStack.pop();
            }
            goBack(this::openLanguagesScreen);
        });
    }

    private void styleLayoutPill(TextView pill, String name, boolean selected) {
        pill.setText(name);
        // The check is drawn the same way as on the settings switches (two round-capped strokes).
        final int iconColor = selected ? Color.WHITE : Color.parseColor(dm("#6B7280"));
        final float d = getResources().getDisplayMetrics().density;
        android.graphics.drawable.Drawable icon = new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(android.graphics.Canvas c) {
                android.graphics.Rect b = getBounds();
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                p.setColor(iconColor);
                if (selected) {
                    float r = 7f * d;
                    p.setStrokeWidth(2.6f * d);
                    c.drawLine(cx - r, cy + r * 0.05f, cx - r * 0.1f, cy + r * 0.85f, p);
                    c.drawLine(cx - r * 0.1f, cy + r * 0.85f, cx + r, cy - r * 0.6f, p);
                } else {
                    p.setStrokeWidth(1.8f * d);
                    c.drawCircle(cx, cy, 8.5f * d, p);
                }
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(android.graphics.ColorFilter f) {}
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
            @Override public int getIntrinsicWidth() { return Math.round(22 * d); }
            @Override public int getIntrinsicHeight() { return Math.round(22 * d); }
        };
        icon.setBounds(0, 0, icon.getIntrinsicWidth(), icon.getIntrinsicHeight());
        pill.setCompoundDrawablesRelative(icon, null, null, null);
        pill.setCompoundDrawablePadding(dp(10));
        pill.setPaddingRelative(dp(18), 0, dp(18), 0);
        pill.setTextColor(selected ? Color.WHITE : Color.parseColor(dm("#1F2937")));
        pill.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        pill.setBackground(selected ? roundedCard("#2563EB", 23) : borderedBox(dm(CARD_WHITE), dm("#9CA3AF"), 23));
    }

    /** A small picture of a keyboard layout: its letter rows and the bottom row. */
    private View createLayoutPreview(final String code, final int idx, final String spaceLabel) {
        final String[][] rows = layoutRows(code, idx);
        final boolean dark = prefs.isAppDarkMode();
        final int frameC = Color.parseColor(dark ? "#24252B" : "#EEF0F4");
        final int keyC = Color.parseColor(dark ? "#3A3B44" : "#FFFFFF");
        final int specialC = Color.parseColor(dark ? "#2E2F37" : "#DCE2EA");
        final int textC = Color.parseColor(dm("#1F2937"));
        return new View(this) {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.RectF r = new android.graphics.RectF();
            @Override protected void onDraw(android.graphics.Canvas c) {
                float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setColor(frameC);
                r.set(0, 0, w, h);
                c.drawRoundRect(r, 12 * d, 12 * d, p);
                float pad = 5 * d, gap = 3 * d;
                float top = h * 0.12f;
                // Letter rows plus the bottom row. A four-row layout (Urdu alphabetical) has no
                // Shift, only Backspace at the end of its last row.
                final int n = rows.length;
                float rowH = (h - top - pad - gap * n) / (n + 1f);
                int maxN = 10;
                for (String[] row : rows) maxN = Math.max(maxN, row.length);
                float keyW = (w - pad * 2 - gap * (maxN - 1)) / maxN;
                p.setTextAlign(android.graphics.Paint.Align.CENTER);
                p.setTextSize(Math.min(rowH * 0.55f, keyW * 0.75f));
                for (int ri = 0; ri < n; ri++) {
                    String[] row = rows[ri];
                    boolean last = ri == n - 1;
                    boolean shiftKey = last && n == 3;
                    float extra = last ? 1.4f : 0f; // shift (3-row layouts) and backspace on the last row
                    float rowW = (row.length + extra * (shiftKey ? 2 : 1)) * keyW
                            + (row.length + (last ? (shiftKey ? 1 : 0) : -1)) * gap;
                    float x = (w - rowW) / 2f;
                    float y = top + ri * (rowH + gap);
                    if (shiftKey) {
                        p.setColor(specialC);
                        r.set(x, y, x + keyW * extra, y + rowH);
                        c.drawRoundRect(r, 4 * d, 4 * d, p);
                        x += keyW * extra + gap;
                    }
                    for (String k : row) {
                        p.setColor(keyC);
                        r.set(x, y, x + keyW, y + rowH);
                        c.drawRoundRect(r, 4 * d, 4 * d, p);
                        p.setColor(textC);
                        c.drawText(k, x + keyW / 2f, y + rowH * 0.70f, p);
                        x += keyW + gap;
                    }
                    if (last) {
                        p.setColor(specialC);
                        r.set(x, y, x + keyW * extra, y + rowH);
                        c.drawRoundRect(r, 4 * d, 4 * d, p);
                    }
                }
                // Bottom row: ?123, space with the language name, Enter.
                float y = top + n * (rowH + gap);
                p.setColor(specialC);
                r.set(pad, y, pad + keyW * 1.6f, y + rowH);
                c.drawRoundRect(r, 4 * d, 4 * d, p);
                r.set(w - pad - keyW * 1.6f, y, w - pad, y + rowH);
                c.drawRoundRect(r, 4 * d, 4 * d, p);
                p.setColor(keyC);
                r.set(pad + keyW * 1.6f + gap, y, w - pad - keyW * 1.6f - gap, y + rowH);
                c.drawRoundRect(r, 4 * d, 4 * d, p);
                p.setColor(Color.argb(160, Color.red(textC), Color.green(textC), Color.blue(textC)));
                p.setTextSize(rowH * 0.42f);
                c.drawText(spaceLabel, w / 2f, y + rowH * 0.66f, p);
            }
        };
    }

    private static void setAncestorsDisallowIntercept(View v, boolean disallow) {
        ViewParent p = v.getParent();
        while (p != null) {
            p.requestDisallowInterceptTouchEvent(disallow);
            p = p.getParent();
        }
    }

    /** Long-press-and-drag reordering for a language card: holding it still for the system's
     *  long-press timeout picks it up (with haptic + elevation feedback), then dragging up or
     *  down moves it to whichever slot the finger is currently over, live-renumbering the "1-,
     *  2-, 3-" labels as it passes other cards. Releasing commits the new order to prefs and
     *  rebuilds the screen. A quick swipe/scroll before the long-press timeout fires is left
     *  alone so it still scrolls the settings page normally instead of starting a drag.
     *
     *  Important: the real view hierarchy (container's children) is never touched while the
     *  gesture is live -- only a virtual order list and each row's translationY. Android cuts
     *  off further touch events to a view that gets removeView()'d/addView()'d back mid-gesture,
     *  which is why an earlier version of this (that physically reordered on every ACTION_MOVE)
     *  only ever worked for the very first card: that's the only row whose desiredIndex never
     *  changes (already at index 0), so it never triggered the live reorder that broke every
     *  other card's touch stream. The actual container is only reordered once, at the end, via
     *  refreshLanguagesScreen -- by which point the gesture is already over. */
    private void setupLanguageOrderDrag(final LinearLayout root, final LinearLayout container, final LinearLayout row) {
        final Handler handler = new Handler(Looper.getMainLooper());
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        final long longPressTimeout = ViewConfiguration.getLongPressTimeout();

        final float[] downRawX = new float[1];
        final float[] downRawY = new float[1];
        final float[] startAbsoluteTop = new float[1];
        final float[] slotHeight = new float[1];
        final int[] homeIndex = new int[1];
        final boolean[] dragging = new boolean[1];
        final boolean[] longPressFired = new boolean[1];
        // Guards against the drop logic (prefs commit + full screen rebuild) ever running
        // more than once per drag session. Diagnostic logging proved that ACTION_UP/CANCEL
        // was re-entering this same case block hundreds of times within a single release
        // (not one slow call -- "refreshLanguagesScreen done" was logged 600+ times in a
        // row, each a few ms apart, together spanning ~2 seconds, which is exactly the
        // "stuck for 2-3 seconds" visual the drop was showing). This flag makes the heavy
        // work idempotent regardless of how many times the event fires.
        final boolean[] dropHandled = new boolean[1];
        final ArrayList<View> virtualOrder = new ArrayList<>();

        final Runnable startDrag = () -> {
            longPressFired[0] = true;
            dragging[0] = true;
            row.setAlpha(0.92f);
            // A real shadow (View.elevation) is deliberately avoided for the "picked up"
            // look: on some devices its GPU shadow layer visibly keeps rendering for a
            // couple of seconds after elevation is reset back to 0 during the view-tree
            // rebuild that follows a drop -- which is exactly what made a just-dropped
            // card look like it was still being held. A background tint gives the same
            // feedback with no shadow layer that can linger.
            row.setBackground(roundedCard(dm("#EAF1FF"), 16));
            row.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            setAncestorsDisallowIntercept(row, true);
        };

        row.setOnTouchListener((v, event) -> {
            // Belt-and-suspenders: nothing this listener does should ever be able to crash the
            // whole app. Any unexpected exception bails out of the drag quietly instead.
            try {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: {
                        dragging[0] = false;
                        longPressFired[0] = false;
                        dropHandled[0] = false;
                        downRawX[0] = event.getRawX();
                        downRawY[0] = event.getRawY();
                        slotHeight[0] = row.getHeight() + dp(6);
                        homeIndex[0] = container.indexOfChild(row);
                        startAbsoluteTop[0] = homeIndex[0] * slotHeight[0];
                        virtualOrder.clear();
                        for (int i = 0; i < container.getChildCount(); i++) {
                            virtualOrder.add(container.getChildAt(i));
                        }
                        handler.removeCallbacks(startDrag);
                        handler.postDelayed(startDrag, longPressTimeout);
                        // Claim the gesture from the settings page's ScrollView *now*, not only
                        // once the long-press fires: otherwise the natural finger wobble of a
                        // real hold crosses the ScrollView's own touch slop first and it steals
                        // the gesture to scroll, so the long-press timer never gets to fire.
                        setAncestorsDisallowIntercept(row, true);
                        return true;
                    }

                    case MotionEvent.ACTION_MOVE: {
                        if (!longPressFired[0]) {
                            float dx = event.getRawX() - downRawX[0];
                            float dy = event.getRawY() - downRawY[0];
                            if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                                // Moved before the long-press fired -- the user wanted to scroll
                                // the page, not pick up the card. Hand the gesture back.
                                handler.removeCallbacks(startDrag);
                                setAncestorsDisallowIntercept(row, false);
                            }
                            return true;
                        }
                        if (!dragging[0] || slotHeight[0] <= 0f || homeIndex[0] < 0) return true;
                        int childCount = container.getChildCount();
                        if (childCount <= 0) return true;

                        float totalDy = event.getRawY() - downRawY[0];
                        float draggedAbsoluteTop = startAbsoluteTop[0] + totalDy;
                        int lastIndex = childCount - 1;
                        // Clamp to the stack's own top/bottom -- a card already first (or
                        // last) has nowhere to go, so it shouldn't visually float off past
                        // the edge of the list while the finger keeps dragging it that way.
                        float maxTop = lastIndex * slotHeight[0];
                        if (draggedAbsoluteTop < 0f) draggedAbsoluteTop = 0f;
                        if (draggedAbsoluteTop > maxTop) draggedAbsoluteTop = maxTop;
                        int desiredIndex = (int) Math.floor((draggedAbsoluteTop + slotHeight[0] / 2f) / slotHeight[0]);
                        if (desiredIndex < 0) desiredIndex = 0;
                        if (desiredIndex > lastIndex) desiredIndex = lastIndex;

                        int currentVirtualIndex = virtualOrder.indexOf(row);
                        if (currentVirtualIndex < 0) return true;
                        if (desiredIndex != currentVirtualIndex) {
                            virtualOrder.remove(currentVirtualIndex);
                            virtualOrder.add(desiredIndex, row);
                        }

                        // Slide every other card to the slot the virtual reorder puts it in --
                        // this is purely visual (translationY), container's real children and
                        // indices never change until the gesture ends.
                        for (int i = 0; i < childCount; i++) {
                            View sibling = container.getChildAt(i);
                            if (sibling == row) continue;
                            int virtualPos = virtualOrder.indexOf(sibling);
                            if (virtualPos < 0) continue;
                            sibling.setTranslationY((virtualPos - i) * slotHeight[0]);
                            if (sibling instanceof LinearLayout) {
                                LinearLayout siblingRow = (LinearLayout) sibling;
                                if (siblingRow.getChildCount() > 0 && siblingRow.getChildAt(0) instanceof TextView) {
                                    ((TextView) siblingRow.getChildAt(0)).setText((virtualPos + 1) + "-");
                                }
                            }
                        }
                        row.setTranslationY(draggedAbsoluteTop - startAbsoluteTop[0]);
                        int draggedVirtualPos = virtualOrder.indexOf(row);
                        if (row.getChildCount() > 0 && row.getChildAt(0) instanceof TextView) {
                            ((TextView) row.getChildAt(0)).setText((draggedVirtualPos + 1) + "-");
                        }
                        return true;
                    }

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        handler.removeCallbacks(startDrag);
                        if (!longPressFired[0] && event.getActionMasked() == MotionEvent.ACTION_UP
                                && Math.abs(event.getRawX() - downRawX[0]) <= touchSlop
                                && Math.abs(event.getRawY() - downRawY[0]) <= touchSlop
                                && row.getTag() instanceof String) {
                            // A plain tap: the language's own page (layout and language settings).
                            final String tapped = (String) row.getTag();
                            soundController.playKeyClick();
                            row.post(() -> openLayoutScreen(tapped, false));
                            setAncestorsDisallowIntercept(row, false);
                            return true;
                        }
                        if (dragging[0] && !dropHandled[0]) {
                            dropHandled[0] = true;
                            // Snapshot the new order now, while virtualOrder is still valid.
                            final List<String> order = new ArrayList<>();
                            for (View v2 : virtualOrder) {
                                Object tag = v2.getTag();
                                if (tag instanceof String) order.add((String) tag);
                            }
                            final boolean orderValid = !virtualOrder.isEmpty() && order.size() == virtualOrder.size();
                            // Drop the "picked up" look (tint, alpha, offset) on this row and
                            // every sibling immediately, synchronously, so the card looks
                            // settled right away.
                            row.setTranslationY(0f);
                            row.setAlpha(1f);
                            row.setBackground(roundedCard(dm(CARD_WHITE), 16));
                            for (int i = 0; i < container.getChildCount(); i++) {
                                container.getChildAt(i).setTranslationY(0f);
                            }
                            // Commit the prefs and rebuild the screen on the NEXT frame,
                            // completely off this touch-dispatch call stack. Diagnostic
                            // logging proved that calling refreshLanguagesScreen() (which
                            // tears down and rebuilds the whole row hierarchy) synchronously
                            // from inside this ACTION_UP/CANCEL handler made this exact case
                            // block get re-entered hundreds of times for a single release --
                            // "refreshLanguagesScreen done" was logged 600+ times in a row,
                            // a few ms apart, together spanning roughly two seconds, which is
                            // exactly the "still looks held for 2-3 seconds" symptom. Mutating
                            // the view tree while Android is still mid-dispatch for this
                            // gesture is what triggered the repeated re-entry; posting the
                            // heavy work to run after dispatch has fully finished avoids that,
                            // and dropHandled[0] makes it a no-op even if onTouch does still
                            // fire again afterward.
                            row.post(() -> {
                                if (orderValid) {
                                    prefs.setEnabledLanguages(order);
                                }
                                refreshLanguagesScreen(root);
                            });
                        }
                        dragging[0] = false;
                        longPressFired[0] = false;
                        virtualOrder.clear();
                        return true;
                    }

                    default:
                        return false;
                }
            } catch (Throwable t) {
                AppLogger.log("MainActivity", "setupLanguageOrderDrag()", t);
                handler.removeCallbacks(startDrag);
                dragging[0] = false;
                longPressFired[0] = false;
                virtualOrder.clear();
                try {
                    row.setTranslationY(0f);
                    row.setAlpha(1f);
                    row.setBackground(roundedCard(dm(CARD_WHITE), 16));
                } catch (Throwable ignored) {
                    // row itself may be in a bad state -- nothing more we can safely do.
                }
                return true;
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 77) {
            // Granted: the switch is already on, so the page stays as it is. Refused: the switch
            // goes back off, redrawn in place (no slide, same scroll position).
            if (!ScreenshotClip.hasPermission(this)) {
                prefs.setScreenshotClipEnabled(false);
                showCoolToast(tr("لم يُمنح إذن الصور، فلا يمكن حفظ لقطات الشاشة", "Photos permission was not granted, so screenshots can't be saved"), true);
                reopenKeepingScroll(this::openClipboardScreen);
            }
        } else if (requestCode == REQ_MUSIC_SYNC_MIC) {
            boolean granted = androidx.core.content.ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (granted) {
                showCoolToast(tr("تم تفعيل طيف الصوت المباشر", "Live FFT Active"), true);
            } else {
                showCoolToast(tr("وضع النبض الأساسي (امنح إذن الميكروفون للطيف المباشر)",
                        "Basic Beat Mode (Grant Mic for Live Spectrum)"), true);
            }
            LinearLayout themeRoot = activeThemeRootRef != null ? activeThemeRootRef.get() : null;
            if (themeRoot != null) {
                refreshThemeScreen(themeRoot);
            }
        }
    }

    /** "Comma key": a comma key in place of the emoji key; emoji then opens on a long-press. */
    private View createCommaIconTile() {
        boolean swipeLangOn = prefs.isSpaceSwipeLangEnabled();
        View tile = createSwitchTile(
                tr("مفتاح الفاصلة", "Comma key"),
                tr("يحل مكان الإيموجي، والإيموجي بالضغط المطوّل",
                        "Replaces the emoji key; long-press for emoji")
                        + (swipeLangOn ? "" : "\n" + tr("رمادي: مفتاح اللغة مكان الإيموجي",
                                "Grey: the language key replaces emoji")),
                // With the swipe switch off the emoji key is already hidden (the language key hosts
                // emoji), so show it as on, greyed, and let a tap explain why it doesn't change.
                swipeLangOn ? prefs.isHideEmojiKey() : true,
                swipeLangOn,
                checked -> prefs.setHideEmojiKey(checked)
        );
        if (!swipeLangOn) {
            tile.setBackground(roundedCard(dm("#E5E7EB"), 16));
            tile.setAlpha(0.8f);
            View swView = ((ViewGroup) tile).getChildAt(1);
            if (swView instanceof ModernToggleSwitch) {
                ((ModernToggleSwitch) swView).setColors(
                        Color.parseColor(dm("#C4C8CF")), Color.parseColor(dm("#D1D5DB")),
                        Color.parseColor(dm("#9CA3AF")), Color.parseColor(dm("#9CA3AF")));
            }
        }
        return tile;
    }

    private void openPreferencesScreen() {
        LinearLayout root = createSubScreenTemplate(tr("التفضيلات", "Preferences"));
        final List<View> prefTiles = new ArrayList<>();

        prefTiles.add(createSwitchTile(
                tr("أحرف كبيرة تلقائياً بداية كل جملة", "Auto-capitalize sentences"),
                tr("يكبّر أول حرف في كل جملة",
                        "Capitalizes each new sentence"),
                prefs.isAutoCapitalizeSentences(),
                checked -> prefs.setAutoCapitalizeSentences(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("حروف إنجليزية كابيتال", "Uppercase English keys"),
                tr("يعرض حروف QWERTY كابيتال", "Shows QWERTY keys in capitals"),
                prefs.isAlwaysShowUppercaseKeycapsEn(),
                checked -> prefs.setAlwaysShowUppercaseKeycapsEn(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("نقطة بضغط المسافة مرتين", "Double-tap space for period"),
                tr("ضغطتان على المسافة تكتب «. »", "Inserts \". \" on double-tap"),
                prefs.isDoubleSpacePeriod(),
                checked -> prefs.setDoubleSpacePeriod(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("الرجوع للحروف بعد الفاصلة العليا", "Auto-switch after apostrophe"),
                tr("يرجع للحروف بعد كتابة (')", "Returns to letters after typing (')"),
                prefs.isAutoSwitchAfterApostrophe(),
                checked -> prefs.setAutoSwitchAfterApostrophe(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("مسافة تلقائية بعد ؟ و !", "Auto-space after ? and !"),
                tr("يضيف مسافة بعد ؟ أو !",
                        "Adds a space after ? or !"),
                prefs.isAutoSpaceAfterPunctuation(),
                checked -> prefs.setAutoSpaceAfterPunctuation(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("حذف المسافة قبل . ، ؟", "Auto-remove space before . , ?"),
                tr("تلتصق علامات الترقيم بالكلمة",
                        "Snaps punctuation to the word"),
                prefs.isRemoveSpaceBeforePunct(),
                checked -> prefs.setRemoveSpaceBeforePunct(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("زر التراجع بعد المسح", "Undo after deleting"),
                tr("يرجّع النص المحذوف", "Brings back deleted text"),
                prefs.isUndoAfterDeleteEnabled(),
                checked -> prefs.setUndoAfterDeleteEnabled(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("صف الأرقام أعلى الحروف", "Number row"),
                tr("صف 1-0 دائم فوق الحروف", "Adds a 1-0 row above the letters"),
                prefs.isNumberRowEnabled(),
                checked -> prefs.setNumberRowEnabled(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("صف الأرقام لكلمات المرور", "Number row for passwords"),
                tr("يظهر صف الأرقام في حقول كلمات المرور", "Shows the number row in password fields"),
                prefs.isNumberRowForPasswords(),
                checked -> prefs.setNumberRowForPasswords(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("أرقام عربية هندية (١٢٣)", "Arabic-Indic digits (١٢٣)"),
                tr("يكتب ١٢٣ بدل 123 في العربي", "Types ١٢٣ instead of 123 in Arabic"),
                prefs.isArabicIndicDigits(),
                checked -> prefs.setArabicIndicDigits(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("تلميحات الرموز", "Symbol hints"),
                tr("يظهر رمز الضغط المطوّل صغيراً على أزرار صفحة الرموز",
                        "Shows each symbol key's long-press symbol in its corner"),
                prefs.isSymbolHintsEnabled(),
                checked -> prefs.setSymbolHintsEnabled(checked)
        ));

        prefTiles.add(createSwitchTile(
                tr("رموز بالضغط المطوّل", "Symbols on long-press"),
                tr("ضغطة مطوّلة على الحرف تعطي رقماً أو رمزاً (للحروف اللاتينية)",
                        "Long-press a Latin letter for a number or symbol"),
                prefs.isLetterSymbolsEnabled(),
                checked -> prefs.setLetterSymbolsEnabled(checked)
        ));

        View longPressDelay = buildSizerCard(
                tr("مدة الضغط المطوّل", "Long-press delay"),
                prefs.getLongPressDelayMs() / 10, KeyboardPreferences.DEFAULT_LONG_PRESS_DELAY_MS / 10,
                KeyboardPreferences.MIN_LONG_PRESS_DELAY_MS / 10, KeyboardPreferences.MAX_LONG_PRESS_DELAY_MS / 10,
                v -> prefs.setLongPressDelayMs(v * 10),
                v -> v * 10 + " ms");

        // 0 auto-capitalize, 1 uppercase keycaps, 2 double-space period, 3 apostrophe switch,
        // 4 space after ? !, 5 no space before . , ?, 6 undo after deleting, 7 number row,
        // 8 number row for passwords, 9 Arabic-Indic digits, 10 symbol hints, 11 symbols on long-press.
        addGroup(root, tr("الكتابة", "Typing"),
                prefTiles.get(0), prefTiles.get(2), prefTiles.get(4), prefTiles.get(5), prefTiles.get(6), prefTiles.get(3));
        addGroup(root, tr("الأزرار والأرقام", "Keys & numbers"),
                prefTiles.get(1), createCommaIconTile(), prefTiles.get(7), prefTiles.get(8), prefTiles.get(9),
                prefTiles.get(10), prefTiles.get(11), longPressDelay);

        addFoldSection(root, tr("وضع التخفي", "Incognito mode"),
                createSwitchTile(
                        tr("وضع التخفي", "Incognito mode"),
                        tr("بدون تعلّم وبدون حفظ في الحافظة",
                        "No learning, no clipboard history"),
                        prefs.isIncognitoMode(),
                        checked -> prefs.setIncognitoMode(checked)),
                createSwitchTile(
                        tr("إخفاء كلماتي المتعلَّمة في التخفي", "Hide learned words in incognito"),
                        tr("اقتراحات من القاموس الأساسي فقط",
                        "Base dictionary suggestions only"),
                        prefs.isHideLearnedInIncognito(),
                        checked -> prefs.setHideLearnedInIncognito(checked)));

        LinearLayout oneHandCard = createGroupedWhiteCard();
        oneHandCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        oneHandCard.addView(createExclusiveRadioList(
                tr(new String[]{"معطّل (عرض كامل)", "جهة اليسار", "جهة اليمين"},
                        new String[]{"Off (full width)", "Left side", "Right side"}),
                prefs.getOneHandedMode(),
                idx -> prefs.setOneHandedMode(idx)));
        addFoldSection(root, tr("وضع اليد الواحدة", "One-handed mode"), oneHandCard);

        LinearLayout splitCard = createGroupedWhiteCard();
        splitCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        splitCard.addView(createExclusiveRadioList(
                tr(new String[]{"تلقائي حسب الشاشة", "مفعّل دائماً", "معطّل دائماً"},
                        new String[]{"Automatic (wide screens)", "Always on", "Always off"}),
                prefs.getSplitKeyboardMode(),
                idx -> prefs.setSplitKeyboardMode(idx)));
        addFoldSection(root, tr("تقسيم الكيبورد على الشاشات الكبيرة", "Split keyboard on large screens"), splitCard);
    }

    /** A folded group: a title row that slides the given views open or closed (starts closed). */
    private void addFoldSection(LinearLayout root, String title, View... items) {
        addFoldSectionWithValue(root, title, null, items);
    }

    /** A folded card like {@link #addFoldSection}, with an optional line under the title (e.g. the
     *  current choice) that the caller can update. */
    private void addFoldSectionWithValue(LinearLayout root, String title, TextView valueLine, View... items) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        for (View v : items) box.addView(v);
        box.setVisibility(View.GONE);

        LinearLayout card = createFoldHeaderRow(title, valueLine, box);
        card.setBackground(roundedCard(dm(CARD_WHITE), 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(6);
        card.setLayoutParams(lp);
        root.addView(card);
        root.addView(box);
    }

    /** A folded row that sits inside a group card (see {@link #addGroup}): the title row, and
     *  under it, in the same card, the given views slide open or closed (starts closed). */
    private LinearLayout createGroupFoldTile(String title, TextView valueLine, View... items) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        for (View v : items) box.addView(v);
        box.setVisibility(View.GONE);
        tile.addView(createFoldHeaderRow(title, valueLine, box));
        tile.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return tile;
    }

    /** The tappable title row of a fold: title, optional value line in blue, and a chevron. */
    private LinearLayout createFoldHeaderRow(String title, TextView valueLine, final View box) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView titleView = new TextView(this);
        titleView.setText(title);
        styleOptionTitle(titleView);
        if (valueLine == null) {
            card.addView(titleView);
            View spacer = new View(this);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            card.addView(spacer);
        } else {
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            texts.addView(titleView);
            valueLine.setTextColor(Color.parseColor(dm("#2563EB")));
            styleOptionSummarySize(valueLine);
            texts.addView(valueLine);
            card.addView(texts);
        }

        final View chevron = greyIcon(R.drawable.ms_expand_more);
        LinearLayout.LayoutParams lpChevron = new LinearLayout.LayoutParams(dp(24), dp(24));
        lpChevron.setMarginStart(dp(16));
        chevron.setLayoutParams(lpChevron);
        card.addView(chevron);

        final boolean[] open = {false};
        card.setOnClickListener(v -> {
            open[0] = !open[0];
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            chevron.animate().rotation(open[0] ? 180f : 0f).setDuration(220).start();
            animateFold(box, open[0]);
        });
        return card;
    }

    private void openThemeAndStyleScreen() {
        openAppearanceScreen();
    }

    private void openAppearanceScreen() {
        LinearLayout root = createSubScreenTemplate(tr("الثيمات", "Themes"));
        fillAppearanceScreen(root);
    }

    private void setVibrationSliderEnabled(View card, boolean enabled) {
        card.setAlpha(enabled ? 1f : 0.45f);
        if (card instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) card;
            for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setEnabled(enabled);
        }
    }

    /** A switch tile placed as the top row of a card: the card draws the background. */
    private View cardRow(View tile) {
        tile.setBackground(null);
        ViewGroup.LayoutParams raw = tile.getLayoutParams();
        LinearLayout.LayoutParams lp = raw instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) raw
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 0;
        lp.bottomMargin = 0;
        tile.setLayoutParams(lp);
        return tile;
    }

    /** A slider row inside a card (label and slider, no background of its own). */
    private LinearLayout sliderBlock() {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(16), dp(6), dp(16), dp(12));
        block.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return block;
    }

    /** True when the phone's System sound (the one key sounds play on) is off: its volume is at
     *  zero, the stream is muted, or the phone is on Vibrate or Mute (Samsung can keep a non-zero
     *  System volume level while muted). */
    private boolean isSystemSoundMuted() {
        try {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return false;
            int stream = android.media.AudioManager.STREAM_SYSTEM;
            return am.getStreamVolume(stream) == 0
                    || am.isStreamMute(stream)
                    || am.getRingerMode() != android.media.AudioManager.RINGER_MODE_NORMAL;
        } catch (Exception e) {
            return false;
        }
    }

    /** The "Follow system sound" line shown on the sound sliders while the System volume is zero. */
    private TextView createSystemSoundNote() {
        TextView note = new TextView(this);
        note.setText(tr("يتبع صوت النظام", "Follow system sound"));
        styleOptionSummary(note);
        note.setVisibility(View.GONE);
        return note;
    }

    private String vibrationLabel(int ms) {
        return tr("قوة الاهتزاز: ", "Vibration strength: ")
                + (ms == 0 ? tr("افتراضي النظام", "System default") : ms + " ms");
    }

    private void refreshThemeScreen(LinearLayout root) {
        activeThemeRootRef = new java.lang.ref.WeakReference<>(root);
        root.removeViews(1, root.getChildCount() - 1);
        fillAppearanceScreen(root);
    }

    private void fillAppearanceScreen(final LinearLayout root) {
        LinearLayout themeCard = createGroupedWhiteCard();
        themeCard.setPadding(dp(14), dp(12), dp(14), dp(12));

        themeCard.addView(sectionHeader(tr("لون الثيم", "Theme color")));

        String[] themeNames = tr(
                new String[]{"أسود مطفي", "افتراضي", "كحلي داكن", "أخضر غابة", "تلقائي", "متدرج", "Neo RGB LED", "ديناميكي", "فضي", "نيون"},
                new String[]{"Matte black", "Default", "Midnight slate", "Forest green", "Auto", "Gradient", "Neo RGB LED", "Dynamic", "Silver", "Neon"});
        // Each tile is a tiny keyboard (like Gboard's): the theme's background, its space bar and
        // the chosen Enter color. Colors match the keyboard's own theme colors.
        final int curEnter = prefs.getEnterColor();
        List<View> themeTiles = new ArrayList<>();
        // Auto first (leftmost), then Default (white) before Matte black, then the rest.
        // Dynamic (wallpaper colors) needs Android 12, so older phones don't list it.
        int[] themeOrder = DynamicTheme.available()
                ? new int[]{KeyboardPreferences.THEME_AUTO, KeyboardPreferences.THEME_DYNAMIC, 1,
                        KeyboardPreferences.THEME_SILVER, 0, 2, 3, KeyboardPreferences.THEME_GRADIENT, KeyboardPreferences.THEME_NEO, KeyboardPreferences.THEME_NEO_RGB_LED}
                : new int[]{KeyboardPreferences.THEME_AUTO, 1, KeyboardPreferences.THEME_SILVER, 0, 2, 3,
                        KeyboardPreferences.THEME_GRADIENT, KeyboardPreferences.THEME_NEO, KeyboardPreferences.THEME_NEO_RGB_LED};
        for (int oi = 0; oi < themeOrder.length; oi++) {
            final int i = themeOrder[oi];
            final int idx = i;
            int t = i == KeyboardPreferences.THEME_AUTO ? KeyboardPreferences.THEME_GBOARD_WHITE : i;
            themeTiles.add(createPreviewTile(themeNames[i], t, curEnter != 0 ? curEnter : swatchDefaultEnter(t),
                    prefs.getRawThemeMode() == i,
                    v -> {
                        prefs.setThemeMode(idx);
                        // Gradient, Neon, Neo RGB LED and Dynamic come with their own Enter color;
                        // the other themes use the usual blue unless another color was picked.
                        if (idx == KeyboardPreferences.THEME_GRADIENT || idx == KeyboardPreferences.THEME_NEO
                                || idx == KeyboardPreferences.THEME_NEO_RGB_LED
                                || idx == KeyboardPreferences.THEME_DYNAMIC) {
                            prefs.setEnterColor(0);
                        } else if (prefs.getEnterColor() == 0) {
                            prefs.setEnterColor(0xFF8AB4F8);
                        }
                        refreshThemeScreen(root);
                    }, i == KeyboardPreferences.THEME_AUTO, true));
        }
        // Three per row, the same size as the key shape tiles.
        addTileGrid(themeCard, themeTiles, 3);
        if (prefs.getRawThemeMode() == KeyboardPreferences.THEME_NEO_RGB_LED) {
            LinearLayout neoControls = new LinearLayout(this);
            neoControls.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            boxLp.topMargin = dp(12);
            neoControls.setLayoutParams(boxLp);

            // Speed slider box is declared ahead so mode + tap-wave controls can update its enabled state live.
            final LinearLayout speedBox = new LinearLayout(this);
            speedBox.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams speedBoxLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            speedBoxLp.topMargin = dp(10);
            speedBox.setLayoutParams(speedBoxLp);

            final SeekBar speedSeek = new SeekBar(this);
            final ModernToggleSwitch tapSwitch = new ModernToggleSwitch(this);
            final Runnable syncSpeedEnabled = () -> {
                int mode = prefs.getRgbLedMode();
                boolean continuousMode = mode != KeyboardPreferences.RGB_MODE_STATIC
                        && mode != KeyboardPreferences.RGB_MODE_TAP_REACTIVE;
                boolean active = continuousMode || prefs.isRgbTapWaveEnabled() || prefs.isRgbSwipeTrailEnabled();
                speedSeek.setEnabled(active);
                speedBox.setAlpha(active ? 1f : 0.45f);
            };

            // 1) Animation mode (5 modes in 2 clean segmented rows)
            TextView modeTitle = new TextView(this);
            modeTitle.setText(tr("نمط الحركة", "Animation mode"));
            modeTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            modeTitle.setTypeface(Typeface.DEFAULT_BOLD);
            modeTitle.setTextColor(Color.parseColor(dm("#4B5563")));
            modeTitle.setPadding(dp(2), 0, dp(2), dp(6));
            neoControls.addView(modeTitle);

            LinearLayout modeGroup = new LinearLayout(this);
            modeGroup.setOrientation(LinearLayout.VERTICAL);
            modeGroup.setPadding(dp(2), dp(2), dp(2), dp(2));
            modeGroup.setBackground(roundedCard(dm("#EFF0F3"), 11));

            LinearLayout modeRow1 = new LinearLayout(this);
            modeRow1.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout modeRow2 = new LinearLayout(this);
            modeRow2.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams modeRow2Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            modeRow2Lp.topMargin = dp(2);
            modeRow2.setLayoutParams(modeRow2Lp);

            String[] modeLabels = tr(
                    new String[]{"موجة Neo", "موجة اللمس", "نبض", "قطري", "ثابت"},
                    new String[]{"Neo Wave", "Tap Wave", "Breathing", "Diagonal", "Static"});
            final int curRgbMode = prefs.getRgbLedMode();
            final TextView[] modeBtns = new TextView[5];
            for (int mi = 0; mi < 5; mi++) {
                final int modeVal = mi;
                TextView btn = sizerToggleButton(modeLabels[mi], curRgbMode == modeVal);
                btn.setPadding(dp(6), dp(6), dp(6), dp(6));
                btn.setMaxLines(1);
                btn.setEllipsize(android.text.TextUtils.TruncateAt.END);
                btn.setOnClickListener(v -> {
                    prefs.setRgbLedMode(modeVal);
                    setSizerToggleSelected(modeBtns, modeVal);
                    if (modeVal == KeyboardPreferences.RGB_MODE_TAP_REACTIVE && !prefs.isRgbTapWaveEnabled()) {
                        prefs.setRgbTapWaveEnabled(true);
                        tapSwitch.setChecked(true);
                    }
                    syncSpeedEnabled.run();
                });
                modeBtns[mi] = btn;
                (mi < 3 ? modeRow1 : modeRow2).addView(btn,
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            modeGroup.addView(modeRow1);
            modeGroup.addView(modeRow2);
            neoControls.addView(modeGroup);

            // 2) Neo color palette (4 presets in a clean 2x2 segmented group)
            TextView palTitle = new TextView(this);
            palTitle.setText(tr("ألوان Neo", "Neo color"));
            palTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            palTitle.setTypeface(Typeface.DEFAULT_BOLD);
            palTitle.setTextColor(Color.parseColor(dm("#4B5563")));
            palTitle.setPadding(dp(2), dp(10), dp(2), dp(6));
            neoControls.addView(palTitle);

            LinearLayout palGroup = new LinearLayout(this);
            palGroup.setOrientation(LinearLayout.VERTICAL);
            palGroup.setPadding(dp(2), dp(2), dp(2), dp(2));
            palGroup.setBackground(roundedCard(dm("#EFF0F3"), 11));
            LinearLayout palRow1 = new LinearLayout(this);
            palRow1.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout palRow2 = new LinearLayout(this);
            palRow2.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams palRow2Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            palRow2Lp.topMargin = dp(2);
            palRow2.setLayoutParams(palRow2Lp);

            String[] palLabels = tr(
                    new String[]{"قوس Neo", "سايبر Neo", "هايبر بلازما", "لون واحد"},
                    new String[]{"Neo Rainbow", "Cyber Neo", "Hyper Plasma", "Single Neon"});
            final int curPal = prefs.getRgbLedPalette();
            final TextView[] palBtns = new TextView[4];
            for (int pi = 0; pi < 4; pi++) {
                final int palVal = pi;
                TextView btn = sizerToggleButton(palLabels[pi], curPal == palVal);
                btn.setPadding(dp(6), dp(6), dp(6), dp(6));
                btn.setMaxLines(1);
                btn.setEllipsize(android.text.TextUtils.TruncateAt.END);
                btn.setOnClickListener(v -> {
                    prefs.setRgbLedPalette(palVal);
                    setSizerToggleSelected(palBtns, palVal);
                    refreshThemeScreen(root);
                });
                palBtns[pi] = btn;
                (pi < 2 ? palRow1 : palRow2).addView(btn,
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            palGroup.addView(palRow1);
            palGroup.addView(palRow2);
            neoControls.addView(palGroup);

            // Single-color neon swatch picker (shown when Single Neon is selected)
            if (curPal == KeyboardPreferences.RGB_PALETTE_SINGLE) {
                LinearLayout swatchRow = new LinearLayout(this);
                swatchRow.setOrientation(LinearLayout.HORIZONTAL);
                swatchRow.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams swatchRowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                swatchRowLp.topMargin = dp(8);
                swatchRow.setLayoutParams(swatchRowLp);

                final int[] singleColors = {
                        0xFF00F0FF, // Electric Cyan
                        0xFF2979FF, // Laser Blue
                        0xFF00FF87, // Toxic Green
                        0xFFA855F7, // Neon Purple
                        0xFFFF007F, // Hot Pink
                        0xFFFFD600  // Cyber Gold
                };
                final int curSingleColor = prefs.getRgbSingleColor();
                final int ringColor = Color.parseColor(dm("#2563EB"));
                final int unselectedRing = Color.parseColor(dm("#D1D5DB"));
                for (int si = 0; si < singleColors.length; si++) {
                    final int col = singleColors[si];
                    boolean isSel = (curSingleColor == col);
                    FrameLayout cell = new FrameLayout(this);
                    LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                            0, dp(38), 1f);
                    cell.setLayoutParams(cellLp);

                    FrameLayout ring = new FrameLayout(this);
                    FrameLayout.LayoutParams ringLp = new FrameLayout.LayoutParams(dp(32), dp(32));
                    ringLp.gravity = Gravity.CENTER;
                    GradientDrawable ringBg = new GradientDrawable();
                    ringBg.setShape(GradientDrawable.OVAL);
                    ringBg.setColor(Color.TRANSPARENT);
                    ringBg.setStroke(dp(isSel ? 2 : 1), isSel ? ringColor : unselectedRing);
                    ring.setBackground(ringBg);

                    View dot = new View(this);
                    FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dp(22), dp(22));
                    dotLp.gravity = Gravity.CENTER;
                    GradientDrawable dotBg = new GradientDrawable();
                    dotBg.setShape(GradientDrawable.OVAL);
                    dotBg.setColor(col);
                    dot.setBackground(dotBg);
                    ring.addView(dot, dotLp);

                    cell.addView(ring, ringLp);
                    cell.setOnClickListener(v -> {
                        prefs.setRgbSingleColor(col);
                        refreshThemeScreen(root);
                    });
                    swatchRow.addView(cell);
                }
                neoControls.addView(swatchRow);
            }

            // 3) Tap wave animation toggle
            LinearLayout tapRow = new LinearLayout(this);
            tapRow.setOrientation(LinearLayout.HORIZONTAL);
            tapRow.setGravity(Gravity.CENTER_VERTICAL);
            tapRow.setPadding(dp(2), dp(12), dp(2), dp(2));
            TextView tapLabel = new TextView(this);
            tapLabel.setText(tr("موجة اللمس", "Tap wave animation"));
            tapLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            tapLabel.setTypeface(Typeface.DEFAULT_BOLD);
            tapLabel.setTextColor(Color.parseColor(dm("#111827")));
            tapLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tapSwitch.setColors(
                    Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#D1D5DB")),
                    Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#9CA3AF")));
            tapSwitch.setChecked(prefs.isRgbTapWaveEnabled());
            tapSwitch.setOnToggleListener(checked -> {
                prefs.setRgbTapWaveEnabled(checked);
                syncSpeedEnabled.run();
            });
            tapRow.addView(tapLabel);
            tapRow.addView(tapSwitch);
            neoControls.addView(tapRow);

            // 4) Swipe neon trail toggle
            LinearLayout swipeRow = new LinearLayout(this);
            swipeRow.setOrientation(LinearLayout.HORIZONTAL);
            swipeRow.setGravity(Gravity.CENTER_VERTICAL);
            swipeRow.setPadding(dp(2), dp(8), dp(2), dp(2));
            TextView swipeLabel = new TextView(this);
            swipeLabel.setText(tr("أثر السحب المضيء", "Swipe neon trail"));
            swipeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            swipeLabel.setTypeface(Typeface.DEFAULT_BOLD);
            swipeLabel.setTextColor(Color.parseColor(dm("#111827")));
            swipeLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ModernToggleSwitch swipeSwitch = new ModernToggleSwitch(this);
            swipeSwitch.setColors(
                    Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#D1D5DB")),
                    Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#9CA3AF")));
            swipeSwitch.setChecked(prefs.isRgbSwipeTrailEnabled());
            swipeSwitch.setOnToggleListener(checked -> {
                prefs.setRgbSwipeTrailEnabled(checked);
                syncSpeedEnabled.run();
            });
            swipeRow.addView(swipeLabel);
            swipeRow.addView(swipeSwitch);
            neoControls.addView(swipeRow);

            // 5) Custom animation speed slider (0.5x – 2.5x, step 0.1x)
            LinearLayout speedHeader = new LinearLayout(this);
            speedHeader.setOrientation(LinearLayout.HORIZONTAL);
            speedHeader.setGravity(Gravity.CENTER_VERTICAL);
            speedHeader.setPadding(dp(2), 0, dp(2), dp(4));
            TextView speedTitle = new TextView(this);
            speedTitle.setText(tr("سرعة الحركة", "Animation speed"));
            speedTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            speedTitle.setTypeface(Typeface.DEFAULT_BOLD);
            speedTitle.setTextColor(Color.parseColor(dm("#4B5563")));
            speedTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final int curSpeed = prefs.getRgbLedSpeed();
            final TextView speedValTv = new TextView(this);
            speedValTv.setText(String.format(java.util.Locale.US, "%.1fx", curSpeed / 100f));
            speedValTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            speedValTv.setTypeface(Typeface.DEFAULT_BOLD);
            speedValTv.setTextColor(Color.parseColor(dm("#2563EB")));
            speedHeader.addView(speedTitle);
            speedHeader.addView(speedValTv);
            speedBox.addView(speedHeader);

            speedSeek.setMax(20); // 50..250 in steps of 10 (0.5x..2.5x)
            speedSeek.setProgress(Math.max(0, Math.min(20, (curSpeed - 50) / 10)));
            speedSeek.setPadding(dp(12), dp(8), dp(12), dp(4));
            final SaveThrottle speedSave = new SaveThrottle(speedSeek, prefs::setRgbLedSpeed);
            speedSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int pct = 50 + progress * 10;
                    speedValTv.setText(String.format(java.util.Locale.US, "%.1fx", pct / 100f));
                    if (fromUser) speedSave.set(pct);
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    speedSave.flush();
                }
            });
            speedBox.addView(speedSeek);
            syncSpeedEnabled.run();
            neoControls.addView(speedBox);

            // 6) Glow brightness slider (30% – 100%, step 5%)
            LinearLayout brightBox = new LinearLayout(this);
            brightBox.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams brightBoxLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            brightBoxLp.topMargin = dp(8);
            brightBox.setLayoutParams(brightBoxLp);

            LinearLayout brightHeader = new LinearLayout(this);
            brightHeader.setOrientation(LinearLayout.HORIZONTAL);
            brightHeader.setGravity(Gravity.CENTER_VERTICAL);
            brightHeader.setPadding(dp(2), 0, dp(2), dp(4));
            TextView brightTitle = new TextView(this);
            brightTitle.setText(tr("سطوع الإضاءة", "Glow brightness"));
            brightTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            brightTitle.setTypeface(Typeface.DEFAULT_BOLD);
            brightTitle.setTextColor(Color.parseColor(dm("#4B5563")));
            brightTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final int curBright = prefs.getRgbLedBrightness();
            final TextView brightValTv = new TextView(this);
            brightValTv.setText(curBright + "%");
            brightValTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            brightValTv.setTypeface(Typeface.DEFAULT_BOLD);
            brightValTv.setTextColor(Color.parseColor(dm("#2563EB")));
            brightHeader.addView(brightTitle);
            brightHeader.addView(brightValTv);
            brightBox.addView(brightHeader);

            SeekBar brightSeek = new SeekBar(this);
            brightSeek.setMax(14); // 30..100 in steps of 5
            brightSeek.setProgress(Math.max(0, Math.min(14, (curBright - 30) / 5)));
            brightSeek.setPadding(dp(12), dp(8), dp(12), dp(4));
            final SaveThrottle brightSave = new SaveThrottle(brightSeek, prefs::setRgbLedBrightness);
            brightSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int pct = 30 + progress * 5;
                    brightValTv.setText(pct + "%");
                    if (fromUser) brightSave.set(pct);
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    brightSave.flush();
                }
            });
            brightBox.addView(brightSeek);
            neoControls.addView(brightBox);

            // 7) Auto battery saver toggle
            LinearLayout batteryRow = new LinearLayout(this);
            batteryRow.setOrientation(LinearLayout.HORIZONTAL);
            batteryRow.setGravity(Gravity.CENTER_VERTICAL);
            batteryRow.setPadding(dp(2), dp(10), dp(2), dp(2));
            TextView batteryLabel = new TextView(this);
            batteryLabel.setText(tr("توفير البطارية تلقائياً", "Auto battery saver"));
            batteryLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            batteryLabel.setTypeface(Typeface.DEFAULT_BOLD);
            batteryLabel.setTextColor(Color.parseColor(dm("#111827")));
            batteryLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ModernToggleSwitch batterySwitch = new ModernToggleSwitch(this);
            batterySwitch.setColors(
                    Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#D1D5DB")),
                    Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#9CA3AF")));
            batterySwitch.setChecked(prefs.isRgbAutoBatterySaverEnabled());
            batterySwitch.setOnToggleListener(prefs::setRgbAutoBatterySaverEnabled);
            batteryRow.addView(batteryLabel);
            batteryRow.addView(batterySwitch);
            neoControls.addView(batteryRow);

            themeCard.addView(neoControls);
        }
        if (prefs.getRawThemeMode() == KeyboardPreferences.THEME_AUTO) {
            LinearLayout autoControls = new LinearLayout(this);
            autoControls.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams autoLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            autoLp.topMargin = dp(12);
            autoControls.setLayoutParams(autoLp);
            autoControls.setPadding(dp(12), dp(12), dp(12), dp(12));
            autoControls.setBackground(roundedCard(dm("#F3F4F6"), 14));

            TextView autoHeader = new TextView(this);
            autoHeader.setText(tr("إعدادات التبديل التلقائي (النهار / الليل)", "Auto Day / Night Settings"));
            autoHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            autoHeader.setTypeface(Typeface.DEFAULT_BOLD);
            autoHeader.setTextColor(Color.parseColor(dm("#111827")));
            autoControls.addView(autoHeader);

            final int[] concreteThemeIds = {
                    KeyboardPreferences.THEME_GBOARD_WHITE,
                    KeyboardPreferences.THEME_BLACKBERRY_DARK,
                    KeyboardPreferences.THEME_MIDNIGHT_SLATE,
                    KeyboardPreferences.THEME_FOREST_GREEN,
                    KeyboardPreferences.THEME_GRADIENT,
                    KeyboardPreferences.THEME_NEO_RGB_LED
            };
            final String[] concreteThemeLabels = tr(
                    new String[]{"أبيض افتراضي", "أسود مطفي", "كحلي داكن", "أخضر غابة", "متدرج", "Neo RGB"},
                    new String[]{"Default White", "Matte Black", "Midnight", "Forest", "Gradient", "Neo RGB"});

            // Day Theme picker
            TextView dayLabel = new TextView(this);
            dayLabel.setText(tr("سمة النهار", "Day theme"));
            dayLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            dayLabel.setTypeface(Typeface.DEFAULT_BOLD);
            dayLabel.setTextColor(Color.parseColor(dm("#4B5563")));
            dayLabel.setPadding(dp(2), dp(10), dp(2), dp(5));
            autoControls.addView(dayLabel);

            autoControls.addView(buildThemeChoiceGrid(concreteThemeIds, concreteThemeLabels,
                    prefs.getAutoDayTheme(), chosen -> {
                        prefs.setAutoDayTheme(chosen);
                        refreshThemeScreen(root);
                    }));

            // Night Theme picker
            TextView nightLabel = new TextView(this);
            nightLabel.setText(tr("سمة الليل", "Night theme"));
            nightLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            nightLabel.setTypeface(Typeface.DEFAULT_BOLD);
            nightLabel.setTextColor(Color.parseColor(dm("#4B5563")));
            nightLabel.setPadding(dp(2), dp(10), dp(2), dp(5));
            autoControls.addView(nightLabel);

            autoControls.addView(buildThemeChoiceGrid(concreteThemeIds, concreteThemeLabels,
                    prefs.getAutoNightTheme(), chosen -> {
                        prefs.setAutoNightTheme(chosen);
                        refreshThemeScreen(root);
                    }));

            // Trigger mode: Follow System Dark Mode vs Custom Time Schedule
            TextView trigLabel = new TextView(this);
            trigLabel.setText(tr("طريقة التبديل", "Switch trigger"));
            trigLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            trigLabel.setTypeface(Typeface.DEFAULT_BOLD);
            trigLabel.setTextColor(Color.parseColor(dm("#4B5563")));
            trigLabel.setPadding(dp(2), dp(10), dp(2), dp(5));
            autoControls.addView(trigLabel);

            LinearLayout trigRow = new LinearLayout(this);
            trigRow.setOrientation(LinearLayout.HORIZONTAL);
            trigRow.setPadding(dp(2), dp(2), dp(2), dp(2));
            trigRow.setBackground(roundedCard(dm("#FFFFFF"), 11));
            final int curTrigger = prefs.getAutoTriggerMode();
            TextView sysBtn = sizerToggleButton(tr("حسب وضع النظام", "Follow System Dark"),
                    curTrigger == KeyboardPreferences.AUTO_TRIGGER_SYSTEM);
            TextView schedBtn = sizerToggleButton(tr("جدول زمني مخصص", "Custom Schedule"),
                    curTrigger == KeyboardPreferences.AUTO_TRIGGER_SCHEDULE);
            sysBtn.setMaxLines(1);
            schedBtn.setMaxLines(1);
            sysBtn.setOnClickListener(v -> {
                prefs.setAutoTriggerMode(KeyboardPreferences.AUTO_TRIGGER_SYSTEM);
                refreshThemeScreen(root);
            });
            schedBtn.setOnClickListener(v -> {
                prefs.setAutoTriggerMode(KeyboardPreferences.AUTO_TRIGGER_SCHEDULE);
                refreshThemeScreen(root);
            });
            trigRow.addView(sysBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            trigRow.addView(schedBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            autoControls.addView(trigRow);

            if (curTrigger == KeyboardPreferences.AUTO_TRIGGER_SCHEDULE) {
                LinearLayout timeRow = new LinearLayout(this);
                timeRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                timeLp.topMargin = dp(8);
                timeRow.setLayoutParams(timeLp);

                final int startMin = prefs.getAutoNightStartMinutes();
                final int endMin = prefs.getAutoNightEndMinutes();

                TextView startPill = new TextView(this);
                startPill.setText(tr("بدء الليل: ", "Night starts: ") + formatTimeOfDay(startMin));
                startPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                startPill.setTypeface(Typeface.DEFAULT_BOLD);
                startPill.setGravity(Gravity.CENTER);
                startPill.setTextColor(Color.parseColor(dm("#1E3A8A")));
                startPill.setBackground(roundedCard(dm("#DBEAFE"), 10));
                startPill.setPadding(dp(8), dp(9), dp(8), dp(9));
                startPill.setOnClickListener(v -> {
                    int h = startMin / 60, m = startMin % 60;
                    new android.app.TimePickerDialog(this, (tp, hh, mm) -> {
                        prefs.setAutoNightStartMinutes(hh * 60 + mm);
                        refreshThemeScreen(root);
                    }, h, m, true).show();
                });

                TextView endPill = new TextView(this);
                endPill.setText(tr("بدء النهار: ", "Day starts: ") + formatTimeOfDay(endMin));
                endPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                endPill.setTypeface(Typeface.DEFAULT_BOLD);
                endPill.setGravity(Gravity.CENTER);
                endPill.setTextColor(Color.parseColor(dm("#1E3A8A")));
                endPill.setBackground(roundedCard(dm("#DBEAFE"), 10));
                endPill.setPadding(dp(8), dp(9), dp(8), dp(9));
                endPill.setOnClickListener(v -> {
                    int h = endMin / 60, m = endMin % 60;
                    new android.app.TimePickerDialog(this, (tp, hh, mm) -> {
                        prefs.setAutoNightEndMinutes(hh * 60 + mm);
                        refreshThemeScreen(root);
                    }, h, m, true).show();
                });

                LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                spLp.rightMargin = dp(6);
                timeRow.addView(startPill, spLp);
                timeRow.addView(endPill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                autoControls.addView(timeRow);
            }

            themeCard.addView(autoControls);
        }
        root.addView(themeCard);

        // Custom Photo Background card (gallery photo + blur/dim/key opacity)
        LinearLayout photoCard = createGroupedWhiteCard();
        photoCard.setPadding(dp(14), dp(12), dp(14), dp(14));
        photoCard.addView(sectionHeader(tr("خلفية صورة مخصصة", "Custom photo background")));

        TextView photoDesc = new TextView(this);
        photoDesc.setText(tr(
                "اختر أي صورة من المعرض كخلفية للكيبورد مع تحكم كامل بالتمويه والتعتيم وشفافية الأزرار",
                "Use any gallery photo behind your keys with blur, dim & key opacity controls"));
        styleOptionSummary(photoDesc);
        photoDesc.setPadding(0, dp(2), 0, dp(10));
        photoCard.addView(photoDesc);

        final boolean hasPhoto = BkeyPhotoThemeHelper.hasSavedPhoto(this);
        LinearLayout photoBtnRow = new LinearLayout(this);
        photoBtnRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView pickPhotoBtn = new TextView(this);
        pickPhotoBtn.setText(hasPhoto
                ? tr("تغيير الصورة", "Change Photo")
                : tr("اختيار صورة من المعرض", "Choose Photo from Gallery"));
        pickPhotoBtn.setTextColor(Color.WHITE);
        pickPhotoBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        pickPhotoBtn.setTypeface(Typeface.DEFAULT_BOLD);
        pickPhotoBtn.setGravity(Gravity.CENTER);
        pickPhotoBtn.setBackground(roundedCard("#2563EB", 12));
        pickPhotoBtn.setPadding(dp(14), dp(11), dp(14), dp(11));
        pickPhotoBtn.setOnClickListener(v -> {
            try {
                startActivityForResult(BkeyPhotoThemeHelper.createPickPhotoIntent(this), REQ_PICK_BG_PHOTO);
            } catch (Exception e) {
                AppLogger.log("MainActivity", "pickBgPhoto()", e);
                showCoolToast(tr("تعذّر فتح معرض الصور", "Couldn't open photo picker"), true);
            }
        });
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (hasPhoto) pickLp.rightMargin = dp(8);
        photoBtnRow.addView(pickPhotoBtn, pickLp);

        if (hasPhoto) {
            TextView removePhotoBtn = new TextView(this);
            removePhotoBtn.setText(tr("إزالة الصورة", "Remove Photo"));
            removePhotoBtn.setTextColor(Color.parseColor("#DC2626"));
            removePhotoBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            removePhotoBtn.setTypeface(Typeface.DEFAULT_BOLD);
            removePhotoBtn.setGravity(Gravity.CENTER);
            removePhotoBtn.setBackground(roundedCard(dm("#FEE2E2"), 12));
            removePhotoBtn.setPadding(dp(14), dp(11), dp(14), dp(11));
            removePhotoBtn.setOnClickListener(v -> {
                BkeyPhotoThemeHelper.deleteSavedPhoto(this, prefs);
                showCoolToast(tr("تمت إزالة الصورة", "Photo removed"), true);
                refreshThemeScreen(root);
            });
            photoBtnRow.addView(removePhotoBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        photoCard.addView(photoBtnRow);

        if (hasPhoto) {
            final android.widget.ImageView previewImg = new android.widget.ImageView(this);
            previewImg.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(104));
            prevLp.topMargin = dp(10);
            previewImg.setLayoutParams(prevLp);
            previewImg.setClipToOutline(true);
            previewImg.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(12));
                }
            });
            final Runnable reloadPreviewThumb = () -> {
                final int dPct = prefs.getCustomBgDim();
                final int bPx = prefs.getCustomBgBlur();
                new Thread(() -> {
                    final android.graphics.Bitmap bmp = BkeyPhotoThemeHelper.loadPreviewThumbnail(
                            MainActivity.this, dp(280), dp(110), dPct, bPx);
                    runOnUiThread(() -> {
                        if (bmp != null && previewImg.isAttachedToWindow()) {
                            previewImg.setImageBitmap(bmp);
                        }
                    });
                }, "photo-thumb").start();
            };
            reloadPreviewThumb.run();
            photoCard.addView(previewImg);

            final LinearLayout photoSlidersWrap = new LinearLayout(this);
            photoSlidersWrap.setOrientation(LinearLayout.VERTICAL);

            View bgEnableRow = createSwitchTile(
                    tr("تفعيل خلفية الصورة", "Enable photo background"),
                    tr("إظهار الصورة خلف أزرار الكيبورد", "Show photo behind keyboard keys"),
                    prefs.isCustomBgEnabled(),
                    checked -> {
                        prefs.setCustomBgEnabled(checked);
                        setVibrationSliderEnabled(photoSlidersWrap, checked);
                    });
            photoCard.addView(cardRow(bgEnableRow));

            // Dim slider (0..85%)
            LinearLayout dimBlock = sliderBlock();
            final TextView dimLbl = new TextView(this);
            dimLbl.setText(tr("تعتيم الخلفية: ", "Background dim: ") + prefs.getCustomBgDim() + "%");
            dimLbl.setTextColor(Color.parseColor(dm("#111827")));
            dimLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            dimLbl.setTypeface(Typeface.DEFAULT_BOLD);
            dimBlock.addView(dimLbl);
            SeekBar dimSeek = new SeekBar(this);
            dimSeek.setMax(85);
            dimSeek.setProgress(prefs.getCustomBgDim());
            dimSeek.setPadding(dp(12), dp(8), dp(12), dp(4));
            attachValueBubble(dimSeek, pr -> pr + "%");
            final SaveThrottle dimSave = new SaveThrottle(dimSeek, val -> {
                prefs.setCustomBgDim(val);
                reloadPreviewThumb.run();
            });
            dimSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    dimLbl.setText(tr("تعتيم الخلفية: ", "Background dim: ") + progress + "%");
                    if (fromUser) dimSave.set(progress);
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    dimSave.flush();
                }
            });
            dimBlock.addView(dimSeek);
            photoSlidersWrap.addView(dimBlock);

            // Blur slider (0..25px)
            LinearLayout blurBlock = sliderBlock();
            final TextView blurLbl = new TextView(this);
            blurLbl.setText(tr("تمويه الخلفية: ", "Background blur: ") + prefs.getCustomBgBlur() + " px");
            blurLbl.setTextColor(Color.parseColor(dm("#111827")));
            blurLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            blurLbl.setTypeface(Typeface.DEFAULT_BOLD);
            blurBlock.addView(blurLbl);
            SeekBar blurSeek = new SeekBar(this);
            blurSeek.setMax(25);
            blurSeek.setProgress(prefs.getCustomBgBlur());
            blurSeek.setPadding(dp(12), dp(8), dp(12), dp(4));
            attachValueBubble(blurSeek, pr -> pr + " px");
            final SaveThrottle blurSave = new SaveThrottle(blurSeek, val -> {
                prefs.setCustomBgBlur(val);
                reloadPreviewThumb.run();
            });
            blurSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    blurLbl.setText(tr("تمويه الخلفية: ", "Background blur: ") + progress + " px");
                    if (fromUser) blurSave.set(progress);
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    blurSave.flush();
                }
            });
            blurBlock.addView(blurSeek);
            photoSlidersWrap.addView(blurBlock);

            // Key opacity slider (25..100%)
            LinearLayout alphaBlock = sliderBlock();
            final TextView alphaLbl = new TextView(this);
            alphaLbl.setText(tr("شفافية الأزرار: ", "Key opacity: ") + prefs.getCustomBgKeyAlpha() + "%");
            alphaLbl.setTextColor(Color.parseColor(dm("#111827")));
            alphaLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            alphaLbl.setTypeface(Typeface.DEFAULT_BOLD);
            alphaBlock.addView(alphaLbl);
            SeekBar alphaSeek = new SeekBar(this);
            alphaSeek.setMax(75); // 25..100%
            alphaSeek.setProgress(Math.max(0, prefs.getCustomBgKeyAlpha() - 25));
            alphaSeek.setPadding(dp(12), dp(8), dp(12), dp(4));
            attachValueBubble(alphaSeek, pr -> (pr + 25) + "%");
            final SaveThrottle alphaSave = new SaveThrottle(alphaSeek, prefs::setCustomBgKeyAlpha);
            alphaSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int pct = 25 + progress;
                    alphaLbl.setText(tr("شفافية الأزرار: ", "Key opacity: ") + pct + "%");
                    if (fromUser) alphaSave.set(pct);
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    alphaSave.flush();
                }
            });
            alphaBlock.addView(alphaSeek);
            photoSlidersWrap.addView(alphaBlock);

            photoCard.addView(photoSlidersWrap);
            setVibrationSliderEnabled(photoSlidersWrap, prefs.isCustomBgEnabled());
        }
        root.addView(photoCard);

        addVisualFxStudioCard(root);

        LinearLayout styleCard = createGroupedWhiteCard();
        styleCard.setPadding(dp(14), dp(12), dp(14), dp(12));

        styleCard.addView(sectionHeader(tr("شكل أزرار الكيبورد", "Key shape")));

        String[] styleNames = tr(
                new String[]{"افتراضي", "bkey", "bkey حديث", "كبسولات", "بدون إطار", "إطار خفيف", "بارز ناعم", "دوائر", "زجاجي", "دائري Belka"},
                new String[]{"Default", "bkey", "bkey modern", "Pill", "Borderless", "Outline", "Soft raised", "Circles", "Glass", "Belka rounded"});
        // Default (bkey material) first.
        int[] styleIds = {3, 0, 1, 2, 4, 6, 8, 9, 10, KeyboardPreferences.STYLE_M3_BELKA_ROUNDED};
        int[] styleRadii = {14, 2, 10, 20, 8, 10, 12, 24, 10, 15};
        List<View> styleTiles = new ArrayList<>();
        for (int i = 0; i < styleNames.length; i++) {
            final int id = styleIds[i];
            styleTiles.add(createKeyStylePreviewTile(styleNames[i], id, prefs.getKeyboardStyle() == id,
                    v -> { prefs.setKeyboardStyle(id); refreshThemeScreen(root); }));
        }
        addTileGrid(styleCard, styleTiles, 3);
        root.addView(styleCard);

        LinearLayout enterCard = createGroupedWhiteCard();
        enterCard.setPadding(dp(14), dp(12), dp(14), dp(14));
        String[] enterNames = tr(
                new String[]{"افتراضي", "أزرق", "أخضر", "أحمر", "عنابي", "برتقالي غامق"},
                new String[]{"Default", "Blue", "Green", "Red", "Burgundy", "Dark orange"});
        String[] enterHex = {"#4B5563", "#8AB4F8", "#16A34A", "#DC2626", "#7F1D3F", "#C2410C"};
        final int curTheme = prefs.getThemeMode();
        // One row of color tiles; the chosen one's name stands beside the title.
        LinearLayout enterHead = new LinearLayout(this);
        enterHead.setGravity(Gravity.CENTER_VERTICAL);
        enterHead.addView(sectionHeader(tr("لون زر الإدخال", "Enter key color")),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView enterValue = new TextView(this);
        enterValue.setTextColor(Color.parseColor(dm("#2563EB")));
        styleOptionSummarySize(enterValue);
        enterHead.addView(enterValue);
        enterCard.addView(enterHead);
        LinearLayout enterRow = new LinearLayout(this);
        enterRow.setPadding(0, dp(10), 0, 0);
        for (int i = 0; i < enterNames.length; i++) {
            final int color = i == 0 ? 0 : Color.parseColor(enterHex[i]);
            boolean chosen = prefs.getEnterColor() == color;
            if (chosen) enterValue.setText(enterNames[i]);
            View tile = createColorTile(color != 0 ? color : swatchDefaultEnter(curTheme), chosen);
            tile.setContentDescription(enterNames[i]);
            tile.setSelected(chosen);
            tile.setOnClickListener(v -> { prefs.setEnterColor(color); refreshThemeScreen(root); });
            enterRow.addView(tile, new LinearLayout.LayoutParams(0, dp(48), 1f));
        }
        enterCard.addView(enterRow);
        root.addView(enterCard);

        LinearLayout fontCard = createGroupedWhiteCard();
        fontCard.setPadding(dp(14), dp(12), dp(14), dp(12));

        fontCard.addView(sectionHeader(tr("خط الحروف", "Letter font")));

        int[] fontIds = {
                KeyboardPreferences.FONT_SYSTEM_DEFAULT, KeyboardPreferences.FONT_SYSTEM_DEFAULT_BOLD,
                KeyboardPreferences.FONT_INTER, KeyboardPreferences.FONT_POPPINS,
                KeyboardPreferences.FONT_OPEN_SANS, KeyboardPreferences.FONT_LATO,
                KeyboardPreferences.FONT_TAJAWAL_REGULAR, KeyboardPreferences.FONT_TAJAWAL};
        String[] fontNames = tr(
                new String[]{"افتراضي", "افتراضي بولد", "Inter", "Poppins", "Open Sans", "Lato", "Tajawal", "Tajawal بولد"},
                new String[]{"Default", "Default Bold", "Inter", "Poppins", "Open Sans", "Lato", "Tajawal", "Tajawal Bold"});
        String[] fontAssets = {
                null, null,
                "fonts/inter_semibold.ttf", "fonts/poppins_medium.ttf",
                "fonts/opensans_semibold.ttf", "fonts/lato_bold.ttf",
                "fonts/tajawal_regular.ttf", "fonts/tajawal_bold.ttf"};
        List<View> fontTiles = new ArrayList<>();
        for (int i = 0; i < fontIds.length; i++) {
            final int id = fontIds[i];
            Typeface tf;
            if (fontAssets[i] == null) {
                tf = id == KeyboardPreferences.FONT_SYSTEM_DEFAULT_BOLD ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
            } else {
                tf = Typeface.createFromAsset(getAssets(), fontAssets[i]);
            }
            fontTiles.add(createFontPreviewTile(fontNames[i], tf, prefs.getKeyFont() == id,
                    v -> { prefs.setKeyFont(id); refreshThemeScreen(root); }));
        }
        addTileGrid(fontCard, fontTiles, 4);
        root.addView(fontCard);
    }

    private void openSizeScreen() {
        LinearLayout root = createSubScreenTemplate(tr("الحجم والمقاسات", "Size & height"));

        root.addView(buildSizerCard(
                tr("ارتفاع الكيبورد العام", "Overall keyboard height"),
                Math.round(prefs.getKeyboardScale() / KeyboardPreferences.DEFAULT_KEYBOARD_SCALE * 100), 100, 62, 127,
                pct -> prefs.setKeyboardScale(pct / 100f * KeyboardPreferences.DEFAULT_KEYBOARD_SCALE),
                pct -> pct + "%"));

        root.addView(buildSizerCard(
                tr("مساحة تحت الكيبورد", "Space below keyboard"),
                prefs.getBottomSpaceDp(), 0, 0, KeyboardPreferences.MAX_BOTTOM_SPACE_DP,
                prefs::setBottomSpaceDp,
                v -> "\u200E" + v + " dp"));

        root.addView(buildSizerCard(
                tr("ارتفاع صف الاقتراحات العلوي", "Suggestion bar height"),
                Math.round(prefs.getSuggestionBarScale() / KeyboardPreferences.DEFAULT_SUGGESTION_BAR_SCALE * 100), 100, 69, 122,
                pct -> prefs.setSuggestionBarScale(pct / 100f * KeyboardPreferences.DEFAULT_SUGGESTION_BAR_SCALE),
                pct -> pct + "%"));

        root.addView(buildSizerCard(
                tr("حجم الحروف", "Key letter size"),
                Math.round(prefs.getKeyFontScale() / KeyboardPreferences.DEFAULT_KEY_FONT_SCALE * 100), 100, 50, KeyboardPreferences.MAX_KEY_FONT_PERCENT,
                pct -> prefs.setKeyFontScale(pct / 100f * KeyboardPreferences.DEFAULT_KEY_FONT_SCALE),
                pct -> pct + "%"));

        root.addView(buildSizerCard(
                tr("حجم خط الاقتراحات", "Suggestion text size"),
                prefs.getSuggestionTextLevel(), 3, 0, 5,
                lv -> prefs.setSuggestionTextLevel(lv),
                lv -> lv == 0 ? tr("بدون تكبير", "No enlargement") : "+" + lv));
    }

    private LinearLayout fxToggleRow(String title, boolean checked, ModernToggleSwitch.OnToggleListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(8), dp(2), dp(6));

        TextView label = new TextView(this);
        label.setText(title);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextColor(Color.parseColor(dm("#111827")));
        label.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ModernToggleSwitch sw = new ModernToggleSwitch(this);
        sw.setColors(
                Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#D1D5DB")),
                Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#9CA3AF")));
        sw.setChecked(checked);
        sw.setOnToggleListener(listener);

        row.addView(label);
        row.addView(sw);
        return row;
    }

    private void addVisualFxStudioCard(final LinearLayout root) {
        LinearLayout card = createGroupedWhiteCard();
        card.setPadding(dp(14), dp(12), dp(14), dp(14));
        card.addView(sectionHeader(tr("استوديو المؤثرات البصرية", "Visual FX Studio")));

        TextView desc = new TextView(this);
        desc.setText(tr(
                "مؤثرات 60 إطار سلسة وآمنة للبطارية تتفاعل مع سرعة الكتابة والميل والموسيقى",
                "Smooth 60 FPS battery-safe visual effects reactive to typing speed, tilt, and music"));
        styleOptionSummary(desc);
        desc.setPadding(0, dp(2), 0, dp(8));
        card.addView(desc);

        // 1) Typing-Speed Reactive Turbo RGB
        LinearLayout turboBox = new LinearLayout(this);
        turboBox.setOrientation(LinearLayout.VERTICAL);
        turboBox.setPadding(dp(10), dp(8), dp(10), dp(10));
        turboBox.setBackground(borderedBox(dm("#F4F6F9"), dm("#E5E7EB"), 14));

        final LinearLayout turboSensWrap = new LinearLayout(this);
        turboSensWrap.setOrientation(LinearLayout.HORIZONTAL);
        turboSensWrap.setPadding(dp(2), dp(2), dp(2), dp(2));
        turboSensWrap.setBackground(roundedCard(dm("#EFF0F3"), 10));

        turboBox.addView(fxToggleRow(
                tr("RGB توربو حسب سرعة الكتابة", "Turbo RGB (Typing Speed)"),
                prefs.isFxTurboRgbEnabled(),
                enabled -> {
                    prefs.setFxTurboRgbEnabled(enabled);
                    setVibrationSliderEnabled(turboSensWrap, enabled);
                }));

        final int[] turboLevels = {
                KeyboardPreferences.TURBO_RGB_CHILL,
                KeyboardPreferences.TURBO_RGB_BALANCED,
                KeyboardPreferences.TURBO_RGB_OVERDRIVE
        };
        String[] turboNames = tr(
                new String[]{"هادئ", "متوازن", "توربو"},
                new String[]{"Chill", "Balanced", "Overdrive"});
        final int curTurbo = prefs.getFxTurboRgbSensitivity();
        for (int i = 0; i < turboLevels.length; i++) {
            final int level = turboLevels[i];
            TextView btn = sizerToggleButton(turboNames[i], curTurbo == level);
            btn.setMaxLines(1);
            btn.setOnClickListener(v -> {
                prefs.setFxTurboRgbSensitivity(level);
                refreshThemeScreen(root);
            });
            turboSensWrap.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        turboBox.addView(turboSensWrap);
        setVibrationSliderEnabled(turboSensWrap, prefs.isFxTurboRgbEnabled());
        card.addView(turboBox);

        // 2) 3D Gyroscope Parallax + Liquid Glass Keys
        LinearLayout gyroBox = new LinearLayout(this);
        gyroBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gyroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gyroLp.topMargin = dp(10);
        gyroBox.setLayoutParams(gyroLp);
        gyroBox.setPadding(dp(10), dp(8), dp(10), dp(10));
        gyroBox.setBackground(borderedBox(dm("#F4F6F9"), dm("#E5E7EB"), 14));

        final LinearLayout gyroSliderWrap = sliderBlock();
        final TextView gyroLbl = new TextView(this);
        gyroLbl.setText(tr("شدة العمق واللمعان: ", "Depth & sheen intensity: ") + prefs.getFxGyroIntensity() + "%");
        gyroLbl.setTextColor(Color.parseColor(dm("#111827")));
        gyroLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        gyroLbl.setTypeface(Typeface.DEFAULT_BOLD);
        gyroSliderWrap.addView(gyroLbl);

        SeekBar gyroSeek = new SeekBar(this);
        gyroSeek.setMax(100);
        gyroSeek.setProgress(prefs.getFxGyroIntensity());
        gyroSeek.setPadding(dp(12), dp(6), dp(12), dp(2));
        attachValueBubble(gyroSeek, pr -> pr + "%");
        final SaveThrottle gyroSave = new SaveThrottle(gyroSeek, prefs::setFxGyroIntensity);
        gyroSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                gyroLbl.setText(tr("شدة العمق واللمعان: ", "Depth & sheen intensity: ") + progress + "%");
                if (fromUser) gyroSave.set(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { gyroSave.flush(); }
        });
        gyroSliderWrap.addView(gyroSeek);

        gyroBox.addView(fxToggleRow(
                tr("تأثير العمق ثلاثي الأبعاد (الجيروسكوب)", "3D Gyroscope Parallax"),
                prefs.isFxGyroParallaxEnabled(),
                enabled -> {
                    prefs.setFxGyroParallaxEnabled(enabled);
                    setVibrationSliderEnabled(gyroSliderWrap, enabled || prefs.isFxLiquidGlassKeysEnabled());
                }));
        gyroBox.addView(fxToggleRow(
                tr("أزرار زجاج سائل لامعة", "Liquid Glass Keys"),
                prefs.isFxLiquidGlassKeysEnabled(),
                enabled -> {
                    prefs.setFxLiquidGlassKeysEnabled(enabled);
                    setVibrationSliderEnabled(gyroSliderWrap, enabled || prefs.isFxGyroParallaxEnabled());
                }));
        gyroBox.addView(gyroSliderWrap);
        setVibrationSliderEnabled(gyroSliderWrap, prefs.isFxGyroParallaxEnabled() || prefs.isFxLiquidGlassKeysEnabled());
        card.addView(gyroBox);

        // 3) Custom Particle Tap FX Studio
        LinearLayout particleBox = new LinearLayout(this);
        particleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams partLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        partLp.topMargin = dp(10);
        particleBox.setLayoutParams(partLp);
        particleBox.setPadding(dp(10), dp(10), dp(10), dp(10));
        particleBox.setBackground(borderedBox(dm("#F4F6F9"), dm("#E5E7EB"), 14));

        TextView partTitle = new TextView(this);
        partTitle.setText(tr("مؤثرات الجسيمات عند اللمس", "Particle Tap FX"));
        partTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        partTitle.setTypeface(Typeface.DEFAULT_BOLD);
        partTitle.setTextColor(Color.parseColor(dm("#111827")));
        partTitle.setPadding(dp(2), 0, dp(2), dp(6));
        particleBox.addView(partTitle);

        int[] partIds = {
                KeyboardPreferences.FX_PARTICLE_OFF,
                KeyboardPreferences.FX_PARTICLE_NEON_SPARKS,
                KeyboardPreferences.FX_PARTICLE_CYBER_CONFETTI,
                KeyboardPreferences.FX_PARTICLE_SNOW_GLOW,
                KeyboardPreferences.FX_PARTICLE_FIRE_EMBERS,
                KeyboardPreferences.FX_PARTICLE_SAKURA_PETALS,
                KeyboardPreferences.FX_PARTICLE_LIQUID_RIPPLE
        };
        String[] partNames = tr(
                new String[]{"إيقاف", "شرار نيون", "قصاصات", "ثلج مضيء", "جمر نار", "بتلات ساكورا", "تموج سائل"},
                new String[]{"Off", "Neon Sparks", "Confetti", "Snow Glow", "Fire Embers", "Sakura", "Liquid Ripple"});
        final int curPart = prefs.getFxParticleStyle();

        LinearLayout partGroup = new LinearLayout(this);
        partGroup.setOrientation(LinearLayout.VERTICAL);
        partGroup.setPadding(dp(2), dp(2), dp(2), dp(2));
        partGroup.setBackground(roundedCard(dm("#EFF0F3"), 11));

        LinearLayout partRow1 = new LinearLayout(this);
        partRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout partRow2 = new LinearLayout(this);
        partRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pr2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pr2Lp.topMargin = dp(2);
        partRow2.setLayoutParams(pr2Lp);

        for (int i = 0; i < partIds.length; i++) {
            final int id = partIds[i];
            TextView btn = sizerToggleButton(partNames[i], curPart == id);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            btn.setMaxLines(1);
            btn.setOnClickListener(v -> {
                prefs.setFxParticleStyle(id);
                refreshThemeScreen(root);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 4) {
                if (i < 3) lp.rightMargin = dp(2);
                partRow1.addView(btn, lp);
            } else {
                if (i < 6) lp.rightMargin = dp(2);
                partRow2.addView(btn, lp);
            }
        }
        partGroup.addView(partRow1);
        partGroup.addView(partRow2);
        particleBox.addView(partGroup);

        LinearLayout partSliderWrap = sliderBlock();
        final TextView partLbl = new TextView(this);
        partLbl.setText(tr("كثافة الجسيمات: ", "Particle intensity: ") + prefs.getFxParticleIntensity() + "%");
        partLbl.setTextColor(Color.parseColor(dm("#111827")));
        partLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        partLbl.setTypeface(Typeface.DEFAULT_BOLD);
        partSliderWrap.addView(partLbl);

        SeekBar partSeek = new SeekBar(this);
        partSeek.setMax(100);
        partSeek.setProgress(prefs.getFxParticleIntensity());
        partSeek.setPadding(dp(12), dp(6), dp(12), dp(2));
        attachValueBubble(partSeek, pr -> pr + "%");
        final SaveThrottle partSave = new SaveThrottle(partSeek, prefs::setFxParticleIntensity);
        partSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                partLbl.setText(tr("كثافة الجسيمات: ", "Particle intensity: ") + progress + "%");
                if (fromUser) partSave.set(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { partSave.flush(); }
        });
        partSliderWrap.addView(partSeek);
        particleBox.addView(partSliderWrap);
        setVibrationSliderEnabled(partSliderWrap, curPart != KeyboardPreferences.FX_PARTICLE_OFF);
        card.addView(particleBox);

        // 4) Real-Time Music-Sync RGB Visualizer Keys
        LinearLayout musicBox = new LinearLayout(this);
        musicBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams musLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        musLp.topMargin = dp(10);
        musicBox.setLayoutParams(musLp);
        musicBox.setPadding(dp(10), dp(8), dp(10), dp(10));
        musicBox.setBackground(borderedBox(dm("#F4F6F9"), dm("#E5E7EB"), 14));

        boolean hasMicPerm = androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED;

        final LinearLayout musicControlsWrap = new LinearLayout(this);
        musicControlsWrap.setOrientation(LinearLayout.VERTICAL);

        musicBox.addView(fxToggleRow(
                tr("مزامنة RGB مع الموسيقى", "Music-Sync RGB Visualizer"),
                prefs.isFxMusicSyncEnabled(),
                enabled -> {
                    prefs.setFxMusicSyncEnabled(enabled);
                    setVibrationSliderEnabled(musicControlsWrap, enabled);
                    if (enabled) {
                        boolean micOk = androidx.core.content.ContextCompat.checkSelfPermission(
                                this, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED;
                        if (!micOk) {
                            new android.app.AlertDialog.Builder(this)
                                    .setTitle(tr("إذن طيف الصوت المباشر", "Live Spectrum Permission"))
                                    .setMessage(tr(
                                            "لعرض طيف الترددات الحقيقي مع الموسيقى، يحتاج أندرويد إلى إذن الميكروفون لقراءة طيف الصوت فقط. لا يتم تسجيل أو إرسال أي صوت إطلاقاً.",
                                            "To drive live audio spectrum bars with your music, Android requires microphone permission solely to read FFT levels. No audio is ever recorded or transmitted."))
                                    .setPositiveButton(tr("سماح", "Allow"), (d, w) ->
                                            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_MUSIC_SYNC_MIC))
                                    .setNegativeButton(tr("وضع النبض الأساسي", "Use Basic Beat Mode"), (d, w) ->
                                            showCoolToast(tr("وضع النبض الأساسي (امنح إذن الميكروفون للطيف المباشر)",
                                                    "Basic Beat Mode (Grant Mic for Live Spectrum)"), true))
                                    .show();
                        }
                    }
                    refreshThemeScreen(root);
                }));

        TextView badge = new TextView(this);
        badge.setText(hasMicPerm
                ? tr("طيف الصوت المباشر مفعل", "Live FFT Active")
                : tr("وضع النبض الأساسي (امنح إذن الميكروفون للطيف المباشر)",
                        "Basic Beat Mode (Grant Mic for Live Spectrum)"));
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setTextColor(Color.parseColor(hasMicPerm ? dm("#16A34A") : dm("#B45309")));
        badge.setBackground(roundedCard(dm(hasMicPerm ? "#D1FAE5" : "#FEF3C7"), 8));
        badge.setPadding(dp(8), dp(5), dp(8), dp(5));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.bottomMargin = dp(8);
        badge.setLayoutParams(badgeLp);
        musicBox.addView(badge);

        LinearLayout musicStyleRow = new LinearLayout(this);
        musicStyleRow.setOrientation(LinearLayout.HORIZONTAL);
        musicStyleRow.setPadding(dp(2), dp(2), dp(2), dp(2));
        musicStyleRow.setBackground(roundedCard(dm("#EFF0F3"), 10));
        int[] musicStyles = {
                KeyboardPreferences.FX_MUSIC_STYLE_SPECTRUM,
                KeyboardPreferences.FX_MUSIC_STYLE_BASS_PULSE,
                KeyboardPreferences.FX_MUSIC_STYLE_FULL_KEY_WAVE
        };
        String[] musicNames = tr(
                new String[]{"أعمدة الطيف", "نبض البيس", "موجة الأزرار"},
                new String[]{"Spectrum Columns", "Bass Pulse", "Full Key Wave"});
        final int curMusicStyle = prefs.getFxMusicSyncStyle();
        for (int i = 0; i < musicStyles.length; i++) {
            final int ms = musicStyles[i];
            TextView btn = sizerToggleButton(musicNames[i], curMusicStyle == ms);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            btn.setMaxLines(1);
            btn.setOnClickListener(v -> {
                prefs.setFxMusicSyncStyle(ms);
                refreshThemeScreen(root);
            });
            musicStyleRow.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        musicControlsWrap.addView(musicStyleRow);

        LinearLayout musicSliderWrap = sliderBlock();
        final TextView musLbl = new TextView(this);
        musLbl.setText(tr("حساسية الصوت: ", "Music sensitivity: ") + prefs.getFxMusicSyncSensitivity() + "%");
        musLbl.setTextColor(Color.parseColor(dm("#111827")));
        musLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        musLbl.setTypeface(Typeface.DEFAULT_BOLD);
        musicSliderWrap.addView(musLbl);

        SeekBar musSeek = new SeekBar(this);
        musSeek.setMax(100);
        musSeek.setProgress(prefs.getFxMusicSyncSensitivity());
        musSeek.setPadding(dp(12), dp(6), dp(12), dp(2));
        attachValueBubble(musSeek, pr -> pr + "%");
        final SaveThrottle musSave = new SaveThrottle(musSeek, prefs::setFxMusicSyncSensitivity);
        musSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                musLbl.setText(tr("حساسية الصوت: ", "Music sensitivity: ") + progress + "%");
                if (fromUser) musSave.set(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { musSave.flush(); }
        });
        musicSliderWrap.addView(musSeek);
        musicControlsWrap.addView(musicSliderWrap);
        musicBox.addView(musicControlsWrap);
        setVibrationSliderEnabled(musicControlsWrap, prefs.isFxMusicSyncEnabled());
        card.addView(musicBox);

        root.addView(card);
    }

    private interface IntSetter { void set(int value); }
    private interface IntLabelFormatter { String format(int value); }

    private TextView sectionHeader(String text) {
        TextView h = new TextView(this);
        h.setText(text);
        h.setTextColor(Color.parseColor(dm("#111827")));
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setPadding(0, 0, 0, dp(2));
        return h;
    }

    /** While a slider is being dragged, shows its value in a small bubble above the thumb so the
     *  finger never hides it. The slider itself is untouched (the touch is not consumed). */
    /** Where the thumb's center sits for a given progress, in the slider's own pixels: the same
     *  math SeekBar uses, so it matches at any width. Whether the slider runs right-to-left
     *  (Arabic/Urdu) is read from where the thumb really is, not guessed. */
    private float sliderCenterX(SeekBar seek, int progress) {
        int max = seek.getMax();
        android.graphics.drawable.Drawable thumb = seek.getThumb();
        int thumbW = thumb != null ? thumb.getIntrinsicWidth() : 0;
        int off = seek.getThumbOffset();
        int avail = seek.getWidth() - seek.getPaddingLeft() - seek.getPaddingRight() - thumbW + 2 * off;
        if (max <= 0 || avail <= 0) return seek.getPaddingLeft();
        boolean mirrored = seek.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        if (thumb != null && thumbW > 0 && !thumb.getBounds().isEmpty()) {
            int cur = Math.round(seek.getProgress() / (float) max * avail);
            float actual = thumb.getBounds().exactCenterX();
            float asLtr = cur + thumbW / 2f, asRtl = (avail - cur) + thumbW / 2f;
            if (Math.abs(asLtr - asRtl) > 1f) mirrored = Math.abs(actual - asRtl) < Math.abs(actual - asLtr);
        }
        int pos = Math.round(progress / (float) max * avail);
        if (mirrored) pos = avail - pos;
        return seek.getPaddingLeft() - off + pos + thumbW / 2f;
    }

    /** Saves a slider value at most every 60 ms while it is dragged; flush() saves it right away. */
    private static final class SaveThrottle {
        private final View host;
        private final java.util.function.IntConsumer saver;
        private int value;
        private boolean queued;
        private final Runnable run;

        SaveThrottle(View host, java.util.function.IntConsumer saver) {
            this.host = host;
            this.saver = saver;
            this.run = () -> {
                queued = false;
                saver.accept(value);
            };
        }

        void set(int v) {
            value = v;
            if (!queued) {
                queued = true;
                host.postDelayed(run, 60);
            }
        }

        void flush() {
            if (!queued) return;
            host.removeCallbacks(run);
            run.run();
        }
    }

    /**
     * The value above a slider's thumb while it is dragged. It is drawn over this screen, in the
     * same frame as the thumb: a window of its own moves late, and stood still whenever the
     * number's width changed.
     */
    private void attachValueBubble(final SeekBar seek, final IntLabelFormatter fmt) {
        seek.setScaleX(1.01f); // 1% bigger track and thumb; layout size is unchanged
        seek.setScaleY(1.01f);
        final ViewGroup host = findViewById(android.R.id.content);
        final TextView[] bubble = new TextView[1];
        final Runnable dismiss = () -> {
            if (bubble[0] != null) host.getOverlay().remove(bubble[0]);
            bubble[0] = null;
        };
        final Runnable update = () -> {
            TextView t = bubble[0];
            if (t == null) return;
            t.setText(fmt.format(seek.getProgress()));
            t.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            int w = t.getMeasuredWidth(), h = t.getMeasuredHeight();
            int avail = seek.getWidth() - seek.getPaddingLeft() - seek.getPaddingRight();
            float frac = seek.getMax() > 0 ? seek.getProgress() / (float) seek.getMax() : 0f;
            if (seek.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) frac = 1f - frac;
            int[] at = new int[2], base = new int[2];
            seek.getLocationInWindow(at);
            host.getLocationInWindow(base);
            int x = at[0] - base[0] + seek.getPaddingLeft() + Math.round(avail * frac) - w / 2;
            int y = at[1] - base[1] - h - dp(6);
            x = Math.max(0, Math.min(x, host.getWidth() - w));
            t.layout(x, y, x + w, y + h);
        };
        // A fast drag can lose the finger-up (the screen rebuilds, the list scrolls away, the
        // touch is taken over): while the bubble is up, check that the slider is still being
        // dragged and take the bubble down as soon as it is not.
        final Runnable watchdog = new Runnable() {
            @Override public void run() {
                if (bubble[0] == null) return;
                if (!seek.isAttachedToWindow() || !seek.isShown() || !seek.isPressed()) {
                    dismiss.run();
                    return;
                }
                seek.postDelayed(this, 250);
            }
        };
        seek.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { dismiss.run(); }
        });
        seek.setOnTouchListener((v, e) -> {
            // The slider takes the touch first, so the bubble goes to the value it has now.
            boolean handled = v.onTouchEvent(e);
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                dismiss.run();
                TextView t = new TextView(this);
                t.setTextColor(Color.WHITE);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setGravity(Gravity.CENTER);
                t.setPadding(dp(14), dp(7), dp(14), dp(7));
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(Color.parseColor("#F2111827"));
                bg.setCornerRadius(dp(16));
                bg.setStroke(dp(1), Color.parseColor("#4D60A5FA"));
                t.setBackground(bg);
                t.setElevation(dp(6));
                bubble[0] = t;
                host.getOverlay().add(t);
                update.run();
                seek.removeCallbacks(watchdog);
                seek.postDelayed(watchdog, 400);
            } else if (a == MotionEvent.ACTION_MOVE) {
                update.run();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                seek.removeCallbacks(watchdog);
                dismiss.run();
            }
            return handled;
        });
    }

    private LinearLayout buildSizerCard(String title, int currentValue, int defaultValue,
                                         int min, int max, IntSetter setter, IntLabelFormatter formatter) {
        LinearLayout card = createGroupedWhiteCard();
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        boolean isCustom = currentValue != defaultValue;

        final TextView valueLabel = new TextView(this);
        valueLabel.setTextColor(Color.parseColor(dm("#2563EB")));
        valueLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        valueLabel.setTypeface(Typeface.DEFAULT_BOLD);
        valueLabel.setGravity(Gravity.CENTER);
        valueLabel.setMinWidth(dp(46));
        valueLabel.setText(formatter.format(currentValue));

        final SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(Math.max(0, Math.min(max - min, currentValue - min)));
        seek.setPadding(dp(10), dp(2), dp(10), dp(2));
        android.content.res.ColorStateList blue = android.content.res.ColorStateList.valueOf(Color.parseColor("#2563EB"));
        seek.setProgressTintList(blue);
        seek.setThumbTintList(blue);
        attachValueBubble(seek, pr -> formatter.format(min + pr));
        // While dragging, the value is saved at most every 60 ms (each save makes an open
        // keyboard rebuild), and once more when the finger lifts.
        final int[] pending = {currentValue};
        final boolean[] saveQueued = {false};
        final Runnable save = () -> {
            saveQueued[0] = false;
            setter.set(pending[0]);
        };
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int value = min + progress;
                valueLabel.setText(formatter.format(value));
                pending[0] = value;
                if (!fromUser) {
                    seek.removeCallbacks(save);
                    save.run();
                    return;
                }
                if (!saveQueued[0]) {
                    saveQueued[0] = true;
                    seek.postDelayed(save, 60);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                seek.removeCallbacks(save);
                save.run();
            }
        });

        final LinearLayout sliderRow = new LinearLayout(this);
        sliderRow.setOrientation(LinearLayout.HORIZONTAL);
        sliderRow.setGravity(Gravity.CENTER_VERTICAL);
        sliderRow.setPadding(0, dp(6), 0, 0);
        sliderRow.addView(seek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sliderRow.addView(valueLabel);
        sliderRow.setVisibility(isCustom ? View.VISIBLE : View.GONE);

        final TextView[] toggleBtns = new TextView[2];
        View.OnClickListener onDefaultClick = v -> {
            setter.set(defaultValue);
            seek.setProgress(Math.max(0, Math.min(max - min, defaultValue - min)));
            valueLabel.setText(formatter.format(defaultValue));
            sliderRow.setVisibility(View.GONE);
            setSizerToggleSelected(toggleBtns, 0);
        };
        View.OnClickListener onCustomClick = v -> {
            sliderRow.setVisibility(View.VISIBLE);
            setSizerToggleSelected(toggleBtns, 1);
        };

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = sectionHeader(title);
        t.setPadding(0, 0, dp(8), 0);
        head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(buildDefaultCustomToggle(isCustom, onDefaultClick, onCustomClick, toggleBtns));
        card.addView(head);
        card.addView(sliderRow);
        return card;
    }

    private LinearLayout buildDefaultCustomToggle(boolean customSelected, View.OnClickListener onDefault,
                                                   View.OnClickListener onCustom, TextView[] outButtons) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(2), dp(2), dp(2), dp(2));
        row.setBackground(roundedCard(dm("#EFF0F3"), 11));
        TextView defBtn = sizerToggleButton(tr("افتراضي", "Default"), !customSelected);
        TextView curBtn = sizerToggleButton(tr("مخصص", "Custom"), customSelected);
        defBtn.setOnClickListener(onDefault);
        curBtn.setOnClickListener(onCustom);
        row.addView(defBtn);
        row.addView(curBtn);
        outButtons[0] = defBtn;
        outButtons[1] = curBtn;
        return row;
    }

    private void setSizerToggleSelected(TextView[] btns, int selectedIdx) {
        for (int i = 0; i < btns.length; i++) styleSizerToggle(btns[i], i == selectedIdx);
    }

    private void styleSizerToggle(TextView btn, boolean sel) {
        btn.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        btn.setTextColor(Color.parseColor(sel ? "#FFFFFF" : dm("#374151")));
        if (sel) btn.setBackground(roundedCard("#2563EB", 9));
        else btn.setBackground(null);
    }

    private TextView sizerToggleButton(String text, boolean selected) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(12), dp(5), dp(12), dp(5));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        styleSizerToggle(btn, selected);
        return btn;
    }

    // Keyboard background and space-bar colors per theme (same values as the keyboard view,
    // except Midnight slate and Forest green: lighter here so their color shows in a small tile).
    private static final String[] SWATCH_BG = {"#111111", "#E7EBF0", "#1B2747", "#17301F"};
    private static final String[] SWATCH_KEY = {"#313131", "#F7F8FA", "#33446E", "#2F5340"};
    private static final String[] SWATCH_SPECIAL = {"#232323", "#D8DEE7", "#28365A", "#23402F"};

    /** The Dynamic theme's colors as the keyboard shows them now (light or dark with the system). */
    private int[] dynamicSwatch() {
        return DynamicTheme.colors(this, prefs.systemIsNight());
    }

    private static int swatchTheme(int theme) {
        // Silver has the white theme's keys.
        if (theme == KeyboardPreferences.THEME_SILVER) return KeyboardPreferences.THEME_GBOARD_WHITE;
        return theme >= 0 && theme < SWATCH_BG.length ? theme : 0;
    }

    /** The default Enter key (the theme's special-key color), nudged a little so it shows in a small tile. */
    private int swatchDefaultEnter(int theme) {
        if (theme == KeyboardPreferences.THEME_GRADIENT) return BlackBerryKeyboardView.GRADIENT_ENTER;
        if (theme == KeyboardPreferences.THEME_NEO_RGB_LED) return BlackBerryKeyboardView.NEO_RGB_ENTER;
        if (theme == KeyboardPreferences.THEME_NEO) return BlackBerryKeyboardView.NEO_COLOR;
        if (theme == KeyboardPreferences.THEME_DYNAMIC) return dynamicSwatch()[DynamicTheme.ENTER];
        int t = swatchTheme(theme);
        int c = Color.parseColor(SWATCH_SPECIAL[t]);
        int toward = t == KeyboardPreferences.THEME_GBOARD_WHITE ? Color.BLACK : Color.WHITE;
        float f = t == KeyboardPreferences.THEME_GBOARD_WHITE ? 0.12f : 0.16f;
        return Color.rgb(
                Math.round(Color.red(c) + (Color.red(toward) - Color.red(c)) * f),
                Math.round(Color.green(c) + (Color.green(toward) - Color.green(c)) * f),
                Math.round(Color.blue(c) + (Color.blue(toward) - Color.blue(c)) * f));
    }

    private View createPreviewTile(String label, int theme, int enterColor, boolean selected,
                                   View.OnClickListener onClick) {
        return createPreviewTile(label, theme, enterColor, selected, onClick, false, false);
    }

    private View createPreviewTile(String label, int theme, int enterColor, boolean selected,
                                   View.OnClickListener onClick, boolean halfAndHalf, boolean large) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setOnClickListener(onClick);

        FrameLayout holder = new FrameLayout(this);
        holder.setLayoutParams(large ? new LinearLayout.LayoutParams(dp(92), dp(76))
                : new LinearLayout.LayoutParams(dp(68), dp(60)));
        holder.setBackground(roundedCard(selected ? dm("#EFF6FF") : dm("#EFF0F3"), 13));
        holder.setElevation(selected ? dp(3) : dp(1));
        final boolean gradient = theme == KeyboardPreferences.THEME_GRADIENT;
        final boolean rgbLed = theme == KeyboardPreferences.THEME_NEO_RGB_LED;
        final int rgbPalette = prefs.getRgbLedPalette();
        final int rgbSingleColor = prefs.getRgbSingleColor();
        final boolean neo = theme == KeyboardPreferences.THEME_NEO;
        final boolean silver = theme == KeyboardPreferences.THEME_SILVER;
        final int[] dyn = theme == KeyboardPreferences.THEME_DYNAMIC ? dynamicSwatch() : null;

        // A tiny keyboard: background, a space bar and the Enter key at the bottom.
        // "Auto" is split down the middle: light theme on the left, dark on the right.
        final int t = swatchTheme(theme);
        final int bgColor = dyn != null ? dyn[DynamicTheme.SHELL] : Color.parseColor(SWATCH_BG[t]);
        final int spaceColor = dyn != null ? dyn[DynamicTheme.SPECIAL] : Color.parseColor(SWATCH_KEY[t]);
        final int strokeColor = Color.parseColor(dm("#E5E7EB"));
        final float sw = dp(1);
        View circle = new View(this) {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Path clip = new android.graphics.Path();
            private final android.graphics.RectF rf = new android.graphics.RectF();
            private android.graphics.LinearGradient rgbShader;
            private float rgbShaderW = -1f;
            @Override
            protected void onDraw(android.graphics.Canvas c) {
                float w = getWidth(), h = getHeight(), r = dp(13);
                if (w <= 0f || h <= 0f) return;
                // Space bar and Enter grow with the tile (sizes below are for the small 68dp tile).
                float k = w / dp(68);
                if (rgbLed && (rgbShader == null || rgbShaderW != w)) {
                    rgbShaderW = w;
                    rgbShader = new android.graphics.LinearGradient(0, 0, w, 0,
                            BlackBerryKeyboardView.paletteColorsFor(rgbPalette, rgbSingleColor), null, android.graphics.Shader.TileMode.CLAMP);
                }
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setShader(null);
                p.setAlpha(255);
                clip.reset();
                rf.set(0, 0, w, h);
                clip.addRoundRect(rf, r, r, android.graphics.Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                if (halfAndHalf) {
                    p.setColor(previewHalfBgColor(prefs.getAutoDayTheme()));
                    c.drawRect(0, 0, w / 2f, h, p);
                    p.setColor(previewHalfBgColor(prefs.getAutoNightTheme()));
                    c.drawRect(w / 2f, 0, w, h, p);
                    if (prefs.getAutoNightTheme() == KeyboardPreferences.THEME_NEO_RGB_LED) {
                        p.setColor(BlackBerryKeyboardView.NEO_RGB_ENTER);
                        p.setAlpha(180);
                        c.drawRect(w / 2f, 0, w, dp(2) * k, p);
                        p.setAlpha(255);
                    }
                } else if (rgbLed) {
                    p.setColor(BlackBerryKeyboardView.NEO_RGB_SHELL);
                    c.drawRect(0, 0, w, h, p);
                    // Suggestion bar + sleek Neo accent divider inside the mini-keyboard.
                    float sugH = dp(12) * k;
                    p.setColor(BlackBerryKeyboardView.NEO_RGB_SUG_BAR);
                    c.drawRect(0, 0, w, sugH, p);
                    p.setShader(rgbShader);
                    p.setAlpha(24);
                    c.drawRect(0, sugH, w, h, p);
                    p.setAlpha(240);
                    c.drawRect(0, sugH - dp(1) * k, w, sugH + dp(1) * k, p);
                    p.setShader(null);
                    p.setAlpha(255);
                } else if (gradient) {
                    p.setShader(new android.graphics.LinearGradient(0, 0, 0, h,
                            new int[]{BlackBerryKeyboardView.GRADIENT_TOP, BlackBerryKeyboardView.GRADIENT_MID,
                                    BlackBerryKeyboardView.GRADIENT_BOTTOM}, null, android.graphics.Shader.TileMode.CLAMP));
                    c.drawRect(0, 0, w, h, p);
                    p.setShader(null);
                } else if (silver) {
                    p.setShader(new android.graphics.LinearGradient(0, 0, 0, h,
                            new int[]{BlackBerryKeyboardView.SILVER_TOP, BlackBerryKeyboardView.SILVER_MID,
                                    BlackBerryKeyboardView.SILVER_BOTTOM}, null, android.graphics.Shader.TileMode.CLAMP));
                    c.drawRect(0, 0, w, h, p);
                    p.setShader(null);
                } else {
                    p.setColor(neo ? BlackBerryKeyboardView.NEO_SHELL : bgColor);
                    c.drawRect(0, 0, w, h, p);
                }
                c.restore();
                if (rgbLed) {
                    // Subtle mini key row above the space bar so the backlit RGB look reads immediately.
                    float rowTop = dp(20) * k;
                    float rowBot = dp(31) * k;
                    float margin = dp(7) * k;
                    float gap = dp(3) * k;
                    float keyW = (w - margin * 2f - gap * 3f) / 4f;
                    for (int ki = 0; ki < 4; ki++) {
                        float kx = margin + ki * (keyW + gap);
                        rf.set(kx, rowTop, kx + keyW, rowBot);
                        p.setStyle(android.graphics.Paint.Style.FILL);
                        p.setShader(null);
                        p.setColor(BlackBerryKeyboardView.NEO_RGB_KEY_BG);
                        c.drawRoundRect(rf, dp(3) * k, dp(3) * k, p);
                        p.setStyle(android.graphics.Paint.Style.STROKE);
                        p.setStrokeWidth(Math.max(1f, dp(1) * 0.9f));
                        p.setShader(rgbShader);
                        p.setAlpha(210);
                        c.drawRoundRect(rf, dp(3) * k, dp(3) * k, p);
                    }
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    p.setShader(null);
                    p.setAlpha(255);
                }
                // Space bar
                p.setColor(gradient ? 0x33FFFFFF : rgbLed ? BlackBerryKeyboardView.NEO_RGB_KEY_BG : neo ? BlackBerryKeyboardView.NEO_KEY_BG : spaceColor);
                rf.set(dp(10) * k, h - dp(18) * k, dp(40) * k, h - dp(10) * k);
                c.drawRoundRect(rf, dp(4) * k, dp(4) * k, p);
                if (rgbLed) {
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(Math.max(1f, dp(1) * 0.9f));
                    p.setShader(rgbShader);
                    p.setAlpha(220);
                    c.drawRoundRect(rf, dp(4) * k, dp(4) * k, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    p.setShader(null);
                    p.setAlpha(255);
                } else if (neo) {
                    // The neon rim, stronger than on the keyboard so it shows in this small tile.
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1) * k);
                    p.setColor(BlackBerryKeyboardView.NEO_COLOR);
                    p.setAlpha(170);
                    c.drawRoundRect(rf, dp(4) * k, dp(4) * k, p);
                    p.setAlpha(255);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                }
                // Enter key
                rf.set(w - dp(25) * k, h - dp(19) * k, w - dp(9) * k, h - dp(9) * k);
                if (rgbLed) {
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(dp(2) * k);
                    p.setColor(enterColor);
                    p.setAlpha(95);
                    c.drawRoundRect(rf, dp(5) * k, dp(5) * k, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    p.setAlpha(255);
                }
                p.setColor(enterColor);
                c.drawRoundRect(rf, dp(5) * k, dp(5) * k, p);
                p.setStyle(android.graphics.Paint.Style.STROKE);
                if (rgbLed) {
                    float rgbSw = dp(1) * 1.6f;
                    p.setStrokeWidth(rgbSw);
                    p.setShader(rgbShader);
                    p.setAlpha(235);
                    rf.set(rgbSw / 2f, rgbSw / 2f, w - rgbSw / 2f, h - rgbSw / 2f);
                    c.drawRoundRect(rf, r, r, p);
                    p.setShader(null);
                    p.setAlpha(255);
                } else {
                    p.setStrokeWidth(sw);
                    p.setColor(strokeColor);
                    rf.set(sw / 2f, sw / 2f, w - sw / 2f, h - sw / 2f);
                    c.drawRoundRect(rf, r, r, p);
                }
            }
        };
        FrameLayout.LayoutParams lpCircle = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        holder.addView(circle, lpCircle);

        GradientDrawable frame = new GradientDrawable();
        frame.setCornerRadius(dp(13));
        frame.setColor(Color.TRANSPARENT);
        frame.setStroke(dp(1), selected ? Color.TRANSPARENT : Color.parseColor(dm("#E5E7EB")));
        holder.setForeground(frame);

        TextView labelTv = new TextView(this);
        labelTv.setText(label);
        labelTv.setTextColor(Color.parseColor(selected ? dm("#2563EB") : dm("#374151")));
        labelTv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        labelTv.setGravity(Gravity.CENTER);
        labelTv.setPadding(0, dp(5), 0, 0);
        labelTv.setMaxLines(2);

        tile.setClipChildren(false);
        tile.addView(selectionFrameWrap(holder, selected));
        tile.addView(labelTv);
        return tile;
    }

    private int previewHalfBgColor(int theme) {
        if (theme == KeyboardPreferences.THEME_NEO_RGB_LED) return BlackBerryKeyboardView.NEO_RGB_SHELL;
        if (theme == KeyboardPreferences.THEME_GRADIENT) return BlackBerryKeyboardView.GRADIENT_MID;
        return Color.parseColor(SWATCH_BG[swatchTheme(theme)]);
    }

    private String formatTimeOfDay(int minutesFromMidnight) {
        int clamped = Math.max(0, Math.min(1439, minutesFromMidnight));
        return String.format(java.util.Locale.US, "%02d:%02d", clamped / 60, clamped % 60);
    }

    private LinearLayout buildThemeChoiceGrid(int[] ids, String[] labels, int selectedId, IntSetter onPick) {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int rowStart = 0; rowStart < ids.length; rowStart += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(4);
            for (int col = 0; col < 3; col++) {
                int idx = rowStart + col;
                if (idx < ids.length) {
                    final int tid = ids[idx];
                    boolean sel = (tid == selectedId);
                    TextView chip = sizerToggleButton(labels[idx], sel);
                    chip.setMaxLines(1);
                    chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                    chip.setPadding(dp(6), dp(7), dp(6), dp(7));
                    if (!sel) chip.setBackground(roundedCard(dm("#FFFFFF"), 9));
                    chip.setOnClickListener(v -> onPick.set(tid));
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    if (col < 2) clp.rightMargin = dp(4);
                    row.addView(chip, clp);
                } else {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
                }
            }
            grid.addView(row, rlp);
        }
        return grid;
    }

    /** Wraps a tile's square so the selection frame sits just outside it (a small gap all round)
     *  instead of touching it. The wrapper keeps the square's size, so the layout does not move. */
    private View selectionFrameWrap(FrameLayout holder, boolean selected) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        // Room above and below for the ring, which sits outside the square: without it the row
        // clips the top of the frame.
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) holder.getLayoutParams());
        wlp.topMargin = dp(5);
        wlp.bottomMargin = dp(2);
        wrap.setLayoutParams(wlp);
        holder.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrap.addView(holder);
        if (selected) {
            View ring = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(16));
            g.setColor(Color.TRANSPARENT);
            g.setStroke(dp(2), Color.parseColor(dm("#2563EB")));
            ring.setBackground(g);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            lp.setMargins(-dp(4), -dp(4), -dp(4), -dp(4));
            wrap.addView(ring, lp);
        }
        return wrap;
    }

    /** A color to choose: a small tile with rounded corners, and a blue frame around the chosen one. */
    private View createColorTile(final int color, final boolean chosen) {
        final int frame = Color.parseColor(dm("#2563EB"));
        final int edge = Color.parseColor(dm("#D1D5DB"));
        return new View(this) {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas c) {
                float d = getResources().getDisplayMetrics().density;
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setColor(color);
                tile(c, 16f * d, 10f * d);
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth((chosen ? 2.5f : 1f) * d);
                p.setColor(chosen ? frame : edge);
                tile(c, (chosen ? 20f : 16f) * d, (chosen ? 13.5f : 10f) * d);
            }
            private void tile(android.graphics.Canvas c, float half, float r) {
                float cx = getWidth() / 2f, cy = getHeight() / 2f;
                c.drawRoundRect(cx - half, cy - half, cx + half, cy + half, r, r, p);
            }
        };
    }

    private View createFontPreviewTile(String label, Typeface typeface, boolean selected, View.OnClickListener onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setOnClickListener(onClick);

        FrameLayout holder = new FrameLayout(this);
        holder.setLayoutParams(new LinearLayout.LayoutParams(dp(62), dp(54)));
        holder.setBackground(roundedCard(selected ? dm("#EFF6FF") : dm("#EFF0F3"), 13));
        holder.setElevation(selected ? dp(3) : dp(1));

        TextView sample = new TextView(this);
        sample.setText("ag");
        sample.setTypeface(typeface);
        sample.setTextColor(Color.parseColor(dm("#111827")));
        sample.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f);
        sample.setGravity(Gravity.CENTER);
        holder.addView(sample, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        GradientDrawable frame = new GradientDrawable();
        frame.setCornerRadius(dp(13));
        frame.setColor(Color.TRANSPARENT);
        frame.setStroke(dp(1), selected ? Color.TRANSPARENT : Color.parseColor(dm("#E5E7EB")));
        holder.setForeground(frame);

        TextView labelTv = new TextView(this);
        labelTv.setText(label);
        labelTv.setTextColor(Color.parseColor(selected ? dm("#2563EB") : dm("#374151")));
        labelTv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        labelTv.setGravity(Gravity.CENTER);
        labelTv.setPadding(0, dp(5), 0, 0);
        labelTv.setMaxLines(2);

        tile.setClipChildren(false);
        tile.addView(selectionFrameWrap(holder, selected));
        tile.addView(labelTv);
        return tile;
    }

    private View createKeyStylePreviewTile(String label, int styleId, boolean selected, View.OnClickListener onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setOnClickListener(onClick);

        // Every tile's mock preview renders in whatever keyboard theme is currently active --
        // against a near-black "Matte black"/"Midnight slate" preview, the usual plain blue
        // selection border and checkmark badge barely stood out. Boosting both to a lighter,
        // higher-contrast blue specifically while a dark theme is selected fixes that without
        // changing how it looks on the light theme.
        boolean darkThemeNow = prefs.getThemeMode() != 1;
        String selectionColorHex = dm("#2563EB"); // same blue as every other choice on the page

        FrameLayout holder = new FrameLayout(this);
        holder.setLayoutParams(new LinearLayout.LayoutParams(dp(92), dp(76)));
        holder.setBackground(roundedCard(selected ? dm("#EFF6FF") : dm("#EFF0F3"), 13));
        holder.setElevation(selected ? dp(3) : dp(1));
        holder.addView(new KeyStylePreviewView(this, styleId, prefs.getThemeMode(), prefs.getEnterColor(),
                prefs.getRgbLedPalette(), prefs.getRgbSingleColor()),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        GradientDrawable frame = new GradientDrawable();
        frame.setCornerRadius(dp(13));
        frame.setColor(Color.TRANSPARENT);
        frame.setStroke(dp(1), selected ? Color.TRANSPARENT : Color.parseColor(dm("#E5E7EB")));
        holder.setForeground(frame);

        TextView labelTv = new TextView(this);
        labelTv.setText(label);
        labelTv.setTextColor(Color.parseColor(selected ? dm("#2563EB") : dm("#374151")));
        labelTv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        labelTv.setGravity(Gravity.CENTER);
        labelTv.setPadding(0, dp(5), 0, 0);
        labelTv.setMaxLines(2);

        tile.setClipChildren(false);
        tile.addView(selectionFrameWrap(holder, selected));
        tile.addView(labelTv);
        return tile;
    }

    private void addTileGrid(LinearLayout container, List<View> tiles, int perRow) {
        for (int i = 0; i < tiles.size(); i += perRow) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams lpRow = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpRow.topMargin = dp(8);
            row.setLayoutParams(lpRow);
            int rowCount = Math.min(i + perRow, tiles.size()) - i;
            for (int j = i; j < Math.min(i + perRow, tiles.size()); j++) {
                LinearLayout.LayoutParams lpTile = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                int posInRow = j - i;
                lpTile.leftMargin = posInRow > 0 ? dp(3) : 0;
                lpTile.rightMargin = posInRow < rowCount - 1 ? dp(3) : 0;
                tiles.get(j).setLayoutParams(lpTile);
                row.addView(tiles.get(j));
            }
            container.addView(row);
        }
    }

    private View trainScreenView;
    private boolean trainScreenImeOn;

    private void openCorrectionsAndMemoryScreen() {
        LinearLayout root = createSubScreenTemplate(tr("التصحيح والاقتراحات", "Corrections & suggestions"));
        final List<View> corrTiles = new ArrayList<>();

        corrTiles.add(createSwitchTile(
                tr("حفظ الكلمات الجديدة تلقائياً", "Save new words automatically"),
                tr("يتعلم الكلمات الجديدة ويحفظها", "Learns and remembers your new words"),
                prefs.isAutoLearnEnabled(),
                checked -> prefs.setAutoLearnEnabled(checked)
        ));

        corrTiles.add(createSwitchTile(
                tr("توقع الكلمة التالية تلقائياً", "Predict the next word automatically"),
                tr("يتوقع كلماتك التالية", "Predicts your next words"),
                prefs.isNextWordPredictionEnabled(),
                checked -> prefs.setNextWordPredictionEnabled(checked)
        ));

        corrTiles.add(createSwitchTile(
                tr("الكلمات فوق الحروف", "Words above the letters"),
                tr("اسحب من الحرف للأعلى لكتابة كلمته",
                        "Flick up from a letter to type its word"),
                prefs.isWordsOnKeysEnabled(),
                checked -> prefs.setWordsOnKeysEnabled(checked)
        ));

        final View[] autoCorrectStrongTile = new View[1];
        corrTiles.add(createSwitchTile(
                tr("تصحيح تلقائي صامت عند المسافة", "Silent auto-correct on space"),
                tr("يصحح عند المسافة، والمسح يتراجع",
                        "Fixes typos on space; Backspace undoes"),
                prefs.isAutoCorrectEnabled(),
                checked -> {
                    prefs.setAutoCorrectEnabled(checked);
                    if (autoCorrectStrongTile[0] != null) setAutoCorrectStrongTileEnabled(autoCorrectStrongTile[0], checked);
                }
        ));

        // Sub-option of the silent auto-correct switch above: only usable while it is on.
        View strongTile = createSwitchTile(
                tr("تصحيح أقوى", "Stronger correction"),
                tr("يصحح أكثر، حتى الأخطاء غير الواضحة",
                        "Corrects more, even unclear typos"),
                prefs.isAutoCorrectStrong(),
                prefs.isAutoCorrectEnabled(),
                checked -> prefs.setAutoCorrectStrong(checked)
        );
        ViewGroup.MarginLayoutParams strongLp = (ViewGroup.MarginLayoutParams) strongTile.getLayoutParams();
        strongLp.setMarginStart(dp(18));
        strongTile.setLayoutParams(strongLp);
        autoCorrectStrongTile[0] = strongTile;
        corrTiles.add(strongTile);
        if (BuildConfig.OTP_FEATURES_ENABLED) {
            // OTP suggestions need notification access, which the
            // bkey (lite) build doesn't request at all -- hidden entirely
            // there instead of showing a row that leads nowhere.
            addGroup(root, tr("الاقتراحات", "Suggestions"), corrTiles.get(0), corrTiles.get(1), corrTiles.get(2),
                    createNavTile(
                            tr("اقتراح رمز التحقق (OTP)", "Verification code (OTP) suggestions"),
                            tr("من واتساب والرسائل", "From WhatsApp & messages"),
                            this::openOtpSettingsScreen));
        } else {
            addGroup(root, tr("الاقتراحات", "Suggestions"), corrTiles.get(0), corrTiles.get(1), corrTiles.get(2));
        }
        addGroup(root, tr("التصحيح التلقائي", "Auto-correct"), corrTiles.get(3), corrTiles.get(4));
        addGroup(root, tr("المدقق الإملائي", "Spell checker"), createNavTile(
                tr("المدقق الإملائي من bkey", "bkey spell checker"),
                tr("خط أحمر تحت الأخطاء المؤكدة فقط",
                        "Underlines sure misspellings in red"),
                this::openSpellCheckerSettings));
        addGroup(root, tr("الكتابة بالصوت", "Voice typing"), createSwitchTile(
                tr("زر الكتابة بالصوت (المايك)", "Voice typing button (mic)"),
                tr("المايك في الشريط، وعند الإيقاف ينتقل للحافظة",
                        "Mic on the bar; off moves it to the clipboard"),
                prefs.isVoiceButtonEnabled(),
                checked -> prefs.setVoiceButtonEnabled(checked)
        ));

        LinearLayout trainCard = createGroupedWhiteCard();
        trainCard.setPadding(dp(16), dp(16), dp(16), dp(16));

        final int indigoA = Color.parseColor("#6366F1"), indigoB = Color.parseColor("#4338CA");
        if (!isOwnImeSelected()) {
            // Training is typed with bkey only: until it is the active keyboard the field stays hidden.
            TextView hint = new TextView(this);
            hint.setText(tr("فعّل كيبورد bkey واجعله الكيبورد الحالي ليظهر حقل التدريب هنا",
                    "Enable bkey and make it your current keyboard to show the training field here"));
            hint.setTextSize(14);
            hint.setTextColor(Color.parseColor(dm("#475569")));
            hint.setPadding(0, dp(4), 0, dp(12));
            trainCard.addView(hint);
        } else {
        EditText[] trainOut = new EditText[1];
        trainCard.addView(createFieldPill(ModernIconView.ICON_SPARKLE,
                tr("أدخل جملة هنا لتدريب الكيبورد عليها فوراً...", "Type a sentence here to train the keyboard instantly..."),
                indigoA, trainOut));
        final EditText trainBox = trainOut[0];
        // Typing only, with bkey itself: no paste menu, and bkey's own clipboard/paste is switched
        // off for this field through the marker below.
        trainBox.setPrivateImeOptions("bkey.trainfield");
        ActionMode.Callback noPaste = new ActionMode.Callback() {
            public boolean onCreateActionMode(ActionMode m, android.view.Menu menu) { return false; }
            public boolean onPrepareActionMode(ActionMode m, android.view.Menu menu) { return false; }
            public boolean onActionItemClicked(ActionMode m, android.view.MenuItem item) { return false; }
            public void onDestroyActionMode(ActionMode m) {}
        };
        trainBox.setCustomSelectionActionModeCallback(noPaste);
        trainBox.setCustomInsertionActionModeCallback(noPaste);

        trainCard.addView(createGradientButton(ModernIconView.ICON_SPARKLE,
                tr("حفظ وتدريب التوقعات على هذه الجملة", "Save & train predictions on this sentence"),
                indigoA, indigoB, v -> {
            String s = trainBox.getText().toString().trim();
            if (!isOwnImeSelected()) {
                showCoolToast(tr("اكتب الجملة بكيبورد bkey فقط", "Type the sentence with the bkey keyboard only"), true);
                return;
            }
            if (!s.isEmpty()) {
                String kbLang = prefs.getCurrentKeyboardLanguage();
                int saved = kbLang != null ? predictionEngine.learnTrainingSentence(s, kbLang)
                        : predictionEngine.learnFullSentence(s);
                if (saved > 0) {
                    trainBox.setText("");
                    showCoolToast(tr("تم حفظ الكلمات وتوقعات الكلمة التالية!", "Words and next-word predictions saved!"), false);
                } else {
                    showCoolToast(tr("لم تُحفظ أي كلمة من هذه الجملة", "No words from this sentence were saved"), true);
                }
            }
        }));
        }

        trainScreenView = mainFrame.getChildAt(0);
        trainScreenImeOn = isOwnImeSelected();
        View learnedRow = createMenuRow(
                ModernIconView.ICON_DICTIONARY_BOOK,
                tr("الكلمات المتعلمة", "Learned words"),
                learnedWordsCountSubtitle(),
                false,
                this::openLearnedWordsScreen);
        // One card under a blue heading, like the other groups: training on top, learned words below.
        addGroup(root, tr("التدريب والكلمات المتعلمة", "Training & learned words"), trainCard, learnedRow);
    }

    private String learnedWordsCountSubtitle() {
        int count = predictionEngine.getLearnedWordCount();
        return trf("%s كلمة محفوظة • بحث وحذف", "%s saved words • search & delete", count);
    }

    private FrameLayout toastHost;
    private View coolToastView;
    private final Runnable coolToastHide = () -> hideCoolToast();

    /** Styled in-app message (replaces the system toast on the settings pages). */
    private void showCoolToast(CharSequence msg, boolean longer) {
        showCoolToastFor(msg, longer ? 3600L : 2400L);
    }

    /** ms <= 0 keeps it up until hideCoolToast(). */
    private void showCoolToastFor(CharSequence msg, long ms) {
        if (toastHost == null) return;
        hideCoolToastNow();
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPaddingRelative(dp(18), dp(11), dp(18), dp(11));
        boolean dark = prefs != null && prefs.isAppDarkMode();
        pill.setBackground(GlassToast.background(getResources().getDisplayMetrics().density, 24, dark));
        pill.setElevation(dp(8));
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setTextColor(GlassToast.textColor(dark));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setMaxLines(3);
        tv.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
        pill.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        // Above the floating keyboard-test button (10dp up, 52dp tall), not over it.
        lp.bottomMargin = dp(80);
        lp.leftMargin = dp(24);
        lp.rightMargin = dp(24);
        toastHost.addView(pill, lp);
        coolToastView = pill;
        pill.setAlpha(0f);
        pill.setTranslationY(dp(14));
        pill.animate().alpha(1f).translationY(0f).setDuration(220).start();
        toastHost.removeCallbacks(coolToastHide);
        if (ms > 0) toastHost.postDelayed(coolToastHide, ms);
    }

    private void hideCoolToastNow() {
        toastHost.removeCallbacks(coolToastHide);
        if (coolToastView != null) {
            coolToastView.animate().cancel();
            toastHost.removeView(coolToastView);
            coolToastView = null;
        }
    }

    private void hideCoolToast() {
        final View v = coolToastView;
        if (v == null) return;
        coolToastView = null;
        v.animate().alpha(0f).translationY(dp(10)).setDuration(200)
                .withEndAction(() -> { if (toastHost != null) toastHost.removeView(v); }).start();
    }

    // The download message stays up the whole time the download runs, until stop is called.
    private void startPersistentDownloadToast() {
        showCoolToastFor(tr("جاري تنزيل التحديث الآن...", "Downloading the update now..."), 0L);
    }

    private void stopPersistentDownloadToast() {
        if (toastHost != null && coolToastView != null) hideCoolToast();
    }

    private void checkForAppUpdate() {
        // Stays up until the check answers: the next toast (up to date, or downloading) replaces it.
        showCoolToastFor(tr("جاري التحقق من وجود تحديث...", "Checking for an update..."), 0L);
        if (BuildConfig.OTP_FEATURES_ENABLED && prefs.isIncludePrereleases()) {
            checkForAppUpdateWithPrereleases();
            return;
        }
        AppUpdater.fetchRemoteVersionCode(remoteVersionCode -> {
            // A pre-release of version N is older than the final N, so the final N still counts as new.
            if (remoteVersionCode != null && (remoteVersionCode < BuildConfig.VERSION_CODE
                    || (remoteVersionCode == BuildConfig.VERSION_CODE && BuildConfig.BETA_NUMBER == 0))) {
                showCoolToast(tr("التطبيق محدّث لآخر إصدار بالفعل", "The app is already up to date"), false);
                return;
            }
            startPersistentDownloadToast();
            AppUpdater.downloadAndInstall(getApplicationContext(), success -> {
                stopPersistentDownloadToast();
                if (!success) {
                    showCoolToast(tr("تعذّر التنزيل التلقائي، سيفتح الرابط بالمتصفح بدلاً منه",
                                    "Automatic download failed, opening the link in your browser instead"), true);
                    try {
                        String url = "https://github.com/snooptiger9/bkey-keyboard/releases/latest";
                        startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
                    } catch (Exception e) {
                        AppLogger.log("MainActivity", "checkForAppUpdate() download fallback", e);
                    }
                }
            });
        });
    }

    /** Pre-releases on: the newest of the final and pre-release builds on GitHub. */
    private void checkForAppUpdateWithPrereleases() {
        AppUpdater.fetchNewestRelease(BuildConfig.OTP_FEATURES_ENABLED, release -> {
            if (release != null && release.key <= AppUpdater.installedKey()) {
                showCoolToast(tr("التطبيق محدّث لآخر إصدار بالفعل", "The app is already up to date"), false);
                return;
            }
            if (release == null) {
                openReleasesPageAfterFailure();
                return;
            }
            startPersistentDownloadToast();
            AppUpdater.downloadAndInstallUrl(getApplicationContext(), release.url, success -> {
                stopPersistentDownloadToast();
                if (!success) openReleasesPageAfterFailure();
            });
        });
    }

    private void openReleasesPageAfterFailure() {
        showCoolToast(tr("تعذّر التنزيل التلقائي، سيفتح الرابط بالمتصفح بدلاً منه",
                "Automatic download failed, opening the link in your browser instead"), true);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://github.com/snooptiger9/bkey-keyboard/releases")));
        } catch (Exception e) {
            AppLogger.log("MainActivity", "openReleasesPageAfterFailure()", e);
        }
    }

    private void openOtpSettingsScreen() {
        // Verification codes are a bkey Plus feature: the bkey build has no such page.
        if (!BuildConfig.OTP_FEATURES_ENABLED) return;
        LinearLayout root = createSubScreenTemplate(tr("اقتراح رمز التحقق (OTP)", "Verification code (OTP) suggestions"), this::openCorrectionsAndMemoryScreen);

        TextView introTv = new TextView(this);
        introTv.setText(tr(
                "يعرض رموز واتساب والرسائل، على جهازك فقط",
                "Shows codes from WhatsApp and SMS, on your device only"));
        introTv.setTextColor(Color.parseColor(dm("#4B5563")));
        introTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams lpIntro = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpIntro.bottomMargin = dp(14);
        introTv.setLayoutParams(lpIntro);
        root.addView(introTv);

        root.addView(createSwitchTile(
                tr("اقتراح رمز التحقق", "Verification code suggestions"),
                tr("رموز واتساب والرسائل، على جهازك. يحتاج «الوصول للإشعارات»", "Codes from WhatsApp and SMS, on-device. Needs \"Notification access\""),
                prefs.isWhatsAppOtpSuggestEnabled() && isNotificationAccessGranted(),
                checked -> {
                    prefs.setWhatsAppOtpSuggestEnabled(checked);
                    if (!checked && isNotificationAccessGranted()) {
                        // An app can't take this access away itself: open Android's screen so
                        // the user can, and say what happened when they come back.
                        try {
                            prefs.setPendingAccessOffCheck("otp");
                            startActivity(new android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                        } catch (Exception e) {
                            prefs.takePendingAccessOffCheck();
                            AppLogger.log("MainActivity", "openOtpSettingsScreen() off", e);
                        }
                    }
                    if (checked && !isNotificationAccessGranted()) {
                        // No message here: the Android screen opens at once and would hide it.
                        // The result is shown when the user comes back (onResume).
                        try {
                            prefs.setPendingReturnToOtpScreen(true);
                            startActivity(new android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                        } catch (Exception e) {
                            AppLogger.log("MainActivity", "openOtpSettingsScreen()", e);
                        }
                    }
                }
        ));
    }

    private void openLearnedWordsScreen() {
        LinearLayout root = createSubScreenTemplate(tr("الكلمات المتعلمة", "Learned words"), this::openCorrectionsAndMemoryScreen);

        int learned = 0;
        try { learned = predictionEngine.getLearnedWordCount(); } catch (Exception ignored) {}
        root.addView(createStatCard(
                tr("كلمات تعلّمها الكيبورد", "Words learned"),
                tr("اضغط × لحذف الكلمة", "Tap × to remove a word"),
                learned, Color.parseColor("#0EA5E9"), Color.parseColor("#2563EB"), 0L));

        // Moved here from the training card, same look.
        View clearAll = createGradientButton(ModernIconView.ICON_TRASH,
                tr("مسح جميع الكلمات المتعلمة", "Clear all learned words"),
                Color.parseColor("#EF4444"), Color.parseColor("#B91C1C"), v -> {
            predictionEngine.clearAllLearnedData();
            prefs.clearAutoCorrectExceptions();
            showCoolToast(tr("تم مسح جميع الكلمات المتعلمة", "All learned words were cleared"), false);
            reopenKeepingScroll(this::openLearnedWordsScreen);
        });
        ((LinearLayout.LayoutParams) clearAll.getLayoutParams()).bottomMargin = dp(12);
        root.addView(clearAll);

        final LinearLayout learnedListMount = new LinearLayout(this);
        learnedListMount.setOrientation(LinearLayout.VERTICAL);
        learnedFilter = "";

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setBackground(borderedBox(dm(CARD_WHITE), dm("#E5E7EB"), 26));
        searchRow.setPadding(dp(14), dp(2), dp(14), dp(2));
        LinearLayout.LayoutParams lpSearch = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpSearch.bottomMargin = dp(12);
        searchRow.setLayoutParams(lpSearch);
        ModernIconView sIc = new ModernIconView(this, ModernIconView.ICON_SEARCH, Color.parseColor(dm("#6B7280")), Color.TRANSPARENT);
        sIc.setStyle(0.9f, 2.0f);
        sIc.setLayoutParams(new LinearLayout.LayoutParams(dp(22), dp(22)));
        searchRow.addView(sIc);
        final EditText searchBox = new EditText(this);
        searchBox.setHint(tr("ابحث عن كلمة...", "Search for a word..."));
        searchBox.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        searchBox.setHintTextColor(Color.parseColor(dm("#9CA3AF")));
        searchBox.setTextColor(Color.parseColor(dm("#111827")));
        searchBox.setSingleLine(true);
        searchBox.setBackground(null);
        searchBox.setPadding(dp(10), dp(12), dp(4), dp(12));
        searchBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchBox.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence cs, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence cs, int a, int b, int c) {}
            @Override
            public void afterTextChanged(android.text.Editable e) {
                learnedFilter = e.toString().trim();
                populateLearnedWordsView(learnedListMount);
            }
        });
        searchRow.addView(searchBox);
        root.addView(searchRow);

        populateLearnedWordsView(learnedListMount);
        root.addView(learnedListMount);
    }

    private String learnedFilter = "";

    private void populateLearnedWordsView(final LinearLayout container) {
        container.removeAllViews();
        List<PredictionEngine.LearnedEntry> allEntries = predictionEngine.getLearnedEntries();
        List<PredictionEngine.LearnedEntry> entries = new java.util.ArrayList<>();
        String q = PredictionEngine.fold(learnedFilter);
        for (PredictionEngine.LearnedEntry en : allEntries) {
            if (q.isEmpty() || PredictionEngine.fold(en.word).contains(q)) entries.add(en);
        }

        TextView header = new TextView(this);
        header.setText(q.isEmpty()
                ? trf("الأكثر استخداماً (%s)", "Most used (%s)", entries.size())
                : trf("نتائج البحث (%s من %s)", "Search results (%s of %s)", entries.size(), allEntries.size()));
        header.setTextColor(Color.parseColor(dm("#374151")));
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        header.setPadding(dp(4), dp(2), dp(4), dp(8));
        container.addView(header);

        if (entries.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(q.isEmpty()
                    ? tr("لا توجد كلمات محفوظة بعد. اكتب جملاً لتظهر هنا.", "No saved words yet. Type some sentences and they'll show up here.")
                    : tr("لا توجد كلمة تطابق بحثك.", "No word matches your search."));
            empty.setTextColor(Color.parseColor(dm("#6B7280")));
            empty.setPadding(dp(4), dp(8), dp(4), dp(8));
            container.addView(empty);
            return;
        }

        int shown = 0;
        for (final PredictionEngine.LearnedEntry entry : entries) {
            if (shown >= 250) break;

            LinearLayout wRow = new LinearLayout(this);
            wRow.setOrientation(LinearLayout.HORIZONTAL);
            wRow.setGravity(Gravity.CENTER_VERTICAL);
            wRow.setBackground(borderedBox(dm(CARD_WHITE), dm("#EEF0F3"), 16));
            wRow.setPadding(dp(14), dp(10), dp(6), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            wRow.setLayoutParams(lp);

            LinearLayout textBox = new LinearLayout(this);
            textBox.setOrientation(LinearLayout.VERTICAL);
            textBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView tv = new TextView(this);
            tv.setText(entry.word);
            tv.setTextColor(Color.parseColor(dm("#111827")));
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            top.addView(tv);
            TextView cnt = new TextView(this);
            cnt.setText("×" + entry.count);
            cnt.setTextColor(Color.parseColor(dm("#1D4ED8")));
            cnt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            cnt.setTypeface(Typeface.DEFAULT_BOLD);
            cnt.setBackground(roundedCard(dm("#DBEAFE"), 10));
            cnt.setPadding(dp(8), dp(2), dp(8), dp(2));
            LinearLayout.LayoutParams lpCnt = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpCnt.setMarginStart(dp(8));
            cnt.setLayoutParams(lpCnt);
            top.addView(cnt);
            textBox.addView(top);

            if (!entry.nextSummary.isEmpty()) {
                LinearLayout chips = new LinearLayout(this);
                chips.setOrientation(LinearLayout.HORIZONTAL);
                chips.setPadding(0, dp(6), 0, 0);
                for (String nw : entry.nextSummary.split(" ، ")) {
                    if (nw.trim().isEmpty()) continue;
                    TextView chip = new TextView(this);
                    chip.setText(nw.trim());
                    chip.setSingleLine(true);
                    chip.setTextColor(Color.parseColor(dm("#4B5563")));
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    chip.setBackground(roundedCard(dm("#EFF0F3"), 10));
                    chip.setPadding(dp(8), dp(2), dp(8), dp(2));
                    LinearLayout.LayoutParams lpChip = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lpChip.setMarginEnd(dp(6));
                    chip.setLayoutParams(lpChip);
                    chips.addView(chip);
                }
                textBox.addView(chips);
            }

            ModernIconView del = new ModernIconView(this, ModernIconView.ICON_CLOSE,
                    Color.parseColor(dm("#DC2626")), Color.TRANSPARENT);
            del.setStyle(0.7f, 1.9f);
            del.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
            del.setOnClickListener(v -> {
                predictionEngine.removeLearnedWord(entry.word);
                populateLearnedWordsView(container);
            });

            wRow.addView(textBox);
            wRow.addView(del);
            container.addView(wRow);

            if (shown < 10) {
                // Soft staggered entrance for the first rows only.
                wRow.setAlpha(0f);
                wRow.setTranslationY(dp(10));
                wRow.animate().alpha(1f).translationY(0f).setStartDelay(60L * shown).setDuration(260).start();
            }
            shown++;
        }
    }

    private void openEmojiScreen() {
        LinearLayout root = createSubScreenTemplate(tr("الإيموجي والرموز", "Emojis & symbols"));
        fillEmojiScreen(root);
    }

    private void refreshEmojiScreen(LinearLayout root) {
        root.removeViews(1, root.getChildCount() - 1);
        fillEmojiScreen(root);
    }

    private void fillEmojiScreen(final LinearLayout root) {
        LinearLayout sizeCard = new LinearLayout(this);
        sizeCard.setOrientation(LinearLayout.VERTICAL);
        sizeCard.setPadding(dp(18), dp(14), dp(18), dp(10));
        GradientDrawable sizeBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#FACC15"), Color.parseColor("#FB923C")});
        sizeBg.setCornerRadius(dp(22));
        sizeCard.setBackground(sizeBg);
        LinearLayout.LayoutParams lpSize = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpSize.bottomMargin = dp(10);
        sizeCard.setLayoutParams(lpSize);

        TextView sizeLabel = new TextView(this);
        sizeLabel.setText(tr("حجم الإيموجي في القائمة", "Emoji size in the list"));
        sizeLabel.setTextColor(Color.argb(230, 255, 255, 255));
        sizeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        sizeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        sizeCard.addView(sizeLabel);


        final TextView preview = new TextView(this);
        preview.setText("😀 😍 👍 🔥 🌙");
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.getEmojiSizeSp());
        preview.setGravity(Gravity.CENTER);
        preview.setPadding(dp(8), dp(6), dp(8), dp(6));
        GradientDrawable previewBg = new GradientDrawable();
        previewBg.setColor(Color.argb(46, 255, 255, 255));
        previewBg.setCornerRadius(dp(16));
        preview.setBackground(previewBg);
        LinearLayout.LayoutParams lpPreview = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpPreview.topMargin = dp(10);
        sizeCard.addView(preview, lpPreview);

        SeekBar sizeSeek = new SeekBar(this);
        sizeSeek.setMax(9);
        sizeSeek.setProgress(prefs.getEmojiSizeLevel() - 1);
        // Side padding at least as wide as half the thumb, so the circle is never cut off at either end.
        final int seekSidePad = dp(18);
        sizeSeek.setPadding(seekSidePad, dp(10), seekSidePad, dp(2));
        android.content.res.ColorStateList white = android.content.res.ColorStateList.valueOf(Color.WHITE);
        sizeSeek.setProgressTintList(white);
        sizeSeek.setThumbTintList(white);
        sizeSeek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.argb(90, 255, 255, 255)));
        final SaveThrottle emojiSave = new SaveThrottle(sizeSeek, prefs::setEmojiSizeLevel);
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int level = progress + 1;
                emojiSave.set(level);
                preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, KeyboardPreferences.emojiSpForLevel(level));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { emojiSave.flush(); }
        });

        // A small notch on the slider marks the default size (level 6).
        final FrameLayout seekHost = new FrameLayout(this);
        seekHost.setClipChildren(false);
        seekHost.setClipToPadding(false);
        seekHost.addView(sizeSeek, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final View defaultNotch = new View(this);
        GradientDrawable notchBg = new GradientDrawable();
        notchBg.setColor(Color.argb(150, 124, 45, 18));
        notchBg.setCornerRadius(dp(2));
        defaultNotch.setBackground(notchBg);
        FrameLayout.LayoutParams notchLp = new FrameLayout.LayoutParams(dp(3), dp(16));
        notchLp.gravity = Gravity.TOP | Gravity.LEFT;
        seekHost.addView(defaultNotch, notchLp);
        sizeSeek.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) defaultNotch.getLayoutParams();
            int wantLeft = Math.round(sliderCenterX(sizeSeek, KeyboardPreferences.EMOJI_LEVEL_DEFAULT - 1) - lp.width / 2f);
            int wantTop = Math.round(dp(10) + (b - t - dp(10) - dp(2)) / 2f - lp.height / 2f);
            if (lp.leftMargin != wantLeft || lp.topMargin != wantTop) {
                lp.leftMargin = wantLeft;
                lp.topMargin = wantTop;
                defaultNotch.setLayoutParams(lp);
            }
        });
        // Drawn under the thumb so the white circle passes over it.
        defaultNotch.setElevation(0f);
        sizeCard.addView(seekHost);
        root.addView(sizeCard);

        View clearCard = createActionCard(ModernIconView.ICON_TRASH,
                tr("مسح قسم «مستخدم حديثاً»", "Clear \"Recently used\" section"),
                tr("يحذف الإيموجي الأخيرة من اللوحة", "Removes the recent emojis from the panel"),
                Color.parseColor("#F43F5E"), Color.parseColor("#DC2626"), 120L, v -> {
                    prefs.clearRecentEmojis();
                    showCoolToast(tr("تم مسح الإيموجي الأخيرة", "Recent emojis cleared"), false);
                });
        clearCard.setPadding(dp(14), dp(10), dp(14), dp(10));
        root.addView(clearCard);
        // GIF search exists in bkey Plus and the Google Play build, so its tab switch does too.
        if (BuildConfig.GIF_ENABLED) {
            root.addView(createSwitchTile(
                    tr("إظهار تبويب GIF في نافذة الإيموجي", "Show the GIF tab in the emoji panel"),
                    tr("يخفي تبويب GIF عند الإيقاف", "Hides the GIF tab when off"),
                    prefs.isGifTabEnabled(),
                    checked -> prefs.setGifTabEnabled(checked)
            ));
        }
        root.addView(createSwitchTile(
                tr("إظهار تبويب الملصقات في نافذة الإيموجي", "Show the stickers tab in the emoji panel"),
                tr("يخفي تبويب الملصقات عند الإيقاف", "Hides the stickers tab when off"),
                prefs.isStickerTabEnabled(),
                checked -> prefs.setStickerTabEnabled(checked)
        ));
        // The old "Floating capsules color" picker (Black / Light gray) used to live here.
        // Its default (black) was nearly invisible on the Matte Black and Midnight Slate
        // themes' own dark background, so the floating ABC/Delete capsules now use a fixed
        // color automatically chosen per theme instead of a user-picked one (see
        // floatingPillC() in BlackBerryImeService.java): a fixed light gray on the two dark
        // themes, and the same style as the back-arrow buttons in the clipboard/emoji
        // drawers on the white theme.
    }

    private void openGesturesScreen() {
        LinearLayout root = createSubScreenTemplate(tr("إيماءات السحب والأنميشن", "Swipe gestures & animation"));
        final List<View> gestTiles = new ArrayList<>();

        addGroup(root, tr("شريط الأدوات", "Toolbar"), createSwitchTile(
                tr("أنميشن أيقونات شريط الأدوات", "Toolbar icons animation"),
                tr("الأيقونات تنزل وتختفي مع الاقتراحات وترجع بعدها",
                        "Icons slide down and hide for suggestions, then return"),
                prefs.isToolbarAnimationEnabled(),
                checked -> prefs.setToolbarAnimationEnabled(checked)
        ));

        gestTiles.add(createSwitchTile(
                tr("أنميشن طيران الكلمة", "Flying-word animation"),
                tr("الكلمة المسحوبة للأعلى تطير وتتلاشى", "A swiped-up word flies up and fades"),
                prefs.isSwipeUpAnimationEnabled(),
                checked -> prefs.setSwipeUpAnimationEnabled(checked)
        ));

        gestTiles.add(createSwitchTile(
                tr("أنميشن ارتداد الزر عند الضغط", "Key bounce animation on press"),
                tr("الزر ينضغط ثم يرتد مع كل نقرة",
                        "The key shrinks and springs back on each tap"),
                prefs.isKeyBounceAnimationEnabled(),
                checked -> prefs.setKeyBounceAnimationEnabled(checked)
        ));

        // The key popup on/off, and under it, in the same card, a folded row with its size.
        final String[] popupNames = tr(new String[]{"كبير", "صغير"}, new String[]{"Large", "Small"});
        final int popupSel = prefs.getKeyPreviewSize() == 1 ? 1 : 0;
        final TextView popupValue = new TextView(this);
        popupValue.setText(popupNames[popupSel]);
        LinearLayout popupListCard = new LinearLayout(this);
        popupListCard.setOrientation(LinearLayout.VERTICAL);
        popupListCard.setPadding(dp(16), 0, dp(16), dp(10));
        popupListCard.addView(createExclusiveRadioList(popupNames, popupSel, idx -> {
            prefs.setKeyPreviewSize(idx);
            popupValue.setText(popupNames[idx]);
        }));
        final LinearLayout popupFold = createGroupFoldTile(tr("حجم البوب أب", "Popup size"), popupValue, popupListCard);
        final View[] popupTileRef = new View[1];
        View popupTile = createSwitchTile(
                tr("بوب أب معاينة الحرف عند اللمس", "Popup on key press"),
                tr("يظهر الحرف فوق الزر عند الضغط", "Shows the letter above the key on press"),
                prefs.isKeyPreviewPopupEnabled(),
                checked -> {
                    prefs.setKeyPreviewPopupEnabled(checked);
                    popupFold.setVisibility(checked ? View.VISIBLE : View.GONE);
                    if (popupTileRef[0] != null) setGroupTileCorners(popupTileRef[0], true, !checked);
                });
        popupTileRef[0] = popupTile;

        gestTiles.add(createSwitchTile(
                tr("السحب الأفقي لمسح كلمة كاملة", "Horizontal swipe to delete a whole word"),
                tr("اسحب أفقياً لحذف كلمة",
                        "Swipe sideways to delete a word"),
                prefs.isSwipeDeleteWordEnabled(),
                checked -> prefs.setSwipeDeleteWordEnabled(checked)
        ));

        // The select swipe on/off, and under it, in the same card, a folded row with what it selects.
        final String[] selectNames = tr(new String[]{"كل النص", "الفقرة الحالية"}, new String[]{"All text", "Current paragraph"});
        final int selectSel = prefs.getSwipeSelectMode() == 1 ? 1 : 0;
        final TextView selectValue = new TextView(this);
        selectValue.setText(selectNames[selectSel]);
        LinearLayout selectListCard = new LinearLayout(this);
        selectListCard.setOrientation(LinearLayout.VERTICAL);
        selectListCard.setPadding(dp(16), 0, dp(16), dp(10));
        selectListCard.addView(createExclusiveRadioList(selectNames, selectSel, idx -> {
            prefs.setSwipeSelectMode(idx);
            selectValue.setText(selectNames[idx]);
        }));
        final LinearLayout selectFold = createGroupFoldTile(tr("ماذا تحدد السحبة", "What the swipe selects"), selectValue, selectListCard);
        final View[] selectTileRef = new View[1];
        View selectTile = createSwitchTile(
                tr("السحب الأفقي للتحديد", "Horizontal swipe to select"),
                tr("اسحب بالاتجاه المعاكس لتحديد النص",
                        "Swipe the other way to select text"),
                prefs.isSwipeSelectAllEnabled(),
                checked -> {
                    prefs.setSwipeSelectAllEnabled(checked);
                    selectFold.setVisibility(checked ? View.VISIBLE : View.GONE);
                    // The switch row is the card's bottom edge while the choice row is hidden.
                    if (selectTileRef[0] != null) setGroupTileCorners(selectTileRef[0], true, !checked);
                });

        // Swipe down mode selector (3 modes: Symbols / ?123, Hide keyboard, Copy / Paste).
        final String[] downNames = tr(
                new String[]{
                        "قائمة الرموز (?123) — الافتراضي",
                        "إخفاء لوحة المفاتيح",
                        "النسخ واللصق (ثم الرموز إذا كان الحقل فارغاً)"
                },
                new String[]{
                        "Symbols layout (?123)",
                        "Hide keyboard",
                        "Copy / Paste"
                });
        int rawDownSel = prefs.getSwipeDownMode();
        final int downSel = (rawDownSel >= 0 && rawDownSel <= 2) ? rawDownSel : KeyboardPreferences.SWIPE_DOWN_SYMBOLS;
        LinearLayout downCard = createGroupedWhiteCard();
        downCard.setPadding(dp(16), dp(10), dp(16), dp(12));
        downCard.addView(createExclusiveRadioList(downNames, downSel, idx -> prefs.setSwipeDownMode(idx)));
        TextView downNote = new TextView(this);
        downNote.setText(tr("اسحب للأسفل من أي مكان على المفاتيح. في وضع النسخ/اللصق يفتح الرموز تلقائياً إذا لم يكن هناك نص محدد أو منسوخ.",
                "Swipe down anywhere over the keys. Copy / Paste falls back to Symbols if nothing is selected or copied."));
        downNote.setTextColor(Color.parseColor(dm("#6B7280")));
        downNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        downNote.setPadding(0, dp(8), 0, 0);
        downCard.addView(downNote);

        // Swipe-to-delete direction: a folded row in the swipe-to-delete card, showing the current direction.
        final String[] dirNames = tr(new String[]{"من اليسار لليمين  ▶", "من اليمين لليسار  ◀"},
                new String[]{"Left to right  ▶", "Right to left  ◀"});
        final int dirSel = prefs.getSwipeDeleteDirection() == 1 ? 1 : 0;
        final TextView dirValue = new TextView(this);
        dirValue.setText(dirNames[dirSel]);
        LinearLayout dirCard = new LinearLayout(this);
        dirCard.setOrientation(LinearLayout.VERTICAL);
        dirCard.setPadding(dp(16), 0, dp(16), dp(14));
        dirCard.addView(createExclusiveRadioList(dirNames, dirSel, idx -> {
            prefs.setSwipeDeleteDirection(idx);
            dirValue.setText(dirNames[idx]);
        }));
        TextView dirNote = new TextView(this);
        dirNote.setText(tr("سحبة التحديد تاخذ الاتجاه المعاكس",
                "Select swipe uses the other direction"));
        dirNote.setTextColor(Color.parseColor(dm("#6B7280")));
        dirNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        dirNote.setPadding(0, dp(8), 0, 0);
        dirCard.addView(dirNote);

        // 0 flying word, 1 key bounce, 2 swipe to delete a word.
        addGroup(root, tr("الأنميشن", "Animation"), gestTiles.get(0), gestTiles.get(1));
        addGroup(root, tr("بوب أب الحرف", "Key popup"), popupTile, popupFold);
        if (!prefs.isKeyPreviewPopupEnabled()) {
            popupFold.setVisibility(View.GONE);
            setGroupTileCorners(popupTile, true, true);
        }
        View fastDeleteTile = createSwitchTile(
                tr("تسريع السحب للمسح", "Faster swipe-delete"),
                tr("السحب المتكرر يمسح كلمات أكثر",
                        "Repeated swipes delete more words"),
                prefs.isFastSwipeDelete(),
                checked -> prefs.setFastSwipeDelete(checked));
        addGroup(root, tr("السحب للمسح", "Swipe to delete"), gestTiles.get(2), fastDeleteTile,
                createGroupFoldTile(tr("اتجاه السحب للمسح", "Swipe-to-delete direction"), dirValue, dirCard));
        selectTileRef[0] = selectTile;
        addGroup(root, tr("السحب للتحديد", "Swipe to select"), selectTile, selectFold);
        if (!prefs.isSwipeSelectAllEnabled()) {
            selectFold.setVisibility(View.GONE);
            setGroupTileCorners(selectTile, true, true);
        }
        addGroup(root, tr("السحب للأسفل", "Swipe down"), downCard);
        addGroup(root, tr("الكتابة بالسحب", "Glide typing"), createSwitchTile(
                tr("السحب للكتابة (Glide Typing)", "Glide / Swipe-to-Type"),
                tr("مرّر إصبعك بين الحروف لكتابة الكلمات مع مسار النيون السلس",
                        "Slide across letters to type words smoothly with glowing trail"),
                prefs.isGlideTypingEnabled(),
                checked -> prefs.setGlideTypingEnabled(checked)
        ));
        addGroup(root, tr("تحريك المؤشر", "Cursor movement"), createSwitchTile(
                tr("اسحب المسافة مع الضغط لتحريك المؤشر", "Hold and drag space to move the cursor"),
                tr("السحبة السريعة تبقى لتبديل اللغة",
                        "A quick swipe still switches the language"),
                prefs.isSpaceCursorDragEnabled(),
                checked -> prefs.setSpaceCursorDragEnabled(checked)
        ));
    }

    /** A big animated number card: count-up, gentle slide-in, and a colored gradient. */
    private LinearLayout createStatCard(String label, String caption, final int target, int colorFrom, int colorTo, long delayMs) {
        return createStatCard(label, caption, target, colorFrom, colorTo, delayMs, "");
    }

    private LinearLayout createStatCard(String label, String caption, final int target, int colorFrom, int colorTo, long delayMs, final String suffix) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22), dp(14), dp(22), dp(14));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{colorFrom, colorTo});
        bg.setCornerRadius(dp(26));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);

        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextColor(Color.argb(230, 255, 255, 255));
        lab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        lab.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(lab);

        final TextView num = new TextView(this);
        num.setText("0");
        num.setTextColor(Color.WHITE);
        num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 52f);
        num.setTypeface(Typeface.create("sans-serif-light", Typeface.BOLD));
        num.setIncludeFontPadding(false);
        num.setPadding(0, dp(6), 0, dp(4));
        card.addView(num);

        TextView cap = new TextView(this);
        cap.setText(caption);
        cap.setTextColor(Color.argb(200, 255, 255, 255));
        cap.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        card.addView(cap);

        // Entrance: slide up + fade in, then the number counts up. Plain View/ValueAnimator only.
        card.setAlpha(0f);
        card.setTranslationY(dp(24));
        card.animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(420)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(0, Math.max(0, target));
        va.setStartDelay(delayMs + 120);
        va.setDuration(target == 0 ? 1 : 1000);
        va.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
        va.addUpdateListener(a -> num.setText(java.text.NumberFormat.getInstance(java.util.Locale.US)
                .format((Integer) a.getAnimatedValue()) + suffix));
        va.start();
        return card;
    }

    /** Two number cards side by side, equal in size, their numbers on one line. */
    private View statCardsInRow(LinearLayout first, LinearLayout second) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        for (LinearLayout card : new LinearLayout[]{first, second}) {
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            ((TextView) card.getChildAt(1)).setTextSize(TypedValue.COMPLEX_UNIT_SP, 40f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            lp.bottomMargin = dp(14);
            if (card == second) lp.setMarginStart(dp(12));
            row.addView(card, lp);
        }
        // A label that wraps in one card only would push its number down: both take the taller height.
        final TextView a = (TextView) first.getChildAt(0), b = (TextView) second.getChildAt(0);
        row.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                row.getViewTreeObserver().removeOnPreDrawListener(this);
                int height = Math.max(a.getHeight(), b.getHeight());
                a.setMinHeight(height);
                b.setMinHeight(height);
                return true;
            }
        });
        return row;
    }

    private static final int REQ_BACKUP_SAVE = 7101;
    private static final int REQ_BACKUP_OPEN = 7102;
    private static final int REQ_PICK_BG_PHOTO = 7103;
    private static final int BACKUP_MAX_BYTES = 4 * 1024 * 1024;

    private View createActionCard(int iconType, String title, String caption, int colorFrom, int colorTo, long delayMs, View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{colorFrom, colorTo});
        bg.setCornerRadius(dp(22));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        ModernIconView ic = new ModernIconView(this, iconType, Color.WHITE, Color.argb(48, 255, 255, 255));
        ic.setStyle(0.7f, 2.0f);
        ic.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        card.addView(ic);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lpT = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpT.setMarginStart(dp(14));
        texts.setLayoutParams(lpT);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(t);
        TextView c = new TextView(this);
        c.setText(caption);
        c.setTextColor(Color.argb(215, 255, 255, 255));
        c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        c.setPadding(0, dp(3), 0, 0);
        texts.addView(c);
        card.addView(texts);

        card.setOnClickListener(onClick);
        card.setAlpha(0f);
        card.setTranslationY(dp(20));
        card.animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(380)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        return card;
    }

    private SupportBilling supportBilling;

    @Override
    protected void onDestroy() {
        if (supportBilling != null) {
            supportBilling.destroy();
            supportBilling = null;
        }
        if (soundController != null) {
            soundController.release();
            soundController = null;
        }
        super.onDestroy();
    }

    private String paymentUnavailableText() {
        return tr("الدفع غير متاح الآن. يعمل عندما يكون bkey مثبتًا من Google Play.",
                "Payment isn't available now. It works when bkey is installed from Google Play.");
    }

    /** "Support bkey": three amounts and a button that opens Google Play's payment sheet. */
    private void openSupportScreen() {
        LinearLayout root = createSubScreenTemplate(tr("ادعم bkey", "Support bkey"));
        layoutScreenOpen = true;
        updateFloatingFab();

        LinearLayout card = createGroupedWhiteCard();
        card.setPadding(dp(16), dp(20), dp(16), dp(16));
        card.setClipChildren(false); // the hearts after a payment rise over the text

        ModernIconView heart = new ModernIconView(this, ModernIconView.ICON_HEART,
                Color.parseColor(SupportKeysView.HEART_RED), Color.TRANSPARENT);
        heart.setStyle(0.62f, 2f);
        heart.setBackground(roundedCard(dm("#FEE2E2"), 22));
        LinearLayout.LayoutParams lpHeart = new LinearLayout.LayoutParams(dp(72), dp(72));
        lpHeart.gravity = Gravity.CENTER_HORIZONTAL;
        lpHeart.bottomMargin = dp(16);
        card.addView(heart, lpHeart);

        TextView intro = new TextView(this);
        intro.setText(tr("bkey مجاني وبدون إعلانات. إن أفادك يمكنك دعمه بمبلغ بسيط لمرة واحدة.",
                "bkey is free and has no ads. If it helps you, you can support it with a small one-time amount."));
        intro.setTextColor(Color.parseColor(dm("#374151")));
        intro.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        intro.setLineSpacing(0f, 1.15f);
        intro.setGravity(Gravity.CENTER);
        card.addView(intro);

        final SupportKeysView keys = new SupportKeysView(this, this::dm);
        keys.setLabels(new String[]{
                tr("شكر بسيط", "Small thanks"),
                tr("شكر كبير", "Big thanks"),
                tr("شكر جزيل", "Huge thanks")}, tr("ادعم بمبلغ %s", "Support with %s"));
        LinearLayout.LayoutParams lpKeys = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpKeys.topMargin = dp(18);
        card.addView(keys, lpKeys);

        final TextView status = new TextView(this);
        status.setText(tr("دفعة لمرة واحدة، بدون اشتراك.", "One-time payment, no subscription."));
        status.setTextColor(Color.parseColor(dm("#6B7280")));
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpStatus = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpStatus.topMargin = dp(12);
        card.addView(status, lpStatus);

        root.addView(card);

        if (supportBilling != null) supportBilling.destroy();
        supportBilling = new SupportBilling(this, new SupportBillingListener() {
            @Override
            public void onPrices(String[] prices) {
                keys.setPrices(prices);
                boolean any = false;
                for (String p : prices) if (p != null) any = true;
                // A first failed connection may have shown the "unavailable" text; the billing
                // client reconnects on its own, so restore the normal text once prices arrive.
                status.setText(any ? tr("دفعة لمرة واحدة، بدون اشتراك.", "One-time payment, no subscription.")
                        : paymentUnavailableText());
            }

            @Override
            public void onPurchased(int index) {
                keys.playThanks(index);
                status.setText(tr("شكرًا لدعمك bkey!", "Thank you for supporting bkey!"));
            }

            @Override
            public void onFailed(int reason) {
                if (reason == SupportBillingListener.FAIL_CANCELED) return;
                if (reason == SupportBillingListener.FAIL_UNAVAILABLE) {
                    keys.setPrices(null);
                    status.setText(paymentUnavailableText());
                } else {
                    status.setText(tr("تعذّر إتمام الدفع. حاول لاحقًا.",
                            "Couldn't complete the payment. Try again later."));
                }
            }
        });
        keys.setOnKeyListener(i -> supportBilling.buy(i));
        supportBilling.connect();
    }

    private void openAboutScreen() {
        LinearLayout root = createSubScreenTemplate(tr("حول التطبيق والنسخ الاحتياطي", "About & backup"));
        layoutScreenOpen = true;
        updateFloatingFab();
        final String ver = BuildConfig.VERSION_NAME.replace("-full", "");

        LinearLayout head = createGroupedWhiteCard();
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(14), dp(16), dp(14));
        android.widget.ImageView appIcon = new android.widget.ImageView(this);
        try { appIcon.setImageDrawable(getPackageManager().getApplicationIcon(getPackageName())); } catch (Exception ignored) {}
        head.addView(appIcon, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout hTexts = new LinearLayout(this);
        hTexts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lpHt = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpHt.setMarginStart(dp(14));
        hTexts.setLayoutParams(lpHt);
        TextView hName = new TextView(this);
        hName.setText(BuildConfig.OTP_FEATURES_ENABLED ? "bkey Plus" : "bkey");
        hName.setTextColor(Color.parseColor(dm("#111827")));
        hName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        hName.setTypeface(Typeface.DEFAULT_BOLD);
        hTexts.addView(hName);
        TextView hVer = new TextView(this);
        hVer.setText(tr("الإصدار ", "Version ") + ver);
        hVer.setTextColor(Color.parseColor(dm("#6B7280")));
        hVer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        hVer.setPadding(0, dp(2), 0, 0);
        hTexts.addView(hVer);
        head.addView(hTexts);
        root.addView(head);

        // Shown only when this install's package name doesn't match the official one, which
        // happens when someone repackages/modifies the app under a different identity. It's a
        // plain, visible notice, not hidden or obfuscated: anyone modifying the source can
        // remove it just as easily as any other line, same as the rest of this open-source code.
        if (!"com.snooptiger9.bkey".equals(getPackageName())) {
            LinearLayout unofficialCard = createGroupedWhiteCard();
            unofficialCard.setPadding(dp(16), dp(16), dp(16), dp(16));
            android.graphics.drawable.GradientDrawable unofficialBg = new android.graphics.drawable.GradientDrawable();
            unofficialBg.setColor(Color.parseColor(dm("#FFFFFF")));
            unofficialBg.setCornerRadius(dp(16));
            unofficialBg.setStroke(dp(1), Color.parseColor(dm("#FDE68A")));
            unofficialCard.setBackground(unofficialBg);

            TextView unofficialTitle = new TextView(this);
            unofficialTitle.setText(tr("⚠️ هذي نسخة معدّلة من bkey", "⚠️ This is a modified copy of bkey"));
            unofficialTitle.setTextColor(Color.parseColor(dm("#B45309")));
            unofficialTitle.setTypeface(Typeface.DEFAULT_BOLD);
            unofficialTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            unofficialCard.addView(unofficialTitle);

            TextView unofficialBody = new TextView(this);
            unofficialBody.setText(tr(
                    "اسم حزمة هذا التطبيق مختلف عن النسخة الأصلية، وهذا يعني أنه عُدّل من طرف ثالث. النسخة الرسمية تُنشر فقط على GitHub وIzzyOnDroid وAPKPure أو Google Play.\n\nالمصدر الأصلي: github.com/snooptiger9/bkey-keyboard",
                    "This install's package name doesn't match the official app, which means it was modified by a third party. The official app is published only on GitHub, IzzyOnDroid, APKPure, or Google Play.\n\nOriginal source: github.com/snooptiger9/bkey-keyboard"));
            unofficialBody.setTextColor(Color.parseColor(dm("#78350F")));
            unofficialBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            unofficialBody.setLinksClickable(true);
            android.text.util.Linkify.addLinks(unofficialBody, android.text.util.Linkify.WEB_URLS);
            unofficialBody.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
            LinearLayout.LayoutParams lpUnofficialBody = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpUnofficialBody.topMargin = dp(8);
            unofficialBody.setLayoutParams(lpUnofficialBody);
            unofficialCard.addView(unofficialBody);
            root.addView(unofficialCard);
        }

        LinearLayout appCard = createGroupedWhiteCard();
        if (BuildConfig.OTP_FEATURES_ENABLED) {
            // The in-app updater needs INTERNET, which the bkey (lite) build intentionally
            // doesn't request, so this row is shown in Plus only.
            appCard.addView(createMenuRow(
                    ModernIconView.ICON_REFRESH_UPDATE,
                    tr("تحديث التطبيق", "Update the app"),
                    null,
                    true,
                    this::checkForAppUpdate
            ));
            // "Include pre-releases" sits with the updater it controls, in the same card.
            View pre = createSwitchTile(
                    tr("تضمين النسخ التجريبية", "Include pre-releases"),
                    tr("جرّب النسخ الجديدة قبل الكل، وقد فيها أخطاء", "Try new versions early; may have bugs"),
                    prefs.isIncludePrereleases(),
                    checked -> prefs.setIncludePrereleases(checked)
            );
            pre.setBackground(null);
            ((LinearLayout.LayoutParams) pre.getLayoutParams()).bottomMargin = 0;
            appCard.addView(pre);
            root.addView(appCard);
        }
        // Source code in every build; then each build's own privacy policy (bkey: PRIVACY-LITE.md,
        // bkey Plus: PRIVACY-PLUS.md; the Play listing links PRIVACY.md) or rating the app (Play build).
        final boolean playBuild = "play".equals(BuildConfig.FLAVOR);
        LinearLayout codeCard = createGroupedWhiteCard();
        codeCard.addView(createMenuRow(
                ModernIconView.ICON_CODE,
                tr("الكود المصدري", "Source code"),
                null,
                true,
                () -> openLink("https://github.com/snooptiger9/bkey-keyboard")
        ));
        if (!playBuild) {
            codeCard.addView(createMenuRow(
                    ModernIconView.ICON_SHIELD_CHECK,
                    tr("سياسة الخصوصية", "Privacy policy"),
                    null,
                    false,
                    () -> openLink("https://github.com/snooptiger9/bkey-keyboard/blob/main/"
                            + (BuildConfig.OTP_FEATURES_ENABLED ? "PRIVACY-PLUS.md" : "PRIVACY-LITE.md"))
            ));
        }
        if (playBuild) {
            codeCard.addView(createMenuRow(
                    ModernIconView.ICON_STAR,
                    tr("قيّم التطبيق", "Rate the app"),
                    null,
                    false,
                    this::openPlayListing
            ));
        }
        root.addView(codeCard);

        LinearLayout dataCard = createGroupedWhiteCard();
        dataCard.addView(createMenuRow(
                ModernIconView.ICON_BACKUP,
                tr("النسخ الاحتياطي والاستعادة", "Backup & restore"),
                null,
                true,
                this::openBackupScreen
        ));
        dataCard.addView(createMenuRow(
                ModernIconView.ICON_SETTINGS_GEAR,
                tr("سجل الأخطاء", "Error log"),
                null,
                false,
                this::openErrorLogScreen
        ));
        root.addView(dataCard);
    }


    private void confirmResetTypingStats() {
        int theme = prefs.isAppDarkMode()
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this, theme)
                .setTitle(tr("تصفير إحصائيات الكتابة؟", "Reset typing stats?"))
                .setMessage(tr("ترجع كل الأرقام وقائمة الأخطاء إلى الصفر. الكلمات المتعلّمة تبقى.",
                        "All counters and the typo list go back to zero. Learned words are kept."))
                .setNegativeButton(tr("إلغاء", "Cancel"), null)
                .setPositiveButton(tr("تصفير", "Reset"), (d, w) -> {
                    prefs.resetTypingStats();
                    showCoolToast(tr("تم تصفير الإحصائيات", "Typing stats reset"), false);
                    reopenKeepingScroll(this::openStatsScreen);
                })
                .create();
        // Some phones (Samsung) put alert dialogs at the bottom of the screen: this one sits in the middle.
        if (dialog.getWindow() != null) dialog.getWindow().setGravity(Gravity.CENTER);
        dialog.show();
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
        } catch (Exception e) {
            AppLogger.log("MainActivity", "openLink()", e);
        }
    }

    /** The app's Play Store page, in the Play Store app if it's there, else in the browser. */
    private void openPlayListing() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse("market://details?id=com.snooptiger9.bkey")));
        } catch (android.content.ActivityNotFoundException e) {
            openLink("https://play.google.com/store/apps/details?id=com.snooptiger9.bkey");
        }
    }

    private void openBackupScreen() {
        LinearLayout root = createSubScreenTemplate(tr("النسخ الاحتياطي والاستعادة", "Backup & restore"), this::openAboutScreen);
        layoutScreenOpen = true;
        updateFloatingFab();

        int learned = 0;
        try { learned = predictionEngine.getLearnedWordCount(); } catch (Exception ignored) {}
        int shortcuts = prefs.getShortcuts().size();

        root.addView(statCardsInRow(
                createStatCard(
                        tr("كلمات في النسخة", "Words in your backup"),
                        tr("هذه الكلمات ستُحفظ في الملف", "These words will be saved to the file"),
                        learned, Color.parseColor("#F59E0B"), Color.parseColor("#EA580C"), 0L),
                createStatCard(
                        tr("اختصارات الكلمات", "Word shortcuts"),
                        tr("تُحفظ معها في نفس الملف", "Saved in the same file"),
                        shortcuts, Color.parseColor("#8B5CF6"), Color.parseColor("#6D28D9"), 140L)));

        root.addView(createActionCard(ModernIconView.ICON_BACKUP,
                tr("حفظ نسخة احتياطية", "Back up now"),
                tr("ينشئ ملف JSON تختار مكانه", "Creates a JSON file in a place you choose"),
                Color.parseColor("#2563EB"), Color.parseColor("#1D4ED8"), 280L, v -> {
                    try {
                        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("application/json");
                        i.putExtra(Intent.EXTRA_TITLE, "bkey-backup-"
                                + new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(new java.util.Date()) + ".json");
                        startActivityForResult(i, REQ_BACKUP_SAVE);
                    } catch (Exception e) {
                        AppLogger.log("MainActivity", "openBackupScreen() save", e);
                        showCoolToast(tr("تعذّر فتح منتقي الملفات", "Couldn't open the file picker"), true);
                    }
                }));
        root.addView(createActionCard(ModernIconView.ICON_REFRESH_UPDATE,
                tr("استعادة من ملف", "Restore from a file"),
                tr("يدمج بدون حذف كلماتك", "Merges without deleting your words"),
                Color.parseColor("#10B981"), Color.parseColor("#047857"), 400L, v -> {
                    try {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("*/*");
                        startActivityForResult(i, REQ_BACKUP_OPEN);
                    } catch (Exception e) {
                        AppLogger.log("MainActivity", "openBackupScreen() open", e);
                        showCoolToast(tr("تعذّر فتح منتقي الملفات", "Couldn't open the file picker"), true);
                    }
                }));

        TextView note = new TextView(this);
        note.setText(tr("الملف نصي ويحوي كلماتك بدون تشفير، فاحفظه في مكان خاص. الاستعادة تضيف فقط ولا تحذف شيئاً.",
                "The file is plain text and holds your words unencrypted, so keep it somewhere private. Restoring only adds; it never deletes anything."));
        note.setTextColor(Color.parseColor(dm("#6B7280")));
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        note.setPadding(dp(6), dp(4), dp(6), 0);
        root.addView(note);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        if (requestCode == REQ_BACKUP_SAVE) {
            try {
                org.json.JSONObject out = new org.json.JSONObject();
                out.put("format", "bkey-backup");
                out.put("version", 1);
                out.put("createdAt", System.currentTimeMillis());
                out.put("learned", predictionEngine.exportBackup());
                org.json.JSONObject sc = new org.json.JSONObject();
                for (java.util.Map.Entry<String, String> e : prefs.getShortcuts().entrySet()) sc.put(e.getKey(), e.getValue());
                out.put("shortcuts", sc);
                // Stickers the user wrote: just their words and color.
                org.json.JSONArray mine = new org.json.JSONArray();
                for (String[] st : prefs.getMyStickers()) {
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("t", st[0]);
                    o.put("i", Integer.parseInt(st[1]));
                    mine.put(o);
                }
                out.put("myStickers", mine);
                try (java.io.OutputStream os = getContentResolver().openOutputStream(uri, "wt")) {
                    if (os == null) throw new java.io.IOException("no stream");
                    os.write(out.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                showCoolToast(tr("تم حفظ النسخة الاحتياطية", "Backup saved"), true);
            } catch (Exception e) {
                AppLogger.log("MainActivity", "backup save", e);
                showCoolToast(tr("تعذّر حفظ النسخة الاحتياطية", "Couldn't save the backup"), true);
            }
        } else if (requestCode == REQ_BACKUP_OPEN) {
            try {
                java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                try (java.io.InputStream is = getContentResolver().openInputStream(uri)) {
                    if (is == null) throw new java.io.IOException("no stream");
                    byte[] buf = new byte[8192];
                    int n, total = 0;
                    while ((n = is.read(buf)) > 0) {
                        total += n;
                        if (total > BACKUP_MAX_BYTES) throw new java.io.IOException("too large");
                        bos.write(buf, 0, n);
                    }
                }
                org.json.JSONObject in = new org.json.JSONObject(new String(bos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
                if (!"bkey-backup".equals(in.optString("format")) || in.optInt("version", 0) != 1) {
                    showCoolToast(tr("هذا ليس ملف نسخة احتياطية من bkey", "This isn't a bkey backup file"), true);
                    return;
                }
                int words = predictionEngine.importBackup(in.optJSONObject("learned"));
                int sc = 0;
                org.json.JSONObject shortcuts = in.optJSONObject("shortcuts");
                if (shortcuts != null) {
                    java.util.Iterator<String> it = shortcuts.keys();
                    while (it.hasNext() && sc < 500) {
                        String k = it.next();
                        String v = shortcuts.optString(k, "");
                        if (k.isEmpty() || k.length() > 40 || v.isEmpty() || v.length() > 500) continue;
                        prefs.addShortcut(k, v);
                        sc++;
                    }
                }
                org.json.JSONArray mine = in.optJSONArray("myStickers");
                if (mine != null) {
                    // Oldest first, so they keep their order at the top of the list.
                    for (int i = Math.min(mine.length(), 60) - 1; i >= 0; i--) {
                        org.json.JSONObject o = mine.optJSONObject(i);
                        if (o == null) continue;
                        int color = o.optInt("i", 0);
                        if (color < 0 || color >= StickerRenderer.colorCount()) color = 0;
                        prefs.addMySticker(o.optString("t", ""), color);
                    }
                }
                showCoolToast(trf("تمت الاستعادة: %s كلمة و%s اختصار",
                        "Restored %s words and %s shortcuts", words, sc), true);
                openBackupScreen();
            } catch (Exception e) {
                AppLogger.log("MainActivity", "backup restore", e);
                showCoolToast(tr("تعذّرت الاستعادة: الملف غير صالح", "Couldn't restore: the file isn't valid"), true);
            }
        } else if (requestCode == REQ_PICK_BG_PHOTO) {
            new Thread(() -> {
                final boolean ok = BkeyPhotoThemeHelper.importFromUri(MainActivity.this, uri, prefs);
                runOnUiThread(() -> {
                    if (ok) {
                        showCoolToast(tr("تم تعيين خلفية الصورة", "Custom photo background applied"), true);
                        LinearLayout themeRoot = activeThemeRootRef != null ? activeThemeRootRef.get() : null;
                        if (themeRoot != null && themeRoot.isAttachedToWindow()) {
                            refreshThemeScreen(themeRoot);
                        }
                    } else {
                        showCoolToast(tr("تعذّر تحميل الصورة المختارة", "Couldn't load selected photo"), true);
                    }
                });
            }, "import-bg-photo").start();
        }
    }

    // ---------- Typing stats screen: a hero card, square tiles, a bar chart and the typo list ----------

    private static int statAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private boolean statRtl() {
        return getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    /** Rounded-square tinted chip holding a line icon in the accent color. */
    private View statIconChip(int iconType, int color, int tintAlpha) {
        FrameLayout chip = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(statAlpha(color, tintAlpha));
        bg.setCornerRadius(dp(12));
        chip.setBackground(bg);
        ModernIconView ic = new ModernIconView(this, iconType, color, Color.TRANSPARENT);
        ic.setStyle(0.62f, 1.5f);
        chip.addView(ic, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        chip.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        return chip;
    }

    private GradientDrawable statGradient(int from, int to) {
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{from, to});
        bg.setCornerRadius(dp(24));
        return bg;
    }

    private int statChipAlpha() {
        return prefs.isAppDarkMode() ? 58 : 34;
    }

    private void statEnter(View v, long delayMs) {
        v.setAlpha(0f);
        v.setTranslationY(dp(20));
        v.animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(400)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    private void statCountUp(final TextView tv, int target, final String suffix, long delayMs) {
        final java.text.NumberFormat nf = java.text.NumberFormat.getInstance(java.util.Locale.US);
        tv.setText("0" + suffix);
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(0, Math.max(0, target));
        va.setStartDelay(delayMs + 120);
        va.setDuration(target <= 0 ? 1 : 1000);
        va.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
        va.addUpdateListener(a -> tv.setText(nf.format((Integer) a.getAnimatedValue()) + suffix));
        va.start();
    }

    private TextView statNumberView(float sp, int color) {
        TextView num = new TextView(this);
        num.setTextColor(color);
        num.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        num.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        num.setIncludeFontPadding(false);
        num.setSingleLine(true);
        num.setTextDirection(View.TEXT_DIRECTION_LTR);
        num.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return num;
    }

    /** Thin rounded progress bar that grows from the start edge, filled with a two-color gradient. */
    private View statProgressBar(int pct, int colorFrom, int colorTo, int trackColor, long delayMs) {
        final FrameLayout track = new FrameLayout(this);
        GradientDrawable tb = new GradientDrawable();
        tb.setCornerRadius(dp(4));
        tb.setColor(trackColor);
        track.setBackground(tb);
        final View fill = new View(this);
        GradientDrawable fb = new GradientDrawable(
                statRtl() ? GradientDrawable.Orientation.RIGHT_LEFT : GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{colorFrom, colorTo});
        fb.setCornerRadius(dp(4));
        fill.setBackground(fb);
        track.addView(fill, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        final int p = Math.max(0, Math.min(100, pct));
        track.post(() -> {
            if (p == 0) return;
            int full = Math.max(dp(8), track.getWidth() * p / 100);
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(0, full);
            va.setStartDelay(delayMs + 150);
            va.setDuration(900);
            va.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
            va.addUpdateListener(a -> {
                ViewGroup.LayoutParams flp = fill.getLayoutParams();
                flp.width = (Integer) a.getAnimatedValue();
                fill.setLayoutParams(flp);
            });
            va.start();
        });
        return track;
    }

    /** The one standout card: full width, accent gradient, biggest number. */
    private View createStatHeroCard(int iconType, String label, String caption, int target, long delayMs) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#3B6CF6"), Color.parseColor("#6D4BF0")});
        bg.setCornerRadius(dp(24));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(statIconChip(iconType, Color.WHITE, 46));
        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextColor(Color.WHITE);
        lab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        lab.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpL.setMarginStart(dp(12));
        head.addView(lab, lpL);
        card.addView(head);

        TextView num = statNumberView(46f, Color.WHITE);
        num.setPadding(0, dp(16), 0, dp(6));
        card.addView(num);

        TextView cap = new TextView(this);
        cap.setText(caption);
        cap.setTextColor(Color.argb(210, 255, 255, 255));
        cap.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        card.addView(cap);

        statEnter(card, delayMs);
        statCountUp(num, target, "", delayMs);
        return card;
    }

    /** Near-square tile: icon chip on top, big number, short label, optional progress bar. */
    private View createStatSquareCard(int iconType, int color, int colorTo, String label, int target, String suffix,
                                      int barPct, long delayMs) {
        LinearLayout card = new LinearLayout(this) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                super.onMeasure(widthSpec, heightSpec);
                int w = getMeasuredWidth();
                int h = Math.max(getMeasuredHeight(), Math.round(w * 0.92f));
                super.onMeasure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            }
        };
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(statGradient(color, colorTo));

        card.addView(statIconChip(iconType, Color.WHITE, 46));
        card.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        TextView num = statNumberView(30f, Color.WHITE);
        num.setPadding(0, dp(12), 0, dp(4));
        card.addView(num);

        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextColor(Color.argb(215, 255, 255, 255));
        lab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        lab.setMaxLines(2);
        lab.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(lab);

        if (barPct >= 0) {
            View bar = statProgressBar(barPct, Color.parseColor("#FDE68A"), Color.WHITE, Color.argb(60, 255, 255, 255), delayMs);
            LinearLayout.LayoutParams lpB = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
            lpB.topMargin = dp(10);
            card.addView(bar, lpB);
        }

        statEnter(card, delayMs);
        statCountUp(num, target, suffix, delayMs);
        return card;
    }

    private LinearLayout statPairRow(View a, View b) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        row.setLayoutParams(lp);
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        la.setMarginEnd(dp(6));
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lb.setMarginStart(dp(6));
        row.addView(a, la);
        row.addView(b, lb);
        return row;
    }

    /** Card shell in the page's card color with an icon chip and a title row. */
    private LinearLayout statPlainCard(int iconType, int colorFrom, int colorTo, String title, String caption) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(statGradient(colorFrom, colorTo));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(statIconChip(iconType, Color.WHITE, 46));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lpT = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpT.setMarginStart(dp(12));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(t);
        if (caption != null) {
            TextView c = new TextView(this);
            c.setText(caption);
            c.setTextColor(Color.argb(210, 255, 255, 255));
            c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            c.setPadding(0, dp(2), 0, 0);
            texts.addView(c);
        }
        head.addView(texts, lpT);
        card.addView(head);
        return card;
    }

    /** Vertical rounded bars, one per language, each on a faint track of its own color. */
    private final class StatBarsView extends View {
        private final String[] labels;
        private final int[] pcts;
        private final int[] colors;
        private final boolean rtl = statRtl();
        private final android.graphics.Paint barPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint labelPaint = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint pctPaint = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rect = new android.graphics.RectF();
        private float progress = 0f;

        StatBarsView(String[] labels, int[] pcts, int[] colors) {
            super(MainActivity.this);
            this.labels = labels;
            this.pcts = pcts;
            this.colors = colors;
            float sp = getResources().getDisplayMetrics().scaledDensity;
            labelPaint.setTextSize(12f * sp);
            labelPaint.setColor(Color.argb(200, 255, 255, 255));
            labelPaint.setTextAlign(android.graphics.Paint.Align.CENTER);
            pctPaint.setTextSize(12f * sp);
            pctPaint.setColor(Color.WHITE);
            pctPaint.setTypeface(Typeface.DEFAULT_BOLD);
            pctPaint.setTextAlign(android.graphics.Paint.Align.CENTER);
        }

        void start(long delayMs) {
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
            va.setStartDelay(delayMs + 150);
            va.setDuration(950);
            va.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
            va.addUpdateListener(a -> {
                progress = (Float) a.getAnimatedValue();
                invalidate();
            });
            va.start();
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            int n = pcts.length;
            if (n == 0) return;
            float w = getWidth();
            float h = getHeight();
            float labelH = labelPaint.getTextSize() + dp(10);
            float pctH = pctPaint.getTextSize() + dp(8);
            float top = pctH;
            float bottom = h - labelH;
            float slot = w / n;
            float bw = Math.min(slot * 0.46f, dp(30));
            float radius = bw / 2f;
            int max = 1;
            for (int v : pcts) max = Math.max(max, v);
            for (int i = 0; i < n; i++) {
                int idx = rtl ? n - 1 - i : i;
                float cx = slot * i + slot / 2f;
                barPaint.setColor(Color.argb(34, 255, 255, 255));
                rect.set(cx - bw / 2f, top, cx + bw / 2f, bottom);
                canvas.drawRoundRect(rect, radius, radius, barPaint);
                float frac = pcts[idx] / (float) max * progress;
                float bh = pcts[idx] == 0 ? 0f : Math.max(bw, (bottom - top) * frac);
                if (bh > 0f) {
                    barPaint.setColor(colors[idx]);
                    rect.set(cx - bw / 2f, bottom - bh, cx + bw / 2f, bottom);
                    canvas.drawRoundRect(rect, radius, radius, barPaint);
                }
                pctPaint.setAlpha(Math.round((pcts[idx] == 0 ? 150 : 255) * progress));
                canvas.drawText(pcts[idx] + "%", cx, bottom - bh - dp(6), pctPaint);
                CharSequence lab = android.text.TextUtils.ellipsize(labels[idx], labelPaint,
                        slot - dp(4), android.text.TextUtils.TruncateAt.END);
                canvas.drawText(lab, 0, lab.length(), cx, h - dp(4), labelPaint);
            }
        }
    }

    private static void removeChartLanguage(java.util.List<String> codes,
            java.util.List<String> names, java.util.List<Integer> colors, String code) {
        int i = codes.indexOf(code);
        if (i >= 0) {
            codes.remove(i);
            names.remove(i);
            colors.remove(i);
        }
    }

    private View createLanguageChartCard(long delayMs) {
        java.util.List<String> codeList = new java.util.ArrayList<>(java.util.Arrays.asList(
                KeyboardPreferences.LANG_AR, KeyboardPreferences.LANG_EN, KeyboardPreferences.LANG_EN_IN, KeyboardPreferences.LANG_ES,
                KeyboardPreferences.LANG_HI, KeyboardPreferences.LANG_FR, KeyboardPreferences.LANG_UR,
                KeyboardPreferences.LANG_ID, KeyboardPreferences.LANG_BN,
                KeyboardPreferences.LANG_PT, KeyboardPreferences.LANG_PT_BR, KeyboardPreferences.LANG_RU, KeyboardPreferences.LANG_DE,
                KeyboardPreferences.LANG_FA, KeyboardPreferences.LANG_TR, KeyboardPreferences.LANG_FIL, KeyboardPreferences.LANG_IT, KeyboardPreferences.LANG_MS, KeyboardPreferences.LANG_PL, KeyboardPreferences.LANG_NL, KeyboardPreferences.LANG_UK, KeyboardPreferences.LANG_RO, KeyboardPreferences.LANG_CS, KeyboardPreferences.LANG_CA, KeyboardPreferences.LANG_SV, KeyboardPreferences.LANG_SW, KeyboardPreferences.LANG_EL, KeyboardPreferences.LANG_VI, KeyboardPreferences.LANG_HI_LATN, KeyboardPreferences.LANG_HU));
        java.util.List<String> nameList = new java.util.ArrayList<>(java.util.Arrays.asList(tr(
                new String[]{"العربية", "الإنجليزية", "الإنجليزية (الهند)", "الإسبانية", "الهندية", "الفرنسية", "الأردية", "الإندونيسية", "البنغالية",
                        "البرتغالية (البرتغال)", "البرتغالية (البرازيل)", "الروسية", "الألمانية", "الفارسية", "التركية", "الفلبينية", "الإيطالية", "الماليزية", "البولندية", "الهولندية", "الأوكرانية", "الرومانية", "التشيكية", "الكتالونية", "السويدية", "السواحيلية", "اليونانية", "الفيتنامية", "الهنجلش", "الهنغارية"},
                new String[]{"Arabic", "English", "English (India)", "Spanish", "Hindi", "French", "Urdu", "Indonesian", "Bangla",
                        "Portuguese (Portugal)", "Portuguese (Brazil)", "Russian", "German", "Persian", "Turkish", "Filipino", "Italian", "Malay", "Polish", "Dutch", "Ukrainian", "Romanian", "Czech", "Catalan", "Swedish", "Swahili", "Greek", "Vietnamese", "Hinglish", "Hungarian"})));
        java.util.List<Integer> colorList = new java.util.ArrayList<>(java.util.Arrays.asList(
                Color.parseColor("#10B981"), Color.parseColor("#3B82F6"), Color.parseColor("#06B6D4"), Color.parseColor("#F59E0B"),
                Color.parseColor("#EC4899"), Color.parseColor("#8B5CF6"), Color.parseColor("#14B8A6"),
                Color.parseColor("#EF4444"), Color.parseColor("#F97316"),
                Color.parseColor("#0EA5E9"), Color.parseColor("#84CC16"), Color.parseColor("#6366F1"), Color.parseColor("#A16207"),
                Color.parseColor("#BE185D"), Color.parseColor("#DC2626"), Color.parseColor("#0891B2"), Color.parseColor("#16A34A"), Color.parseColor("#CA8A04"), Color.parseColor("#C026D3"), Color.parseColor("#1E40AF"), Color.parseColor("#0284C7"), Color.parseColor("#B45309"), Color.parseColor("#9333EA"), Color.parseColor("#E11D48"), Color.parseColor("#0F766E"), Color.parseColor("#65A30D"), Color.parseColor("#2563EB"), Color.parseColor("#0D9488"), Color.parseColor("#EA580C"), Color.parseColor("#4D7C0F")));
        // New languages get a bar only once enabled or used, so the other languages keep their chart.
        if (!prefs.getEnabledLanguages().contains(KeyboardPreferences.LANG_BN)
                && prefs.getStat("stat_lang_" + KeyboardPreferences.LANG_BN) == 0) {
            removeChartLanguage(codeList, nameList, colorList, KeyboardPreferences.LANG_BN);
        }
        if (!prefs.getEnabledLanguages().contains(KeyboardPreferences.LANG_ID)
                && prefs.getStat("stat_lang_" + KeyboardPreferences.LANG_ID) == 0) {
            removeChartLanguage(codeList, nameList, colorList, KeyboardPreferences.LANG_ID);
        }
        for (String pt : new String[]{KeyboardPreferences.LANG_EN_IN, KeyboardPreferences.LANG_PT, KeyboardPreferences.LANG_PT_BR, KeyboardPreferences.LANG_RU, KeyboardPreferences.LANG_DE, KeyboardPreferences.LANG_FA, KeyboardPreferences.LANG_TR, KeyboardPreferences.LANG_FIL, KeyboardPreferences.LANG_IT, KeyboardPreferences.LANG_MS, KeyboardPreferences.LANG_PL, KeyboardPreferences.LANG_NL, KeyboardPreferences.LANG_UK, KeyboardPreferences.LANG_RO, KeyboardPreferences.LANG_CS, KeyboardPreferences.LANG_CA, KeyboardPreferences.LANG_SV, KeyboardPreferences.LANG_SW, KeyboardPreferences.LANG_EL, KeyboardPreferences.LANG_VI, KeyboardPreferences.LANG_HI_LATN, KeyboardPreferences.LANG_HU}) {
            if (!prefs.getEnabledLanguages().contains(pt) && prefs.getStat("stat_lang_" + pt) == 0) {
                removeChartLanguage(codeList, nameList, colorList, pt);
            }
        }
        String[] codes = codeList.toArray(new String[0]);
        String[] names = nameList.toArray(new String[0]);
        int[] colors = new int[colorList.size()];
        for (int i = 0; i < colors.length; i++) colors[i] = colorList.get(i);
        int sum = 0;
        int[] counts = new int[codes.length];
        for (int i = 0; i < codes.length; i++) { counts[i] = prefs.getStat("stat_lang_" + codes[i]); sum += counts[i]; }
        LinearLayout card = statPlainCard(ModernIconView.ICON_GLOBE_LANG,
                Color.parseColor("#475569"), Color.parseColor("#1E293B"),
                tr("الكتابة بكل لغة", "Words by language"), null);

        {
            // Every language, unused ones at 0%, so the chart always fills the card.
            String[] l = names;
            int[] p = new int[codes.length];
            int[] c = colors;
            for (int i = 0; i < codes.length; i++) p[i] = sum == 0 ? 0 : Math.round(counts[i] * 100f / sum);
            StatBarsView chart = new StatBarsView(l, p, c);
            LinearLayout.LayoutParams lpC = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170));
            lpC.topMargin = dp(14);
            card.addView(chart, lpC);
            chart.start(delayMs);
        }
        statEnter(card, delayMs);
        return card;
    }

    private View createTypoCard(long delayMs) {
        final int accent = Color.parseColor("#F43F5E");
        LinearLayout card = statPlainCard(ModernIconView.ICON_TEXT_CORRECTION,
                Color.parseColor("#F43F5E"), Color.parseColor("#9D174D"),
                tr("أكثر كلمات تخطئ فيها", "Words you mistype most"),
                tr("كلمات صحّحها لك الكيبورد أكثر من غيرها", "Words the keyboard corrected for you most often"));

        // Fewer rows on narrow screens so the card never feels cramped.
        int rows = getResources().getConfiguration().screenWidthDp < 360 ? 3 : 5;
        java.util.List<String[]> top = prefs.getTopTypos(rows);
        if (top.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(tr("لا توجد أخطاء بعد، ستظهر هنا مع الكتابة", "Nothing yet, it fills in as you type"));
            empty.setTextColor(Color.argb(215, 255, 255, 255));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            empty.setPadding(0, dp(12), 0, dp(2));
            card.addView(empty);
        } else {
            View gap = new View(this);
            card.addView(gap, new LinearLayout.LayoutParams(1, dp(8)));
            final int max = Integer.parseInt(top.get(0)[1]);
            for (String[] t : top) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(5), 0, dp(5));
                TextView w = new TextView(this);
                w.setText(t[0]);
                w.setTextColor(Color.WHITE);
                w.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                w.setTypeface(Typeface.DEFAULT_BOLD);
                w.setSingleLine(true);
                w.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.addView(w, new LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT));

                int n = Integer.parseInt(t[1]);
                View bar = statProgressBar(Math.max(1, n * 100 / Math.max(1, max)), Color.WHITE,
                        Color.parseColor("#FFE4E6"), Color.argb(56, 255, 255, 255), delayMs);
                LinearLayout.LayoutParams lpTr = new LinearLayout.LayoutParams(0, dp(8), 1f);
                lpTr.leftMargin = dp(8);
                lpTr.rightMargin = dp(8);
                row.addView(bar, lpTr);

                TextView c = new TextView(this);
                c.setText("×" + n);
                c.setTextColor(Color.argb(220, 255, 255, 255));
                c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                c.setMinWidth(dp(30));
                c.setGravity(Gravity.END);
                row.addView(c);
                card.addView(row);
            }
        }
        statEnter(card, delayMs);
        return card;
    }

    private void openStatsScreen() {
        LinearLayout root = createSubScreenTemplate(tr("إحصائيات الكتابة", "Typing stats"));
        layoutScreenOpen = true;
        updateFloatingFab();

        // A trash button across from the title: zeroes the stats after asking.
        ModernIconView resetBtn = new ModernIconView(this, ModernIconView.ICON_TRASH,
                Color.parseColor(dm("#DC2626")), Color.parseColor(dm("#FEE2E2")));
        resetBtn.setStyle(0.78f, 2.0f);
        resetBtn.setContentDescription(tr("تصفير الإحصائيات", "Reset stats"));
        resetBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            confirmResetTypingStats();
        });
        ((LinearLayout) root.getChildAt(0)).addView(resetBtn, new LinearLayout.LayoutParams(dp(42), dp(42)));

        int learned = 0;
        try { learned = predictionEngine.getLearnedWordCount(); } catch (Exception ignored) {}
        int flicks = prefs.getFlickWordCount();
        int totalWords = Math.max(prefs.getStat("stat_words_total"), flicks);
        int swipeShare = totalWords == 0 ? 0 : Math.min(100, Math.round(flicks * 100f / totalWords));

        root.addView(createStatHeroCard(ModernIconView.ICON_DICTIONARY_BOOK,
                tr("كلمات تعلّمها الكيبورد", "Words learned"),
                tr("تزيد مع كتابتك، وتبقى على جهازك", "Grows as you type; stays on your device"),
                learned, 0L));

        root.addView(statPairRow(
                createStatSquareCard(ModernIconView.ICON_HAND_SWIPE, Color.parseColor("#10B981"), Color.parseColor("#0E7490"),
                        tr("كلمات اخترتها بالسحب لأعلى", "Words picked by swiping up"),
                        flicks, "", -1, 140L),
                createStatSquareCard(ModernIconView.ICON_GESTURE_SWIPE, Color.parseColor("#EC4899"), Color.parseColor("#7C3AED"),
                        tr("نسبة كلماتك بالسحب", "Share of words by swiping"),
                        swipeShare, "%", swipeShare, 220L)));

        root.addView(statPairRow(
                createStatSquareCard(ModernIconView.ICON_KEYBOARD_CHECK, Color.parseColor("#06B6D4"), Color.parseColor("#1D4ED8"),
                        tr("ضغطات وفّرها السحب (تقريباً)", "Taps saved by swiping (approx.)"),
                        prefs.getStat("stat_saved_keys"), "", -1, 300L),
                createStatSquareCard(ModernIconView.ICON_BACKSPACE, Color.parseColor("#F97316"), Color.parseColor("#BE123C"),
                        tr("كلمات حذفتها بسحبة واحدة", "Words deleted with one swipe"),
                        prefs.getStat("stat_swipe_deletes"), "", -1, 380L)));

        root.addView(createLanguageChartCard(480L));
        root.addView(createTypoCard(580L));

        TextView note = new TextView(this);
        note.setText(tr("هذه أعداد فقط، ولا يُحفظ نص مما تكتبه عدا الكلمات التي صحّحها الكيبورد لك، وتبقى على جهازك فقط.", "These are counts only; no text you type is stored, except the words the keyboard corrected for you, which stay on this device."));
        note.setTextColor(Color.parseColor(dm("#6B7280")));
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        note.setPadding(dp(6), dp(4), dp(6), 0);
        root.addView(note);
    }

    private void openSoundAndVibrationScreen() {
        soundController.loadForPreview();
        LinearLayout root = createSubScreenTemplate(tr("الصوت والاهتزاز", "Sound & vibration"));

        // One switch for both sounds, with their two sliders right under it. The sliders are gray
        // while sound is off, or while the phone's System volume is zero (sound follows it).
        final View[] soundCards = new View[2];
        final TextView[] systemNotes = new TextView[2];
        final boolean systemMuted = isSystemSoundMuted();
        final Runnable updateSoundCards = () -> {
            boolean on = prefs.isSoundEnabled() || prefs.isSwipeSoundEnabled();
            for (int i = 0; i < 2; i++) {
                if (soundCards[i] != null) setVibrationSliderEnabled(soundCards[i], on && !systemMuted);
                if (systemNotes[i] != null) systemNotes[i].setVisibility(systemMuted ? View.VISIBLE : View.GONE);
            }
        };
        LinearLayout soundGroup = createGroupedWhiteCard();
        soundGroup.addView(cardRow(createSwitchTile(
                tr("تفعيل الصوت", "Enable sound"),
                tr("صوت الكتابة وصوت السحب والمسح", "Typing sound and swipe/delete sound"),
                prefs.isSoundEnabled() || prefs.isSwipeSoundEnabled(),
                checked -> {
                    prefs.setSoundEnabled(checked);
                    prefs.setSwipeSoundEnabled(checked);
                    updateSoundCards.run();
                    if (checked) soundController.playKeyClick();
                }
        )));

        LinearLayout volCard = sliderBlock();
        final TextView volLabel = new TextView(this);
        volLabel.setText(tr("قوة ومستوى الصوت: ", "Sound volume: ") + prefs.getSoundVolume() + "%");
        volLabel.setTextColor(Color.parseColor(dm("#111827")));
        volLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        volLabel.setTypeface(Typeface.DEFAULT_BOLD);
        volCard.addView(volLabel);
        systemNotes[0] = createSystemSoundNote();
        volCard.addView(systemNotes[0]);

        SeekBar volSeek = new SeekBar(this);
        volSeek.setMax(100);
        volSeek.setProgress(prefs.getSoundVolume());
        volSeek.setPadding(dp(14), dp(12), dp(14), dp(8));
        attachValueBubble(volSeek, pr -> pr + "%");
        final SaveThrottle volSave = new SaveThrottle(volSeek, prefs::setSoundVolume);
        volSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                volSave.set(progress);
                volLabel.setText(tr("قوة ومستوى الصوت: ", "Sound volume: ") + progress + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                volSave.flush();
                soundController.playKeyClick();
            }
        });
        volCard.addView(volSeek);
        soundGroup.addView(volCard);

        LinearLayout swipeVolCard = sliderBlock();
        final TextView swipeVolLabel = new TextView(this);
        swipeVolLabel.setText(tr("مستوى صوت السحب والمسح: ", "Swipe/delete sound level: ") + prefs.getSwipeSoundVolume() + "%");
        swipeVolLabel.setTextColor(Color.parseColor(dm("#111827")));
        swipeVolLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        swipeVolLabel.setTypeface(Typeface.DEFAULT_BOLD);
        swipeVolCard.addView(swipeVolLabel);
        systemNotes[1] = createSystemSoundNote();
        swipeVolCard.addView(systemNotes[1]);

        SeekBar swipeVolSeek = new SeekBar(this);
        swipeVolSeek.setMax(100);
        swipeVolSeek.setProgress(prefs.getSwipeSoundVolume());
        swipeVolSeek.setPadding(dp(14), dp(12), dp(14), dp(8));
        attachValueBubble(swipeVolSeek, pr -> pr + "%");
        final SaveThrottle swipeVolSave = new SaveThrottle(swipeVolSeek, prefs::setSwipeSoundVolume);
        swipeVolSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                swipeVolSave.set(progress);
                swipeVolLabel.setText(tr("مستوى صوت السحب والمسح: ", "Swipe/delete sound level: ") + progress + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                swipeVolSave.flush();
                soundController.playSwipeUpSound();
            }
        });
        swipeVolCard.addView(swipeVolSeek);
        soundGroup.addView(swipeVolCard);
        root.addView(soundGroup);
        soundCards[0] = volCard;
        soundCards[1] = swipeVolCard;
        updateSoundCards.run();


        final View[] vibCardRef = new View[1];
        LinearLayout vibGroup = createGroupedWhiteCard();
        vibGroup.addView(cardRow(createSwitchTile(
                tr("تفعيل الاهتزاز عند اللمس (Haptic Studio)", "Haptic Studio & key vibration"),
                tr("اهتزاز لمسي دقيق مع مدة وشدة مخصصة", "Fine-tuned haptic duration, intensity & live test pad"),
                prefs.isVibrationEnabled(),
                checked -> {
                    prefs.setVibrationEnabled(checked);
                    if (vibCardRef[0] != null) setVibrationSliderEnabled(vibCardRef[0], checked);
                }
        )));

        LinearLayout vibCard = sliderBlock();
        final TextView vibLabel = new TextView(this);
        vibLabel.setTextColor(Color.parseColor(dm("#111827")));
        vibLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        vibLabel.setTypeface(Typeface.DEFAULT_BOLD);
        vibLabel.setText(vibrationLabel(prefs.getVibrationMs()));
        vibCard.addView(vibLabel);
        SeekBar vibSeek = new SeekBar(this);
        vibSeek.setMax(45); // 0 = system default, 1..45 = 1..45 ms
        vibSeek.setProgress(prefs.getVibrationMs());
        vibSeek.setPadding(dp(14), dp(10), dp(14), dp(8));
        attachValueBubble(vibSeek, pr -> pr == 0 ? tr("افتراضي", "Default") : pr + " ms");
        final SaveThrottle vibSave = new SaveThrottle(vibSeek, prefs::setVibrationMs);
        vibSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                vibSave.set(progress);
                vibLabel.setText(vibrationLabel(progress));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                vibSave.flush();
                SoundController.triggerHaptic(MainActivity.this, prefs, false);
            }
        });
        vibCard.addView(vibSeek);

        // Haptic intensity slider (10..100%)
        final TextView intensityLabel = new TextView(this);
        intensityLabel.setTextColor(Color.parseColor(dm("#111827")));
        intensityLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        intensityLabel.setTypeface(Typeface.DEFAULT_BOLD);
        intensityLabel.setPadding(0, dp(8), 0, 0);
        intensityLabel.setText(tr("شدة الاهتزاز: ", "Haptic intensity: ") + prefs.getHapticIntensity() + "%");
        vibCard.addView(intensityLabel);

        SeekBar intensitySeek = new SeekBar(this);
        intensitySeek.setMax(90); // 10..100%
        intensitySeek.setProgress(Math.max(0, prefs.getHapticIntensity() - 10));
        intensitySeek.setPadding(dp(14), dp(10), dp(14), dp(8));
        attachValueBubble(intensitySeek, pr -> (pr + 10) + "%");
        final SaveThrottle intensitySave = new SaveThrottle(intensitySeek, prefs::setHapticIntensity);
        intensitySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int pct = 10 + progress;
                intensitySave.set(pct);
                intensityLabel.setText(tr("شدة الاهتزاز: ", "Haptic intensity: ") + pct + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                intensitySave.flush();
                SoundController.triggerHaptic(MainActivity.this, prefs, false);
            }
        });
        vibCard.addView(intensitySeek);

        vibGroup.addView(vibCard);

        // Interactive live Test Tap Feel & Sound pad (outside vibCard so sound still previews when vibration is off)
        LinearLayout testPadRow = new LinearLayout(this);
        testPadRow.setOrientation(LinearLayout.HORIZONTAL);
        testPadRow.setPadding(dp(16), dp(2), dp(16), dp(14));

        TextView testTapBtn = new TextView(this);
        testTapBtn.setText(tr("تجربة اللمس والصوت", "Test Tap Feel & Sound"));
        testTapBtn.setTextColor(Color.WHITE);
        testTapBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        testTapBtn.setTypeface(Typeface.DEFAULT_BOLD);
        testTapBtn.setGravity(Gravity.CENTER);
        testTapBtn.setBackground(roundedCard("#2563EB", 11));
        testTapBtn.setPadding(dp(10), dp(11), dp(10), dp(11));
        testTapBtn.setOnClickListener(v -> {
            soundController.playKeyClick();
            if (prefs.isVibrationEnabled()) {
                SoundController.triggerHaptic(MainActivity.this, prefs, false);
            }
            v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(60)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(90).start())
                    .start();
        });

        TextView testEnterBtn = new TextView(this);
        testEnterBtn.setText(tr("تجربة زر Enter", "Test Enter Bell"));
        testEnterBtn.setTextColor(Color.parseColor(dm("#1E3A8A")));
        testEnterBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        testEnterBtn.setTypeface(Typeface.DEFAULT_BOLD);
        testEnterBtn.setGravity(Gravity.CENTER);
        testEnterBtn.setBackground(roundedCard(dm("#DBEAFE"), 11));
        testEnterBtn.setPadding(dp(10), dp(11), dp(10), dp(11));
        testEnterBtn.setOnClickListener(v -> {
            soundController.playEnterKeyClick();
            if (prefs.isVibrationEnabled()) {
                SoundController.triggerHaptic(MainActivity.this, prefs, false);
            }
            v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(60)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(90).start())
                    .start();
        });

        LinearLayout.LayoutParams tapLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
        tapLp.rightMargin = dp(8);
        testPadRow.addView(testTapBtn, tapLp);
        testPadRow.addView(testEnterBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        vibGroup.addView(testPadRow);

        root.addView(vibGroup);
        vibCardRef[0] = vibCard;
        setVibrationSliderEnabled(vibCard, prefs.isVibrationEnabled());

        // Each tone list folds into a card showing the current tone; tap it to choose and preview.
        final int[] soundOrder = {11, 12, 13, 14, 15, 16, 10, 0, 1, 2, 3, 4, 5};
        String[] keySoundOptions = new String[soundOrder.length];
        int keySel = 0;
        for (int i = 0; i < soundOrder.length; i++) {
            keySoundOptions[i] = SoundController.getProfileDisplayName(soundOrder[i]);
            if (soundOrder[i] == prefs.getSoundProfile()) keySel = i;
        }
        final TextView keyValue = new TextView(this);
        keyValue.setText(keySoundOptions[keySel]);
        final String[] keyNames = keySoundOptions;
        LinearLayout keyCard = createToneListCard();
        keyCard.addView(createExclusiveRadioList(keySoundOptions, keySel, idx -> {
            prefs.setSoundProfile(soundOrder[idx]);
            keyValue.setText(keyNames[idx]);
            soundController.playKeyClick();
        }, true));
        View gap = new View(this);
        gap.setLayoutParams(new LinearLayout.LayoutParams(1, dp(6)));
        root.addView(gap);
        addFoldSectionWithValue(root, tr("نغمة الكتابة", "Typing tone"), keyValue, keyCard);

        final int[] swipeSoundOrder = {10, 0, 1, 4, 7, 8, 9, 5};
        String[] swipeSoundOptions = new String[swipeSoundOrder.length];
        int swSel = 0;
        for (int i = 0; i < swipeSoundOrder.length; i++) {
            swipeSoundOptions[i] = SoundController.getSwipeProfileDisplayName(swipeSoundOrder[i]);
            if (swipeSoundOrder[i] == prefs.getSwipeSoundProfile()) swSel = i;
        }
        final TextView swValue = new TextView(this);
        swValue.setText(swipeSoundOptions[swSel]);
        final String[] swNames = swipeSoundOptions;
        LinearLayout swCard = createToneListCard();
        swCard.addView(createExclusiveRadioList(swipeSoundOptions, swSel, idx -> {
            prefs.setSwipeSoundProfile(swipeSoundOrder[idx]);
            swValue.setText(swNames[idx]);
            soundController.playSwipeUpSound();
        }, true));
        addFoldSectionWithValue(root, tr("نغمة السحب والمسح", "Swipe/delete tone"), swValue, swCard);
    }

    /** The white card a tone list sits in when its fold card is open, with the preview hint. */
    private LinearLayout createToneListCard() {
        LinearLayout card = createGroupedWhiteCard();
        card.setPadding(dp(16), dp(12), dp(16), dp(10));
        TextView hint = new TextView(this);
        hint.setText(tr("اضغط أي نغمة للتجربة", "Tap a tone to preview it"));
        hint.setTextColor(Color.parseColor(dm("#6B7280")));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hint.setPadding(0, 0, 0, dp(6));
        card.addView(hint);
        return card;
    }

    private void openClipboardScreen() {
        LinearLayout root = createSubScreenTemplate(tr("الحافظة الذكية (Clipboard)", "Smart clipboard"));

        if (BuildConfig.OTP_FEATURES_ENABLED) {
            // Screenshot-to-clipboard needs photos/storage permission, which
            // the bkey (lite) build intentionally doesn't request -- so this
            // one stays Plus-only.
            root.addView(createSwitchTile(
                    tr("حفظ آخر لقطة شاشة في الحافظة", "Save last screenshot to clipboard"),
                    tr("كل لقطة جديدة تحل محل السابقة", "Each new screenshot replaces the last one"),
                    prefs.isScreenshotClipEnabled(),
                    checked -> {
                        prefs.setScreenshotClipEnabled(checked);
                        if (!checked) {
                            ScreenshotClip.clear(this);
                            if (ScreenshotClip.hasPermission(this)) {
                                // Same as notification access: only the user can take photos
                                // access away, from the app's page in Android settings.
                                try {
                                    prefs.setPendingAccessOffCheck("photos");
                                    startActivity(new android.content.Intent(
                                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            android.net.Uri.fromParts("package", getPackageName(), null)));
                                } catch (Exception e) {
                                    prefs.takePendingAccessOffCheck();
                                    AppLogger.log("MainActivity", "openClipboardScreen() photos off", e);
                                }
                            }
                        } else if (!ScreenshotClip.hasPermission(this)) {
                            requestPermissions(new String[]{ScreenshotClip.neededPermission()}, 77);
                        }
                    }
            ));
        }

        // The copied-text suggestion chip only reads the system clipboard
        // (ClipboardManager), which needs no special permission -- so unlike
        // the screenshot one above, it's available in bkey too.
        root.addView(createSwitchTile(
                tr("إظهار آخر نص منسوخ في الاقتراحات", "Show last copied text in suggestions"),
                tr("يظهر في منتصف الاقتراحات لمدة دقيقة",
                        "Shows in the middle suggestion for a minute"),
                prefs.isClipChipEnabled(),
                checked -> prefs.setClipChipEnabled(checked)
        ));

        // The call and mail buttons share one card.
        View callTile = createSwitchTile(
                tr("زر الاتصال للأرقام المنسوخة", "Call button for copied numbers"),
                tr("يفتح الاتصال والرقم مكتوب فيه", "Opens the dialer with the number filled in"),
                prefs.isClipPhoneButtonEnabled(),
                checked -> prefs.setClipPhoneButtonEnabled(checked)
        );
        View mailTile = createSwitchTile(
                tr("زر البريد للإيميلات المنسوخة", "Mail button for copied emails"),
                tr("يفتح رسالة جديدة لهذا البريد", "Opens a new message to that email"),
                prefs.isClipMailButtonEnabled(),
                checked -> prefs.setClipMailButtonEnabled(checked)
        );
        int headerAt = root.getChildCount();
        addGroup(root, "", callTile, mailTile);
        root.removeViewAt(headerAt); // no blue title, just the shared card

        root.addView(createClipRetentionTile());

    }

    private void openShortcutsScreen() {
        LinearLayout root = createSubScreenTemplate(tr("اختصارات الكلمات", "Word shortcuts"));

        root.addView(createSwitchTile(
                tr("توسيع الاختصار تلقائياً فور ضغط المسافة", "Auto-expand shortcut on space"),
                tr("المسافة تحوّل الاختصار لعبارته", "Space expands a shortcut to its phrase"),
                prefs.isAutoExpandShortcuts(),
                checked -> prefs.setAutoExpandShortcuts(checked)
        ));

        LinearLayout card = createGroupedWhiteCard();
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        final int tealA = Color.parseColor("#14B8A6"), tealB = Color.parseColor("#0F766E");
        EditText[] o1 = new EditText[1], o2 = new EditText[1];
        card.addView(createFieldPill(ModernIconView.ICON_BOLT,
                tr("الاختصار (مثال: سع)", "Shortcut (e.g. omw)"), tealA, o1));
        final EditText shortInput = o1[0];
        LinearLayout phrasePill = createFieldPill(ModernIconView.ICON_MESSAGE_TEXT,
                tr("العبارة الكاملة (مثال: السلام عليكم ورحمة الله وبركاته)", "Full phrase (e.g. on my way)"), tealA, o2);
        LinearLayout.LayoutParams lpPh = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpPh.topMargin = dp(8);
        phrasePill.setLayoutParams(lpPh);
        card.addView(phrasePill);
        final EditText phraseInput = o2[0];

        final LinearLayout scListMount = new LinearLayout(this);
        scListMount.setOrientation(LinearLayout.VERTICAL);
        scListMount.setPadding(0, dp(12), 0, 0);

        card.addView(createGradientButton(ModernIconView.ICON_BOLT,
                tr("حفظ الاختصار", "Save shortcut"), tealA, tealB, v -> {
            String k = shortInput.getText().toString().trim();
            String val = phraseInput.getText().toString().trim();
            if (!k.isEmpty() && !val.isEmpty()) {
                prefs.addShortcut(k, val);
                shortInput.setText("");
                phraseInput.setText("");
                populateShortcutsList(scListMount);
                Object t = scListMount.getTag();
                if (t instanceof Runnable[]) ((Runnable[]) t)[0].run();
            }
        }));
        populateShortcutsList(scListMount);
        card.addView(scListMount);
        root.addView(card);

        // Ready-made shortcuts: nothing is active until the user adds one. None of them is a word
        // in any of the keyboard's dictionaries, so they never fire during normal typing.
        final LinearLayout readyCard = createGroupedWhiteCard();
        readyCard.setPadding(dp(16), dp(14), dp(16), dp(10));
        final Runnable[] fillReady = new Runnable[1];
        fillReady[0] = () -> {
            readyCard.removeAllViews();
            TextView title = new TextView(this);
            title.setText(tr("اختصارات جاهزة", "Ready-made shortcuts"));
            title.setTextColor(Color.parseColor(dm("#1F2937")));
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            readyCard.addView(title);
            TextView note = new TextView(this);
            note.setText(tr("غير مفعّلة حتى تضيفها، وما تعارض الكتابة العادية.",
                    "Off until added; they never block normal typing."));
            note.setTextColor(Color.parseColor(dm("#6B7280")));
            note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            note.setPadding(0, dp(4), 0, dp(8));
            readyCard.addView(note);
            String[][] items = {
                    {"ltt", KeyboardPreferences.TOKEN_TIME, tr("الوقت الحالي", "Current time")},
                    {"ldd", KeyboardPreferences.TOKEN_DATE, tr("تاريخ اليوم", "Today's date")},
                    {"ldt", KeyboardPreferences.TOKEN_DATETIME, tr("التاريخ والوقت", "Date and time")},
                    {"emm", null, tr("إيميلك", "Your email")},
                    {"phh", null, tr("رقم جوالك", "Your phone number")},
            };
            Map<String, String> existing = prefs.getShortcuts();
            for (String[] it : items) {
                final String key = it[0], token = it[1];
                final boolean added = existing.containsKey(key);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(6), 0, dp(6));
                TextView label = new TextView(this);
                SpannableStringBuilder sb = new SpannableStringBuilder();
                SpannableString keySpan = new SpannableString(key);
                keySpan.setSpan(new ForegroundColorSpan(Color.parseColor(dm("#6B7280"))), 0, key.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(keySpan).append("   ").append(it[2]);
                label.setText(sb);
                label.setTextColor(Color.parseColor(dm("#1F2937")));
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                label.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(label);
                TextView btn = new TextView(this);
                btn.setText(added ? tr("مضاف", "Added") : tr("إضافة", "Add"));
                btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                btn.setTypeface(Typeface.DEFAULT_BOLD);
                btn.setTextColor(added ? Color.parseColor(dm("#7D8492")) : tealB);
                btn.setPadding(dp(14), dp(6), dp(14), dp(6));
                btn.setBackground(borderedBox(dm("#EDF0F5"), dm("#D2D9E3"), 16));
                if (!added) {
                    btn.setOnClickListener(v -> {
                        if (token != null) {
                            prefs.addShortcut(key, token);
                            populateShortcutsList(scListMount);
                            fillReady[0].run();
                        } else {
                            // Email and phone are the user's own: fill the form, they type the rest.
                            shortInput.setText(key);
                            phraseInput.setText("");
                            phraseInput.requestFocus();
                            showCoolToast("emm".equals(key)
                                    ? tr("اكتب إيميلك ثم اضغط حفظ الاختصار", "Type your email, then tap Save shortcut")
                                    : tr("اكتب رقم جوالك ثم اضغط حفظ الاختصار", "Type your phone number, then tap Save shortcut"), false);
                        }
                    });
                }
                row.addView(btn);
                readyCard.addView(row);
            }
        };
        fillReady[0].run();
        root.addView(readyCard);
        scListMount.setTag(fillReady);
    }

    private String shortcutPhraseLabel(String phrase) {
        if (KeyboardPreferences.TOKEN_TIME.equals(phrase)) return tr("الوقت الحالي", "Current time");
        if (KeyboardPreferences.TOKEN_DATE.equals(phrase)) return tr("تاريخ اليوم", "Today's date");
        if (KeyboardPreferences.TOKEN_DATETIME.equals(phrase)) return tr("التاريخ والوقت", "Date and time");
        return phrase;
    }

    private void populateShortcutsList(final LinearLayout container) {
        container.removeAllViews();
        for (final Map.Entry<String, String> e : prefs.getShortcuts().entrySet()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(borderedBox(dm("#EDF0F5"), dm("#D2D9E3"), 10));
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(6);
            row.setLayoutParams(lp);

            TextView tv = new TextView(this);
            SpannableString shortcutSpan = new SpannableString(e.getKey());
            shortcutSpan.setSpan(new ForegroundColorSpan(Color.parseColor(dm("#6B7280"))),
                    0, shortcutSpan.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            SpannableStringBuilder rowText = new SpannableStringBuilder();
            rowText.append(shortcutSpan);
            rowText.append("   ");
            rowText.append(shortcutPhraseLabel(e.getValue()));
            tv.setText(rowText);
            tv.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            tv.setTextColor(Color.parseColor(dm("#1F2937")));
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ModernIconView del = new ModernIconView(this, ModernIconView.ICON_TRASH,
                    Color.parseColor(dm("#7D8492")), Color.TRANSPARENT);
            del.setStyle(0.85f, 1.5f);
            LinearLayout.LayoutParams lpDel = new LinearLayout.LayoutParams(dp(20), dp(20));
            lpDel.leftMargin = dp(16);
            del.setLayoutParams(lpDel);
            del.setOnClickListener(v -> {
                prefs.removeShortcut(e.getKey());
                populateShortcutsList(container);
                // A removed ready-made shortcut can be added again from its card.
                Object t = container.getTag();
                if (t instanceof Runnable[]) ((Runnable[]) t)[0].run();
            });

            row.addView(tv);
            row.addView(del);
            container.addView(row);
        }
    }

    // ── Advanced settings screen ─────────────────────────────────────────────

    private void openAdvancedSettingsScreen() {
        final LinearLayout root = createSubScreenTemplate(tr("إعدادات متقدمة", "Advanced settings"));

        // Enhance topBar with Back arrow on start and Reset (↺) button on end.
        if (root.getChildCount() > 0 && root.getChildAt(0) instanceof LinearLayout) {
            LinearLayout topBar = (LinearLayout) root.getChildAt(0);
            ModernIconView backBtn = new ModernIconView(this, ModernIconView.ICON_BACK_ARROW,
                    Color.parseColor(dm("#111827")), Color.TRANSPARENT);
            backBtn.setStyle(0.95f, 2.0f);
            LinearLayout.LayoutParams lpBack = new LinearLayout.LayoutParams(dp(36), dp(36));
            backBtn.setLayoutParams(lpBack);
            backBtn.setOnClickListener(v -> showHomeGboardSettingsMenu());
            topBar.addView(backBtn, 0);

            TextView resetBtn = new TextView(this);
            resetBtn.setText("↺");
            resetBtn.setTextColor(Color.parseColor(dm("#111827")));
            resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
            resetBtn.setGravity(Gravity.CENTER);
            resetBtn.setBackground(roundedCard(dm("#E5E7EB"), 18));
            resetBtn.setContentDescription(tr("إعادة تعيين الإعدادات المتقدمة", "Reset advanced settings"));
            LinearLayout.LayoutParams lpReset = new LinearLayout.LayoutParams(dp(38), dp(38));
            resetBtn.setLayoutParams(lpReset);
            resetBtn.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                    .setTitle(tr("إعادة تعيين الإعدادات المتقدمة؟", "Reset advanced settings?"))
                    .setMessage(tr("سيتم استعادة جميع الإعدادات المتقدمة إلى قيمها الافتراضية.",
                            "Restore all Advanced settings to their default values?"))
                    .setPositiveButton(tr("إعادة تعيين", "Reset"), (d, w) -> {
                        prefs.resetAdvancedSettings();
                        fillAdvancedSettingsContent(root);
                        Toast.makeText(this, tr("تمت استعادة الإعدادات الافتراضية", "Advanced settings reset"), Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton(tr("إلغاء", "Cancel"), null)
                    .show());
            topBar.addView(resetBtn);
        }

        fillAdvancedSettingsContent(root);
    }

    private void fillAdvancedSettingsContent(final LinearLayout root) {
        while (root.getChildCount() > 1) {
            root.removeViewAt(root.getChildCount() - 1);
        }

        TextView featuresHdr = sectionHeader(tr("الميزات", "Features"));
        LinearLayout.LayoutParams lpHdr = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpHdr.bottomMargin = dp(8);
        lpHdr.setMarginStart(dp(6));
        featuresHdr.setLayoutParams(lpHdr);
        root.addView(featuresHdr);

        LinearLayout featuresCard = createGroupedWhiteCard();
        boolean advVoiceEnabled = prefs.isAdvancedVoiceTypingEnabled();

        final LinearLayout[] verbatimRowHolder = new LinearLayout[1];
        final ModernToggleSwitch[] verbatimSwitchHolder = new ModernToggleSwitch[1];

        featuresCard.addView(createAdvancedToggleRow(
                tr("تفعيل الإملاء الصوتي المتقدم", "Enable Advanced Voice Typing"),
                tr("تفعيل التحويل السريع من الصوت إلى نص على الجهاز مع الترقيم التلقائي.",
                        "Activate fast on-device speech-to-text with automatic punctuation."),
                advVoiceEnabled,
                true,
                true,
                null,
                checked -> {
                    prefs.setAdvancedVoiceTypingEnabled(checked);
                    if (verbatimRowHolder[0] != null) verbatimRowHolder[0].setAlpha(checked ? 1f : 0.45f);
                    if (verbatimSwitchHolder[0] != null) verbatimSwitchHolder[0].setEnabled(checked);
                }
        ));

        verbatimRowHolder[0] = createAdvancedToggleRow(
                tr("إملاء حرفي بدون تعديل", "Verbatim dictation"),
                tr("الاحتفاظ بالكلمات الحشوية مثل (um, uh) والتكرار كما نُطقت تماماً.",
                        "Keep spoken filler words (um, uh, hmm) and repeated words exactly as dictated."),
                prefs.isVoiceVerbatimEnabled(),
                advVoiceEnabled,
                true,
                verbatimSwitchHolder,
                prefs::setVoiceVerbatimEnabled
        );
        featuresCard.addView(verbatimRowHolder[0]);

        featuresCard.addView(createAdvancedToggleRow(
                tr("الأزرار الدائرية", "Rounded Keys"),
                tr("تفعيل شكل الأزرار الدائرية التعبيرية Material 3 (Belka).",
                        "Enable Material 3 Expressive rounded (Belka) key style."),
                prefs.isRoundedKeysBelkaEnabled(),
                true,
                true,
                null,
                prefs::setRoundedKeysBelkaEnabled
        ));

        featuresCard.addView(createAdvancedToggleRow(
                tr("الإيموجي الأكثر استخداماً", "Frequently used emojis"),
                tr("إظهار الإيموجي الأكثر استخداماً بدلاً من المستخدمة حديثاً في درج الإيموجي",
                        "Show frequently used emojis instead of recently used emojis in the emoji drawer"),
                prefs.isFrequentlyUsedEmojisEnabled(),
                true,
                true,
                null,
                prefs::setFrequentlyUsedEmojisEnabled
        ));

        featuresCard.addView(createAdvancedToggleRow(
                tr("أزرار ذكية حسب التطبيق", "App-Aware Smart Keys"),
                tr("إظهار اختصارات الروابط والبريد والبرمجة تلقائياً حسب الحقل المفتوح.",
                        "Automatically adapt quick chips for URL bars (.com, /), Email (@gmail.com), and Code/Terminal ({ }, =>)."),
                prefs.isAppAwareSmartKeysEnabled(),
                true,
                true,
                null,
                prefs::setAppAwareSmartKeysEnabled
        ));

        featuresCard.addView(createAdvancedToggleRow(
                tr("شريط الإيموجي السريع", "Quick emoji strip"),
                tr("إظهار صف أفقي سريع للإيموجي فوق شريط الاقتراحات",
                        "Show a quick horizontal emoji row above the suggestion strip"),
                prefs.isQuickEmojiStripEnabled(),
                true,
                false,
                null,
                prefs::setQuickEmojiStripEnabled
        ));

        root.addView(featuresCard);
    }

    private LinearLayout createAdvancedToggleRow(String title, String subtitle, boolean checked,
                                                 boolean enabled, boolean showDivider,
                                                 ModernToggleSwitch[] outSwitch,
                                                 final ModernToggleSwitch.OnToggleListener listener) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        styleOptionTitle(titleTv);
        textCol.addView(titleTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subTv = new TextView(this);
            subTv.setText(subtitle);
            styleOptionSummary(subTv);
            subTv.setMaxLines(3);
            textCol.addView(subTv);
        }

        ModernToggleSwitch sw = new ModernToggleSwitch(this);
        sw.setColors(
                Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#D1D5DB")),
                Color.parseColor(dm("#2563EB")), Color.parseColor(dm("#9CA3AF")));
        sw.setChecked(checked);
        sw.setEnabled(enabled);
        sw.setOnToggleListener(listener::onToggle);
        LinearLayout.LayoutParams lpSw = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpSw.setMarginStart(dp(20));
        sw.setLayoutParams(lpSw);
        if (outSwitch != null && outSwitch.length > 0) outSwitch[0] = sw;

        row.addView(textCol);
        row.addView(sw);
        wrap.addView(row);

        if (showDivider) {
            View div = new View(this);
            div.setBackgroundColor(Color.parseColor(dm("#E5E7EB")));
            LinearLayout.LayoutParams lpDiv = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
            lpDiv.setMarginStart(dp(16));
            lpDiv.setMarginEnd(dp(16));
            wrap.addView(div, lpDiv);
        }

        if (!enabled) wrap.setAlpha(0.45f);
        return wrap;
    }
}
