package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class EmailSpaceTest {
    @Test
    public void noSpaceAfterAnEmailAddress() {
        assertEquals("", BlackBerryImeService.spaceAfter("name@gmail.com"));
        assertEquals("", BlackBerryImeService.spaceAfter("a.b@mail.co.uk"));
        assertEquals(" ", BlackBerryImeService.spaceAfter("hello"));
        assertEquals(" ", BlackBerryImeService.spaceAfter("@name"));
        assertEquals(" ", BlackBerryImeService.spaceAfter("name@host"));
        assertEquals(" ", BlackBerryImeService.spaceAfter("3.5"));
        assertEquals(" ", BlackBerryImeService.spaceAfter("محمد"));
    }
}
