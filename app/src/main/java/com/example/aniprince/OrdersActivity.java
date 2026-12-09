package com.example.aniprince;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;


import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.OrderRepository;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The buyer's orders, filtered by status. Farmers have no orders screen; the co-op handles orders. */
public class OrdersActivity extends BaseActivity {

    private final OrderRepository orders = new OrderRepository();
    private List<Order> all = new ArrayList<>();
    private Set<OrderStatus> filter = EnumSet.allOf(OrderStatus.class);
    private List<View> chips;
    private AuthUser user;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_orders);
        Refresh.attach(this, this::refresh);
        Ui.insets(this);
        View all = findViewById(R.id.chipAllOrders);
        View pending = findViewById(R.id.chipPending);
        View active = findViewById(R.id.chipActive);
        View done = findViewById(R.id.chipDone);
        View closed = findViewById(R.id.chipClosed);
        chips = List.of(all, pending, active, done, closed);
        all.setOnClickListener(v -> filter(v, EnumSet.allOf(OrderStatus.class)));
        pending.setOnClickListener(v -> filter(v, EnumSet.of(OrderStatus.PENDING)));
        active.setOnClickListener(v -> filter(v, EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.OUT_FOR_DELIVERY,
                OrderStatus.READY_FOR_PICKUP)));
        done.setOnClickListener(v -> filter(v, EnumSet.of(OrderStatus.COMPLETED)));
        closed.setOnClickListener(v -> filter(v, EnumSet.of(OrderStatus.CANCELLED, OrderStatus.REJECTED)));
        Ui.select(chips, all);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        Session.require(this, u -> {
            if (u.role() == Role.FARMER) {
                Navigation.openHome(this, u);
                return;
            }
            user = u;
            BottomNav.setup(this, u.role(), BottomNav.Tab.ORDERS);
            Ui.set(findViewById(R.id.main), R.id.tvTitle, getString(R.string.orders_title_buyer));
            orders.cancelOverdueOrders(u).addOnCompleteListener(this, x -> load());
        });
    }

    private void load() {
        orders.list(user, null, 100).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            all = t.getResult();
            summary();
            show();
        });
    }

    /** Header line: how many orders are moving and what was spent on completed ones. */
    private void summary() {
        int live = 0;
        long spent = 0;
        for (Order o : all) {
            if (o.getStatus() == OrderStatus.COMPLETED) spent += o.getTotalCentavos();
            else if (o.getStatus() != null && !o.getStatus().isFinal()) live++;
        }
        TextView line = findViewById(R.id.tvOrdersSummary);
        line.setText(getString(R.string.orders_summary, live, Ui.money(spent)));
        line.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void filter(View chip, Set<OrderStatus> statuses) {
        filter = statuses;
        Ui.select(chips, chip);
        show();
    }

    private void show() {
        LinearLayout list = findViewById(R.id.llOrders);
        list.removeAllViews();
        for (Order o : all) {
            if (filter.contains(o.getStatus())) {
                Rows.order(this, list, o);
            }
        }
        Ui.empty(this, list, list.getChildCount() == 0);
    }
}
