package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.model.InventoryMovement;
import com.example.aniprince.data.model.MarketPrice;
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.Notification;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.TransactionRecord;
import com.example.aniprince.data.repo.FarmerRepository;
import com.example.aniprince.data.repo.NotificationRepository;
import com.example.aniprince.data.repo.OrderRepository;

/**
 * One screen for three simple lists: notifications, a buyer's transaction records, and market
 * prices (co-op prices next to DA / PSA reference prices).
 */
public class ListActivity extends AppCompatActivity {

    private static final String EXTRA_MODE = "mode";
    private static final String NOTIFICATIONS = "notifications";
    private static final String TRANSACTIONS = "transactions";
    private static final String MARKET_PRICES = "marketPrices";
    private static final String UNSOLD = "unsold";

    private final NotificationRepository notifications = new NotificationRepository();
    private final OrderRepository orders = new OrderRepository();
    private final FarmerRepository farmer = new FarmerRepository();

    static void openNotifications(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, NOTIFICATIONS));
    }

    static void openTransactions(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, TRANSACTIONS));
    }

    static void openUnsold(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, UNSOLD));
    }

    static void openMarketPrices(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, MARKET_PRICES));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        Refresh.attach(this, this::refresh);
        String mode = getIntent().getStringExtra(EXTRA_MODE);
        String title = switch (mode == null ? NOTIFICATIONS : mode) {
            case TRANSACTIONS -> getString(R.string.list_title_transactions);
            case MARKET_PRICES -> getString(R.string.list_title_market_prices);
            case UNSOLD -> getString(R.string.unsold_title);
            default -> getString(R.string.list_title_notifications);
        };
        Ui.topBar(this, title);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        String mode = getIntent().getStringExtra(EXTRA_MODE);
        Session.require(this, user -> {
            if (TRANSACTIONS.equals(mode)) {
                loadTransactions(user);
            } else if (UNSOLD.equals(mode)) {
                loadUnsold(user);
            } else if (MARKET_PRICES.equals(mode)) {
                loadMarketPrices(user);
            } else {
                loadNotifications(user);
            }
        });
    }

    private LinearLayout list() {
        LinearLayout list = findViewById(R.id.llList);
        list.removeAllViews();
        return list;
    }

    private void hint(String text) {
        TextView hint = findViewById(R.id.tvListHint);
        hint.setText(text);
        hint.setVisibility(View.VISIBLE);
    }

    private void loadNotifications(AuthUser user) {
        notifications.list(user, false, 100).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            LinearLayout list = list();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (Notification n : t.getResult()) {
                View row = Rows.row(list, n.getTitle(), n.getMessage(), Ui.date(n.getCreatedAt()));
                ((TextView) row.findViewById(R.id.tvRowTitle)).setTypeface(null, n.isRead() ? Typeface.NORMAL : Typeface.BOLD);
                row.setOnClickListener(v -> {
                    if (!n.isRead()) {
                        notifications.markRead(user, n.getId());
                    }
                    if (n.getOrderId() != null && user.role() != Role.FARMER) {
                        OrderDetailActivity.open(this, n.getOrderId());
                    }
                });
            }
            Ui.empty(this, list, t.getResult().isEmpty());
        });
    }

    private void loadTransactions(AuthUser user) {
        hint(getString(R.string.list_hint_transactions));
        orders.transactions(user, 100).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            LinearLayout list = list();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (TransactionRecord r : t.getResult()) {
                View row = Rows.row(list, label(r) + " · " + r.getOrderNo(), r.getTxnNo() + "\n" + Ui.date(r.getCreatedAt()),
                        Ui.money(r.getAmountCentavos()));
                row.setOnClickListener(v -> OrderDetailActivity.open(this, r.getOrderId()));
            }
            Ui.empty(this, list, t.getResult().isEmpty());
        });
    }

    /** Farmers: goods given back to them or thrown away (logged by the association as stock movements). */
    private void loadUnsold(AuthUser user) {
        hint(getString(R.string.unsold_hint));
        farmer.unsold(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            LinearLayout list = list();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (InventoryMovement m : t.getResult()) {
                String what = getString(m.getType() == MovementType.RETURNED ? R.string.unsold_returned : R.string.unsold_spoiled);
                Rows.row(list, m.getProductName(), what + (m.getReason() == null ? "" : " · " + m.getReason()) + "\n"
                        + Ui.date(m.getAt() != null ? m.getAt() : m.getCreatedAt()),
                        Ui.qty(m.getQuantityHundredths(), m.getUnit()));
            }
            Ui.empty(this, list, t.getResult().isEmpty());
        });
    }

    private void loadMarketPrices(AuthUser user) {
        hint(getString(R.string.list_hint_market_prices));
        farmer.marketPrices(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            LinearLayout list = list();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (MarketPrice m : t.getResult()) {
                String unit = m.getUnit() == null ? "" : " / " + m.getUnit().symbol();
                String sub;
                if (m.getReferencePriceCentavos() == null) {
                    sub = getString(R.string.market_no_reference);
                } else {
                    long diff = m.getCoopPriceCentavos() - m.getReferencePriceCentavos();
                    String compare = diff == 0 ? getString(R.string.market_same)
                            : getString(diff > 0 ? R.string.market_above : R.string.market_below, Ui.money(Math.abs(diff)));
                    sub = getString(R.string.market_reference,
                            m.getReferenceSource() == null ? getString(R.string.market_reference_default) : m.getReferenceSource(),
                            Ui.money(m.getReferencePriceCentavos()) + unit, compare);
                }
                if (m.getAsOf() != null) {
                    sub += "\n" + getString(R.string.market_as_of, Ui.isoDay(m.getAsOf()));
                }
                Rows.row(list, Ui.emoji(m.getCategory()) + "  " + m.getCommodity(), sub,
                        getString(R.string.market_coop_price, Ui.money(m.getCoopPriceCentavos()) + unit));
            }
            Ui.empty(this, list, t.getResult().isEmpty());
        });
    }

    private static String label(TransactionRecord r) {
        return switch (r.getType()) {
            case ORDER_PLACED -> "Order placed";
            case ORDER_ACCEPTED -> "Order accepted";
            case ORDER_REJECTED -> "Order rejected";
            case ORDER_CANCELLED -> "Order cancelled";
            case ORDER_OUT_FOR_DELIVERY -> "Out for delivery";
            case ORDER_READY_FOR_PICKUP -> "Ready for pickup";
            case ORDER_COMPLETED -> "Order completed";
            case PAYMENT_RECEIVED -> "Payment received";
            case REFUND -> "Refund";
        };
    }
}
