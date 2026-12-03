package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.ProductRepository;

/** The farmer's catalog: stock per product, harvests, stock corrections, edit and archive. */
public class MyProductsActivity extends AppCompatActivity {

    private static final MovementType[] ADJUST_TYPES = {
            MovementType.ADJUST_IN, MovementType.ADJUST_OUT, MovementType.SPOILAGE_OUT};

    private final ProductRepository products = new ProductRepository();
    private AuthUser user;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_products);
        Ui.insets(this);
        findViewById(R.id.btnAdd).setOnClickListener(v -> startActivity(new Intent(this, ProductFormActivity.class)));
        ((CheckBox) findViewById(R.id.cbShowArchived)).setOnCheckedChangeListener((b, checked) -> load());
    }

    @Override
    protected void onResume() {
        super.onResume();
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
            LinearLayout list = findViewById(R.id.llProducts);
            list.removeAllViews();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (Product p : t.getResult()) {
                if (p.getStatus() == ProductStatus.ARCHIVED && !showArchived) {
                    continue;
                }
                bind(list, p);
            }
            Ui.empty(this, list, list.getChildCount() == 0);
        });
    }

    private void bind(LinearLayout list, Product p) {
        View row = Ui.inflate(list, R.layout.item_my_product);
        Ui.photo(row, p.getPhotoUrls(), p.getCategory());
        Ui.set(row, R.id.tvName, p.getName());
        String price = Ui.price(p.getPriceCentavos(), p.getUnit());
        if (p.getBulkPriceCentavos() != null) {
            price += getString(R.string.my_products_bulk_suffix, Ui.money(p.getBulkPriceCentavos()),
                    Ui.qty(p.getBulkMinHundredths(), p.getUnit()));
        }
        Ui.set(row, R.id.tvPrice, price);
        Ui.set(row, R.id.tvStock, getString(R.string.my_products_stock,
                Ui.qty(p.getAvailableHundredths(), p.getUnit()), Ui.qty(p.getReservedHundredths(), p.getUnit())));
        Ui.set(row, R.id.tvHarvest, getString(R.string.common_harvested_on, Ui.isoDay(p.getHarvestDate())));
        TextView status = row.findViewById(R.id.tvStatus);
        if (p.getStatus() == ProductStatus.ARCHIVED) {
            status.setText(R.string.my_products_archived);
            status.setBackgroundResource(R.drawable.bg_status_cancelled);
            row.findViewById(R.id.rowActions).setVisibility(View.GONE);
        } else if (!p.isInStock()) {
            status.setText(R.string.my_products_out_of_stock);
            status.setBackgroundResource(R.drawable.bg_status_pending);
        } else {
            status.setText(R.string.my_products_on_sale);
            status.setBackgroundResource(R.drawable.bg_status_delivered);
        }
        row.setOnClickListener(v -> ListActivity.openInventoryLog(this, p.getId(), p.getName()));

        row.findViewById(R.id.btnHarvest).setOnClickListener(v -> Ui.quantityDialog(this,
                getString(R.string.my_products_add_harvest_title, p.getName()),
                getString(R.string.my_products_add_harvest_hint, Ui.unitLabel(p.getUnit())), null, true,
                getString(R.string.my_products_note_optional),
                in -> products.addHarvest(user, p.getId(), new Commands.Harvest(in.date(), in.quantity(), in.note()))
                        .addOnCompleteListener(this, t -> done(t.isSuccessful(), t.getException(),
                                getString(R.string.my_products_harvest_saved)))));

        String[] types = {getString(R.string.my_products_type_add), getString(R.string.my_products_type_remove),
                getString(R.string.my_products_type_spoiled)};
        row.findViewById(R.id.btnAdjust).setOnClickListener(v -> Ui.quantityDialog(this,
                getString(R.string.my_products_adjust_title, p.getName()),
                getString(R.string.my_products_adjust_hint, Ui.qty(p.getAvailableHundredths(), p.getUnit())),
                types, false, getString(R.string.my_products_reason_required),
                in -> products.adjustStock(user, p.getId(),
                                new Commands.StockAdjustment(ADJUST_TYPES[in.typeIndex()], in.quantity(), in.note()))
                        .addOnCompleteListener(this, t -> done(t.isSuccessful(), t.getException(),
                                getString(R.string.my_products_stock_updated)))));

        row.findViewById(R.id.btnEdit).setOnClickListener(v -> ProductFormActivity.edit(this, p.getId()));

        row.findViewById(R.id.btnArchive).setOnClickListener(v -> Ui.confirm(this,
                getString(R.string.my_products_archive_title, p.getName()),
                getString(R.string.my_products_archive_message), getString(R.string.my_products_archive_yes),
                () -> products.archive(user, p.getId()).addOnCompleteListener(this, t -> done(t.isSuccessful(),
                        t.getException(), getString(R.string.my_products_archived_toast)))));
    }

    private void done(boolean ok, Exception error, String message) {
        if (ok) {
            Ui.toast(this, message);
            load();
        } else {
            Ui.error(this, error);
        }
    }
}
