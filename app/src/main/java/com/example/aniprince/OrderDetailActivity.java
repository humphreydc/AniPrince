package com.example.aniprince;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.OrderTransitions;
import com.example.aniprince.data.model.DeliveryAddress;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderLine;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.PaymentMethod;
import com.example.aniprince.data.model.PaymentStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.Settings;
import com.example.aniprince.data.model.StatusChange;
import com.example.aniprince.data.repo.HitPayRepository;
import com.example.aniprince.data.repo.OrderRepository;
import com.google.android.gms.tasks.Task;
import java.util.function.Supplier;

/**
 * One order with its tracking history and receipts. Buyers cancel while it is pending or accepted
 * and pay by GCash with the association's QR; staff (from the Pickup screen) record cash received
 * and hand the order over. Everything else happens on the association's website. Farmers never see
 * orders, which hold the buyer's name and address.
 */
public class OrderDetailActivity extends AppCompatActivity {

    private static final String EXTRA_ID = "orderId";
    private static final String EXTRA_PAY = "payNow";

    private final OrderRepository orders = new OrderRepository();
    private HitPayRepository hitpay;
    /** The buyer went to HitPay's page; check the payment when they come back. */
    private boolean awaitingPayment;
    private AuthUser user;
    private Settings settings;
    private String qrDataUrl;

    static void open(Activity from, String orderId) {
        open(from, orderId, false);
    }

    /** @param payNow open HitPay's checkout page straight away (right after placing an online order) */
    static void open(Activity from, String orderId, boolean payNow) {
        from.startActivity(new Intent(from, OrderDetailActivity.class).putExtra(EXTRA_ID, orderId)
                .putExtra(EXTRA_PAY, payNow));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_detail);
        Ui.topBar(this, getString(R.string.order_detail_title));
        hitpay = new HitPayRepository(getString(R.string.hitpay_server_url));
        Session.require(this, u -> {
            if (u.role() == Role.FARMER) {
                finish();
                return;
            }
            user = u;
            // Settings give the pending time limit and the GCash name and number; the QR is its own document.
            orders.settings().addOnCompleteListener(this, t -> {
                settings = t.isSuccessful() ? t.getResult() : null;
                if (u.role().isBuyer()) {
                    orders.gcashQr().addOnCompleteListener(this, q -> {
                        qrDataUrl = q.isSuccessful() ? q.getResult() : null;
                        load();
                    });
                } else {
                    load();
                }
            });
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (awaitingPayment && user != null) {
            awaitingPayment = false;
            String id = getIntent().getStringExtra(EXTRA_ID);
            // Back from HitPay: ask whether it went through (the webhook may also have recorded it).
            hitpay.check(id).addOnCompleteListener(this, t -> {
                if (t.isSuccessful() && "PAID".equals(t.getResult())) {
                    Ui.toast(this, getString(R.string.order_hitpay_paid));
                }
                load();
            });
        }
    }

    private void load() {
        orders.get(user, getIntent().getStringExtra(EXTRA_ID)).addOnCompleteListener(this, t -> {
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                finish();
                return;
            }
            render(t.getResult());
        });
    }

