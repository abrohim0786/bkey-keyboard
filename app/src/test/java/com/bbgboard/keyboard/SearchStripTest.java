package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assume.assumeTrue;

import android.view.View;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** The GIFs and stickers shown over the search field while its words are typed (only in the builds with KLIPY). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h843dp-port")
public class SearchStripTest {

    private BlackBerryImeService ime;

    private Object get(String name) throws Exception {
        Field f = BlackBerryImeService.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(ime);
    }

    private void set(String name, Object value) throws Exception {
        Field f = BlackBerryImeService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(ime, value);
    }

    private void call(String name) throws Exception {
        Method m = BlackBerryImeService.class.getDeclaredMethod(name);
        m.setAccessible(true);
        m.invoke(ime);
    }

    private void found(int gifs, int stickers) throws Exception {
        List<KlipyClient.GifResult> g = new ArrayList<>();
        for (int i = 0; i < gifs; i++) g.add(new KlipyClient.GifResult("file:///none/" + i, "file:///none/" + i, 100 + 30 * i, 200));
        List<KlipyClient.StickerResult> s = new ArrayList<>();
        for (int i = 0; i < stickers; i++) s.add(new KlipyClient.StickerResult("file:///none/" + i, null, null, "file:///none/" + i));
        Method m = BlackBerryImeService.class.getDeclaredMethod("fillSearchStrip", List.class, List.class, boolean.class);
        m.setAccessible(true);
        m.invoke(ime, stickers > 0 ? null : g, stickers > 0 ? s : null, stickers > 0);
    }

    private ViewGroup row() throws Exception {
        return (ViewGroup) get("searchStripRow");
    }

    private void open(boolean stickers) throws Exception {
        assumeTrue(BuildConfig.GIF_ENABLED);
        ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
        ime.onCreateInputView();
        ime.onToggleEmoji();
        call(stickers ? "showStickerPanel" : "showGifPanel");
        set("klipyStickerSearchMode", stickers);
        call("applySearchBarMode");
        call("openGifSearchKeyboard");
    }

    @Test
    public void atMostTwentyAreShown() throws Exception {
        for (boolean stickers : new boolean[]{false, true}) {
            open(stickers);
            assertEquals(View.VISIBLE, ((View) get("searchStrip")).getVisibility());
            assertEquals(View.VISIBLE, ((View) get("searchFieldCredit")).getVisibility());
            found(stickers ? 0 : 50, stickers ? 50 : 0);
            assertEquals(20, row().getChildCount());
            found(stickers ? 0 : 3, stickers ? 3 : 0);
            assertEquals(3, row().getChildCount());
        }
    }

    @Test
    public void theLastOnesStayWhileTypingAndEnterOpensThePanel() throws Exception {
        open(false);
        found(5, 0);
        View first = row().getChildAt(0);
        int asked = (Integer) get("searchStripGen");
        for (String c : new String[]{"c", "a", "t"}) ime.onCharacterTyped(c);
        assertEquals("gcat", get("searchStripFor"));
        assertEquals(asked + 3, get("searchStripGen"));      // what the first letters asked for is dropped
        assertEquals(first, row().getChildAt(0));
        ime.onEnterKey();
        assertFalse((Boolean) get("gifSearchFocused"));
        assertEquals("cat", get("gifLastQuery"));             // the panel shows every result
        assertEquals(View.VISIBLE, ((View) get("emojiDrawerView")).getVisibility());
        assertEquals(0, row().getChildCount());               // the pictures over the field are let go
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void theEmojiSearchAndANewStickerHaveNoStrip() throws Exception {
        open(false);
        int withStrip = ((View) get("gifSearchBar")).getLayoutParams().height;
        ime.onEnterKey();
        call("openEmojiSearchKeyboard");
        assertEquals(View.GONE, ((View) get("searchStrip")).getVisibility());
        assertEquals(View.GONE, ((View) get("searchFieldCredit")).getVisibility());
        assertEquals("one height for every search", withStrip, ((View) get("gifSearchBar")).getLayoutParams().height);
    }

    /** On its side a phone gets a lower field, one height for the GIFs, the emojis and a new sticker. */
    @Test
    @Config(qualifiers = "sw411dp-w843dp-h411dp-land")
    public void onItsSideEverySearchIsLowerAndTheSame() throws Exception {
        open(false);
        int gifs = ((View) get("gifSearchBar")).getLayoutParams().height;
        assertEquals(89, Math.round(gifs / ime.getResources().getDisplayMetrics().density));
        ime.onEnterKey();
        call("openEmojiSearchKeyboard");
        assertEquals(gifs, ((View) get("gifSearchBar")).getLayoutParams().height);
        ime.onEnterKey();
        call("openStickerMaker");
        assertEquals(gifs, ((View) get("gifSearchBar")).getLayoutParams().height);
    }
}
