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
import com.example.aniprince.data.domain.AppRules;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.ReportRepository;

import java.io.File;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/**
 * My Sales: what the farmer sold and earned today, this week, this month or this year, per
 * product and category, with a PDF export. Totals only: buyers and orders stay with the co-op.
 */
public class SalesReportActivity extends AppCompatActivity {

    private final ReportRepository reports = new ReportRepository();
    private AuthUser user;
    private SalesReport report;
    private List<View> chips;
    private View shownChip;
    private Date shownFrom;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sales_report);
        Refresh.attach(this, () -> {
            if (shownChip != null) {
                load(shownChip, shownFrom);
            }
        });
        Ui.topBar(this, getString(R.string.report_title));
        View today = findViewById(R.id.chipToday);
        View week = findViewById(R.id.chipWeek);
        View month = findViewById(R.id.chipMonth);
        View year = findViewById(R.id.chipYear);
        chips = List.of(today, week, month, year);
        today.setOnClickListener(v -> load(v, startOf(Calendar.HOUR_OF_DAY)));
        week.setOnClickListener(v -> load(v, startOf(Calendar.DAY_OF_WEEK)));
        month.setOnClickListener(v -> load(v, startOf(Calendar.DAY_OF_MONTH)));
        year.setOnClickListener(v -> load(v, startOf(Calendar.DAY_OF_YEAR)));
        findViewById(R.id.btnExportPdf).setOnClickListener(v -> exportPdf());
        Session.require(this, u -> {
            if (u.role() != Role.FARMER) {
                finish();
                return;
            }
            user = u;
            // Sales is one of the farmer's bottom tabs, so keep the bar here and drop the back arrow.
            BottomNav.setup(this, u.role(), BottomNav.Tab.SALES);
            findViewById(R.id.btnBack).setVisibility(View.GONE);
            load(week, startOf(Calendar.DAY_OF_WEEK));
        });
    }

    private void load(View chip, Date from) {
        if (user == null) {
            return;
        }
        Ui.select(chips, chip);
        shownChip = chip;
        shownFrom = from;
        Button export = findViewById(R.id.btnExportPdf);
        export.setEnabled(false);
        for (View c : chips) {
            Busy.clear(c);
            c.setEnabled(true);
        }
        Busy.set(chip, true);   // the period being loaded spins until its numbers are in
        reports.build(user, from, new Date()).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            Busy.set(chip, false);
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
        Ui.set(root, R.id.tvPeriod, getString(R.string.report_period, Ui.day(r.from), Ui.day(r.to)) + "\n"
                + getString(R.string.sales_report_privacy));
        Ui.set(root, R.id.tvEarnings, Ui.money(r.earningCentavos));
        Ui.set(root, R.id.tvSalesValue, Ui.money(r.saleCentavos));
        Ui.set(root, R.id.tvQtySold, SalesReport.quantities(r.quantitySold));
        Ui.set(root, R.id.tvChartTitle, getString(switch (r.granularity) {
            case DAY -> R.string.sales_report_earnings_by_day;
            case WEEK -> R.string.sales_report_earnings_by_week;
            case MONTH -> R.string.sales_report_earnings_by_month;
        }));
        Ui.bars(this, findViewById(R.id.llChart), r.series, r.series.size() > 14 ? 14 : 36);

        LinearLayout products = clear(R.id.llProducts);
        for (SalesReport.ProductSales p : r.byProduct) {
            Rows.row(products, Ui.emoji(p.category()) + "  " + p.name(),
                    getString(R.string.sales_report_sold, Ui.qty(p.quantityHundredths(), p.unit())),
                    Ui.money(p.earningCentavos()));
        }
        if (r.byProduct.isEmpty()) {
            Rows.row(products, getString(R.string.report_no_products), null, "");
        }

        LinearLayout categories = clear(R.id.llCategories);
        for (SalesReport.CategorySales c : r.byCategory) {
            Rows.row(categories, Ui.emoji(c.category()) + "  " + c.category().label(),
                    SalesReport.quantities(c.quantity()), Ui.money(c.earningCentavos()));
        }
        if (r.byCategory.isEmpty()) {
            Rows.row(categories, getString(R.string.sales_report_no_sales), null, "");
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

    /**
     * Midnight today (HOUR_OF_DAY), on Monday this week (DAY_OF_WEEK), on the 1st of this month
     * (DAY_OF_MONTH) or on January 1 (DAY_OF_YEAR), Philippine time.
     */
    private static Date startOf(int field) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(AppRules.ZONE));
        if (field == Calendar.DAY_OF_WEEK) {
            while (c.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
                c.add(Calendar.DAY_OF_MONTH, -1);
            }
        } else if (field != Calendar.HOUR_OF_DAY) {
            c.set(field, 1);
        }
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }
}
