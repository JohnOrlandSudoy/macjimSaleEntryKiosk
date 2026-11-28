package com.macjim.saleskiosk.data.api;

import com.macjim.saleskiosk.data.api.dto.BatchResponse;
import com.macjim.saleskiosk.data.api.dto.ClearRequest;
import com.macjim.saleskiosk.data.api.dto.ClearResponse;
import com.macjim.saleskiosk.data.api.dto.DaysResponse;
import com.macjim.saleskiosk.data.api.dto.HealthResponse;
import com.macjim.saleskiosk.data.api.dto.HistoryResponse;
import com.macjim.saleskiosk.data.api.dto.ItemDto;
import com.macjim.saleskiosk.data.api.dto.ItemsResponse;
import com.macjim.saleskiosk.data.api.dto.RegisterRequest;
import com.macjim.saleskiosk.data.api.dto.RegisterResponse;
import com.macjim.saleskiosk.data.api.dto.StoreConfigResponse;

import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface KioskApi {
    @GET("health")
    Call<HealthResponse> health();

    @POST("devices/register")
    Call<RegisterResponse> register(@Body RegisterRequest body);

    @POST("devices/token/rotate")
    Call<RegisterResponse> rotateToken();

    @GET("stores/{store_code}/config")
    Call<StoreConfigResponse> config(@Path("store_code") String store, @Header("If-None-Match") String etag);

    @GET("items")
    Call<ItemsResponse> items(@Query("store_code") String store, @Query("updated_since") String updatedSince,
                              @Query("cursor") String cursor, @Query("limit") int limit);

    @GET("items/lookup")
    Call<ItemDto> lookup(@Query("barcode") String barcode);

    @GET("stores/{store_code}/days")
    Call<DaysResponse> days(@Path("store_code") String store, @Query("from") String from, @Query("to") String to);

    @GET("stores/{store_code}/days/{date}")
    Call<com.macjim.saleskiosk.data.api.dto.DayDto> day(@Path("store_code") String store, @Path("date") String date);

    @POST("sales-batches")
    Call<BatchResponse> postBatch(@Header("Idempotency-Key") String key, @Body RequestBody rawJson);

    @GET("sales-batches/{batch_id}")
    Call<BatchResponse> batch(@Path("batch_id") String id);

    @GET("stores/{store_code}/history")
    Call<HistoryResponse> history(@Path("store_code") String store, @Query("week_key") String weekKey);

    @POST("stores/{store_code}/weeks/{week_key}/clear-requests")
    Call<ClearResponse> clearWeek(@Path("store_code") String store, @Path("week_key") String weekKey,
                                  @Header("Idempotency-Key") String key, @Body ClearRequest body);

    @GET("clear-requests/{request_id}")
    Call<ClearResponse> clearStatus(@Path("request_id") String id);
}
