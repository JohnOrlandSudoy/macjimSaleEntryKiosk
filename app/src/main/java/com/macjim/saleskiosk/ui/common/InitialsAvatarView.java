package com.macjim.saleskiosk.ui.common;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import com.macjim.saleskiosk.R;

/** Blue circle with the promo initials. */
public class InitialsAvatarView extends AppCompatTextView {

    public InitialsAvatarView(Context context) {
        super(context);
        setup();
    }

    public InitialsAvatarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setup();
    }

    public InitialsAvatarView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setup();
    }

    public void setDisplayName(String displayName) {
        setText(Initials.of(displayName));
    }

    private void setup() {
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(getResources().getColor(R.color.primary_blue, getContext().getTheme()));
        setBackground(circle);
        setTextColor(getResources().getColor(R.color.white, getContext().getTheme()));
        setGravity(Gravity.CENTER);
        setTextAppearance(getContext(), R.style.TextAppearance_SalesKiosk_Label);
        setTextColor(getResources().getColor(R.color.white, getContext().getTheme()));
        setIncludeFontPadding(false);
    }
}
