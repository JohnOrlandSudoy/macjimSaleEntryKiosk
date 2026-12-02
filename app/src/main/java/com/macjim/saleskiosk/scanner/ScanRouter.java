package com.macjim.saleskiosk.scanner;

import android.os.Handler;
import android.view.InputDevice;
import android.view.KeyEvent;

import com.macjim.saleskiosk.core.Limits;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a fast external-keyboard burst into one barcode.
 * Soft keys pass through. A known scanner is consumed so digits never land in a field.
 */
public final class ScanRouter {

    public static final int SILENCE_MS = 120;

    /** One key, with the device facts {@link KeyEvent} would have supplied. */
    public static final class Key {
        public final int action;
        public final int keyCode;
        public final int unicode;
        public final long timeMs;
        public final boolean passThrough;
        public final boolean externalKeyboard;
        public final String descriptor;

        public Key(int action, int keyCode, int unicode, long timeMs,
                   boolean passThrough, boolean externalKeyboard, String descriptor) {
            this.action = action;
            this.keyCode = keyCode;
            this.unicode = unicode;
            this.timeMs = timeMs;
            this.passThrough = passThrough;
            this.externalKeyboard = externalKeyboard;
            this.descriptor = descriptor == null ? "" : descriptor;
        }

        public static Key from(KeyEvent event) {
            InputDevice device = event.getDevice();
            boolean absent = device == null || device.isVirtual();
            boolean keyboard = device != null
                    && device.isExternal()
                    && (device.getSources() & InputDevice.SOURCE_KEYBOARD) != 0;
            String descriptor = device == null || device.getDescriptor() == null
                    ? "" : device.getDescriptor();
            return new Key(event.getAction(), event.getKeyCode(), event.getUnicodeChar(),
                    event.getEventTime(), absent, keyboard, descriptor);
        }
    }

    public interface Clock {
        long now();
    }

    public interface Scheduler {
        void postDelayed(Runnable task, long delayMs);

        void cancel(Runnable task);
    }

    public static final class MainScheduler implements Scheduler {
        private final Handler handler;

        public MainScheduler(Handler handler) {
            this.handler = handler;
        }

        @Override
        public void postDelayed(Runnable task, long delayMs) {
            handler.postDelayed(task, delayMs);
        }

        @Override
        public void cancel(Runnable task) {
            handler.removeCallbacks(task);
        }
    }

    public interface Host {
        String savedDescriptor();

        void rememberDescriptor(String descriptor);

        boolean textFieldFocused();

        void insertText(String text);

        void onScan(String code);
    }

    private final Host host;
    private final Scheduler scheduler;
    private final Clock clock;
    private final StringBuilder buffer = new StringBuilder();
    private final List<Long> times = new ArrayList<>();
    private final Runnable silenceTask;
    private String burstDescriptor = "";
    private String lastCode = "";
    private long lastAt = -1L;

    public ScanRouter(Host host, Scheduler scheduler, Clock clock) {
        this.host = host;
        this.scheduler = scheduler;
        this.clock = clock;
        this.silenceTask = () -> finish(clock.now());
    }

    public boolean onKey(KeyEvent event) {
        return onKey(Key.from(event));
    }

    public boolean onKey(Key key) {
        if (key.passThrough || !key.externalKeyboard) {
            return false;
        }
        String saved = host.savedDescriptor();
        if (saved != null && !saved.isEmpty() && !saved.equals(key.descriptor)) {
            return false;
        }
        if (key.action != KeyEvent.ACTION_DOWN) {
            return true;
        }
        if (isTerminator(key.keyCode)) {
            finish(key.timeMs);
            return true;
        }
        if (key.unicode != 0 && !Character.isISOControl((char) key.unicode)) {
            buffer.append((char) key.unicode);
            times.add(key.timeMs);
            burstDescriptor = key.descriptor;
            scheduler.cancel(silenceTask);
            scheduler.postDelayed(silenceTask, SILENCE_MS);
        }
        return true;
    }

    /** Drops whitespace and control characters. Leading zeros stay. */
    public static String clean(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c <= ' ' || Character.isISOControl(c)) {
                continue;
            }
            out.append(c);
        }
        return out.toString();
    }

    private void finish(long now) {
        scheduler.cancel(silenceTask);
        String raw = buffer.toString();
        List<Long> burst = new ArrayList<>(times);
        buffer.setLength(0);
        times.clear();
        if (raw.isEmpty()) {
            return;
        }
        String code = clean(raw);
        if (code.length() >= Limits.SCAN_MIN_LEN && fastEnough(burst)) {
            accept(code, now, burst);
            return;
        }
        human(raw);
    }

    /** Last accepted scan, including the gaps that made it count as a scan. */
    public static final class Timing {
        public final String code;
        public final long avgGapMs;
        public final long maxGapMs;

        public Timing(String code, long avgGapMs, long maxGapMs) {
            this.code = code;
            this.avgGapMs = avgGapMs;
            this.maxGapMs = maxGapMs;
        }
    }

    private Timing lastTiming;

    public Timing lastTiming() {
        return lastTiming;
    }

    private void accept(String code, long now, List<Long> burst) {
        String saved = host.savedDescriptor();
        if ((saved == null || saved.isEmpty()) && !burstDescriptor.isEmpty()) {
            host.rememberDescriptor(burstDescriptor);
        }
        if (code.equals(lastCode) && lastAt >= 0 && now - lastAt <= Limits.SCAN_DEBOUNCE_MS) {
            return;
        }
        lastCode = code;
        lastAt = now;
        lastTiming = gaps(code, burst);
        host.onScan(code);
    }

    private static Timing gaps(String code, List<Long> burst) {
        long sum = 0L;
        long max = 0L;
        int gaps = 0;
        if (burst != null) {
            for (int i = 1; i < burst.size(); i++) {
                long gap = burst.get(i) - burst.get(i - 1);
                if (gap < 0L) {
                    gap = 0L;
                }
                sum += gap;
                gaps++;
                if (gap > max) {
                    max = gap;
                }
            }
        }
        long avg = gaps == 0 ? 0L : sum / gaps;
        return new Timing(code, avg, max);
    }

    private void human(String raw) {
        if (host.textFieldFocused() && raw != null && !raw.isEmpty()) {
            host.insertText(raw);
        }
    }

    private static boolean fastEnough(List<Long> burst) {
        if (burst.size() < 2) {
            return false;
        }
        long sum = 0L;
        long max = 0L;
        for (int i = 1; i < burst.size(); i++) {
            long gap = burst.get(i) - burst.get(i - 1);
            if (gap < 0L) {
                gap = 0L;
            }
            sum += gap;
            if (gap > max) {
                max = gap;
            }
        }
        int gaps = burst.size() - 1;
        return max <= Limits.SCAN_MAX_GAP_MS && sum <= (long) Limits.SCAN_MAX_AVG_GAP_MS * gaps;
    }

    private static boolean isTerminator(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                || keyCode == KeyEvent.KEYCODE_TAB;
    }
}
