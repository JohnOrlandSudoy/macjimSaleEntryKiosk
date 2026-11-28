package com.macjim.saleskiosk.data.db;

import androidx.room.ColumnInfo;

public class WeekTotals {

    @ColumnInfo(name = "qty")
    public long qty;

    @ColumnInfo(name = "net_c")
    public long netCents;

    @ColumnInfo(name = "cash_c")
    public long cashCents;

    @ColumnInfo(name = "card_c")
    public long cardCents;
}
