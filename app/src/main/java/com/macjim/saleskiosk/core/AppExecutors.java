package com.macjim.saleskiosk.core;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Disk work (PIN hashing, Room) and a hop back to the main thread. */
public final class AppExecutors {

    private final Executor diskIO;
    private final Executor main;

    public AppExecutors() {
        this(Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "disk-io");
            thread.setDaemon(true);
            return thread;
        }), mainExecutor());
    }

    public AppExecutors(Executor diskIO, Executor main) {
        this.diskIO = diskIO;
        this.main = main;
    }

    public Executor diskIO() {
        return diskIO;
    }

    public Executor main() {
        return main;
    }

    private static Executor mainExecutor() {
        Handler handler = new Handler(Looper.getMainLooper());
        return handler::post;
    }
}
