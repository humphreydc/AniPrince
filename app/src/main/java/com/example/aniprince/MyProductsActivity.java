package com.example.aniprince;

import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;


import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.ProductRepository;
import java.util.ArrayList;
import java.util.List;

/**
 * The farmer's products as the co-op listed them: price and stock, read-only. The co-op sets
 * prices and stock; the farmer can only offer more through a harvest notice.
 */
public class MyProductsActivity extends BaseActivity {

    private final ProductRepository products = new ProductRepository();
    private AuthUser user;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_products);
        Refresh.attach(this, this::refresh);
        Ui.insets(this);
        // Farmers can't add stock from the app: the association records goods at intake.
        findViewById(R.id.btnHarvestNotice).setVisibility(View.GONE);
        ((CheckBox) findViewById(R.id.cbShowArchived)).setOnCheckedChangeListener((b, checked) -> load());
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
        boolean showArchived = ((CheckBox) findViewById(R.id.cbShowArchived)).isChecked();
        products.listMine(user).addOnCompleteListener(this, t -> {
            Refresh.done(this);
            LinearLayout list = findViewById(R.id.llProducts);
            list.removeAllViews();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            List<Product> shown = new ArrayList<>();
            for (Product p : t.getResult()) {
                if (p.getStatus() != ProductStatus.ARCHIVED || showArchived) {
                    shown.add(p);
                }
            }
            LazyRows.show(list, shown, this::bind);
            Ui.empty(this, list, shown.isEmpty());
        });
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
