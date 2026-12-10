package com.example.aniprince;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.model.DeliveryAddress;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.PaymentMethod;
import com.example.aniprince.data.model.PaymentStatus;
import com.example.aniprince.data.repo.OrderRepository;

import java.util.List;

/**
 * The courier's home screen: the deliveries the co-op handed to them, each with the buyer's name,
 * contact number, address and notes, the cash to collect, and the next step (picked up, delivered,
 * or couldn't deliver). Order status and payments stay with staff on the website.
 */
public class CourierActivity extends BaseActivity {

    private final OrderRepository orders = new OrderRepository();
    private AuthUser user;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        Refresh.attach(this, this::refresh);
        Ui.topBar(this, getString(R.string.courier_title));
        findViewById(R.id.btnBack).setVisibility(View.GONE); // this is the courier home screen
        ((TextView) findViewById(R.id.tvEmpty)).setText(R.string.courier_none);

        LinearLayout content = findViewById(R.id.content);
        Button signOut = new Button(this);
        signOut.setText(R.string.profile_sign_out);
        signOut.setAllCaps(false);
        signOut.setBackgroundResource(R.drawable.bg_button_outline_green);
        signOut.setTextColor(getColor(R.color.leaf));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        blp.topMargin = Ui.dp(this, 16);
        content.addView(signOut, blp);
        signOut.setOnClickListener(v -> Ui.confirm(this, getString(R.string.profile_sign_out),
                getString(R.string.profile_sign_out_question), getString(R.string.profile_sign_out),
                () -> Session.signOut(this)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        Session.require(this, u -> {
            if (u.role() == null || !u.role().isCourier()) {
                Navigation.openHome(this, u);
                return;
            }
            user = u;
            TextView hint = findViewById(R.id.tvListHint);
            hint.setText(getString(R.string.courier_hint) + "\n"
                    + getString(R.string.courier_signed_in, u.displayName() == null ? "" : u.displayName()));
            hint.setVisibility(View.VISIBLE);
            load();
        });
    }

    private void load() {
        orders.courierDeliveries(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            show(t.getResult());
        });
    }

    private void show(List<Order> list) {
        LinearLayout box = findViewById(R.id.llList);
        box.removeAllViews();
        boolean finishedHeading = false;
        for (Order o : list) {
            boolean closed = o.getStatus() != null && o.getStatus().isFinal();
            if (closed && !finishedHeading) {
                TextView h = new TextView(this);
                h.setText(R.string.courier_finished);
                h.setTextAppearance(R.style.Text_AniPrince_Section);
                h.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
                box.addView(h);
                finishedHeading = true;
            }
            bind(box, o, closed);
        }
        Ui.empty(this, box, list.isEmpty());
    }

