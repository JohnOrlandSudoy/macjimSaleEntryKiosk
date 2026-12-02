package com.macjim.saleskiosk.ui.history;

import java.util.ArrayList;
import java.util.List;

/** One week as History shows it. */
public final class HistoryScreen {

    public String source = HistoryRules.PHONE;
    public long netCents;
    public long qty;
    public long cashCents;
    public long cardCents;
    public boolean cleared;
    public String clearBlock = HistoryRules.EMPTY;
    public String clearStatus = "";
    public String clearReason = "";
    public final List<HistoryRules.DayRow> days = new ArrayList<>();
}
