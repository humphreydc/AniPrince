package com.example.aniprince;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.model.Donation;
import com.example.aniprince.data.repo.DonationRepository;
import com.example.aniprince.data.repo.HitPayRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Donate to the farmers through HitPay, the same way online orders are paid: the payment server
 * makes the HitPay page, the customer pays there, and on return the app asks the server whether
 * the money arrived. Customers only; farmers and staff never see the way in.
 */
public class DonateActivity extends AppCompatActivity {

    static final long MIN_CENTAVOS = 2000;        // PHP 20, same as the server
    static final long MAX_CENTAVOS = 5_000_000;   // PHP 50,000, same as the server
    private static final int CHECK_RETRIES = 3;
    private static final String STATE_AWAITING = "awaitingDonationId";

    private final DonationRepository donations = new DonationRepository();
    private HitPayRepository hitpay;
    private AuthUser user;

    private View[] chips;
    private long[] chipAmounts;
    private EditText other;
    private EditText message;
    private Button donate;
    /** Preset amount picked, or 0 when the donor typed their own amount (then that counts). */
    private long preset = MIN_CENTAVOS;
    /** True while a preset tap clears the typed amount, so the text watcher leaves the preset alone. */
    private boolean clearing;
    /** The donation whose HitPay page is open; checked when the customer comes back. */
    private String awaitingDonationId;
    private boolean busy;

    static void open(Activity from) {
        from.startActivity(new Intent(from, DonateActivity.class));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_donate);
        Ui.topBar(this, getString(R.string.donate_title));
        hitpay = new HitPayRepository(getString(R.string.hitpay_server_url));
        if (savedInstanceState != null) {
            awaitingDonationId = savedInstanceState.getString(STATE_AWAITING);
        }

        chips = new View[]{findViewById(R.id.chip20), findViewById(R.id.chip50), findViewById(R.id.chip100),
                findViewById(R.id.chip250), findViewById(R.id.chip500), findViewById(R.id.chip1000)};
        chipAmounts = new long[]{2_000, 5_000, 10_000, 25_000, 50_000, 100_000};
        other = findViewById(R.id.etOtherAmount);
        message = findViewById(R.id.etMessage);
        donate = findViewById(R.id.btnDonate);

