package com.macjim.saleskiosk.sync;

import android.content.Context;

import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Saves one batch on the phone and leaves it queued. The POST itself is the next step. */
public final class BatchSubmit {

    public static final class Outcome {
        public final String error;
        public final DayDataLoader.Loaded loaded;
        public final BatchBuilder.Built built;

        private Outcome(String error, DayDataLoader.Loaded loaded, BatchBuilder.Built built) {
            this.error = error;
            this.loaded = loaded;
            this.built = built;
        }

        public boolean ok() {
            return error == null;
        }
    }

    private BatchSubmit() {
    }

    public static Outcome preview(AppDatabase db, String date, List<String> codes, long now, String appVersion) {
        try {
            DayDataLoader.Loaded loaded = DayDataLoader.load(db, date, codes, "preview", now, appVersion);
            return new Outcome(null, loaded, BatchBuilder.build(loaded.input));
        } catch (RuntimeException e) {
            return new Outcome("storage", null, null);
        }
    }

    public static Outcome confirm(Context context, AppDatabase db, String date, List<String> codes,
                                  long now, String appVersion) {
        try {
            Outcome outcome = db.runInTransaction(() -> write(db, date, codes, now, appVersion));
            if (outcome.ok() && context != null) {
                SyncScheduler.enqueue(context);
            }
            return outcome;
        } catch (LockedException e) {
            return new Outcome(StatusMachine.ERR_LOCKED, null, null);
        } catch (RuntimeException e) {
            return new Outcome("storage", null, null);
        }
    }

    private static Outcome write(AppDatabase db, String date, List<String> codes, long now, String appVersion) {
        String key = UUID.randomUUID().toString();
        DayDataLoader.Loaded loaded = DayDataLoader.load(db, date, codes, key, now, appVersion);
        BatchBuilder.Built built = BatchBuilder.build(loaded.input);
        for (BatchBuilder.Fix fix : built.fixes) {
            SaleLineEntity line = db.saleLineDao().getById(fix.lineId);
            if (line == null) {
                continue;
            }
            line.discountAmountCents = fix.discountCents;
            line.lineTotalCents = fix.lineCents;
            line.updatedAt = now;
            db.saleLineDao().update(line);
            audit(db, now, "LINE_RECALC", fix.lineId);
        }
        List<String> saved = new ArrayList<>();
        for (DayDataLoader.PromoLine row : loaded.promos) {
            PromoDayEntity entity = db.promoDayDao().get(date, row.code);
            if (entity == null) {
                return new Outcome(StatusMachine.ERR_STATUS, null, null);
            }
            StatusMachine.Day day = new StatusMachine.Day();
            day.status = entity.status;
            day.locked = entity.locked;
            day.closed = entity.closed;
            day.dayOff = entity.dayOff;
            day.reconCashCents = entity.reconCashCents;
            day.reconCardCents = entity.reconCardCents;
            day.manualTotalCents = entity.manualTotalCents;
            day.netCents = row.netCents;
            String error = StatusMachine.submit(day);
            if (error != null) {
                return new Outcome(error, null, null);
            }
            entity.status = day.status;
            entity.outboxId = key;
            entity.updatedAt = now;
            db.promoDayDao().upsert(entity);
            saved.add(row.code);
        }
        OutboxBatchEntity outbox = new OutboxBatchEntity();
        outbox.idempotencyKey = key;
        outbox.businessDate = date;
        outbox.promoCodes = String.join(",", saved);
        outbox.payloadJson = built.json;
        outbox.bodySha256 = built.sha256;
        outbox.state = "QUEUED";
        outbox.attempts = 0;
        outbox.nextAttemptAt = now;
        outbox.createdAt = now;
        db.outboxDao().insert(outbox);
        audit(db, now, "SUBMIT", date + " " + outbox.promoCodes);
        return new Outcome(null, loaded, built);
    }

    private static void audit(AppDatabase db, long now, String type, String detail) {
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = type;
        audit.detail = detail == null ? "" : detail;
        db.auditDao().insert(audit);
    }
}
