package com.example.aniprince;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.HarvestNotice;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.Unit;
import com.example.aniprince.data.repo.FarmerRepository;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Harvest notices: the one thing a farmer can send. "I can deliver 50 kg tomatoes on Friday."
 * Co-op staff see it and decide whether to add the stock; the farmer cannot change products.
 */
public class HarvestNoticesActivity extends AppCompatActivity {

    private final FarmerRepository farmer = new FarmerRepository();
    private AuthUser user;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_harvest_notices);
        Ui.topBar(this, getString(R.string.harvest_notice_title));
        findViewById(R.id.btnSendNotice).setOnClickListener(v -> compose());
    }

    @Override
    protected void onResume() {
        super.onResume();
        Session.require(this, u -> {
            if (u.role() != Role.FARMER) {
                finish();
                return;
            }
            user = u;
            load();
        });
    }

    private void load() {
        farmer.harvestNotices(user).addOnCompleteListener(this, t -> {
            LinearLayout list = findViewById(R.id.llList);
            list.removeAllViews();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (HarvestNotice n : t.getResult()) {
                String sub = getString(R.string.harvest_notice_deliver_on, Ui.isoDay(n.getAvailableDate()))
                        + (n.getNote() == null ? "" : "\n" + n.getNote()) + "\n" + getString(R.string.harvest_notice_sent_on,
                        Ui.date(n.getCreatedAt()));
                Rows.row(list, Ui.emoji(n.getCategory()) + "  " + n.getProductName(), sub,
                        Ui.qty(n.getQuantityHundredths(), n.getUnit()));
            }
            Ui.empty(this, list, t.getResult().isEmpty());
        });
    }

    private void compose() {
        if (user == null) {
            return;
        }
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_harvest_notice, null, false);
        Spinner category = v.findViewById(R.id.spCategory);
        List<String> categories = new ArrayList<>();
        for (Category c : Category.values()) {
            categories.add(c.label());
        }
        category.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, categories));
        Spinner unit = v.findViewById(R.id.spUnit);
        List<String> units = new ArrayList<>();
        for (Unit u : Unit.values()) {
            units.add(Ui.unitLabel(u));
        }
        unit.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, units));

        TextView dateView = v.findViewById(R.id.tvDate);
        Date[] picked = {new Date()};
        dateView.setText(getString(R.string.harvest_notice_deliver_on, Ui.day(picked[0])));
        dateView.setOnClickListener(x -> Ui.pickUpcomingDate(this, picked[0], d -> {
            picked[0] = d;
            dateView.setText(getString(R.string.harvest_notice_deliver_on, Ui.day(d)));
        }));

        new AlertDialog.Builder(this)
                .setTitle(R.string.harvest_notice_send)
                .setView(v)
                .setPositiveButton(R.string.harvest_notice_send_short, (d, w) -> send(new Commands.HarvestNoticeDraft(
                        Ui.text(v.findViewById(R.id.etProduct)),
                        Category.values()[category.getSelectedItemPosition()],
                        Unit.values()[unit.getSelectedItemPosition()],
                        Ui.number(v.findViewById(R.id.etQty)),
                        picked[0],
                        Ui.text((EditText) v.findViewById(R.id.etNote)))))
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    private void send(Commands.HarvestNoticeDraft draft) {
        View button = findViewById(R.id.btnSendNotice);
        button.setEnabled(false);
        farmer.sendHarvestNotice(user, draft).addOnCompleteListener(this, t -> {
            button.setEnabled(true);
            if (t.isSuccessful()) {
                Ui.toast(this, getString(R.string.harvest_notice_sent_toast));
                load();
            } else {
                Ui.error(this, t.getException());
            }
        });
    }
}
