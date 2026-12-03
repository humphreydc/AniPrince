package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.domain.CartLine;
import com.example.aniprince.data.domain.CheckoutPlanner;
import com.example.aniprince.data.domain.ProductSnapshot;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.model.Address;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.PaymentMethod;
import com.example.aniprince.data.repo.AuthRepository;
import com.example.aniprince.data.repo.OrderRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Checkout: delivery or pickup, address, payment method, note, and a preview of each farm's order
 * computed with the same rules the order uses. Placing the order re-checks everything in Firestore.
 */
public class CheckoutActivity extends AppCompatActivity {

    private final AuthRepository auth = new AuthRepository();
    private final OrderRepository orders = new OrderRepository();
    private List<CartActivity.Line> lines = List.of();
    private AuthUser user;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkout);
        Ui.topBar(this, getString(R.string.checkout_title));
        ((RadioGroup) findViewById(R.id.rgFulfillment)).setOnCheckedChangeListener((g, id) -> {
            boolean delivery = id == R.id.rbDelivery;
            findViewById(R.id.llAddressSection).setVisibility(delivery ? View.VISIBLE : View.GONE);
            ((RadioButton) findViewById(R.id.rbCash)).setText(delivery ? R.string.checkout_cash_delivery
                    : R.string.checkout_cash_pickup);
            preview();
        });
        findViewById(R.id.btnAddAddress).setOnClickListener(v -> Ui.addressDialog(this, a ->
                auth.addAddress(user, a).addOnCompleteListener(this, t -> {
                    if (t.isSuccessful()) {
                        loadAddresses(t.getResult().getId());
                    } else {
                        Ui.error(this, t.getException());
                    }
                })));
        findViewById(R.id.btnPlaceOrder).setOnClickListener(v -> placeOrder());
        Session.require(this, u -> {
            user = u;
            loadAddresses(null);
            CartActivity.loadLines(u).addOnCompleteListener(this, t -> {
                if (!t.isSuccessful()) {
                    Ui.error(this, t.getException());
                    return;
                }
                lines = t.getResult();
                preview();
            });
        });
    }

    private void loadAddresses(String select) {
        auth.addresses(user).addOnCompleteListener(this, t -> {
            RadioGroup group = findViewById(R.id.rgAddresses);
            group.removeAllViews();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (Address a : t.getResult()) {
                RadioButton rb = new RadioButton(this);
                rb.setId(View.generateViewId());
                rb.setText((a.getLabel() == null ? "" : a.getLabel() + " · ") + a.getRecipientName() + "\n"
                        + a.getStreet() + ", " + (a.getBarangay() == null ? "" : a.getBarangay() + ", ")
                        + a.getMunicipality() + ", " + a.getProvince());
                rb.setTag(a.getId());
                group.addView(rb);
                if (a.getId().equals(select) || (select == null && group.getChildCount() == 1)) {
                    group.check(rb.getId());
                }
            }
            boolean none = t.getResult().isEmpty();
            group.setVisibility(none ? View.GONE : View.VISIBLE);
            findViewById(R.id.tvNoAddress).setVisibility(none ? View.VISIBLE : View.GONE);
        });
    }

    private FulfillmentMethod fulfillment() {
        return ((RadioGroup) findViewById(R.id.rgFulfillment)).getCheckedRadioButtonId() == R.id.rbPickup
                ? FulfillmentMethod.PICKUP : FulfillmentMethod.DELIVERY;
    }

    private PaymentMethod payment() {
        int id = ((RadioGroup) findViewById(R.id.rgPayment)).getCheckedRadioButtonId();
        if (id == R.id.rbGcash) {
            return PaymentMethod.GCASH;
        }
        if (id == R.id.rbMaya) {
            return PaymentMethod.MAYA;
        }
        if (id == R.id.rbBank) {
            return PaymentMethod.BANK_TRANSFER;
        }
        return fulfillment() == FulfillmentMethod.PICKUP ? PaymentMethod.CASH_ON_PICKUP : PaymentMethod.CASH_ON_DELIVERY;
    }

    private String selectedAddress() {
        RadioGroup group = findViewById(R.id.rgAddresses);
        View checked = group.findViewById(group.getCheckedRadioButtonId());
        return checked == null ? null : (String) checked.getTag();
    }

    /** Shows each farm's order exactly as it will be priced (bulk prices and delivery fees included). */
    private void preview() {
        LinearLayout summary = findViewById(R.id.llSummary);
        summary.removeAllViews();
        Button place = findViewById(R.id.btnPlaceOrder);
        if (user == null || lines.isEmpty()) {
            Rows.row(summary, getString(R.string.checkout_empty), null, "");
            place.setEnabled(false);
            return;
        }
        List<CartLine> cartLines = new ArrayList<>();
        Map<String, ProductSnapshot> snapshots = new HashMap<>();
        for (CartActivity.Line l : lines) {
            cartLines.add(new CartLine(l.item().getProductId(), l.item().getQuantityHundredths()));
            if (l.product() != null) {
                snapshots.put(l.product().getId(), ProductSnapshot.of(l.product()));
            }
        }
        try {
            long grand = 0;
            for (CheckoutPlanner.OrderDraft d : CheckoutPlanner.plan(user.uid(), user.role(), cartLines, snapshots,
                    fulfillment())) {
                Rows.row(summary, d.farmName(), null, "");
                for (CheckoutPlanner.DraftLine line : d.lines()) {
                    Rows.row(summary, line.product().name(),
                            Qty.format(line.quantityHundredths()) + " " + line.product().unit().symbol() + " × "
                                    + Ui.money(line.unitPriceCentavos())
                                    + (line.tier().name().equals("BULK") ? getString(R.string.checkout_bulk_tag) : ""),
                            Ui.money(line.lineTotalCentavos()));
                }
                if (d.deliveryFeeCentavos() > 0) {
                    Rows.row(summary, getString(R.string.checkout_delivery_fee), null, Ui.money(d.deliveryFeeCentavos()));
                }
                grand += d.totalCentavos();
            }
            Rows.row(summary, getString(R.string.checkout_total), null, Ui.money(grand));
            place.setEnabled(true);
            place.setAlpha(1f);
        } catch (AppException e) {
            Rows.row(summary, getString(R.string.checkout_fix_cart), e.getMessage(), "");
            place.setEnabled(false);
            place.setAlpha(0.5f);
        }
    }

    private void placeOrder() {
        Button place = findViewById(R.id.btnPlaceOrder);
        place.setEnabled(false);
        String addressId = fulfillment() == FulfillmentMethod.DELIVERY ? selectedAddress() : null;
        orders.checkout(user, new Commands.Checkout(fulfillment(), addressId, payment(),
                Ui.text(findViewById(R.id.etNote)), null)).addOnCompleteListener(this, t -> {
            place.setEnabled(true);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            Commands.CheckoutResult r = t.getResult();
            StringBuilder msg = new StringBuilder();
            for (Commands.PlacedOrder o : r.orders()) {
                msg.append(o.orderNo()).append(" · ").append(o.farmName()).append(" · ").append(Ui.money(o.totalCentavos()))
                        .append('\n');
            }
            msg.append('\n').append(getString(R.string.checkout_placed_total, Ui.money(r.grandTotalCentavos())));
            if (!r.failures().isEmpty()) {
                msg.append("\n\n").append(getString(R.string.checkout_not_placed)).append('\n')
                        .append(String.join("\n", r.failures()));
            }
            if (payment() != PaymentMethod.CASH_ON_DELIVERY && payment() != PaymentMethod.CASH_ON_PICKUP) {
                msg.append("\n\n").append(getString(R.string.checkout_epay_note));
            }
            new AlertDialog.Builder(this)
                    .setTitle(R.string.checkout_placed_title)
                    .setMessage(msg.toString())
                    .setCancelable(false)
                    .setPositiveButton(R.string.checkout_view_orders, (d, w) -> {
                        Intent i = new Intent(this, OrdersActivity.class);
                        i.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                        startActivity(i);
                        finish();
                    })
                    .show();
        });
    }
}
