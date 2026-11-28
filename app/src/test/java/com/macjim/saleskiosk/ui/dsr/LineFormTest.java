package com.macjim.saleskiosk.ui.dsr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.core.LineCalculator;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.ui.dsr.LineForm.Gate;

import org.junit.Test;

import java.time.LocalDate;
import java.util.List;

public class LineFormTest {

    private final LocalDate today = LocalDate.of(2026, 11, 28);

    @Test
    public void blankManualLineListsTheRequiredFields() {
        List<String> errors = new LineForm().errors(openGate(true, 0, 0));
        assertTrue(errors.contains(LineForm.ERR_BARCODE));
        assertTrue(errors.contains(LineForm.ERR_STOCK));
        assertTrue(errors.contains(LineForm.ERR_BRAND));
        assertTrue(errors.contains(LineForm.ERR_CATEGORY));
        assertTrue(errors.contains(LineForm.ERR_PRICE));
        assertTrue(errors.contains(LineForm.ERR_CUSTOMER));
        assertFalse(errors.contains(LineForm.ERR_QTY));
    }

    @Test
    public void typedLineSavesAsUnknownAndUsesTheCalculator() {
        LineForm form = ready();
        assertTrue(form.errors(openGate(true, 0, 0)).isEmpty());
        SaleLineEntity line = form.toEntity("2026-11-28", "P-018", 50L);
        assertEquals("line-1", line.lineId);
        assertTrue(line.unknownItem);
        assertNull(line.itemId);
        assertEquals("C-1", line.itemName);
        assertEquals("MANUAL", line.entryMethod);
        assertEquals("barcode_kiosk", line.source);
        assertEquals("OLD", line.customerStatus);
        LineCalculator.Amounts amounts = LineCalculator.line(499900L, 2, 10);
        assertEquals(amounts.discountCents, line.discountAmountCents);
        assertEquals(amounts.netCents, line.lineTotalCents);
        assertEquals(50L, line.createdAt);
    }

    @Test
    public void suggestionFillsTheMasterItemAndLeavesTheBarcodeAlone() {
        LineForm form = ready();
        form.barcode = "0000017799132";
        form.applyItem("itm_88213", "C-83-264AM", "C-83-264AM - BR-LV/MED", "MCJIM", "BAG", "Bag", 499900L);
        assertEquals("0000017799132", form.barcode);
        SaleLineEntity line = form.toEntity("2026-11-28", "P-018", 50L);
        assertFalse(line.unknownItem);
        assertEquals("itm_88213", line.itemId);
        assertEquals("C-83-264AM - BR-LV/MED", line.itemName);
        assertEquals(499900L, line.unitPriceCents);
        assertEquals(Long.valueOf(499900L), line.systemPriceCents);
    }

    @Test
    public void otherCategorySavesTextWithoutACode() {
        LineForm form = ready();
        form.otherCategory = true;
        form.categoryCode = "";
        form.categoryName = "";
        assertTrue(form.errors(openGate(true, 0, 0)).contains(LineForm.ERR_CATEGORY));
        form.categoryText = "Coin purse";
        assertFalse(form.errors(openGate(true, 0, 0)).contains(LineForm.ERR_CATEGORY));
        SaleLineEntity line = form.toEntity("2026-11-28", "P-018", 50L);
        assertNull(line.categoryCode);
        assertEquals("Coin purse", line.categoryName);
    }

    @Test
    public void sixtyFifthLineAndTheFortyFirstOpenPromoAreBlocked() {
        LineForm form = ready();
        assertTrue(form.errors(openGate(true, 63, 40)).isEmpty());
        assertTrue(form.errors(openGate(true, 64, 0)).contains(LineForm.ERR_LINES));
        assertTrue(form.errors(openGate(true, 0, 40)).contains(LineForm.ERR_OPEN));
        assertTrue(form.errors(openGate(true, 2, 40)).isEmpty());
    }

    @Test
    public void sentAndClosedPromosAndOldDatesDoNotSave() {
        LineForm form = ready();
        Gate sent = new Gate(true, "SENT", true, 0, 64, 0, 40, today, today, 7);
        assertTrue(form.errors(sent).contains(LineForm.ERR_LOCKED));
        Gate closed = new Gate(true, "CLOSED", false, 1, 64, 0, 40, today, today, 7);
        assertTrue(form.errors(closed).contains(LineForm.ERR_REOPEN));
        Gate old = new Gate(true, "OPEN", false, 0, 64, 0, 40, today.minusDays(8), today, 7);
        assertTrue(form.errors(old).contains(LineForm.ERR_DATE));
    }

    @Test
    public void scannedLineKeepsQtyAtOne() {
        LineForm form = ready();
        form.entryMethod = "SCAN";
        form.qty.setValue(5);
        form.qty.digit('9');
        assertEquals(1, form.quantity());
        SaleLineEntity line = form.toEntity("2026-11-28", "P-018", 50L);
        assertEquals(1, line.qty);
        assertEquals("SCAN", line.entryMethod);
    }

    @Test
    public void pricePadStopsAtTheMaximum() {
        LineForm.PriceDigits price = new LineForm.PriceDigits();
        for (char digit : "99999999".toCharArray()) {
            price.digit(digit);
        }
        price.digit('9');
        assertEquals(Long.valueOf(99999999L), price.cents());
        price.backspace();
        assertEquals(Long.valueOf(9999999L), price.cents());
        price.clear();
        assertNull(price.cents());
    }

    private LineForm ready() {
        LineForm form = new LineForm();
        form.lineId = "line-1";
        form.barcode = "1234567";
        form.stockNo = "C-1";
        form.brandCode = "MCJIM";
        form.categoryCode = "BAG";
        form.categoryName = "Bag";
        form.price.setCents(499900L);
        form.qty.setValue(2);
        form.discountPct = 10;
        form.customerStatus = "OLD";
        form.customerProfile = "M/45/self";
        return form;
    }

    private Gate openGate(boolean adding, int lines, int openEntries) {
        return new Gate(adding, "OPEN", false, lines, 64, openEntries, 40, today, today, 7);
    }
}
