package com.example.aniprince;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.Payout;
import com.example.aniprince.data.model.PayoutStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.SaleLine;
import com.example.aniprince.data.repo.FarmerRepository;

import java.util.List;

/** Payouts: what the co-op has paid the farmer, what is still pending, and each payout. Read-only. */
public class PayoutsActivity extends AppCompatActivity {

    private final FarmerRepository farmer = new FarmerRepository();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_payouts);
        Ui.topBar(this, getString(R.string.payouts_title));
    }

    @Override
    protected void onResume() {
        super.onResume();
        Session.require(this, u -> {
            if (u.role() != Role.FARMER) {
                finish();
                return;
            }
            load(u);
        });
    }

    private void load(AuthUser user) {
        farmer.sales(user).addOnCompleteListener(this, sales -> {
            if (!sales.isSuccessful()) {
                Ui.error(this, sales.getException());
                return;
            }
            long earned = 0;
            for (SaleLine s : sales.getResult()) {
                earned += s.getEarningCentavos();
            }
            long lifetime = earned;
            farmer.payouts(user).addOnCompleteListener(this, t -> {
                if (!t.isSuccessful()) {
                    Ui.error(this, t.getException());
                    return;
                }
                render(SalesReport.payoutSummary(lifetime, t.getResult()), t.getResult());
            });
        });
    }

    private void render(SalesReport.PayoutSummary summary, List<Payout> payouts) {
        View root = findViewById(R.id.main);
        Ui.set(root, R.id.tvReleased, Ui.money(summary.releasedCentavos()));
        Ui.set(root, R.id.tvPending, Ui.money(summary.pendingCentavos()));
        LinearLayout list = findViewById(R.id.llList);
        list.removeAllViews();
        for (Payout p : payouts) {
            boolean released = p.getStatus() == PayoutStatus.RELEASED;
            String period = p.getPeriodFrom() == null ? ""
                    : getString(R.string.payouts_period, Ui.isoDay(p.getPeriodFrom()), Ui.isoDay(p.getPeriodTo()));
            StringBuilder sub = new StringBuilder(period);
            if (released && p.getReleasedAt() != null) {
                append(sub, getString(R.string.payouts_released_on, Ui.date(p.getReleasedAt())));
            }
            if (p.getMethod() != null) {
                append(sub, p.getMethod() + (p.getReference() == null ? "" : " · ref " + p.getReference()));
            }
            if (p.getNote() != null) {
                append(sub, p.getNote());
            }
            View row = Rows.row(list, getString(released ? R.string.payouts_status_released : R.string.payouts_status_pending),
                    sub.toString(), Ui.money(p.getAmountCentavos()));
            ((TextView) row.findViewById(R.id.tvRowMeta)).setTextColor(getColor(released ? R.color.login_green : R.color.text_muted));
        }
        Ui.empty(this, list, payouts.isEmpty());
    }

    private static void append(StringBuilder b, String line) {
        if (b.length() > 0) {
            b.append('\n');
        }
        b.append(line);
    }
}
