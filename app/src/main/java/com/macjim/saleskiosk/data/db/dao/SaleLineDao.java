package com.macjim.saleskiosk.data.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.LockRow;
import com.macjim.saleskiosk.data.db.ReconSum;
import com.macjim.saleskiosk.data.db.WeekTotals;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;

import java.util.List;

@Dao
public abstract class SaleLineDao {

    private static final String LINE_COLUMNS =
            "sale_line.line_id, sale_line.business_date, sale_line.promo_code, sale_line.seq, "
                    + "sale_line.item_id, sale_line.barcode, sale_line.stock_no, sale_line.item_name, "
                    + "sale_line.brand_code, sale_line.category_code, sale_line.category_name, sale_line.qty, "
                    + "sale_line.system_price_c, sale_line.unit_price_c, sale_line.discount_pct, "
                    + "sale_line.discount_amount_c, sale_line.line_total_c, sale_line.customer_status, "
                    + "sale_line.customer_profile, sale_line.entry_method, sale_line.source, "
                    + "sale_line.unknown_item, sale_line.photo_import_id, sale_line.created_at, sale_line.updated_at";

    @Query("SELECT * FROM sale_line WHERE business_date = :date AND promo_code = :code ORDER BY seq")
    public abstract LiveData<List<SaleLineEntity>> observeLines(String date, String code);

    @Insert
    protected abstract void insertRaw(SaleLineEntity line);

    @Update
    protected abstract void updateRaw(SaleLineEntity line);

    @Query("DELETE FROM sale_line WHERE line_id = :lineId")
    protected abstract void deleteRaw(String lineId);

    @Query("DELETE FROM sale_line WHERE business_date = :date")
    public abstract void deleteForDate(String date);

    @Query("SELECT * FROM sale_line WHERE line_id = :lineId")
    protected abstract SaleLineEntity find(String lineId);

    public SaleLineEntity getById(String lineId) {
        return find(lineId);
    }

    /** Assigns the next seq and inserts. Refuses a PENDING or SENT promo-day. */
    @Transaction
    public void insertNew(SaleLineEntity line) {
        ensureWritable(line.businessDate, line.promoCode);
        line.seq = nextSeq(line.businessDate, line.promoCode);
        insertRaw(line);
    }

    @Query("SELECT status, locked FROM promo_day WHERE business_date = :date AND promo_code = :code LIMIT 1")
    protected abstract LockRow lockRow(String date, String code);

    @Transaction
    public void insert(SaleLineEntity line) {
        ensureWritable(line.businessDate, line.promoCode);
        insertRaw(line);
    }

    @Transaction
    public void update(SaleLineEntity line) {
        ensureWritable(line.businessDate, line.promoCode);
        updateRaw(line);
    }

    @Transaction
    public void delete(String lineId) {
        SaleLineEntity line = find(lineId);
        if (line == null) {
            return;
        }
        ensureWritable(line.businessDate, line.promoCode);
        deleteRaw(lineId);
    }

    @Query("SELECT COUNT(*) FROM sale_line WHERE business_date = :date AND promo_code = :code")
    public abstract int countLines(String date, String code);

    @Query("SELECT COUNT(*) FROM sale_line WHERE promo_code = :code")
    public abstract int countForPromo(String code);

    @Query("SELECT COALESCE(MAX(seq), 0) + 1 FROM sale_line WHERE business_date = :date AND promo_code = :code")
    public abstract int nextSeq(String date, String code);

    @Query("SELECT " + LINE_COLUMNS + " FROM sale_line "
            + "LEFT JOIN brand ON brand.brand_code = sale_line.brand_code "
            + "LEFT JOIN promo ON promo.promo_code = sale_line.promo_code "
            + "WHERE sale_line.business_date = :date "
            + "ORDER BY brand.name, promo.sort_order, sale_line.seq")
    public abstract List<SaleLineEntity> linesForDate(String date);

    @Query("SELECT * FROM sale_line WHERE business_date = :date AND promo_code IN (:codes) ORDER BY seq")
    public abstract List<SaleLineEntity> linesForPromos(String date, List<String> codes);

    @Query("SELECT COALESCE(SUM(line_total_c), 0) FROM sale_line WHERE business_date = :date")
    public abstract long sumForDate(String date);

    @Query("SELECT COALESCE(SUM(qty), 0) FROM sale_line WHERE business_date = :date")
    public abstract long qtyForDate(String date);

    @Query("SELECT COALESCE(SUM(sale_line.qty), 0) AS qty, "
            + "COALESCE(SUM(sale_line.line_total_c), 0) AS net_c, "
            + "0 AS cash_c, 0 AS card_c "
            + "FROM sale_line INNER JOIN business_day ON business_day.business_date = sale_line.business_date "
            + "WHERE business_day.week_key = :weekKey")
    protected abstract WeekTotals weekLineTotals(String weekKey);

    @Query("SELECT COALESCE(SUM(promo_day.recon_cash_c), 0) AS cash_c, "
            + "COALESCE(SUM(promo_day.recon_card_c), 0) AS card_c "
            + "FROM promo_day INNER JOIN business_day ON business_day.business_date = promo_day.business_date "
            + "WHERE business_day.week_key = :weekKey")
    protected abstract ReconSum weekRecon(String weekKey);

    @Transaction
    public WeekTotals weekTotals(String weekKey) {
        WeekTotals totals = weekLineTotals(weekKey);
        if (totals == null) {
            totals = new WeekTotals();
        }
        ReconSum recon = weekRecon(weekKey);
        if (recon != null) {
            totals.cashCents = recon.cashCents;
            totals.cardCents = recon.cardCents;
        }
        return totals;
    }

    private void ensureWritable(String date, String code) {
        LockRow row = lockRow(date, code);
        if (row != null && (row.locked || "PENDING".equals(row.status) || "SENT".equals(row.status))) {
            throw new LockedException("Promo day is locked");
        }
    }
}
