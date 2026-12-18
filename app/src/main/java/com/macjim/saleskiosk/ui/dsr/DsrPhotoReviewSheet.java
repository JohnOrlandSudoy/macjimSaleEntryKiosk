package com.macjim.saleskiosk.ui.dsr;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.LineCalculator;
import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.dsrphoto.DsrStickerCandidate;
import com.macjim.saleskiosk.scanner.ScanListener;
import com.macjim.saleskiosk.ui.common.BaseSheet;
import com.macjim.saleskiosk.ui.dsr.LineForm.Gate;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Review and bulk-save sticker candidates from an offline DSR photo. */
public class DsrPhotoReviewSheet extends BaseSheet implements ScanListener {

    private static final String ARG_DATE = "date";
    private static final String ARG_PROMO = "promo";
    private static final String ARG_NAME = "name";
    private static final String ARG_ROWS = "rows";

    public static DsrPhotoReviewSheet create(String date, String promoCode, String promoName,
                                             ArrayList<DsrStickerCandidate> rows) {
        DsrPhotoReviewSheet sheet = new DsrPhotoReviewSheet();
        Bundle args = new Bundle();
        args.putString(ARG_DATE, date);
        args.putString(ARG_PROMO, promoCode);
        args.putString(ARG_NAME, promoName == null ? "" : promoName);
        args.putSerializable(ARG_ROWS, rows == null ? new ArrayList<DsrStickerCandidate>() : rows);
        sheet.setArguments(args);
        return sheet;
    }

