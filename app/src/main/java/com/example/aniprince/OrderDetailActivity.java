package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.AppRules;
import com.example.aniprince.data.model.DeliveryAddress;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderLine;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.PaymentStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.StatusChange;
import com.example.aniprince.data.repo.OrderRepository;
import com.google.android.gms.tasks.Task;

import java.util.function.Supplier;

/**
 * One order with its tracking history and every action the viewer may take next:
 * farmers accept, reject, dispatch, complete, cancel, confirm payments and refunds;
 * buyers cancel while pending, confirm receipt, and send e-wallet payment references.
 */
public class OrderDetailActivity extends AppCompatActivity {

    private static final String EXTRA_ID = "orderId";

    private final OrderRepository orders = new OrderRepository();
    private AuthUser user;

    static void open(Activity from, String orderId) {
        from.startActivity(new Intent(from, OrderDetailActivity.class).putExtra(EXTRA_ID, orderId));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_detail);
        Ui.topBar(this, getString(R.string.order_detail_title));
        Session.require(this, u -> {
            user = u;
            load();
        });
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
        boolean farmer = user.role() == Role.FARMER;
        Ui.set(root, R.id.tvOrderNo, o.getOrderNo());
        TextView status = findViewById(R.id.tvStatus);
        status.setText(Ui.status(o.getStatus()));
        status.setBackgroundResource(Ui.statusBackground(o.getStatus()));
        Ui.set(root, R.id.tvPlaced, getString(R.string.order_detail_placed, Ui.date(o.getPlacedAt())));
        Ui.set(root, R.id.tvParty, farmer
                ? getString(R.string.order_detail_buyer, o.getBuyerName(), o.getBuyerRole() == Role.BUSINESS_BUYER
                ? getString(R.string.order_detail_business) : "")
                : getString(R.string.order_detail_farm, o.getFarmName()));
        Ui.set(root, R.id.tvFulfillment, o.getFulfillment() == FulfillmentMethod.DELIVERY
                ? getString(R.string.order_detail_delivery) : getString(R.string.order_detail_pickup));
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
                Rows.row(items, Ui.emoji(l.getCategory()) + "  " + l.getProductName(),
                        Ui.qty(l.getQuantityHundredths(), l.getUnit()) + " × " + Ui.money(l.getUnitPriceCentavos())
                                + (l.getPriceTier().name().equals("BULK") ? getString(R.string.checkout_bulk_tag) : ""),
                        Ui.money(l.getLineTotalCentavos()));
            }
        }
        Ui.set(root, R.id.tvSubtotal, Ui.money(o.getSubtotalCentavos()));
        Ui.set(root, R.id.tvDeliveryFee, Ui.money(o.getDeliveryFeeCentavos()));
        Ui.set(root, R.id.tvTotal, Ui.money(o.getTotalCentavos()));
        Ui.set(root, R.id.tvPayment, Ui.payment(o.getPaymentMethod())
                + (o.getPaymentReference() == null ? "" : " · ref " + o.getPaymentReference()));
        Ui.set(root, R.id.tvPaymentStatus, Ui.paymentStatus(o.getPaymentStatus()));

        LinearLayout history = findViewById(R.id.llHistory);
        history.removeAllViews();
        for (StatusChange c : o.getStatusHistory()) {
            String who = switch (c.getActor()) {
                case FARMER -> getString(R.string.order_detail_by_farmer);
                case BUYER -> getString(R.string.order_detail_by_buyer);
                case SYSTEM -> getString(R.string.order_detail_by_system);
            };
            Rows.row(history, "● " + Ui.status(c.getTo()), who + (c.getNote() == null ? "" : " · " + c.getNote()),
                    Ui.date(c.getAt()));
        }

        LinearLayout actions = findViewById(R.id.llActions);
        actions.removeAllViews();
        if (farmer) {
            farmerActions(o, actions);
        } else {
            buyerActions(o, actions);
        }
    }

    private void farmerActions(Order o, LinearLayout actions) {
        String id = o.getId();
        switch (o.getStatus()) {
            case PENDING -> {
                action(actions, getString(R.string.order_action_accept), false, () -> orders.accept(user, id));
                reasonAction(actions, getString(R.string.order_action_reject), getString(R.string.order_reason_reject),
                        reason -> orders.reject(user, id, reason));
            }
            case ACCEPTED -> {
                action(actions, getString(o.getFulfillment() == FulfillmentMethod.DELIVERY
                        ? R.string.order_action_out_for_delivery : R.string.order_action_ready), false,
                        () -> orders.dispatch(user, id));
                reasonAction(actions, getString(R.string.order_action_cancel), getString(R.string.order_reason_cancel_farmer),
                        reason -> orders.cancel(user, id, reason));
            }
            case OUT_FOR_DELIVERY, READY_FOR_PICKUP -> {
                boolean ePayUnconfirmed = !o.getPaymentMethod().isCash() && o.getPaymentStatus() != PaymentStatus.PAID;
                if (ePayUnconfirmed) {
                    hint(actions, getString(R.string.order_hint_confirm_payment_first));
                } else {
                    action(actions, getString(o.getStatus() == OrderStatus.OUT_FOR_DELIVERY
                            ? R.string.order_action_delivered : R.string.order_action_picked_up), false,
                            () -> orders.complete(user, id));
                }
                reasonAction(actions, getString(R.string.order_action_cancel), getString(R.string.order_reason_cancel_farmer),
                        reason -> orders.cancel(user, id, reason));
            }
            default -> {
                // Closed orders have no status actions.
            }
        }
        if (o.getPaymentStatus() == PaymentStatus.FOR_VERIFICATION && !o.getStatus().isFinal()) {
            action(actions, getString(R.string.order_action_confirm_payment, o.getPaymentReference()), false,
                    () -> orders.confirmPayment(user, id));
        }
        if (o.getPaymentStatus() == PaymentStatus.REFUND_PENDING) {
            action(actions, getString(R.string.order_action_confirm_refund), false, () -> orders.confirmRefund(user, id));
        }
    }

    private void buyerActions(Order o, LinearLayout actions) {
        String id = o.getId();
        if (o.getStatus() == OrderStatus.PENDING) {
            long hours = AppRules.PENDING_EXPIRY_MILLIS / 3_600_000L;
            hint(actions, getString(R.string.order_hint_waiting, hours));
            reasonAction(actions, getString(R.string.order_action_cancel), getString(R.string.order_reason_cancel_buyer),
                    reason -> orders.cancel(user, id, reason));
        }
        if (o.getStatus() == OrderStatus.OUT_FOR_DELIVERY) {
            action(actions, getString(R.string.order_action_received), false, () -> orders.complete(user, id));
        }
        if (o.getStatus() == OrderStatus.READY_FOR_PICKUP) {
            hint(actions, getString(R.string.order_hint_pickup));
        }
        boolean canPay = !o.getPaymentMethod().isCash() && !o.getStatus().isFinal()
                && (o.getPaymentStatus() == PaymentStatus.UNPAID || o.getPaymentStatus() == PaymentStatus.FOR_VERIFICATION);
        if (canPay) {
            Button pay = button(actions, getString(o.getPaymentStatus() == PaymentStatus.UNPAID
                    ? R.string.order_action_send_reference : R.string.order_action_resend_reference), false);
            pay.setOnClickListener(v -> Ui.askText(this, getString(R.string.order_reference_title,
                            Ui.payment(o.getPaymentMethod()), Ui.money(o.getTotalCentavos())),
                    getString(R.string.order_reference_hint),
                    ref -> run(pay, () -> orders.submitPaymentReference(user, id, ref))));
        }
    }

    // ------------------------------------------------------------------------------ buttons

    private Button button(LinearLayout actions, String label, boolean danger) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setBackgroundResource(danger ? R.drawable.bg_button_outline_red : R.drawable.bg_button);
        b.setTextColor(danger ? 0xFFC62828 : 0xFFFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        lp.bottomMargin = Ui.dp(this, 10);
        actions.addView(b, lp);
        return b;
    }

    private void action(LinearLayout actions, String label, boolean danger, Supplier<Task<Order>> call) {
        Button b = button(actions, label, danger);
        b.setOnClickListener(v -> run(b, call));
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
