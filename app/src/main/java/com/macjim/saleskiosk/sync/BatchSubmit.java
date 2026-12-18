package com.macjim.saleskiosk.sync;

import android.content.Context;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.PromoDayWithTotals;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.ui.recon.ReconRules;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Queues one full-day validate-sales batch on the phone. */
public final class BatchSubmit {

    public static final String ERR_BUSY = "busy";
    public static final String ERR_DAY = "day";
    public static final String ERR_LINES = "lines";
    public static final String ERR_READY = "ready";

    private static final Object LOCK = new Object();

    public static final class Outcome {
        public final String error;
        public final String storeCode;
        public final String storeName;
        public final DayBatchBuilder.Built built;
        public final List<String> promoCodes;

        private Outcome(String error, String storeCode, String storeName,
                        DayBatchBuilder.Built built, List<String> promoCodes) {
            this.error = error;
            this.storeCode = storeCode;
            this.storeName = storeName;
            this.built = built;
            this.promoCodes = promoCodes;
        }

        public boolean ok() {
            return error == null;
        }
    }

    private BatchSubmit() {
    }

    public static Outcome preview(AppDatabase db, String date, LocalDate today) {
        try {
            return load(db, date, today);
        } catch (RuntimeException e) {
            return new Outcome("storage", "", "", null, null);
        }
    }

    public static Outcome confirm(Context context, AppDatabase db, String date, LocalDate today, long now) {
        synchronized (LOCK) {
            try {
                Outcome outcome = db.runInTransaction(() -> write(db, date, today, now));
                if (outcome.ok() && context != null) {
                    SyncScheduler.enqueue(context);
                }
                return outcome;
            } catch (LockedException e) {
                return new Outcome(StatusMachine.ERR_LOCKED, "", "", null, null);
            } catch (RuntimeException e) {
                return new Outcome("storage", "", "", null, null);
            }
        }
    }

    private static Outcome load(AppDatabase db, String date, LocalDate today) {
        StoreConfigEntity store = db.configDao().getStore();
        String storeCode = store == null || store.storeCode == null ? "" : store.storeCode;
        String storeName = store == null || store.storeName == null ? "" : store.storeName;
        if (storeCode.isEmpty()) {
            return new Outcome(ERR_DAY, storeCode, storeName, null, null);
        }
        List<SaleLineEntity> lines = db.saleLineDao().linesForDate(date);
        if (lines == null) {
            lines = new ArrayList<>();
        }
        long lineCount = lines.size();
        BusinessDayEntity day = db.businessDayDao().get(date);
        String kioskStatus = day == null ? null : day.kioskSubmitStatus;
        List<PromoDayWithTotals> promos = db.promoDayDao().listDay(date);
        if (!ReconRules.canSubmitDay(lineCount, kioskStatus, date, today, promos, true)) {
            return new Outcome(ERR_READY, storeCode, storeName, null, null);
        }
        DayBatchBuilder.Built built = DayBatchBuilder.build(storeCode, date, lines);
        if (built.lineCount < 1) {
            return new Outcome(ERR_LINES, storeCode, storeName, null, null);
        }
        List<String> codes = promoCodesWithLines(promos);
        return new Outcome(null, storeCode, storeName, built, codes);
    }

    private static Outcome write(AppDatabase db, String date, LocalDate today, long now) {
        Outcome preview = load(db, date, today);
        if (!preview.ok()) {
            return preview;
        }
        if (db.outboxDao().hasActiveForDate(date)) {
            return new Outcome(ERR_BUSY, preview.storeCode, preview.storeName, null, null);
        }
        BusinessDayEntity business = db.businessDayDao().get(date);
        if (business != null && DaySubmitStatus.blocksResubmit(business.kioskSubmitStatus)) {
            return new Outcome(ERR_DAY, preview.storeCode, preview.storeName, null, null);
        }
        String key = UUID.randomUUID().toString();
        List<PromoDayWithTotals> promos = db.promoDayDao().listDay(date);
        Set<String> saved = new LinkedHashSet<>();
        for (PromoDayWithTotals row : promos) {
            if (row.day == null || row.lineCount < 1) {
                continue;
            }
            StatusMachine.Day day = toDay(row);
            String error = StatusMachine.submit(day);
            if (error != null) {
                return new Outcome(error, preview.storeCode, preview.storeName, null, null);
            }
            PromoDayEntity entity = row.day;
            entity.status = day.status;
            entity.outboxId = key;
            entity.updatedAt = now;
            db.promoDayDao().upsert(entity);
            saved.add(row.day.promoCode);
        }
        if (business == null) {
            business = new BusinessDayEntity();
            business.businessDate = date;
            business.weekKey = BusinessDates.weekKey(LocalDate.parse(date));
        }
        business.kioskSubmitStatus = DaySubmitStatus.PENDING;
        business.submitError = null;
        db.businessDayDao().upsert(business);

        OutboxBatchEntity outbox = new OutboxBatchEntity();
        outbox.idempotencyKey = key;
        outbox.businessDate = date;
        outbox.promoCodes = String.join(",", saved);
        outbox.payloadJson = preview.built.json;
        outbox.bodySha256 = preview.built.sha256;
        outbox.state = OutboxSync.QUEUED;
        outbox.attempts = 0;
        outbox.nextAttemptAt = now;
        outbox.createdAt = now;
        db.outboxDao().insert(outbox);
        audit(db, now, "SUBMIT", date + " " + outbox.promoCodes);
        return preview;
    }

    private static List<String> promoCodesWithLines(List<PromoDayWithTotals> promos) {
        List<String> codes = new ArrayList<>();
        if (promos == null) {
            return codes;
        }
        for (PromoDayWithTotals row : promos) {
            if (row.day != null && row.lineCount >= 1) {
                codes.add(row.day.promoCode);
            }
        }
        return codes;
    }

    private static StatusMachine.Day toDay(PromoDayWithTotals row) {
        StatusMachine.Day day = new StatusMachine.Day();
        day.status = row.day.status;
        day.locked = row.day.locked;
        day.closed = row.day.closed;
        day.dayOff = row.day.dayOff;
        day.reconCashCents = row.day.reconCashCents;
        day.reconCardCents = row.day.reconCardCents;
        day.manualTotalCents = row.day.manualTotalCents;
        day.netCents = row.netCents;
        day.lineCount = (int) row.lineCount;
        return day;
    }

    private static void audit(AppDatabase db, long now, String type, String detail) {
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = type;
        audit.detail = detail == null ? "" : detail;
        db.auditDao().insert(audit);
    }
}