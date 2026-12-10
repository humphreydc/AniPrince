package com.example.aniprince;

import android.content.Context;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;


import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.AppRules;
import com.example.aniprince.data.domain.Money;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.model.CartItem;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.CartRepository;
import com.example.aniprince.data.repo.ProductRepository;
import com.google.android.gms.tasks.Task;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The cart: change quantities, remove items, see problems before checkout. */
public class CartActivity extends BaseActivity {

    /** A cart row with its product read fresh (null when the product no longer exists). */
    record Line(CartItem item, Product product) {
        /** What stops this line from checking out, in the screen's language, or null when it is fine. */
        String problem(Context c) {
            if (product == null || product.getStatus() != ProductStatus.ACTIVE) {
                return c.getString(R.string.cart_issue_unavailable);
            }
            if (item.getQuantityHundredths() > product.getAvailableHundredths()) {
                return c.getString(R.string.cart_issue_only_left,
                        Qty.format(product.getAvailableHundredths()) + " " + product.getUnit().symbol());
            }
            if (item.getQuantityHundredths() < product.getMinOrderHundredths()) {
                return c.getString(R.string.cart_issue_minimum,
                        Qty.format(product.getMinOrderHundredths()) + " " + product.getUnit().symbol());
            }
            return null;
        }
    }

    private final CartRepository cart = new CartRepository();
    private AuthUser user;
    private List<Line> lines = new ArrayList<>();
    private List<View> chips;
    private String query = "";
    /** Category to show, or null for all. */
    private Category category;
    /** Show only lines with a problem. */
    private boolean attentionOnly;
    /** Product ids ticked for checkout. Items seen for the first time are ticked unless they have a problem. */
    private final Set<String> selected = new HashSet<>();
    private final Set<String> seen = new HashSet<>();