    private void render(Order o) {
        View root = findViewById(R.id.main);
        Ui.set(root, R.id.tvOrderNo, o.getOrderNo());
        TextView status = findViewById(R.id.tvStatus);
        status.setText(Ui.status(o.getStatus()));
        status.setBackgroundResource(Ui.statusBackground(o.getStatus()));
        Ui.set(root, R.id.tvPlaced, getString(R.string.order_detail_placed, Ui.date(o.getPlacedAt())));
        if (o.getOrderReceiptNo() != null) {
            Ui.set(root, R.id.tvParty, getString(R.string.order_detail_receipt, o.getOrderReceiptNo())
                    + (user.role().isStaff() ? " · " + o.getBuyerName() + (o.getBuyerPhone() == null ? "" : " · " + o.getBuyerPhone()) : ""));
        } else {
            Ui.set(root, R.id.tvParty, o.getFarmName() == null ? "" : getString(R.string.order_detail_farm, o.getFarmName()));
        }
        Ui.set(root, R.id.tvFulfillment, o.getFulfillment() == FulfillmentMethod.DELIVERY
                ? getString(R.string.order_detail_delivery)
                : (o.getPickupAddress() == null ? getString(R.string.order_detail_pickup)
                : getString(R.string.order_detail_pickup_at, o.getPickupAddress())));
        DeliveryAddress a = o.getDeliveryAddress();
        Ui.set(root, R.id.tvAddress, a == null ? "" : a.getRecipientName() + " · " + a.getPhone() + "\n" + a.getStreet()
                + ", " + (a.getBarangay() == null ? "" : a.getBarangay() + ", ") + a.getMunicipality() + ", "
                + a.getProvince() + (a.getNotes() == null ? "" : "\n" + a.getNotes()));
        StringBuilder note = new StringBuilder();
        if (o.getBuyerNote() != null) {
            note.append(getString(R.string.order_detail_buyer_note, o.getBuyerNote()));
        }
        if (o.getRejectReason() != null) {
            note.append(note.length() > 0 ? "\n" : "").append(getString(R.string.order_detail_reject_reason, o.getRejectReason()));
        }
        if (o.getCancelReason() != null) {
            note.append(note.length() > 0 ? "\n" : "").append(getString(R.string.order_detail_cancel_reason, o.getCancelReason()));
        }
        findViewById(R.id.tvNote).setVisibility(note.length() > 0 ? View.VISIBLE : View.GONE);
        Ui.set(root, R.id.tvNote, note.toString());

        LinearLayout items = findViewById(R.id.llItems);
        items.removeAllViews();
        for (String id : o.getProductIds()) {
            OrderLine l = o.getItems().get(id);
            if (l != null) {
                String detail = Ui.qty(l.getQuantityHundredths(), l.getUnit()) + " × " + Ui.money(l.getUnitPriceCentavos())
                        + (l.getPriceTier() != null && l.getPriceTier().name().equals("BULK") ? getString(R.string.checkout_bulk_tag) : "");
                String from = l.getFarmName() == null ? "" : "\n" + l.getFarmName();
                Rows.row(items, l.getProductName()
                                + (l.getPackContents() == null ? "" : " (" + l.getPackContents() + ")"),
                        detail + from, Ui.money(l.getLineTotalCentavos()));
            }
        }
        Ui.set(root, R.id.tvSubtotal, Ui.money(o.getSubtotalCentavos()));
        Ui.set(root, R.id.tvDeliveryFee, Ui.money(o.getDeliveryFeeCentavos()));
        Ui.set(root, R.id.tvTotal, Ui.money(o.getTotalCentavos()));
        String ref = o.getGcashReference() != null ? o.getGcashReference() : o.getPaymentReference();
        Ui.set(root, R.id.tvPayment, Ui.payment(o.getPaymentMethod()) + (ref == null ? "" : " · ref " + ref));
        Ui.set(root, R.id.tvPaymentStatus, Ui.paymentStatus(o.getPaymentStatus())
                + (o.getPaymentReceiptNo() == null ? "" : " · " + o.getPaymentReceiptNo()));

        LinearLayout history = findViewById(R.id.llHistory);
        history.removeAllViews();
        for (StatusChange c : o.getStatusHistory()) {
            String why = c.getReason() != null ? c.getReason() : c.getNote();
            View row = Rows.row(history, Ui.status(c.getTo()), who(c) + (why == null ? "" : " · " + why), Ui.date(c.getAt()));
            TextView step = row.findViewById(R.id.tvRowTitle);
            step.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_status_dot, 0, 0, 0);
            step.setCompoundDrawablePadding(Ui.dp(this, 8));
        }

