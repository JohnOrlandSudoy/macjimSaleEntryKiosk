package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

public class ClearRequest {
    @SerializedName("idempotency_key")
    public String idempotencyKey;
    @SerializedName("device_id")
    public String deviceId;
    @SerializedName("requested_at")
    public String requestedAt;
    @SerializedName("master_pin_verified")
    public boolean masterPinVerified;
    public String reason;
}
