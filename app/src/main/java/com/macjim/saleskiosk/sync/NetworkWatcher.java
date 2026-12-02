package com.macjim.saleskiosk.sync;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;

/** Starts a push when a network becomes available. */
public final class NetworkWatcher {

    private static boolean started;

    private NetworkWatcher() {
    }

    public static void start(Context context) {
        if (context == null || started) {
            return;
        }
        ConnectivityManager manager = (ConnectivityManager)
                context.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) {
            return;
        }
        manager.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                SyncScheduler.enqueue(context.getApplicationContext());
            }
        });
        started = true;
    }
}
