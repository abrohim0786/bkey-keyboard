package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** The key preview: 2dp over the keys beside it and past the row above (or the small one, a little bigger than its key), just above its key, its letter inside and never smaller than on the key. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KeyPreviewTest {

    private static Object get(Object from, String name) throws Exception {
        Field f = from.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(from);
    }

    /** The keyboard in its window, as the service lays it out: space above, the preview over it. */
    private static BlackBerryKeyboardView show(Activity activity, KeyboardPreferences prefs, String lang, int spaceDp) {
        BlackBerryKeyboardView v = new BlackBerryKeyboardView(activity, prefs, new SoundController(activity, prefs));
        v.switchToLanguage(lang);
        int w = activity.getResources().getDisplayMetrics().widthPixels;
        int space = Math.round(spaceDp * activity.getResources().getDisplayMetrics().density);
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST));
        int h = v.getMeasuredHeight();
        FrameLayout frame = new FrameLayout(activity);
        frame.addView(v, new FrameLayout.LayoutParams(w, h, Gravity.BOTTOM));
        frame.addView(v.keyPreviewLayer(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(frame, new FrameLayout.LayoutParams(w, h + space));
        frame.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h + space, View.MeasureSpec.EXACTLY));
        frame.layout(0, 0, w, h + space);
        v.draw(new Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)));
        return v;
    }

    /** The bubble's place on the keyboard. */
    private static RectF bubble(BlackBerryKeyboardView v) throws Exception {
        View p = v.keyPreviewLayer();
        int room = (Integer) get(p, "shadowRoom");
        float left = p.getTranslationX() + room - v.getLeft(), top = p.getTranslationY() + room - v.getTop();
        return new RectF(left, top, left + (Integer) get(p, "bubbleW"), top + (Integer) get(p, "bubbleH"));
    }

    @Test
    public void everyLetterFitsItsPreview() throws Exception {
        everyLetterFits(0);
    }

    @Test
    public void everyLetterFitsTheSmallPreview() throws Exception {
        everyLetterFits(1);
    }

    @SuppressWarnings("unchecked")
    private void everyLetterFits(int previewSize) throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Method preview = BlackBerryKeyboardView.class.getDeclaredMethod("showPreview", BlackBerryKeyboardView.KeyDef.class);
        preview.setAccessible(true);
        Method shape = BlackBerryKeyboardView.class.getDeclaredMethod("neoKeyShape",
                BlackBerryKeyboardView.KeyDef.class, RectF.class);
        shape.setAccessible(true);
        RectF key = new RectF();
        for (float size : new float[]{0.64f, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE, 1.45f})
        for (String lang : KeyboardPreferences.ALL_LANGUAGES) {
            for (float text : new float[]{0.5f, KeyboardPreferences.DEFAULT_KEY_FONT_SCALE, KeyboardPreferences.MAX_KEY_FONT_SCALE}) {
                KeyboardPreferences prefs = new KeyboardPreferences(activity);
                prefs.setEnabledLanguages(Arrays.asList(lang));
                prefs.setBanglaLayout(2);
                prefs.setHindiLayout(1);
                prefs.setKeyFontScale(text);
                prefs.setKeyPreviewSize(previewSize);
                prefs.setKeyboardScale("", size);
                BlackBerryKeyboardView v = show(activity, prefs, lang, 110);
                float keySize = ((Paint) get(v, "mainTextPaint")).getTextSize();
                float dp = activity.getResources().getDisplayMetrics().density;
                List<List<BlackBerryKeyboardView.KeyDef>> rows = (List<List<BlackBerryKeyboardView.KeyDef>>) get(v, "rows");
                for (int r = 0; r < rows.size(); r++) {
                    for (BlackBerryKeyboardView.KeyDef k : rows.get(r)) {
                        if (k.type != BlackBerryKeyboardView.KeyType.CHAR || k.main.trim().isEmpty()) continue;
                        preview.invoke(v, k);
                        String id = lang + " " + k.main + " at " + text + " size " + size;
                        RectF box = bubble(v);
                        shape.invoke(v, k, key);   // the key as drawn
                        assertEquals(id, 6f * dp, key.top - box.bottom, 1.1f);
                        float rowStep = r == 0 ? k.rect.height() : k.rect.top - rows.get(r - 1).get(0).rect.top;
                        boolean small = previewSize == 1;
                        assertEquals(id, small ? key.height() * 1.13f
                                : Math.max(Math.min(key.width(), key.height()) * 1.13f, rowStep - 4f * dp), box.height(), 2.1f);
                        assertEquals(id, small ? key.width() * 1.13f : k.rect.width() * 2f - key.width() + 4f * dp, box.width(), 1.1f);
                        View layer = v.keyPreviewLayer();
                        Paint p = (Paint) get(layer, "textPaint");
                        String label = (String) get(layer, "label");
                        Rect ink = new Rect();
                        p.getTextBounds(label, 0, label.length(), ink);
                        int room = (Integer) get(layer, "shadowRoom");
                        float x = (Float) get(layer, "textX") - room - p.measureText(label) / 2f, y = (Float) get(layer, "textY") - room;
                        RectF letter = new RectF(x + ink.left, y + ink.top, x + ink.right, y + ink.bottom);
                        assertTrue(id + " " + letter + " in " + box, letter.left >= -0.6f && letter.top >= -0.6f
                                && letter.right <= box.width() + 0.6f && letter.bottom <= box.height() + 0.6f);
                        assertTrue(id, p.getTextSize() >= keySize * 0.999f && p.getTextSize() <= keySize * (small ? 1.201f : 1.301f));
                    }
                }
            }
        }
    }

    /** Shown at the touch and gone at the lift, with no layout pass, and never left behind. */
    @Test
    @SuppressWarnings("unchecked")
    public void itComesWithTheTouchAndGoesWithTheLift() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        KeyboardPreferences prefs = new KeyboardPreferences(activity);
        prefs.setKeyPreviewPopupEnabled(true);
        prefs.setEnabledLanguages(Arrays.asList(KeyboardPreferences.LANG_AR));
        BlackBerryKeyboardView v = show(activity, prefs, KeyboardPreferences.LANG_AR, 110);
        View layer = v.keyPreviewLayer();
        List<List<BlackBerryKeyboardView.KeyDef>> rows = (List<List<BlackBerryKeyboardView.KeyDef>>) get(v, "rows");
        for (int r = 0; r < 3; r++) for (BlackBerryKeyboardView.KeyDef k : rows.get(r)) {
            if (k.type != BlackBerryKeyboardView.KeyType.CHAR) continue;
            for (int end : new int[]{MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL}) {
                touch(v, k, MotionEvent.ACTION_DOWN);
                assertEquals(k.main, View.VISIBLE, layer.getVisibility());
                assertFalse(k.main, layer.isLayoutRequested() || ((View) layer.getParent()).isLayoutRequested());
                touch(v, k, end);
                assertEquals(k.main, View.INVISIBLE, layer.getVisibility());
            }
        }
        touch(v, rows.get(1).get(3), MotionEvent.ACTION_DOWN);
        v.dismissFlyingPopup();   // the keyboard closes under the finger
        assertEquals(View.INVISIBLE, layer.getVisibility());
    }

    private static void touch(View v, BlackBerryKeyboardView.KeyDef k, int action) {
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, k.rect.centerX(), k.rect.centerY(), 0);
        v.dispatchTouchEvent(e);
        e.recycle();
    }
}