    private String date = "";
    private String promo = "";
    private String promoName = "";
    private final ArrayList<DsrStickerCandidate> rows = new ArrayList<>();
    private int[] discountOptions = new int[] {0, 10, 20};
    private RowAdapter adapter;
    private TextView summary;
    private TextView hint;
    private View empty;
    private View list;
    private View footerAdd;
    private View footerRetake;
    private MaterialButton footerSave;
    private boolean saving;
    private EditText barcodeFocus;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_dsr_photo_review, container, false);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        date = args == null ? "" : args.getString(ARG_DATE, "");
        promo = args == null ? "" : args.getString(ARG_PROMO, "");
        promoName = args == null ? "" : args.getString(ARG_NAME, "");
        rows.clear();
        Serializable raw = args == null ? null : args.getSerializable(ARG_ROWS);
        if (raw instanceof ArrayList) {
            for (Object item : (ArrayList<?>) raw) {
                if (item instanceof DsrStickerCandidate) {
                    rows.add((DsrStickerCandidate) item);
                }
            }
        }
        for (DsrStickerCandidate row : rows) {
            refreshStatus(row);
        }

        TextView subtitle = view.findViewById(R.id.dsr_photo_subtitle);
        subtitle.setText(getString(R.string.dsr_photo_review_sub, promoName, date));
        summary = view.findViewById(R.id.dsr_photo_summary);
        hint = view.findViewById(R.id.dsr_photo_hint);
        empty = view.findViewById(R.id.dsr_photo_empty);
        list = view.findViewById(R.id.dsr_photo_list);
        footerAdd = view.findViewById(R.id.dsr_photo_add_row);
        footerRetake = view.findViewById(R.id.dsr_photo_retake);
        footerSave = (MaterialButton) view.findViewById(R.id.dsr_photo_save);

        adapter = new RowAdapter();
        RecyclerView recycler = view.findViewById(R.id.dsr_photo_list);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);

        footerAdd.setOnClickListener(v -> addBlankRow());
        view.findViewById(R.id.dsr_photo_empty_add).setOnClickListener(v -> addBlankRow());
        footerRetake.setOnClickListener(v -> retake());
        view.findViewById(R.id.dsr_photo_empty_retake).setOnClickListener(v -> retake());
        footerSave.setOnClickListener(v -> saveAll());
        view.findViewById(R.id.dsr_photo_cancel).setOnClickListener(v -> {
            clearUnsaved();
            dismiss();
        });

        loadDiscounts();
        paint();
    }

    private void loadDiscounts() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            int[] options = new int[] {0, 10, 20};
            try {
                LineContext ctx = LineContext.forPromo(locator.database(), date, promo,
                        BusinessDates.todayManila(locator.clock()));
                if (ctx != null && ctx.discounts != null && ctx.discounts.length > 0) {
                    options = ctx.discounts.clone();
                }
            } catch (RuntimeException ignored) {
                // Keep defaults.
            }
            int[] ready = options;
            locator.executors().main().execute(() -> {
                if (!isAdded()) {
                    return;
                }
                discountOptions = ready;
                adapter.notifyDataSetChanged();
            });
        });
    }

    private void addBlankRow() {
        DsrStickerCandidate row = new DsrStickerCandidate(
                "", 0L, 0, "UNKNOWN", DsrStickerCandidate.Status.NEEDS_BARCODE,
                "Barcode glare — scan or type");
        rows.add(row);
        paint();
        markUnsaved();
    }

    private void retake() {
        clearUnsaved();
        dismiss();
        Fragment parent = getParentFragment();
        if (parent instanceof DsrFragment) {
            ((DsrFragment) parent).onDsrPhotoRetake(date, promo, promoName);
        }
    }

    private void saveAll() {
        if (saving || !canSave()) {
            paint();
            return;
        }
        saving = true;
        footerSave.setEnabled(false);
        ArrayList<DsrStickerCandidate> snapshot = new ArrayList<>(rows);
        String importId = UUID.randomUUID().toString();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            String error = null;
            int saved = 0;
            try {
                LineContext ctx = LineContext.forPromo(locator.database(), date, promo,
                        BusinessDates.todayManila(locator.clock()));
                if (ctx == null || ctx.readOnly()) {
                    error = "locked";
                } else {
                    Gate base = ctx.gate(true);
                    int existing = base.existingLines;
                    long now = locator.clock().nowManila().toInstant().toEpochMilli();
                    List<SaleLineEntity> prepared = new ArrayList<>();
                    for (int i = 0; i < snapshot.size(); i++) {
                        DsrStickerCandidate candidate = snapshot.get(i);
                        LineForm form = toForm(candidate);
                        Gate gate = new Gate(true, base.status, base.locked, existing + i,
                                base.maxLines, base.openEntries, base.maxOpen,
                                base.date, base.today, base.pastDays);
                        List<String> errors = form.errors(gate);
                        if (!errors.isEmpty()) {
                            error = errors.get(0);
                            prepared.clear();
                            break;
                        }
                        form.lineId = UUID.randomUUID().toString();
                        SaleLineEntity line = form.toEntity(date, promo, now);
                        line.entryMethod = "DSR_PHOTO";
                        line.source = "ocr";
                        line.photoImportId = importId;
                        line.categoryCode = null;
                        line.categoryName = "";
                        prepared.add(line);
                    }
                    if (error == null) {
                        for (SaleLineEntity line : prepared) {
                            locator.database().saleLineDao().insertNew(line);
                            saved++;
                        }
                    }
                }
            } catch (LockedException e) {
                error = LineForm.ERR_LOCKED;
            } catch (RuntimeException e) {
                error = "storage";
            }
            String fail = error;
            int count = saved;
            locator.executors().main().execute(() -> {
                saving = false;
                if (!isAdded()) {
                    return;
                }
                footerSave.setEnabled(true);
                if (fail != null) {
                    if ("storage".equals(fail)) {
                        tell(getString(R.string.storage_error));
                    } else if (LineForm.ERR_LOCKED.equals(fail) || "locked".equals(fail)) {
                        tell(getString(R.string.dsr_photo_locked));
                    } else if (LineForm.ERR_LINES.equals(fail)) {
                        tell(getString(R.string.too_many_lines, Limits.MAX_LINES_PER_PROMO_DAY));
                    } else {
                        tell(getString(R.string.dsr_photo_save_hint));
                    }
                    paint();
                    return;
                }
                String message = getString(R.string.dsr_photo_added, count);
                clearUnsaved();
                Fragment parent = getParentFragment();
                dismiss();
                if (parent instanceof DsrFragment) {
                    ((DsrFragment) parent).onLinesChanged(message);
                }
            });
        });
    }

    private static LineForm toForm(DsrStickerCandidate candidate) {
        LineForm form = new LineForm();
        form.barcode = candidate.barcode == null ? "" : candidate.barcode.trim();
        form.price.setCents(Math.max(0L, candidate.priceCentavos));
        form.qty.setValue(1);
        form.discountPct = candidate.discountPct;
        form.entryMethod = "DSR_PHOTO";
        return form;
    }

    private boolean canSave() {
        if (rows.isEmpty()) {
            return false;
        }
        for (DsrStickerCandidate row : rows) {
            refreshStatus(row);
            if (row.status != DsrStickerCandidate.Status.OK) {
                return false;
            }
        }
        return true;
    }

    private void paint() {
        boolean hasRows = !rows.isEmpty();
        empty.setVisibility(hasRows ? View.GONE : View.VISIBLE);
        list.setVisibility(hasRows ? View.VISIBLE : View.GONE);
        footerAdd.setVisibility(hasRows ? View.VISIBLE : View.GONE);
        footerRetake.setVisibility(hasRows ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
        int need = 0;
        long total = 0L;
        for (DsrStickerCandidate row : rows) {
            refreshStatus(row);
            if (row.status != DsrStickerCandidate.Status.OK) {
                need++;
            }
            if (row.priceCentavos > 0L) {
                total += LineCalculator.line(row.priceCentavos, 1, row.discountPct).netCents;
            }
        }
        if (need > 0) {
            summary.setText(getString(R.string.dsr_photo_summary, rows.size(), need, Money.toDisplay(total)));
        } else {
            summary.setText(getString(R.string.dsr_photo_summary_ok, rows.size(), Money.toDisplay(total)));
        }
        boolean ready = canSave();
        hint.setVisibility(ready || rows.isEmpty() ? View.GONE : View.VISIBLE);
        footerSave.setEnabled(ready && !saving);
        footerSave.setText(getString(R.string.dsr_photo_save, rows.size()));
    }

    static void refreshStatus(DsrStickerCandidate row) {
        String barcode = row.barcode == null ? "" : row.barcode.trim();
        boolean hasBarcode = !barcode.isEmpty();
        boolean hasPrice = row.priceCentavos > 0L;
        if (hasBarcode && hasPrice) {
            row.status = DsrStickerCandidate.Status.OK;
            row.note = "";
        } else if (!hasBarcode) {
            row.status = DsrStickerCandidate.Status.NEEDS_BARCODE;
            row.note = "Barcode glare — scan or type";
        } else {
            row.status = DsrStickerCandidate.Status.NEEDS_PRICE;
            row.note = "Price glare / missing";
        }
    }

    @Override
    public void onScan(String code) {
        if (code == null || code.isEmpty() || !isAdded() || rows.isEmpty()) {
            return;
        }
        DsrStickerCandidate target = null;
        if (barcodeFocus != null) {
            int pos = adapter.positionOf(barcodeFocus);
            if (pos >= 0 && pos < rows.size()) {
                target = rows.get(pos);
            }
        }
        if (target == null) {
            for (DsrStickerCandidate row : rows) {
                if (row.barcode == null || row.barcode.trim().isEmpty()) {
                    target = row;
                    break;
                }
            }
        }
        if (target == null) {
            return;
        }
        target.barcode = code.trim();
        refreshStatus(target);
        paint();
        markUnsaved();
    }

    private void markUnsaved() {
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).markUnsavedEntry();
        }
    }

    private void clearUnsaved() {
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).clearUnsavedEntry();
        }
    }

    private void tell(String message) {
        Fragment parent = getParentFragment();
        if (parent instanceof DsrFragment) {
            ((DsrFragment) parent).onLinesChanged(message);
        }
    }

    private final class RowAdapter extends RecyclerView.Adapter<RowAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_dsr_photo_row, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.bind(rows.get(position));
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        int positionOf(EditText field) {
            for (int i = 0; i < getItemCount(); i++) {
                // Bound holders are unreliable after recycle; fall back to focus tag.
            }
            Object tag = field.getTag();
            if (tag instanceof Integer) {
                return (Integer) tag;
            }
            return -1;
        }

        final class Holder extends RecyclerView.ViewHolder {
            private final TextView itemNumber;
            private final TextView status;
            private final EditText barcode;
            private final EditText price;
            private final LinearLayout discounts;
            private final TextView total;
            private final TextView delete;
            private TextWatcher barcodeWatch;
            private TextWatcher priceWatch;

            Holder(@NonNull View itemView) {
                super(itemView);
                itemNumber = itemView.findViewById(R.id.row_item_number);
                status = itemView.findViewById(R.id.row_status);
                barcode = itemView.findViewById(R.id.row_barcode);
                price = itemView.findViewById(R.id.row_price);
                discounts = itemView.findViewById(R.id.row_discounts);
                total = itemView.findViewById(R.id.row_total);
                delete = itemView.findViewById(R.id.row_delete);
            }

            void bind(DsrStickerCandidate row) {
                int position = getBindingAdapterPosition();
                refreshStatus(row);
                itemNumber.setText(itemView.getContext().getString(
                        R.string.dsr_photo_item_number, position + 1));
                if (row.status == DsrStickerCandidate.Status.OK) {
                    status.setText(R.string.dsr_photo_status_ok);
                    status.setBackgroundResource(R.drawable.bg_badge_ok);
                    status.setTextColor(itemView.getContext().getColor(R.color.green));
                } else if (row.status == DsrStickerCandidate.Status.NEEDS_BARCODE) {
                    status.setText(R.string.dsr_photo_status_barcode);
                    status.setBackgroundResource(R.drawable.bg_badge_amber);
                    status.setTextColor(itemView.getContext().getColor(R.color.await_recon_text));
                } else {
                    status.setText(R.string.dsr_photo_status_price);
                    status.setBackgroundResource(R.drawable.bg_badge_amber);
                    status.setTextColor(itemView.getContext().getColor(R.color.await_recon_text));
                }

                if (barcodeWatch != null) {
                    barcode.removeTextChangedListener(barcodeWatch);
                }
                if (priceWatch != null) {
                    price.removeTextChangedListener(priceWatch);
                }
                barcode.setTag(position);
                barcode.setText(row.barcode == null ? "" : row.barcode);
                barcode.setSelection(barcode.getText().length());
                barcode.setOnFocusChangeListener((v, hasFocus) -> {
                    if (hasFocus) {
                        barcodeFocus = barcode;
                    } else if (barcodeFocus == barcode) {
                        barcodeFocus = null;
                    }
                });
                barcodeWatch = simpleWatch(() -> {
                    row.barcode = barcode.getText() == null ? "" : barcode.getText().toString().trim();
                    refreshStatus(row);
                    paintHeaderOnly();
                    markUnsaved();
                });
                barcode.addTextChangedListener(barcodeWatch);

                String priceText = row.priceCentavos > 0L
                        ? Money.fromCentavos(row.priceCentavos).toPlainString()
                        : "";
                price.setText(priceText);
                price.setBackgroundResource(row.priceCentavos > 0L
                        ? R.drawable.bg_card : R.drawable.bg_field_amber);
                priceWatch = simpleWatch(() -> {
                    row.priceCentavos = parsePrice(price.getText() == null
                            ? "" : price.getText().toString());
                    price.setBackgroundResource(row.priceCentavos > 0L
                            ? R.drawable.bg_card : R.drawable.bg_field_amber);
                    refreshStatus(row);
                    paintRowMoney(row);
                    paintHeaderOnly();
                    markUnsaved();
                });
                price.addTextChangedListener(priceWatch);

                buildDiscounts(row);
                paintRowMoney(row);
                delete.setOnClickListener(v -> {
                    int at = getBindingAdapterPosition();
                    if (at < 0 || at >= rows.size()) {
                        return;
                    }
                    rows.remove(at);
                    paint();
                    markUnsaved();
                });
            }

            private void buildDiscounts(DsrStickerCandidate row) {
                discounts.removeAllViews();
                int margin = Math.round(4f * itemView.getResources().getDisplayMetrics().density);
                for (int pct : discountOptions) {
                    TextView chip = new TextView(itemView.getContext());
                    chip.setText(itemView.getContext().getString(R.string.discount_chip, pct));
                    chip.setPadding(margin * 3, margin * 2, margin * 3, margin * 2);
                    chip.setTextSize(13f);
                    boolean selected = row.discountPct == pct;
                    chip.setBackgroundResource(selected ? R.drawable.bg_field_on : R.drawable.bg_chip);
                    chip.setTextColor(itemView.getContext().getColor(
                            selected ? R.color.primary_dark : R.color.text_primary));
                    chip.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(
                            itemView.getContext(), R.font.roboto_medium));
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    params.setMarginEnd(margin);
                    chip.setLayoutParams(params);
                    int value = pct;
                    chip.setOnClickListener(v -> {
                        row.discountPct = value;
                        buildDiscounts(row);
                        paintRowMoney(row);
                        paintHeaderOnly();
                        markUnsaved();
                    });
                    discounts.addView(chip);
                }
            }

            private void paintRowMoney(DsrStickerCandidate row) {
                long net = row.priceCentavos > 0L
                        ? LineCalculator.line(row.priceCentavos, 1, row.discountPct).netCents
                        : 0L;
                total.setText(Money.toDisplay(net));
            }
        }
    }

    private void paintHeaderOnly() {
        int need = 0;
        long totalCents = 0L;
        for (DsrStickerCandidate row : rows) {
            refreshStatus(row);
            if (row.status != DsrStickerCandidate.Status.OK) {
                need++;
            }
            if (row.priceCentavos > 0L) {
                totalCents += LineCalculator.line(row.priceCentavos, 1, row.discountPct).netCents;
            }
        }
        if (need > 0) {
            summary.setText(getString(R.string.dsr_photo_summary, rows.size(), need,
                    Money.toDisplay(totalCents)));
        } else {
            summary.setText(getString(R.string.dsr_photo_summary_ok, rows.size(),
                    Money.toDisplay(totalCents)));
        }
        boolean ready = canSave();
        hint.setVisibility(ready || rows.isEmpty() ? View.GONE : View.VISIBLE);
        footerSave.setEnabled(ready && !saving);
        footerSave.setText(getString(R.string.dsr_photo_save, rows.size()));
    }

    private static long parsePrice(String raw) {
        if (raw == null) {
            return 0L;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return 0L;
        }
        try {
            return Money.toCentavos(Money.parse(text));
        } catch (IllegalArgumentException e) {
            return 0L;
        }
    }

    private static TextWatcher simpleWatch(Runnable onChange) {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                onChange.run();
            }
        };
    }
}
