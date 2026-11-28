package com.macjim.saleskiosk.ui.common;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;

import androidx.annotation.Nullable;

import com.macjim.saleskiosk.R;

/** In-app keypad. Digits never come from a hardware scanner or the soft keyboard. */
public class NumPadView extends FrameLayout {

    public interface Listener {
        void onDigit(char digit);

        void onClear();

        void onBackspace();
    }

    private Listener listener;

    public NumPadView(Context context) {
        this(context, null);
    }

    public NumPadView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        LayoutInflater.from(context).inflate(R.layout.view_numpad, this, true);
        stretchKeys();
        wire(R.id.key_1, '1');
        wire(R.id.key_2, '2');
        wire(R.id.key_3, '3');
        wire(R.id.key_4, '4');
        wire(R.id.key_5, '5');
        wire(R.id.key_6, '6');
        wire(R.id.key_7, '7');
        wire(R.id.key_8, '8');
        wire(R.id.key_9, '9');
        wire(R.id.key_0, '0');
        findViewById(R.id.key_clear).setOnClickListener(v -> {
            if (listener != null) {
                listener.onClear();
            }
        });
        findViewById(R.id.key_back).setOnClickListener(v -> {
            if (listener != null) {
                listener.onBackspace();
            }
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        for (int i = 0; i < getChildCount(); i++) {
            if (getChildAt(i) instanceof android.view.ViewGroup) {
                android.view.ViewGroup grid = (android.view.ViewGroup) getChildAt(i);
                for (int k = 0; k < grid.getChildCount(); k++) {
                    grid.getChildAt(k).setEnabled(enabled);
                }
            }
        }
    }

    private void stretchKeys() {
        GridLayout grid = (GridLayout) getChildAt(0);
        int margin = Math.round(4f * getResources().getDisplayMetrics().density);
        int height = getResources().getDimensionPixelSize(R.dimen.keypad_key);
        for (int i = 0; i < grid.getChildCount(); i++) {
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = height;
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            params.setMargins(margin, margin, margin, margin);
            grid.getChildAt(i).setLayoutParams(params);
        }
    }

    private void wire(int id, char digit) {
        Button key = findViewById(id);
        key.setOnClickListener(v -> {
            if (listener != null) {
                listener.onDigit(digit);
            }
        });
    }
}
