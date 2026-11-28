package com.macjim.saleskiosk.kiosk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Forwards plug and unplug events to the running {@link IdleController}. */
public class PowerReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        IdleController.deliverPower(intent);
    }
}
