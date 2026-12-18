package com.macjim.saleskiosk.ui.dsr;

import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.ui.common.BadgeView;
import com.macjim.saleskiosk.ui.common.InitialsAvatarView;
import com.macjim.saleskiosk.ui.dsr.DsrRules.Border;

final class PromoCardViewHolder extends RecyclerView.ViewHolder {

    interface Clicks {
        void addItem(DsrSnapshot.PromoCard card);

        void scanPhoto(DsrSnapshot.PromoCard card);

        void close(DsrSnapshot.PromoCard card);

        void dayOff(DsrSnapshot.PromoCard card);

        void reopen(DsrSnapshot.PromoCard card);

        void line(DsrSnapshot.PromoCard card, SaleLineEntity line);
    }

    private final View strip;
    private final InitialsAvatarView avatar;
    private final TextView name;
    private final BadgeView role;
    private final TextView code;
    private final BadgeView status;
    private final TextView totals;
    private final ImageView lock;
    private final LinearLayout lines;
    private final TextView addItem;
    private final TextView scanPhoto;
    private final TextView close;
    private final TextView dayOff;
    private final TextView reopen;

    PromoCardViewHolder(@NonNull View itemView) {
        super(itemView);
        strip = itemView.findViewById(R.id.promo_strip);
        avatar = itemView.findViewById(R.id.promo_avatar);
        name = itemView.findViewById(R.id.promo_name);
        role = itemView.findViewById(R.id.promo_role);
        code = itemView.findViewById(R.id.promo_code);
        status = itemView.findViewById(R.id.promo_status);
        totals = itemView.findViewById(R.id.promo_totals);
        lock = itemView.findViewById(R.id.promo_lock);
        lines = itemView.findViewById(R.id.promo_lines);
        addItem = itemView.findViewById(R.id.promo_add_item);
        scanPhoto = itemView.findViewById(R.id.promo_scan_photo);
        close = itemView.findViewById(R.id.promo_close);
        dayOff = itemView.findViewById(R.id.promo_day_off);
        reopen = itemView.findViewById(R.id.promo_reopen);
    }

    void bind(DsrSnapshot.PromoCard card, boolean promoTab, Clicks clicks) {
        avatar.setDisplayName(card.displayName);
        name.setText(card.displayName);
        role.setRole(card.role);
        role.setVisibility(card.role == null || card.role.isEmpty() ? View.GONE : View.VISIBLE);
        code.setText(itemView.getContext().getString(R.string.promo_code, card.promoCode));
        status.setKind(com.macjim.saleskiosk.ui.common.BadgeKind.promo(card.status, card.dayOff));
        totals.setText(itemView.getContext().getString(
                R.string.promo_totals, Money.toDisplay(card.netCents), card.qty));
        lock.setVisibility(card.actions.locked ? View.VISIBLE : View.GONE);
        if (card.actions.border == Border.GREEN) {
            lock.setColorFilter(itemView.getContext().getColor(R.color.green));
        } else if (card.actions.border == Border.YELLOW) {
            lock.setColorFilter(itemView.getContext().getColor(R.color.pending_text));
        }
        strip.setBackgroundColor(itemView.getContext().getColor(stripColor(card.actions.border)));
        bindLines(card, clicks);
        boolean canAdd = !promoTab && card.actions.addItem;
        addItem.setVisibility(canAdd ? View.VISIBLE : View.GONE);
        scanPhoto.setVisibility(canAdd && BuildConfig.FEATURE_DSR_PHOTO ? View.VISIBLE : View.GONE);
        close.setVisibility(card.actions.close ? View.VISIBLE : View.GONE);
        dayOff.setVisibility(View.GONE);
        reopen.setVisibility(View.GONE);
        addItem.setOnClickListener(v -> clicks.addItem(card));
        scanPhoto.setOnClickListener(v -> clicks.scanPhoto(card));
        close.setOnClickListener(v -> clicks.close(card));
        dayOff.setOnClickListener(v -> clicks.dayOff(card));
        reopen.setOnClickListener(v -> clicks.reopen(card));
    }

    private void bindLines(DsrSnapshot.PromoCard card, Clicks clicks) {
        lines.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(lines.getContext());
        if (card.lines == null || card.lines.isEmpty()) {
            inflater.inflate(R.layout.item_promo_empty, lines, true);
            return;
        }
        for (SaleLineEntity line : card.lines) {
            View row = inflater.inflate(R.layout.item_promo_line, lines, false);
            TextView title = row.findViewById(R.id.line_stock);
            TextView detail = row.findViewById(R.id.line_detail);
            String barcode = line.barcode == null || line.barcode.isEmpty()
                    ? lines.getContext().getString(R.string.store_empty) : line.barcode;
            title.setText(barcode);
            String disc = line.discountPct > 0
                    ? lines.getContext().getString(R.string.line_disc, line.discountPct) : "";
            detail.setText(lines.getContext().getString(
                    R.string.line_detail,
                    Money.toDisplay(line.unitPriceCents),
                    disc,
                    line.qty,
                    Money.toDisplay(line.lineTotalCents)));
            row.setOnClickListener(v -> clicks.line(card, line));
            lines.addView(row);
        }
    }

    private static int stripColor(Border border) {
        if (border == Border.GREEN) {
            return R.color.green;
        }
        if (border == Border.YELLOW) {
            return R.color.yellow;
        }
        return R.color.bg;
    }
}
