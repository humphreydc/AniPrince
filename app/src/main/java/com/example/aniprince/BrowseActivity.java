package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.Commands;
import com.example.aniprince.data.domain.BrowseSort;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.repo.ProductRepository;

import java.util.List;

/** Search products, narrow them by category, and sort them. Only products in stock are listed. */
public class BrowseActivity extends AppCompatActivity {

    private static final String EXTRA_QUERY = "query";
    private static final String EXTRA_CATEGORY = "category";
    private static final int PAGE = 20;

    private final ProductRepository products = new ProductRepository();
    private Category category;
    private BrowseSort sort = BrowseSort.NAME;
    private String lastId;
    /** Bumped on every fresh load so a slow, older page can't land in the new list. */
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_browse);
        Refresh.attach(this, () -> load(true));
        Ui.topBar(this, getString(R.string.browse_title));
        String cat = getIntent().getStringExtra(EXTRA_CATEGORY);
        category = cat == null ? null : Category.valueOf(cat);
        EditText search = findViewById(R.id.etSearch);
        search.setText(getIntent().getStringExtra(EXTRA_QUERY));
        Ui.searchBox(this, search, () -> load(true));
        // Results update as the buyer types (after a short pause), no need to press Search.
        Runnable liveSearch = () -> load(true);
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

        findViewById(R.id.btnLoadMore).setOnClickListener(v -> load(false));
        Session.require(this, u -> load(true));
    }

    /** Short, friendly names for the sort choices (the enum labels are for reports). */
    private static String sortName(BrowseSort s) {
        return switch (s) {
            case NAME -> "A to Z";
            case PRICE_LOW -> "Lowest price";
            case PRICE_HIGH -> "Highest price";
            case NEWEST -> "Newest";
        };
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
                        load(true);
                    }
                })
                .show();
    }

    private void pick(View chip, Category c) {
        category = c;
        Ui.select(chips, chip);
        load(true);
    }

    private void load(boolean fresh) {
        LinearLayout list = findViewById(R.id.llResults);
        View loadMore = findViewById(R.id.btnLoadMore);
        if (fresh) {
            generation++;
            lastId = null;
            list.removeAllViews();
        }
        int requestGeneration = generation;
        if (fresh) {
            Busy.clear(loadMore);
            loadMore.setEnabled(false);
        } else {
            Busy.set(loadMore, true);
        }
        String query = Ui.text(findViewById(R.id.etSearch));
        products.browse(new Commands.BrowseFilter(category, null, true, query, sort, lastId, PAGE))
                .addOnCompleteListener(this, t -> {
            Refresh.done(this);
                    if (requestGeneration != generation) {
                        return; // filters or sort changed while this page was loading
                    }
                    Busy.set(loadMore, false);
                    if (!t.isSuccessful()) {
                        Ui.error(this, t.getException());
                        return;
                    }
                    List<Product> results = t.getResult();
                    for (Product p : results) {
                        Rows.product(this, list, p);
                        lastId = p.getId();
                    }
                    loadMore.setVisibility(results.size() == PAGE ? View.VISIBLE : View.GONE);
                    findViewById(R.id.tvEmpty).setVisibility(list.getChildCount() == 0 ? View.VISIBLE : View.GONE);
                });
    }
}
