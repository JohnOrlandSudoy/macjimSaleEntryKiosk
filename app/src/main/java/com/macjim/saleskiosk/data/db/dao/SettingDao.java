package com.macjim.saleskiosk.data.db.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.macjim.saleskiosk.data.db.entity.SettingEntity;

@Dao
public interface SettingDao {

    @Query("SELECT value FROM setting WHERE `key` = :key")
    String get(String key);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void put(SettingEntity setting);
}
