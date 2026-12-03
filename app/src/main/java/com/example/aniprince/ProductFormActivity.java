package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.domain.Money;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.Unit;
import com.example.aniprince.data.model.UserProfile;
import com.example.aniprince.data.repo.AuthRepository;
import com.example.aniprince.data.repo.ProductRepository;
import com.example.aniprince.data.repo.StorageRepository;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Add a product (with its first harvest) or edit one. Category and unit are fixed after creation:
 * old orders and reports refer to them.
 */
public class ProductFormActivity extends AppCompatActivity {

    private static final String EXTRA_PRODUCT_ID = "productId";

    private final AuthRepository auth = new AuthRepository();
    private final ProductRepository products = new ProductRepository();
    private final StorageRepository storage = new StorageRepository();

    private final List<Category> categories = new ArrayList<>();
    private final Unit[] units = Unit.values();
    private AuthUser user;
    private Product editing;
    private Uri newPhoto;
    private Date harvestDate = new Date();
    private ActivityResultLauncher<PickVisualMediaRequest> pickPhoto;

    static void edit(Activity from, String productId) {
        from.startActivity(new Intent(from, ProductFormActivity.class).putExtra(EXTRA_PRODUCT_ID, productId));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_product_form);
        String productId = getIntent().getStringExtra(EXTRA_PRODUCT_ID);
        Ui.topBar(this, getString(productId == null ? R.string.product_form_title_new : R.string.product_form_title_edit));

