package com.macjim.saleskiosk.pdf;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import com.macjim.saleskiosk.core.Money;

import java.util.ArrayList;
import java.util.List;

/** A4 portrait pages. Amounts stay at 2 decimals. Footer blocks are not split. */
final class PdfLayout {

    static final int PAGE_WIDTH = 595;
    static final int PAGE_HEIGHT = 842;
    static final float MARGIN = 36f;

    private static final float CONTENT = PAGE_WIDTH - MARGIN * 2f;
    private static final float LIMIT = PAGE_HEIGHT - MARGIN - 18f;
    private static final float[] COL = {0f, 70f, 132f, 162f, 224f, 304f, 366f};

    private PdfLayout() {
    }

    static void draw(PdfDocument document, ReportDocument report, Typeface regular, Typeface bold) {
        List<Item> items = items(report, regular, bold);
        List<List<Item>> pages = paginate(items);
        if (pages.isEmpty()) {
            pages.add(new ArrayList<>());
        }
        Paint footer = paint(bold, 10f);
        int count = pages.size();
        for (int i = 0; i < count; i++) {
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, i + 1).create();
            PdfDocument.Page page = document.startPage(info);
            Canvas canvas = page.getCanvas();
            canvas.drawColor(Color.WHITE);
            float y = MARGIN;
            for (Item item : pages.get(i)) {
                item.draw(canvas, y);
                y += item.height();
            }
            String label = "Page " + (i + 1) + " of " + count + " \u00B7 OrlanDev Sales Kiosk v"
                    + (report.appVersion == null ? "" : report.appVersion);
            float width = footer.measureText(label);
            canvas.drawText(label, (PAGE_WIDTH - width) / 2f, PAGE_HEIGHT - MARGIN, footer);
            document.finishPage(page);
        }
    }

    private static List<List<Item>> paginate(List<Item> items) {
        List<List<Item>> pages = new ArrayList<>();
        List<Item> page = new ArrayList<>();
        float y = MARGIN;
        Item repeat = null;
        for (Item item : items) {
            if (item.repeats()) {
                repeat = item;
            }
            if (y > MARGIN && y + item.height() > LIMIT) {
                pages.add(page);
                page = new ArrayList<>();
                y = MARGIN;
                if (repeat != null && item != repeat && !item.block()) {
                    page.add(repeat);
                    y += repeat.height();
                }
            }
            page.add(item);
            y += item.height();
        }
        if (!page.isEmpty()) {
            pages.add(page);
        }
        return pages;
    }

    private static List<Item> items(ReportDocument report, Typeface regular, Typeface bold) {
        List<Item> items = new ArrayList<>();
        items.add(header(report, regular, bold));
        PdfRowMapper.Report body = report.body;
        if (body == null) {
            return items;
        }
        Paint table = paint(regular, 8.5f);
        Paint tableBold = paint(bold, 8.5f);
        Paint small = paint(regular, 7f);
        Paint brand = paint(bold, 10f);
        for (PdfRowMapper.BrandTable group : body.brands) {
            items.add(new TextItem(group.brandName, brand, 4f, false, true));
            items.add(columns(tableBold, true));
            for (PdfRowMapper.Row row : group.rows) {
                items.add(rowItem(row, table, small));
            }
            items.add(new TextItem("Subtotal " + group.brandName + "    Qty " + group.qty
                    + "    " + Money.toDisplay(group.netCents), tableBold, 8f, false, false));
        }
        items.add(summary(body, bold, regular));
        items.add(promoTotals(body, bold, regular));
        return items;
    }

    private static Item header(ReportDocument report, Typeface regular, Typeface bold) {
        Paint title = paint(bold, 18f);
        Paint subtitle = paint(regular, 12f);
        Paint meta = paint(regular, 10f);
        String store = report.storeName == null ? "" : report.storeName;
        String sub = "Daily Sales & Transaction Log";
        float titleH = title.getFontSpacing();
        float subH = subtitle.getFontSpacing();
        float metaH = meta.getFontSpacing();
        float height = titleH + subH + 8f + metaH * 3f + 12f;
        return new Item() {
            @Override
            public float height() {
                return height;
            }

            @Override
            public boolean repeats() {
                return false;
            }

            @Override
            public boolean block() {
                return true;
            }

            @Override
            public void draw(Canvas canvas, float top) {
                drawCenter(canvas, store, title, top);
                drawCenter(canvas, sub, subtitle, top + titleH);
                float y = top + titleH + subH + 8f;
                String location = "Store location: " + text(report.storeLocation);
                String cashier = "Cashier: " + text(report.cashierName);
                String when = "Transaction date: " + text(report.transactionDate);
                String code = "Store code: " + text(report.storeCode);
                String generated = "Generated: " + text(report.generated);
                String status = "Status: " + text(report.status);
                canvas.drawText(location, MARGIN, baseline(meta, y), meta);
                canvas.drawText(code, MARGIN + CONTENT * 0.55f, baseline(meta, y), meta);
                y += metaH;
                canvas.drawText(cashier, MARGIN, baseline(meta, y), meta);
                canvas.drawText(generated, MARGIN + CONTENT * 0.55f, baseline(meta, y), meta);
                y += metaH;
                canvas.drawText(when, MARGIN, baseline(meta, y), meta);
                canvas.drawText(status, MARGIN + CONTENT * 0.55f, baseline(meta, y), meta);
            }
        };
    }

    private static Item columns(Paint paint, boolean header) {
        String[] labels = {"PROMO", "CATEGORY", "QTY", "PRICE", "STOCK NO.", "CUSTOMER STATUS", "CUSTOMER PROFILE"};
        float height = paint.getFontSpacing() + 4f;
        return new Item() {
            @Override
            public float height() {
                return height;
            }

            @Override
            public boolean repeats() {
                return header;
            }

            @Override
            public boolean block() {
                return false;
            }

            @Override
            public void draw(Canvas canvas, float top) {
                float line = baseline(paint, top);
                for (int i = 0; i < labels.length; i++) {
                    float x = MARGIN + COL[i];
                    float width = columnWidth(i);
                    String label = labels[i];
                    if (i == 2 || i == 3) {
                        x = MARGIN + COL[i] + width - paint.measureText(label);
                    }
                    canvas.drawText(label, x, line, paint);
                }
            }
        };
    }

    private static Item rowItem(PdfRowMapper.Row row, Paint paint, Paint small) {
        TextPaint profilePaint = new TextPaint(paint);
        int profileWidth = Math.max(1, Math.round(columnWidth(6)));
        StaticLayout profile = StaticLayout.Builder.obtain(row.profile, 0, row.profile.length(), profilePaint, profileWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(3)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
        float textH = paint.getFontSpacing();
        float priceH = textH + (row.discountPct > 0 ? small.getFontSpacing() : 0f);
        float height = Math.max(textH, Math.max(priceH, profile.getHeight())) + 4f;
        return new Item() {
            @Override
            public float height() {
                return height;
            }

            @Override
            public boolean repeats() {
                return false;
            }

            @Override
            public boolean block() {
                return false;
            }

            @Override
            public void draw(Canvas canvas, float top) {
                float line = baseline(paint, top);
                clip(canvas, 0, top, row.promoName, paint, line, false);
                clip(canvas, 1, top, row.category, paint, line, false);
                clip(canvas, 2, top, Integer.toString(row.qty), paint, line, true);
                clip(canvas, 3, top, row.price, paint, line, true);
                if (row.discountPct > 0) {
                    String discount = "(-" + row.discountPct + "%)";
                    float x = MARGIN + COL[3] + columnWidth(3) - small.measureText(discount);
                    canvas.drawText(discount, x, line + paint.getFontSpacing(), small);
                }
                clip(canvas, 4, top, row.stockNo, paint, line, false);
                clip(canvas, 5, top, row.customerStatus, paint, line, false);
                canvas.save();
                canvas.translate(MARGIN + COL[6], top);
                canvas.clipRect(0, 0, columnWidth(6), height);
                profile.draw(canvas);
                canvas.restore();
            }
        };
    }

    private static Item summary(PdfRowMapper.Report body, Typeface bold, Typeface regular) {
        Paint head = paint(bold, 10f);
        Paint text = paint(regular, 10f);
        float height = head.getFontSpacing() + text.getFontSpacing() * (body.unreconciled.isEmpty() ? 3f : 4f) + 8f;
        return new Item() {
            @Override
            public float height() {
                return height;
            }

            @Override
            public boolean repeats() {
                return false;
            }

            @Override
            public boolean block() {
                return true;
            }

            @Override
            public void draw(Canvas canvas, float top) {
                float y = top;
                canvas.drawText("TOTAL SALES SUMMARY", MARGIN, baseline(head, y), head);
                y += head.getFontSpacing();
                canvas.drawText("Total " + Money.toDisplay(body.netCents), MARGIN, baseline(text, y), text);
                y += text.getFontSpacing();
                canvas.drawText("Cash " + Money.toDisplay(body.cashCents), MARGIN, baseline(text, y), text);
                y += text.getFontSpacing();
                canvas.drawText("Card " + Money.toDisplay(body.cardCents), MARGIN, baseline(text, y), text);
                if (!body.unreconciled.isEmpty()) {
                    y += text.getFontSpacing();
                    canvas.drawText("* not yet reconciled: " + join(body.unreconciled), MARGIN, baseline(text, y), text);
                }
            }
        };
    }

    private static Item promoTotals(PdfRowMapper.Report body, Typeface bold, Typeface regular) {
        Paint head = paint(bold, 10f);
        Paint text = paint(regular, 10f);
        float height = head.getFontSpacing() + text.getFontSpacing() * Math.max(1, body.promos.size()) + 8f;
        return new Item() {
            @Override
            public float height() {
                return height;
            }

            @Override
            public boolean repeats() {
                return false;
            }

            @Override
            public boolean block() {
                return true;
            }

            @Override
            public void draw(Canvas canvas, float top) {
                float y = top;
                canvas.drawText("PROMO TOTAL SALES", MARGIN, baseline(head, y), head);
                y += head.getFontSpacing();
                if (body.promos.isEmpty()) {
                    canvas.drawText("\u2014", MARGIN, baseline(text, y), text);
                    return;
                }
                for (PdfRowMapper.PromoTotal promo : body.promos) {
                    canvas.drawText(promo.text, MARGIN, baseline(text, y), text);
                    y += text.getFontSpacing();
                }
            }
        };
    }

    private static void clip(Canvas canvas, int column, float top, String value, Paint paint, float baseline,
                             boolean right) {
        float width = columnWidth(column);
        canvas.save();
        canvas.clipRect(MARGIN + COL[column], top, MARGIN + COL[column] + width, top + paint.getFontSpacing() + 2f);
        float x = MARGIN + COL[column];
        if (right) {
            x = MARGIN + COL[column] + width - paint.measureText(value);
        }
        canvas.drawText(value == null ? "" : value, x, baseline, paint);
        canvas.restore();
    }

    private static float columnWidth(int index) {
        if (index >= COL.length - 1) {
            return CONTENT - COL[index];
        }
        return COL[index + 1] - COL[index];
    }

    private static void drawCenter(Canvas canvas, String value, Paint paint, float top) {
        float width = paint.measureText(value);
        canvas.drawText(value, (PAGE_WIDTH - width) / 2f, baseline(paint, top), paint);
    }

    private static float baseline(Paint paint, float top) {
        return top - paint.ascent();
    }

    private static String text(String value) {
        return value == null || value.isEmpty() ? "\u2014" : value;
    }

    private static String join(List<String> names) {
        StringBuilder out = new StringBuilder();
        for (String name : names) {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(name);
        }
        return out.toString();
    }

    private static Paint paint(Typeface face, float size) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(face);
        paint.setTextSize(size);
        paint.setColor(Color.BLACK);
        return paint;
    }

    private interface Item {
        float height();

        boolean repeats();

        boolean block();

        void draw(Canvas canvas, float top);
    }

    private static final class TextItem implements Item {
        private final String text;
        private final Paint paint;
        private final float extra;
        private final boolean repeats;
        private final boolean block;

        TextItem(String text, Paint paint, float extra, boolean repeats, boolean block) {
            this.text = text;
            this.paint = paint;
            this.extra = extra;
            this.repeats = repeats;
            this.block = block;
        }

        @Override
        public float height() {
            return paint.getFontSpacing() + extra;
        }

        @Override
        public boolean repeats() {
            return repeats;
        }

        @Override
        public boolean block() {
            return block;
        }

        @Override
        public void draw(Canvas canvas, float top) {
            canvas.drawText(text, MARGIN, baseline(paint, top), paint);
        }
    }
}
