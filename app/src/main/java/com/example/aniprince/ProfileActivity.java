package com.example.aniprince;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.model.BusinessProfile;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.FarmProfile;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.UserProfile;
import com.example.aniprince.data.repo.AuthRepository;

import java.text.DecimalFormat;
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
        String name = profile.getFullName() == null ? "" : profile.getFullName();
        Ui.set(root, R.id.tvAvatar, initials(name));
        Ui.set(root, R.id.tvName, name);
        String email = profile.getEmail() == null ? "" : profile.getEmail();
        Ui.set(root, R.id.tvEmail, email);
        findViewById(R.id.tvEmail).setVisibility(email.isEmpty() ? View.GONE : View.VISIBLE);

        LinearLayout details = findViewById(R.id.llDetails);
        details.removeAllViews();
        LinearLayout crops = findViewById(R.id.llCrops);
        crops.removeAllViews();
        TextView location = findViewById(R.id.tvLocation);
        location.setVisibility(View.GONE);

        FarmProfile f = profile.getFarmProfile();
        BusinessProfile b = profile.getBusinessProfile();
        if (f != null) {
            Ui.set(root, R.id.tvDetailsTitle, getString(R.string.profile_my_farm));
            String town = join(", ", f.getMunicipality(), f.getProvince());
            if (!town.isEmpty()) {
                location.setText(town);
                iconStart(location, R.drawable.ic_location, R.color.white, 14);
                location.setVisibility(View.VISIBLE);
            }
            detail(details, R.string.profile_label_farm, f.getFarmName());
            detail(details, R.string.profile_label_location, join(", ", f.getBarangay(), f.getMunicipality(), f.getProvince()));
            if (f.getFarmSizeHectares() != null) {
                detail(details, R.string.profile_label_size, getString(R.string.profile_farm_size,
                        new DecimalFormat("0.##").format(f.getFarmSizeHectares())));
            }
            detail(details, R.string.profile_label_rsbsa, f.getRsbsaNumber());
            detail(details, R.string.profile_label_mobile, profile.getPhone());
            for (Category c : f.getProducedCategories()) {
                TextView tag = new TextView(this);
                tag.setText(c.label());
                iconStart(tag, R.drawable.ic_grass, R.color.gold_ink, 16);
                tag.setTextColor(ContextCompat.getColor(this, R.color.gold_ink));
                tag.setTextSize(13);
                tag.setBackgroundResource(R.drawable.bg_tag_gold);
                int h = dp(12);
                int v = dp(6);
                tag.setPadding(h, v, h, v);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMarginEnd(dp(8));
                crops.addView(tag, lp);
            }
        } else {
            Ui.set(root, R.id.tvDetailsTitle, getString(R.string.profile_my_details));
            detail(details, R.string.profile_full_name, name);
            detail(details, R.string.profile_label_mobile, profile.getPhone());
            if (b != null) {
                detail(details, R.string.profile_label_business, b.getBusinessName());
            }
        }
        findViewById(R.id.hsCrops).setVisibility(crops.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    /** Adds a label / value line to the details card; skips empty values. */
    private void detail(LinearLayout parent, int label, String value) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }
        View row = Ui.inflate(parent, R.layout.item_profile_detail);
        Ui.set(row, R.id.tvDetailLabel, getString(label));
        Ui.set(row, R.id.tvDetailValue, value.trim());
    }

    private static String join(String sep, String... parts) {
        List<String> kept = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.trim().isEmpty()) {
                kept.add(p.trim());
            }
        }
        return String.join(sep, kept);
    }

    /** Up to two initials for the avatar, e.g. "Juan dela Cruz" becomes "JC". */
    static String initials(String name) {
        String[] words = name.trim().split("\\s+");
        StringBuilder b = new StringBuilder();
        for (String w : words) {
            if (!w.isEmpty() && Character.isLetter(w.charAt(0)) && Character.isUpperCase(w.charAt(0))) {
                b.appendCodePoint(w.codePointAt(0));
            }
        }
        if (b.length() == 0 && !name.trim().isEmpty()) {
            b.appendCodePoint(Character.toUpperCase(name.trim().codePointAt(0)));
        }
        if (b.length() > 2) {
            return b.substring(0, 1) + b.substring(b.length() - 1);
        }
        return b.toString();
    }

    /** Puts a small tinted icon before a label's text. */
    private void iconStart(TextView view, int icon, int color, int sizeDp) {
        Drawable d = ContextCompat.getDrawable(this, icon);
        if (d == null) {
            return;
        }
        d = DrawableCompat.wrap(d.mutate());
        DrawableCompat.setTint(d, ContextCompat.getColor(this, color));
        d.setBounds(0, 0, dp(sizeDp), dp(sizeDp));
        view.setCompoundDrawablesRelative(d, null, null, null);
        view.setCompoundDrawablePadding(dp(6));
        view.setGravity(Gravity.CENTER_VERTICAL);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void menu() {
        LinearLayout second = findViewById(R.id.llMenuFarm);
        second.removeAllViews();
        TextView secondTitle = findViewById(R.id.tvFarmMenuTitle);
        if (user.role() == Role.FARMER) {
            secondTitle.setText(R.string.profile_section_farm_business);
            item(second, R.drawable.ic_bar_chart, getString(R.string.profile_sales_report), getString(R.string.profile_hint_sales),
                    () -> startActivity(new Intent(this, SalesReportActivity.class)));
            item(second, R.drawable.ic_payments, getString(R.string.payouts_title), getString(R.string.profile_hint_payouts),
                    () -> startActivity(new Intent(this, PayoutsActivity.class)));
            item(second, R.drawable.ic_sell, getString(R.string.list_title_market_prices), getString(R.string.profile_hint_prices),
                    () -> ListActivity.openMarketPrices(this));
            item(second, R.drawable.ic_agriculture, getString(R.string.harvest_notice_title), getString(R.string.profile_hint_harvest),
                    () -> startActivity(new Intent(this, HarvestNoticesActivity.class)));
        } else {
            secondTitle.setText(R.string.profile_section_shopping);
            item(second, R.drawable.ic_location, getString(R.string.profile_addresses), getString(R.string.profile_hint_addresses),
                    () -> startActivity(new Intent(this, AddressesActivity.class)));
            item(second, R.drawable.ic_receipt, getString(R.string.profile_transactions), getString(R.string.profile_hint_transactions),
                    () -> ListActivity.openTransactions(this));
        }
        secondTitle.setVisibility(View.VISIBLE);
        second.setVisibility(View.VISIBLE);

        LinearLayout account = findViewById(R.id.llMenu);
        account.removeAllViews();
        item(account, R.drawable.ic_edit, getString(R.string.profile_edit), getString(R.string.profile_hint_edit), this::editProfile);
        item(account, R.drawable.ic_notifications, getString(R.string.profile_notifications), getString(R.string.profile_hint_notifications),
                () -> ListActivity.openNotifications(this));

        findViewById(R.id.btnSignOut).setOnClickListener(v -> Ui.confirm(this, getString(R.string.profile_sign_out),
                getString(R.string.profile_sign_out_question), getString(R.string.profile_sign_out),
                () -> Session.signOut(this)));
    }

    private void item(LinearLayout menu, int icon, String label, String hint, Runnable onClick) {
        boolean first = menu.getChildCount() == 0;
        View row = Ui.inflate(menu, R.layout.item_profile_menu);
        row.findViewById(R.id.vDivider).setVisibility(first ? View.GONE : View.VISIBLE);
        ((ImageView) row.findViewById(R.id.ivMenuIcon)).setImageResource(icon);
        Ui.set(row, R.id.tvMenuLabel, label);
        TextView h = row.findViewById(R.id.tvMenuHint);
        h.setText(hint);
        h.setVisibility(hint == null || hint.isEmpty() ? View.GONE : View.VISIBLE);
        row.findViewById(R.id.llMenuRow).setOnClickListener(v -> onClick.run());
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
