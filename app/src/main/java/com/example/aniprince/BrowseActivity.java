package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.Commands;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.Unit;
import com.example.aniprince.data.repo.ProductRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Search and filter products by category, unit, availability, and sort options. */
public class BrowseActivity extends AppCompatActivity {

    private static final String EXTRA_QUERY = "query";
    private static final String EXTRA_CATEGORY = "category";
    private static final int PAGE = 20;

    private final ProductRepository products = new ProductRepository();
    private Category category;
    private Unit unit;
    private int sortOption = 0; // 0: Name A-Z, 1: Price Low-High, 2: Price High-Low, 3: Newest
    private String lastId;
    private List<View> chips;
    private List<View> unitChips = new ArrayList<>();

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

        setupUnitChips();
        setupSortSpinner();

        ((CheckBox) findViewById(R.id.cbInStock)).setOnCheckedChangeListener((b, c) -> load(true));
        findViewById(R.id.btnLoadMore).setOnClickListener(v -> load(false));
        Session.require(this, u -> load(true));
    }

    private void setupUnitChips() {
        LinearLayout container = findViewById(R.id.llUnitChips);
        container.removeAllViews();
        unitChips.clear();

        TextView allChip = createUnitChip("All Units", null);
        container.addView(allChip);
        unitChips.add(allChip);

        for (Unit u : Unit.values()) {
            TextView chip = createUnitChip(u.name(), u);
            container.addView(chip);
            unitChips.add(chip);
        }
        Ui.select(unitChips, allChip);
    }

    private TextView createUnitChip(String label, Unit targetUnit) {
        TextView tv = new TextView(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 36));
        params.setMarginEnd(Ui.dp(this, 8));
        tv.setLayoutParams(params);
        tv.setBackgroundResource(R.drawable.bg_chip);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        tv.setText(label);
        tv.setTextColor(getResources().getColor(R.color.chip_text, null));
        tv.setTextSize(13);
        tv.setOnClickListener(v -> {
            unit = targetUnit;
            Ui.select(unitChips, v);
            load(true);
        });
        return tv;
    }

    private void setupSortSpinner() {
        Spinner spinner = findViewById(R.id.spinnerSort);
        String[] options = {"Sort: Name (A-Z)", "Price: Low to High", "Price: High to Low", "Newest First"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, options);
        spinner.setAdapter(adapter);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                sortOption = position;
                load(true);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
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
        products.browse(new Commands.BrowseFilter(category, unit, inStock, query, lastId, PAGE))
                .addOnCompleteListener(this, t -> {
                    if (!t.isSuccessful()) {
                        Ui.error(this, t.getException());
                        return;
                    }
                    List<Product> results = new ArrayList<>(t.getResult());
                    switch (sortOption) {
                        case 0: // Name A-Z
                            results.sort((a, b) -> Objects.compare(a.getNameLower(), b.getNameLower(), Comparator.nullsLast(Comparator.naturalOrder())));
                            break;
                        case 1: // Price Low-High
                            results.sort(Comparator.comparingLong(Product::getPriceCentavos));
                            break;
                        case 2: // Price High-Low
                            results.sort((a, b) -> Long.compare(b.getPriceCentavos(), a.getPriceCentavos()));
                            break;
                        case 3: // Newest
                            results.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
                            break;
                    }

                    for (Product p : results) {
                        Rows.product(this, list, p);
                        lastId = p.getId();
                    }
                    findViewById(R.id.btnLoadMore).setVisibility(t.getResult().size() == PAGE ? View.VISIBLE : View.GONE);
                    findViewById(R.id.tvEmpty).setVisibility(list.getChildCount() == 0 ? View.VISIBLE : View.GONE);
                });
    }
}
