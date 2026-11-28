package com.macjim.saleskiosk.ui.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class HomeStatusTest {

    @Test
    public void footerNamesNeverWhenBlank() {
        assertEquals("Last sync: never · Waiting: 0 batch(es)", HomeStatus.footer("", 0));
        assertEquals("Last sync: never · Waiting: 2 batch(es)", HomeStatus.footer(null, 2));
        assertEquals("Last sync: 2026-11-25T20:05:00+08:00 · Waiting: 1 batch(es)",
                HomeStatus.footer("2026-11-25T20:05:00+08:00", 1));
    }

    @Test
    public void attentionOutranksWaiting() {
        assertEquals(HomeStatus.Tone.NORMAL, HomeStatus.tone(0, 0));
        assertEquals(HomeStatus.Tone.WAITING, HomeStatus.tone(1, 0));
        assertEquals(HomeStatus.Tone.ATTENTION, HomeStatus.tone(1, 1));
    }
}
