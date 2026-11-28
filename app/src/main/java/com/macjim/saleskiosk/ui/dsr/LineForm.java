package com.macjim.saleskiosk.ui.dsr;

import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.core.LineCalculator;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** One manual or scanned line before it is written. Scan delivery is a later step. */
public final class LineForm {

    public static final String ERR_BARCODE = "barcode";
    public static final String ERR_STOCK = "stock";
    public static final String ERR_BRAND = "brand";
    public static final String ERR_CATEGORY = "category";
    public static final String ERR_PRICE = "price";
    public static final String ERR_QTY = "qty";
    public static final String ERR_CUSTOMER = "customer";
    public static final String ERR_PROFILE = "profile";
    public static final String ERR_LINES = "lines";
    public static final String ERR_OPEN = "open";
    public static final String ERR_DATE = "date";
    public static final String ERR_LOCKED = "locked";
    public static final String ERR_REOPEN = "reopen";

    public String barcode = "";
    public String stockNo = "";
    public String brandCode = "";
    public String categoryCode = "";
    public String categoryName = "";
    public String categoryText = "";
    public boolean otherCategory;
    public Long systemPriceCents;
    public final PriceDigits price = new PriceDigits();
    public final QtyDigits qty = new QtyDigits();
    public int discountPct;
    public int[] discountOptions = new int[] {0, 10, 20};
    public String customerStatus = "";
    public String customerProfile = "";
    public String itemId;
    public String itemName = "";
    public String entryMethod = "MANUAL";
    public String lineId = "";
    public int seq;
    public long createdAt;

    public static LineForm from(SaleLineEntity line) {
        LineForm form = new LineForm();
        form.barcode = line.barcode == null ? "" : line.barcode;
        form.stockNo = line.stockNo == null ? "" : line.stockNo;
        form.brandCode = line.brandCode == null ? "" : line.brandCode;
        form.categoryCode = line.categoryCode == null ? "" : line.categoryCode;
        form.categoryName = line.categoryName == null ? "" : line.categoryName;
        form.otherCategory = form.categoryCode.isEmpty();
        form.categoryText = form.otherCategory ? form.categoryName : "";
        form.systemPriceCents = line.systemPriceCents;
        form.price.setCents(line.unitPriceCents);
        form.qty.setValue(line.qty);
        form.discountPct = line.discountPct;
        form.customerStatus = line.customerStatus == null ? "" : line.customerStatus;
        form.customerProfile = line.customerProfile == null ? "" : line.customerProfile;
        form.itemId = line.itemId;
        form.itemName = line.itemName == null ? "" : line.itemName;
        form.entryMethod = line.entryMethod == null || line.entryMethod.isEmpty() ? "MANUAL" : line.entryMethod;
        form.lineId = line.lineId;
        form.seq = line.seq;
        form.createdAt = line.createdAt;
        return form;
    }

    public LineForm copy() {
        LineForm copy = new LineForm();
        copy.barcode = barcode;
        copy.stockNo = stockNo;
        copy.brandCode = brandCode;
        copy.categoryCode = categoryCode;
        copy.categoryName = categoryName;
        copy.categoryText = categoryText;
        copy.otherCategory = otherCategory;
        copy.systemPriceCents = systemPriceCents;
        copy.price.copyFrom(price);
        copy.qty.copyFrom(qty);
        copy.discountPct = discountPct;
        copy.discountOptions = discountOptions.clone();
        copy.customerStatus = customerStatus;
        copy.customerProfile = customerProfile;
        copy.itemId = itemId;
        copy.itemName = itemName;
        copy.entryMethod = entryMethod;
        copy.lineId = lineId;
        copy.seq = seq;
        copy.createdAt = createdAt;
        return copy;
    }

    public boolean scanned() {
        return "SCAN".equals(entryMethod);
    }

    public int quantity() {
        return scanned() ? 1 : qty.value();
    }

