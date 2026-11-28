package com.macjim.saleskiosk.ui.home;

/** Footer line on Home. Waiting batches are orange; a batch that needs attention is red. */
public final class HomeStatus {

    public enum Tone {
        NORMAL,
        WAITING,
        ATTENTION
    }

    private HomeStatus() {
    }

    public static String footer(String lastSync, int waiting) {
        String when = (lastSync == null || lastSync.isEmpty()) ? "never" : lastSync;
        return "Last sync: " + when + " · Waiting: " + waiting + " batch(es)";
    }

    public static Tone tone(int waiting, int attention) {
        if (attention > 0) {
            return Tone.ATTENTION;
        }
        if (waiting > 0) {
            return Tone.WAITING;
        }
        return Tone.NORMAL;
    }
}
