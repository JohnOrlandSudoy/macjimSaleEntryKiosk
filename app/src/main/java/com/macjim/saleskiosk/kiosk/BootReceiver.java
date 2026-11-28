package com.macjim.saleskiosk.kiosk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.macjim.saleskiosk.KioskActivity;

/**
 * Starts the kiosk after boot. Android may block this background launch.
 * The reliable path is becoming the default Home app, which is step 15.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        Intent launch = new Intent(context, KioskActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        context.startActivity(launch);
    }
}