    public void applyItem(String itemId, String stockNo, String itemName, String brandCode,
                          String categoryCode, String categoryName, long systemPriceCents) {
        this.itemId = itemId;
        this.stockNo = stockNo == null ? "" : stockNo;
        this.itemName = itemName == null ? "" : itemName;
        this.brandCode = brandCode == null ? "" : brandCode;
        this.otherCategory = false;
        this.categoryCode = categoryCode == null ? "" : categoryCode;
        this.categoryName = categoryName == null ? "" : categoryName;
        this.categoryText = "";
        this.systemPriceCents = systemPriceCents;
        this.price.setCents(systemPriceCents);
    }

    public List<String> errors(Gate gate) {
        List<String> errors = new ArrayList<>();
        if (gate != null) {
            boolean locked = gate.locked || "PENDING".equals(gate.status) || "SENT".equals(gate.status);
            boolean open = "OPEN".equals(gate.status) && !locked;
            if (!open) {
                errors.add(locked ? ERR_LOCKED : ERR_REOPEN);
            } else if (!Limits.dateEditable(gate.date, gate.today, gate.pastDays)) {
                errors.add(ERR_DATE);
            } else if (gate.adding && !Limits.canAddLine(gate.existingLines, gate.maxLines)) {
                errors.add(ERR_LINES);
            } else if (gate.adding && gate.existingLines == 0
                    && !Limits.canOpenAnother(gate.openEntries, gate.maxOpen, true)) {
                errors.add(ERR_OPEN);
            }
        }
        if (barcode == null || barcode.trim().isEmpty()) {
            errors.add(ERR_BARCODE);
        }
        if (stockNo == null || stockNo.trim().isEmpty()) {
            errors.add(ERR_STOCK);
        }
        if (brandCode == null || brandCode.trim().isEmpty()) {
            errors.add(ERR_BRAND);
        }
        if (otherCategory) {
            if (categoryText == null || categoryText.trim().isEmpty()) {
                errors.add(ERR_CATEGORY);
            }
        } else if (categoryCode == null || categoryCode.trim().isEmpty()
                || categoryName == null || categoryName.trim().isEmpty()) {
            errors.add(ERR_CATEGORY);
        }
        Long cents = price.cents();
        if (cents == null || cents <= 0) {
            errors.add(ERR_PRICE);
        }
        if (!scanned() && !Limits.manualQty(quantity())) {
            errors.add(ERR_QTY);
        }
        if (!"OLD".equals(customerStatus) && !"NEW".equals(customerStatus)) {
            errors.add(ERR_CUSTOMER);
        }
        String profile = customerProfile == null ? "" : customerProfile.trim();
        if (profile.length() > Limits.CUSTOMER_PROFILE_MAX) {
            errors.add(ERR_PROFILE);
        }
        return errors;
    }

    public SaleLineEntity toEntity(String date, String promo, long now) {
        SaleLineEntity line = new SaleLineEntity();
        line.lineId = lineId == null ? "" : lineId;
        line.businessDate = date == null ? "" : date;
        line.promoCode = promo == null ? "" : promo;
        line.seq = seq;
        line.itemId = itemId == null || itemId.isEmpty() ? null : itemId;
        line.barcode = barcode == null ? "" : barcode.trim();
        line.stockNo = stockNo == null ? "" : stockNo.trim();
        boolean unknown = line.itemId == null;
        line.itemName = unknown ? line.stockNo : (itemName == null ? "" : itemName);
        line.brandCode = brandCode == null ? "" : brandCode;
        if (otherCategory) {
            line.categoryCode = null;
            line.categoryName = categoryText == null ? "" : categoryText.trim();
        } else {
            line.categoryCode = categoryCode;
            line.categoryName = categoryName == null ? "" : categoryName;
        }
        line.qty = quantity();
        line.systemPriceCents = systemPriceCents;
        Long cents = price.cents();
        line.unitPriceCents = cents == null ? 0L : cents;
        line.discountPct = discountPct;
        LineCalculator.Amounts amounts = LineCalculator.line(line.unitPriceCents, line.qty, line.discountPct);
        line.discountAmountCents = amounts.discountCents;
        line.lineTotalCents = amounts.netCents;
        line.customerStatus = customerStatus == null ? "" : customerStatus;
        line.customerProfile = customerProfile == null ? "" : customerProfile.trim();
        line.entryMethod = entryMethod == null || entryMethod.isEmpty() ? "MANUAL" : entryMethod;
        line.source = "barcode_kiosk";
        line.unknownItem = unknown;
        line.createdAt = createdAt > 0 ? createdAt : now;
        line.updatedAt = now;
        return line;
    }

