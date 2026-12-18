package com.macjim.saleskiosk.dsrphoto;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.exifinterface.media.ExifInterface;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.macjim.saleskiosk.core.AppExecutors;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.dsrphoto.DsrPhotoParser.Box;
import com.macjim.saleskiosk.dsrphoto.DsrPhotoParser.DetectedBarcode;
import com.macjim.saleskiosk.dsrphoto.DsrPhotoParser.DetectedTextLine;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Offline ML Kit wrapper: load a capture URI, run barcode + OCR (full image +
 * overlapping tiles), parse stickers, then optionally delete the temp file under
 * {@code cache/dsr_photos/}.
 */
public final class DsrPhotoAnalyzer {

    public static final String CACHE_DIR = "dsr_photos";
    private static final int MAX_DIMENSION = 3072;
    private static final float TILE_OVERLAP = 0.20f;
    private static final long ML_TIMEOUT_SEC = 60L;

    public interface Callback {
        void onDone(Result<List<DsrStickerCandidate>> result);
    }

    private final Context appContext;
    private final AppExecutors executors;

    public DsrPhotoAnalyzer(Context context, AppExecutors executors) {
        this.appContext = context.getApplicationContext();
        this.executors = executors;
    }

    /** Runs on disk-IO; delivers the result on the main executor. */
    public void analyze(Uri uri, boolean deleteWhenDone, Callback callback) {
        executors.diskIO().execute(() -> {
            Result<List<DsrStickerCandidate>> result;
            try {
                result = analyzeBlocking(uri);
            } catch (Exception e) {
                result = Result.fail("analyze");
            } finally {
                if (deleteWhenDone) {
                    deleteTempCapture(uri);
                }
            }
            Result<List<DsrStickerCandidate>> delivered = result;
            executors.main().execute(() -> callback.onDone(delivered));
        });
    }

