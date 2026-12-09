package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.Money;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.repo.CartRepository;
import com.example.aniprince.data.repo.ProductRepository;

import java.math.BigDecimal;

/** One product: photo, price, bulk price, stock, harvest date, and Add to cart for buyers. */
public class ProductDetailActivity extends AppCompatActivity {

    private static final String EXTRA_ID = "productId";

    private final ProductRepository products = new ProductRepository();
    private final CartRepository cart = new CartRepository();
    private AuthUser user;
    private Product product;

    static void open(Activity from, String productId) {
        from.startActivity(new Intent(from, ProductDetailActivity.class).putExtra(EXTRA_ID, productId));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_product_detail);
        Refresh.attach(this, this::load);
        Ui.topBar(this, getString(R.string.product_detail_title));
        EditText qty = findViewById(R.id.etQty);
        qty.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); // whole units only
        qty.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                estimate();
                updateStepper();
            }
        });
        findViewById(R.id.btnMinus).setOnClickListener(v -> step(-1));
        findViewById(R.id.btnPlus).setOnClickListener(v -> step(1));
        findViewById(R.id.btnAddToCart).setOnClickListener(v -> addToCart());
        Session.require(this, u -> {
            user = u;
            load();
        });
    }

    private void load() {
        products.get(getIntent().getStringExtra(EXTRA_ID)).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                finish();
                return;
            }
            product = t.getResult();
            Product p = product;
            View root = findViewById(R.id.main);
            Ui.photo(root, p.getPhotoUrls(), p.getCategory());
            Ui.set(root, R.id.tvName, p.getName() + (p.getPackContents() == null ? "" : " (" + p.getPackContents() + ")"));
            String town = p.getFarmMunicipality() == null ? ""
                    : p.getFarmMunicipality() + (p.getFarmProvince() == null ? "" : ", " + p.getFarmProvince());
            Ui.set(root, R.id.tvFarm, town.isEmpty() ? getString(R.string.product_detail_from_farm, p.getFarmName())
                    : getString(R.string.product_detail_from, p.getFarmName(), town));
            Ui.set(root, R.id.tvPrice, Ui.price(p.getPriceCentavos(), p.getUnit()));
            if (p.getBulkPriceCentavos() != null) {
                View bulk = findViewById(R.id.tvBulk);
                bulk.setVisibility(View.VISIBLE);
                Ui.set(root, R.id.tvBulk, getString(R.string.product_detail_bulk,
                        Ui.price(p.getBulkPriceCentavos(), p.getUnit()), Ui.qty(p.getBulkMinHundredths(), p.getUnit())));
            }
            Ui.set(root, R.id.tvStock, p.isInStock()
                    ? getString(R.string.product_detail_available, Ui.qty(p.getAvailableHundredths(), p.getUnit()))
                    : getString(R.string.my_products_out_of_stock));
            Ui.set(root, R.id.tvHarvest, p.getSellByDate() != null
                    ? getString(R.string.my_products_sell_by, Ui.isoDay(p.getSellByDate()))
                    : getString(R.string.common_harvested_on, Ui.isoDay(p.getHarvestDate())));
            Ui.set(root, R.id.tvMinOrder, getString(R.string.product_detail_min_order, Ui.qty(p.getMinOrderHundredths(), p.getUnit())));
            Ui.set(root, R.id.tvCategory, p.getCategory().label());
            Ui.categoryLabel(findViewById(R.id.tvCategory), p.getCategory());
            String savings = savings(p);
            Ui.set(root, R.id.tvDescription, (p.getDescription() == null ? "" : p.getDescription())
                    + (savings == null ? "" : (p.getDescription() == null ? "" : "\n\n") + savings));
            Ui.set(root, R.id.tvUnit, Ui.unitLabel(p.getUnit()));
            boolean canBuy = user.role().isBuyer() && !user.uid().equals(p.getFarmerId())
                    && p.getStatus() == ProductStatus.ACTIVE && p.isInStock();
            findViewById(R.id.llBuy).setVisibility(canBuy ? View.VISIBLE : View.GONE);
            ((EditText) findViewById(R.id.etQty)).setText(Qty.format(p.getMinOrderHundredths()));
            updateStepper();
        });
    }

    /** "Market price ₱120.00/kg · here ₱95.00/kg (save 21%)", when the pack weight and a market price are known. */
    private String savings(Product p) {
        Long market = p.getMarketPricePerKgCentavos();
        Long grams = p.getPackWeightGrams();
        if (market == null || grams == null || grams <= 0 || market <= 0) {
            return null;
        }
        long perKg = Math.round(p.getPriceCentavos() * 1000.0 / grams);
        if (perKg >= market) {
            return getString(R.string.product_detail_market, Ui.money(market), Ui.money(perKg));
        }
        long pct = Math.round((market - perKg) * 100.0 / market);
        return getString(R.string.product_detail_savings, Ui.money(market), Ui.money(perKg), pct);
    }

    /** Smallest whole amount a buyer can order (the minimum order, at least 1). */
    private long minUnits() {
        return Math.max(1, (product.getMinOrderHundredths() + 99) / 100);
    }

    /** Largest whole amount still available. */
    private long maxUnits() {
        return Math.max(0, product.getAvailableHundredths() / 100);
    }

    private long currentUnits() {
        BigDecimal q = Ui.number(findViewById(R.id.etQty));
        return q == null ? 0 : q.setScale(0, java.math.RoundingMode.DOWN).longValue();
    }

    /** − / + : one unit at a time, kept between the minimum order and what is in stock. */
    private void step(int delta) {
        if (product == null) {
            return;
        }
        long next = Math.max(minUnits(), Math.min(maxUnits(), currentUnits() + delta));
        EditText qty = findViewById(R.id.etQty);
        qty.setText(String.valueOf(next));
        qty.setSelection(qty.getText().length());
    }

    /** Greys out − at the minimum order and + when the amount reaches the stock left. */
    private void updateStepper() {
        if (product == null) {
            return;
        }
        long q = currentUnits();
        findViewById(R.id.btnMinus).setEnabled(q > minUnits());
        findViewById(R.id.btnPlus).setEnabled(q < maxUnits());
    }

    private void estimate() {
        if (product == null) {
            return;
        }
        BigDecimal q = Ui.number(findViewById(R.id.etQty));
        String text = "";
        if (q != null && q.signum() > 0 && q.stripTrailingZeros().scale() <= 2) {
            long h = q.setScale(2, java.math.RoundingMode.UNNECESSARY).movePointRight(2).longValue();
            boolean bulk = product.getBulkPriceCentavos() != null && product.getBulkMinHundredths() != null
                    && h >= product.getBulkMinHundredths();
            long price = bulk ? product.getBulkPriceCentavos() : product.getPriceCentavos();
            text = getString(bulk ? R.string.product_detail_estimate_bulk : R.string.product_detail_estimate,
                    Money.format(Money.lineTotal(price, h)));
        }
        Ui.set(findViewById(R.id.main), R.id.tvLineEstimate, text);
    }

    private void addToCart() {
        Button add = findViewById(R.id.btnAddToCart);
        Busy.set(add, true);
        cart.put(user, product.getId(), Ui.number(findViewById(R.id.etQty))).addOnCompleteListener(this, t -> {
            Busy.set(add, false);
            if (t.isSuccessful()) {
                Ui.toast(this, getString(R.string.product_detail_added));
                finish();
            } else {
                Ui.error(this, t.getException());
            }
        });
    }
}
