package com.bbgboard.keyboard;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class BkeyUnicodeFontsTest {

    @Test
    public void normalStyleReturnsOriginalString() {
        String sample = "Hello BKey 123! 😊 नमस्ते বাংলা";
        assertEquals(sample, BkeyUnicodeFonts.transform(sample, BkeyUnicodeFonts.STYLE_NORMAL));
    }

    @Test
    public void boldItalicAndScriptTransformAsciiLettersCleanly() {
        assertEquals("𝐇𝐞𝐥𝐥𝐨", BkeyUnicodeFonts.transform("Hello", BkeyUnicodeFonts.STYLE_BOLD));
        // 'h' in Mathematical Italic uses U+210E
        assertEquals("ℎ𝑖", BkeyUnicodeFonts.transform("hi", BkeyUnicodeFonts.STYLE_ITALIC));
        assertEquals("𝑯𝒆𝒍𝒍𝒐", BkeyUnicodeFonts.transform("Hello", BkeyUnicodeFonts.STYLE_BOLD_ITALIC));
        assertEquals("𝓢𝓬𝓻𝓲𝓹𝓽", BkeyUnicodeFonts.transform("Script", BkeyUnicodeFonts.STYLE_SCRIPT));
        assertEquals("𝙼𝚘𝚗𝚘", BkeyUnicodeFonts.transform("Mono", BkeyUnicodeFonts.STYLE_MONOSPACE));
        assertEquals("Ⓑⓤⓑⓑⓛⓔ", BkeyUnicodeFonts.transform("Bubble", BkeyUnicodeFonts.STYLE_BUBBLE));
        assertEquals("Sᴍᴀʟʟ Cᴀᴘ\uA731", BkeyUnicodeFonts.transform("Small Caps", BkeyUnicodeFonts.STYLE_SMALL_CAPS));
    }

    @Test
    public void doubleStruckHandlesReservedBmpCodepoints() {
        String out = BkeyUnicodeFonts.transform("CHNPQRZ", BkeyUnicodeFonts.STYLE_DOUBLE_STRUCK);
        assertEquals("ℂℍℕℙℚℝℤ", out);
        String fullAz = BkeyUnicodeFonts.transform("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz",
                BkeyUnicodeFonts.STYLE_DOUBLE_STRUCK);
        assertNotEquals("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz", fullAz);
    }

    @Test
    public void leavesDigitsEmojisPunctuationAndNonLatinUntouched() {
        String mixed = "2026 🚀 @user #tag! हिंदी বাংলা العربية кириллица";
        for (int style = 0; style < BkeyUnicodeFonts.STYLE_COUNT; style++) {
            String out = BkeyUnicodeFonts.transform(mixed, style);
            assertTrue(out.startsWith("2026 🚀 @"));
            assertTrue(out.contains("हिंदी বাংলা العربية кириллица"));
            assertTrue(out.contains("#"));
            assertTrue(out.contains("!"));
        }
    }
}
