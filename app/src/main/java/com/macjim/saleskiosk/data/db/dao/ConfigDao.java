package com.macjim.saleskiosk.data.db.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.data.db.entity.CategoryEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.util.List;

@Dao
public interface ConfigDao {

    @Query("SELECT * FROM store_config WHERE id = 1")
    StoreConfigEntity getStore();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertStore(StoreConfigEntity entity);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertPromos(List<PromoEntity> promos);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertCashiers(List<CashierEntity> cashiers);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertBrands(List<BrandEntity> brands);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertCategories(List<CategoryEntity> categories);

    @Query("SELECT * FROM promo ORDER BY sort_order")
    List<PromoEntity> promos();

    @Query("SELECT * FROM cashier ORDER BY name")
    List<CashierEntity> cashiers();

    @Query("SELECT * FROM brand ORDER BY name")
    List<BrandEntity> brands();

    @Query("SELECT * FROM category ORDER BY sort_order")
    List<CategoryEntity> categories();

    @Query("DELETE FROM promo WHERE local_only = 0")
    void deleteServerPromos();

    @Query("DELETE FROM promo WHERE promo_code = :code")
    void deletePromo(String code);

    @Query("SELECT * FROM promo WHERE promo_code = :code LIMIT 1")
    PromoEntity promo(String code);

    @Query("SELECT COUNT(*) FROM promo WHERE active = 1")
    int activePromoCount();

    @Query("DELETE FROM cashier WHERE local_only = 0")
    void deleteServerCashiers();

    @Query("DELETE FROM brand")
    void deleteBrands();

    @Query("DELETE FROM category")
    void deleteCategories();
}
