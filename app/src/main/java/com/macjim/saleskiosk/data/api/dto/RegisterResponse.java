package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

public class RegisterResponse {
    @SerializedName("device_token")
    public String deviceToken;
    @SerializedName("token_expires_at")
    public String tokenExpiresAt;
    @SerializedName("device_id")
    public String deviceId;
    @SerializedName("store_code")
    public String storeCode;
}
