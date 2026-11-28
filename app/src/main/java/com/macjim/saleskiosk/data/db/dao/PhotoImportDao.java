package com.macjim.saleskiosk.data.db.dao;

import androidx.room.Dao;
import androidx.room.Insert;

import com.macjim.saleskiosk.data.db.entity.PhotoImportEntity;
import com.macjim.saleskiosk.data.db.entity.PhotoImportRowEntity;

import java.util.List;

@Dao
public interface PhotoImportDao {

    @Insert
    void insert(PhotoImportEntity entity);

    @Insert
    void insertRows(List<PhotoImportRowEntity> rows);
}
