package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class DaysResponse {
    @SerializedName("store_code")
    public String storeCode;
    public List<DayDto> days;
    @SerializedName("server_time")
    public String serverTime;
}
