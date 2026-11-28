package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

@Entity(tableName = "setting")
public class SettingEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "key")
    public String key = "";

    @NonNull
    public String value = "";

    public SettingEntity() {
    }

    @Ignore
    public SettingEntity(@NonNull String key, @NonNull String value) {
        this.key = key;
        this.value = value;
    }
}
