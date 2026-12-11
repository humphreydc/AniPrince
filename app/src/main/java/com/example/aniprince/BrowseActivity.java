package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;


import com.example.aniprince.data.domain.BrowseFarmers;
import com.example.aniprince.data.domain.BrowseSort;
import com.example.aniprince.data.domain.KeywordIndexer;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.repo.ProductRepository;

import java.util.List;

/**
 * Search products, narrow them by category or by farmer, and sort them. Only products in stock are
 * listed. Picking a farmer shows that farmer's listing: a short card about them and every product
 * they have on sale.
 */
public class BrowseActivity extends BaseActivity {

    private static final String EXTRA_QUERY = "query";
    private static final String EXTRA_CATEGORY = "category";
    private static final String EXTRA_FARMER = "farmerId";

    private final ProductRepository products = new ProductRepository();
    private Category category;
    /** The farmer whose listing is shown, or null for every farmer. */
    private String farmerId;
    private BrowseSort sort = BrowseSort.NAME;
    /** Active products from the last Firestore read; null until the first one lands. */
    private List<Product> active;
    /** Bumped on every Firestore read so a slow, older read can't replace a newer one. */
    private int generation;
    private List<View> chips;

    static void open(Activity from, String query, Category category) {
        Intent i = new Intent(from, BrowseActivity.class);
        i.putExtra(EXTRA_QUERY, query);
        if (category != null) {
            i.putExtra(EXTRA_CATEGORY, category.name());
        }
        from.startActivity(i);
    }

