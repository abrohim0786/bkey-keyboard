package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Unit tests for VoiceInputController filler/stutter/verbatim formatting,
 * KlipyClient dynamic API key resolution & URL construction,
 * and ClipboardRepository retention/capacity pruning helpers.
 */
public class VoiceAndClipboardTest {

    @Test
    public void voiceTranscriptStripsFillersAndStutters() {
        assertEquals("I want some coffee.",
                VoiceInputController.formatVoiceTranscript("um I I want uh some coffee", true, false));
        assertEquals("Well, okay then.",
                VoiceInputController.formatVoiceTranscript("well, um, erm okay then", true, false));
        assertEquals("The cat is here.",
                VoiceInputController.formatVoiceTranscript("hmm the the the cat is ah here", true, false));
    }

    @Test
    public void voiceTranscriptVerbatimPreservesFillersAndStutters() {
        assertEquals("Um I I want uh some coffee.",
                VoiceInputController.formatVoiceTranscript("um I I want uh some coffee", true, true));
    }

    @Test
    public void voiceTranscriptHandlesQuestionsAndExistingPunctuation() {
        assertEquals("What is your name?",
                VoiceInputController.formatVoiceTranscript("uh what is your name", true, false));
        assertEquals("Kya hua?",
                VoiceInputController.formatVoiceTranscript("um kya hua", true, false));
        assertEquals("Already done!",
                VoiceInputController.formatVoiceTranscript("already done!", true, false));
        assertEquals("I'm on my way.",
                VoiceInputController.formatVoiceTranscript("i'm on my way", true, false));
    }

    @Test
    public void gifClientBuildsKlipyAndWikimediaUrlsWithoutUserKey() {
        String url = KlipyClient.buildTrendingUrl("abc123");
        assertTrue(url.contains("/api/v1/abc123/gifs/trending"));
        assertFalse(url.contains("//gifs/"));

        String searchUrl = KlipyClient.buildSearchUrl("abc123", "happy cat");
        assertTrue(searchUrl.contains("/api/v1/abc123/gifs/search"));
        assertTrue(searchUrl.contains("q=happy+cat"));

        String wikiUrl = KlipyClient.buildWikimediaSearchUrl("cat funny");
        assertTrue(wikiUrl.startsWith("https://commons.wikimedia.org/w/api.php?"));
        assertTrue(wikiUrl.contains("gsrsearch=filetype:bitmap+filemime:image/gif+cat+funny"));
        assertTrue(wikiUrl.contains("iiurlwidth=240"));
        assertEquals(5, KlipyClient.TRENDING_QUERIES.length);
    }

    @Test
    public void clipboardRetentionNeverKeepsExpiredAnd24hPrunesOnlyExpiredUnpinned() {
        long now = 1_000_000_000L;
        long oldTime = now - 30L * 3600L * 1000L;
        long freshTime = now - 2L * 3600L * 1000L;

        List<ClipboardRepository.ClipEntry> neverList = new ArrayList<>();
        neverList.add(new ClipboardRepository.ClipEntry("old unpinned", false, oldTime));
        assertFalse(ClipboardRepository.pruneExpired(neverList, KeyboardPreferences.CLIP_RETENTION_NEVER, now));
        assertEquals(1, neverList.size());

        List<ClipboardRepository.ClipEntry> list = new ArrayList<>();
        list.add(new ClipboardRepository.ClipEntry("old pinned", true, oldTime));
        list.add(new ClipboardRepository.ClipEntry("old unpinned", false, oldTime));
        list.add(new ClipboardRepository.ClipEntry("fresh unpinned", false, freshTime));
        assertTrue(ClipboardRepository.pruneExpired(list, 24, now));
        assertEquals(2, list.size());
        assertEquals("old pinned", list.get(0).text);
        assertEquals("fresh unpinned", list.get(1).text);
    }

    @Test
    public void clipboardTrimTo100NeverEvictsPinnedItems() {
        List<ClipboardRepository.ClipEntry> list = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            list.add(new ClipboardRepository.ClipEntry("pinned-" + i, true, 1000L + i));
        }
        for (int i = 0; i < 120; i++) {
            list.add(new ClipboardRepository.ClipEntry("recent-" + i, false, 2000L + i));
        }
        assertTrue(ClipboardRepository.trimUnpinnedToCap(list, ClipboardRepository.MAX_UNPINNED_ITEMS));
        int pinnedCount = 0;
        int unpinnedCount = 0;
        for (ClipboardRepository.ClipEntry e : list) {
            if (e.pinned) pinnedCount++;
            else unpinnedCount++;
        }
        assertEquals(10, pinnedCount);
        assertEquals(100, unpinnedCount);
        assertEquals("recent-99", list.get(list.size() - 1).text);
    }
}
