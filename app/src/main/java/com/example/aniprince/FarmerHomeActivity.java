package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.AuthRepository;
import com.example.aniprince.data.repo.OrderRepository;
import com.example.aniprince.data.repo.ProductRepository;
import com.example.aniprince.data.repo.ReportRepository;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/** Farmer dashboard: today's sales, new orders, products, this week's sales, low stock, recent orders. */
public class FarmerHomeActivity extends AppCompatActivity {

    private final AuthRepository auth = new AuthRepository();
    private final OrderRepository orders = new OrderRepository();
    private final ProductRepository products = new ProductRepository();
    private final ReportRepository reports = new ReportRepository();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_farmer_home);
        Ui.insets(this);
        findViewById(R.id.actAddProduct).setOnClickListener(v -> startActivity(new Intent(this, ProductFormActivity.class)));
        findViewById(R.id.actMyProducts).setOnClickListener(v -> startActivity(new Intent(this, MyProductsActivity.class)));
        findViewById(R.id.actOrders).setOnClickListener(v -> startActivity(new Intent(this, OrdersActivity.class)));
        findViewById(R.id.actReport).setOnClickListener(v -> startActivity(new Intent(this, SalesReportActivity.class)));
        findViewById(R.id.tvSeeAllOrders).setOnClickListener(v -> startActivity(new Intent(this, OrdersActivity.class)));
        findViewById(R.id.llLowStock).setOnClickListener(v -> startActivity(new Intent(this, MyProductsActivity.class)));
        findViewById(R.id.btnNotifications).setOnClickListener(v -> ListActivity.openNotifications(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        Session.require(this, user -> {
            if (user.role() != Role.FARMER) {
                Navigation.openHome(this, user);
                return;
            }
            BottomNav.setup(this, user.role(), BottomNav.Tab.HOME);
            // No server runs the 24-hour auto-cancel, so the app does it for this farmer's orders on open.
            orders.cancelOverdueOrders(user).addOnCompleteListener(this, t -> load(user));
        });
    }

    private void load(AuthUser user) {
        auth.me(user).addOnSuccessListener(this, profile -> {
            String first = profile.getFullName().split(" ")[0];
            Ui.set(findViewById(R.id.main), R.id.tvGreeting, getString(R.string.common_greeting, first));
            Ui.set(findViewById(R.id.main), R.id.tvFarmName, profile.getFarmProfile() == null
                    ? profile.getFullName() : profile.getFarmProfile().getFarmName());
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
            Ui.set(findViewById(R.id.main), R.id.tvProductCount, String.valueOf(active));
            findViewById(R.id.llLowStock).setVisibility(low.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
            Ui.set(findViewById(R.id.main), R.id.tvLowStock,
                    getString(R.string.farmer_home_low_stock, String.join(", ", low)));
        });

        orders.list(user, OrderStatus.PENDING, 100).addOnSuccessListener(this, list ->
                Ui.set(findViewById(R.id.main), R.id.tvNewOrders, String.valueOf(list.size())));

        orders.list(user, null, 5).addOnCompleteListener(this, t -> {
            LinearLayout container = findViewById(R.id.llRecentOrders);
            container.removeAllViews();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (Order o : t.getResult()) {
                Rows.order(this, container, o, Role.FARMER);
            }
            findViewById(R.id.tvNoOrders).setVisibility(t.getResult().isEmpty()
                    ? android.view.View.VISIBLE : android.view.View.GONE);
        });

        Calendar start = Calendar.getInstance(TimeZone.getTimeZone("Asia/Manila"));
        start.add(Calendar.DAY_OF_MONTH, -6);
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        reports.build(user, start.getTime(), new Date()).addOnSuccessListener(this, report -> {
            List<SalesReport.DaySales> days = report.daily;
            long today = days.isEmpty() ? 0 : days.get(days.size() - 1).revenueCentavos();
            Ui.set(findViewById(R.id.main), R.id.tvTodaySales, Ui.money(today));
            Ui.set(findViewById(R.id.main), R.id.tvWeekTotal, Ui.money(report.revenueCentavos));
            Ui.bars(this, findViewById(R.id.llWeekBars), days, "EEE", 0);
        });
    }
}
