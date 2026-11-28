package com.macjim.saleskiosk;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/** Single activity. Screens arrive in later steps. */
public class KioskActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_kiosk);
    }
}
