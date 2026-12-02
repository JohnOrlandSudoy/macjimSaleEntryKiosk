package com.macjim.saleskiosk.pdf;

import com.macjim.saleskiosk.core.LineCalculator;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.sync.BatchBuilder;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns the same promo rows the batch uses into brand tables and footer lines.
 * Day off promos contribute no sale rows. Money is recomputed with {@link LineCalculator}.
 */
public final class PdfRowMapper {

    public static final class Row {
        public final String promoName;
        public final String category;
        public final int qty;
        public final String price;
        public final int discountPct;
        public final String stockNo;
        public final String customerStatus;
        public final String profile;
        public final long lineTotalCents;

        Row(String promoName, String category, int qty, String price, int discountPct, String stockNo,
            String customerStatus, String profile, long lineTotalCents) {
            this.promoName = promoName;
            this.category = category;
            this.qty = qty;
            this.price = price;
            this.discountPct = discountPct;
            this.stockNo = stockNo;
            this.customerStatus = customerStatus;
            this.profile = profile;
            this.lineTotalCents = lineTotalCents;
        }
    }

    public static final class BrandTable {
        public final String brandName;
        public final List<Row> rows;
        public final int qty;
        public final long netCents;

        BrandTable(String brandName, List<Row> rows, int qty, long netCents) {
            this.brandName = brandName;
            this.rows = rows;
            this.qty = qty;
            this.netCents = netCents;
        }
    }

    public static final class PromoTotal {
        public final String code;
        public final String name;
        public final boolean dayOff;
        public final boolean reconciled;
        public final int qty;
        public final long netCents;
        public final String text;

        PromoTotal(String code, String name, boolean dayOff, boolean reconciled, int qty, long netCents,
                   String text) {
            this.code = code;
            this.name = name;
            this.dayOff = dayOff;
            this.reconciled = reconciled;
            this.qty = qty;
            this.netCents = netCents;
            this.text = text;
        }
    }

    public static final class Report {
        public final List<BrandTable> brands;
        public final List<PromoTotal> promos;
        public final List<String> unreconciled;
        public final int lineCount;
        public final int qty;
        public final long netCents;
        public final long cashCents;
        public final long cardCents;

        Report(List<BrandTable> brands, List<PromoTotal> promos, List<String> unreconciled,
               int lineCount, int qty, long netCents, long cashCents, long cardCents) {
            this.brands = brands;
            this.promos = promos;
            this.unreconciled = unreconciled;
            this.lineCount = lineCount;
            this.qty = qty;
            this.netCents = netCents;
            this.cashCents = cashCents;
            this.cardCents = cardCents;
        }
    }

    private static final class Draft {
        final String promoName;
        final int promoSort;
        final int seq;
        final String brandName;
        final Row row;

        Draft(String promoName, int promoSort, int seq, String brandName, Row row) {
            this.promoName = promoName;
            this.promoSort = promoSort;
            this.seq = seq;
            this.brandName = brandName;
            this.row = row;
        }
    }

    private PdfRowMapper() {
    }

