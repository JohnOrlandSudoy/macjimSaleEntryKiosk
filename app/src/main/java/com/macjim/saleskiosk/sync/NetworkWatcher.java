package com.macjim.saleskiosk.sync;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;

import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;

/** Starts a push (and a quiet promo sync) when a network becomes available. */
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
        final Context app = context.getApplicationContext();
        manager.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                SyncScheduler.enqueue(app);
                try {
                    ServiceLocator locator = ServiceLocator.get();
                    locator.executors().diskIO().execute(() -> {
                        try {
                            locator.promos().syncIfNeeded(BusinessDates.todayManila(locator.clock()));
                        } catch (RuntimeException ignored) {
                            // Offline cache stays as-is.
                        }
                    });
                } catch (RuntimeException ignored) {
                    // ServiceLocator may not be ready during very early callbacks.
                }
            }
        });
        started = true;
    }
}
