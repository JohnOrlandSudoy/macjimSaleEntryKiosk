package com.macjim.saleskiosk.pdf;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import androidx.core.content.res.ResourcesCompat;

import com.macjim.saleskiosk.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Writes one daily report over the previous file for that store and date. */
public final class DailyReportPdf {

    private DailyReportPdf() {
    }

    public static File write(Context context, ReportDocument document) throws IOException {
        File dir = new File(context.getFilesDir(), "reports");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("reports");
        }
        String store = document.storeCode == null || document.storeCode.isEmpty() ? "STORE" : document.storeCode;
        String date = document.businessDate == null ? "" : document.businessDate;
        File file = new File(dir, "DSR_" + store + "_" + date + ".pdf");
        Typeface regular = font(context, R.font.roboto_regular, Typeface.SANS_SERIF);
        Typeface bold = font(context, R.font.roboto_bold, Typeface.DEFAULT_BOLD);
        PdfDocument pdf = new PdfDocument();
        try {
            PdfLayout.draw(pdf, document, regular, bold);
            try (FileOutputStream out = new FileOutputStream(file)) {
                pdf.writeTo(out);
            }
        } finally {
            pdf.close();
        }
        return file;
    }

    private static Typeface font(Context context, int id, Typeface fallback) {
        try {
            Typeface face = ResourcesCompat.getFont(context, id);
            return face == null ? fallback : face;
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
