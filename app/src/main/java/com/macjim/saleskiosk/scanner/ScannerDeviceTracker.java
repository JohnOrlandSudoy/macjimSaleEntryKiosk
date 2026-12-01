package com.macjim.saleskiosk.scanner;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Green dot when an external keyboard is present.
 * Before a scanner is remembered, any external keyboard counts. After that, only the saved one.
 */
public final class ScannerDeviceTracker {

    public static final class ScannerState {
        public final boolean connected;
        public final String name;

        public ScannerState(boolean connected, String name) {
            this.connected = connected;
            this.name = name == null ? "" : name;
        }
    }

    private final MutableLiveData<ScannerState> state =
            new MutableLiveData<>(new ScannerState(false, ""));
    private final InputManager.InputDeviceListener devices = new InputManager.InputDeviceListener() {
        @Override
        public void onInputDeviceAdded(int deviceId) {
            refresh();
        }

        @Override
        public void onInputDeviceRemoved(int deviceId) {
            refresh();
        }

        @Override
        public void onInputDeviceChanged(int deviceId) {
            refresh();
        }
    };
    private final BroadcastReceiver acl = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refresh();
        }
    };

    private Context appContext;
    private InputManager inputs;
    private String descriptor = "";
    private boolean started;

    public LiveData<ScannerState> state() {
        return state;
    }

    public void start(Context context) {
        if (started || context == null) {
            return;
        }
        appContext = context.getApplicationContext();
        inputs = appContext.getSystemService(InputManager.class);
        if (inputs != null) {
            inputs.registerInputDeviceListener(devices, new Handler(Looper.getMainLooper()));
        }
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                appContext.registerReceiver(acl, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                appContext.registerReceiver(acl, filter);
            }
        } catch (RuntimeException ignored) {
            // BLUETOOTH_CONNECT may be missing. The input-device listener still drives the dot.
        }
        started = true;
        refresh();
    }

    public void stop() {
        if (!started) {
            return;
        }
        if (inputs != null) {
            inputs.unregisterInputDeviceListener(devices);
        }
        try {
            appContext.unregisterReceiver(acl);
        } catch (RuntimeException ignored) {
            // Already unregistered.
        }
        started = false;
    }

    public void setDescriptor(String descriptor) {
        this.descriptor = descriptor == null ? "" : descriptor;
        if (started) {
            refresh();
        }
    }

    public static boolean counts(InputDevice device, String saved) {
        if (device == null) {
            return false;
        }
        return counts(device.isVirtual(), device.isExternal(), device.getSources(),
                device.getDescriptor(), saved);
    }

    public static boolean counts(boolean virtual, boolean external, int sources,
                                 String descriptor, String saved) {
        if (virtual || !external) {
            return false;
        }
        if ((sources & InputDevice.SOURCE_KEYBOARD) == 0) {
            return false;
        }
        if (saved == null || saved.isEmpty()) {
            return true;
        }
        return saved.equals(descriptor);
    }

    private void refresh() {
        boolean connected = false;
        String name = "";
        if (inputs != null) {
            for (int id : inputs.getInputDeviceIds()) {
                InputDevice device = inputs.getInputDevice(id);
                if (counts(device, descriptor)) {
                    connected = true;
                    name = device.getName() == null ? "" : device.getName();
                    break;
                }
            }
        }
        state.postValue(new ScannerState(connected, name));
    }
}
