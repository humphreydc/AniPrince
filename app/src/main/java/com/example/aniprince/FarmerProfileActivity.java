package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.aniprince.data.domain.FarmerProfile;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.repo.ProductRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * A farmer's profile for customers: name, farm, town, what they grow and how much is on sale,
 * then every product they have listed (in stock first). Opened from a product's page. Built from
 * the active products, since farmer accounts are private.
 */
public class FarmerProfileActivity extends BaseActivity {

    private static final String EXTRA_FARMER = "farmerId";

    private final ProductRepository products = new ProductRepository();
    /** The farmer whose photo was already asked for, so pull-to-refresh doesn't reload it. */
    private String shownPhotoFor;

    static void open(Activity from, String farmerId) {
        Intent i = new Intent(from, FarmerProfileActivity.class);
        i.putExtra(EXTRA_FARMER, farmerId);
        from.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_farmer_profile);
        Refresh.attach(this, this::load);
        Ui.topBar(this, getString(R.string.farmer_profile_title));
        Session.require(this, u -> load());
    }

    private void load() {
        products.active().addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            show(FarmerProfile.of(t.getResult(), getIntent().getStringExtra(EXTRA_FARMER)));
        });
    }

    private void show(FarmerProfile f) {
        View card = findViewById(R.id.llProfile);
        LinearLayout list = findViewById(R.id.llResults);
        if (f == null) {
            // Nothing listed by this farmer any more.
            card.setVisibility(View.GONE);
            findViewById(R.id.tvProductsTitle).setVisibility(View.GONE);
            list.removeAllViews();
            findViewById(R.id.tvEmpty).setVisibility(View.VISIBLE);
            return;
        }
        findViewById(R.id.tvEmpty).setVisibility(View.GONE);
        card.setVisibility(View.VISIBLE);
        findViewById(R.id.tvProductsTitle).setVisibility(View.VISIBLE);
        String name = f.displayName();
        Ui.set(card, R.id.tvAvatar, name.isEmpty() ? "" : ProfileActivity.initials(name));
        if (!f.farmerId.equals(shownPhotoFor)) {
            shownPhotoFor = f.farmerId;
            FarmerPhotos.show(this, f.farmerId, findViewById(R.id.ivAvatar));
        }
        Ui.set(card, R.id.tvName, name);
        showOrHide(card, R.id.tvFarmName, f.farmLine());
        showOrHide(card, R.id.tvTown, f.town.isEmpty() ? null : f.town);
        Ui.set(card, R.id.tvOnSale, String.valueOf(f.onSale));
        Ui.set(card, R.id.tvListed, String.valueOf(f.products.size()));
        List<String> grows = new ArrayList<>();
        for (Category c : f.categories) grows.add(Ui.categoryName(this, c));
        showOrHide(card, R.id.tvGrows, grows.isEmpty() ? null
                : getString(R.string.farmer_profile_grows, android.text.TextUtils.join(", ", grows)));
        LazyRows.show(list, f.products, (l, p) -> Rows.product(this, l, p));
    }

    private static void showOrHide(View root, int id, String text) {
        TextView v = root.findViewById(id);
        v.setVisibility(text == null ? View.GONE : View.VISIBLE);
        v.setText(text == null ? "" : text);
    }
}
