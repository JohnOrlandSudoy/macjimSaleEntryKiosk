package com.macjim.saleskiosk.scanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Synthetic key events. The unit-test Android jar cannot build a real {@link KeyEvent}
 * with an {@code InputDevice}, so each event is the same action, code, character, time,
 * and device facts that {@code ScanRouter.onKey(KeyEvent)} reads.
 */
public class ScanRouterTest {

    private static final String EYOYO = "eyoyo";
    private static final String CODE = "0000017799132";

    @Test
    public void fastBurstPlusEnterIsOneScanAndDoesNotTypeTheDigits() {
        FakeHost host = new FakeHost();
        FakeSchedule schedule = new FakeSchedule();
        ScanRouter router = router(host, schedule, 0L);
        assertTrue(burst(router, CODE, 1_000L, 10L, EYOYO, KeyEvent.KEYCODE_ENTER));

        assertEquals(1, host.scans.size());
        assertEquals(CODE, host.scans.get(0));
        assertTrue(host.typed.isEmpty());
        assertTrue(host.price.isEmpty());
        assertEquals(EYOYO, host.saved);
        assertEquals(ScanRouter.SILENCE_MS, schedule.delay);
    }

    @Test
    public void tabAlsoEndsTheBurst() {
        FakeHost host = new FakeHost();
        ScanRouter router = router(host, new FakeSchedule(), 0L);
        assertTrue(burst(router, "1234", 0L, 10L, EYOYO, KeyEvent.KEYCODE_TAB));
        assertEquals(1, host.scans.size());
        assertEquals("1234", host.scans.get(0));
        assertTrue(host.price.isEmpty());
    }

    @Test
    public void silenceEndsAFastBurstWhenEnterNeverArrives() {
        long[] now = {0L};
        FakeHost host = new FakeHost();
        FakeSchedule schedule = new FakeSchedule();
        ScanRouter router = router(host, schedule, now);
        typeDigits(router, "1234", 0L, 10L, EYOYO);
        now[0] = 30L + ScanRouter.SILENCE_MS;
        schedule.flush();
        assertEquals(1, host.scans.size());
        assertEquals("1234", host.scans.get(0));
        assertTrue(host.typed.isEmpty());
    }

    @Test
    public void slowTypingIsNotAScan() {
        FakeHost host = new FakeHost();
        host.focused = true;
        ScanRouter router = router(host, new FakeSchedule(), 0L);
        assertTrue(burst(router, "1234", 0L, 100L, EYOYO, KeyEvent.KEYCODE_ENTER));
        assertTrue(host.scans.isEmpty());
        assertEquals(1, host.typed.size());
        assertEquals("1234", host.typed.get(0));
        assertTrue(host.price.isEmpty());
        assertEquals("", host.saved);
    }

    @Test
    public void slowTypingWithNoTextFieldIsDropped() {
        FakeHost host = new FakeHost();
        ScanRouter router = router(host, new FakeSchedule(), 0L);
        assertTrue(burst(router, "1234", 0L, 100L, EYOYO, KeyEvent.KEYCODE_ENTER));
        assertTrue(host.scans.isEmpty());
        assertTrue(host.typed.isEmpty());
    }

    @Test
    public void identicalCodeWithin400msIsIgnoredAndAfter500msIsASecondLine() {
        FakeHost host = new FakeHost();
        ScanRouter router = router(host, new FakeSchedule(), 0L);
        assertTrue(burst(router, "1111", 0L, 10L, EYOYO, KeyEvent.KEYCODE_ENTER));
        assertTrue(burst(router, "1111", 400L, 10L, EYOYO, KeyEvent.KEYCODE_ENTER));
        assertEquals(1, host.scans.size());

        assertTrue(burst(router, "1111", 500L, 10L, EYOYO, KeyEvent.KEYCODE_ENTER));
        assertEquals(2, host.scans.size());
        assertEquals("1111", host.scans.get(0));
        assertEquals("1111", host.scans.get(1));
        assertTrue(host.price.isEmpty());
    }

    @Test
    public void leadingZerosStayAndControlsAreStripped() {
        assertEquals(CODE, ScanRouter.clean(" \n" + CODE + "\t"));
        assertEquals("0001", ScanRouter.clean("0001"));
    }

