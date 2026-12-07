package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.inputmethod.InputConnection;

import java.io.FileInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;

import org.junit.BeforeClass;
import org.junit.Test;

public class HindiComposerTest {

    /** What the app's field holds: committed text plus the composing word. */
    private static final class Field2 {
        final StringBuilder committed = new StringBuilder();
        String composing = "";
        String text() { return committed + composing; }
    }

    private static InputConnection fake(Field2 f) {
        return (InputConnection) Proxy.newProxyInstance(InputConnection.class.getClassLoader(),
                new Class<?>[]{InputConnection.class}, (p, m, a) -> {
                    switch (m.getName()) {
                        case "setComposingText": f.composing = a[0].toString(); return true;
                        case "finishComposingText": f.committed.append(f.composing); f.composing = ""; return true;
                        default: return m.getReturnType() == boolean.class ? Boolean.TRUE : null;
                    }
                });
    }

    @BeforeClass
    public static void load() throws Exception {
        try (FileInputStream in = new FileInputStream("src/main/assets/dict_hi.txt")) {
            HindiTransliterator t = HindiTransliterator.fromStream(in);
            Field inst = HindiTransliterator.class.getDeclaredField("instance");
            inst.setAccessible(true);
            inst.set(null, t);
        }
    }

    private static void type(HindiComposer c, String s) {
        for (char ch : s.toCharArray()) assertTrue(c.handleCharacter(String.valueOf(ch)));
    }

    @Test
    public void typingShowsHindiAndBackspaceEditsTheLetters() {
        Field2 f = new Field2();
        InputConnection ic = fake(f);
        HindiComposer c = new HindiComposer(() -> ic);
        type(c, "kaise");
        assertEquals("कैसे", f.text());
        List<String> bar = c.barSuggestions();
        assertEquals("kaise", bar.get(0));
        assertEquals("कैसे", bar.get(1));
        assertTrue(c.handleBackspace());   // "kais"
        assertTrue(c.isComposing());
        type(c, "e");
        c.finish();
        assertEquals("कैसे", f.text());
        assertFalse(c.isComposing());
    }

    @Test
    public void aSuggestionReplacesTheWord() {
        Field2 f = new Field2();
        InputConnection ic = fake(f);
        HindiComposer c = new HindiComposer(() -> ic);
        type(c, "hai");
        c.commit("hai");                   // keep the English letters
        assertEquals("hai", f.text());
        type(c, "hain");
        c.commit(c.barSuggestions().get(1));
        assertEquals("haiहैं", f.text());
    }

    @Test
    public void onlyEnglishLettersAreTaken() {
        Field2 f = new Field2();
        InputConnection ic = fake(f);
        HindiComposer c = new HindiComposer(() -> ic);
        assertFalse(c.handleCharacter(" "));
        assertFalse(c.handleCharacter("5"));
        assertFalse(c.handleCharacter("."));
        assertFalse(c.isComposing());
    }
}
