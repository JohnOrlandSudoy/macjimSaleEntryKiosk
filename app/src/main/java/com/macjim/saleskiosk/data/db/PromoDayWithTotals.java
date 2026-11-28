package com.macjim.saleskiosk.data.db;

import androidx.room.ColumnInfo;
import androidx.room.Embedded;

import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;

public class PromoDayWithTotals {

    @Embedded
    public PromoDayEntity day;

    @ColumnInfo(name = "net_c")
    public long netCents;

    @ColumnInfo(name = "qty_sum")
    public long qty;

    @ColumnInfo(name = "line_count")
    public int lineCount;
}
