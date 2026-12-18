package com.macjim.saleskiosk.ui.history;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.scanner.ScannerDot;
import com.macjim.saleskiosk.ui.common.BadgeKind;
import com.macjim.saleskiosk.ui.common.BadgeView;
import com.macjim.saleskiosk.ui.pin.MasterPinSheet;

import java.time.LocalDate;
import java.util.List;

/** Week totals from this phone; portal chips when online. Clear week needs the master PIN. */
public class HistoryFragment extends Fragment implements MasterPinSheet.Host {

    private HistoryViewModel model;
    private LinearLayout weeks;
    private LinearLayout days;
    private LinearLayout mondayBanner;
    private TextView source;
    private TextView unsent;
    private TextView totals;
    private TextView clearState;
    private TextView empty;
    private TextView offline;
    private View clear;
    private HistoryScreen screen = new HistoryScreen();
    private List<HistoryRules.WeekChip> chips = HistoryRules.recentWeeks(LocalDate.now());
    private String pendingClearWeek = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        model = new ViewModelProvider(this).get(HistoryViewModel.class);
        weeks = view.findViewById(R.id.history_weeks);
        days = view.findViewById(R.id.history_days);
        mondayBanner = view.findViewById(R.id.history_monday_banner);
        source = view.findViewById(R.id.history_source);
        unsent = view.findViewById(R.id.history_unsent);
        totals = view.findViewById(R.id.history_totals);
        clearState = view.findViewById(R.id.history_clear_state);
        empty = view.findViewById(R.id.history_empty);
        offline = view.findViewById(R.id.offline_label);
        clear = view.findViewById(R.id.history_clear);
        clear.setOnClickListener(v -> askClearCurrent());
        view.findViewById(R.id.history_clear_last_week).setOnClickListener(v -> clearLastWeek());
        view.findViewById(R.id.history_back).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showHome();
            }
        });
        view.findViewById(R.id.history_close).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showHome();
            }
        });
        if (getActivity() instanceof KioskActivity) {
            ScannerDot.watch(view.findViewById(R.id.scanner_dot),
                    ((KioskActivity) getActivity()).scannerState(), getViewLifecycleOwner());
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
        offline.setVisibility(online() ? View.GONE : View.VISIBLE);
        LocalDate today = BusinessDates.todayManila(ServiceLocator.get().clock());
        chips = HistoryRules.recentWeeks(today);
        if (model.weekKey().isEmpty()) {
            model.weekKey(chips.get(0).key);
        }
        mondayBanner.setVisibility(HistoryRules.mondayClearReminder(today) ? View.VISIBLE : View.GONE);
        paintChips();
        load();
    }

    @Override
    public void onMasterAccepted() {
        if (getChildFragmentManager().findFragmentByTag("clear-week") != null) {
            return;
        }
        String week = pendingClearWeek.isEmpty() ? model.weekKey() : pendingClearWeek;
        pendingClearWeek = "";
        ClearWeekSheet.create(week).show(getChildFragmentManager(), "clear-week");
    }

    private void askClearCurrent() {
        askClearWithBlock(model.weekKey(), screen.clearBlock, screen.clearStatus);
    }

    private void clearLastWeek() {
        LocalDate today = BusinessDates.todayManila(ServiceLocator.get().clock());
        String last = HistoryRules.lastWeekKey(today);
        model.weekKey(last);
        paintChips();
        ServiceLocator locator = ServiceLocator.get();
        boolean network = online();
        locator.executors().diskIO().execute(() -> {
            HistoryScreen ready;
            String store = "";
            try {
                ready = HistoryLoader.load(locator.database(), locator.api(), last, today, network);
                if (locator.database().configDao().getStore() != null) {
                    store = locator.database().configDao().getStore().storeCode;
                }
            } catch (RuntimeException e) {
                ready = new HistoryScreen();
            }
            HistoryScreen shown = ready;
            String code = store == null ? "" : store;
            locator.executors().main().execute(() -> {
                show(shown, code);
                askClearWithBlock(last, shown.clearBlock, shown.clearStatus);
            });
        });
    }

    private void askClearWithBlock(String weekKey, String clearBlock, String clearStatus) {
        if ("QUEUED".equals(clearStatus) || "PENDING_APPROVAL".equals(clearStatus)) {
            snack(R.string.clear_pending);
            return;
        }
        if (HistoryRules.UNSENT.equals(clearBlock)) {
            snack(R.string.week_unsent);
            return;
        }
        if (HistoryRules.EMPTY.equals(clearBlock)) {
            snack(R.string.history_empty);
            return;
        }
        if (getChildFragmentManager().findFragmentByTag("master-pin") != null) {
            return;
        }
        pendingClearWeek = weekKey == null ? "" : weekKey;
        new MasterPinSheet().show(getChildFragmentManager(), "master-pin");
    }

    private void load() {
        boolean network = online();
        String week = model.weekKey();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            HistoryScreen ready;
            String store = "";
            try {
                LocalDate today = BusinessDates.todayManila(locator.clock());
                ready = HistoryLoader.load(locator.database(), locator.api(), week, today, network);
                if (locator.database().configDao().getStore() != null) {
                    store = locator.database().configDao().getStore().storeCode;
                }
            } catch (RuntimeException e) {
                ready = new HistoryScreen();
            }
            HistoryScreen shown = ready;
            String code = store == null ? "" : store;
            locator.executors().main().execute(() -> show(shown, code));
        });
    }

    private void show(HistoryScreen ready, String store) {
        if (!isAdded()) {
            return;
        }
        screen = ready;
        TextView chip = getView() == null ? null : getView().findViewById(R.id.store_chip);
        if (chip != null) {
            chip.setText(store.isEmpty() ? getString(R.string.store_empty) : store);
        }
        source.setText(ready.source);
        boolean anyUnsent = false;
        for (HistoryRules.DayRow day : ready.days) {
            if (day.unsent) {
                anyUnsent = true;
            }
        }
        unsent.setVisibility(anyUnsent ? View.VISIBLE : View.GONE);
        totals.setText(getString(R.string.history_totals, ready.qty, Money.toDisplay(ready.netCents),
                Money.toDisplay(ready.cashCents)));
        if (ready.cleared || "APPROVED".equals(ready.clearStatus)) {
            clearState.setVisibility(View.VISIBLE);
            clearState.setText(R.string.clear_approved);
        } else if (!ready.clearStatus.isEmpty()) {
            clearState.setVisibility(View.VISIBLE);
            clearState.setText(getString(R.string.clear_state, ready.clearStatus, ready.clearReason));
        } else {
            clearState.setVisibility(View.GONE);
        }
        days.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (HistoryRules.DayRow day : ready.days) {
            days.addView(dayView(inflater, day));
        }
        empty.setVisibility(ready.days.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private View dayView(LayoutInflater inflater, HistoryRules.DayRow day) {
        View view = inflater.inflate(R.layout.item_history_day, days, false);
        TextView label = view.findViewById(R.id.history_day_label);
        BadgeView badge = view.findViewById(R.id.history_day_badge);
        BadgeView portal = view.findViewById(R.id.history_day_portal);
        TextView money = view.findViewById(R.id.history_day_money);
        LinearLayout promos = view.findViewById(R.id.history_day_promos);
        label.setText(day.unsent ? day.label + " · " + getString(R.string.history_unsent) : day.label);
        badge.setKind(day.kioskBadge == null ? BadgeKind.IN_PROGRESS : day.kioskBadge);
        if (day.portalBadge != null) {
            portal.setVisibility(View.VISIBLE);
            portal.setKind(day.portalBadge);
        } else {
            portal.setVisibility(View.GONE);
        }
        money.setText(getString(R.string.history_day_money, Money.toDisplay(day.netCents), day.qty,
                Money.toDisplay(day.cashCents)));
        for (HistoryRules.PromoBadge promo : day.promos) {
            LinearLayout line = new LinearLayout(requireContext());
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setPadding(0, 6, 0, 0);
            TextView name = new TextView(requireContext());
            name.setText(promo.label);
            name.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
            name.setPadding(0, 0, 8, 0);
            BadgeView pill = new BadgeView(requireContext());
            String status = "APPROVED".equals(promo.status) ? "SENT" : promo.status;
            pill.setKind(BadgeKind.promo(status, promo.dayOff));
            line.addView(name);
            line.addView(pill);
            promos.addView(line);
        }
        view.setOnClickListener(v -> openDay(day));
        return view;
    }

    private void openDay(HistoryRules.DayRow day) {
        if (getChildFragmentManager().findFragmentByTag("day-detail") != null) {
            return;
        }
        StringBuilder body = new StringBuilder();
        body.append(getString(R.string.history_day_money, Money.toDisplay(day.netCents), day.qty,
                Money.toDisplay(day.cashCents)));
        if (day.kioskBadge != null) {
            body.append("\n").append(day.kioskBadge.label);
        }
        if (day.portalBadge != null) {
            body.append(" · ").append(day.portalBadge.label);
        }
        for (HistoryRules.PromoBadge promo : day.promos) {
            body.append("\n").append(promo.label);
            if (promo.status != null && !promo.status.isEmpty()) {
                body.append(" · ").append(promo.status);
            }
        }
        DayDetailSheet.create(day.label, body.toString(), day.date.toString(), day.canOpenSales)
                .show(getChildFragmentManager(), "day-detail");
    }

    private void paintChips() {
        weeks.removeAllViews();
        for (HistoryRules.WeekChip chip : chips) {
            TextView view = new TextView(requireContext());
            view.setText(chip.label);
            view.setPadding(28, 16, 28, 16);
            boolean selected = chip.key.equals(model.weekKey());
            view.setTextColor(ContextCompat.getColor(requireContext(),
                    selected ? R.color.primary_blue : R.color.text_secondary));
            view.setBackgroundResource(R.drawable.bg_chip);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(12);
            view.setOnClickListener(v -> {
                model.weekKey(chip.key);
                paintChips();
                load();
            });
            weeks.addView(view, params);
        }
    }

    private boolean online() {
        ConnectivityManager connectivity = (ConnectivityManager)
                requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        Network network = connectivity == null ? null : connectivity.getActiveNetwork();
        return network != null;
    }

    private void snack(int message) {
        if (getView() != null) {
            Snackbar.make(getView(), message, Snackbar.LENGTH_LONG).show();
        }
    }
}
