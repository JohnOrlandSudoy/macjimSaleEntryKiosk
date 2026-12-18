package com.macjim.saleskiosk.dsrphoto;

import java.io.Serializable;

/**
 * One proposed DSR sticker line from a photo. Mutable so Step 3B can fix
 * {@link Status#NEEDS_PRICE} / {@link Status#NEEDS_BARCODE} before save.
 */
public final class DsrStickerCandidate implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum Status {
        OK,
        NEEDS_PRICE,
        NEEDS_BARCODE
    }

    public String barcode;
    public long priceCentavos;
    public int discountPct;
    public String category;
    public Status status;
    public String note;

    public DsrStickerCandidate() {
        this("", 0L, 0, "UNKNOWN", Status.NEEDS_BARCODE, "");
    }

    public DsrStickerCandidate(String barcode, long priceCentavos, int discountPct,
                               String category, Status status, String note) {
        this.barcode = barcode == null ? "" : barcode;
        this.priceCentavos = priceCentavos;
        this.discountPct = discountPct;
        this.category = category == null ? "UNKNOWN" : category;
        this.status = status == null ? Status.NEEDS_BARCODE : status;
        this.note = note == null ? "" : note;
    }
}
