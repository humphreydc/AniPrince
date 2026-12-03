package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.Commands;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.repo.ProductRepository;

import java.util.List;

/** Search and filter products by category and availability, 20 at a time. */
public class BrowseActivity extends AppCompatActivity {

    private static final String EXTRA_QUERY = "query";
    private static final String EXTRA_CATEGORY = "category";
    private static final int PAGE = 20;

    private final ProductRepository products = new ProductRepository();
    private Category category;
    private String lastId;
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
        Ui.topBar(this, getString(R.string.browse_title));
        String cat = getIntent().getStringExtra(EXTRA_CATEGORY);
        category = cat == null ? null : Category.valueOf(cat);
        EditText search = findViewById(R.id.etSearch);
        search.setText(getIntent().getStringExtra(EXTRA_QUERY));
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                load(true);
                return true;
            }
            return false;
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
        ((CheckBox) findViewById(R.id.cbInStock)).setOnCheckedChangeListener((b, c) -> load(true));
        findViewById(R.id.btnLoadMore).setOnClickListener(v -> load(false));
        Session.require(this, u -> load(true));
    }

    private void pick(View chip, Category c) {
        category = c;
        Ui.select(chips, chip);
        load(true);
    }

    private void load(boolean fresh) {
        LinearLayout list = findViewById(R.id.llResults);
        if (fresh) {
            lastId = null;
            list.removeAllViews();
        }
        String query = Ui.text(findViewById(R.id.etSearch));
        boolean inStock = ((CheckBox) findViewById(R.id.cbInStock)).isChecked();
        products.browse(new Commands.BrowseFilter(category, null, inStock, query, lastId, PAGE))
                .addOnCompleteListener(this, t -> {
                    if (!t.isSuccessful()) {
                        Ui.error(this, t.getException());
                        return;
                    }
                    for (Product p : t.getResult()) {
                        Rows.product(this, list, p);
                        lastId = p.getId();
                    }
                    findViewById(R.id.btnLoadMore).setVisibility(t.getResult().size() == PAGE ? View.VISIBLE : View.GONE);
                    findViewById(R.id.tvEmpty).setVisibility(list.getChildCount() == 0 ? View.VISIBLE : View.GONE);
                });
    }
}
