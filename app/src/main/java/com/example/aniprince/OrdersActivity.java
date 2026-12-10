package com.example.aniprince;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;


import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderLine;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.OrderRepository;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The buyer's orders, filtered by status. Farmers have no orders screen; the co-op handles orders. */
public class OrdersActivity extends BaseActivity {

    private final OrderRepository orders = new OrderRepository();
    private List<Order> all = new ArrayList<>();
    private Set<OrderStatus> filter = EnumSet.allOf(OrderStatus.class);
    private List<View> chips;
    private String query = "";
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
        EditText search = findViewById(R.id.etSearchOrders);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                show();
            }
        });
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

    /** Header line: how many orders are still moving (hidden when none are). */
    private void summary() {
        int live = 0;
        for (Order o : all) {
            if (o.getStatus() != null && !o.getStatus().isFinal()) live++;
        }
        TextView line = findViewById(R.id.tvOrdersSummary);
        line.setText(getString(R.string.orders_summary, live));
        line.setVisibility(live == 0 ? View.GONE : View.VISIBLE);
    }

    private void filter(View chip, Set<OrderStatus> statuses) {
        filter = statuses;
        Ui.select(chips, chip);
        show();
    }

    private void show() {
        LinearLayout list = findViewById(R.id.llOrders);
        List<Order> shown = new ArrayList<>();
        for (Order o : all) {
            if (filter.contains(o.getStatus()) && matches(o)) {
                shown.add(o);
            }
        }
        LazyRows.show(list, shown, (l, o) -> Rows.order(this, l, o));
        TextView empty = findViewById(R.id.tvEmpty);
        empty.setText(query.isEmpty() ? R.string.orders_no_orders_here : R.string.orders_no_match);
        Ui.empty(this, list, shown.isEmpty());
    }

    /** Search by order number, receipt number, farm or product name. */
    private boolean matches(Order o) {
        if (query.isEmpty()) return true;
        if (has(o.getOrderNo()) || has(o.getOrderReceiptNo()) || has(o.getFarmName())) return true;
        if (o.getItems() != null) {
            for (OrderLine line : o.getItems().values()) {
                if (line != null && (has(line.getProductName()) || has(line.getFarmName()))) return true;
            }
        }
        return false;
    }

    private boolean has(String text) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(query);
    }
}
