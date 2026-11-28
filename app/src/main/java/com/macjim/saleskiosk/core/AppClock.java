package com.macjim.saleskiosk.core;

import java.time.ZonedDateTime;

/** Clock seam so tests can fix "now" without reading the phone timezone. */
public interface AppClock {
    ZonedDateTime nowManila();
}