    public static Report map(BatchBuilder.Input input, Map<String, String> promoNames,
                             Map<String, String> brandNames) {
        List<BatchBuilder.PromoIn> promos = new ArrayList<>();
        if (input != null && input.promos != null) {
            promos.addAll(input.promos);
        }
        Collections.sort(promos, (left, right) -> {
            int order = Integer.compare(left.sortOrder, right.sortOrder);
            if (order != 0) {
                return order;
            }
            String leftCode = left.promoCode == null ? "" : left.promoCode;
            String rightCode = right.promoCode == null ? "" : right.promoCode;
            return leftCode.compareTo(rightCode);
        });
        List<Draft> drafts = new ArrayList<>();
        List<PromoTotal> totals = new ArrayList<>();
        List<String> unreconciled = new ArrayList<>();
        long cash = 0L;
        long card = 0L;
        for (BatchBuilder.PromoIn promo : promos) {
            String code = promo.promoCode == null ? "" : promo.promoCode;
            String name = nameOf(promoNames, code);
            boolean reconciled = promo.reconCashCents != null || promo.reconCardCents != null;
            long promoCash = promo.reconCashCents == null ? 0L : promo.reconCashCents;
            long promoCard = promo.reconCardCents == null ? 0L : promo.reconCardCents;
            cash += promoCash;
            card += promoCard;
            if (!reconciled) {
                unreconciled.add(name);
            }
            int qty = 0;
            long net = 0L;
            if (!promo.dayOff) {
                List<BatchBuilder.LineIn> lines = new ArrayList<>(promo.lines);
                Collections.sort(lines, (left, right) -> Integer.compare(left.seq, right.seq));
                for (BatchBuilder.LineIn line : lines) {
                    LineCalculator.Amounts amounts = LineCalculator.line(
                            line.unitPriceCents, line.qty, line.discountPct);
                    qty += line.qty;
                    net += amounts.netCents;
                    drafts.add(new Draft(name, promo.sortOrder, line.seq, brandName(brandNames, line.brandCode),
                            new Row(name, line.categoryName == null ? "" : line.categoryName, line.qty,
                                    price(line.unitPriceCents), line.discountPct,
                                    line.stockNo == null ? "" : line.stockNo,
                                    customer(line.customerStatus),
                                    line.customerProfile == null ? "" : line.customerProfile,
                                    amounts.netCents)));
                }
            }
            String text = promo.dayOff
                    ? name + " (" + code + ") \u2014 DAY OFF \u2014 " + Money.toDisplay(0)
                    : name + " (" + code + ") \u2014 " + Money.toDisplay(net) + " \u00B7 Qty " + qty;
            totals.add(new PromoTotal(code, name, promo.dayOff, reconciled, qty, net, text));
        }
        Collections.sort(drafts, (left, right) -> {
            int brand = left.brandName.compareToIgnoreCase(right.brandName);
            if (brand != 0) {
                return brand;
            }
            int order = Integer.compare(left.promoSort, right.promoSort);
            if (order != 0) {
                return order;
            }
            return Integer.compare(left.seq, right.seq);
        });
        List<BrandTable> brands = new ArrayList<>();
        Map<String, List<Row>> grouped = new HashMap<>();
        List<String> brandOrder = new ArrayList<>();
        for (Draft draft : drafts) {
            List<Row> rows = grouped.get(draft.brandName);
            if (rows == null) {
                rows = new ArrayList<>();
                grouped.put(draft.brandName, rows);
                brandOrder.add(draft.brandName);
            }
            rows.add(draft.row);
        }
        int lineCount = 0;
        int qty = 0;
        long net = 0L;
        for (String brand : brandOrder) {
            List<Row> rows = grouped.get(brand);
            int brandQty = 0;
            long brandNet = 0L;
            for (Row row : rows) {
                brandQty += row.qty;
                brandNet += row.lineTotalCents;
            }
            brands.add(new BrandTable(brand, rows, brandQty, brandNet));
            lineCount += rows.size();
            qty += brandQty;
            net += brandNet;
        }
        return new Report(brands, totals, unreconciled, lineCount, qty, net, cash, card);
    }

    public static String price(long cents) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        symbols.setDecimalSeparator('.');
        symbols.setGroupingSeparator(',');
        DecimalFormat format = new DecimalFormat("#,##0.00", symbols);
        return format.format(Money.fromCentavos(cents));
    }

    private static String nameOf(Map<String, String> names, String code) {
        if (names != null) {
            String name = names.get(code);
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return code;
    }

    private static String brandName(Map<String, String> names, String code) {
        String key = code == null ? "" : code;
        if (names != null) {
            String name = names.get(key);
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return key.isEmpty() ? "\u2014" : key;
    }

    private static String customer(String status) {
        if (status == null) {
            return "";
        }
        if ("OLD".equalsIgnoreCase(status)) {
            return "Old";
        }
        if ("NEW".equalsIgnoreCase(status)) {
            return "New";
        }
        return status;
    }
}
