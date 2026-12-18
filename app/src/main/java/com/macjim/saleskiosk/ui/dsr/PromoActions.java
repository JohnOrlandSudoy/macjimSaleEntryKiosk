package com.macjim.saleskiosk.ui.dsr;

import android.content.Context;

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/** Applies a status change to one promo-day and writes an audit row. */
final class PromoActions {

    static final String CLOSE = "CLOSE_PROMO";
    static final String DAY_OFF = "DAY_OFF";
    static final String REOPEN = "REOPEN";

    static final class Result {
        final String error;
        final int limit;

        private Result(String error, int limit) {
            this.error = error;
            this.limit = limit;
        }

        boolean ok() {
            return error == null;
        }
    }

    private PromoActions() {
    }

    static String explain(Context context, Result result, String action) {
        if (result == null || result.ok()) {
            return "";
        }
        if (StatusMachine.ERR_LINES.equals(result.error)) {
            return context.getString(DAY_OFF.equals(action)
                    ? R.string.err_day_off_lines : R.string.err_close_lines);
        }
        if (StatusMachine.ERR_DATE.equals(result.error)) {
            return context.getString(R.string.date_view_only);
        }
        if (StatusMachine.ERR_OPEN.equals(result.error)) {
            return context.getString(R.string.too_many_open, result.limit);
        }
        if (StatusMachine.ERR_BALANCE.equals(result.error)) {
            return context.getString(R.string.close_total_mismatch);
        }
        if ("storage".equals(result.error)) {
            return context.getString(R.string.storage_error);
        }
        return context.getString(R.string.promo_status_blocked);
    }

    private static final long CLOSE_USE_NET = -1L;

    static Result close(AppDatabase db, String date, String code, LocalDate today, long now) {
        return change(db, date, code, today, now, CLOSE, CLOSE_USE_NET);
    }

    static Result close(AppDatabase db, String date, String code, LocalDate today, long now, long manualTotalCents) {
        return change(db, date, code, today, now, CLOSE, manualTotalCents);
    }

    static Result dayOff(AppDatabase db, String date, String code, LocalDate today, long now) {
        return change(db, date, code, today, now, DAY_OFF, 0L);
    }

    static Result reopen(AppDatabase db, String date, String code, LocalDate today, long now) {
        return change(db, date, code, today, now, REOPEN, 0L);
    }

    private static Result change(AppDatabase db, String date, String code, LocalDate today,
                                 long now, String auditType, long manualTotalCents) {
        try {
            return db.runInTransaction(() ->
                    apply(db, date, code, today, now, auditType, manualTotalCents));
        } catch (LockedException e) {
            return new Result(StatusMachine.ERR_LOCKED, 0);
        } catch (RuntimeException e) {
            return new Result("storage", 0);
        }
    }

    private static Result apply(AppDatabase db, String date, String code, LocalDate today,
                                long now, String auditType, long manualTotalCents) {
        PromoDayEntity entity = db.promoDayDao().get(date, code);
        if (entity == null) {
            return new Result(StatusMachine.ERR_STATUS, 0);
        }
        StoreConfigEntity store = db.configDao().getStore();
        int past = Limits.pastDays(store == null ? 0 : store.editablePastDays);
        int maxOpen = Limits.openEntries(store == null ? 0 : store.maxOpenEntries);
        LocalDate parsed = date == null || date.isEmpty() ? null : LocalDate.parse(date);
        boolean editable = Limits.dateEditable(parsed, today, past);
        List<SaleLineEntity> lines = db.saleLineDao().linesForPromos(date, Collections.singletonList(code));
        StatusMachine.Day day = toDay(entity, lines);
        String error;
        if (CLOSE.equals(auditType)) {
            long manual = manualTotalCents == CLOSE_USE_NET ? day.netCents : manualTotalCents;
            error = StatusMachine.close(day, editable, now, manual);
        } else if (DAY_OFF.equals(auditType)) {
            error = StatusMachine.dayOff(day, editable, now);
        } else {
            boolean room = Limits.canOpenAnother(db.promoDayDao().countOpenEntries(), maxOpen, true);
            error = StatusMachine.reopen(day, editable, room);
        }
        if (error != null) {
            return new Result(error, maxOpen);
        }
        copy(entity, day, now);
        db.promoDayDao().upsert(entity);
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = auditType;
        audit.detail = date + " " + code;
        db.auditDao().insert(audit);
        return new Result(null, 0);
    }

    private static StatusMachine.Day toDay(PromoDayEntity entity, List<SaleLineEntity> lines) {
        StatusMachine.Day day = new StatusMachine.Day();
        day.status = entity.status == null ? StatusMachine.OPEN : entity.status;
        day.closed = entity.closed;
        day.closedAt = entity.closedAt;
        day.dayOff = entity.dayOff;
        day.reconCashCents = entity.reconCashCents;
        day.reconCardCents = entity.reconCardCents;
        day.manualTotalCents = entity.manualTotalCents;
        day.reconSavedAt = entity.reconSavedAt;
        day.locked = entity.locked;
        day.batchId = entity.batchId;
        day.sentAt = entity.sentAt;
        day.serverTotalCents = entity.serverTotalCents;
        day.serverQty = entity.serverQty;
        long net = 0L;
        if (lines != null) {
            day.lineCount = lines.size();
            for (SaleLineEntity line : lines) {
                net += line.lineTotalCents;
            }
        }
        day.netCents = net;
        return day;
    }

    private static void copy(PromoDayEntity entity, StatusMachine.Day day, long now) {
        entity.status = day.status;
        entity.closed = day.closed;
        entity.closedAt = day.closedAt;
        entity.dayOff = day.dayOff;
        entity.reconCashCents = day.reconCashCents;
        entity.reconCardCents = day.reconCardCents;
        entity.manualTotalCents = day.manualTotalCents;
        entity.reconSavedAt = day.reconSavedAt;
        entity.locked = day.locked;
        entity.updatedAt = now;
    }
}