    private void bind(LinearLayout box, Order o, boolean closed) {
        View card = Ui.inflate(box, R.layout.item_delivery);
        DeliveryAddress a = o.getDeliveryAddress();
        Ui.set(card, R.id.tvOrderNo, getString(R.string.order_card_number, o.getOrderNo()));
        pill(card.findViewById(R.id.tvDeliveryPill), o, closed);

        String who = a != null && a.getRecipientName() != null ? a.getRecipientName() : o.getBuyerName();
        Ui.set(card, R.id.tvRecipient, who == null ? "" : who);
        Ui.set(card, R.id.tvAddress, a == null ? "" : join(a.getStreet(), a.getBarangay(), a.getMunicipality(), a.getProvince()));
        TextView notes = card.findViewById(R.id.tvAddressNotes);
        String extra = join(a == null ? null : a.getNotes(), o.getBuyerNote());
        notes.setText(extra);
        notes.setVisibility(extra.isEmpty() ? View.GONE : View.VISIBLE);

        String phone = a != null && a.getPhone() != null && !a.getPhone().isEmpty() ? a.getPhone() : o.getBuyerPhone();
        Button call = card.findViewById(R.id.btnCall);
        call.setText(phone == null ? getString(R.string.courier_no_phone) : getString(R.string.courier_call, phone));
        call.setEnabled(phone != null);
        call.setOnClickListener(v -> open(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone))));
        String place = a == null ? "" : join(a.getStreet(), a.getBarangay(), a.getMunicipality(), a.getProvince());
        card.findViewById(R.id.btnMap).setOnClickListener(v ->
                open(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place)))));

        Ui.set(card, R.id.tvItems, Rows.summary(o));
        TextView collect = card.findViewById(R.id.tvCollect);
        boolean cashDue = o.getPaymentMethod() == PaymentMethod.CASH && o.getPaymentStatus() == PaymentStatus.UNPAID;
        collect.setText(cashDue ? getString(R.string.courier_collect, Ui.money(o.getTotalCentavos())) : getString(R.string.courier_paid));
        collect.setTextColor(getColor(cashDue ? R.color.gold_ink : R.color.muted));
        Ui.set(card, R.id.tvTotal, Ui.money(o.getTotalCentavos()));

        TextView note = card.findViewById(R.id.tvDeliveryNote);
        String when = o.getDeliveryUpdatedAt() != null ? Ui.date(o.getDeliveryUpdatedAt()) : "";
        String noteText = join(o.getDeliveryNote(), when);
        note.setText(noteText);
        note.setVisibility(noteText.isEmpty() ? View.GONE : View.VISIBLE);

        String step = o.getDeliveryStatus();
        View actions = card.findViewById(R.id.llDeliveryActions);
        boolean done = closed || OrderRepository.DELIVERY_DELIVERED.equals(step);
        actions.setVisibility(done ? View.GONE : View.VISIBLE);
        if (done) {
            return;
        }
        Button next = card.findViewById(R.id.btnNextStep);
        boolean pickedUp = OrderRepository.DELIVERY_PICKED_UP.equals(step) || OrderRepository.DELIVERY_FAILED.equals(step);
        next.setText(pickedUp ? R.string.courier_delivered : R.string.courier_picked_up);
        next.setOnClickListener(v -> {
            if (!pickedUp) {
                report(next, o, OrderRepository.DELIVERY_PICKED_UP, null);
            } else {
                Ui.confirm(this, getString(R.string.courier_delivered),
                        getString(R.string.courier_delivered_question, o.getOrderNo(), who),
                        getString(R.string.courier_delivered),
                        () -> report(next, o, OrderRepository.DELIVERY_DELIVERED, null));
            }
        });
        card.findViewById(R.id.btnFailed).setOnClickListener(v -> askWhy(v, o));
    }

    /** Status pill: To pick up, On the way, Delivered, Not delivered, or Closed. */
    private void pill(TextView pill, Order o, boolean closed) {
        String s = o.getDeliveryStatus();
        int text;
        int bg;
        int ink;
        if (OrderRepository.DELIVERY_DELIVERED.equals(s)) {
            text = R.string.courier_status_delivered; bg = R.color.leaf_tint; ink = R.color.leaf_dark;
        } else if (closed) {
            text = R.string.courier_status_closed; bg = R.color.sand; ink = R.color.muted;
        } else if (OrderRepository.DELIVERY_PICKED_UP.equals(s)) {
            text = R.string.courier_status_picked_up; bg = R.color.info_tint; ink = R.color.info;
        } else if (OrderRepository.DELIVERY_FAILED.equals(s)) {
            text = R.string.courier_status_failed; bg = R.color.danger_tint; ink = R.color.danger;
        } else {
            text = R.string.courier_status_assigned; bg = R.color.gold_tint; ink = R.color.gold_ink;
        }
        pill.setText(text);
        pill.setTextColor(getColor(ink));
        pill.setBackgroundTintList(ColorStateList.valueOf(getColor(bg)));
    }

    private void askWhy(View button, Order o) {
        EditText why = new EditText(this);
        why.setHint(R.string.courier_failed_hint);
        why.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        why.setMinLines(2);
        why.setBackgroundResource(R.drawable.bg_input_filled);
        int pad = Ui.dp(this, 14);
        why.setPadding(pad, pad, pad, pad);
        LinearLayout wrap = new LinearLayout(this);
        int side = Ui.dp(this, 20);
        wrap.setPadding(side, Ui.dp(this, 8), side, 0);
        wrap.addView(why, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.courier_failed_title, o.getOrderNo()))
                .setView(wrap)
                .setPositiveButton(R.string.common_save, null)
                .setNegativeButton(R.string.common_cancel, null)
                .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(y -> {
            if (why.getText().toString().trim().isEmpty()) {
                why.setError(getString(R.string.courier_failed_hint));
                return;
            }
            d.dismiss();
            report(button, o, OrderRepository.DELIVERY_FAILED, why.getText().toString());
        }));
        d.show();
    }

    private void report(View button, Order o, String step, String note) {
        Busy.set(button, true);
        orders.courierUpdate(user, o.getId(), step, note).addOnCompleteListener(this, t -> {
            Busy.set(button, false);
            if (t.isSuccessful()) {
                Ui.toast(this, getString(R.string.courier_updated));
                load();
            } else {
                Ui.error(this, t.getException());
            }
        });
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Ui.toast(this, getString(R.string.common_no_app));
        }
    }

    private static String join(String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.trim().isEmpty()) {
                if (b.length() > 0) b.append(", ");
                b.append(p.trim());
            }
        }
        return b.toString();
    }
}
