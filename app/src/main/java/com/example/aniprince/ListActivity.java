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
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.Notification;
import com.example.aniprince.data.model.TransactionRecord;
import com.example.aniprince.data.repo.NotificationRepository;
import com.example.aniprince.data.repo.OrderRepository;
import com.example.aniprince.data.repo.ProductRepository;

/** One screen for three simple lists: notifications, transaction records, and the farmer's inventory log. */
public class ListActivity extends AppCompatActivity {

    private static final String EXTRA_MODE = "mode";
    private static final String EXTRA_PRODUCT_ID = "productId";
    private static final String EXTRA_PRODUCT_NAME = "productName";
    private static final String NOTIFICATIONS = "notifications";
    private static final String TRANSACTIONS = "transactions";
    private static final String MOVEMENTS = "movements";

    private final NotificationRepository notifications = new NotificationRepository();
    private final OrderRepository orders = new OrderRepository();
    private final ProductRepository products = new ProductRepository();

    static void openNotifications(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, NOTIFICATIONS));
    }

    static void openTransactions(Activity from) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, TRANSACTIONS));
    }

    /** The farmer's stock log, for one product or (productId null) all products. */
    static void openInventoryLog(Activity from, String productId, String productName) {
        from.startActivity(new Intent(from, ListActivity.class).putExtra(EXTRA_MODE, MOVEMENTS)
                .putExtra(EXTRA_PRODUCT_ID, productId).putExtra(EXTRA_PRODUCT_NAME, productName));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        String mode = getIntent().getStringExtra(EXTRA_MODE);
        String title = switch (mode == null ? NOTIFICATIONS : mode) {
            case TRANSACTIONS -> getString(R.string.list_title_transactions);
            case MOVEMENTS -> getIntent().getStringExtra(EXTRA_PRODUCT_NAME) == null
                    ? getString(R.string.list_title_inventory)
                    : getString(R.string.list_title_inventory_for, getIntent().getStringExtra(EXTRA_PRODUCT_NAME));
            default -> getString(R.string.list_title_notifications);
        };
        Ui.topBar(this, title);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String mode = getIntent().getStringExtra(EXTRA_MODE);
        Session.require(this, user -> {
            if (TRANSACTIONS.equals(mode)) {
                loadTransactions(user);
            } else if (MOVEMENTS.equals(mode)) {
                loadMovements(user, getIntent().getStringExtra(EXTRA_PRODUCT_ID));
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
                    if (n.getOrderId() != null) {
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

    private void loadMovements(AuthUser user, String productId) {
        hint(getString(R.string.list_hint_inventory));
        products.movements(user, productId, 100).addOnCompleteListener(this, t -> {
            LinearLayout list = list();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (InventoryMovement m : t.getResult()) {
                boolean in = m.getType() == MovementType.HARVEST_IN || m.getType() == MovementType.ADJUST_IN
                        || m.getType() == MovementType.RETURN_IN || m.getType() == MovementType.RELEASE;
                boolean neutral = m.getType() == MovementType.SALE;
                String sign = neutral ? "" : (in ? "+" : "−");
                String sub = getString(R.string.list_movement_after, Ui.qty(m.getAvailableAfterHundredths(), m.getUnit()),
                        Ui.qty(m.getReservedAfterHundredths(), m.getUnit())) + "\n" + Ui.date(m.getCreatedAt())
                        + (m.getReason() == null ? "" : "\n" + m.getReason());
                Rows.row(list, movement(m.getType()) + " · " + m.getProductName(), sub,
                        sign + Ui.qty(m.getQuantityHundredths(), m.getUnit()));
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
            case ORDER_COMPLETED -> "Order completed";
            case PAYMENT_RECEIVED -> "Payment received";
            case REFUND -> "Refund";
        };
    }

    private static String movement(MovementType t) {
        return switch (t) {
            case HARVEST_IN -> "Harvest added";
            case RESERVE -> "Reserved for an order";
            case RELEASE -> "Reservation released";
            case SALE -> "Sold";
            case RETURN_IN -> "Returned to stock";
            case ADJUST_IN -> "Stock added";
            case ADJUST_OUT -> "Stock removed";
            case SPOILAGE_OUT -> "Spoiled";
        };
    }
}
