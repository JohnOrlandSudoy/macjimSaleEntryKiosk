package com.macjim.saleskiosk.ui.home;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.scanner.ScannerDot;
import com.macjim.saleskiosk.ui.pin.MasterPinSheet;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

/**
 * Home menu. Daily Sales, Recon, the daily PDF, History, Sync status, and Settings open their screens.
 * Lock returns to the system PIN.
 */
public class HomeFragment extends Fragment implements MasterPinSheet.Host {

    private TextView storeChip;
    private TextView offline;
    private TextView footer;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        storeChip = view.findViewById(R.id.store_chip);
        offline = view.findViewById(R.id.offline_label);
        footer = view.findViewById(R.id.home_footer);
        if (getActivity() instanceof KioskActivity) {
            ScannerDot.watch(view.findViewById(R.id.scanner_dot),
                    ((KioskActivity) getActivity()).scannerState(), getViewLifecycleOwner());
        }
        view.findViewById(R.id.home_sales).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showDsr();
            }
        });
        view.findViewById(R.id.home_history).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showHistory();
            }
        });
        view.findViewById(R.id.home_pdf).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showReport();
            }
        });
        view.findViewById(R.id.home_recon).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showRecon();
            }
        });
        view.findViewById(R.id.home_sync).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showSync();
            }
        });
        view.findViewById(R.id.home_settings).setOnClickListener(v -> {
            if (getChildFragmentManager().findFragmentByTag("master-pin") != null) {
                return;
            }
            new MasterPinSheet().show(getChildFragmentManager(), "master-pin");
        });
        view.findViewById(R.id.home_lock).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).lock();
            }
        });
        footer.setText(HomeStatus.footer("", 0));
    }

    @Override
    public void onMasterAccepted() {
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).showSettings();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!(getActivity() instanceof KioskActivity)) {
            return;
        }
        KioskActivity activity = (KioskActivity) getActivity();
        if (!activity.isUnlocked()) {
            activity.lock();
            return;
        }
        showOffline();
        loadFooter();
    }

    private void showOffline() {
        ConnectivityManager connectivity = (ConnectivityManager)
                requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        Network network = connectivity == null ? null : connectivity.getActiveNetwork();
        offline.setVisibility(network == null ? View.VISIBLE : View.GONE);
    }

    private void loadFooter() {
        ServiceLocator locator = ServiceLocator.get();
        String emptyStore = getString(R.string.store_empty);
        locator.executors().diskIO().execute(() -> {
            String last = "";
            int waiting = 0;
            int attention = 0;
            String store = emptyStore;
            try {
                AppDatabase db = locator.database();
                String stored = db.settingDao().get(SettingKeys.LAST_SUCCESS_POST_AT);
                last = stored == null ? "" : stored;
                waiting = db.outboxDao().countWaiting();
                attention = db.outboxDao().countNeedsAttention();
                StoreConfigEntity config = db.configDao().getStore();
                if (config != null && !config.storeCode.isEmpty()) {
                    store = config.storeCode;
                }
            } catch (RuntimeException ignored) {
                last = "";
            }
            String line = HomeStatus.footer(last, waiting);
            HomeStatus.Tone tone = HomeStatus.tone(waiting, attention);
            String storeCode = store;
            locator.executors().main().execute(() -> {
                if (!isAdded() || footer == null) {
                    return;
                }
                footer.setText(line);
                footer.setTextColor(ContextCompat.getColor(requireContext(), color(tone)));
                storeChip.setText(storeCode);
            });
        });
    }

    private static int color(HomeStatus.Tone tone) {
        if (tone == HomeStatus.Tone.ATTENTION) {
            return R.color.red;
        }
        if (tone == HomeStatus.Tone.WAITING) {
            return R.color.orange;
        }
        return R.color.text_secondary;
    }
}
