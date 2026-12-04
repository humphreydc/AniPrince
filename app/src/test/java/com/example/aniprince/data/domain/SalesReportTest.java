package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Payout;
import com.example.aniprince.data.model.PayoutStatus;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.SaleLine;
import com.example.aniprince.data.model.Unit;
import com.google.firebase.Timestamp;

import org.junit.Test;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;

public class SalesReportTest {

    private static Date at(String isoDateTime) throws ParseException {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
        return f.parse(isoDateTime);
    }

    private static SaleLine sale(String productId, String name, long qty, long sale, long earning, Date soldAt) {
        SaleLine s = new SaleLine();
        s.setFarmerId("ador");
        s.setProductId(productId);
        s.setProductName(name);
        s.setCategory(Category.VEGETABLES);
        s.setUnit(Unit.KILOGRAM);
        s.setQuantityHundredths(qty);
        s.setSaleCentavos(sale);
        s.setEarningCentavos(earning);
        s.setSoldAt(new Timestamp(soldAt));
        return s;
    }

    private static Product product(String id, String name) {
        Product p = new Product();
        p.setId(id);
        p.setName(name);
        p.setCategory(Category.VEGETABLES);
        p.setUnit(Unit.KILOGRAM);
        p.setPriceCentavos(8000);
        p.setAvailableHundredths(300);
        p.setStatus(ProductStatus.ACTIVE);
        return p;
    }

    @Test
    public void totalsPerProductAndDayOnlyInsideThePeriod() throws ParseException {
        Date from = at("2026-12-01 00:00");
        Date to = at("2026-12-03 23:59");
        List<SaleLine> sales = List.of(
                sale("tomato", "Tomatoes", 250, 20000, 18000, at("2026-12-01 09:00")),
                sale("tomato", "Tomatoes", 100, 8000, 7200, at("2026-12-03 10:00")),
                sale("pechay", "Pechay", 500, 15000, 13500, at("2026-12-03 11:00")),
                sale("tomato", "Tomatoes", 999, 99900, 99900, at("2026-11-30 23:00")));

        SalesReport r = SalesReport.compute(from, to, to, sales,
                List.of(product("tomato", "Tomatoes"), product("pechay", "Pechay"), product("okra", "Okra")));

        assertEquals(43000, r.saleCentavos);
        assertEquals(38700, r.earningCentavos);
        assertEquals(3, r.lines);
        assertEquals(Long.valueOf(850), r.quantitySold.get(Unit.KILOGRAM));
        assertEquals(SalesReport.Granularity.DAY, r.granularity);
        assertEquals(3, r.series.size());
        assertEquals(18000, r.series.get(0).earningCentavos());
        assertEquals(0, r.series.get(1).earningCentavos());
        assertEquals(20700, r.lastBucketEarnings());
        assertEquals(3, r.byProduct.size());
        assertEquals("Tomatoes", r.byProduct.get(0).name());
        assertEquals(25200, r.byProduct.get(0).earningCentavos());
        assertEquals(350, r.byProduct.get(0).quantityHundredths());
        assertEquals(0, r.byProduct.get(2).earningCentavos());
    }

    @Test
    public void longPeriodsGroupByWeekThenMonth() throws ParseException {
        assertEquals(SalesReport.Granularity.WEEK,
                SalesReport.granularity(at("2026-10-01 00:00"), at("2026-12-03 00:00")));
        SalesReport year = SalesReport.compute(at("2026-01-01 00:00"), at("2026-12-03 12:00"), new Date(),
                List.of(sale("tomato", "Tomatoes", 100, 8000, 8000, at("2026-03-15 08:00"))), List.of());
        assertEquals(SalesReport.Granularity.MONTH, year.granularity);
        assertEquals(12, year.series.size());
        assertEquals(8000, year.series.get(2).earningCentavos());
        assertEquals("Mar", year.series.get(2).label());
    }

    @Test
    public void pendingPayoutIsUnpaidSalesLines() {
        Payout released = new Payout();
        released.setAmountCentavos(30000);
        released.setStatus(PayoutStatus.RELEASED);
        SaleLine paid = new SaleLine();
        paid.setEarningCentavos(30000);
        paid.setPayoutId("p1");
        SaleLine unpaid = new SaleLine();
        unpaid.setEarningCentavos(8700);

        SalesReport.PayoutSummary s = SalesReport.payoutSummary(List.of(paid, unpaid), List.of(released));
        assertEquals(30000, s.releasedCentavos());
        assertEquals(8700, s.pendingCentavos());
        assertEquals(0, SalesReport.payoutSummary(List.of(paid), List.of(released)).pendingCentavos());
    }
}
