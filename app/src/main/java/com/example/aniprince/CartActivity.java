package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.Money;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.model.CartItem;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.CartRepository;
import com.example.aniprince.data.repo.ProductRepository;
import com.google.android.gms.tasks.Task;

import java.util.ArrayList;
import java.util.List;

/** The cart: change quantities, remove items, see problems before checkout. */
public class CartActivity extends AppCompatActivity {

    /** A cart row with its product read fresh (null when the product no longer exists). */
    record Line(CartItem item, Product product) {
        String problem() {
            if (product == null || product.getStatus() != ProductStatus.ACTIVE) {
                return "No longer for sale. Remove it to check out.";
            }
            if (item.getQuantityHundredths() > product.getAvailableHundredths()) {
                return "Only " + Qty.format(product.getAvailableHundredths()) + " " + product.getUnit().symbol()
                        + " left. Lower the quantity.";
            }
            if (item.getQuantityHundredths() < product.getMinOrderHundredths()) {
                return "Minimum order is " + Qty.format(product.getMinOrderHundredths()) + " "
                        + product.getUnit().symbol() + ".";
            }
            return null;
        }
    }

    private final CartRepository cart = new CartRepository();
    private AuthUser user;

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
        findViewById(R.id.btnCheckout).setOnClickListener(v -> startActivity(new Intent(this, CheckoutActivity.class)));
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
            long subtotal = 0;
            boolean blocked = false;
            for (Line line : t.getResult()) {
                bind(list, line);
                if (line.product() != null) {
                    subtotal += Money.lineTotal(line.product().getPriceCentavos(), line.item().getQuantityHundredths());
                }
                blocked |= line.problem() != null;
            }
            Ui.empty(this, list, t.getResult().isEmpty());
            findViewById(R.id.llSummary).setVisibility(t.getResult().isEmpty() ? View.GONE : View.VISIBLE);
            Ui.set(findViewById(R.id.main), R.id.tvSubtotal, Ui.money(subtotal));
            findViewById(R.id.btnCheckout).setEnabled(!blocked);
            findViewById(R.id.btnCheckout).setAlpha(blocked ? 0.5f : 1f);
        });
    }

    private void bind(LinearLayout list, Line line) {
        View row = Ui.inflate(list, R.layout.item_cart);
        Product p = line.product();
        CartItem item = line.item();
        if (p != null) {
            Ui.photo(row, p.getPhotoUrls(), p.getCategory());
            Ui.set(row, R.id.tvName, p.getName());
            Ui.set(row, R.id.tvFarm, p.getFarmName());
            Ui.set(row, R.id.tvPrice, Ui.price(p.getPriceCentavos(), p.getUnit()) + "  ·  "
                    + Ui.money(Money.lineTotal(p.getPriceCentavos(), item.getQuantityHundredths())));
            Ui.set(row, R.id.tvUnit, p.getUnit().symbol());
            row.setOnClickListener(v -> ProductDetailActivity.open(this, p.getId()));
        } else {
            Ui.photo(row, null, null);
            Ui.set(row, R.id.tvName, getString(R.string.cart_missing_product));
        }
        String problem = line.problem();
        if (problem != null) {
            View warning = row.findViewById(R.id.tvWarning);
            warning.setVisibility(View.VISIBLE);
            Ui.set(row, R.id.tvWarning, problem);
        }
        EditText qty = row.findViewById(R.id.etQty);
        qty.setText(Qty.format(item.getQuantityHundredths()));
        row.findViewById(R.id.btnUpdate).setOnClickListener(v -> {
            Busy.set(v, true);
            cart.put(user, item.getProductId(), Ui.number(qty)).addOnCompleteListener(this, t -> {
                    Busy.set(v, false);
                    if (t.isSuccessful()) {
                        Ui.toast(this, getString(R.string.cart_updated));
                        load();
                    } else {
                        Ui.error(this, t.getException());
                    }
                });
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