    Result<List<DsrStickerCandidate>> analyzeBlocking(Uri uri) throws Exception {
        if (uri == null) {
            return Result.fail("uri");
        }
        Bitmap bitmap = loadOrientedBitmap(uri);
        if (bitmap == null) {
            return Result.fail("decode");
        }
        try {
            return Result.ok(recognize(bitmap));
        } finally {
            if (!bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
    }

    private List<DsrStickerCandidate> recognize(Bitmap bitmap) throws Exception {
        BarcodeScannerOptions options = new BarcodeScannerOptions.Builder()
                .setBarcodeFormats(
                        Barcode.FORMAT_CODE_128,
                        Barcode.FORMAT_CODE_39,
                        Barcode.FORMAT_EAN_13,
                        Barcode.FORMAT_EAN_8,
                        Barcode.FORMAT_UPC_A,
                        Barcode.FORMAT_ITF,
                        Barcode.FORMAT_QR_CODE)
                .build();

        BarcodeScanner scanner = BarcodeScanning.getClient(options);
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            List<DetectedBarcode> detectedBarcodes = scanBarcodesFullAndTiles(bitmap, scanner);
            List<DetectedTextLine> lines = ocrLines(bitmap, recognizer, 0, 0);

            List<DsrStickerCandidate> first = DsrPhotoParser.parse(
                    detectedBarcodes, lines, bitmap.getWidth(), bitmap.getHeight());
            if (!needsCropOcr(first)) {
                return first;
            }

            List<DetectedTextLine> enriched = new ArrayList<>(lines);
            for (DetectedBarcode barcode : detectedBarcodes) {
                if (!barcodeNeedsPrice(barcode, first)) {
                    continue;
                }
                Box neighborhood = expandNeighborhood(barcode.box, bitmap.getWidth(), bitmap.getHeight());
                Bitmap crop = safeCrop(bitmap, neighborhood);
                if (crop == null) {
                    continue;
                }
                try {
                    enriched.addAll(ocrLines(crop, recognizer, neighborhood.left, neighborhood.top));
                } finally {
                    if (!crop.isRecycled()) {
                        crop.recycle();
                    }
                }
            }
            return DsrPhotoParser.parse(
                    detectedBarcodes, enriched, bitmap.getWidth(), bitmap.getHeight());
        } finally {
            scanner.close();
            recognizer.close();
        }
    }

    private List<DetectedBarcode> scanBarcodesFullAndTiles(Bitmap bitmap, BarcodeScanner scanner)
            throws Exception {
        Map<String, DetectedBarcode> deduped = new LinkedHashMap<>();
        addBarcodes(deduped, scanBarcodes(bitmap, scanner, 0, 0));

        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int tileW = Math.max(1, Math.round(width / (2f - TILE_OVERLAP)));
        int tileH = Math.max(1, Math.round(height / (2f - TILE_OVERLAP)));
        int stepX = Math.max(1, Math.round(tileW * (1f - TILE_OVERLAP)));
        int stepY = Math.max(1, Math.round(tileH * (1f - TILE_OVERLAP)));

        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 2; col++) {
                int left = Math.min(col * stepX, Math.max(0, width - tileW));
                int top = Math.min(row * stepY, Math.max(0, height - tileH));
                int right = Math.min(left + tileW, width);
                int bottom = Math.min(top + tileH, height);
                if (right <= left || bottom <= top) {
                    continue;
                }
                Bitmap tile = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top);
                try {
                    addBarcodes(deduped, scanBarcodes(tile, scanner, left, top));
                } finally {
                    if (!tile.isRecycled()) {
                        tile.recycle();
                    }
                }
            }
        }
        return new ArrayList<>(deduped.values());
    }

    private static void addBarcodes(Map<String, DetectedBarcode> into, List<DetectedBarcode> hits) {
        for (DetectedBarcode hit : hits) {
            String digits = DsrPhotoParser.extractBarcodeDigits(hit.rawValue);
            if (digits.isEmpty()) {
                continue;
            }
            String key = digits + "@" + (hit.box.centerX() / 40) + "," + (hit.box.centerY() / 40);
            DetectedBarcode existing = into.get(key);
            if (existing == null) {
                into.put(key, hit);
                continue;
            }
            // Prefer non-QR and the larger box when the same code is seen twice nearby.
            boolean preferNew = (!hit.isQr && existing.isQr)
                    || (hit.isQr == existing.isQr
                    && hit.box.width() * hit.box.height() > existing.box.width() * existing.box.height());
            if (preferNew) {
                into.put(key, hit);
            }
        }
    }

    private List<DetectedBarcode> scanBarcodes(Bitmap bitmap, BarcodeScanner scanner,
                                               int offsetX, int offsetY) throws Exception {
        InputImage image = InputImage.fromBitmap(bitmap, 0);
        List<Barcode> barcodes = Tasks.await(scanner.process(image), ML_TIMEOUT_SEC, TimeUnit.SECONDS);
        List<DetectedBarcode> out = new ArrayList<>();
        if (barcodes == null) {
            return out;
        }
        for (Barcode barcode : barcodes) {
            String raw = barcode.getRawValue();
            if (raw == null || raw.isEmpty()) {
                continue;
            }
            Rect bounds = barcode.getBoundingBox();
            Box box = bounds == null
                    ? new Box(offsetX, offsetY, offsetX, offsetY)
                    : new Box(bounds.left + offsetX, bounds.top + offsetY,
                    bounds.right + offsetX, bounds.bottom + offsetY);
            boolean qr = barcode.getFormat() == Barcode.FORMAT_QR_CODE;
            out.add(new DetectedBarcode(raw, qr, box));
        }
        return out;
    }

    private List<DetectedTextLine> ocrLines(Bitmap bitmap, TextRecognizer recognizer,
                                            int offsetX, int offsetY) throws Exception {
        InputImage image = InputImage.fromBitmap(bitmap, 0);
        Text text = Tasks.await(recognizer.process(image), ML_TIMEOUT_SEC, TimeUnit.SECONDS);
        List<DetectedTextLine> lines = new ArrayList<>();
        if (text == null) {
            return lines;
        }
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                String value = line.getText();
                if (value == null || value.isEmpty()) {
                    continue;
                }
                Rect bounds = line.getBoundingBox();
                Box box = bounds == null
                        ? new Box(offsetX, offsetY, offsetX, offsetY)
                        : new Box(bounds.left + offsetX, bounds.top + offsetY,
                        bounds.right + offsetX, bounds.bottom + offsetY);
                lines.add(new DetectedTextLine(value, box));
            }
        }
        return lines;
    }

    private static boolean needsCropOcr(List<DsrStickerCandidate> rows) {
        if (rows == null) {
            return false;
        }
        for (DsrStickerCandidate row : rows) {
            if (row != null && row.status == DsrStickerCandidate.Status.NEEDS_PRICE
                    && row.barcode != null && !row.barcode.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static boolean barcodeNeedsPrice(DetectedBarcode barcode, List<DsrStickerCandidate> rows) {
        String digits = DsrPhotoParser.extractBarcodeDigits(barcode.rawValue);
        if (digits.isEmpty() || rows == null) {
            return false;
        }
        for (DsrStickerCandidate row : rows) {
            if (row == null) {
                continue;
            }
            if (digits.equals(row.barcode) && row.status == DsrStickerCandidate.Status.NEEDS_PRICE) {
                return true;
            }
        }
        return false;
    }

    private static Box expandNeighborhood(Box barcode, int imageWidth, int imageHeight) {
        int bw = Math.max(barcode.width(), 1);
        int bh = Math.max(barcode.height(), 1);
        int left = Math.max(0, barcode.left - bw);
        int top = Math.max(0, barcode.top - (int) (bh * 1.5f));
        int right = Math.min(imageWidth, barcode.right + bw);
        int bottom = Math.min(imageHeight, barcode.bottom + (int) (bh * 2.5f));
        return new Box(left, top, right, bottom);
    }

    @Nullable
    private static Bitmap safeCrop(Bitmap source, Box box) {
        int left = Math.max(0, box.left);
        int top = Math.max(0, box.top);
        int right = Math.min(source.getWidth(), box.right);
        int bottom = Math.min(source.getHeight(), box.bottom);
        if (right <= left || bottom <= top) {
            return null;
        }
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top);
    }

    @Nullable
    private Bitmap loadOrientedBitmap(Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = appContext.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }

        int sample = 1;
        int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
        while (maxSide / sample > MAX_DIMENSION) {
            sample *= 2;
        }

        BitmapFactory.Options decode = new BitmapFactory.Options();
        decode.inSampleSize = sample;
        Bitmap bitmap;
        try (InputStream in = appContext.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            bitmap = BitmapFactory.decodeStream(in, null, decode);
        }
        if (bitmap == null) {
            return null;
        }

        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream in = appContext.getContentResolver().openInputStream(uri)) {
            if (in != null) {
                ExifInterface exif = new ExifInterface(in);
                orientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            }
        }
        return applyExifOrientation(bitmap, orientation);
    }

    private static Bitmap applyExifOrientation(Bitmap source, int orientation) {
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.setScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.setRotate(180f);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.setScale(1f, -1f);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.setRotate(90f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.setRotate(90f);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.setRotate(-90f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.setRotate(-90f);
                break;
            case ExifInterface.ORIENTATION_NORMAL:
            default:
                return source;
        }
        Bitmap rotated = Bitmap.createBitmap(
                source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
        if (rotated != source && !source.isRecycled()) {
            source.recycle();
        }
        return rotated;
    }

    /** Deletes a capture only when it lives under the app cache {@code dsr_photos} folder. */
    public void deleteTempCapture(@Nullable Uri uri) {
        if (uri == null) {
            return;
        }
        File file = uriToCacheFile(uri);
        if (file != null) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Nullable
    private File uriToCacheFile(Uri uri) {
        String scheme = uri.getScheme();
        if ("file".equalsIgnoreCase(scheme) && uri.getPath() != null) {
            File file = new File(uri.getPath());
            return isUnderDsrCache(file) ? file : null;
        }
        if ("content".equalsIgnoreCase(scheme)) {
            File dir = new File(appContext.getCacheDir(), CACHE_DIR);
            String last = uri.getLastPathSegment();
            if (last == null || last.isEmpty()) {
                return null;
            }
            File file = new File(dir, last);
            return isUnderDsrCache(file) ? file : null;
        }
        return null;
    }

    private boolean isUnderDsrCache(File file) {
        try {
            File dir = new File(appContext.getCacheDir(), CACHE_DIR);
            String parent = file.getCanonicalFile().getParentFile() == null
                    ? ""
                    : file.getCanonicalFile().getParentFile().getCanonicalPath();
            return parent.equals(dir.getCanonicalPath());
        } catch (IOException e) {
            return false;
        }
    }

    /** Creates an empty JPEG under cache/dsr_photos for a future camera capture (Step 3B). */
    public static File createTempCaptureFile(Context context) throws IOException {
        File dir = new File(context.getApplicationContext().getCacheDir(), CACHE_DIR);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("dsr_photos");
        }
        return File.createTempFile("dsr_", ".jpg", dir);
    }
}
