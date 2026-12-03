package com.example.aniprince;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;

import com.example.aniprince.data.domain.Money;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.OrderStatus;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes the sales report as an A4 PDF: reporting period, total revenue, completed orders, quantity
 * sold, sales by category (chart), daily sales (chart), top products, performance, order status,
 * inventory summary and the date generated.
 */
final class ReportPdf {

    private static final int PAGE_W = 595;
    private static final int PAGE_H = 842;
    private static final int MARGIN = 40;
    private static final int GREEN = Color.rgb(0x36, 0xA6, 0x39);
    private static final int GOLD = Color.rgb(0xD9, 0xB0, 0x61);
    private static final int MUTED = Color.rgb(0x6B, 0x6B, 0x6B);

    private final PdfDocument doc = new PdfDocument();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private PdfDocument.Page page;
    private Canvas canvas;
    private int pageNo;
    private float y;

    private ReportPdf() {
    }

    static File write(Context context, SalesReport r) throws IOException {
        ReportPdf pdf = new ReportPdf();
        pdf.render(r);
        File dir = new File(context.getCacheDir(), "reports");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Cannot create the reports folder");
        }
        File file = new File(dir, "AniPrince-sales-report-" + Ui.format("yyyyMMdd-HHmm", r.generatedAt) + ".pdf");
        try (OutputStream out = new FileOutputStream(file)) {
            pdf.finish(out);
        }
        return file;
    }

    private void render(SalesReport r) {
        newPage();
        text("AniPrince sales report", 20, true, GREEN);
        text("Reporting period: " + Ui.day(r.from) + " to " + Ui.day(r.to), 11, false, Color.BLACK);
        text("Date generated: " + Ui.format("MMM d, yyyy h:mm a", r.generatedAt), 11, false, MUTED);
        gap(12);

        heading("Summary");
        row("Total sales revenue", Money.format(r.revenueCentavos));
        row("Completed orders", String.valueOf(r.completedOrders));
        row("Average order", Money.format(r.averageOrderCentavos));
        row("Total quantity sold", SalesReport.quantities(r.quantitySold));
        row("Orders accepted (of accepted + rejected)", r.acceptancePercent + "%");
        gap(8);

        heading("Sales by category");
        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        for (SalesReport.CategorySales c : r.byCategory) {
            labels.add(c.category().label());
            values.add(c.revenueCentavos());
        }
        barChart(labels, values);
        for (SalesReport.CategorySales c : r.byCategory) {
            row(c.category().label() + " (" + SalesReport.quantities(c.quantity()) + ")", Money.format(c.revenueCentavos()));
        }
        gap(8);

        heading("Daily sales");
        labels.clear();
        values.clear();
        for (SalesReport.DaySales d : r.daily) {
            labels.add(d.day().substring(5));
            values.add(d.revenueCentavos());
        }
        barChart(labels, values);
        gap(8);

        heading("Top-selling products");
        for (SalesReport.ProductSales p : r.bestSellers) {
            row(p.name() + " — " + Qty.format(p.quantityHundredths()) + " " + p.unit().symbol() + ", " + p.orders()
                    + " orders", Money.format(p.revenueCentavos()));
        }
        gap(8);

        heading("Least-selling products");
        for (SalesReport.ProductSales p : r.leastSellers) {
            row(p.name(), Money.format(p.revenueCentavos()));
        }
        gap(8);

        heading("Orders by status");
        for (OrderStatus s : OrderStatus.values()) {
            row(Ui.status(s), String.valueOf(r.ordersByStatus.get(s)));
        }
        gap(8);

        heading("Inventory summary");
        for (SalesReport.StockLine s : r.inventory) {
            row(s.name() + (s.low() ? " (low)" : "") + (s.status().name().equals("ACTIVE") ? "" : " (archived)"),
                    "available " + Qty.format(s.availableHundredths()) + " " + s.unit().symbol() + ", reserved "
                            + Qty.format(s.reservedHundredths()) + " " + s.unit().symbol());
        }
        gap(8);

        heading("Inventory movement");
        for (SalesReport.MovementLine m : r.movements) {
            row(m.type().name().replace('_', ' ').toLowerCase() + " (" + m.count() + ")", SalesReport.quantities(m.quantity()));
        }
        if (r.movements.isEmpty()) {
            text("No stock changes in this period.", 10, false, MUTED);
        }
    }

    // --------------------------------------------------------------------------- drawing

    private void newPage() {
        if (page != null) {
            doc.finishPage(page);
        }
        pageNo++;
        page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
        canvas = page.getCanvas();
        y = MARGIN;
        paint.setTextSize(9);
        paint.setColor(MUTED);
        paint.setFakeBoldText(false);
        canvas.drawText("Page " + pageNo, PAGE_W - MARGIN - 40, PAGE_H - 20, paint);
    }

    private void need(float height) {
        if (y + height > PAGE_H - MARGIN) {
            newPage();
        }
    }

    private void gap(float h) {
        y += h;
    }

    private void text(String s, float size, boolean bold, int color) {
        need(size + 6);
        paint.setTextSize(size);
        paint.setFakeBoldText(bold);
        paint.setColor(color);
        y += size + 4;
        canvas.drawText(s, MARGIN, y, paint);
    }

    private void heading(String s) {
        need(40);
        gap(4);
        text(s, 13, true, GREEN);
        paint.setColor(GOLD);
        canvas.drawLine(MARGIN, y + 4, PAGE_W - MARGIN, y + 4, paint);
        gap(8);
    }

    private void row(String label, String value) {
        need(16);
        paint.setTextSize(10);
        paint.setFakeBoldText(false);
        paint.setColor(Color.BLACK);
        y += 14;
        String l = label.length() > 70 ? label.substring(0, 67) + "..." : label;
        canvas.drawText(l, MARGIN, y, paint);
        float w = paint.measureText(value);
        canvas.drawText(value, PAGE_W - MARGIN - w, y, paint);
    }

    private void barChart(List<String> labels, List<Long> values) {
        float height = 110;
        need(height + 30);
        long biggest = 0;
        for (long v : values) {
            biggest = Math.max(biggest, v);
        }
        long max = Math.max(1, biggest);
        float top = y + 8;
        float base = top + height;
        float width = PAGE_W - 2f * MARGIN;
        float slot = width / Math.max(1, values.size());
        float barW = Math.min(40, slot * 0.6f);
        paint.setTextSize(values.size() > 15 ? 6 : 8);
        paint.setFakeBoldText(false);
        for (int i = 0; i < values.size(); i++) {
            float x = MARGIN + slot * i + (slot - barW) / 2;
            float h = height * values.get(i) / max;
            paint.setColor(values.get(i) > 0 ? GOLD : Color.rgb(0xEE, 0xE6, 0xD3));
            canvas.drawRect(x, base - Math.max(h, 2), x + barW, base, paint);
            paint.setColor(MUTED);
            String label = labels.get(i);
            canvas.drawText(label, x + barW / 2 - paint.measureText(label) / 2, base + 10, paint);
        }
        paint.setColor(MUTED);
        canvas.drawText(Money.format(biggest), MARGIN, top - 1, paint);
        y = base + 16;
    }

    private void finish(OutputStream out) throws IOException {
        doc.finishPage(page);
        doc.writeTo(out);
        doc.close();
    }
}
