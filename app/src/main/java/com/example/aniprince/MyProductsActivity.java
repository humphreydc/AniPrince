package com.example.aniprince;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;


import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.KeywordIndexer;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.ProductRepository;
import java.util.ArrayList;
import java.util.List;

/**
 * The farmer's products as the co-op listed them: price and stock, read-only. The co-op sets
 * prices and stock; the farmer can only offer more through a harvest notice. A search box and
 * status chips (All, On sale, Out of stock, Archived) narrow the list on the phone.
 */
public class MyProductsActivity extends BaseActivity {

    private final ProductRepository products = new ProductRepository();
    private AuthUser user;
    /** The farmer's products as last read; search and chips filter this list without a re-read. */
    private List<Product> mine;
    /** Chosen status chip: null = All, otherwise one of the Filter values. */
    private Filter filter;
    private final List<View> chips = new ArrayList<>();

    private enum Filter { ON_SALE, OUT_OF_STOCK, ARCHIVED }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_products);
        Refresh.attach(this, this::refresh);
        Ui.insets(this);
        // Farmers can't add stock from the app: the association records goods at intake.
        findViewById(R.id.btnHarvestNotice).setVisibility(View.GONE);
        setUpSearch();
        setUpFilters();
    }

    private void setUpSearch() {
        EditText search = findViewById(R.id.etSearch);
        Ui.searchBox(this, search, this::render);
        // Results update as the farmer types, after a short pause.
        Runnable liveSearch = this::render;
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                search.removeCallbacks(liveSearch);
                search.postDelayed(liveSearch, 300);
            }
        });
    }

    private void setUpFilters() {
        LinearLayout row = findViewById(R.id.llFilters);
        addChip(row, R.string.my_products_filter_all, null);
        addChip(row, R.string.my_products_on_sale, Filter.ON_SALE);
        addChip(row, R.string.my_products_out_of_stock, Filter.OUT_OF_STOCK);
        addChip(row, R.string.my_products_archived, Filter.ARCHIVED);
        Ui.select(chips, chips.get(0));
    }

    private void addChip(LinearLayout row, int label, Filter f) {
        TextView chip = (TextView) Ui.inflate(row, R.layout.view_filter_chip);
        chip.setText(label);
        chip.setOnClickListener(v -> {
            filter = f;
            Ui.select(chips, chip);
            render();
        });
        chips.add(chip);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        Session.require(this, u -> {
            if (u.role() != Role.FARMER) {
                Navigation.openHome(this, u);
                return;
            }
            user = u;
            BottomNav.setup(this, u.role(), BottomNav.Tab.PRODUCTS);
            load();
        });
    }

    private void load() {
        if (user == null) {
            return;
        }
        products.listMine(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            mine = t.getResult();
            render();
        });
    }

    /** Shows the products that match the search box and the chosen status chip. */
    private void render() {
        if (mine == null) {
            return;
        }
        String query = KeywordIndexer.normalize(Ui.text(findViewById(R.id.etSearch)));
        List<Product> shown = new ArrayList<>();
        for (Product p : mine) {
            if (matchesFilter(p) && matchesSearch(p, query)) {
                shown.add(p);
            }
        }
        LinearLayout list = findViewById(R.id.llProducts);
        list.removeAllViews();
        LazyRows.show(list, shown, this::bind);
        TextView empty = findViewById(R.id.tvEmpty);
        empty.setText(mine.isEmpty() ? R.string.my_products_none_listed : R.string.my_products_no_match);
        Ui.empty(this, list, shown.isEmpty());
    }

    private boolean matchesFilter(Product p) {
        boolean archived = p.getStatus() == ProductStatus.ARCHIVED;
        if (filter == null) {
            return !archived; // All: everything still listed; archived ones have their own chip
        }
        switch (filter) {
            case ON_SALE: return !archived && p.isInStock();
            case OUT_OF_STOCK: return !archived && !p.isInStock();
            default: return archived;
        }
    }

    private static boolean matchesSearch(Product p, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String text = (p.getName() == null ? "" : p.getName()) + " "
                + (p.getPackContents() == null ? "" : p.getPackContents()) + " "
                + (p.getCategory() == null ? "" : p.getCategory().name().replace('_', ' '));
        String haystack = KeywordIndexer.normalize(text);
        for (String word : query.split(" ")) {
            if (!word.isEmpty() && !haystack.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private void bind(LinearLayout list, Product p) {
        View row = Ui.inflate(list, R.layout.item_my_product);
        Ui.photo(row, p.getPhotoUrls(), p.getCategory());
        Ui.set(row, R.id.tvName, p.getName() + (p.getPackContents() == null ? "" : " (" + p.getPackContents() + ")"));
        String price = getString(R.string.my_products_coop_price, Ui.price(p.getPriceCentavos(), p.getUnit()));
        if (p.getBulkPriceCentavos() != null) {
            price += getString(R.string.my_products_bulk_suffix, Ui.money(p.getBulkPriceCentavos()),
                    Ui.qty(p.getBulkMinHundredths(), p.getUnit()));
        }
        Ui.set(row, R.id.tvPrice, price);
        String stock = getString(R.string.my_products_available, Ui.qty(p.getAvailableHundredths(), p.getUnit()));
        if (p.getReservedHundredths() > 0) {
            stock += getString(R.string.my_products_on_hold, Ui.qty(p.getReservedHundredths(), p.getUnit()));
        }
        Ui.set(row, R.id.tvStock, stock);
        Ui.set(row, R.id.tvHarvest, p.getSellByDate() != null
                ? getString(R.string.my_products_sell_by, Ui.isoDay(p.getSellByDate()))
                : getString(R.string.common_harvested_on, Ui.isoDay(p.getHarvestDate())));
        TextView status = row.findViewById(R.id.tvStatus);
        if (p.getStatus() == ProductStatus.ARCHIVED) {
            status.setText(R.string.my_products_archived);
            status.setBackgroundResource(R.drawable.bg_status_cancelled);
        } else if (!p.isInStock()) {
            status.setText(R.string.my_products_out_of_stock);
            status.setBackgroundResource(R.drawable.bg_status_pending);
        } else {
            status.setText(R.string.my_products_on_sale);
            status.setBackgroundResource(R.drawable.bg_status_delivered);
        }
    }
}
