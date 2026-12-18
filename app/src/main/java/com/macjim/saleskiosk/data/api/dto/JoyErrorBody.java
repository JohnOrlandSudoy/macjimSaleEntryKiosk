package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;

public final class JoyErrorBody {

    @SerializedName("statusCode")
    public int statusCode;

    public String timestamp;
    public String path;
    public JsonElement message;
    public String error;
}