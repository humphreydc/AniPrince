package com.example.aniprince;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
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
 * and pay online through HitPay; staff (from the Pickup screen) record cash received
 * and hand the order over. Everything else happens on the association's website. Farmers never see
 * orders, which hold the buyer's name and address.
 */
public class OrderDetailActivity extends BaseActivity {

    private static final String EXTRA_ID = "orderId";
    private static final String EXTRA_PAY = "payNow";

    private final OrderRepository orders = new OrderRepository();
    private HitPayRepository hitpay;
    /** The buyer went to HitPay's page; check the payment when they come back. */
    private boolean awaitingPayment;
    /** Extra automatic payment checks left after the buyer comes back from HitPay. */
    private int recheckTries;
    private static final int RECHECKS = 3;
    private static final long RECHECK_DELAY_MS = 3000;
    private AuthUser user;
    private Settings settings;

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
        Refresh.attach(this, () -> {
            if (user != null) {
                load();
            }
        });
        Ui.topBar(this, getString(R.string.order_detail_title));
        hitpay = new HitPayRepository(getString(R.string.hitpay_server_url));
        Session.require(this, u -> {
            if (u.role() == Role.FARMER) {
                finish();
                return;
            }
            user = u;
            // Settings give the pending time limit.
            orders.settings().addOnCompleteListener(this, t -> {
                settings = t.isSuccessful() ? t.getResult() : null;
                load();
            });
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (awaitingPayment && user != null) {
            awaitingPayment = false;
            recheckTries = RECHECKS;   // HitPay can take a few seconds to confirm, so ask again if needed
            load();   // back from HitPay: the order is shown again and its payment checked
        }
    }

    private void load() {
        orders.get(user, getIntent().getStringExtra(EXTRA_ID)).addOnCompleteListener(this, t -> {
            Refresh.done(this);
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
        Ui.set(root, R.id.tvOrderNo, Rows.title(this, o));
        TextView status = findViewById(R.id.tvStatus);
        status.setText(Ui.status(this, o.getStatus()));
        status.setBackgroundResource(Ui.statusBackground(o.getStatus()));
        Ui.set(root, R.id.tvPlaced, getString(R.string.order_detail_placed, Ui.date(o.getPlacedAt())) + " · " + o.getOrderNo());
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
                + a.getProvince() + (a.getNotes() == null ? "" : "\n" + a.getNotes())
                + (o.getCourierName() == null ? "" : "\n" + getString(R.string.order_courier, o.getCourierName()
                        + (o.getCourierPhone() == null ? "" : " · " + o.getCourierPhone()))));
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
        String ref = o.getPaymentReference();
        Ui.set(root, R.id.tvPayment, ref == null ? Ui.payment(this, o.getPaymentMethod()) : getString(R.string.payment_ref, Ui.payment(this, o.getPaymentMethod()), ref));
        Ui.set(root, R.id.tvPaymentStatus, Ui.paymentStatus(this, o.getPaymentStatus())
                + (o.getPaymentReceiptNo() == null ? "" : " · " + o.getPaymentReceiptNo()));

        LinearLayout history = findViewById(R.id.llHistory);
        history.removeAllViews();
        for (StatusChange c : o.getStatusHistory()) {
            String why = c.getReason() != null ? c.getReason() : c.getNote();
            View row = Rows.row(history, Ui.status(this, c.getTo()), who(c) + (why == null ? "" : " · " + why), Ui.date(c.getAt()));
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
        if (o.getPaymentMethod() == PaymentMethod.HITPAY && !o.getStatus().isFinal()
                && o.getPaymentStatus() == PaymentStatus.UNPAID) {
            hitpaySection(o, actions);
        }
        if (OrderTransitions.buyerCanCancel(o.getStatus())) {
            Button cancel = button(actions, getString(R.string.order_action_cancel), true);
            cancel.setOnClickListener(v -> pickCancelReason(reason -> run(cancel, () -> orders.cancel(user, id, reason))));
        }
        if (o.getStatus() == OrderStatus.COMPLETED && user.role().isBuyer()) {
            rateSection(o, actions);
            // The moment a buyer is happiest with the farmers: a quiet invitation, never in the way.
            hint(actions, getString(R.string.order_donate_hint));
            Button give = button(actions, getString(R.string.donate_title), false);
            give.setBackgroundResource(R.drawable.bg_button_outline_green);
            give.setTextColor(getColor(R.color.leaf));
            give.setOnClickListener(v -> DonateActivity.open(this));
        }
    }

    /** Completed order: one row per product to rate it, or to see and edit the rating already given. */
    private void rateSection(Order o, LinearLayout actions) {
        TextView title = new TextView(this);
        title.setText(R.string.review_rate_title);
        title.setTextSize(16);
        title.setTextColor(getColor(R.color.ink));
        Ui.display(title);
        title.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 2));
        actions.addView(title);
        hint(actions, getString(R.string.review_rate_hint));
        com.example.aniprince.data.repo.ReviewRepository reviews = new com.example.aniprince.data.repo.ReviewRepository();
        for (String productId : o.getProductIds()) {
            OrderLine l = o.getItems().get(productId);
            if (l == null) {
                continue;
            }
            View row = Rows.row(actions, l.getProductName(), l.getFarmName(), getString(R.string.review_rate));
            TextView meta = row.findViewById(R.id.tvRowMeta);
            meta.setTextColor(getColor(R.color.leaf));
            Runnable refresh = new Runnable() {
                @Override
                public void run() {
                    Runnable self = this;
                    reviews.myReview(user, productId).addOnCompleteListener(OrderDetailActivity.this, t -> {
                        com.example.aniprince.data.model.Review mine = t.isSuccessful() ? t.getResult() : null;
                        meta.setText(mine == null ? getString(R.string.review_rate)
                                : getString(R.string.review_rated, (int) mine.getRating()));
                        meta.setCompoundDrawablesRelativeWithIntrinsicBounds(
                                mine == null ? 0 : R.drawable.ic_star_small_gold, 0, 0, 0);
                        meta.setCompoundDrawablePadding(Ui.dp(OrderDetailActivity.this, 4));
                        row.setOnClickListener(v -> ReviewUi.edit(OrderDetailActivity.this, user, productId,
                                l.getProductName(), o.getId(), mine, self));
                    });
                }
            };
            refresh.run();
        }
    }

    /** Online payment: open HitPay's checkout page; the server marks the order paid. */
    private void hitpaySection(Order o, LinearLayout actions) {
        TextView title = new TextView(this);
        title.setText(getString(R.string.order_hitpay_title, Ui.money(o.getTotalCentavos())));
        title.setTextSize(16);
        title.setTextColor(getColor(R.color.ink));
        Ui.display(title);
        title.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
        actions.addView(title);
        hint(actions, getString(R.string.order_hitpay_steps));
        Button pay = button(actions, getString(R.string.order_action_pay_hitpay, Ui.money(o.getTotalCentavos())), false);
        pay.setOnClickListener(v -> openHitpay(pay, o.getId()));
        if (o.getHitpayMode() != null) {
            // A HitPay page was opened before. Ask HitPay first, so a paid order is never paid again.
            TextView note = hintView(actions, getString(R.string.order_hitpay_checking));
            Button again = button(actions, getString(R.string.order_hitpay_check_again), false);
            again.setVisibility(View.GONE);
            again.setOnClickListener(v -> checkPayment(o, pay, note, again));
            checkPayment(o, pay, note, again);
            return;
        }
        if (getIntent().getBooleanExtra(EXTRA_PAY, false)) {
            getIntent().putExtra(EXTRA_PAY, false);   // only once, straight after checkout
            openHitpay(pay, o.getId());
        }
    }

    /**
     * Asks the server (which asks HitPay) whether the order is paid. Right after the buyer comes
     * back from HitPay it asks again a few times, because HitPay can take a moment to confirm.
     */
    private void checkPayment(Order o, Button pay, TextView note, Button again) {
        Busy.set(pay, true);
        Busy.set(again, true);
        note.setText(getString(R.string.order_hitpay_checking));
        hitpay.check(o.getId()).addOnCompleteListener(this, t -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (t.isSuccessful() && ("PAID".equals(t.getResult()) || "REFUND_PENDING".equals(t.getResult()))) {
                recheckTries = 0;
                Ui.toast(this, getString(R.string.order_hitpay_paid));
                load();
                return;
            }
            if (t.isSuccessful() && recheckTries > 0) {
                recheckTries--;
                note.postDelayed(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        checkPayment(o, pay, note, again);
                    }
                }, RECHECK_DELAY_MS);
                return;
            }
            pay.setText(getString(R.string.order_action_continue_hitpay, Ui.money(o.getTotalCentavos())));
            note.setText(t.isSuccessful() ? getString(R.string.order_hitpay_not_yet) : Fs.message(t.getException()));
            Busy.set(pay, false);
            Busy.set(again, false);
            again.setVisibility(View.VISIBLE);
        });
    }

    /** Opens HitPay's page. The button stays off until the buyer is back and the payment is checked. */
    private void openHitpay(Button pay, String orderId) {
        Busy.set(pay, true);
        hitpay.checkoutUrl(orderId).addOnCompleteListener(this, t -> {
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());   // e.g. "This order is already paid."
                load();
                return;
            }
            try {
                awaitingPayment = true;   // the spinner keeps turning until the buyer is back
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(t.getResult().url())));
            } catch (ActivityNotFoundException e) {
                awaitingPayment = false;
                Busy.set(pay, false);
                Ui.toast(this, getString(R.string.order_hitpay_no_browser));
            }
        });
    }

    /** Staff at the pickup counter: take the cash, then hand the order over. */
    private void staffActions(Order o, LinearLayout actions) {
        String name = user.displayName() == null ? "Staff" : user.displayName();
        boolean open = !o.getStatus().isFinal();
        if (open && o.getPaymentMethod() == PaymentMethod.CASH && o.getPaymentStatus() == PaymentStatus.UNPAID) {
            Button cash = button(actions, getString(R.string.order_action_cash_received, Ui.money(o.getTotalCentavos())), false);
            cash.setOnClickListener(v -> Ui.confirm(this, getString(R.string.order_action_cash_received,
                            Ui.money(o.getTotalCentavos())),
                    getString(R.string.order_confirm_cash, Ui.money(o.getTotalCentavos()), Rows.title(this, o)),
                    getString(R.string.common_ok), () -> run(cash, () -> orders.cashReceived(user, name, o.getId()))));
        }
        if (o.getStatus() == OrderStatus.READY_FOR_PICKUP) {
            if (o.getPaymentStatus() != PaymentStatus.PAID && o.getPaymentMethod() != PaymentMethod.CASH) {
                hint(actions, getString(R.string.order_hint_staff_online));
            }
            Button done = button(actions, getString(R.string.order_action_collected), false);
            done.setEnabled(o.getPaymentStatus() == PaymentStatus.PAID);
            done.setAlpha(o.getPaymentStatus() == PaymentStatus.PAID ? 1f : 0.5f);
            done.setOnClickListener(v -> Ui.confirm(this, getString(R.string.order_action_collected),
                    getString(R.string.order_confirm_collected, Rows.title(this, o)), getString(R.string.common_ok),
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

    /**
     * Buyer cancel: a short list of ready-made reasons, so nobody has to type. The last choice,
     * "Other", asks for the buyer's own words. The confirm button stays off until a reason is picked.
     */
    private void pickCancelReason(java.util.function.Consumer<String> done) {
        String[] reasons = getResources().getStringArray(R.array.cancel_reasons_buyer);
        int[] picked = {-1};
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.order_reason_cancel_buyer)
                .setSingleChoiceItems(reasons, -1, (d, which) -> {
                    picked[0] = which;
                    ((AlertDialog) d).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                })
                .setPositiveButton(R.string.order_action_cancel, (d, w) -> {
                    int i = picked[0];
                    if (i < 0) {
                        return;
                    }
                    if (i == reasons.length - 1) {
                        Ui.askText(this, getString(R.string.order_action_cancel),
                                getString(R.string.order_reason_cancel_hint), done);
                    } else {
                        done.accept(reasons[i]);
                    }
                })
                .setNegativeButton(R.string.order_cancel_keep, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false));
        dialog.show();
    }

    private void hint(LinearLayout actions, String text) {
        hintView(actions, text);
    }

    private TextView hintView(LinearLayout actions, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(getColor(R.color.muted));
        t.setPadding(0, 0, 0, Ui.dp(this, 10));
        actions.addView(t);
        return t;
    }

    private void run(Button b, Supplier<Task<Order>> call) {
        Busy.set(b, true);
        call.get().addOnCompleteListener(this, t -> {
            Busy.set(b, false);
            if (t.isSuccessful()) {
                Ui.toast(this, getString(R.string.order_updated));
                load();
            } else {
                Ui.error(this, t.getException());
            }
        });
    }
}
