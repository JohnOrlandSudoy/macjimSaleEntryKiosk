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
    public void blankLineNeedsBarcodeAndPrice() {
        List<String> errors = new LineForm().errors(openGate(true, 0, 0));
        assertTrue(errors.contains(LineForm.ERR_BARCODE));
        assertTrue(errors.contains(LineForm.ERR_PRICE));
        assertFalse(errors.contains(LineForm.ERR_STOCK));
        assertFalse(errors.contains(LineForm.ERR_CUSTOMER));
    }

    @Test
    public void typedLineSavesQtyOneAndUsesTheCalculator() {
        LineForm form = ready();
        assertTrue(form.errors(openGate(true, 0, 0)).isEmpty());
        SaleLineEntity line = form.toEntity("2026-11-28", "P-018", 50L);
        assertEquals("line-1", line.lineId);
        assertTrue(line.unknownItem);
        assertNull(line.itemId);
        assertEquals(1, line.qty);
        LineCalculator.Amounts amounts = LineCalculator.line(499900L, 1, 20);
        assertEquals(amounts.discountCents, line.discountAmountCents);
        assertEquals(amounts.netCents, line.lineTotalCents);
    }

    @Test
    public void barcodeOverTwentyCharsFails() {
        LineForm form = ready();
        form.barcode = "123456789012345678901";
        assertTrue(form.errors(openGate(true, 0, 0)).contains(LineForm.ERR_BARCODE));
    }

    @Test
    public void shouldFocusPriceWhenBarcodeIsThirteenDigits() {
        assertTrue(LineForm.shouldFocusPrice("0000017799132"));
        assertFalse(LineForm.shouldFocusPrice("123"));
        assertFalse(LineForm.shouldFocusPrice(null));
    }

    @Test
    public void quantityIsAlwaysOne() {
        LineForm form = ready();
        form.entryMethod = "SCAN";
        form.qty.setValue(9);
        assertEquals(1, form.quantity());
    }

    @Test
    public void sixtyFifthLineAndTheFortyFirstOpenPromoAreBlocked() {
        LineForm form = ready();
        assertTrue(form.errors(openGate(true, 63, 40)).isEmpty());
        assertTrue(form.errors(openGate(true, 64, 0)).contains(LineForm.ERR_LINES));
        assertTrue(form.errors(openGate(true, 0, 40)).contains(LineForm.ERR_OPEN));
    }

    @Test
    public void sentAndClosedPromosAndOldDatesDoNotSave() {
        LineForm form = ready();
        Gate sent = new Gate(true, "SENT", true, 0, 64, 0, 40, today, today, 7);
        assertTrue(form.errors(sent).contains(LineForm.ERR_LOCKED));
        Gate closed = new Gate(true, "CLOSED", false, 1, 64, 0, 40, today, today, 7);
        assertTrue(form.errors(closed).contains(LineForm.ERR_REOPEN));
        Gate old = new Gate(true, "OPEN", false, 0, 64, 0, 40, today.minusMonths(2).minusDays(1), today, 7);
        assertTrue(form.errors(old).contains(LineForm.ERR_DATE));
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
        form.price.setCents(499900L);
        form.discountPct = 20;
        return form;
    }

    private Gate openGate(boolean adding, int lines, int openEntries) {
        return new Gate(adding, "OPEN", false, lines, 64, openEntries, 40, today, today, 7);
    }
}