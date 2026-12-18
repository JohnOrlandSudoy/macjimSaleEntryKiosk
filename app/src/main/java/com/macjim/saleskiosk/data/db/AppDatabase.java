package com.macjim.saleskiosk.data.db;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.macjim.saleskiosk.core.Hashing;
import com.macjim.saleskiosk.data.db.dao.AuditDao;
import com.macjim.saleskiosk.data.db.dao.BusinessDayDao;
import com.macjim.saleskiosk.data.db.dao.ClearRequestDao;
import com.macjim.saleskiosk.data.db.dao.ConfigDao;
import com.macjim.saleskiosk.data.db.dao.ItemDao;
import com.macjim.saleskiosk.data.db.dao.OutboxDao;
import com.macjim.saleskiosk.data.db.dao.PhotoImportDao;
import com.macjim.saleskiosk.data.db.dao.PromoDayDao;
import com.macjim.saleskiosk.data.db.dao.SaleLineDao;
import com.macjim.saleskiosk.data.db.dao.SettingDao;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.data.db.entity.CategoryEntity;
import com.macjim.saleskiosk.data.db.entity.ClearRequestEntity;
import com.macjim.saleskiosk.data.db.entity.ItemEntity;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;
import com.macjim.saleskiosk.data.db.entity.PhotoImportEntity;
import com.macjim.saleskiosk.data.db.entity.PhotoImportRowEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.util.UUID;

@Database(
        entities = {
                StoreConfigEntity.class,
                PromoEntity.class,
                CashierEntity.class,
                BrandEntity.class,
                CategoryEntity.class,
                ItemEntity.class,
                BusinessDayEntity.class,
                PromoDayEntity.class,
                SaleLineEntity.class,
                OutboxBatchEntity.class,
                ClearRequestEntity.class,
                SettingEntity.class,
                AuditLogEntity.class,
                PhotoImportEntity.class,
                PhotoImportRowEntity.class
        },
        version = 2,
        exportSchema = true
)
public abstract class AppDatabase extends RoomDatabase {

    public static final String NAME = "salekiosk.db";

    /** Adds day-submit columns without dropping sales or settings. */
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE business_day ADD COLUMN kiosk_submit_status TEXT");
            db.execSQL("ALTER TABLE business_day ADD COLUMN submit_error TEXT");
        }
    };

    public static final Callback SEED = new Callback() {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            Hashing.PinHash system = Hashing.hashPin("1234");
            Hashing.PinHash master = Hashing.hashPin("9999");
            put(db, SettingKeys.DEVICE_ID, UUID.randomUUID().toString());
            put(db, SettingKeys.SYSTEM_PIN_HASH, system.hashB64);
            put(db, SettingKeys.SYSTEM_PIN_SALT, system.saltB64);
            put(db, SettingKeys.MASTER_PIN_HASH, master.hashB64);
            put(db, SettingKeys.MASTER_PIN_SALT, master.saltB64);
            put(db, SettingKeys.PIN_ITERATIONS, Integer.toString(Hashing.ITERATIONS));
            put(db, SettingKeys.DIM_AFTER_SEC, "60");
            put(db, SettingKeys.LOCK_AFTER_SEC, "300");
            put(db, SettingKeys.AUTH_REQUIRED, "false");
            put(db, SettingKeys.API_BASE_URL, "");
            put(db, SettingKeys.ITEMS_UPDATED_SINCE, "");
            put(db, SettingKeys.LAST_SUCCESS_POST_AT, "");
            put(db, SettingKeys.LAST_PULL_AT, "");
            put(db, SettingKeys.ARMED_PROMO, "");
            put(db, SettingKeys.SCANNER_DESCRIPTOR, "");
        }

        private void put(SupportSQLiteDatabase db, String key, String value) {
            db.execSQL("INSERT INTO setting (`key`, value) VALUES (?, ?)", new Object[]{key, value});
        }
    };

    public static AppDatabase create(Context context) {
        return Room.databaseBuilder(context.getApplicationContext(), AppDatabase.class, NAME)
                .addMigrations(MIGRATION_1_2)
                .addCallback(SEED)
                .build();
    }

    public abstract ConfigDao configDao();

    public abstract ItemDao itemDao();

    public abstract BusinessDayDao businessDayDao();

    public abstract PromoDayDao promoDayDao();

    public abstract SaleLineDao saleLineDao();

    public abstract OutboxDao outboxDao();

    public abstract ClearRequestDao clearRequestDao();

    public abstract SettingDao settingDao();

    public abstract AuditDao auditDao();

    public abstract PhotoImportDao photoImportDao();
}
