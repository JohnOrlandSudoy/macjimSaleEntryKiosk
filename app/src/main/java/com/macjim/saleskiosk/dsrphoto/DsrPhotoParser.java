package com.macjim.saleskiosk.dsrphoto;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure JVM sticker extraction from ML Kit barcode + OCR hits. No Android types so
 * unit tests run on the desktop JVM. Supports Caravan/McJIM and SM Store stickers.
 */
public final class DsrPhotoParser {

    private static final Pattern THIRTEEN_DIGITS = Pattern.compile("(?<!\\d)(\\d{13})(?!\\d)");
    /** SM printed price: {@code P 1,999.00} / {@code ₱2999.00} / {@code PHP 2499.00}. */
    private static final Pattern SM_PRICE = Pattern.compile(
            "(?:P|₱|PHP)\\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\\.[0-9]{2})?|[0-9]{1,5}(?:\\.[0-9]{2})?)(?![0-9])",
            Pattern.CASE_INSENSITIVE);
    /** Caravan / McJIM code: {@code 985-695-00} or {@code 085-1999-00}. */
    private static final Pattern CARAVAN_PRICE = Pattern.compile(
            "(?:[09]85|\\d{3})[- .]?(\\d{2,5})[- .]?00");

    private static final long MIN_PRICE_CENTAVOS = 50L * 100L;
    private static final long MAX_PRICE_CENTAVOS = 99_999L * 100L;

    private static final String NOTE_NEEDS_PRICE = "Price glare / missing";
    private static final String NOTE_NEEDS_BARCODE = "Barcode glare — scan or type";

    private DsrPhotoParser() {
    }

    /** Axis-aligned box in image pixels (no Android Rect). */
    public static final class Box {
        public final int left;
        public final int top;
        public final int right;
        public final int bottom;

        public Box(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public int width() {
            return Math.max(0, right - left);
        }

        public int height() {
            return Math.max(0, bottom - top);
        }

        public int centerX() {
            return left + width() / 2;
        }

        public int centerY() {
            return top + height() / 2;
        }
    }

    public static final class DetectedBarcode {
        public final String rawValue;
        public final boolean isQr;
        public final Box box;

        public DetectedBarcode(String rawValue, boolean isQr, Box box) {
            this.rawValue = rawValue == null ? "" : rawValue;
            this.isQr = isQr;
            this.box = box == null ? new Box(0, 0, 0, 0) : box;
        }
    }

    public static final class DetectedTextLine {
        public final String text;
        public final Box box;

        public DetectedTextLine(String text, Box box) {
            this.text = text == null ? "" : text;
            this.box = box == null ? new Box(0, 0, 0, 0) : box;
        }
    }

    public static List<DsrStickerCandidate> parse(List<DetectedBarcode> barcodes,
                                                  List<DetectedTextLine> texts,
                                                  int imageWidth,
                                                  int imageHeight) {
        List<DetectedBarcode> safeBarcodes = barcodes == null ? List.of() : barcodes;
        List<DetectedTextLine> safeTexts = texts == null ? List.of() : texts;

        List<NormalizedBarcode> normalized = new ArrayList<>();
        for (DetectedBarcode hit : safeBarcodes) {
            String digits = extractBarcodeDigits(hit.rawValue);
            if (digits.isEmpty()) {
                continue;
            }
            normalized.add(new NormalizedBarcode(digits, hit.isQr, hit.box));
        }
        List<NormalizedBarcode> unique = dedupeNearbySameValue(normalized);
        List<StickerGroup> groups = mergeDualBarcodeStickers(unique);

        List<PricedText> priced = new ArrayList<>();
        for (DetectedTextLine line : safeTexts) {
            Long cents = parsePriceCentavos(line.text);
            if (cents != null) {
                priced.add(new PricedText(cents, line.box));
            }
        }

        Set<Integer> usedPriceIndexes = new HashSet<>();
        List<Working> working = new ArrayList<>();

        for (StickerGroup group : groups) {
            int bestIndex = -1;
            long bestDistance = Long.MAX_VALUE;
            for (int i = 0; i < priced.size(); i++) {
                if (usedPriceIndexes.contains(i)) {
                    continue;
                }
                PricedText price = priced.get(i);
                if (!nearAnyBarcode(group, price.box)) {
                    continue;
                }
                long distance = Math.min(
                        centerDistanceSq(group.primary.box, price.box),
                        group.secondary == null
                                ? Long.MAX_VALUE
                                : centerDistanceSq(group.secondary.box, price.box));
                if (distance < bestDistance) {
                    bestDistance = distance;
                    bestIndex = i;
                }
            }

            Working row = new Working();
            row.barcode = group.primary.digits;
            row.cx = group.anchorX();
            row.cy = group.anchorY();
            if (bestIndex >= 0) {
                usedPriceIndexes.add(bestIndex);
                row.priceCentavos = priced.get(bestIndex).centavos;
                row.status = DsrStickerCandidate.Status.OK;
                row.note = "";
            } else {
                row.priceCentavos = 0L;
                row.status = DsrStickerCandidate.Status.NEEDS_PRICE;
                row.note = NOTE_NEEDS_PRICE;
            }
            working.add(row);
        }

        for (int i = 0; i < priced.size(); i++) {
            if (usedPriceIndexes.contains(i)) {
                continue;
            }
            PricedText orphan = priced.get(i);
            Working row = new Working();
            row.barcode = "";
            row.priceCentavos = orphan.centavos;
            row.cx = orphan.box.centerX();
            row.cy = orphan.box.centerY();
            row.status = DsrStickerCandidate.Status.NEEDS_BARCODE;
            row.note = NOTE_NEEDS_BARCODE;
            working.add(row);
        }

        working.sort(Comparator
                .comparingInt((Working w) -> w.cy)
                .thenComparingInt(w -> w.cx));

        List<DsrStickerCandidate> out = new ArrayList<>(working.size());
        for (Working row : working) {
            out.add(new DsrStickerCandidate(
                    row.barcode,
                    row.priceCentavos,
                    0,
                    "UNKNOWN",
                    row.status,
                    row.note));
        }
        return out;
    }

