package com.example.aniprince;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;


import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.PaymentStatus;
import com.example.aniprince.data.repo.OrderRepository;

import java.util.List;
import java.util.Locale;
import java.util.ArrayList;

/**
 * The one screen association staff use in the app: orders ready for pickup, searchable by order
 * number or buyer name. Opening one gives Cash received and Collected, and each tap records who
 * did it. Everything else (accepting, preparing, refunds, payouts) is on the website.
 */
public class PickupActivity extends BaseActivity {

    private final OrderRepository orders = new OrderRepository();
    private List<Order> ready = List.of();
    private EditText search;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        Refresh.attach(this, this::refresh);
        Ui.topBar(this, getString(R.string.pickup_title));
        findViewById(R.id.btnBack).setVisibility(View.GONE); // this is the staff home screen
        LinearLayout content = findViewById(R.id.content);

        search = new EditText(this);
        search.setHint(R.string.pickup_search);
        search.setSingleLine(true);
        search.setBackgroundResource(R.drawable.bg_input);
        int pad = Ui.dp(this, 14);
        search.setPadding(pad, 0, pad, 0);
        search.setTextSize(14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        lp.bottomMargin = Ui.dp(this, 10);
        content.addView(search, 0, lp);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                show();
            }
        });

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
        Session.require(this, user -> {
            if (user.role() == null || !user.role().isStaff()) {
                Navigation.openHome(this, user);
                return;
            }
            TextView hint = findViewById(R.id.tvListHint);
            hint.setText(getString(R.string.pickup_hint) + "\n" + getString(R.string.pickup_signed_in,
                    user.displayName() == null ? "" : user.displayName(), user.role().name().toLowerCase(Locale.ROOT)));
            hint.setVisibility(View.VISIBLE);
            load(user);
        });
    }

    private void load(AuthUser user) {
        orders.readyForPickup(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            ready = t.getResult();
            show();
        });
    }

    private void show() {
        LinearLayout list = findViewById(R.id.llList);
        String q = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<Order> shown = new ArrayList<>();
        for (Order o : ready) {
            String hay = (o.getOrderNo() + " " + o.getOrderReceiptNo() + " " + o.getBuyerName()).toLowerCase(Locale.ROOT);
            if (q.isEmpty() || hay.contains(q)) {
                shown.add(o);
            }
        }
        LazyRows.show(list, shown, (l, o) -> {
            String paid = o.getPaymentStatus() == PaymentStatus.PAID ? getString(R.string.pay_status_paid)
                    : getString(R.string.pickup_not_paid, Ui.payment(this, o.getPaymentMethod()));
            View row = Rows.row(l, o.getBuyerName() + " · " + Rows.title(this, o),
                    Rows.summary(o) + "\n" + paid + " · " + o.getOrderNo(), Ui.money(o.getTotalCentavos()));
            row.setOnClickListener(v -> OrderDetailActivity.open(this, o.getId()));
        });
        Ui.empty(this, list, shown.isEmpty());
    }
}
