package com.macjim.saleskiosk.ui.report;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.print.PrintManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.pdf.DailyReportPdf;
import com.macjim.saleskiosk.pdf.ReportDocument;
import com.macjim.saleskiosk.pdf.ReportLoader;
import com.macjim.saleskiosk.scanner.ScannerDot;
import com.macjim.saleskiosk.ui.dsr.DatePickSheet;
import com.macjim.saleskiosk.ui.dsr.DsrSnapshot;
import com.macjim.saleskiosk.ui.pin.MasterPinSheet;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Daily report for the selected date. The preview is the PDF itself. */
public class ReportFragment extends Fragment implements DatePickSheet.Host, MasterPinSheet.Host {

    private TextView dateLabel;
    private TextView status;
    private TextView offline;
    private LinearLayout pages;
    private View print;
    private View generate;
    private List<DsrSnapshot.DateChoice> choices = new ArrayList<>();
    private String storeCode = "";
    private String shownDate = "";
    private File file;
    private final List<Bitmap> bitmaps = new ArrayList<>();
    private boolean busy;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_report, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dateLabel = view.findViewById(R.id.report_date);
        status = view.findViewById(R.id.report_status);
        offline = view.findViewById(R.id.offline_label);
        pages = view.findViewById(R.id.report_pages);
        print = view.findViewById(R.id.report_print);
        generate = view.findViewById(R.id.report_generate);
        dateLabel.setOnClickListener(v -> openDates());
        view.findViewById(R.id.report_back).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showHome();
            }
        });
        view.findViewById(R.id.report_close).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showHome();
            }
        });
        generate.setOnClickListener(v -> generate());
        print.setOnClickListener(v -> {
            if (file == null || getChildFragmentManager().findFragmentByTag("master-pin") != null) {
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
        print.setVisibility(canPrint() && file != null ? View.VISIBLE : View.GONE);
        paintDate();
        loadChoices(false);
    }

    @Override
    public void onDestroyView() {
        clearPages();
        super.onDestroyView();
    }

    @Override
    public String storeCode() {
        return storeCode;
    }

    @Override
    public LocalDate selectedDate() {
        return activityDate();
    }

    @Override
    public List<DsrSnapshot.DateChoice> dateChoices() {
        return choices;
    }

    @Override
    public void onDateChosen(LocalDate date) {
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).setSalesDate(date);
        }
        if (!date.toString().equals(shownDate)) {
            file = null;
            status.setText("");
            clearPages();
            print.setVisibility(View.GONE);
        }
        paintDate();
    }

    @Override
    public void onMasterAccepted() {
        if (file == null || !isAdded()) {
            return;
        }
        PrintManager manager = (PrintManager) requireContext().getSystemService(Context.PRINT_SERVICE);
        if (manager == null) {
            return;
        }
        manager.print(getString(R.string.report_title), new PdfPrintAdapter(file), null);
    }

    private void openDates() {
        if (getChildFragmentManager().findFragmentByTag("date") != null) {
            return;
        }
        if (!choices.isEmpty()) {
            new DatePickSheet().show(getChildFragmentManager(), "date");
            return;
        }
        loadChoices(true);
    }

    private void loadChoices(boolean openAfter) {
        boolean network = online();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            List<DsrSnapshot.DateChoice> ready = new ArrayList<>();
            String code = "";
            try {
                ready = DsrSnapshot.dateChoices(locator.database(), locator.clock(), network);
                if (locator.database().configDao().getStore() != null) {
                    code = locator.database().configDao().getStore().storeCode;
                }
            } catch (RuntimeException ignored) {
                ready = new ArrayList<>();
            }
            List<DsrSnapshot.DateChoice> shown = ready;
            String store = code == null ? "" : code;
            locator.executors().main().execute(() -> {
                if (!isAdded()) {
                    return;
                }
                choices = shown;
                storeCode = store;
                TextView chip = getView() == null ? null : getView().findViewById(R.id.store_chip);
                if (chip != null) {
                    chip.setText(store.isEmpty() ? getString(R.string.store_empty) : store);
                }
                if (openAfter && getChildFragmentManager().findFragmentByTag("date") == null) {
                    new DatePickSheet().show(getChildFragmentManager(), "date");
                }
            });
        });
    }

    private void generate() {
        if (busy) {
            return;
        }
        busy = true;
        generate.setEnabled(false);
        LocalDate date = activityDate();
        Context app = requireContext().getApplicationContext();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            ReportDocument document = null;
            File written = null;
            try {
                long now = locator.clock().nowManila().toInstant().toEpochMilli();
                document = ReportLoader.load(locator.database(), date.toString(), now, BuildConfig.VERSION_NAME);
                written = DailyReportPdf.write(app, document);
            } catch (RuntimeException | IOException e) {
                document = null;
            }
            ReportDocument ready = document;
            File pdf = written;
            locator.executors().main().execute(() -> finished(ready, pdf));
        });
    }

    private void finished(ReportDocument document, File pdf) {
        busy = false;
        if (!isAdded()) {
            return;
        }
        generate.setEnabled(true);
        if (document == null || pdf == null || document.body == null) {
            if (getView() != null) {
                Snackbar.make(getView(), R.string.storage_error, Snackbar.LENGTH_LONG).show();
            }
            return;
        }
        file = pdf;
        shownDate = document.businessDate;
        String clock = document.generated.length() >= 16 ? document.generated.substring(11, 16) : "";
        status.setText(getString(R.string.report_status, document.body.lineCount, clock));
        print.setVisibility(canPrint() ? View.VISIBLE : View.GONE);
        render(pdf);
    }

    private void render(File pdf) {
        clearPages();
        int width = pages.getWidth();
        if (width <= 0) {
            width = getResources().getDisplayMetrics().widthPixels - dp(32);
        }
        try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = new PdfRenderer(descriptor)) {
            for (int i = 0; i < renderer.getPageCount(); i++) {
                PdfRenderer.Page page = renderer.openPage(i);
                float scale = width / (float) page.getWidth();
                int height = Math.max(1, Math.round(page.getHeight() * scale));
                Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                Matrix matrix = new Matrix();
                matrix.setScale(scale, scale);
                page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                page.close();
                bitmaps.add(bitmap);
                ImageView image = new ImageView(requireContext());
                image.setImageBitmap(bitmap);
                image.setAdjustViewBounds(true);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                params.bottomMargin = dp(8);
                pages.addView(image, params);
            }
        } catch (IOException | RuntimeException e) {
            if (getView() != null) {
                Snackbar.make(getView(), R.string.storage_error, Snackbar.LENGTH_LONG).show();
            }
        }
    }

    private void clearPages() {
        if (pages != null) {
            pages.removeAllViews();
        }
        for (Bitmap bitmap : bitmaps) {
            bitmap.recycle();
        }
        bitmaps.clear();
    }

    private void paintDate() {
        dateLabel.setText(BusinessDates.headerLabel(activityDate()));
    }

    private boolean canPrint() {
        PackageManager packages = requireContext().getPackageManager();
        Intent intent = new Intent("android.printservice.PrintService");
        List<ResolveInfo> found = packages.queryIntentServices(intent, 0);
        return found != null && !found.isEmpty();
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
