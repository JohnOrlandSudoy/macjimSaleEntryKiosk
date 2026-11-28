package com.macjim.saleskiosk.data.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.PromoDayWithTotals;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;

import java.util.List;

@Dao
public abstract class PromoDayDao {

    @Query("SELECT promo_day.business_date, promo_day.promo_code, promo_day.status, promo_day.closed, "
            + "promo_day.closed_at, promo_day.day_off, promo_day.manual_total_c, promo_day.recon_cash_c, "
            + "promo_day.recon_card_c, promo_day.recon_saved_at, promo_day.locked, promo_day.batch_id, "
            + "promo_day.outbox_id, promo_day.sent_at, promo_day.server_total_c, promo_day.server_qty, "
            + "promo_day.pinned, promo_day.updated_at, "
            + "COALESCE(SUM(sale_line.line_total_c), 0) AS net_c, "
            + "COALESCE(SUM(sale_line.qty), 0) AS qty_sum, "
            + "COUNT(sale_line.line_id) AS line_count "
            + "FROM promo_day LEFT JOIN sale_line "
            + "ON sale_line.business_date = promo_day.business_date "
            + "AND sale_line.promo_code = promo_day.promo_code "
            + "WHERE promo_day.business_date = :date "
            + "GROUP BY promo_day.business_date, promo_day.promo_code")
    public abstract LiveData<List<PromoDayWithTotals>> observeDay(String date);

    @Query("SELECT promo_day.business_date, promo_day.promo_code, promo_day.status, promo_day.closed, "
            + "promo_day.closed_at, promo_day.day_off, promo_day.manual_total_c, promo_day.recon_cash_c, "
            + "promo_day.recon_card_c, promo_day.recon_saved_at, promo_day.locked, promo_day.batch_id, "
            + "promo_day.outbox_id, promo_day.sent_at, promo_day.server_total_c, promo_day.server_qty, "
            + "promo_day.pinned, promo_day.updated_at, "
            + "COALESCE(SUM(sale_line.line_total_c), 0) AS net_c, "
            + "COALESCE(SUM(sale_line.qty), 0) AS qty_sum, "
            + "COUNT(sale_line.line_id) AS line_count "
            + "FROM promo_day LEFT JOIN sale_line "
            + "ON sale_line.business_date = promo_day.business_date "
            + "AND sale_line.promo_code = promo_day.promo_code "
            + "WHERE promo_day.business_date = :date "
            + "GROUP BY promo_day.business_date, promo_day.promo_code")
    public abstract List<PromoDayWithTotals> listDay(String date);

    @Query("SELECT * FROM promo_day WHERE business_date >= :fromDate AND business_date <= :toDate")
    public abstract List<PromoDayEntity> between(String fromDate, String toDate);

    @Query("SELECT * FROM promo_day WHERE business_date = :date AND promo_code = :code")
    public abstract PromoDayEntity get(String date, String code);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract void upsertRaw(PromoDayEntity entity);

    @Transaction
    public void upsert(PromoDayEntity entity) {
        PromoDayEntity existing = get(entity.businessDate, entity.promoCode);
        if (existing != null && isLocked(existing)) {
            throw new LockedException("Promo day is locked");
        }
        upsertRaw(entity);
    }

    /** Server pull may refresh a row that is already SENT. */
    public void applyServer(PromoDayEntity entity) {
        upsertRaw(entity);
    }

    @Query("DELETE FROM promo_day WHERE business_date = :date")
    public abstract void deleteForDate(String date);

    @Query("SELECT COUNT(*) FROM promo_day WHERE closed = 0 AND status = 'OPEN' AND "
            + "(SELECT COUNT(*) FROM sale_line WHERE sale_line.business_date = promo_day.business_date "
            + "AND sale_line.promo_code = promo_day.promo_code) >= 1")
    public abstract int countOpenEntries();

    @Query("UPDATE promo_day SET status = :status, updated_at = :now "
            + "WHERE business_date = :date AND promo_code = :code")
    protected abstract void setStatusRaw(String date, String code, String status, long now);

    @Transaction
    public void setStatus(String date, String code, String status, long now) {
        PromoDayEntity existing = get(date, code);
        if (existing != null && isLocked(existing)) {
            throw new LockedException("Promo day is locked");
        }
        setStatusRaw(date, code, status, now);
    }

    @Query("UPDATE promo_day SET status = 'SENT', locked = 1, batch_id = :batchId, sent_at = :sentAt, "
            + "server_total_c = :serverTotal, server_qty = :serverQty, updated_at = :sentAt "
            + "WHERE business_date = :date AND promo_code = :code")
    public abstract void markSent(String date, String code, String batchId, long sentAt,
                                  Long serverTotal, Integer serverQty);

    @Query("SELECT * FROM promo_day WHERE business_date = :date AND status = 'AWAIT_RECON' AND locked = 0")
    public abstract List<PromoDayEntity> listReadyToSubmit(String date);

    static boolean isLocked(PromoDayEntity day) {
        return day.locked || "PENDING".equals(day.status) || "SENT".equals(day.status);
    }
}
