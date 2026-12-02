package com.macjim.saleskiosk.data.db.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.macjim.saleskiosk.data.db.entity.ClearRequestEntity;

import java.util.List;

@Dao
public interface ClearRequestDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(ClearRequestEntity entity);

    @Query("SELECT * FROM clear_request WHERE idempotency_key = :key")
    ClearRequestEntity get(String key);

    @Query("SELECT * FROM clear_request WHERE status = 'QUEUED' ORDER BY created_at")
    List<ClearRequestEntity> queued();

    @Query("SELECT * FROM clear_request WHERE week_key = :weekKey ORDER BY created_at DESC LIMIT 1")
    ClearRequestEntity latest(String weekKey);

    @Query("SELECT * FROM clear_request WHERE request_id IS NOT NULL AND status IN ('QUEUED', 'PENDING_APPROVAL')")
    List<ClearRequestEntity> awaitingServer();
}
