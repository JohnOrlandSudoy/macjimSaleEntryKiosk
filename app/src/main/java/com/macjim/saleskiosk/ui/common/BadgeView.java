package com.macjim.saleskiosk.ui.common;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.util.TypedValue;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import com.macjim.saleskiosk.R;

/** Rounded outlined status pill. */
public class BadgeView extends AppCompatTextView {

    public BadgeView(Context context) {
        super(context);
        setup();
    }

    public BadgeView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setup();
    }

    public BadgeView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setup();
    }

    public void setKind(BadgeKind kind) {
        setText(kind.label);
        paint(color(stroke(kind)), color(fill(kind)), color(ink(kind)));
    }

    public void setRole(String role) {
        setText(role == null ? "" : role);
        paint(color(R.color.primary_blue), color(R.color.white), color(R.color.primary_blue));
    }

    private void setup() {
        setTextAppearance(getContext(), R.style.TextAppearance_SalesKiosk_Badge);
        int padH = dp(8);
        int padV = dp(3);
        setPadding(padH, padV, padH, padV);
        setIncludeFontPadding(false);
    }

    private void paint(int stroke, int fill, int ink) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setCornerRadius(dp(20));
        drawable.setColor(fill);
        drawable.setStroke(dp(1), stroke);
        setBackground(drawable);
        setTextColor(ink);
    }

    private int color(int id) {
        return getResources().getColor(id, getContext().getTheme());
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private static int stroke(BadgeKind kind) {
        switch (kind) {
            case CLOSED:
                return R.color.closed_outline;
            case AWAIT_RECON:
            case PARTIAL:
                return R.color.orange;
            case PENDING:
            case IN_PROGRESS:
                return R.color.yellow;
            case SENT:
                return R.color.green;
            case REJECTED:
            case OVERDUE:
                return R.color.red;
            case DAY_OFF:
                return R.color.purple;
            case AWAITING_PORTAL_DATA:
                return R.color.orange;
            case MATCHED:
                return R.color.green;
            case FOR_MATCHING:
                return R.color.green_light;
            case FORCED_MATCHED:
                return R.color.forced_matched_fill;
            case NO_DATA:
                return R.color.border;
            case ROLE:
                return R.color.primary_blue;
            case OPEN:
            default:
                return R.color.primary_blue;
        }
    }

    private static int fill(BadgeKind kind) {
        switch (kind) {
            case CLOSED:
                return R.color.closed_fill;
            case AWAIT_RECON:
            case PARTIAL:
            case AWAITING_PORTAL_DATA:
                return R.color.orange_light;
            case PENDING:
            case IN_PROGRESS:
                return R.color.yellow_light;
            case SENT:
                return R.color.sent_fill;
            case DAY_OFF:
                return R.color.purple_light;
            case REJECTED:
            case OVERDUE:
                return R.color.white;
            case MATCHED:
            case NO_DATA:
            case ROLE:
                return R.color.white;
            case FOR_MATCHING:
                return R.color.green_light;
            case FORCED_MATCHED:
                return R.color.forced_matched_fill;
            case OPEN:
            default:
                return R.color.primary_blue_light;
        }
    }

    private static int ink(BadgeKind kind) {
        switch (kind) {
            case CLOSED:
                return R.color.closed_text;
            case AWAIT_RECON:
            case PARTIAL:
                return R.color.await_recon_text;
            case PENDING:
            case IN_PROGRESS:
                return R.color.pending_text;
            case SENT:
            case MATCHED:
            case FOR_MATCHING:
                return R.color.green;
            case DAY_OFF:
                return R.color.purple;
            case REJECTED:
            case OVERDUE:
                return R.color.red;
            case AWAITING_PORTAL_DATA:
                return R.color.orange;
            case FORCED_MATCHED:
            case OPEN:
            case ROLE:
                return R.color.primary_blue;
            case NO_DATA:
            default:
                return R.color.text_secondary;
        }
    }
}
