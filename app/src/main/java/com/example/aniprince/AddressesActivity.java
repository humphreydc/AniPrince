package com.example.aniprince;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.model.Address;
import com.example.aniprince.data.repo.AuthRepository;

/** Saved delivery addresses: add and delete. Past orders keep their own copy. */
public class AddressesActivity extends AppCompatActivity {

    private final AuthRepository auth = new AuthRepository();
    private AuthUser user;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_addresses);
        Refresh.attach(this, () -> {
            if (user != null) {
                load();
            }
        });
        Ui.topBar(this, getString(R.string.addresses_title));
        findViewById(R.id.btnAddAddress).setOnClickListener(v -> Ui.addressDialog(this, a -> {
            Busy.set(v, true);
            auth.addAddress(user, a).addOnCompleteListener(this, t -> {
                    Busy.set(v, false);
                    if (t.isSuccessful()) {
                        load();
                    } else {
                        Ui.error(this, t.getException());
                    }
                });
        }));
        Session.require(this, u -> {
            user = u;
            load();
        });
    }

    private void load() {
        auth.addresses(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            LinearLayout list = findViewById(R.id.llAddresses);
            list.removeAllViews();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (Address a : t.getResult()) {
                View row = Rows.row(list, (a.getLabel() == null ? "" : a.getLabel() + " · ") + a.getRecipientName(),
                        a.getStreet() + ", " + (a.getBarangay() == null ? "" : a.getBarangay() + ", ") + a.getMunicipality()
                                + ", " + a.getProvince() + "\n" + a.getPhone(), getString(R.string.addresses_delete));
                row.setOnClickListener(v -> Ui.confirm(this, getString(R.string.addresses_delete_title),
                        getString(R.string.addresses_delete_message), getString(R.string.addresses_delete),
                        () -> {
                            Busy.set(row.findViewById(R.id.tvRowMeta), true);
                            row.setEnabled(false);
                            auth.deleteAddress(user, a.getId()).addOnCompleteListener(this, x -> load());
                        }));
            }
            Ui.empty(this, list, t.getResult().isEmpty());
        });
    }
}
