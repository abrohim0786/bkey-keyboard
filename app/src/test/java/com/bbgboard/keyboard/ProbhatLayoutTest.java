package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

import java.util.List;
import org.junit.Test;

public class ProbhatLayoutTest {
    @Test
    public void rowsHaveProbhatKeys() {
        for (boolean shift : new boolean[]{false, true}) {
            List<List<BlackBerryKeyboardView.KeyDef>> rows = ProbhatLayout.rows(shift);
            assertEquals(12, rows.get(0).size());
            assertEquals(9, rows.get(1).size());
            assertEquals(11, rows.get(2).size());   // Shift + 9 letters + Backspace
        }
        assertEquals("দ", ProbhatLayout.rows(false).get(0).get(0).main);   // দ
        assertEquals("ধ", ProbhatLayout.rows(false).get(0).get(0).sub);    // ধ
        assertEquals("ধ", ProbhatLayout.rows(true).get(0).get(0).main);
        assertEquals("্", ProbhatLayout.rows(false).get(2).get(9).main);   // ্
        assertEquals("ঁ", ProbhatLayout.rows(true).get(2).get(9).main);    // ঁ
        assertEquals("\u099E", ProbhatLayout.rows(true).get(0).get(5).sub);   // ঞ on ঐ
        assertEquals("\u09CE", ProbhatLayout.rows(true).get(0).get(6).sub);   // ৎ on উ
    }
}
