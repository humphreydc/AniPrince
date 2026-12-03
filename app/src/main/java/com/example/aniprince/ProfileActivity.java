package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.model.BusinessProfile;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.FarmProfile;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.UserProfile;
import com.example.aniprince.data.repo.AuthRepository;

import java.util.ArrayList;
import java.util.List;

/** Account details and the menu to everything account-related, including sign out. */
public class ProfileActivity extends AppCompatActivity {

    private final AuthRepository auth = new AuthRepository();
    private AuthUser user;
    private UserProfile profile;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        Ui.insets(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Session.require(this, u -> {
            user = u;
            BottomNav.setup(this, u.role(), BottomNav.Tab.PROFILE);
            menu();
            auth.me(u).addOnCompleteListener(this, t -> {
                if (!t.isSuccessful()) {
                    Ui.error(this, t.getException());
                    return;
                }
                profile = t.getResult();
                render();
            });
        });
    }

    private void render() {
        View root = findViewById(R.id.main);
        Ui.set(root, R.id.tvName, profile.getFullName());
        Ui.set(root, R.id.tvRole, Ui.role(profile.getRole()));
        Ui.set(root, R.id.tvEmail, profile.getEmail() == null ? "" : profile.getEmail());
        Ui.set(root, R.id.tvPhone, profile.getPhone());
        String details = "";
        FarmProfile f = profile.getFarmProfile();
        if (f != null) {
            List<String> cats = new ArrayList<>();
            for (Category c : f.getProducedCategories()) {
                cats.add(c.label());
            }
            details = f.getFarmName() + "\n" + (f.getBarangay() == null ? "" : f.getBarangay() + ", ")
                    + f.getMunicipality() + ", " + f.getProvince() + "\n" + getString(R.string.profile_grows,
                    String.join(", ", cats)) + (f.getRsbsaNumber() == null ? "" : "\nRSBSA " + f.getRsbsaNumber());
        }
        BusinessProfile b = profile.getBusinessProfile();
        if (b != null) {
            details = b.getBusinessName() + " · " + b.getBusinessType().name().replace('_', ' ').toLowerCase();
        }
        Ui.set(root, R.id.tvDetails, details);
    }

    private void menu() {
        LinearLayout menu = findViewById(R.id.llMenu);
        menu.removeAllViews();
        item(menu, getString(R.string.profile_edit), () -> editProfile());
        if (user.role() == Role.FARMER) {
            item(menu, getString(R.string.profile_sales_report), () -> startActivity(new Intent(this, SalesReportActivity.class)));
            item(menu, getString(R.string.payouts_title), () -> startActivity(new Intent(this, PayoutsActivity.class)));
            item(menu, getString(R.string.list_title_market_prices), () -> ListActivity.openMarketPrices(this));
            item(menu, getString(R.string.harvest_notice_title), () -> startActivity(new Intent(this, HarvestNoticesActivity.class)));
        } else {
            item(menu, getString(R.string.profile_addresses), () -> startActivity(new Intent(this, AddressesActivity.class)));
            item(menu, getString(R.string.profile_transactions), () -> ListActivity.openTransactions(this));
        }
        item(menu, getString(R.string.profile_notifications), () -> ListActivity.openNotifications(this));
        item(menu, getString(R.string.profile_sign_out), () -> Ui.confirm(this, getString(R.string.profile_sign_out),
                getString(R.string.profile_sign_out_question), getString(R.string.profile_sign_out),
                () -> Session.signOut(this)));
    }

    private void item(LinearLayout menu, String label, Runnable onClick) {
        View row = Rows.row(menu, label, null, "›");
        row.setOnClickListener(v -> onClick.run());
    }

    private void editProfile() {
        if (profile == null) {
            return;
        }
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_profile, null, false);
        ((EditText) v.findViewById(R.id.etFullName)).setText(profile.getFullName());
        ((EditText) v.findViewById(R.id.etPhone)).setText(profile.getPhone());
        FarmProfile f = profile.getFarmProfile();
        if (f != null) {
            v.findViewById(R.id.llFarm).setVisibility(View.VISIBLE);
            ((EditText) v.findViewById(R.id.etFarmName)).setText(f.getFarmName());
            ((EditText) v.findViewById(R.id.etFarmBarangay)).setText(f.getBarangay());
            ((EditText) v.findViewById(R.id.etFarmMunicipality)).setText(f.getMunicipality());
            ((EditText) v.findViewById(R.id.etFarmProvince)).setText(f.getProvince());
            ((CheckBox) v.findViewById(R.id.cbVegetables)).setChecked(f.getProducedCategories().contains(Category.VEGETABLES));
            ((CheckBox) v.findViewById(R.id.cbFruits)).setChecked(f.getProducedCategories().contains(Category.FRUITS));
            ((CheckBox) v.findViewById(R.id.cbGrains)).setChecked(f.getProducedCategories().contains(Category.GRAINS));
            ((CheckBox) v.findViewById(R.id.cbRootCrops)).setChecked(f.getProducedCategories().contains(Category.ROOT_CROPS));
        }
        BusinessProfile b = profile.getBusinessProfile();
        if (b != null) {
            v.findViewById(R.id.llBusiness).setVisibility(View.VISIBLE);
            ((EditText) v.findViewById(R.id.etBusinessName)).setText(b.getBusinessName());
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.profile_edit)
                .setView(v)
                .setPositiveButton(R.string.common_save, (d, w) -> save(v, f, b))
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    private void save(View v, FarmProfile f, BusinessProfile b) {
        Commands.FarmDetails farm = null;
        if (f != null) {
            List<Category> cats = new ArrayList<>();
            if (((CheckBox) v.findViewById(R.id.cbVegetables)).isChecked()) {
                cats.add(Category.VEGETABLES);
            }
            if (((CheckBox) v.findViewById(R.id.cbFruits)).isChecked()) {
                cats.add(Category.FRUITS);
            }
            if (((CheckBox) v.findViewById(R.id.cbGrains)).isChecked()) {
                cats.add(Category.GRAINS);
            }
            if (((CheckBox) v.findViewById(R.id.cbRootCrops)).isChecked()) {
                cats.add(Category.ROOT_CROPS);
            }
            farm = new Commands.FarmDetails(Ui.text(v.findViewById(R.id.etFarmName)),
                    Ui.text(v.findViewById(R.id.etFarmBarangay)), Ui.text(v.findViewById(R.id.etFarmMunicipality)),
                    Ui.text(v.findViewById(R.id.etFarmProvince)), f.getRsbsaNumber(), f.getFarmSizeHectares(), cats, true);
        }
        Commands.BusinessDetails business = null;
        if (b != null) {
            business = new Commands.BusinessDetails(Ui.text(v.findViewById(R.id.etBusinessName)), b.getBusinessType(),
                    b.getRegistrationNumber(), b.getContactPerson());
        }
        auth.updateProfile(user, new Commands.ProfileUpdate(Ui.text(v.findViewById(R.id.etFullName)),
                Ui.text(v.findViewById(R.id.etPhone)), null, farm, business)).addOnCompleteListener(this, t -> {
            if (t.isSuccessful()) {
                profile = t.getResult();
                Session.set(new AuthUser(user.uid(), user.role(), user.email(), profile.getFullName()));
                user = new AuthUser(user.uid(), user.role(), user.email(), profile.getFullName());
                render();
                Ui.toast(this, getString(R.string.profile_saved));
            } else {
                Ui.error(this, t.getException());
            }
        });
    }
}
