package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;


import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.domain.Money;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.repo.CartRepository;
import com.example.aniprince.data.repo.ProductRepository;

import java.math.BigDecimal;

/** One product: photo, price, bulk price, stock, harvest date, and Add to cart for buyers. */
public class ProductDetailActivity extends BaseActivity {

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
            TextView more = findViewById(R.id.tvFarmerMore);
            String who = p.getFarmerName() != null && !p.getFarmerName().trim().isEmpty() ? p.getFarmerName().trim()
                    : p.getFarmName();
            boolean showMore = user.role().isBuyer() && p.getFarmerId() != null && who != null
                    && !user.uid().equals(p.getFarmerId());
            more.setVisibility(showMore ? View.VISIBLE : View.GONE);
            if (showMore) {
                more.setText(getString(R.string.product_detail_farmer_more, who));
                more.setOnClickListener(v -> FarmerProfileActivity.open(this, p.getFarmerId()));
            }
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
            Ui.set(root, R.id.tvCategory, Ui.categoryName(this, p.getCategory()));
            Ui.categoryLabel(findViewById(R.id.tvCategory), p.getCategory());
            String savings = savings(p);
            Ui.set(root, R.id.tvDescription, (p.getDescription() == null ? "" : p.getDescription())
                    + (savings == null ? "" : (p.getDescription() == null ? "" : "\n\n") + savings));
            Ui.set(root, R.id.tvUnit, Ui.unitLabel(this, p.getUnit()));
            boolean canBuy = user.role().isBuyer() && !user.uid().equals(p.getFarmerId())
                    && p.getStatus() == ProductStatus.ACTIVE && p.isInStock();
            findViewById(R.id.llBuy).setVisibility(canBuy ? View.VISIBLE : View.GONE);
            ((EditText) findViewById(R.id.etQty)).setText(Qty.format(p.getMinOrderHundredths()));
            updateStepper();
            loadReviews();
        });
    }

    // ------------------------------------------------------------------ reviews

    private final com.example.aniprince.data.repo.ReviewRepository reviews =
            new com.example.aniprince.data.repo.ReviewRepository();
    private boolean showAllReviews;

    private void loadReviews() {
        String productId = product.getId();
        reviews.list(productId).addOnCompleteListener(this, t -> {
            if (!t.isSuccessful()) {
                return;   // reviews are extra; the product screen still works without them
            }
            showReviews(t.getResult());
        });
        reviews.mine(user, productId).addOnCompleteListener(this, t -> {
            android.widget.Button write = findViewById(R.id.btnWriteReview);
            if (!t.isSuccessful() || !t.getResult().canReview()) {
                write.setVisibility(View.GONE);
                return;
            }
            com.example.aniprince.data.repo.ReviewRepository.Mine mine = t.getResult();
            write.setVisibility(View.VISIBLE);
            write.setText(mine.review() == null ? R.string.review_write : R.string.review_edit);
            write.setOnClickListener(v -> ReviewUi.edit(this, user, productId, product.getName(),
                    mine.orderId(), mine.review(), this::loadReviews));
        });
    }

    private void showReviews(com.example.aniprince.data.repo.ReviewRepository.Summary s) {
        findViewById(R.id.llReviewsCard).setVisibility(View.VISIBLE);
        boolean none = s.count() == 0;
        findViewById(R.id.llReviewSummary).setVisibility(none ? View.GONE : View.VISIBLE);
        findViewById(R.id.tvNoReviews).setVisibility(none ? View.VISIBLE : View.GONE);
        View root = findViewById(R.id.main);
        Ui.set(root, R.id.tvRatingAverage, String.format(java.util.Locale.US, "%.1f", s.average()));
        ReviewUi.stars(findViewById(R.id.llAverageStars), s.average(), 18);
        Ui.set(root, R.id.tvRatingCount, s.count() == 1 ? getString(R.string.review_count_one)
                : getString(R.string.review_count, s.count()));
        android.widget.LinearLayout list = findViewById(R.id.llReviews);
        list.removeAllViews();
        int max = showAllReviews ? s.count() : Math.min(3, s.count());
        for (int i = 0; i < max; i++) {
            com.example.aniprince.data.model.Review r = s.reviews().get(i);
            View row = Ui.inflate(list, R.layout.item_review);
            row.setBackgroundResource(R.drawable.bg_row_divider);
            Ui.set(row, R.id.tvReviewer, r.getBuyerName() == null ? getString(R.string.review_customer) : r.getBuyerName());
            Ui.set(row, R.id.tvReviewDate, r.getUpdatedAt() == null ? "" : Ui.day(r.getUpdatedAt().toDate()));
            ReviewUi.stars(row.findViewById(R.id.llReviewStars), r.getRating(), 14);
            android.widget.TextView c = row.findViewById(R.id.tvReviewComment);
            c.setText(r.getComment());
            c.setVisibility(r.getComment() == null || r.getComment().isEmpty() ? View.GONE : View.VISIBLE);
        }
        android.widget.TextView all = findViewById(R.id.tvAllReviews);
        all.setVisibility(!showAllReviews && s.count() > 3 ? View.VISIBLE : View.GONE);
        all.setText(getString(R.string.review_see_all, s.count()));
        all.setOnClickListener(v -> {
            showAllReviews = true;
            showReviews(s);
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
