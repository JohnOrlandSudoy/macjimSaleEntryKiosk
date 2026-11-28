package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

public class ClearResponse {
    @SerializedName("request_id")
    public String requestId;
    public String status;
    @SerializedName("week_key")
    public String weekKey;
}