        pickPhoto = registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri != null) {
                newPhoto = uri;
                ImageView image = findViewById(R.id.ivPhoto);
                image.setVisibility(View.VISIBLE);
                Glide.with(image).load(uri).centerCrop().into(image);
            }
        });
        findViewById(R.id.btnPickPhoto).setOnClickListener(v -> pickPhoto.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build()));

        CheckBox bulk = findViewById(R.id.cbBulk);
        bulk.setOnCheckedChangeListener((b, checked) ->
                findViewById(R.id.llBulk).setVisibility(checked ? View.VISIBLE : View.GONE));

        TextView date = findViewById(R.id.tvHarvestDate);
        date.setText(getString(R.string.common_harvested_on, Ui.day(harvestDate)));
        date.setOnClickListener(v -> Ui.pickDate(this, harvestDate, d -> {
            harvestDate = d;
            date.setText(getString(R.string.common_harvested_on, Ui.day(d)));
        }));

        List<String> unitLabels = new ArrayList<>();
        for (Unit u : units) {
            unitLabels.add(Ui.unitLabel(u));
        }
        ((Spinner) findViewById(R.id.spUnit)).setAdapter(
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, unitLabels));

        findViewById(R.id.btnSave).setOnClickListener(v -> save());

        Session.require(this, u -> {
            if (u.role() != Role.FARMER) {
                finish();
                return;
            }
            user = u;
            auth.me(u).addOnCompleteListener(this, t -> {
                if (!t.isSuccessful()) {
                    Ui.error(this, t.getException());
                    return;
                }
                fillCategories(t.getResult());
                if (productId != null) {
                    loadForEdit(productId);
                }
            });
        });
    }

    private void fillCategories(UserProfile profile) {
        categories.clear();
        if (profile.getFarmProfile() != null) {
            categories.addAll(profile.getFarmProfile().getProducedCategories());
        }
        List<String> labels = new ArrayList<>();
        for (Category c : categories) {
            labels.add(Ui.emoji(c) + "  " + c.label());
        }
        ((Spinner) findViewById(R.id.spCategory)).setAdapter(
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
    }

    private void loadForEdit(String productId) {
        products.get(productId).addOnCompleteListener(this, t -> {
            if (!t.isSuccessful()) {
                Ui.error(this, t.getException());
                finish();
                return;
            }
            editing = t.getResult();
            Product p = editing;
            ((EditText) findViewById(R.id.etName)).setText(p.getName());
            ((EditText) findViewById(R.id.etDescription)).setText(p.getDescription());
            ((EditText) findViewById(R.id.etPrice)).setText(Money.format(p.getPriceCentavos()).substring(1).replace(",", ""));
            ((EditText) findViewById(R.id.etMinOrder)).setText(Qty.format(p.getMinOrderHundredths()));
            if (p.getBulkPriceCentavos() != null) {
                ((CheckBox) findViewById(R.id.cbBulk)).setChecked(true);
                ((EditText) findViewById(R.id.etBulkPrice)).setText(
                        Money.format(p.getBulkPriceCentavos()).substring(1).replace(",", ""));
                ((EditText) findViewById(R.id.etBulkMin)).setText(Qty.format(p.getBulkMinHundredths()));
            }
            Spinner category = findViewById(R.id.spCategory);
            if (!categories.contains(p.getCategory())) {
                categories.add(p.getCategory());
                fillLabelsAgain(category);
            }
            category.setSelection(categories.indexOf(p.getCategory()));
            category.setEnabled(false);
            Spinner unit = findViewById(R.id.spUnit);
            unit.setSelection(p.getUnit().ordinal());
            unit.setEnabled(false);
            findViewById(R.id.llHarvest).setVisibility(View.GONE);
            Ui.photo(findViewById(R.id.main), p.getPhotoUrls(), p.getCategory());
            ((Button) findViewById(R.id.btnSave)).setText(R.string.product_form_save_changes);
        });
    }

    private void fillLabelsAgain(Spinner category) {
        List<String> labels = new ArrayList<>();
        for (Category c : categories) {
            labels.add(Ui.emoji(c) + "  " + c.label());
        }
        category.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
    }

    private void save() {
        if (user == null) {
            return;
        }
        if (categories.isEmpty()) {
            Ui.toast(this, getString(R.string.product_form_no_categories));
            return;
        }
        Button button = findViewById(R.id.btnSave);
        button.setEnabled(false);
        Task<List<String>> photos = newPhoto == null
                ? Tasks.forResult(editing == null ? List.of() : editing.getPhotoUrls())
                : storage.uploadProductPhoto(user, newPhoto, getContentResolver().getType(newPhoto))
                        .onSuccessTask(url -> Tasks.forResult(List.of(url)));
        photos.onSuccessTask(urls -> editing == null ? create(urls) : update(urls))
                .addOnCompleteListener(this, t -> {
                    button.setEnabled(true);
                    if (t.isSuccessful()) {
                        Ui.toast(this, getString(R.string.product_form_saved));
                        finish();
                    } else {
                        Ui.error(this, t.getException());
                    }
                });
    }

    private Task<Product> create(List<String> photoUrls) {
        Category category = categories.get(((Spinner) findViewById(R.id.spCategory)).getSelectedItemPosition());
        Unit unit = units[((Spinner) findViewById(R.id.spUnit)).getSelectedItemPosition()];
        boolean bulk = ((CheckBox) findViewById(R.id.cbBulk)).isChecked();
        return products.create(user, new Commands.NewProduct(
                Ui.text(findViewById(R.id.etName)), Ui.text(findViewById(R.id.etDescription)), category, unit,
                Ui.number(findViewById(R.id.etPrice)),
                bulk ? Ui.number(findViewById(R.id.etBulkPrice)) : null,
                bulk ? Ui.number(findViewById(R.id.etBulkMin)) : null,
                Ui.number(findViewById(R.id.etMinOrder)), harvestDate,
                orZero(Ui.number(findViewById(R.id.etInitialQty))), photoUrls));
    }

    private Task<Product> update(List<String> photoUrls) {
        boolean bulk = ((CheckBox) findViewById(R.id.cbBulk)).isChecked();
        return products.update(user, editing.getId(), new Commands.ProductUpdate(
                Ui.text(findViewById(R.id.etName)), Ui.text(findViewById(R.id.etDescription)),
                Ui.number(findViewById(R.id.etPrice)),
                bulk ? Ui.number(findViewById(R.id.etBulkPrice)) : null,
                bulk ? Ui.number(findViewById(R.id.etBulkMin)) : null,
                Ui.number(findViewById(R.id.etMinOrder)), photoUrls));
    }

    private static BigDecimal orZero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
