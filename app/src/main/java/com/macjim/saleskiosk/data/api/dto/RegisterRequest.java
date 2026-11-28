package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

public class RegisterRequest {
    @SerializedName("pairing_code")
    public String pairingCode;
    @SerializedName("store_code")
    public String storeCode;
    @SerializedName("device_id")
    public String deviceId;
    @SerializedName("device_model")
    public String deviceModel;
    @SerializedName("android_version")
    public String androidVersion;
    @SerializedName("app_version")
    public String appVersion;
}
