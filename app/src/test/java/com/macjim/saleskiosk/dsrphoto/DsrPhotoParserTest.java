package com.macjim.saleskiosk.dsrphoto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.dsrphoto.DsrPhotoParser.Box;
import com.macjim.saleskiosk.dsrphoto.DsrPhotoParser.DetectedBarcode;
import com.macjim.saleskiosk.dsrphoto.DsrPhotoParser.DetectedTextLine;
import com.macjim.saleskiosk.dsrphoto.DsrStickerCandidate.Status;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class DsrPhotoParserTest {

    private static final int W = 1000;
    private static final int H = 1000;

    @Test
    public void caravanSticker695() {
        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Collections.singletonList(barcode("0000001707846", false, box(100, 100, 220, 140))),
                Collections.singletonList(text("985-695-00-2", box(110, 150, 210, 180))),
                W, H);

        assertEquals(1, rows.size());
        assertEquals("0000001707846", rows.get(0).barcode);
        assertEquals(69500L, rows.get(0).priceCentavos);
        assertEquals(Status.OK, rows.get(0).status);
        assertEquals("UNKNOWN", rows.get(0).category);
    }

    @Test
    public void caravanSticker1699() {
        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Collections.singletonList(barcode("0000001692764", false, box(100, 100, 220, 140))),
                Collections.singletonList(text("985-1699-00-6", box(110, 150, 230, 180))),
                W, H);

        assertEquals(1, rows.size());
        assertEquals("0000001692764", rows.get(0).barcode);
        assertEquals(169900L, rows.get(0).priceCentavos);
        assertEquals(Status.OK, rows.get(0).status);
    }

    @Test
    public void caravan085PriceCode() {
        Long cents = DsrPhotoParser.parsePriceCentavos("085-1999-00-1");
        assertEquals(Long.valueOf(199900L), cents);

        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Collections.singletonList(barcode("0000001826920", false, box(100, 100, 220, 140))),
                Collections.singletonList(text("085-1999-00-1", box(110, 150, 230, 180))),
                W, H);
        assertEquals(1, rows.size());
        assertEquals(199900L, rows.get(0).priceCentavos);
        assertEquals(Status.OK, rows.get(0).status);
    }

    @Test
    public void smStorePrintedPrices() {
        assertEquals(Long.valueOf(199900L), DsrPhotoParser.parsePriceCentavos("P 1,999.00"));
        assertEquals(Long.valueOf(299900L), DsrPhotoParser.parsePriceCentavos("P 2,999.00"));
        assertEquals(Long.valueOf(249900L), DsrPhotoParser.parsePriceCentavos("P 2,499.00"));

        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Arrays.asList(
                        barcode("2048602812438", false, box(100, 100, 240, 140)),
                        barcode("2048602812999", false, box(500, 100, 640, 140))),
                Arrays.asList(
                        text("P 1,999.00", box(110, 155, 220, 185)),
                        text("P 2,999.00", box(510, 155, 620, 185))),
                W, H);

        assertEquals(2, rows.size());
        assertEquals("2048602812438", rows.get(0).barcode);
        assertEquals(199900L, rows.get(0).priceCentavos);
        assertEquals(Status.OK, rows.get(0).status);
        assertEquals("2048602812999", rows.get(1).barcode);
        assertEquals(299900L, rows.get(1).priceCentavos);
        assertEquals(Status.OK, rows.get(1).status);
    }

    @Test
    public void dualBarcodeSmStickerMergesToCaravan() {
        // Caravan above, SM barcode below, printed price under SM barcode.
        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Arrays.asList(
                        barcode("0000001826920", false, box(100, 80, 240, 120)),
                        barcode("2048602812438", false, box(105, 150, 245, 190))),
                Collections.singletonList(text("P 1,999.00", box(110, 200, 230, 230))),
                W, H);

        assertEquals(1, rows.size());
        assertEquals("0000001826920", rows.get(0).barcode);
        assertEquals(199900L, rows.get(0).priceCentavos);
        assertEquals(Status.OK, rows.get(0).status);
    }

    @Test
    public void ocrTypoToleranceForPrice() {
        Long cents = DsrPhotoParser.parsePriceCentavos("985-695-OO-2");
        assertEquals(Long.valueOf(69500L), cents);

        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Collections.singletonList(barcode("0000001707846", false, box(100, 100, 220, 140))),
                Collections.singletonList(text("985-695-OO-2", box(110, 150, 210, 180))),
                W, H);
        assertEquals(1, rows.size());
        assertEquals(69500L, rows.get(0).priceCentavos);
        assertEquals(Status.OK, rows.get(0).status);
    }

    @Test
    public void missingPriceNeedsPrice() {
        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Collections.singletonList(barcode("0000001707846", false, box(100, 100, 220, 140))),
                Collections.emptyList(),
                W, H);

        assertEquals(1, rows.size());
        assertEquals("0000001707846", rows.get(0).barcode);
        assertEquals(0L, rows.get(0).priceCentavos);
        assertEquals(Status.NEEDS_PRICE, rows.get(0).status);
        assertTrue(rows.get(0).note.toLowerCase().contains("price"));
    }

    @Test
    public void orphanPriceNeedsBarcode() {
        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Collections.emptyList(),
                Collections.singletonList(text("985-495-00-6", box(120, 160, 220, 190))),
                W, H);

        assertEquals(1, rows.size());
        assertEquals("", rows.get(0).barcode);
        assertEquals(49500L, rows.get(0).priceCentavos);
        assertEquals(Status.NEEDS_BARCODE, rows.get(0).status);
        assertTrue(rows.get(0).note.toLowerCase().contains("barcode"));
    }

    @Test
    public void oneDimensionalAndQrDuplicateCollapse() {
        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Arrays.asList(
                        barcode("0000001707846", false, box(100, 100, 220, 140)),
                        barcode("SKU:0000001707846", true, box(105, 95, 215, 205))),
                Collections.singletonList(text("985-695-00-2", box(110, 150, 210, 180))),
                W, H);

        assertEquals(1, rows.size());
        assertEquals("0000001707846", rows.get(0).barcode);
        assertEquals(69500L, rows.get(0).priceCentavos);
        assertEquals(Status.OK, rows.get(0).status);
    }

    @Test
    public void sortTopToBottomThenLeftToRight() {
        List<DsrStickerCandidate> rows = DsrPhotoParser.parse(
                Arrays.asList(
                        barcode("0000000000004", false, box(700, 700, 760, 730)),
                        barcode("0000000000001", false, box(100, 100, 160, 130)),
                        barcode("0000000000003", false, box(100, 700, 160, 730)),
                        barcode("0000000000002", false, box(700, 100, 760, 130))),
                Arrays.asList(
                        text("985-100-00-1", box(110, 140, 170, 165)),
                        text("985-200-00-1", box(710, 140, 770, 165)),
                        text("985-300-00-1", box(110, 740, 170, 765)),
                        text("985-400-00-1", box(710, 740, 770, 765))),
                W, H);

        assertEquals(4, rows.size());
        assertEquals("0000000000001", rows.get(0).barcode);
        assertEquals("0000000000002", rows.get(1).barcode);
        assertEquals("0000000000003", rows.get(2).barcode);
        assertEquals("0000000000004", rows.get(3).barcode);
    }

    @Test
    public void rejectsDatesAndOutOfRangeAsPrices() {
        assertEquals(null, DsrPhotoParser.parsePriceCentavos("04/21/26"));
        assertEquals(null, DsrPhotoParser.parsePriceCentavos("0000001707846"));
        assertEquals(null, DsrPhotoParser.parsePriceCentavos("P 10.00"));
        assertEquals(null, DsrPhotoParser.parsePriceCentavos("P 100000.00"));
    }

    @Test
    public void qrPayloadExtractsThirteenDigits() {
        assertEquals("0000001707846",
                DsrPhotoParser.extractBarcodeDigits("https://mcjim.example/i/0000001707846"));
    }

    private static DetectedBarcode barcode(String raw, boolean qr, Box box) {
        return new DetectedBarcode(raw, qr, box);
    }

    private static DetectedTextLine text(String value, Box box) {
        return new DetectedTextLine(value, box);
    }

    private static Box box(int left, int top, int right, int bottom) {
        return new Box(left, top, right, bottom);
    }
}