    /** Reads the cart and each product in it. */
    static Task<List<Line>> loadLines(AuthUser user) {
        CartRepository cart = new CartRepository();
        ProductRepository products = new ProductRepository();
        return Fs.background(() -> {
            List<Line> lines = new ArrayList<>();
            for (CartItem item : Fs.await(cart.list(user))) {
                Product p;
                try {
                    p = Fs.await(products.get(item.getProductId()));
                } catch (RuntimeException e) {
                    // Deleted, or archived (buyers may not read archived products): shown as unavailable.
                    p = null;
                }
                lines.add(new Line(item, p));
            }
            return lines;
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cart);
        Refresh.attach(this, () -> {
            if (user != null) {
                load();
            }
        });
        Ui.insets(this);
        findViewById(R.id.btnCheckout).setOnClickListener(v -> checkout());
        findViewById(R.id.cbSelectAll).setOnClickListener(v -> {
            boolean all = ((CheckBox) v).isChecked();
            selected.clear();
            if (all) {
                for (Line line : lines) selected.add(line.item().getProductId());
            }
            render();
            totals();
        });
        View all = findViewById(R.id.chipCartAll);
        View attention = findViewById(R.id.chipCartAttention);
        View veg = findViewById(R.id.chipCartVegetables);
        View fruits = findViewById(R.id.chipCartFruits);
        View grains = findViewById(R.id.chipCartGrains);
        View roots = findViewById(R.id.chipCartRootCrops);
        chips = List.of(all, attention, veg, fruits, grains, roots);
        all.setOnClickListener(v -> filter(v, null, false));
        attention.setOnClickListener(v -> filter(v, null, true));
        veg.setOnClickListener(v -> filter(v, Category.VEGETABLES, false));
        fruits.setOnClickListener(v -> filter(v, Category.FRUITS, false));
        grains.setOnClickListener(v -> filter(v, Category.GRAINS, false));
        roots.setOnClickListener(v -> filter(v, Category.ROOT_CROPS, false));
        Ui.select(chips, all);
        EditText search = findViewById(R.id.etSearchCart);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                render();
            }
        });
    }

    private void filter(View chip, Category c, boolean attention) {
        category = c;
        attentionOnly = attention;
        Ui.select(chips, chip);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Session.require(this, u -> {
            if (u.role() == Role.FARMER) {
                Navigation.openHome(this, u);
                return;
            }
            user = u;
            BottomNav.setup(this, u.role(), BottomNav.Tab.CART);
            load();
        });
    }

    private void load() {
        loadLines(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            LinearLayout list = findViewById(R.id.llItems);
            list.removeAllViews();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            lines = t.getResult();
            Set<String> ids = new HashSet<>();
            for (Line line : lines) {
                String id = line.item().getProductId();
                ids.add(id);
                if (seen.add(id) && line.problem(this) == null) selected.add(id);
            }
            selected.retainAll(ids);
            seen.retainAll(ids);
            findViewById(R.id.llCartFilters).setVisibility(lines.isEmpty() ? View.GONE : View.VISIBLE);
            findViewById(R.id.llSummary).setVisibility(lines.isEmpty() ? View.GONE : View.VISIBLE);
            render();
            totals();
        });
    }

    /** Total, label and checkout button for the ticked items only. */
    private void totals() {
        long subtotal = 0;
        int count = 0;
        boolean blocked = false;
        for (Line line : lines) {
            if (!selected.contains(line.item().getProductId())) continue;
            count++;
            if (line.product() != null) {
                subtotal += Money.lineTotal(line.product().getPriceCentavos(), line.item().getQuantityHundredths());
            }
            blocked |= line.problem(this) != null;
        }
        Ui.set(findViewById(R.id.main), R.id.tvSubtotal, Ui.money(subtotal));
        Ui.set(findViewById(R.id.main), R.id.tvItemsLabel,
                getString(R.string.cart_selected_total, count, lines.size()));
        CheckBox all = findViewById(R.id.cbSelectAll);
        all.setChecked(!lines.isEmpty() && count == lines.size());
        Ui.set(findViewById(R.id.main), R.id.btnCheckout, count == 0
                ? getString(R.string.cart_checkout) : getString(R.string.cart_checkout_count, count));
        boolean off = blocked || count == 0;
        findViewById(R.id.btnCheckout).setEnabled(!off);
        findViewById(R.id.btnCheckout).setAlpha(off ? 0.5f : 1f);
    }

    private void checkout() {
        ArrayList<String> ids = new ArrayList<>();
        for (Line line : lines) {
            if (selected.contains(line.item().getProductId())) ids.add(line.item().getProductId());
        }
        if (ids.isEmpty()) {
            Ui.toast(this, getString(R.string.cart_select_some));
            return;
        }
        if (ids.size() > AppRules.MAX_LINES_PER_ORDER) {
            Ui.toast(this, getString(R.string.cart_too_many, AppRules.MAX_LINES_PER_ORDER));
            return;
        }
        View button = findViewById(R.id.btnCheckout);
        Busy.set(button, true);
        flush().addOnCompleteListener(this, t -> {
            Busy.set(button, false);
            if (t.isSuccessful()) {
                startActivity(new Intent(this, CheckoutActivity.class)
                        .putStringArrayListExtra(CheckoutActivity.EXTRA_PRODUCT_IDS, ids));
            }
        });
    }
    /** Shows the lines that match the search and chip. */
    private void render() {
        LinearLayout list = findViewById(R.id.llItems);
        list.removeAllViews();
        int shown = 0;
        for (Line line : lines) {
            if (matches(line)) {
                bind(list, line);
                shown++;
            }
        }
        boolean filtered = !query.isEmpty() || category != null || attentionOnly;
        TextView empty = findViewById(R.id.tvEmpty);
        empty.setText(lines.isEmpty() ? R.string.cart_your_cart_is_empty_browse_products_to_ad : R.string.cart_no_match);
        TextView showing = findViewById(R.id.tvCartShowing);
        showing.setVisibility(filtered && shown > 0 && shown < lines.size() ? View.VISIBLE : View.GONE);
        showing.setText(getString(R.string.cart_showing, shown, lines.size()));
        Ui.empty(this, list, shown == 0);
    }

    private boolean matches(Line line) {
        Product p = line.product();
        if (attentionOnly && line.problem(this) == null) return false;
        if (category != null && (p == null || p.getCategory() != category)) return false;
        if (query.isEmpty()) return true;
        if (p == null) return false;
        return has(p.getName()) || has(p.getFarmName());
    }

    private boolean has(String text) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(query);
    }

    private final android.os.Handler saver = new android.os.Handler(android.os.Looper.getMainLooper());
    /** Quantity saves waiting for the taps to stop, by product id. */
    private final java.util.Map<String, Runnable> pending = new java.util.HashMap<>();

    /** Amount, line price, warning and − / + limits for one row, from the line as it is now. */
    private void showRow(View row, Line line) {
        Product p = line.product();
        CartItem item = line.item();
        Ui.set(row, R.id.tvQty, Qty.format(item.getQuantityHundredths()));
        if (p != null) {
            Ui.set(row, R.id.tvPrice, Ui.price(p.getPriceCentavos(), p.getUnit()) + "  ·  "
                    + Ui.money(Money.lineTotal(p.getPriceCentavos(), item.getQuantityHundredths())));
            long q = item.getQuantityHundredths();
            row.findViewById(R.id.btnMinus).setEnabled(q - 100 >= Math.max(1, p.getMinOrderHundredths()));
            row.findViewById(R.id.btnPlus).setEnabled(q + 100 <= p.getAvailableHundredths());
        }
        String problem = line.problem(this);
        TextView warning = row.findViewById(R.id.tvWarning);
        warning.setVisibility(problem == null ? View.GONE : View.VISIBLE);
        warning.setText(problem == null ? "" : problem);
    }

    /** − / + : one unit at a time, within the minimum order and the stock left. Saves shortly after the last tap. */
    private void step(View row, Line line, int delta) {
        Product p = line.product();
        CartItem item = line.item();
        long next = item.getQuantityHundredths() + delta * 100L;
        if (delta < 0 ? next < Math.max(1, p.getMinOrderHundredths()) : next > p.getAvailableHundredths()) {
            return;
        }
        item.setQuantityHundredths(next);
        showRow(row, line);
        totals();
        Runnable old = pending.remove(item.getProductId());
        if (old != null) {
            saver.removeCallbacks(old);
        }
        Runnable save = () -> {
            pending.remove(item.getProductId());
            saveQty(item);
        };
        pending.put(item.getProductId(), save);
        saver.postDelayed(save, 500);
    }

    private Task<CartItem> saveQty(CartItem item) {
        Task<CartItem> t = cart.put(user, item.getProductId(),
                java.math.BigDecimal.valueOf(item.getQuantityHundredths(), 2));
        t.addOnCompleteListener(this, r -> {
            if (!r.isSuccessful()) {
                Ui.error(this, r.getException());
                load();
            }
        });
        return t;
    }

    /** Saves amounts still waiting for their short delay, right away. */
    private Task<Void> flush() {
        List<Task<?>> saves = new ArrayList<>();
        for (Line line : lines) {
            Runnable r = pending.remove(line.item().getProductId());
            if (r != null) {
                saver.removeCallbacks(r);
                saves.add(saveQty(line.item()));
            }
        }
        return com.google.android.gms.tasks.Tasks.whenAll(saves);
    }

    @Override
    protected void onPause() {
        super.onPause();
        flush();
    }

    private void bind(LinearLayout list, Line line) {
        View row = Ui.inflate(list, R.layout.item_cart);
        Product p = line.product();
        CartItem item = line.item();
        if (p != null) {
            Ui.photo(row, p.getPhotoUrls(), p.getCategory());
            Ui.set(row, R.id.tvName, p.getName());
            Ui.set(row, R.id.tvFarm, p.getFarmName());
            Ui.set(row, R.id.tvUnit, p.getUnit().symbol());
            row.setOnClickListener(v -> ProductDetailActivity.open(this, p.getId()));
        } else {
            Ui.photo(row, null, null);
            Ui.set(row, R.id.tvName, getString(R.string.cart_missing_product));
        }
        showRow(row, line);
        if (p == null) {
            row.findViewById(R.id.llStepper).setVisibility(View.GONE);
        } else {
            row.findViewById(R.id.btnMinus).setOnClickListener(v -> step(row, line, -1));
            row.findViewById(R.id.btnPlus).setOnClickListener(v -> step(row, line, 1));
        }
        CheckBox tick = row.findViewById(R.id.cbSelect);
        tick.setChecked(selected.contains(item.getProductId()));
        tick.setOnCheckedChangeListener((c, on) -> {
            if (on) selected.add(item.getProductId());
            else selected.remove(item.getProductId());
            totals();
        });
        row.findViewById(R.id.btnRemove).setOnClickListener(v -> {
            Busy.set(v, true);
            cart.remove(user, item.getProductId()).addOnCompleteListener(this, t -> {
                    Busy.set(v, false);
                    if (t.isSuccessful()) {
                        load();
                    } else {
                        Ui.error(this, t.getException());
                    }
                });
        });
    }
}
