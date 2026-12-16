package com.bbgboard.keyboard;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for 100+ language Translate catalog and 3-mode Swipe Down constants.
 */
public class TranslateAndGesturesTest {

    @Test
    public void translateCatalogSupportsAutoDetectAndOver100Languages() {
        assertEquals(BkeyTranslateHelper.LANG_CODES.length, BkeyTranslateHelper.LANG_LABELS.length);
        assertTrue("Expected at least 100 languages", BkeyTranslateHelper.LANG_CODES.length >= 100);
        assertEquals("auto", BkeyTranslateHelper.LANG_CODES[0]);
        assertEquals("Auto Detect", BkeyTranslateHelper.labelFor("auto"));
        assertEquals("English", BkeyTranslateHelper.labelFor("en"));
        assertEquals("Punjabi", BkeyTranslateHelper.labelFor("pa"));
        assertEquals("Malayalam", BkeyTranslateHelper.labelFor("ml"));
        assertEquals("Chinese (Simplified)", BkeyTranslateHelper.labelFor("zh-CN"));
        assertEquals("en", BkeyTranslateHelper.normalizeTargetCode("auto"));
        assertEquals("bn", BkeyTranslateHelper.normalizeTargetCode("bn"));

        Set<String> uniqueCodes = new HashSet<>();
        for (String code : BkeyTranslateHelper.LANG_CODES) {
            assertTrue("Duplicate language code: " + code, uniqueCodes.add(code));
        }
    }

    @Test
    public void swipeDownModeConstantsMatchSettingsOrder() {
        assertEquals(0, KeyboardPreferences.SWIPE_DOWN_SYMBOLS);
        assertEquals(1, KeyboardPreferences.SWIPE_DOWN_HIDE_KEYBOARD);
        assertEquals(2, KeyboardPreferences.SWIPE_DOWN_COPY_PASTE);
    }
}
