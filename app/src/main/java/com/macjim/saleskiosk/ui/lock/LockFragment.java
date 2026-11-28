package com.macjim.saleskiosk.ui.lock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.CycleInterpolator;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.ui.common.NumPadView;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class LockFragment extends Fragment {

    private static final DateTimeFormatter CLOCK =
            DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    private final int[] dotIds = {R.id.dot_1, R.id.dot_2, R.id.dot_3, R.id.dot_4};
    private View[] dots = new View[4];
    private View dotsRow;
    private TextView errorView;
    private TextView banner;
    private TextView clockView;
    private TextView batteryView;
    private ImageView chargingView;
    private ProgressBar progress;
    private NumPadView numpad;
    private int renderedShakes;
    private boolean openedHome;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (clockView == null) {
                return;
            }
            clockView.setText(ServiceLocator.get().clock().nowManila().format(CLOCK));
            clockView.postDelayed(this, 1000);
        }
    };

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            showBattery(intent);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_lock, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dotsRow = view.findViewById(R.id.pin_dots);
        errorView = view.findViewById(R.id.pin_error);
        banner = view.findViewById(R.id.storage_banner);
        clockView = view.findViewById(R.id.lock_clock);
        batteryView = view.findViewById(R.id.lock_battery);
        chargingView = view.findViewById(R.id.lock_charging);
        progress = view.findViewById(R.id.pin_progress);
        numpad = view.findViewById(R.id.numpad);
        for (int i = 0; i < dotIds.length; i++) {
            dots[i] = view.findViewById(dotIds[i]);
        }
        LockViewModel model = new ViewModelProvider(this, factory()).get(LockViewModel.class);
        numpad.setListener(new NumPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                model.digit(digit);
            }

            @Override
            public void onClear() {
                model.clear();
            }

            @Override
            public void onBackspace() {
                model.backspace();
            }
        });
        model.ui().observe(getViewLifecycleOwner(), this::render);
        model.start();
        tick.run();
        Intent sticky = ContextCompat.registerReceiver(
                requireContext(),
                battery,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        if (sticky != null) {
            showBattery(sticky);
        }
    }

    @Override
    public void onDestroyView() {
        if (clockView != null) {
            clockView.removeCallbacks(tick);
        }
        requireContext().unregisterReceiver(battery);
        clockView = null;
        super.onDestroyView();
    }

    private ViewModelProvider.Factory factory() {
        return new ViewModelProvider.Factory() {
            @NonNull
            @Override
            public <T extends androidx.lifecycle.ViewModel> T create(@NonNull Class<T> modelClass) {
                return modelClass.cast(new LockViewModel(ServiceLocator.get().pins()));
            }
        };
    }

    private void render(LockUi ui) {
        for (int i = 0; i < dots.length; i++) {
            dots[i].setBackgroundResource(i < ui.filled ? R.drawable.pin_dot_filled : R.drawable.pin_dot_empty);
        }
        errorView.setVisibility(ui.error == null ? View.INVISIBLE : View.VISIBLE);
        banner.setVisibility(ui.storageError ? View.VISIBLE : View.GONE);
        progress.setVisibility(ui.checking ? View.VISIBLE : View.INVISIBLE);
        numpad.setEnabled(!ui.checking);
        if (ui.shakes != renderedShakes) {
            renderedShakes = ui.shakes;
            dotsRow.animate().cancel();
            dotsRow.setTranslationX(0f);
            dotsRow.animate()
                    .translationX(18f)
                    .setDuration(400)
                    .setInterpolator(new CycleInterpolator(3))
                    .withEndAction(() -> dotsRow.setTranslationX(0f))
                    .start();
        }
        if (ui.unlocked && !openedHome && getActivity() instanceof KioskActivity) {
            openedHome = true;
            ((KioskActivity) getActivity()).unlock();
        }
    }

    private void showBattery(Intent intent) {
        if (batteryView == null || intent == null) {
            return;
        }
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int percent = scale <= 0 ? 0 : Math.round(level * 100f / scale);
        batteryView.setText(percent + "%");
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        chargingView.setVisibility(charging ? View.VISIBLE : View.GONE);
    }
}