        LinearLayout actions = findViewById(R.id.llActions);
        actions.removeAllViews();
        if (user.role().isStaff()) {
            staffActions(o, actions);
        } else {
            buyerActions(o, actions);
        }
        if (o.getOrderReceiptNo() != null) {
            Button receipts = button(actions, getString(R.string.order_action_receipts), false);
            receipts.setBackgroundResource(R.drawable.bg_button_outline_green);
            receipts.setTextColor(getColor(R.color.leaf));
            receipts.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle(R.string.order_receipts_title)
                    .setMessage(Receipts.text(o))
                    .setPositiveButton(android.R.string.ok, null)
                    .show());
        }
    }

    private String who(StatusChange c) {
        if (c.getRole() != null) {
            return switch (c.getRole()) {
                case "BUYER" -> getString(R.string.order_detail_by_buyer);
                case "SYSTEM" -> getString(R.string.order_detail_by_system);
                default -> getString(R.string.order_detail_by_coop)
                        + (user.role().isStaff() && c.getByName() != null ? " (" + c.getByName() + ")" : "");
            };
        }
        if (c.getActor() == null) {
            return "";
        }
        return switch (c.getActor()) {
            case BUYER -> getString(R.string.order_detail_by_buyer);
            case SYSTEM -> getString(R.string.order_detail_by_system);
            case FARMER, STAFF -> getString(R.string.order_detail_by_coop);
        };
    }

    private void buyerActions(Order o, LinearLayout actions) {
        String id = o.getId();
        long hours = settings == null ? 24 : settings.pendingLimitHours();
        switch (o.getStatus()) {
            case PENDING -> hint(actions, getString(R.string.order_hint_waiting, (int) hours));
            case ACCEPTED -> hint(actions, getString(R.string.order_hint_accepted));
            case OUT_FOR_DELIVERY -> hint(actions, getString(R.string.order_hint_on_the_way));
            case READY_FOR_PICKUP -> hint(actions, getString(R.string.order_hint_pickup));
            default -> {
                // closed: nothing to do
            }
        }
        boolean gcashDue = o.getPaymentMethod() == PaymentMethod.GCASH && !o.getStatus().isFinal()
                && (o.getPaymentStatus() == PaymentStatus.UNPAID || o.getPaymentStatus() == PaymentStatus.FOR_VERIFICATION);
        if (gcashDue) {
            gcashSection(o, actions);
        }
        if (o.getPaymentMethod() == PaymentMethod.HITPAY && !o.getStatus().isFinal()
                && o.getPaymentStatus() == PaymentStatus.UNPAID) {
            hitpaySection(o, actions);
        }
        if (OrderTransitions.buyerCanCancel(o.getStatus())) {
            reasonAction(actions, getString(R.string.order_action_cancel), getString(R.string.order_reason_cancel_buyer),
                    reason -> orders.cancel(user, id, reason));
        }
    }

    /** Online payment: open HitPay's checkout page; the server marks the order paid. */
    private void hitpaySection(Order o, LinearLayout actions) {
        TextView title = new TextView(this);
        title.setText(getString(R.string.order_hitpay_title, Ui.money(o.getTotalCentavos())));
        title.setTextSize(16);
        title.setTextColor(getColor(R.color.ink));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
        actions.addView(title);
        hint(actions, getString(R.string.order_hitpay_steps));
        if (!"live".equals(o.getHitpayMode())) {
            hint(actions, getString(R.string.order_hitpay_sandbox));
        }
        Button pay = button(actions, getString(R.string.order_action_pay_hitpay, Ui.money(o.getTotalCentavos())), false);
        pay.setOnClickListener(v -> openHitpay(pay, o.getId()));
        if (o.getHitpayMode() != null) {
            // A payment page was opened before: let the buyer ask HitPay whether it went through.
            Button check = button(actions, getString(R.string.order_action_check_payment), false);
            check.setBackgroundResource(R.drawable.bg_button_outline_green);
            check.setTextColor(getColor(R.color.leaf));
            check.setOnClickListener(v -> {
                check.setEnabled(false);
                hitpay.check(o.getId()).addOnCompleteListener(this, t -> {
                    check.setEnabled(true);
                    if (!t.isSuccessful()) {
                        Ui.error(this, t.getException());
                        return;
                    }
                    Ui.toast(this, getString("PAID".equals(t.getResult())
                            ? R.string.order_hitpay_paid : R.string.order_hitpay_not_yet));
                    load();
                });
            });
        }
        if (getIntent().getBooleanExtra(EXTRA_PAY, false)) {
            getIntent().putExtra(EXTRA_PAY, false);   // only once, straight after checkout
            openHitpay(pay, o.getId());
        }
    }

    private void openHitpay(Button pay, String orderId) {
        pay.setEnabled(false);
        hitpay.checkoutUrl(orderId).addOnCompleteListener(this, t -> {
            pay.setEnabled(true);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            try {
                awaitingPayment = true;
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(t.getResult().url())));
            } catch (ActivityNotFoundException e) {
                awaitingPayment = false;
                Ui.toast(this, getString(R.string.order_hitpay_no_browser));
            }
        });
    }

    /** The association's GCash QR and the exact amount, then the reference number. */
    private void gcashSection(Order o, LinearLayout actions) {
        TextView title = new TextView(this);
        title.setText(getString(R.string.order_gcash_title, Ui.money(o.getTotalCentavos())));
        title.setTextSize(16);
        title.setTextColor(getColor(R.color.ink));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
        actions.addView(title);
        if (o.getPaymentStatus() == PaymentStatus.FOR_VERIFICATION && o.getGcashReference() != null) {
            hint(actions, getString(R.string.order_gcash_waiting, o.getGcashReference()));
        } else if (o.getPaymentNote() != null) {
            hint(actions, getString(R.string.order_gcash_not_found, o.getPaymentNote()));
        }
        String account = settings == null ? "" : ((settings.gcashAccountName() == null ? "" : settings.gcashAccountName())
                + (settings.gcashNumber() == null ? "" : " " + settings.gcashNumber())).trim();
        Bitmap qr = decode(qrDataUrl);
        if (qr != null) {
            ImageView image = new ImageView(this);
            image.setImageBitmap(qr);
            image.setAdjustViewBounds(true);
            image.setBackgroundResource(R.drawable.bg_card);
            image.setElevation(getResources().getDimension(R.dimen.card_elevation));
            image.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 240), LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            lp.bottomMargin = Ui.dp(this, 8);
            actions.addView(image, lp);
            hint(actions, getString(R.string.order_gcash_steps, account, Ui.money(o.getTotalCentavos())));
        } else {
            hint(actions, getString(R.string.order_gcash_no_qr, account, Ui.money(o.getTotalCentavos())));
        }
        Button pay = button(actions, getString(o.getPaymentStatus() == PaymentStatus.UNPAID
                ? R.string.order_action_send_reference : R.string.order_action_resend_reference), false);
        pay.setOnClickListener(v -> Ui.askText(this, getString(R.string.order_reference_title,
                        Ui.payment(o.getPaymentMethod()), Ui.money(o.getTotalCentavos())),
                getString(R.string.order_reference_hint),
                ref -> run(pay, () -> orders.submitGcashReference(user, o.getId(), ref))));
    }

    private static Bitmap decode(String dataUrl) {
        if (dataUrl == null) {
            return null;
        }
        int comma = dataUrl.indexOf(',');
        if (!dataUrl.startsWith("data:image/") || comma < 0) {
            return null;
        }
        try {
            byte[] bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Staff at the pickup counter: take the cash, then hand the order over. */
    private void staffActions(Order o, LinearLayout actions) {
        String name = user.displayName() == null ? "Staff" : user.displayName();
        boolean open = !o.getStatus().isFinal();
        if (open && o.getPaymentMethod() == PaymentMethod.CASH && o.getPaymentStatus() == PaymentStatus.UNPAID) {
            Button cash = button(actions, getString(R.string.order_action_cash_received, Ui.money(o.getTotalCentavos())), false);
            cash.setOnClickListener(v -> Ui.confirm(this, getString(R.string.order_action_cash_received,
                            Ui.money(o.getTotalCentavos())),
                    getString(R.string.order_confirm_cash, Ui.money(o.getTotalCentavos()), o.getOrderNo()),
                    getString(R.string.common_ok), () -> run(cash, () -> orders.cashReceived(user, name, o.getId()))));
        }
        if (o.getStatus() == OrderStatus.READY_FOR_PICKUP) {
            if (o.getPaymentStatus() != PaymentStatus.PAID && o.getPaymentMethod() != PaymentMethod.CASH) {
                hint(actions, getString(R.string.order_hint_staff_gcash));
            }
            Button done = button(actions, getString(R.string.order_action_collected), false);
            done.setEnabled(o.getPaymentStatus() == PaymentStatus.PAID);
            done.setAlpha(o.getPaymentStatus() == PaymentStatus.PAID ? 1f : 0.5f);
            done.setOnClickListener(v -> Ui.confirm(this, getString(R.string.order_action_collected),
                    getString(R.string.order_confirm_collected, o.getOrderNo()), getString(R.string.common_ok),
                    () -> run(done, () -> orders.collected(user, name, o.getId()))));
        }
    }

    // ------------------------------------------------------------------------------ buttons

    private Button button(LinearLayout actions, String label, boolean danger) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setBackgroundResource(danger ? R.drawable.bg_button_outline_red : R.drawable.bg_button);
        b.setTextColor(getColor(danger ? R.color.danger : R.color.white));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 52));
        lp.bottomMargin = Ui.dp(this, 10);
        actions.addView(b, lp);
        return b;
    }

    private void reasonAction(LinearLayout actions, String label, String question,
                              java.util.function.Function<String, Task<Order>> call) {
        Button b = button(actions, label, true);
        b.setOnClickListener(v -> Ui.askText(this, label, question, reason -> run(b, () -> call.apply(reason))));
    }

    private void hint(LinearLayout actions, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(getColor(R.color.muted));
        t.setPadding(0, 0, 0, Ui.dp(this, 10));
        actions.addView(t);
    }

    private void run(Button b, Supplier<Task<Order>> call) {
        b.setEnabled(false);
        call.get().addOnCompleteListener(this, t -> {
            b.setEnabled(true);
            if (t.isSuccessful()) {
                Ui.toast(this, getString(R.string.order_updated));
                load();
            } else {
                Ui.error(this, t.getException());
            }
        });
    }
}
