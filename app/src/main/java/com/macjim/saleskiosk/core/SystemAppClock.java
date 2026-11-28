package com.macjim.saleskiosk.core;

import java.time.ZonedDateTime;

public final class SystemAppClock implements AppClock {

    @Override
    public ZonedDateTime nowManila() {
        return ZonedDateTime.now(BusinessDates.MANILA);
    }
}