    @Test
    public void virtualKeyboardPassesThrough() {
        FakeHost host = new FakeHost();
        ScanRouter router = router(host, new FakeSchedule(), 0L);
        ScanRouter.Key key = new ScanRouter.Key(
                KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_0, '0', 0L, true, false, "");
        assertFalse(router.onKey(key));
        assertTrue(host.scans.isEmpty());
        assertTrue(host.price.isEmpty());
    }

    @Test
    public void aDifferentKeyboardIsIgnoredAfterTheScannerIsRemembered() {
        FakeHost host = new FakeHost();
        ScanRouter router = router(host, new FakeSchedule(), 0L);
        burst(router, "1234", 0L, 10L, EYOYO, KeyEvent.KEYCODE_ENTER);
        ScanRouter.Key other = new ScanRouter.Key(
                KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_5, '5', 5_000L, false, true, "laptop");
        assertFalse(router.onKey(other));
        assertEquals(1, host.scans.size());
        assertTrue(host.price.isEmpty());
    }

    @Test
    public void gapAtTheLimitsIsAScanAndOneMillisecondOverIsTyping() {
        FakeHost host = new FakeHost();
        host.focused = true;
        ScanRouter router = router(host, new FakeSchedule(), 0L);
        assertTrue(keysAt(router, new long[] {0L, 35L, 70L, 105L}, 140L, EYOYO));
        assertEquals("1234", host.scans.get(0));

        host.scans.clear();
        host.typed.clear();
        assertTrue(keysAt(router, new long[] {1_000L, 1_036L, 1_072L, 1_108L}, 1_200L, EYOYO));
        assertTrue(host.scans.isEmpty());
        assertEquals("1234", host.typed.get(host.typed.size() - 1));
    }

    private static ScanRouter router(FakeHost host, FakeSchedule schedule, long now) {
        return new ScanRouter(host, schedule, () -> now);
    }

    private static ScanRouter router(FakeHost host, FakeSchedule schedule, long[] now) {
        return new ScanRouter(host, schedule, () -> now[0]);
    }

    private static boolean burst(ScanRouter router, String code, long start, long gap,
                                 String device, int terminator) {
        typeDigits(router, code, start, gap, device);
        return router.onKey(down(terminator, 0, start + code.length() * gap, device));
    }

    private static void typeDigits(ScanRouter router, String code, long start, long gap, String device) {
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            int key = KeyEvent.KEYCODE_0 + (c - '0');
            long time = start + i * gap;
            assertTrue(router.onKey(down(key, c, time, device)));
            assertTrue(router.onKey(up(key, c, time, device)));
        }
    }

    private static boolean keysAt(ScanRouter router, long[] times, long enterAt, String device) {
        String digits = "1234";
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            int key = KeyEvent.KEYCODE_0 + (c - '0');
            assertTrue(router.onKey(down(key, c, times[i], device)));
        }
        return router.onKey(down(KeyEvent.KEYCODE_ENTER, 0, enterAt, device));
    }

    private static ScanRouter.Key down(int keyCode, int unicode, long time, String device) {
        return new ScanRouter.Key(KeyEvent.ACTION_DOWN, keyCode, unicode, time, false, true, device);
    }

    private static ScanRouter.Key up(int keyCode, int unicode, long time, String device) {
        return new ScanRouter.Key(KeyEvent.ACTION_UP, keyCode, unicode, time, false, true, device);
    }

    private static final class FakeHost implements ScanRouter.Host {
        private final List<String> scans = new ArrayList<>();
        private final List<String> typed = new ArrayList<>();
        private final List<String> price = new ArrayList<>();
        private String saved = "";
        private boolean focused;

        @Override
        public String savedDescriptor() {
            return saved;
        }

        @Override
        public void rememberDescriptor(String descriptor) {
            saved = descriptor;
        }

        @Override
        public boolean textFieldFocused() {
            return focused;
        }

        @Override
        public void insertText(String text) {
            typed.add(text);
        }

        @Override
        public void onScan(String code) {
            scans.add(code);
        }
    }

    private static final class FakeSchedule implements ScanRouter.Scheduler {
        private Runnable pending;
        private long delay;

        @Override
        public void postDelayed(Runnable task, long delayMs) {
            pending = task;
            delay = delayMs;
        }

        @Override
        public void cancel(Runnable task) {
            if (pending == task) {
                pending = null;
            }
        }

        void flush() {
            Runnable task = pending;
            pending = null;
            if (task != null) {
                task.run();
            }
        }
    }
}
