package com.example.aniprince;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.Payout;
import com.example.aniprince.data.model.PayoutAdjustment;
import com.example.aniprince.data.model.PayoutLine;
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
        Refresh.attach(this, this::refresh);
        Ui.topBar(this, getString(R.string.payouts_title));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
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
                Refresh.done(this);
                Ui.error(this, sales.getException());
                return;
            }
            List<SaleLine> lines = sales.getResult();
            farmer.payouts(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
                if (!t.isSuccessful()) {
                    Ui.error(this, t.getException());
                    return;
                }
                render(SalesReport.payoutSummary(lines, t.getResult()), t.getResult());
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
            String from = p.getWeekStart() != null ? p.getWeekStart() : p.getPeriodFrom();
            String to = p.getWeekEnd() != null ? p.getWeekEnd() : p.getPeriodTo();
            String period = from == null ? "" : getString(R.string.payouts_period, Ui.isoDay(from), Ui.isoDay(to));
            StringBuilder sub = new StringBuilder(period);
            if (released && p.getReleasedAt() != null) {
                append(sub, getString(R.string.payouts_released_on, Ui.date(p.getReleasedAt())));
            }
            if (p.getMethod() != null) {
                append(sub, method(p.getMethod()) + (p.getReference() == null ? "" : " · ref " + p.getReference()));
            }
            if (p.getNote() != null) {
                append(sub, p.getNote());
            }
            String title = p.getSlipNo() != null ? getString(R.string.payouts_slip, p.getSlipNo())
                    : getString(released ? R.string.payouts_status_released : R.string.payouts_status_pending);
            View row = Rows.row(list, title, sub.toString(), Ui.money(p.getAmountCentavos()));
            ((TextView) row.findViewById(R.id.tvRowMeta)).setTextColor(getColor(released ? R.color.leaf : R.color.muted));
            if (p.getSlipNo() != null) {
                row.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle(getString(R.string.payouts_slip, p.getSlipNo()))
                        .setMessage(slip(p, period))
                        .setPositiveButton(R.string.common_ok, null)
                        .show());
            }
        }
        Ui.empty(this, list, payouts.isEmpty());
    }

    /** The payout slip as text: what sold, the association's share, corrections and the amount paid. */
    private String slip(Payout p, String period) {
        StringBuilder b = new StringBuilder(period).append('\n');
        if (p.getLines() != null) {
            for (PayoutLine l : p.getLines()) {
                b.append('\n').append(l.getProductName()).append(": ")
                        .append(Ui.qty(l.getQuantityHundredths(), l.getUnit())).append(" · ")
                        .append(Ui.money(l.getSalesCentavos()));
            }
            b.append('\n');
        }
        b.append('\n').append(getString(R.string.payouts_slip_sales, Ui.money(p.getSalesValueCentavos())));
        b.append('\n').append(getString(R.string.payouts_slip_share, Ui.money(p.getShareCentavos())));
        if (p.getAdjustments() != null) {
            for (PayoutAdjustment a : p.getAdjustments()) {
                b.append('\n').append(a.getReason()).append(": ").append(Ui.money(a.getAmountCentavos()));
            }
        }
        b.append('\n').append(getString(R.string.payouts_slip_paid, Ui.money(p.getAmountCentavos()),
                p.getMethod() == null ? "" : method(p.getMethod())));
        if (p.getReleasedByName() != null) {
            b.append('\n').append(getString(R.string.payouts_slip_by, p.getReleasedByName()));
        }
        return b.toString();
    }

    private static String method(String m) {
        return switch (m) {
            case "GCASH" -> "GCash";
            case "CASH" -> "Cash";
            default -> m;
        };
    }

    private static void append(StringBuilder b, String line) {
        if (b.length() > 0) {
            b.append('\n');
        }
        b.append(line);
    }
}
