package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class ApiErrorResponse {
    public Error error;
    @SerializedName("original_result")
    public BatchResponse originalResult;

    public static class Error {
        public String code;
        public String message;
        @SerializedName("request_id")
        public String requestId;
        public List<Detail> details;
    }

    public static class Detail {
        public String field;
        public String code;
        public String message;
    }
}