    /** Opens Browse showing one farmer's listing: everything they have on sale. */
    static void openFarmer(Activity from, String farmerId) {
        Intent i = new Intent(from, BrowseActivity.class);
        i.putExtra(EXTRA_FARMER, farmerId);
        from.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_browse);
        Refresh.attach(this, () -> load(true));
        Ui.topBar(this, getString(R.string.browse_title));
        String cat = getIntent().getStringExtra(EXTRA_CATEGORY);
        category = cat == null ? null : Category.valueOf(cat);
        farmerId = getIntent().getStringExtra(EXTRA_FARMER);
        EditText search = findViewById(R.id.etSearch);
        search.setText(getIntent().getStringExtra(EXTRA_QUERY));
        Ui.searchBox(this, search, () -> load(false));
        // Results update as the buyer types (after a short pause), no need to press Search.
        Runnable liveSearch = () -> load(false);
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int s, int c, int a) {}
            @Override public void onTextChanged(CharSequence t, int s, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                search.removeCallbacks(liveSearch);
                search.postDelayed(liveSearch, 450);
            }
        });
        View all = findViewById(R.id.chipAll);
        View veg = findViewById(R.id.chipVegetables);
        View fruits = findViewById(R.id.chipFruits);
        View grains = findViewById(R.id.chipGrains);
        View roots = findViewById(R.id.chipRootCrops);
        chips = List.of(all, veg, fruits, grains, roots);
        all.setOnClickListener(v -> pick(v, null));
        veg.setOnClickListener(v -> pick(v, Category.VEGETABLES));
        fruits.setOnClickListener(v -> pick(v, Category.FRUITS));
        grains.setOnClickListener(v -> pick(v, Category.GRAINS));
        roots.setOnClickListener(v -> pick(v, Category.ROOT_CROPS));
        Ui.select(chips, category == null ? all : chips.get(category.ordinal() + 1));

        TextView sortView = findViewById(R.id.tvSort);
        showSort(sortView);
        sortView.setOnClickListener(v -> chooseSort(sortView));
        findViewById(R.id.tvFarmerFilter).setOnClickListener(v -> chooseFarmer());
        findViewById(R.id.btnClearFarmer).setOnClickListener(v -> {
            farmerId = null;
            render();
        });

        // More cards appear on their own as the buyer scrolls (LazyRows), so no Load more button.
        findViewById(R.id.btnLoadMore).setVisibility(View.GONE);
        Session.require(this, u -> load(true));
    }

    /** Short, friendly names for the sort choices (the enum labels are for reports). */
    private String sortName(BrowseSort s) {
        return getString(switch (s) {
            case NAME -> R.string.sort_name;
            case PRICE_LOW -> R.string.sort_price_low;
            case PRICE_HIGH -> R.string.sort_price_high;
            case NEWEST -> R.string.sort_newest;
        });
    }

    private void showSort(TextView view) {
        view.setText(getString(R.string.browse_sort_label, sortName(sort)));
    }

    /** One tap opens a short list; picking a choice closes it and reloads. */
    private void chooseSort(TextView view) {
        BrowseSort[] sorts = BrowseSort.values();
        String[] names = new String[sorts.length];
        for (int i = 0; i < sorts.length; i++) {
            names[i] = sortName(sorts[i]);
        }
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.browse_sort_title)
                .setSingleChoiceItems(names, sort.ordinal(), (d, which) -> {
                    d.dismiss();
                    if (sorts[which] != sort) {
                        sort = sorts[which];
                        showSort(view);
                        load(false);
                    }
                })
                .show();
    }

    /** Lists the farmers who have something in stock; picking one shows their listing. */
    private void chooseFarmer() {
        if (active == null) {
            Ui.toast(this, getString(R.string.browse_farmer_loading));
            return;
        }
        List<BrowseFarmers.Farmer> farmers = BrowseFarmers.list(active);
        String[] names = new String[farmers.size() + 1];
        names[0] = getString(R.string.browse_farmer_all);
        int checked = 0;
        for (int i = 0; i < farmers.size(); i++) {
            BrowseFarmers.Farmer f = farmers.get(i);
            names[i + 1] = getString(R.string.browse_farmer_option, f.displayName(), f.productCount);
            if (f.id.equals(farmerId)) checked = i + 1;
        }
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.browse_farmer_title)
                .setSingleChoiceItems(names, checked, (d, which) -> {
                    d.dismiss();
                    farmerId = which == 0 ? null : farmers.get(which - 1).id;
                    render();
                })
                .show();
    }

    private void pick(View chip, Category c) {
        category = c;
        Ui.select(chips, chip);
        load(false);
    }

    /**
     * Shows the products matching the search, category and sort. Active products are read from
     * Firestore once (and again on pull-to-refresh); typing, chips and sort then work on that
     * list on the phone, and LazyRows adds the cards a screenful at a time as the buyer scrolls.
     */
    private void load(boolean refetch) {
        if (refetch || active == null) {
            int requestGeneration = ++generation;
            products.active().addOnCompleteListener(this, t -> {
                Refresh.done(this);
                if (requestGeneration != generation) {
                    return; // a newer refresh is on its way
                }
                if (!t.isSuccessful()) {
                    Ui.error(this, t.getException());
                    return;
                }
                active = t.getResult();
                render();
            });
        } else {
            render();
        }
    }

    private void render() {
        BrowseFarmers.Farmer farmer = farmerId == null ? null : BrowseFarmers.find(BrowseFarmers.list(active), farmerId);
        showFarmer(farmer);
        LinearLayout list = findViewById(R.id.llResults);
        String token = KeywordIndexer.searchToken(Ui.text(findViewById(R.id.etSearch)));
        List<Product> matching = BrowseSort.filter(active, farmerId, category, null, true, token, sort);
        LazyRows.show(list, matching, (l, p) -> Rows.product(this, l, p));
        TextView empty = findViewById(R.id.tvEmpty);
        empty.setText(farmerId != null && farmer == null ? R.string.browse_farmer_none : R.string.browse_no_products_match);
        empty.setVisibility(matching.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** The farmer filter label, and the card about the chosen farmer above their products. */
    private void showFarmer(BrowseFarmers.Farmer farmer) {
        TextView filter = findViewById(R.id.tvFarmerFilter);
        View header = findViewById(R.id.llFarmerHeader);
        if (farmerId == null) {
            filter.setText(getString(R.string.browse_farmer_label, getString(R.string.browse_farmer_all)));
            header.setVisibility(View.GONE);
            return;
        }
        if (farmer == null) {
            // Nothing in stock from this farmer right now: the empty message says so.
            filter.setText(R.string.browse_farmer_clear);
            header.setVisibility(View.GONE);
            return;
        }
        header.setVisibility(View.VISIBLE);
        filter.setText(getString(R.string.browse_farmer_label, farmer.displayName()));
        Ui.set(header, R.id.tvFarmerName, farmer.displayName());
        String farm = farmer.farmName == null || farmer.farmName.trim().isEmpty()
                || farmer.farmName.trim().equals(farmer.displayName()) ? "" : farmer.farmName.trim();
        String place = farm.isEmpty() ? farmer.town
                : farmer.town.isEmpty() ? farm : getString(R.string.product_detail_from, farm, farmer.town);
        header.findViewById(R.id.tvFarmerFarm).setVisibility(place.isEmpty() ? View.GONE : View.VISIBLE);
        Ui.set(header, R.id.tvFarmerFarm, place);
        Ui.set(header, R.id.tvFarmerCount, farmer.productCount == 1 ? getString(R.string.browse_farmer_count_one)
                : getString(R.string.browse_farmer_count, farmer.productCount));
    }
}