    /** Prefer a contiguous 13-digit code; otherwise keep a compact 8–14 digit payload. */
    static String extractBarcodeDigits(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        Matcher thirteen = THIRTEEN_DIGITS.matcher(raw);
        if (thirteen.find()) {
            return thirteen.group(1);
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() == 13) {
            return digits;
        }
        if (digits.length() >= 8 && digits.length() <= 14) {
            return digits;
        }
        return "";
    }

    /**
     * Parses SM printed prices and Caravan/McJIM price codes. Rejects values outside
     * ₱50–₱99,999 so dates / store codes / raw barcodes are ignored.
     */
    static Long parsePriceCentavos(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        String trimmed = text.trim();
        if (looksLikeDate(trimmed) || looksLikeBareBarcode(trimmed)) {
            return null;
        }

        Matcher sm = SM_PRICE.matcher(trimmed);
        if (sm.find()) {
            Long cents = pesosToCentavos(sm.group(1));
            if (cents != null && inPriceRange(cents)) {
                return cents;
            }
        }

        String normalized = normalizeOcrDigits(trimmed);
        Matcher caravan = CARAVAN_PRICE.matcher(normalized);
        if (caravan.find()) {
            try {
                long pesos = Long.parseLong(caravan.group(1));
                long cents = pesos * 100L;
                if (inPriceRange(cents)) {
                    return cents;
                }
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    static String normalizeOcrDigits(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case 'O':
                case 'o':
                    out.append('0');
                    break;
                case 'I':
                case 'l':
                    out.append('1');
                    break;
                case 'S':
                case 's':
                    out.append('5');
                    break;
                default:
                    out.append(c);
                    break;
            }
        }
        return out.toString();
    }

    static boolean isCaravanBarcode(String digits) {
        return digits != null && digits.length() == 13 && digits.startsWith("000000");
    }

    private static Long pesosToCentavos(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String cleaned = raw.replace(",", "").trim();
        try {
            if (cleaned.contains(".")) {
                int dot = cleaned.indexOf('.');
                String whole = cleaned.substring(0, dot);
                String frac = cleaned.substring(dot + 1);
                if (whole.isEmpty() || frac.length() != 2) {
                    return null;
                }
                long pesos = Long.parseLong(whole);
                long cents = Long.parseLong(frac);
                return pesos * 100L + cents;
            }
            return Long.parseLong(cleaned) * 100L;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean inPriceRange(long centavos) {
        return centavos >= MIN_PRICE_CENTAVOS && centavos <= MAX_PRICE_CENTAVOS;
    }

    private static boolean looksLikeDate(String text) {
        return text.matches(".*\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}.*");
    }

    private static boolean looksLikeBareBarcode(String text) {
        String digits = text.replaceAll("\\D", "");
        return digits.length() == 13 && text.replaceAll("\\s", "").equals(digits);
    }

    private static List<NormalizedBarcode> dedupeNearbySameValue(List<NormalizedBarcode> input) {
        List<NormalizedBarcode> remaining = new ArrayList<>(input);
        List<NormalizedBarcode> out = new ArrayList<>();
        while (!remaining.isEmpty()) {
            NormalizedBarcode first = remaining.remove(0);
            List<NormalizedBarcode> cluster = new ArrayList<>();
            cluster.add(first);
            for (int i = remaining.size() - 1; i >= 0; i--) {
                NormalizedBarcode other = remaining.get(i);
                if (Objects.equals(first.digits, other.digits) && nearbySameValue(first.box, other.box)) {
                    cluster.add(other);
                    remaining.remove(i);
                }
            }
            out.add(pickPreferredSameValue(cluster));
        }
        return out;
    }

    private static NormalizedBarcode pickPreferredSameValue(List<NormalizedBarcode> cluster) {
        for (NormalizedBarcode row : cluster) {
            if (!row.isQr) {
                return row;
            }
        }
        return cluster.get(0);
    }

    /**
     * SM dual-barcode sticker: Caravan {@code 000000…} + SM {@code 204…} in the same column.
     * Prefer Caravan digits; keep SM-only stickers when Caravan was not decoded.
     */
    private static List<StickerGroup> mergeDualBarcodeStickers(List<NormalizedBarcode> input) {
        List<NormalizedBarcode> remaining = new ArrayList<>(input);
        List<StickerGroup> out = new ArrayList<>();
        while (!remaining.isEmpty()) {
            NormalizedBarcode first = remaining.remove(0);
            NormalizedBarcode partner = null;
            int partnerIndex = -1;
            for (int i = 0; i < remaining.size(); i++) {
                NormalizedBarcode other = remaining.get(i);
                if (dualBarcodePair(first, other) && verticallyAlignedSameSticker(first.box, other.box)) {
                    partner = other;
                    partnerIndex = i;
                    break;
                }
            }
            if (partner != null) {
                remaining.remove(partnerIndex);
                NormalizedBarcode caravan = isCaravanBarcode(first.digits) ? first : partner;
                NormalizedBarcode sm = caravan == first ? partner : first;
                out.add(new StickerGroup(caravan, sm));
            } else {
                out.add(new StickerGroup(first, null));
            }
        }
        return out;
    }

    private static boolean dualBarcodePair(NormalizedBarcode a, NormalizedBarcode b) {
        boolean aCaravan = isCaravanBarcode(a.digits);
        boolean bCaravan = isCaravanBarcode(b.digits);
        return aCaravan != bCaravan;
    }

    private static boolean verticallyAlignedSameSticker(Box a, Box b) {
        int bh = Math.max(1, Math.max(a.height(), b.height()));
        int bw = Math.max(1, Math.max(a.width(), b.width()));
        int dx = Math.abs(a.centerX() - b.centerX());
        int dy = Math.abs(a.centerY() - b.centerY());
        return dx <= bw && dy > 0 && dy <= (int) (bh * 2.5f);
    }

    private static boolean nearbySameValue(Box a, Box b) {
        int scale = Math.max(1, Math.max(
                Math.max(a.width(), a.height()),
                Math.max(b.width(), b.height())));
        long thresh = (long) scale * 2L;
        return centerDistanceSq(a, b) <= thresh * thresh;
    }

    private static boolean nearAnyBarcode(StickerGroup group, Box text) {
        if (inStickerNeighborhood(group.primary.box, text)) {
            return true;
        }
        return group.secondary != null && inStickerNeighborhood(group.secondary.box, text);
    }

    /**
     * Price sits under (or slightly above/beside) the barcode. Vertical window:
     * 1.5× height above and 2.5× height below; horizontal ± barcode width.
     */
    private static boolean inStickerNeighborhood(Box barcode, Box text) {
        int bw = Math.max(barcode.width(), 1);
        int bh = Math.max(barcode.height(), 1);
        int left = barcode.left - bw;
        int right = barcode.right + bw;
        int top = barcode.top - (int) (bh * 1.5f);
        int bottom = barcode.bottom + (int) (bh * 2.5f);
        int cx = text.centerX();
        int cy = text.centerY();
        return cx >= left && cx <= right && cy >= top && cy <= bottom;
    }

    private static long centerDistanceSq(Box a, Box b) {
        long dx = (long) a.centerX() - b.centerX();
        long dy = (long) a.centerY() - b.centerY();
        return dx * dx + dy * dy;
    }

    private static final class NormalizedBarcode {
        final String digits;
        final boolean isQr;
        final Box box;

        NormalizedBarcode(String digits, boolean isQr, Box box) {
            this.digits = digits;
            this.isQr = isQr;
            this.box = box;
        }
    }

    private static final class StickerGroup {
        final NormalizedBarcode primary;
        final NormalizedBarcode secondary;

        StickerGroup(NormalizedBarcode primary, NormalizedBarcode secondary) {
            this.primary = primary;
            this.secondary = secondary;
        }

        int anchorX() {
            return primary.box.centerX();
        }

        int anchorY() {
            if (secondary == null) {
                return primary.box.centerY();
            }
            return Math.min(primary.box.centerY(), secondary.box.centerY());
        }
    }

    private static final class PricedText {
        final long centavos;
        final Box box;

        PricedText(long centavos, Box box) {
            this.centavos = centavos;
            this.box = box;
        }
    }

    private static final class Working {
        String barcode = "";
        long priceCentavos;
        int cx;
        int cy;
        DsrStickerCandidate.Status status = DsrStickerCandidate.Status.NEEDS_BARCODE;
        String note = "";
    }
}
