package com.macjim.saleskiosk.data.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;

import java.util.List;

@Dao
public interface OutboxDao {

    @Insert
    void insert(OutboxBatchEntity entity);

    @Update
    void update(OutboxBatchEntity entity);

    @Query("DELETE FROM outbox_batch WHERE idempotency_key = :key")
    void delete(String key);

    @Query("SELECT * FROM outbox_batch WHERE state = 'QUEUED' AND next_attempt_at <= :now ORDER BY created_at ASC LIMIT 1")
    OutboxBatchEntity nextDue(long now);

    @Query("UPDATE outbox_batch SET state = 'QUEUED' WHERE state = 'SENDING'")
    void releaseSending();

    @Query("SELECT COUNT(*) FROM outbox_batch WHERE state IN ('QUEUED', 'SENDING')")
    int countWaiting();

    @Query("SELECT COUNT(*) FROM outbox_batch WHERE state = 'NEEDS_ATTENTION'")
    int countNeedsAttention();

    @Query("SELECT last_error FROM outbox_batch WHERE last_error IS NOT NULL AND last_error != '' ORDER BY created_at DESC LIMIT 1")
    String latestError();

    @Query("SELECT * FROM outbox_batch ORDER BY created_at")
    LiveData<List<OutboxBatchEntity>> observeAll();

    @Query("SELECT COUNT(*) > 0 FROM outbox_batch WHERE business_date = :date "
            + "AND state IN ('QUEUED', 'SENDING')")
    boolean hasActiveForDate(String date);

    @Query("SELECT * FROM outbox_batch WHERE business_date = :date ORDER BY created_at DESC LIMIT 1")
    OutboxBatchEntity latestForDate(String date);
}
