package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Payout;
import com.example.aniprince.data.model.PayoutStatus;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.SaleLine;
import com.example.aniprince.data.model.Unit;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * A farmer's sales for one period, computed from the sale lines the co-op recorded and the
 * farmer's products. Nothing here is stored; the sales screen, the dashboard and the PDF read it.
 * Quantities stay per unit (kilograms and sacks are never added together). Sale lines hold no
 * buyer details, so neither does this report.
 */
public final class SalesReport {

    /** A product counts as low on stock below 5 units. */
    public static final long LOW_STOCK_HUNDREDTHS = 500;

    /** How the chart groups the period: by day up to a month, by week up to a quarter, else by month. */
    public enum Granularity { DAY, WEEK, MONTH }

    public record ProductSales(String productId, String name, Category category, Unit unit,
                               long quantityHundredths, long saleCentavos, long earningCentavos) {
    }

    public record CategorySales(Category category, long earningCentavos, Map<Unit, Long> quantity) {
    }

    /** One bar of the chart. key is the ISO date the bucket starts on. */
    public record Bucket(String key, String label, long earningCentavos) {
    }

    public record StockLine(String name, Unit unit, long availableHundredths, long priceCentavos,
                            ProductStatus status) {
        public boolean low() {
            return status == ProductStatus.ACTIVE && availableHundredths < LOW_STOCK_HUNDREDTHS;
        }
    }

    public final Date from;
    public final Date to;
    public final Date generatedAt;
    public final long saleCentavos;
    public final long earningCentavos;
    public final int lines;
    public final Map<Unit, Long> quantitySold;
    public final List<ProductSales> byProduct;
    public final List<CategorySales> byCategory;
    public final Granularity granularity;
    public final List<Bucket> series;
    public final List<StockLine> inventory;

    private SalesReport(Date from, Date to, Date generatedAt, long saleCentavos, long earningCentavos, int lines,
                        Map<Unit, Long> quantitySold, List<ProductSales> byProduct, List<CategorySales> byCategory,
                        Granularity granularity, List<Bucket> series, List<StockLine> inventory) {
        this.from = from;
        this.to = to;
        this.generatedAt = generatedAt;
        this.saleCentavos = saleCentavos;
        this.earningCentavos = earningCentavos;
        this.lines = lines;
        this.quantitySold = quantitySold;
        this.byProduct = byProduct;
        this.byCategory = byCategory;
        this.granularity = granularity;
        this.series = series;
        this.inventory = inventory;
    }

    /** Earnings in the last bucket of the chart (today, on a daily chart). */
    public long lastBucketEarnings() {
        return series.isEmpty() ? 0 : series.get(series.size() - 1).earningCentavos();
    }

