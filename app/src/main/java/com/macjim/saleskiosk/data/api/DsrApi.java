package com.macjim.saleskiosk.data.api;

import com.macjim.saleskiosk.data.api.dto.DayStatusDto;
import com.macjim.saleskiosk.data.api.dto.LoginRequest;
import com.macjim.saleskiosk.data.api.dto.LoginResponse;
import com.macjim.saleskiosk.data.api.dto.PromoListStoreDto;
import com.macjim.saleskiosk.data.api.dto.StorePromoSalesResponse;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesRequest;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesResponse;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Query;

/** Joy DSR API — five endpoints only. */
public interface DsrApi {

    @POST("auth/login-user")
    Call<LoginResponse> login(@Body LoginRequest body);

    @GET("daily-sales-validator/promo-list")
    Call<List<PromoListStoreDto>> promoList(@Query("store_code") String storeCode);

    @POST("daily-sales-validator/validate-sales")
    Call<ValidateSalesResponse> validateSales(
            @Header("Idempotency-Key") String idempotencyKey,
            @Body ValidateSalesRequest body);

    @GET("daily-sales-validator/day-statuses")
    Call<List<DayStatusDto>> dayStatuses(
            @Query("store_code") String storeCode,
            @Query("from") String from,
            @Query("to") String to);

    @GET("daily-sales-validator/store-promo-sales")
    Call<StorePromoSalesResponse> storePromoSales(
            @Query("store_code") String storeCode,
            @Query("from") String from,
            @Query("to") String to);
}