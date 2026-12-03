package com.example.aniprince;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.ReportRepository;

import java.io.File;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/** Sales, product, category, demand, order status and inventory analytics for a period, with a PDF export. */
public class SalesReportActivity extends AppCompatActivity {

    private final ReportRepository reports = new ReportRepository();
    private AuthUser user;
    private SalesReport report;
    private List<View> chips;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sales_report);
        Ui.topBar(this, getString(R.string.report_title));
        View c7 = findViewById(R.id.chip7);
        View c30 = findViewById(R.id.chip30);
        View cMonth = findViewById(R.id.chipMonth);
        View cYear = findViewById(R.id.chipYear);
        chips = List.of(c7, c30, cMonth, cYear);
        c7.setOnClickListener(v -> load(v, daysAgo(6)));
        c30.setOnClickListener(v -> load(v, daysAgo(29)));
        cMonth.setOnClickListener(v -> load(v, startOf(Calendar.DAY_OF_MONTH)));
        cYear.setOnClickListener(v -> load(v, startOf(Calendar.DAY_OF_YEAR)));
        findViewById(R.id.btnExportPdf).setOnClickListener(v -> exportPdf());
        Session.require(this, u -> {
            if (u.role() != Role.FARMER) {
                finish();
                return;
            }
            user = u;
            load(c7, daysAgo(6));
        });
    }

    private void load(View chip, Date from) {
        if (user == null) {
            return;
        }
        Ui.select(chips, chip);
        Button export = findViewById(R.id.btnExportPdf);
        export.setEnabled(false);
        reports.build(user, from, new Date()).addOnCompleteListener(this, t -> {
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            report = t.getResult();
            render(report);
            export.setEnabled(true);
        });
    }

    private void render(SalesReport r) {
        View root = findViewById(R.id.main);
        Ui.set(root, R.id.tvPeriod, getString(R.string.report_period, Ui.day(r.from), Ui.day(r.to)));
        Ui.set(root, R.id.tvRevenue, Ui.money(r.revenueCentavos));
        Ui.set(root, R.id.tvCompleted, String.valueOf(r.completedOrders));
        Ui.set(root, R.id.tvAvgOrder, Ui.money(r.averageOrderCentavos));
        Ui.set(root, R.id.tvAcceptance, r.acceptancePercent + "%");
        Ui.set(root, R.id.tvQtySold, SalesReport.quantities(r.quantitySold));
        Ui.bars(this, findViewById(R.id.llDaily), r.daily, r.daily.size() > 14 ? "d" : "MMM d", r.daily.size() > 14 ? 14 : 36);

        LinearLayout categories = clear(R.id.llCategories);
        for (SalesReport.CategorySales c : r.byCategory) {
            Rows.row(categories, Ui.emoji(c.category()) + "  " + c.category().label(),
                    SalesReport.quantities(c.quantity()), Ui.money(c.revenueCentavos()));
        }
        products(clear(R.id.llBest), r.bestSellers);
        products(clear(R.id.llLeast), r.leastSellers);
        LinearLayout demand = clear(R.id.llDemand);
        for (SalesReport.ProductSales p : r.mostOrdered) {
            Rows.row(demand, p.name(), Ui.qty(p.quantityHundredths(), p.unit()),
                    getString(R.string.report_orders_count, p.orders()));
        }
        LinearLayout status = clear(R.id.llStatus);
        for (OrderStatus s : OrderStatus.values()) {
            Rows.row(status, Ui.status(s), null, String.valueOf(r.ordersByStatus.get(s)));
        }
        LinearLayout inventory = clear(R.id.llInventory);
        for (SalesReport.StockLine s : r.inventory) {
            Rows.row(inventory, s.name() + (s.low() ? "  ⚠️" : ""),
                    getString(R.string.my_products_stock, Ui.qty(s.availableHundredths(), s.unit()),
                            Ui.qty(s.reservedHundredths(), s.unit())),
                    s.status().name().equals("ACTIVE") ? "" : getString(R.string.my_products_archived));
        }
        LinearLayout moves = clear(R.id.llMovements);
        for (SalesReport.MovementLine m : r.movements) {
            Rows.row(moves, m.type().name().replace('_', ' ').toLowerCase(), SalesReport.quantities(m.quantity()),
                    String.valueOf(m.count()));
        }
        if (r.movements.isEmpty()) {
            Rows.row(moves, getString(R.string.report_no_movement), null, "");
        }
    }

    private void products(LinearLayout list, List<SalesReport.ProductSales> items) {
        for (SalesReport.ProductSales p : items) {
            Rows.row(list, p.name(), Qty.format(p.quantityHundredths()) + " " + p.unit().symbol(),
                    Ui.money(p.revenueCentavos()));
        }
        if (items.isEmpty()) {
            Rows.row(list, getString(R.string.report_no_products), null, "");
        }
    }

    private LinearLayout clear(int id) {
        LinearLayout l = findViewById(id);
        l.removeAllViews();
        return l;
    }

    private void exportPdf() {
        if (report == null) {
            return;
        }
        try {
            File pdf = ReportPdf.write(this, report);
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", pdf);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("application/pdf");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, getString(R.string.report_share_title)));
        } catch (java.io.IOException e) {
            Ui.error(this, e);
        }
    }

    private static Date daysAgo(int days) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Manila"));
        c.add(Calendar.DAY_OF_MONTH, -days);
        midnight(c);
        return c.getTime();
    }

    private static Date startOf(int field) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Manila"));
        c.set(field, 1);
        midnight(c);
        return c.getTime();
    }

    private static void midnight(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }
}
