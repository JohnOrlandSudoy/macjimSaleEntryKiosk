package com.macjim.saleskiosk.data.db.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;

import java.util.List;

@Dao
public interface AuditDao {

    @Insert
    void insert(AuditLogEntity entry);

    @Query("SELECT * FROM audit_log ORDER BY id DESC")
    List<AuditLogEntity> latest();
}
