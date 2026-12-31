package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

/** "Clear all learned words" asks first: Cancel keeps every word. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ClearLearnedAsksTest {

    private static TextView find(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return (TextView) v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                TextView t = find(((ViewGroup) v).getChildAt(i), text);
                if (t != null) return t;
            }
        }
        return null;
    }

    private static AlertDialog tapClear(MainActivity a) {
        TextView label = find(a.getWindow().getDecorView(), "Clear all learned words");
        assertNotNull(label);
        ((View) label.getParent()).performClick();
        return ShadowAlertDialog.getLatestAlertDialog();
    }

    @Test
    public void cancelKeepsTheWordsAndClearRemovesThem() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().get();
        Field f = MainActivity.class.getDeclaredField("predictionEngine");
        f.setAccessible(true);
        PredictionEngine engine = (PredictionEngine) f.get(a);
        for (int i = 0; i < 2; i++) engine.learnWordAndTransition("firstwordx", "", "", false, true, true);   // twice: sure of it
        engine.flushPendingSaveBlocking();
        int before = engine.getLearnedWordCount();
        assertTrue(before > 0);
        Method open = MainActivity.class.getDeclaredMethod("openLearnedWordsScreen");
        open.setAccessible(true);
        open.invoke(a);

        tapClear(a).getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(before, engine.getLearnedWordCount());

        tapClear(a).getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(0, engine.getLearnedWordCount());
    }
}