        for (int i = 0; i < chips.length; i++) {
            long amount = chipAmounts[i];
            chips[i].setOnClickListener(v -> {
                clearing = true;
                other.setText("");
                other.clearFocus();
                clearing = false;
                pick(amount);
            });
        }
        other.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (clearing) {
                    return;
                }
                // Typing your own amount replaces the preset; clearing it goes back to the smallest preset.
                pick(s.toString().trim().isEmpty() ? MIN_CENTAVOS : 0);
            }
        });
        findViewById(R.id.flBanner).setClipToOutline(true);   // photo follows the banner's rounded corners
        findViewById(R.id.btnThanksDone).setOnClickListener(v -> findViewById(R.id.cardThanks).setVisibility(View.GONE));
        donate.setOnClickListener(v -> start());
        pick(preset);

        Session.require(this, u -> {
            if (!u.role().isBuyer()) {
                finish();   // donations are for customers; farmers receive the fund
                return;
            }
            user = u;
            load();
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_AWAITING, awaitingDonationId);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (awaitingDonationId != null && user != null) {
            String id = awaitingDonationId;
            awaitingDonationId = null;
            check(id);   // back from HitPay
        }
    }

    // ------------------------------------------------------------------------------ amount

    private void pick(long amount) {
        preset = amount;
        for (int i = 0; i < chips.length; i++) {
            chips[i].setSelected(chipAmounts[i] == amount);
        }
        refreshTotal();
    }

    /** The chosen amount in centavos, or -1 when "Other" has nothing usable typed. */
    private long amount() {
        if (preset > 0) {
            return preset;
        }
        BigDecimal typed = Ui.number(other);
        if (typed == null || typed.signum() <= 0 || typed.scale() > 2) {
            return -1;
        }
        try {
            return typed.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        } catch (ArithmeticException e) {
            return -1;
        }
    }

    private void refreshTotal() {
        long a = amount();
        ((TextView) findViewById(R.id.tvTotal)).setText(a > 0 ? Ui.money(a) : "—");
        if (!busy) {
            donate.setText(a > 0 ? getString(R.string.donate_button, Ui.money(a)) : getString(R.string.donate_button_choose));
            donate.setEnabled(a > 0);
        }
    }

    // ----------------------------------------------------------------------------- payment

    private void start() {
        long a = amount();
        if (a < MIN_CENTAVOS) {
            Ui.toast(this, getString(R.string.donate_min));
            return;
        }
        if (a > MAX_CENTAVOS) {
            Ui.toast(this, getString(R.string.donate_max));
            return;
        }
        setBusy(R.string.donate_button_opening);
        hitpay.donate(a, Ui.text(message)).addOnCompleteListener(this, t -> {
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                setIdle();
                return;
            }
            openPage(t.getResult());
        });
    }

    /** Finishes paying a donation that was started before (same HitPay page while it is open). */
    private void resume(Donation d) {
        if (busy) {
            return;
        }
        setBusy(R.string.donate_button_opening);
        hitpay.resumeDonation(d.getId()).addOnCompleteListener(this, t -> {
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());   // e.g. "already received"
                setIdle();
                load();
                return;
            }
            openPage(t.getResult());
        });
    }

    private void openPage(HitPayRepository.DonationCheckout c) {
        try {
            awaitingDonationId = c.donationId();
            if (c.sandbox()) {
                Ui.toast(this, getString(R.string.donate_sandbox));
            }
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(c.url())));
        } catch (ActivityNotFoundException e) {
            awaitingDonationId = null;
            Ui.toast(this, getString(R.string.order_hitpay_no_browser));
            setIdle();
            load();
        }
    }

    private void check(String donationId) {
        check(donationId, 0);
    }

    /** Asks a few times, a moment apart, because HitPay can take a few seconds to settle a payment. */
    private void check(String donationId, int attempt) {
        setBusy(R.string.donate_button_checking);
        hitpay.checkDonation(donationId).addOnCompleteListener(this, t -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            boolean paid = t.isSuccessful() && t.getResult().paid();
            if (!paid && attempt < CHECK_RETRIES) {
                donate.postDelayed(() -> check(donationId, attempt + 1), 2500);
                return;
            }
            setIdle();
            load();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            HitPayRepository.DonationStatus s = t.getResult();
            if (s.paid()) {
                message.setText("");
                other.setText("");
                thankYou(donationId, s.receiptNo());
            } else {
                new AlertDialog.Builder(this)
                        .setMessage(R.string.donate_not_yet)
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            }
        });
    }

    /** Shows the thank-you card at the top of the screen with the gift and its receipt. */
    private void thankYou(String donationId, String receiptNo) {
        donations.mine(user).addOnCompleteListener(this, t -> {
            long amount = -1;
            if (t.isSuccessful()) {
                for (Donation d : t.getResult()) {
                    if (d.getId().equals(donationId)) {
                        amount = d.getAmountCentavos();
                    }
                }
            }
            View card = findViewById(R.id.cardThanks);
            ((TextView) findViewById(R.id.tvThanksBody)).setText(amount > 0
                    ? getString(R.string.donate_thanks_message, Ui.money(amount)) : getString(R.string.donate_thanks_plain));
            TextView receipt = findViewById(R.id.tvThanksReceipt);
            receipt.setText(receiptNo == null ? "" : getString(R.string.donate_thanks_receipt, receiptNo));
            receipt.setVisibility(receiptNo == null ? View.GONE : View.VISIBLE);
            card.setVisibility(View.VISIBLE);
            findViewById(R.id.svContent).scrollTo(0, 0);
        });
    }

    private void setBusy(int label) {
        busy = true;
        donate.setEnabled(false);
        donate.setText(label);
    }

    private void setIdle() {
        busy = false;
        refreshTotal();
    }

    // ----------------------------------------------------------------------------- history

    private void load() {
        donations.mine(user).addOnCompleteListener(this, t -> {
            LinearLayout list = findViewById(R.id.llDonations);
            list.removeAllViews();
            if (!t.isSuccessful()) {
                // Rules not deployed yet, or offline: keep the form usable and just hide the history.
                Ui.empty(this, list, true);
                return;
            }
            render(list, t.getResult());
        });
    }

    private void render(LinearLayout list, List<Donation> all) {
        long given = 0;
        for (Donation d : all) {
            if (d.isPaid()) {
                given += d.getAmountCentavos();
            }
            boolean paid = d.isPaid();
            boolean test = d.getHitpayMode() != null && !"live".equals(d.getHitpayMode());
            String when = Ui.date(paid && d.getPaidAt() != null ? d.getPaidAt() : d.getCreatedAt());
            String sub = paid ? getString(R.string.donate_row_paid, when, d.getReceiptNo() == null ? "" : d.getReceiptNo())
                    : getString(R.string.donate_row_pending, when);
            String status = getString(paid ? R.string.donate_status_paid : R.string.donate_status_pending)
                    + (test ? " · " + getString(R.string.donate_row_test) : "");
            View row = Rows.row(list, Ui.money(d.getAmountCentavos()), sub, status);
            TextView meta = row.findViewById(R.id.tvRowMeta);
            meta.setTextColor(ContextCompat.getColor(this, paid ? R.color.leaf : R.color.gold_ink));
            if (!paid) {
                row.setOnClickListener(v -> resume(d));
            }
        }
        Ui.empty(this, list, all.isEmpty());
        TextView total = findViewById(R.id.tvGivenSoFar);
        total.setText(getString(R.string.donate_given_so_far, Ui.money(given)));
        total.setVisibility(given > 0 ? View.VISIBLE : View.GONE);
    }
}
