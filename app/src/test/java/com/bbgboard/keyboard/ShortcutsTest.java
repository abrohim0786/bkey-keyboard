package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** A shortcut added, changed or removed is seen at once, also from the settings screen's own copy. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ShortcutsTest {

    @Test
    public void changesAreSeenAtOnce() {
        Context ctx = RuntimeEnvironment.getApplication();
        KeyboardPreferences keyboard = new KeyboardPreferences(ctx), settings = new KeyboardPreferences(ctx);
        assertNull(keyboard.findShortcutExpansion("omw"));
        settings.addShortcut("omw", "on my way");
        assertEquals("on my way", keyboard.findShortcutExpansion("omw"));
        assertEquals("On my way", keyboard.findShortcutExpansion("Omw"));
        settings.addShortcut("omw", "on my way home");
        assertEquals("on my way home", keyboard.findShortcutExpansion("omw"));
        keyboard.getShortcuts().clear();   // a copy: the saved ones stay
        assertEquals(1, keyboard.getShortcuts().size());
        assertEquals("on my way home", keyboard.findShortcutExpansion("omw"));
        settings.removeShortcut("omw");
        assertNull(keyboard.findShortcutExpansion("omw"));
    }
}
