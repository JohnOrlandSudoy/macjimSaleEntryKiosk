package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class ItemsResponse {
    public List<ItemDto> items;
    @SerializedName("next_cursor")
    public String nextCursor;
    @SerializedName("server_time")
    public String serverTime;
}
