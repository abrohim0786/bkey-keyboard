package com.bbgboard.keyboard;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class BkeyBatch2Test {

    @Test
    public void scheduleNightHandlesOvernightAndSameDayRanges() {
        int startOvernight = 19 * 60; // 19:00
        int endOvernight = 7 * 60;    // 07:00
        assertTrue(KeyboardPreferences.isScheduleNight(19 * 60, startOvernight, endOvernight));
        assertTrue(KeyboardPreferences.isScheduleNight(23 * 60 + 59, startOvernight, endOvernight));
        assertTrue(KeyboardPreferences.isScheduleNight(0, startOvernight, endOvernight));
        assertTrue(KeyboardPreferences.isScheduleNight(6 * 60 + 59, startOvernight, endOvernight));
        assertFalse(KeyboardPreferences.isScheduleNight(7 * 60, startOvernight, endOvernight));
        assertFalse(KeyboardPreferences.isScheduleNight(12 * 60, startOvernight, endOvernight));
        assertFalse(KeyboardPreferences.isScheduleNight(18 * 60 + 59, startOvernight, endOvernight));

        int startDay = 13 * 60;
        int endDay = 17 * 60;
        assertTrue(KeyboardPreferences.isScheduleNight(13 * 60, startDay, endDay));
        assertTrue(KeyboardPreferences.isScheduleNight(15 * 60, startDay, endDay));
        assertFalse(KeyboardPreferences.isScheduleNight(17 * 60, startDay, endDay));
        assertFalse(KeyboardPreferences.isScheduleNight(12 * 60 + 59, startDay, endDay));

        assertFalse(KeyboardPreferences.isScheduleNight(12 * 60, 12 * 60, 12 * 60));
    }

    @Test
    public void kaomojiPanelProvidesCompleteOfflineCategoriesAndSymbols() {
        assertEquals(6, BkeyKaomojiPanel.CATEGORY_NAMES_EN.length);
        assertEquals(6, BkeyKaomojiPanel.CATEGORY_NAMES_AR.length);

        String[][] cats = BkeyKaomojiPanel.allCategories();
        assertEquals(5, cats.length);
        for (String[] cat : cats) {
            assertNotNull(cat);
            assertTrue(cat.length >= 12);
            for (String item : cat) {
                assertNotNull(item);
                assertFalse(item.trim().isEmpty());
            }
        }

        List<String> funny = Arrays.asList(BkeyKaomojiPanel.FUNNY_SHRUG);
        assertTrue(funny.contains("¯\\_(ツ)_/¯"));

        List<String> dividers = Arrays.asList(BkeyKaomojiPanel.DIVIDERS);
        assertTrue(dividers.contains("✦ ─────── ✦"));

        List<String> symbols = Arrays.asList(BkeyKaomojiPanel.ARROWS_SYMBOLS);
        assertTrue(symbols.contains("₹"));
        assertTrue(symbols.contains("৳"));
        assertTrue(symbols.contains("∞"));
        assertTrue(symbols.contains("→"));
    }

    @Test
    public void mechanicalSoundProfilesHaveDistinctNames() {
        int[] ids = {
                KeyboardPreferences.SOUND_PROFILE_CREAMY_THOCK,
                KeyboardPreferences.SOUND_PROFILE_BLUE_CLICKY,
                KeyboardPreferences.SOUND_PROFILE_SILENT_TACTILE,
                KeyboardPreferences.SOUND_PROFILE_TYPEWRITER
        };
        Set<String> names = new HashSet<>();
        for (int id : ids) {
            String name = SoundController.getProfileDisplayName(id);
            assertNotNull(name);
            assertFalse(name.trim().isEmpty());
            names.add(name);
        }
        assertEquals(4, names.size());
    }
}
