package com.macjim.saleskiosk.data.db.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.macjim.saleskiosk.data.db.entity.ItemEntity;

import java.util.List;

@Dao
public abstract class ItemDao {

    @Query("SELECT * FROM item WHERE barcode = :code LIMIT 1")
    public abstract ItemEntity findExact(String code);

    @Query("SELECT * FROM item WHERE active = 1 AND LTRIM(barcode, '0') = :stripped LIMIT 1")
    protected abstract ItemEntity findStripped(String stripped);

    @Query("SELECT * FROM item WHERE active = 1 AND (barcode LIKE :q || '%' OR stock_no LIKE '%' || :q || '%' OR name_lc LIKE '%' || :q || '%') LIMIT :limit")
    public abstract List<ItemEntity> search(String q, int limit);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void upsertAll(List<ItemEntity> items);

    @Query("SELECT COUNT(*) FROM item")
    public abstract int count();

    /** Exact barcode first. Leading zeros are ignored only for the lookup. */
    public ItemEntity findByBarcode(String code) {
        if (code == null || code.isEmpty()) {
            return null;
        }
        ItemEntity exact = findExact(code);
        if (exact != null) {
            return exact;
        }
        String stripped = stripLeadingZeros(code);
        if (stripped.isEmpty()) {
            return null;
        }
        return findStripped(stripped);
    }

    static String stripLeadingZeros(String code) {
        int i = 0;
        while (i < code.length() - 1 && code.charAt(i) == '0') {
            i++;
        }
        return code.substring(i);
    }
}
