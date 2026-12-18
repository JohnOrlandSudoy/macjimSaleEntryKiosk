package com.macjim.saleskiosk.data.db;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import androidx.sqlite.db.SupportSQLiteDatabase;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class AppDatabaseMigrationTest {

    @Test
    public void migration1to2AddsKioskSubmitColumnsWithoutDroppingTables() {
        List<String> statements = new ArrayList<>();
        SupportSQLiteDatabase db = mock(SupportSQLiteDatabase.class);
        doAnswer(invocation -> {
            statements.add(invocation.getArgument(0));
            return null;
        }).when(db).execSQL(anyString());

        AppDatabase.MIGRATION_1_2.migrate(db);

        assertEquals(2, statements.size());
        assertTrue(statements.get(0).contains("ALTER TABLE business_day"));
        assertTrue(statements.get(0).contains("kiosk_submit_status"));
        assertTrue(statements.get(1).contains("ALTER TABLE business_day"));
        assertTrue(statements.get(1).contains("submit_error"));
        for (String sql : statements) {
            assertTrue(!sql.toLowerCase().contains("drop table"));
        }
    }
}