    /**
     * @param sales    sale lines sold inside the period (lines outside it are ignored)
     * @param products the farmer's products, for the per-product list and the stock summary
     */
    public static SalesReport compute(Date from, Date to, Date generatedAt, List<SaleLine> sales,
                                      List<Product> products) {
        TimeZone zone = TimeZone.getTimeZone(AppRules.ZONE);
        Granularity g = granularity(from, to);

        long saleTotal = 0;
        long earningTotal = 0;
        int count = 0;
        Map<Unit, Long> sold = new EnumMap<>(Unit.class);
        Map<Category, long[]> catEarning = new EnumMap<>(Category.class);
        Map<Category, Map<Unit, Long>> catQty = new EnumMap<>(Category.class);
        Map<String, ProductSales> perProduct = new LinkedHashMap<>();
        for (Product p : products) {
            if (p.getStatus() == ProductStatus.ACTIVE) {
                perProduct.put(p.getId(), new ProductSales(p.getId(), p.getName(), p.getCategory(), p.getUnit(), 0, 0, 0));
            }
        }
        Map<String, long[]> buckets = new LinkedHashMap<>();
        Map<String, String> labels = new LinkedHashMap<>();
        Calendar c = Calendar.getInstance(zone, Locale.ENGLISH);
        c.setTime(from);
        startOf(c, g);
        while (!c.getTime().after(to)) {
            buckets.put(iso(c.getTime(), zone), new long[1]);
            labels.put(iso(c.getTime(), zone), label(c.getTime(), g, zone));
            advance(c, g);
        }

        for (SaleLine s : sales) {
            if (s.getSoldAt() == null) {
                continue;
            }
            Date at = s.getSoldAt().toDate();
            if (at.before(from) || at.after(to)) {
                continue;
            }
            count++;
            saleTotal += s.getSaleCentavos();
            earningTotal += s.getEarningCentavos();
            if (s.getUnit() != null) {
                sold.merge(s.getUnit(), s.getQuantityHundredths(), Long::sum);
            }
            if (s.getCategory() != null) {
                catEarning.computeIfAbsent(s.getCategory(), k -> new long[1])[0] += s.getEarningCentavos();
                if (s.getUnit() != null) {
                    catQty.computeIfAbsent(s.getCategory(), k -> new EnumMap<>(Unit.class))
                            .merge(s.getUnit(), s.getQuantityHundredths(), Long::sum);
                }
            }
            String key = s.getProductId() == null ? s.getProductName() : s.getProductId();
            ProductSales prev = perProduct.get(key);
            if (prev == null) {
                prev = new ProductSales(key, s.getProductName(), s.getCategory(), s.getUnit(), 0, 0, 0);
            }
            perProduct.put(key, new ProductSales(prev.productId(), prev.name(), prev.category(), prev.unit(),
                    prev.quantityHundredths() + s.getQuantityHundredths(), prev.saleCentavos() + s.getSaleCentavos(),
                    prev.earningCentavos() + s.getEarningCentavos()));

            c.setTime(at);
            startOf(c, g);
            long[] b = buckets.get(iso(c.getTime(), zone));
            if (b != null) {
                b[0] += s.getEarningCentavos();
            }
        }

        List<ProductSales> productList = new ArrayList<>(perProduct.values());
        productList.sort(Comparator.comparingLong(ProductSales::earningCentavos).reversed()
                .thenComparing(ProductSales::name, Comparator.nullsLast(Comparator.naturalOrder())));

        List<CategorySales> categories = new ArrayList<>();
        for (Map.Entry<Category, long[]> e : catEarning.entrySet()) {
            categories.add(new CategorySales(e.getKey(), e.getValue()[0],
                    catQty.getOrDefault(e.getKey(), new EnumMap<>(Unit.class))));
        }
        categories.sort(Comparator.comparingLong(CategorySales::earningCentavos).reversed());

        List<Bucket> series = new ArrayList<>();
        for (Map.Entry<String, long[]> e : buckets.entrySet()) {
            series.add(new Bucket(e.getKey(), labels.get(e.getKey()), e.getValue()[0]));
        }

        List<StockLine> stock = new ArrayList<>();
        for (Product p : products) {
            stock.add(new StockLine(p.getName(), p.getUnit(), p.getAvailableHundredths(), p.getPriceCentavos(),
                    p.getStatus()));
        }

        return new SalesReport(from, to, generatedAt, saleTotal, earningTotal, count, sold, productList, categories,
                g, series, stock);
    }

    /** Paid out by the association so far, and earned but not yet paid out. */
    public record PayoutSummary(long releasedCentavos, long pendingCentavos) {
    }

    /**
     * Released is the sum of the payout slips. Pending is the farmer's earnings on sold lines that no
     * payout includes yet (the association marks each line with its payout), so a correction carried
     * on a slip never makes the balance drift.
     */
    public static PayoutSummary payoutSummary(List<SaleLine> sales, List<Payout> payouts) {
        long released = 0;
        for (Payout p : payouts) {
            if (p.getStatus() == PayoutStatus.RELEASED) {
                released += p.getAmountCentavos();
            }
        }
        long pending = 0;
        for (SaleLine s : sales) {
            if (s.getPayoutId() == null) {
                pending += s.getEarningCentavos();
            }
        }
        return new PayoutSummary(released, pending);
    }

    /** "12.5 kg, 3 sack" */
    public static String quantities(Map<Unit, Long> byUnit) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Unit, Long> e : byUnit.entrySet()) {
            if (e.getValue() == 0) {
                continue;
            }
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(Qty.format(e.getValue())).append(' ').append(e.getKey().symbol());
        }
        return b.length() == 0 ? "0" : b.toString();
    }

    static Granularity granularity(Date from, Date to) {
        long days = (to.getTime() - from.getTime()) / (24L * 3600 * 1000);
        if (days <= 31) {
            return Granularity.DAY;
        }
        return days <= 92 ? Granularity.WEEK : Granularity.MONTH;
    }

    private static void startOf(Calendar c, Granularity g) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (g == Granularity.WEEK) {
            c.setFirstDayOfWeek(Calendar.MONDAY);
            while (c.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
                c.add(Calendar.DAY_OF_MONTH, -1);
            }
        } else if (g == Granularity.MONTH) {
            c.set(Calendar.DAY_OF_MONTH, 1);
        }
    }

    private static void advance(Calendar c, Granularity g) {
        switch (g) {
            case DAY -> c.add(Calendar.DAY_OF_MONTH, 1);
            case WEEK -> c.add(Calendar.DAY_OF_MONTH, 7);
            case MONTH -> c.add(Calendar.MONTH, 1);
        }
    }

    private static String iso(Date d, TimeZone zone) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setTimeZone(zone);
        return f.format(d);
    }

    private static String label(Date d, Granularity g, TimeZone zone) {
        SimpleDateFormat f = new SimpleDateFormat(g == Granularity.MONTH ? "MMM" : "MMM d", Locale.ENGLISH);
        f.setTimeZone(zone);
        return f.format(d);
    }
}
