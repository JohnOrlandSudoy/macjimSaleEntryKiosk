package com.macjim.saleskiosk.data.db.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;

import java.util.List;

@Dao
public interface BusinessDayDao {

    @Query("SELECT * FROM business_day WHERE business_date = :date")
    BusinessDayEntity get(String date);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(BusinessDayEntity entity);

    @Query("SELECT * FROM business_day WHERE business_date >= :fromDate AND business_date <= :toDate ORDER BY business_date")
    List<BusinessDayEntity> range(String fromDate, String toDate);

    @Query("SELECT * FROM business_day WHERE week_key = :weekKey")
    List<BusinessDayEntity> forWeek(String weekKey);
}
