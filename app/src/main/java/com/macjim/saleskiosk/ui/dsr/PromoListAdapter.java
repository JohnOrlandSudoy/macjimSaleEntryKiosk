package com.macjim.saleskiosk.ui.dsr;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.macjim.saleskiosk.R;

import java.util.Collections;
import java.util.List;

public class PromoListAdapter extends RecyclerView.Adapter<PromoCardViewHolder> {

    private List<DsrSnapshot.PromoCard> cards = Collections.emptyList();
    private boolean promoTab;
    private PromoCardViewHolder.Clicks clicks = new PromoCardViewHolder.Clicks() {
        @Override
        public void addItem(DsrSnapshot.PromoCard card) {
        }

        @Override
        public void scanPhoto(DsrSnapshot.PromoCard card) {
        }

        @Override
        public void close(DsrSnapshot.PromoCard card) {
        }

        @Override
        public void dayOff(DsrSnapshot.PromoCard card) {
        }

        @Override
        public void reopen(DsrSnapshot.PromoCard card) {
        }

        @Override
        public void line(DsrSnapshot.PromoCard card, com.macjim.saleskiosk.data.db.entity.SaleLineEntity line) {
        }
    };

    public void submit(List<DsrSnapshot.PromoCard> cards, boolean promoTab, PromoCardViewHolder.Clicks clicks) {
        this.cards = cards == null ? Collections.emptyList() : cards;
        this.promoTab = promoTab;
        this.clicks = clicks;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PromoCardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new PromoCardViewHolder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_promo, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull PromoCardViewHolder holder, int position) {
        holder.bind(cards.get(position), promoTab, clicks);
    }

    @Override
    public int getItemCount() {
        return cards.size();
    }
}
