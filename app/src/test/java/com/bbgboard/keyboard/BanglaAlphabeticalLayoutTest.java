package com.bbgboard.keyboard;

import android.view.inputmethod.InputConnection;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BanglaAlphabeticalLayoutTest {

    @Test
    public void hasFiveRowsOfTenKeysTotalingFifty() {
        for (boolean afterConsonant : new boolean[]{false, true}) {
            List<List<BlackBerryKeyboardView.KeyDef>> rows = BanglaAlphabeticalLayout.rows(afterConsonant);
            assertEquals("Expected 5 rows", 5, rows.size());
            int total = 0;
            for (List<BlackBerryKeyboardView.KeyDef> row : rows) {
                assertEquals("Expected 10 keys per row", 10, row.size());
                total += row.size();
            }
            assertEquals(50, total);
            BlackBerryKeyboardView.KeyDef last = rows.get(4).get(9);
            assertEquals(BlackBerryKeyboardView.KeyType.BACKSPACE, last.type);
            assertEquals(1.15f, last.weight, 0.001f);
        }
    }

    @Test
    public void vowelModeShowsIndependentVowelsAndRi() {
        List<List<BlackBerryKeyboardView.KeyDef>> rows = BanglaAlphabeticalLayout.rows(false);
        String[] expectedRow1 = {"\u0985", "\u0986", "\u0987", "\u0988", "\u0989",
                "\u098A", "\u098F", "\u0990", "\u0993", "\u0994"};
        for (int i = 0; i < expectedRow1.length; i++) {
            assertEquals(expectedRow1[i], rows.get(0).get(i).main);
        }
        assertEquals("\u098B", rows.get(4).get(7).main); // ঋ
        assertEquals("\u09C3", rows.get(4).get(7).alts.get(0)); // ৃ
        assertEquals("\u09CD\u09AF", rows.get(4).get(6).main); // ্য
        assertEquals("\u09CD", rows.get(4).get(8).main); // ্
    }

    @Test
    public void matraModeSwitchesRow1AndRiToMatras() {
        List<List<BlackBerryKeyboardView.KeyDef>> rows = BanglaAlphabeticalLayout.rows(true);
        String[] expectedRow1 = {"\u0985", "\u09BE", "\u09BF", "\u09C0", "\u09C1",
                "\u09C2", "\u09C7", "\u09C8", "\u09CB", "\u09CC"};
        for (int i = 0; i < expectedRow1.length; i++) {
            assertEquals(expectedRow1[i], rows.get(0).get(i).main);
        }
        assertEquals("\u09CD", rows.get(0).get(0).alts.get(0)); // long-press ্ on অ
        assertEquals("\u0986", rows.get(0).get(1).alts.get(0)); // long-press আ on া
        assertEquals("\u09C3", rows.get(4).get(7).main); // ৃ
        assertEquals("\u098B", rows.get(4).get(7).alts.get(0)); // long-press ঋ on ৃ
    }

    @Test
    public void isBanglaConsonantMatchesConsonantsAndExcludesVowelsAndMarks() {
        assertTrue(BanglaAlphabeticalLayout.isBanglaConsonant('\u0995')); // ক
        assertTrue(BanglaAlphabeticalLayout.isBanglaConsonant('\u09B9')); // হ
        assertTrue(BanglaAlphabeticalLayout.isBanglaConsonant('\u09DC')); // ড়
        assertTrue(BanglaAlphabeticalLayout.isBanglaConsonant('\u09DD')); // ঢ়
        assertTrue(BanglaAlphabeticalLayout.isBanglaConsonant('\u09DF')); // য়

        assertFalse(BanglaAlphabeticalLayout.isBanglaConsonant('\u0985')); // অ
        assertFalse(BanglaAlphabeticalLayout.isBanglaConsonant('\u09BE')); // া
        assertFalse(BanglaAlphabeticalLayout.isBanglaConsonant('\u09CD')); // ্
        assertFalse(BanglaAlphabeticalLayout.isBanglaConsonant('\u09CE')); // ৎ
        assertFalse(BanglaAlphabeticalLayout.isBanglaConsonant(' '));
        assertFalse(BanglaAlphabeticalLayout.isBanglaConsonant('a'));
    }

    @Test
    public void fixedComposerKeepsMultiCharConjunctsInsideComposingWord() {
        AtomicReference<String> composingText = new AtomicReference<>("");
        InputConnection ic = (InputConnection) Proxy.newProxyInstance(
                InputConnection.class.getClassLoader(),
                new Class<?>[]{InputConnection.class},
                (proxy, method, args) -> {
                    if ("setComposingText".equals(method.getName())) {
                        composingText.set(String.valueOf(args[0]));
                        return true;
                    }
                    if ("finishComposingText".equals(method.getName())) {
                        return true;
                    }
                    Class<?> ret = method.getReturnType();
                    if (ret == boolean.class) return false;
                    if (ret == int.class) return 0;
                    return null;
                });
        BanglaComposer composer = new BanglaComposer(() -> ic);
        composer.setFixedLayout(true);

        assertTrue(composer.handleCharacter("\u09AC"));       // ব
        assertTrue(composer.handleCharacter("\u09CD\u09AF")); // ্য
        assertTrue(composer.handleCharacter("\u09AC"));       // ব
        assertTrue(composer.isComposing());
        assertEquals("\u09AC\u09CD\u09AF\u09AC", composingText.get()); // ব্যব
        assertEquals("\u09AC\u09CD\u09AF\u09AC", composer.lastRendered());
        assertEquals('\u09AC', composer.lastChar());

        // Rejects sequences longer than 3 chars and non-Bengali text
        assertFalse(composer.handleCharacter("\u0995\u0996\u0997\u0998"));
        assertFalse(composer.handleCharacter("abc"));
        assertFalse(composer.handleCharacter("a"));
    }
}
