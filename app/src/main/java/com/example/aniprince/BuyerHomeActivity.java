package com.example.aniprince;

import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.OrderRepository;
import com.example.aniprince.data.repo.ProductRepository;

/** Buyer home: search, the four categories, and the newest products in stock. */
public class BuyerHomeActivity extends AppCompatActivity {

    private final ProductRepository products = new ProductRepository();
    private final OrderRepository orders = new OrderRepository();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_buyer_home);
        Ui.insets(this);
        EditText search = findViewById(R.id.etSearch);
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                BrowseActivity.open(this, Ui.text(search), null);
                return true;
            }
            return false;
        });
        findViewById(R.id.catVegetables).setOnClickListener(v -> BrowseActivity.open(this, null, Category.VEGETABLES));
        findViewById(R.id.catFruits).setOnClickListener(v -> BrowseActivity.open(this, null, Category.FRUITS));
        findViewById(R.id.catGrains).setOnClickListener(v -> BrowseActivity.open(this, null, Category.GRAINS));
        findViewById(R.id.catRootCrops).setOnClickListener(v -> BrowseActivity.open(this, null, Category.ROOT_CROPS));
        findViewById(R.id.tvSeeAll).setOnClickListener(v -> BrowseActivity.open(this, null, null));
        findViewById(R.id.tvBrowseAll).setOnClickListener(v -> BrowseActivity.open(this, null, null));
        findViewById(R.id.btnNotifications).setOnClickListener(v -> ListActivity.openNotifications(this));
        findViewById(R.id.cardDonate).setOnClickListener(v -> DonateActivity.open(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        Session.require(this, user -> {
            if (user.role() == Role.FARMER) {
                Navigation.openHome(this, user);
                return;
            }
            BottomNav.setup(this, user.role(), BottomNav.Tab.HOME);
            Ui.set(findViewById(R.id.main), R.id.tvBuyerName, user.displayName() == null ? "" : user.displayName());
            // No server runs the 24-hour auto-cancel, so the app does it for this buyer's orders on open.
            orders.cancelOverdueOrders(user);
            load(user);
        });
    }

    private void load(AuthUser user) {
        products.browse(new Commands.BrowseFilter(null, null, true, null, null, null, 20)).addOnCompleteListener(this, t -> {
            LinearLayout list = findViewById(R.id.llProducts);
            list.removeAllViews();
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                return;
            }
            for (Product p : t.getResult()) {
                if (!user.uid().equals(p.getFarmerId())) {
                    Rows.product(this, list, p);
                }
            }
            Ui.empty(this, list, list.getChildCount() == 0);
        });
    }
}
