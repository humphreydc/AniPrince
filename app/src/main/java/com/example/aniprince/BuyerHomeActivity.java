package com.example.aniprince;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;


import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.BrowseSort;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.OrderRepository;
import com.example.aniprince.data.repo.ProductRepository;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Buyer home: search, the four categories, and the newest products in stock. */
public class BuyerHomeActivity extends BaseActivity {

    private final ProductRepository products = new ProductRepository();
    private final OrderRepository orders = new OrderRepository();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_buyer_home);
        Refresh.attach(this, this::refresh);
        Ui.insets(this);
        EditText search = findViewById(R.id.etSearch);
        Ui.searchBox(this, search, () -> BrowseActivity.open(this, Ui.text(search), null));
        bindCategories(null);
        findViewById(R.id.tvSeeAll).setOnClickListener(v -> BrowseActivity.open(this, null, null));
        findViewById(R.id.tvBrowseAll).setOnClickListener(v -> BrowseActivity.open(this, null, null));
        findViewById(R.id.flHomeBanner).setClipToOutline(true);   // photo follows the banner's rounded corners
        findViewById(R.id.btnNotifications).setOnClickListener(v -> ListActivity.openNotifications(this));
        findViewById(R.id.cardDonate).setOnClickListener(v -> DonateActivity.open(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        Session.require(this, user -> {
            if (user.role() == Role.FARMER) {
                Navigation.openHome(this, user);
                return;
            }
            BottomNav.setup(this, user.role(), BottomNav.Tab.HOME);
            Ui.set(findViewById(R.id.main), R.id.tvBuyerName, user.displayName() == null ? "" : user.displayName());
            // No server runs the 24-hour auto-cancel, so the app does it for this buyer's orders on open.
            orders.cancelOverdueOrders(user);
            load(user);
        });
    }

    private void load(AuthUser user) {
        // One read of the active products feeds both the category counts and the newest list.
        products.active().addOnCompleteListener(this, t -> {
            Refresh.done(this);
            LinearLayout list = findViewById(R.id.llProducts);
            list.removeAllViews();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            List<Product> active = t.getResult();
            bindCategories(active);
            for (Product p : BrowseSort.page(active, null, null, true, null, null, null, 20)) {
                if (!user.uid().equals(p.getFarmerId())) {
                    Rows.product(this, list, p);
                }
            }
            Ui.empty(this, list, list.getChildCount() == 0);
        });
    }

    /**
     * Fills the four category tiles: coloured circle, name, short line, and how many products are
     * in stock ("Coming soon" when none). Before the products load ({@code active} null) the
     * pill just says Browse.
     */
    private void bindCategories(List<Product> active) {
        Map<Category, Integer> counts = new EnumMap<>(Category.class);
        if (active != null) {
            for (Product p : active) {
                if (p.isInStock() && p.getCategory() != null) counts.merge(p.getCategory(), 1, Integer::sum);
            }
        }
        tile(R.id.catVegetables, Category.VEGETABLES, R.string.buyer_vegetables, R.string.buyer_cat_blurb_vegetables, active, counts);
        tile(R.id.catFruits, Category.FRUITS, R.string.buyer_fruits, R.string.buyer_cat_blurb_fruits, active, counts);
        tile(R.id.catGrains, Category.GRAINS, R.string.buyer_grains, R.string.buyer_cat_blurb_grains, active, counts);
        tile(R.id.catRootCrops, Category.ROOT_CROPS, R.string.buyer_root_crops, R.string.buyer_cat_blurb_root_crops, active, counts);
    }

    private void tile(int id, Category c, int name, int blurb, List<Product> active, Map<Category, Integer> counts) {
        View tile = findViewById(id);
        int circle = switch (c) {
            case VEGETABLES -> R.color.leaf;
            case FRUITS -> R.color.clay;
            case GRAINS -> R.color.gold;
            case ROOT_CROPS -> R.color.root_ink;
        };
        tile.findViewById(R.id.catCircle).setBackgroundTintList(
                ColorStateList.valueOf(ContextCompat.getColor(this, circle)));
        ImageView icon = tile.findViewById(R.id.catIcon);
        icon.setImageResource(Ui.categoryIcon(c));
        icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(this,
                c == Category.GRAINS ? R.color.on_gold : R.color.white)));
        ((TextView) tile.findViewById(R.id.catName)).setText(name);
        ((TextView) tile.findViewById(R.id.catBlurb)).setText(blurb);
        TextView count = tile.findViewById(R.id.catCount);
        int n = counts.getOrDefault(c, 0);
        count.setTextColor(ContextCompat.getColor(this, active != null && n == 0 ? R.color.muted : R.color.leaf));
        if (active == null) {
            count.setText(R.string.buyer_cat_browse);
        } else if (n == 0) {
            count.setText(R.string.buyer_cat_soon);
        } else if (n == 1) {
            count.setText(R.string.buyer_cat_on_sale_one);
        } else {
            count.setText(getString(R.string.buyer_cat_on_sale, n));
        }
        tile.setContentDescription(getString(name) + ", " + count.getText());
        tile.setOnClickListener(v -> BrowseActivity.open(this, null, c));
    }
}
