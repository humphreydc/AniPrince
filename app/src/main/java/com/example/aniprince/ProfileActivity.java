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
public class ProfileActivity extends BaseActivity {

    private final AuthRepository auth = new AuthRepository();
    private AuthUser user;
    private UserProfile profile;
    private final com.example.aniprince.data.repo.OrderRepository orders =
            new com.example.aniprince.data.repo.OrderRepository();

    /** System photo picker (no storage permission needed). */
    private final androidx.activity.result.ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest>
            pickPhoto = registerForActivityResult(
                    new androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(), uri -> {
                        if (uri != null) uploadPhoto(uri);
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        Refresh.attach(this, this::refresh);
        Ui.insets(this);
        findViewById(R.id.flAvatar).setOnClickListener(v -> choosePhoto());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        Session.require(this, u -> {
            user = u;
            BottomNav.setup(this, u.role(), BottomNav.Tab.PROFILE);
            menu();
            auth.me(u).addOnCompleteListener(this, t -> {
            Refresh.done(this);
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
        ImageView photo = findViewById(R.id.ivAvatar);
        java.io.File local = avatarFile();
        String photoUrl = profile.getPhotoUrl();
        if (local.exists()) {
            photo.setVisibility(View.VISIBLE);
            com.bumptech.glide.Glide.with(this).load(local)
                    .signature(new com.bumptech.glide.signature.ObjectKey(local.lastModified()))
                    .circleCrop().into(photo);
        } else if (photoUrl != null && !photoUrl.isEmpty()) {
            photo.setVisibility(View.VISIBLE);
            com.bumptech.glide.Glide.with(this).load(photoUrl).circleCrop().into(photo);
        } else {
            photo.setVisibility(View.GONE);
        }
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
            if (profile.getPayoutMethod() != null) {
                detail(details, R.string.profile_label_payout, "GCASH".equals(profile.getPayoutMethod())
                        ? "GCash " + (profile.getGcashNumber() == null ? "" : profile.getGcashNumber()) : getString(R.string.profile_payout_cash));
            }
            for (Category c : f.getProducedCategories()) {
                TextView tag = new TextView(this);
                tag.setText(Ui.categoryName(this, c));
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
            if (profile.getBusinessName() != null) {
                detail(details, R.string.profile_label_business, profile.getBusinessName());
            } else if (b != null) {
                detail(details, R.string.profile_label_business, b.getBusinessName());
            }
        }
        personal(details);
        findViewById(R.id.hsCrops).setVisibility(crops.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    /** Birthday with age, gender, about me and member-since, for every role. */
    private void personal(LinearLayout details) {
        String born = profile.getBirthDate();
        if (born != null && !born.isEmpty()) {
            try {
                java.time.LocalDate d = java.time.LocalDate.parse(born);
                int age = java.time.Period.between(d, java.time.LocalDate.now()).getYears();
                detail(details, R.string.profile_label_age, getString(R.string.profile_age_value, age,
                        d.format(java.time.format.DateTimeFormatter.ofPattern("MMMM d, yyyy"))));
            } catch (java.time.format.DateTimeParseException ignored) {
                detail(details, R.string.profile_label_age, born);
            }
        }
        detail(details, R.string.profile_label_gender, profile.getGender());
        detail(details, R.string.profile_label_bio, profile.getBio());
        if (profile.getCreatedAt() != null) {
            detail(details, R.string.profile_label_member_since,
                    new java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.US).format(profile.getCreatedAt().toDate()));
        }
    }

    // ------------------------------------------------------------------ profile photo

    private void choosePhoto() {
        if (profile == null) {
            return;
        }
        boolean hasPhoto = avatarFile().exists() || hasOnlinePhoto();
        if (!hasPhoto) {
            launchPicker();
            return;
        }
        String[] choices = {getString(R.string.profile_photo_change), getString(R.string.profile_photo_remove)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.profile_change_photo)
                .setItems(choices, (d, which) -> {
                    if (which == 0) launchPicker();
                    else removePhoto();
                })
                .show();
    }

    private void launchPicker() {
        pickPhoto.launch(new androidx.activity.result.PickVisualMediaRequest.Builder()
                .setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    /** The profile picture is kept only on this phone, in the app's private files (no upload). */
    private java.io.File avatarFile() {
        java.io.File dir = new java.io.File(getFilesDir(), "avatars");
        return new java.io.File(dir, user.uid() + ".jpg");
    }

    private boolean hasOnlinePhoto() {
        return profile.getPhotoUrl() != null && !profile.getPhotoUrl().isEmpty();
    }

    /** Shrinks the picture to 720 px and saves it on this phone. */
    private void uploadPhoto(android.net.Uri uri) {
        android.app.Dialog spinner = Busy.screen(this);
        java.io.File target = avatarFile();
        com.example.aniprince.data.Fs.background(() -> {
                    byte[] jpeg = PhotoResize.jpeg(getContentResolver(), uri, 720);
                    java.io.File dir = target.getParentFile();
                    if (dir != null && !dir.exists() && !dir.mkdirs()) {
                        throw new java.io.IOException("Could not save the picture on this phone");
                    }
                    java.io.File tmp = new java.io.File(dir, target.getName() + ".tmp");
                    try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
                        out.write(jpeg);
                    }
                    if (!tmp.renameTo(target)) {
                        throw new java.io.IOException("Could not save the picture on this phone");
                    }
                    return target;
                })
                .addOnCompleteListener(this, t -> {
                    spinner.dismiss();
                    if (t.isSuccessful()) {
                        render();
                        Ui.toast(this, getString(R.string.profile_photo_saved));
                    } else {
                        Ui.error(this, t.getException());
                    }
                });
    }

    private void removePhoto() {
        //noinspection ResultOfMethodCallIgnored
        avatarFile().delete();
        if (!hasOnlinePhoto()) {
            render();
            return;
        }
        // Clears a picture uploaded online by an older version of the app.
        android.app.Dialog spinner = Busy.screen(this);
        auth.updateProfile(user, Commands.ProfileUpdate.photo("")).addOnCompleteListener(this, t -> {
            spinner.dismiss();
            if (t.isSuccessful()) {
                profile = t.getResult();
                render();
            } else {
                Ui.error(this, t.getException());
            }
        });
    }

    // ------------------------------------------------------------------ settings

    private void settings() {
        LinearLayout list = findViewById(R.id.llSettings);
        list.removeAllViews();
        String[] sizes = getResources().getStringArray(R.array.text_size_names);
        int current = 0;
        for (int i = 0; i < BaseActivity.TEXT_SCALES.length; i++) {
            if (Math.abs(BaseActivity.TEXT_SCALES[i] - BaseActivity.textScale(this)) < 0.01f) current = i;
        }
        item(list, R.drawable.ic_text_size, getString(R.string.settings_text_size), sizes[current], this::chooseTextSize);
        String[] languages = getResources().getStringArray(R.array.language_names);
        item(list, R.drawable.ic_language, getString(R.string.settings_language),
                languages[BaseActivity.isTagalog(this) ? 1 : 0], this::chooseLanguage);
        item(list, R.drawable.ic_lock, getString(R.string.settings_password), getString(R.string.settings_password_hint),
                this::changePassword);
        item(list, R.drawable.ic_help, getString(R.string.settings_help), getString(R.string.settings_help_hint),
                this::showHelp);
        if (user != null && TutorialActivity.hasTour(user.role())) {
            item(list, R.drawable.ic_tour, getString(R.string.settings_tour), getString(R.string.settings_tour_hint),
                    () -> TutorialActivity.open(this, user.role()));
        }
    }

    /** English or Tagalog for every screen; the screens start again so all of them switch. */
    private void chooseLanguage() {
        String[] languages = getResources().getStringArray(R.array.language_names);
        int current = BaseActivity.isTagalog(this) ? 1 : 0;
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_language)
                .setSingleChoiceItems(languages, current, (d, which) -> {
                    d.dismiss();
                    BaseActivity.setLanguage(this, which == 1 ? BaseActivity.LANG_TAGALOG : BaseActivity.LANG_ENGLISH);
                    if (which != current) restartScreens();
                })
                .show();
    }

    private void restartScreens() {
        Intent again = new Intent(this, ProfileActivity.class);
        again.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(again);
        finish();
        Transitions.fade(this);
    }

    private void chooseTextSize() {
        String[] sizes = getResources().getStringArray(R.array.text_size_names);
        int current = 0;
        for (int i = 0; i < BaseActivity.TEXT_SCALES.length; i++) {
            if (Math.abs(BaseActivity.TEXT_SCALES[i] - BaseActivity.textScale(this)) < 0.01f) current = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_text_size)
                .setSingleChoiceItems(sizes, current, (d, which) -> {
                    d.dismiss();
                    BaseActivity.setTextScale(this, BaseActivity.TEXT_SCALES[which]);
                    // Start the screens again so every one picks up the new size.
                    restartScreens();
                })
                .show();
    }

    private void changePassword() {
        String email = profile == null ? null : profile.getEmail();
        if (email == null || email.isEmpty()) {
            Ui.toast(this, getString(R.string.settings_password_no_email));
            return;
        }
        Ui.confirm(this, getString(R.string.settings_password), getString(R.string.settings_password_question, email),
                getString(R.string.settings_password_send), () -> {
                    android.app.Dialog spinner = Busy.screen(this);
                    auth.sendPasswordReset(email).addOnCompleteListener(this, t -> {
                        spinner.dismiss();
                        if (t.isSuccessful()) Ui.toast(this, getString(R.string.settings_password_sent, email));
                        else Ui.error(this, t.getException());
                    });
                });
    }

    /** Where and when to reach the co-op, from the association's settings. */
    private void showHelp() {
        android.app.Dialog spinner = Busy.screen(this);
        orders.settings().addOnCompleteListener(this, t -> {
            spinner.dismiss();
            StringBuilder b = new StringBuilder(getString(R.string.settings_help_intro));
            b.append("\n\n").append(getString(R.string.settings_help_phone));
            if (t.isSuccessful() && t.getResult() != null) {
                com.example.aniprince.data.model.Settings st = t.getResult();
                if (st.pickupAddress() != null) b.append("\n").append(getString(R.string.settings_help_address, st.pickupAddress()));
                if (st.pickupHours() != null) b.append("\n").append(getString(R.string.settings_help_hours, st.pickupHours()));
            }
            android.text.SpannableString text = new android.text.SpannableString(b.toString());
            android.text.util.Linkify.addLinks(text, android.text.util.Linkify.PHONE_NUMBERS);
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle(R.string.settings_help)
                    .setMessage(text)
                    .setPositiveButton(R.string.common_ok, null)
                    .show();
            // Let the number be tapped to call.
            android.widget.TextView msg = dialog.findViewById(android.R.id.message);
            if (msg != null) msg.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        });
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
            item(second, R.drawable.ic_agriculture, getString(R.string.unsold_title), getString(R.string.profile_hint_unsold),
                    () -> ListActivity.openUnsold(this));
        } else if (user.role() == Role.COURIER) {
            secondTitle.setText(R.string.profile_section_deliveries);
            item(second, R.drawable.ic_truck, getString(R.string.courier_title), getString(R.string.profile_hint_deliveries),
                    () -> startActivity(new Intent(this, CourierActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
        } else {
            secondTitle.setText(R.string.profile_section_shopping);
            item(second, R.drawable.ic_location, getString(R.string.profile_addresses), getString(R.string.profile_hint_addresses),
                    () -> startActivity(new Intent(this, AddressesActivity.class)));
            item(second, R.drawable.ic_receipt, getString(R.string.profile_transactions), getString(R.string.profile_hint_transactions),
                    () -> ListActivity.openTransactions(this));
            item(second, R.drawable.ic_favorite, getString(R.string.donate_title), getString(R.string.profile_hint_donate),
                    () -> DonateActivity.open(this));
        }
        secondTitle.setVisibility(View.VISIBLE);
        second.setVisibility(View.VISIBLE);

        LinearLayout account = findViewById(R.id.llMenu);
        account.removeAllViews();
        item(account, R.drawable.ic_edit, getString(R.string.profile_edit), getString(R.string.profile_hint_edit), this::editProfile);
        item(account, R.drawable.ic_notifications, getString(R.string.profile_notifications), getString(R.string.profile_hint_notifications),
                () -> ListActivity.openNotifications(this));

        settings();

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
        TextView birthday = v.findViewById(R.id.etBirthday);
        birthday.setText(profile.getBirthDate());
        birthday.setOnClickListener(x -> pickBirthday(birthday));
        TextView gender = v.findViewById(R.id.etGender);
        gender.setText(profile.getGender());
        gender.setOnClickListener(x -> pickGender(gender));
        ((EditText) v.findViewById(R.id.etBio)).setText(profile.getBio());
        boolean buyer = profile.getRole() != null && profile.getRole().isBuyer();
        if (buyer) {
            v.findViewById(R.id.llBusiness).setVisibility(View.VISIBLE);
            CheckBox isBusiness = v.findViewById(R.id.cbIsBusiness);
            EditText businessName = v.findViewById(R.id.etBusinessName);
            String current = profile.getBusinessName() != null ? profile.getBusinessName()
                    : profile.getBusinessProfile() == null ? null : profile.getBusinessProfile().getBusinessName();
            isBusiness.setChecked(Boolean.TRUE.equals(profile.getIsBusiness()) || current != null);
            businessName.setText(current);
            businessName.setVisibility(isBusiness.isChecked() ? View.VISIBLE : View.GONE);
            isBusiness.setOnCheckedChangeListener((c, on) -> businessName.setVisibility(on ? View.VISIBLE : View.GONE));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.profile_edit)
                .setView(v)
                .setMessage(profile.getRole() == Role.FARMER ? getString(R.string.profile_farm_managed) : null)
                .setPositiveButton(R.string.common_save, (d, w) -> save(v, buyer))
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    /** Birthday picker with Save and Cancel: today at the latest, opening on the saved date or 30 years ago. */
    private void pickBirthday(TextView field) {
        java.time.LocalDate start;
        try {
            start = java.time.LocalDate.parse(field.getText().toString().trim());
        } catch (java.time.format.DateTimeParseException e) {
            start = java.time.LocalDate.now().minusYears(30);
        }
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_birthday, null, false);
        android.widget.DatePicker picker = v.findViewById(R.id.dpBirthday);
        picker.setMaxDate(System.currentTimeMillis());
        picker.updateDate(start.getYear(), start.getMonthValue() - 1, start.getDayOfMonth());
        new AlertDialog.Builder(this)
                .setTitle(R.string.profile_birthday_hint)
                .setView(v)
                .setPositiveButton(R.string.common_save, (d, w) -> {
                    picker.clearFocus(); // commit a typed-in value from the wheels
                    field.setText(java.time.LocalDate.of(picker.getYear(), picker.getMonth() + 1,
                            picker.getDayOfMonth()).toString());
                })
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    private void pickGender(TextView field) {
        String[] choices = Commands.GENDERS.toArray(new String[0]);
        int current = Commands.GENDERS.indexOf(field.getText().toString().trim());
        new AlertDialog.Builder(this)
                .setTitle(R.string.profile_gender_hint)
                .setSingleChoiceItems(choices, current, (d, which) -> {
                    field.setText(choices[which]);
                    d.dismiss();
                })
                .show();
    }

    private void save(View v, boolean buyer) {
        Boolean isBusiness = null;
        String businessName = null;
        if (buyer) {
            isBusiness = ((CheckBox) v.findViewById(R.id.cbIsBusiness)).isChecked();
            businessName = isBusiness ? Ui.text(v.findViewById(R.id.etBusinessName)) : null;
        }
        android.app.Dialog spinner = Busy.screen(this);
        auth.updateProfile(user, new Commands.ProfileUpdate(Ui.text(v.findViewById(R.id.etFullName)),
                Ui.text(v.findViewById(R.id.etPhone)), null, isBusiness, businessName,
                ((TextView) v.findViewById(R.id.etBirthday)).getText().toString().trim(),
                ((TextView) v.findViewById(R.id.etGender)).getText().toString().trim(),
                Ui.text(v.findViewById(R.id.etBio)))).addOnCompleteListener(this, t -> {
            spinner.dismiss();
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
