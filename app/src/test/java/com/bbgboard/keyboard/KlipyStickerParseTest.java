package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** KLIPY's sticker answers: an animated preview, and each file the sticker can be sent as. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class KlipyStickerParseTest {

    @Test
    public void readsPreviewAndSendFiles() {
        String json = "{\"result\":true,\"data\":{\"data\":["
                + "{\"file\":{\"sm\":{\"gif\":{\"url\":\"sm.gif\"},\"webp\":{\"url\":\"sm.webp\"}},"
                + "\"md\":{\"gif\":{\"url\":\"md.gif\"},\"webp\":{\"url\":\"md.webp\"},\"png\":{\"url\":\"md.png\"}}}},"
                + "{\"file\":{\"hd\":{\"gif\":{\"url\":\"hd.gif\"}}}},"
                + "{\"file\":{}}]}}";
        List<KlipyClient.StickerResult> r = KlipyClient.parseStickers(json);
        assertEquals(2, r.size());
        assertEquals("sm.gif", r.get(0).previewUrl);
        assertEquals("md.webp", r.get(0).webpUrl);
        assertEquals("md.png", r.get(0).pngUrl);
        assertEquals("md.gif", r.get(0).gifUrl);
        assertEquals("hd.gif", r.get(1).gifUrl);
        assertNull(r.get(1).webpUrl);
    }

    @Test
    public void failedAnswerGivesNothing() {
        assertEquals(0, KlipyClient.parseStickers("{\"result\":false}").size());
    }
}
