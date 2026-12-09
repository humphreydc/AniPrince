package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.SaleLine;
import com.example.aniprince.data.repo.AuthRepository;
import com.example.aniprince.data.repo.FarmerRepository;
import com.example.aniprince.data.repo.ProductRepository;
import com.example.aniprince.data.repo.ReportRepository;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/**
 * Farmer dashboard, read-only: today's earnings, the payout still pending, products the co-op has
 * listed, this week's earnings, low stock and the best-selling products this week. Farmers cannot
 * add or change products here; the co-op does that.
 */
public class FarmerHomeActivity extends AppCompatActivity {

    private final AuthRepository auth = new AuthRepository();
    private final ProductRepository products = new ProductRepository();
    private final ReportRepository reports = new ReportRepository();
    private final FarmerRepository farmer = new FarmerRepository();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_farmer_home);
        Refresh.attach(this, this::refresh);
        Ui.insets(this);
        findViewById(R.id.actMyProducts).setOnClickListener(v -> startActivity(new Intent(this, MyProductsActivity.class)));
        findViewById(R.id.actSales).setOnClickListener(v -> startActivity(new Intent(this, SalesReportActivity.class)));
        findViewById(R.id.llWeekCard).setOnClickListener(v -> startActivity(new Intent(this, SalesReportActivity.class)));
        findViewById(R.id.actPayouts).setOnClickListener(v -> startActivity(new Intent(this, PayoutsActivity.class)));
        findViewById(R.id.actPrices).setOnClickListener(v -> ListActivity.openMarketPrices(this));
        findViewById(R.id.actHarvest).setOnClickListener(v -> ListActivity.openUnsold(this));
        findViewById(R.id.actNotifications).setOnClickListener(v -> ListActivity.openNotifications(this));
        findViewById(R.id.llLowStock).setOnClickListener(v -> startActivity(new Intent(this, MyProductsActivity.class)));
        findViewById(R.id.btnNotifications).setOnClickListener(v -> ListActivity.openNotifications(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        Session.require(this, user -> {
            if (user.role() != Role.FARMER) {
                Navigation.openHome(this, user);
                return;
            }
            BottomNav.setup(this, user.role(), BottomNav.Tab.HOME);
            load(user);
        });
    }

    private void load(AuthUser user) {
        View root = findViewById(R.id.main);
        auth.me(user).addOnSuccessListener(this, profile -> {
            String full = profile.getFullName() == null ? "" : profile.getFullName().trim();
            String first = full.isEmpty() ? "" : full.split("\\s+")[0];
            Ui.set(root, R.id.tvGreeting, getString(R.string.common_greeting, first));
            Ui.set(root, R.id.tvFarmName, profile.getFarmProfile() == null
                    ? full : profile.getFarmProfile().getFarmName());
        });

        products.listMine(user).addOnCompleteListener(this, t -> {
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            int active = 0;
            List<String> low = new ArrayList<>();
            for (Product p : t.getResult()) {
                if (p.getStatus() == ProductStatus.ACTIVE) {
                    active++;
                    if (p.getAvailableHundredths() < SalesReport.LOW_STOCK_HUNDREDTHS) {
                        low.add(p.getName());
                    }
                }
            }
            Ui.set(root, R.id.tvProductCount, String.valueOf(active));
            findViewById(R.id.llLowStock).setVisibility(low.isEmpty() ? View.GONE : View.VISIBLE);
            Ui.set(root, R.id.tvLowStock, getString(R.string.farmer_home_low_stock, String.join(", ", low)));
        });

        // Pending payout = earnings on sold lines that no payout includes yet.
        farmer.sales(user).continueWithTask(sales -> {
            List<SaleLine> lines = sales.getResult();
            return farmer.payouts(user).continueWith(p -> SalesReport.payoutSummary(lines, p.getResult()));
        }).addOnCompleteListener(this, t -> {
            if (t.isSuccessful()) {
                Ui.set(root, R.id.tvPendingPayout, Ui.money(t.getResult().pendingCentavos()));
            }
        });

        Calendar start = Calendar.getInstance(TimeZone.getTimeZone("Asia/Manila"));
        start.add(Calendar.DAY_OF_MONTH, -6);
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        reports.build(user, start.getTime(), new Date()).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            SalesReport report = t.getResult();
            Ui.set(root, R.id.tvTodaySales, Ui.money(report.lastBucketEarnings()));
            Ui.set(root, R.id.tvWeekTotal, Ui.money(report.earningCentavos));
            Ui.bars(this, findViewById(R.id.llWeekBars), report.series, 0);

            LinearLayout top = findViewById(R.id.llTopProducts);
            top.removeAllViews();
            for (SalesReport.ProductSales p : report.byProduct) {
                if (p.earningCentavos() == 0 || top.getChildCount() >= 3) {
                    break;
                }
                Rows.row(top, Ui.emoji(p.category()) + "  " + p.name(),
                        getString(R.string.sales_report_sold, Ui.qty(p.quantityHundredths(), p.unit())),
                        Ui.money(p.earningCentavos()));
            }
            findViewById(R.id.tvNoSales).setVisibility(top.getChildCount() == 0 ? View.VISIBLE : View.GONE);
        });
    }
}
