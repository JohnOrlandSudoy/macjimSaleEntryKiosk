package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

public class HealthResponse {
    public String status;
    @SerializedName("api_version")
    public String apiVersion;
    @SerializedName("server_time")
    public String serverTime;
}
