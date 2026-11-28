package com.macjim.saleskiosk.data.db;

import androidx.room.ColumnInfo;

public class ReconSum {

    @ColumnInfo(name = "cash_c")
    public long cashCents;

    @ColumnInfo(name = "card_c")
    public long cardCents;
}
