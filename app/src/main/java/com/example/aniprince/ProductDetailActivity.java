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
import com.example.aniprince.data.model.Role;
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
        Ui.topBar(this, getString(R.string.product_detail_title));
        EditText qty = findViewById(R.id.etQty);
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
            }
        });
        findViewById(R.id.btnAddToCart).setOnClickListener(v -> addToCart());
        Session.require(this, u -> {
            user = u;
            load();
        });
    }

    private void load() {
        products.get(getIntent().getStringExtra(EXTRA_ID)).addOnCompleteListener(this, t -> {
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                finish();
                return;
            }
            product = t.getResult();
            Product p = product;
            View root = findViewById(R.id.main);
            Ui.photo(root, p.getPhotoUrls(), p.getCategory());
            Ui.set(root, R.id.tvName, p.getName());
            Ui.set(root, R.id.tvFarm, getString(R.string.product_detail_from, p.getFarmName(),
                    p.getFarmMunicipality() + ", " + p.getFarmProvince()));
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
            Ui.set(root, R.id.tvHarvest, getString(R.string.common_harvested_on, Ui.isoDay(p.getHarvestDate())));
            Ui.set(root, R.id.tvMinOrder, getString(R.string.product_detail_min_order, Ui.qty(p.getMinOrderHundredths(), p.getUnit())));
            Ui.set(root, R.id.tvCategory, Ui.emoji(p.getCategory()) + " " + p.getCategory().label());
            Ui.set(root, R.id.tvDescription, p.getDescription() == null ? "" : p.getDescription());
            Ui.set(root, R.id.tvUnit, Ui.unitLabel(p.getUnit()));
            boolean canBuy = user.role() != Role.FARMER && !p.getFarmerId().equals(user.uid())
                    && p.getStatus() == ProductStatus.ACTIVE && p.isInStock();
            findViewById(R.id.llBuy).setVisibility(canBuy ? View.VISIBLE : View.GONE);
            ((EditText) findViewById(R.id.etQty)).setText(Qty.format(p.getMinOrderHundredths()));
        });
    }

    private void estimate() {
        if (product == null) {
            return;
        }
        BigDecimal q = Ui.number(findViewById(R.id.etQty));
        String text = "";
        if (q != null && q.signum() > 0 && q.stripTrailingZeros().scale() <= 2) {
            long h = q.setScale(2, java.math.RoundingMode.UNNECESSARY).movePointRight(2).longValue();
            boolean bulk = user.role() == Role.BUSINESS_BUYER && product.getBulkPriceCentavos() != null
                    && h >= product.getBulkMinHundredths();
            long price = bulk ? product.getBulkPriceCentavos() : product.getPriceCentavos();
            text = getString(bulk ? R.string.product_detail_estimate_bulk : R.string.product_detail_estimate,
                    Money.format(Money.lineTotal(price, h)));
        }
        Ui.set(findViewById(R.id.main), R.id.tvLineEstimate, text);
    }

    private void addToCart() {
        Button add = findViewById(R.id.btnAddToCart);
        add.setEnabled(false);
        cart.put(user, product.getId(), Ui.number(findViewById(R.id.etQty))).addOnCompleteListener(this, t -> {
            add.setEnabled(true);
            if (t.isSuccessful()) {
                Ui.toast(this, getString(R.string.product_detail_added));
                finish();
            } else {
                Ui.error(this, t.getException());
            }
        });
    }
}
