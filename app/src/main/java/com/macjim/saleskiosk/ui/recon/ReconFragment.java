package com.macjim.saleskiosk.ui.recon;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.scanner.ScannerDot;
import com.macjim.saleskiosk.ui.common.BadgeKind;
import com.macjim.saleskiosk.ui.common.BadgeView;
import com.macjim.saleskiosk.ui.dsr.DatePickSheet;
import com.macjim.saleskiosk.ui.dsr.DsrSnapshot;
import com.macjim.saleskiosk.ui.pin.MasterPinSheet;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Recon for the selected business date. Submit asks for the master PIN, then the review sheet. */
public class ReconFragment extends Fragment implements DatePickSheet.Host, MasterPinSheet.Host {

    private ReconSnapshot snapshot = null;
    private final Map<String, Boolean> included = new HashMap<>();
    private String includedDate = "";
    private TextView offline;
    private TextView dateLabel;
    private TextView cashier;
    private View gross;
    private TextView promoAmount;
    private TextView portalAmount;
    private LinearLayout rows;
    private TextView empty;
    private TextView summary;
    private TextView help;
    private View submit;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_recon, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        offline = view.findViewById(R.id.offline_label);
        dateLabel = view.findViewById(R.id.recon_date);
        cashier = view.findViewById(R.id.recon_cashier);
        gross = view.findViewById(R.id.recon_gross);
        promoAmount = view.findViewById(R.id.recon_promo_amount);
        portalAmount = view.findViewById(R.id.recon_portal_amount);
        rows = view.findViewById(R.id.recon_rows);
        empty = view.findViewById(R.id.recon_empty);
        summary = view.findViewById(R.id.recon_summary);
        help = view.findViewById(R.id.recon_help);
        submit = view.findViewById(R.id.recon_submit);
        dateLabel.setOnClickListener(v -> {
            if (snapshot != null && getChildFragmentManager().findFragmentByTag("date") == null) {
                new DatePickSheet().show(getChildFragmentManager(), "date");
            }
        });
        view.findViewById(R.id.recon_back).setOnClickListener(v -> goHome());
        dateLabel.setText(BusinessDates.headerLabel(activityDate()));
        cashier.setText(getString(R.string.cashier_chip, getString(R.string.store_empty)));
        paintGross("");
        cashier.setOnClickListener(v -> showCashiers());
        submit.setOnClickListener(v -> {
            if (!submit.isEnabled() || getChildFragmentManager().findFragmentByTag("master-pin") != null) {
                return;
            }
            new MasterPinSheet().show(getChildFragmentManager(), "master-pin");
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
        reload();
    }

    @Override
    public String storeCode() {
        return snapshot == null ? "" : snapshot.storeCode;
    }

    @Override
    public LocalDate selectedDate() {
        return activityDate();
    }

    @Override
    public List<DsrSnapshot.DateChoice> dateChoices() {
        return snapshot == null ? new ArrayList<>() : snapshot.dates;
    }

    @Override
    public void onDateChosen(LocalDate date) {
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).setSalesDate(date);
        }
        reload();
    }

    @Override
    public void onMasterAccepted() {
        if (getChildFragmentManager().findFragmentByTag("submit-review") != null) {
            return;
        }
        SubmitReviewSheet.create(activityDate().toString(), selectedCodes())
                .show(getChildFragmentManager(), "submit-review");
    }

    private void reload() {
        LocalDate date = activityDate();
        boolean network = online();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            ReconSnapshot ready;
            try {
                boolean registered = BuildConfig.USE_MOCK_API
                        || !locator.accessTokens().getToken().isEmpty();
                ready = ReconSnapshot.load(locator.database(), date, network, registered, locator.clock());
            } catch (RuntimeException e) {
                ready = null;
            }
            ReconSnapshot shown = ready;
            locator.executors().main().execute(() -> show(shown));
        });
    }

    private void goHome() {
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).showHome();
        }
    }

    private void show(ReconSnapshot ready) {
        if (!isAdded()) {
            return;
        }
        if (ready == null) {
            empty.setVisibility(View.VISIBLE);
            if (getView() != null) {
                Snackbar.make(getView(), R.string.storage_error, Snackbar.LENGTH_LONG).show();
            }
            return;
        }
        snapshot = ready;
        TextView chip = getView() == null ? null : getView().findViewById(R.id.store_chip);
        if (chip != null) {
            chip.setText(ready.storeCode.isEmpty() ? getString(R.string.store_empty) : ready.storeCode);
        }
        dateLabel.setText(ready.dateLabel);
        cashier.setText(getString(R.string.cashier_chip,
                ready.cashierName.isEmpty() ? getString(R.string.store_empty) : ready.cashierName));
        promoAmount.setText(getString(R.string.promo_amount, Money.toDisplay(ready.promoCents), ready.promoQty));
        if (ready.portalCents == null || ready.portalQty == null) {
            portalAmount.setText(getString(R.string.portal_amount_unknown));
        } else {
            portalAmount.setText(getString(R.string.portal_amount,
                    Money.toDisplay(ready.portalCents), ready.portalQty));
        }
        paintGross(ready.grossBorder);
        String iso = activityDate().toString();
        if (!iso.equals(includedDate)) {
            included.clear();
            includedDate = iso;
        }
        rows.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        int readyCount = 0;
        for (ReconSnapshot.Row row : ready.rows) {
            if (!row.ready()) {
                included.put(row.promoCode, false);
            } else if (!included.containsKey(row.promoCode)) {
                included.put(row.promoCode, true);
            }
            if (Boolean.TRUE.equals(included.get(row.promoCode))) {
                readyCount++;
            }
            rows.addView(inflateRow(inflater, row));
        }
        empty.setVisibility(ready.rows.isEmpty() ? View.VISIBLE : View.GONE);
        summary.setText(getString(R.string.recon_summary,
                Money.toDisplay(ready.summaryCents),
                Money.toDisplay(ready.summaryCash),
                Money.toDisplay(ready.summaryCard)));
        applySubmit(readyCount);
    }

    private void refreshSubmit() {
        if (snapshot == null) {
            return;
        }
        int readyCount = 0;
        for (ReconSnapshot.Row row : snapshot.rows) {
            if (Boolean.TRUE.equals(included.get(row.promoCode)) && row.ready()) {
                readyCount++;
            }
        }
        applySubmit(readyCount);
    }

    private void applySubmit(int readyCount) {
        boolean cashierSelected = snapshot != null && snapshot.cashierId != null && !snapshot.cashierId.isEmpty();
        boolean registered = snapshot != null && snapshot.registered;
        boolean enabled = ReconRules.canSubmit(readyCount, cashierSelected, registered);
        submit.setEnabled(enabled);
        help.setVisibility(enabled ? View.GONE : View.VISIBLE);
    }

    private View inflateRow(LayoutInflater inflater, ReconSnapshot.Row row) {
        View view = inflater.inflate(R.layout.item_recon_row, rows, false);
        TextView name = view.findViewById(R.id.recon_name);
        BadgeView badge = view.findViewById(R.id.recon_badge);
        TextView money = view.findViewById(R.id.recon_money);
        TextView balance = view.findViewById(R.id.recon_balance);
        CheckBox include = view.findViewById(R.id.recon_include);
        name.setText(row.name);
        badge.setKind(BadgeKind.promo(row.status, row.dayOff));
        long cash = row.cashCents == null ? 0L : row.cashCents;
        long card = row.cardCents == null ? 0L : row.cardCents;
        money.setText(getString(R.string.recon_row_money,
                Money.toDisplay(row.netCents), Money.toDisplay(cash), Money.toDisplay(card)));
        boolean balanced = ReconRules.balanced(row.netCents, row.cashCents, row.cardCents);
        if (balanced) {
            balance.setText(R.string.recon_balanced);
            balance.setTextColor(ContextCompat.getColor(requireContext(), R.color.green));
        } else {
            balance.setText(getString(R.string.recon_diff,
                    Money.toDisplay(ReconRules.difference(row.netCents, row.cashCents, row.cardCents))));
            balance.setTextColor(ContextCompat.getColor(requireContext(), R.color.red));
        }
        include.setEnabled(row.ready());
        include.setChecked(Boolean.TRUE.equals(included.get(row.promoCode)));
        include.setOnClickListener(v -> {
            included.put(row.promoCode, include.isChecked());
            refreshSubmit();
        });
        view.setOnClickListener(v -> openRow(row));
        return view;
    }

    private void openRow(ReconSnapshot.Row row) {
        String block = ReconRules.editBlock(row.status);
        if (ReconRules.CLOSE_FIRST.equals(block)) {
            snack(R.string.close_promo_first);
            return;
        }
        if (block != null) {
            snack(R.string.promo_status_blocked);
            return;
        }
        if (getChildFragmentManager().findFragmentByTag("recon-promo") != null) {
            return;
        }
        ReconPromoSheet.create(activityDate().toString(), row.promoCode, row.name, row.netCents)
                .show(getChildFragmentManager(), "recon-promo");
    }

    private void showCashiers() {
        if (snapshot == null || snapshot.cashiers.isEmpty()) {
            snack(R.string.no_cashiers);
            return;
        }
        PopupMenu menu = new PopupMenu(requireContext(), cashier);
        for (ReconSnapshot.CashierChoice choice : snapshot.cashiers) {
            MenuItem item = menu.getMenu().add(choice.name);
            item.setOnMenuItemClickListener(ignored -> {
                saveCashier(choice.id);
                return true;
            });
        }
        menu.show();
    }

    private void saveCashier(String cashierId) {
        LocalDate date = activityDate();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            try {
                AppDatabase db = locator.database();
                BusinessDayEntity row = db.businessDayDao().get(date.toString());
                if (row == null) {
                    row = new BusinessDayEntity();
                    row.businessDate = date.toString();
                    row.weekKey = BusinessDates.weekKey(date);
                }
                row.cashierId = cashierId;
                db.businessDayDao().upsert(row);
            } catch (RuntimeException e) {
                locator.executors().main().execute(() -> {
                    if (isAdded()) {
                        snack(R.string.storage_error);
                    }
                });
                return;
            }
            locator.executors().main().execute(() -> {
                if (isAdded()) {
                    reload();
                }
            });
        });
    }

    private List<String> selectedCodes() {
        List<String> codes = new ArrayList<>();
        if (snapshot == null) {
            return codes;
        }
        for (ReconSnapshot.Row row : snapshot.rows) {
            if (Boolean.TRUE.equals(included.get(row.promoCode)) && row.ready()) {
                codes.add(row.promoCode);
            }
        }
        return codes;
    }

    private void paintGross(String border) {
        int color = R.color.border;
        if (ReconRules.GREEN.equals(border)) {
            color = R.color.green;
        } else if (ReconRules.RED.equals(border)) {
            color = R.color.red;
        }
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(ContextCompat.getColor(requireContext(), R.color.bg));
        drawable.setStroke(dp(2), ContextCompat.getColor(requireContext(), color));
        drawable.setCornerRadius(dp(8));
        gross.setBackground(drawable);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private boolean online() {
        ConnectivityManager connectivity = (ConnectivityManager)
                requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        Network network = connectivity == null ? null : connectivity.getActiveNetwork();
        return network != null;
    }

    private LocalDate activityDate() {
        if (getActivity() instanceof KioskActivity) {
            return ((KioskActivity) getActivity()).salesDate();
        }
        return BusinessDates.todayManila(ServiceLocator.get().clock());
    }

    private void snack(int message) {
        if (getView() != null) {
            Snackbar.make(getView(), message, Snackbar.LENGTH_LONG).show();
        }
    }
}
