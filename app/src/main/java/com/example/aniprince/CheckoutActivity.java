package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.domain.AppRules;
import com.example.aniprince.data.domain.CartLine;
import com.example.aniprince.data.domain.CheckoutPlanner;
import com.example.aniprince.data.domain.ProductSnapshot;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.model.Address;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.PaymentMethod;
import com.example.aniprince.data.model.Settings;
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
public class CheckoutActivity extends BaseActivity {

    private final AuthRepository auth = new AuthRepository();
    private final OrderRepository orders = new OrderRepository();
    /** Intent extra: the cart items ticked for this order (all of the cart when missing). */
    static final String EXTRA_PRODUCT_IDS = "productIds";

    private List<CartActivity.Line> lines = List.of();
    /** Ticked product ids, or null for the whole cart. */
    private List<String> productIds;
    private AuthUser user;
    /** The buyer's profile (name, phone, email, business), for the Your details card. Null until loaded. */
    private com.example.aniprince.data.model.UserProfile me;
    /** Addresses shown as choices, by id, so the details card can show the chosen one. */
    private final Map<String, Address> addressById = new HashMap<>();
    /** settings/main: delivery on or off, the fee, the pickup address and hours. Null until loaded. */
    private Settings settings;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkout);
        productIds = getIntent().getStringArrayListExtra(EXTRA_PRODUCT_IDS);
        Ui.topBar(this, getString(R.string.checkout_title));
        ((RadioGroup) findViewById(R.id.rgFulfillment)).setOnCheckedChangeListener((g, id) -> {
            showFulfillment();
            preview();
            showCustomer();
        });
        ((RadioGroup) findViewById(R.id.rgAddresses)).setOnCheckedChangeListener((g, id) -> showCustomer());
        findViewById(R.id.tvEditDetails).setOnClickListener(v -> startActivity(new Intent(this, ProfileActivity.class)));
        ((RadioGroup) findViewById(R.id.rgPayment)).setOnCheckedChangeListener((g, id) -> showPayment());
        findViewById(R.id.btnAddAddress).setOnClickListener(v -> Ui.addressDialog(this, a ->
                auth.addAddress(user, a).addOnCompleteListener(this, t -> {
                    if (t.isSuccessful()) {
                        loadAddresses(t.getResult().getId());
                    } else {
                        Ui.error(this, t.getException());
                    }
                })));
        findViewById(R.id.btnPlaceOrder).setOnClickListener(v -> placeOrder());
        showFulfillment();
        Session.require(this, u -> {
            user = u;
            loadCustomer();
            loadAddresses(null);
            orders.settings().addOnCompleteListener(this, t -> {
                if (!t.isSuccessful()) {
                    Ui.error(this, t.getException());
                    return;
                }
                settings = t.getResult();
                showFulfillment();
                preview();
                showCustomer();
            });
            CartActivity.loadLines(u).addOnCompleteListener(this, t -> {
                if (!t.isSuccessful()) {
                    Ui.error(this, t.getException());
                    return;
                }
                lines = new ArrayList<>();
                for (CartActivity.Line l : t.getResult()) {
                    if (productIds == null || productIds.contains(l.item().getProductId())) lines.add(l);
                }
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
            addressById.clear();
            for (Address a : t.getResult()) {
                addressById.put(a.getId(), a);
                RadioButton rb = new RadioButton(this);
                rb.setId(View.generateViewId());
                rb.setText((a.getLabel() == null ? "" : a.getLabel() + " · ") + a.getRecipientName()
                        + (a.getPhone() == null || a.getPhone().isEmpty() ? "" : " · " + a.getPhone()) + "\n"
                        + addressLine(a));
                rb.setTag(a.getId());
                group.addView(rb);
                if (a.getId().equals(select) || (select == null && group.getChildCount() == 1)) {
                    group.check(rb.getId());
                }
            }
            boolean none = t.getResult().isEmpty();
            group.setVisibility(none ? View.GONE : View.VISIBLE);
            findViewById(R.id.tvNoAddress).setVisibility(none ? View.VISIBLE : View.GONE);
            showCustomer();
        });
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        // Back from Profile (Edit) or Addresses: show the latest details.
        if (user != null) {
            loadCustomer();
            loadAddresses(selectedAddress());
        }
    }

    private void loadCustomer() {
        auth.me(user).addOnCompleteListener(this, t -> {
            if (t.isSuccessful()) {
                me = t.getResult();
            }
            showCustomer();
        });
    }

    private static String addressLine(Address a) {
        return a.getStreet() + ", " + (a.getBarangay() == null ? "" : a.getBarangay() + ", ")
                + a.getMunicipality() + ", " + a.getProvince();
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** Your details: name, contact number, email, business, and where the order goes. */
    private void showCustomer() {
        LinearLayout list = findViewById(R.id.llCustomer);
        list.removeAllViews();
        if (me == null) {
            Rows.row(list, getString(R.string.loading), null, "");
            return;
        }
        Rows.row(list, getString(R.string.checkout_detail_name), blank(me.getFullName()) ? "" : me.getFullName(), "");
        View phone = Rows.row(list, getString(R.string.checkout_detail_phone),
                blank(me.getPhone()) ? getString(R.string.checkout_detail_no_phone) : me.getPhone(), "");
        if (blank(me.getPhone())) {
            ((TextView) phone.findViewById(R.id.tvRowSubtitle)).setTextColor(getColor(R.color.danger));
        }
        if (!blank(me.getEmail())) {
            Rows.row(list, getString(R.string.checkout_detail_email), me.getEmail(), "");
        }
        String business = me.getBusinessName() != null ? me.getBusinessName()
                : me.getBusinessProfile() == null ? null : me.getBusinessProfile().getBusinessName();
        if (Boolean.TRUE.equals(me.getIsBusiness()) && !blank(business)) {
            Rows.row(list, getString(R.string.checkout_detail_business), business, "");
        }
        if (fulfillment() == FulfillmentMethod.DELIVERY) {
            Address a = addressById.get(selectedAddress());
            String to = a == null ? getString(R.string.checkout_detail_choose_address)
                    : a.getRecipientName() + (blank(a.getPhone()) ? "" : " · " + a.getPhone()) + "\n" + addressLine(a)
                    + (blank(a.getNotes()) ? "" : "\n" + a.getNotes());
            Rows.row(list, getString(R.string.checkout_detail_deliver_to), to, "");
        } else if (settings != null && !blank(settings.pickupAddress())) {
            Rows.row(list, getString(R.string.checkout_detail_pickup_at), settings.pickupAddress()
                    + (blank(settings.pickupHours()) ? "" : "\n" + settings.pickupHours()), "");
        }
    }

    /** Pickup is always offered; delivery only when the association turned it on in Settings. */
    private void showFulfillment() {
        RadioButton delivery = findViewById(R.id.rbDelivery);
        boolean deliveryOn = settings != null && settings.deliveryEnabled();
        delivery.setEnabled(deliveryOn);
        if (!deliveryOn && delivery.isChecked()) {
            ((RadioGroup) findViewById(R.id.rgFulfillment)).check(R.id.rbPickup);
            return; // the change listener calls back here
        }
        boolean isDelivery = fulfillment() == FulfillmentMethod.DELIVERY;
        findViewById(R.id.llAddressSection).setVisibility(isDelivery ? View.VISIBLE : View.GONE);
        TextView info = findViewById(R.id.tvFulfillmentInfo);
        if (settings == null) {
            info.setText("");
        } else if (!settings.saved()) {
            info.setText(R.string.checkout_not_ready);
        } else if (isDelivery) {
            String area = settings.deliveryArea() == null || settings.deliveryArea().isEmpty() ? "" : " · " + settings.deliveryArea();
            info.setText(getString(R.string.checkout_delivery_info, Ui.money(settings.deliveryFeeCentavos()), area));
        } else {
            String hours = settings.pickupHours() == null || settings.pickupHours().isEmpty() ? "" : " (" + settings.pickupHours() + ")";
            String pickup = getString(R.string.checkout_pickup_info,
                    settings.pickupAddress() == null ? "" : settings.pickupAddress(), hours);
            info.setText(deliveryOn ? pickup : pickup + "\n" + getString(R.string.checkout_delivery_off));
        }
        RadioButton cash = findViewById(R.id.rbCash);
        cash.setText(isDelivery ? R.string.checkout_cash_delivery : R.string.checkout_cash_pickup);
    }

    private void showPayment() {
        ((TextView) findViewById(R.id.tvPaymentInfo)).setText(payment() == PaymentMethod.HITPAY
                ? R.string.checkout_hitpay_info : R.string.checkout_cash_info);
    }

    private FulfillmentMethod fulfillment() {
        return ((RadioGroup) findViewById(R.id.rgFulfillment)).getCheckedRadioButtonId() == R.id.rbDelivery
                ? FulfillmentMethod.DELIVERY : FulfillmentMethod.PICKUP;
    }

    private PaymentMethod payment() {
        int id = ((RadioGroup) findViewById(R.id.rgPayment)).getCheckedRadioButtonId();
        return id == R.id.rbHitpay ? PaymentMethod.HITPAY : PaymentMethod.CASH;
    }

    private String selectedAddress() {
        RadioGroup group = findViewById(R.id.rgAddresses);
        View checked = group.findViewById(group.getCheckedRadioButtonId());
        return checked == null ? null : (String) checked.getTag();
    }

    /** Shows the order exactly as it will be priced (bulk prices and the delivery fee included). */
    private void preview() {
        LinearLayout summary = findViewById(R.id.llSummary);
        summary.removeAllViews();
        Button place = findViewById(R.id.btnPlaceOrder);
        if (user == null || settings == null || lines.isEmpty()) {
            Rows.row(summary, getString(lines.isEmpty() ? R.string.checkout_empty : R.string.loading), null, "");
            enable(place, false);
            return;
        }
        if (!settings.saved()) {
            Rows.row(summary, getString(R.string.checkout_not_ready), null, "");
            enable(place, false);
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
            CheckoutPlanner.OrderDraft d = CheckoutPlanner.plan(user.uid(), user.role(), cartLines, snapshots,
                    fulfillment(), settings.deliveryFeeCentavos());
            Rows.row(summary, getString(R.string.checkout_lines, d.lines().size(), AppRules.MAX_LINES_PER_ORDER), null, "");
            for (CheckoutPlanner.DraftLine line : d.lines()) {
                String pack = line.product().packContents() == null ? "" : " (" + line.product().packContents() + ")";
                Rows.row(summary, line.product().name() + pack,
                        Qty.format(line.quantityHundredths()) + " " + line.product().unit().symbol() + " × "
                                + Ui.money(line.unitPriceCentavos())
                                + (line.tier().name().equals("BULK") ? getString(R.string.checkout_bulk_tag) : "")
                                + (line.product().farmName() == null ? "" : "\n" + line.product().farmName()),
                        Ui.money(line.lineTotalCentavos()));
            }
            if (d.deliveryFeeCentavos() > 0) {
                Rows.row(summary, getString(R.string.checkout_delivery_fee), null, Ui.money(d.deliveryFeeCentavos()));
            }
            Rows.row(summary, getString(R.string.checkout_total), null, Ui.money(d.totalCentavos()));
            enable(place, true);
        } catch (AppException e) {
            Rows.row(summary, getString(R.string.checkout_fix_cart), e.getMessage(), "");
            enable(place, false);
        }
    }

    private static void enable(Button b, boolean on) {
        b.setEnabled(on);
        b.setAlpha(on ? 1f : 0.5f);
    }

    private void placeOrder() {
        Button place = findViewById(R.id.btnPlaceOrder);
        if (Busy.isBusy(place)) {
            return;
        }
        Busy.set(place, true);
        String addressId = fulfillment() == FulfillmentMethod.DELIVERY ? selectedAddress() : null;
        PaymentMethod method = payment();
        orders.checkout(user, new Commands.Checkout(fulfillment(), addressId, method,
                Ui.text(findViewById(R.id.etNote)), productIds)).addOnCompleteListener(this, t -> {
            Busy.set(place, false);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            Commands.PlacedOrder o = t.getResult();
            StringBuilder msg = new StringBuilder(o.orderNo()).append("\n\n")
                    .append(getString(R.string.checkout_placed_total, o.orderReceiptNo(), Ui.money(o.totalCentavos()),
                            settings == null ? 24 : (int) settings.pendingLimitHours()));
            boolean online = method == PaymentMethod.HITPAY;
            if (online) {
                msg.append("\n\n").append(getString(R.string.checkout_hitpay_note, Ui.money(o.totalCentavos())));
            }
            new AlertDialog.Builder(this)
                    .setTitle(R.string.checkout_placed_title)
                    .setMessage(msg.toString())
                    .setCancelable(false)
                    .setPositiveButton(online ? R.string.checkout_pay_now : R.string.checkout_view_order, (d, w) -> {
                        OrderDetailActivity.open(this, o.orderId(), online);
                        finish();
                    })
                    .show();
        });
    }
}