    /** What the screen knows about the promo-day while the sheet is open. */
    public static final class Gate {
        public final boolean adding;
        public final String status;
        public final boolean locked;
        public final int existingLines;
        public final int maxLines;
        public final int openEntries;
        public final int maxOpen;
        public final LocalDate date;
        public final LocalDate today;
        public final int pastDays;

        public Gate(boolean adding, String status, boolean locked, int existingLines, int maxLines,
                    int openEntries, int maxOpen, LocalDate date, LocalDate today, int pastDays) {
            this.adding = adding;
            this.status = status == null ? "" : status;
            this.locked = locked;
            this.existingLines = existingLines;
            this.maxLines = maxLines;
            this.openEntries = openEntries;
            this.maxOpen = maxOpen;
            this.date = date;
            this.today = today;
            this.pastDays = pastDays;
        }
    }

    /** Centavo entry from the in-app pad. The last two digits are the decimals. */
    public static final class PriceDigits {
        private String digits = "";

        public void digit(char c) {
            if (c < '0' || c > '9') {
                return;
            }
            String next = stripLeadingZero(digits + c);
            if (next.length() > 8) {
                return;
            }
            if (Long.parseLong(next) > Limits.MAX_PRICE_CENTS) {
                return;
            }
            digits = next;
        }

        public void backspace() {
            if (!digits.isEmpty()) {
                digits = digits.substring(0, digits.length() - 1);
            }
        }

        public void clear() {
            digits = "";
        }

        public void setCents(long cents) {
            if (cents < 0 || cents > Limits.MAX_PRICE_CENTS) {
                return;
            }
            digits = Long.toString(cents);
        }

        public Long cents() {
            if (digits.isEmpty()) {
                return null;
            }
            return Long.parseLong(digits);
        }

        public boolean empty() {
            return digits.isEmpty();
        }

        void copyFrom(PriceDigits other) {
            digits = other.digits;
        }

        private static String stripLeadingZero(String text) {
            String next = text;
            while (next.length() > 1 && next.charAt(0) == '0') {
                next = next.substring(1);
            }
            return next;
        }
    }

    /** Manual qty is 1–99. A scanned line ignores this pad and stays at 1. */
    public static final class QtyDigits {
        private String digits = "1";

        public void digit(char c) {
            if (c < '0' || c > '9') {
                return;
            }
            String next = digits + c;
            while (next.length() > 1 && next.charAt(0) == '0') {
                next = next.substring(1);
            }
            if (next.length() > 2) {
                return;
            }
            if (Integer.parseInt(next) > Limits.MANUAL_QTY_MAX) {
                return;
            }
            digits = next;
        }

        public void backspace() {
            if (!digits.isEmpty()) {
                digits = digits.substring(0, digits.length() - 1);
            }
        }

        public void clear() {
            digits = "";
        }

        public void setValue(int value) {
            if (value < 0 || value > Limits.MANUAL_QTY_MAX) {
                return;
            }
            digits = Integer.toString(value);
        }

        public int value() {
            if (digits.isEmpty()) {
                return 0;
            }
            return Integer.parseInt(digits);
        }

        void copyFrom(QtyDigits other) {
            digits = other.digits;
        }
    }
}
