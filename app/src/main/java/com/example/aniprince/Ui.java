package com.example.aniprince;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.AppRules;
import com.example.aniprince.data.domain.Money;
import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.domain.SalesReport;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.PaymentMethod;
import com.example.aniprince.data.model.PaymentStatus;
import com.example.aniprince.data.model.Unit;
import com.google.firebase.Timestamp;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.function.Consumer;

/** Small helpers shared by the screens: formatting, insets, dialogs, photos. */
final class Ui {

    private Ui() {
    }

    // ------------------------------------------------------------------------------ layout

    /** Keeps the green header under the status bar and the bottom bar above the gesture bar. */
    static void insets(Activity a) {
        View root = a.findViewById(R.id.main);
        View header = a.findViewById(R.id.headerSection);
        View top = header != null ? header : a.findViewById(R.id.topBar);
        View bottom = a.findViewById(R.id.bottomNav);
        int topPad = top == null ? 0 : top.getPaddingTop();
        int bottomPad = bottom == null ? 0 : bottom.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            // A bottom bar that is hidden (shared layouts) leaves the root to keep clear of the system bar.
            boolean barShown = bottom != null && bottom.getVisibility() == View.VISIBLE;
            v.setPadding(bars.left, top == null ? bars.top : 0, bars.right, barShown ? 0 : bars.bottom);
            if (top != null) {
                top.setPadding(top.getPaddingLeft(), topPad + bars.top, top.getPaddingRight(), top.getPaddingBottom());
            }
            if (bottom != null) {
                bottom.setPadding(bottom.getPaddingLeft(), bottom.getPaddingTop(), bottom.getPaddingRight(),
                        bottomPad + bars.bottom);
            }
            return insets;
        });
    }

    /** Sets up a secondary screen's green top bar with a back arrow and a title. */
    static void topBar(Activity a, String title) {
        insets(a);
        ((TextView) a.findViewById(R.id.tvTitle)).setText(title);
        a.findViewById(R.id.btnBack).setOnClickListener(v -> a.finish());
    }

    // ------------------------------------------------------------------------------ keyboard

    /**
     * A search box that searches on the keyboard's search key, then closes the keyboard and lets go
     * of the cursor so it doesn't keep blinking. The screen itself takes focus, so the box isn't
     * focused (and blinking) when the screen opens either.
     */
    static void searchBox(Activity a, EditText box, Runnable onSearch) {
        View root = a.findViewById(R.id.main);
        if (root != null) {
            root.setFocusableInTouchMode(true);
            root.requestFocus();
        }
        box.setOnEditorActionListener((v, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && event.getAction() == android.view.KeyEvent.ACTION_DOWN;
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH || enter) {
                dropFocus(a);
                onSearch.run();
                return true;
            }
            return false;
        });
    }

    /** Closes the keyboard and takes the cursor out of whatever field has it. */
    static void dropFocus(Activity a) {
        View focused = a.getCurrentFocus();
        if (focused == null) {
            return;
        }
        android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(focused.getWindowToken(), 0);
        }
        if (focused instanceof EditText) {
            focused.clearFocus();
            View root = a.findViewById(R.id.main);
            if (root != null) {
                root.setFocusableInTouchMode(true);
                root.requestFocus();   // park focus on the screen, not on the next text field
            }
        }
    }

    static View inflate(ViewGroup parent, int layout) {
        View v = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        parent.addView(v);
        return v;
    }

    static void set(View root, int id, CharSequence text) {
        ((TextView) root.findViewById(id)).setText(text);
    }

    /** Shows the empty-state text when the list has nothing in it. */
    static void empty(Activity a, ViewGroup list, boolean isEmpty) {
        View empty = a.findViewById(R.id.tvEmpty);
        if (empty != null) {
            empty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        }
        list.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
    }

    /** Marks one chip as selected. */
    static void select(List<View> chips, View chosen) {
        for (View c : chips) {
            c.setSelected(c == chosen);
        }
    }

    // --------------------------------------------------------------------------- messages

    static void error(Context c, Exception e) {
        Toast.makeText(c, Fs.message(e), Toast.LENGTH_LONG).show();
    }

    static void toast(Context c, String message) {
        Toast.makeText(c, message, Toast.LENGTH_SHORT).show();
    }

    static void confirm(Activity a, String title, String message, String yes, Runnable onYes) {
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(yes, (d, w) -> onYes.run())
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    /** Asks for one line of text, e.g. a rejection reason. */
    static void askText(Activity a, String title, String hint, Consumer<String> done) {
        EditText input = new EditText(a);
        input.setHint(hint);
        LinearLayout box = new LinearLayout(a);
        int pad = dp(a, 20);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(R.string.common_ok, (d, w) -> done.accept(input.getText().toString()))
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    /** Collects a new delivery address. */
    static void addressDialog(Activity a, Consumer<Commands.NewAddress> done) {
        View v = LayoutInflater.from(a).inflate(R.layout.dialog_address, null, false);
        new AlertDialog.Builder(a)
                .setTitle(R.string.common_new_address)
                .setView(v)
                .setPositiveButton(R.string.common_save, (d, w) -> done.accept(new Commands.NewAddress(
                        text(v.findViewById(R.id.etLabel)), text(v.findViewById(R.id.etRecipient)),
                        text(v.findViewById(R.id.etPhone)), text(v.findViewById(R.id.etStreet)),
                        text(v.findViewById(R.id.etBarangay)), text(v.findViewById(R.id.etMunicipality)),
                        text(v.findViewById(R.id.etProvince)), text(v.findViewById(R.id.etPostal)),
                        text(v.findViewById(R.id.etNotes)))))
                .setNegativeButton(R.string.common_cancel, null)
                .show();
    }

    /** Date picker from today up to about two months ahead, e.g. for a harvest notice's delivery day. */
    static void pickUpcomingDate(Activity a, Date initial, Consumer<Date> done) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(AppRules.ZONE));
        c.setTime(initial);
        DatePickerDialog dialog = new DatePickerDialog(a, (view, y, m, d) -> {
            Calendar picked = Calendar.getInstance(TimeZone.getTimeZone(AppRules.ZONE));
            picked.set(y, m, d, 12, 0, 0);
            done.accept(picked.getTime());
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        long now = System.currentTimeMillis();
        dialog.getDatePicker().setMinDate(now - 1000);
        dialog.getDatePicker().setMaxDate(now + 59L * 24 * 60 * 60 * 1000);
        dialog.show();
    }

    // ------------------------------------------------------------------------------ input

    static String text(EditText e) {
        return e.getText().toString().trim();
    }

    /** The number typed in a field, or null if it is empty or not a number (the repository then says why). */
    static BigDecimal number(EditText e) {
        String t = text(e).replace(",", "");
        if (t.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(t);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------------------- formatting

    static String money(long centavos) {
        return Money.format(centavos);
    }

    static String qty(long hundredths, Unit unit) {
        return unit == null ? Qty.format(hundredths) : Qty.format(hundredths) + " " + unit.symbol();
    }

    static String price(long centavos, Unit unit) {
        return unit == null ? money(centavos) : money(centavos) + " / " + unit.symbol();
    }

    /** Vector icon for a product category (a basket when the category is unknown). */
    static int categoryIcon(Category c) {
        if (c == null) {
            return R.drawable.ic_cat_basket;
        }
        return switch (c) {
            case VEGETABLES -> R.drawable.ic_cat_vegetables;
            case FRUITS -> R.drawable.ic_cat_fruits;
            case GRAINS -> R.drawable.ic_cat_grains;
            case ROOT_CROPS -> R.drawable.ic_cat_root_crops;
        };
    }

    /** Tile and icon colours for a category: {background, icon}. */
    static int[] categoryTone(Category c) {
        if (c == null) return new int[]{R.color.leaf_tint, R.color.leaf};
        return switch (c) {
            case VEGETABLES -> new int[]{R.color.leaf_tint, R.color.leaf};
            case FRUITS -> new int[]{R.color.clay_tint, R.color.clay};
            case GRAINS -> new int[]{R.color.gold_tint, R.color.gold_ink};
            case ROOT_CROPS -> new int[]{R.color.root_tint, R.color.root_ink};
        };
    }

    /** Small category icon in front of a text (16dp, before the first letter). */
    static void categoryLabel(TextView t, Category c) {
        android.graphics.drawable.Drawable d = ContextCompat.getDrawable(t.getContext(), categoryIcon(c));
        if (d == null) return;
        int size = dp(t.getContext(), 16);
        d.setBounds(0, 0, size, size);
        t.setCompoundDrawablesRelative(d, null, null, null);
        t.setCompoundDrawablePadding(dp(t.getContext(), 6));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
    }

    /** Category name in the screen's language (English or Tagalog, see BaseActivity). */
    static String categoryName(Context c, Category cat) {
        return switch (cat) {
            case VEGETABLES -> c.getString(R.string.buyer_vegetables);
            case FRUITS -> c.getString(R.string.buyer_fruits);
            case GRAINS -> c.getString(R.string.buyer_grains);
            case ROOT_CROPS -> c.getString(R.string.buyer_root_crops);
        };
    }

    static String unitLabel(Context c, Unit u) {
        return c.getString(switch (u) {
            case PACK -> R.string.unit_pack;
            case KILOGRAM -> R.string.unit_kilogram;
            case SACK -> R.string.unit_sack;
            case BUNDLE -> R.string.unit_bundle;
            case PIECE -> R.string.unit_piece;
            case TRAY -> R.string.unit_tray;
            case CRATE -> R.string.unit_crate;
            case DOZEN -> R.string.unit_dozen;
        });
    }

    static String status(Context c, OrderStatus s) {
        if (s == null) {
            return "";
        }
        return c.getString(switch (s) {
            case PENDING -> R.string.status_pending;
            case ACCEPTED -> R.string.status_accepted;
            case REJECTED -> R.string.status_rejected;
            case CANCELLED -> R.string.status_cancelled;
            case OUT_FOR_DELIVERY -> R.string.status_out_for_delivery;
            case READY_FOR_PICKUP -> R.string.status_ready_for_pickup;
            case COMPLETED -> R.string.status_completed;
        });
    }

    static int statusBackground(OrderStatus s) {
        if (s == null) {
            return R.drawable.bg_status_pending;
        }
        return switch (s) {
            case PENDING -> R.drawable.bg_status_pending;
            case ACCEPTED, OUT_FOR_DELIVERY, READY_FOR_PICKUP -> R.drawable.bg_status_preparing;
            case COMPLETED -> R.drawable.bg_status_delivered;
            case REJECTED, CANCELLED -> R.drawable.bg_status_cancelled;
        };
    }

    /** Payment method in the screen's language. Receipts use {@link PaymentMethod#label()} (English). */
    static String payment(Context c, PaymentMethod m) {
        if (m == null) {
            return "";
        }
        return switch (m) {
            case HITPAY -> c.getString(R.string.pay_method_online);
            case CASH -> c.getString(R.string.pay_method_cash);
            case CASH_ON_DELIVERY -> c.getString(R.string.checkout_cash_delivery);
            case CASH_ON_PICKUP -> c.getString(R.string.checkout_cash_pickup);
            default -> m.label();
        };
    }

    static String fulfillment(Context c, FulfillmentMethod f) {
        return c.getString(f == FulfillmentMethod.DELIVERY ? R.string.fulfillment_delivery : R.string.fulfillment_pickup);
    }

    static String paymentStatus(Context c, PaymentStatus s) {
        if (s == null) {
            return "";
        }
        return c.getString(switch (s) {
            case UNPAID -> R.string.pay_status_unpaid;
            case FOR_VERIFICATION -> R.string.pay_status_verification;
            case PAID -> R.string.pay_status_paid;
            case REFUND_PENDING -> R.string.pay_status_refund_pending;
            case REFUNDED -> R.string.pay_status_refunded;
        });
    }

    static String date(Timestamp t) {
        return t == null ? "" : format("MMM d, yyyy h:mm a", t.toDate());
    }

    static String day(Date d) {
        return format("MMM d, yyyy", d);
    }

    /** "2026-12-03" → "Dec 3, 2026" */
    static String isoDay(String iso) {
        if (iso == null) {
            return "";
        }
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
            in.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
            return day(in.parse(iso));
        } catch (java.text.ParseException e) {
            return iso;
        }
    }

    static String format(String pattern, Date d) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.ENGLISH);
        f.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
        return f.format(d);
    }

    /**
     * Sets a TextView to the app's body typeface at a regular or strong weight. Use this instead of
     * setTypeface(null, Typeface.BOLD), which would drop back to the system font.
     */
    static void weight(TextView t, boolean strong) {
        android.graphics.Typeface tf = androidx.core.content.res.ResourcesCompat.getFont(t.getContext(),
                strong ? R.font.figtree_semibold : R.font.figtree_regular);
        if (tf != null) t.setTypeface(tf);
    }

    /** Fraunces for a heading or money amount built in code (matches Text.AniPrince.Amount). */
    static void display(TextView t) {
        android.graphics.Typeface tf = androidx.core.content.res.ResourcesCompat.getFont(t.getContext(),
                R.font.fraunces_semibold);
        if (tf != null) t.setTypeface(tf);
    }

    /** Filipino greeting for the time of day: umaga (before noon), hapon (until 6 PM), gabi. */
    static String greeting(Context c, String name) {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        int res = h < 12 ? R.string.greeting_morning : h < 18 ? R.string.greeting_afternoon : R.string.greeting_evening;
        return c.getString(res, name);
    }

    static int dp(Context c, int dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    // ----------------------------------------------------------------------------- visuals

    /** Product photo if there is one, otherwise the category icon. */
    static void photo(View row, List<String> photoUrls, Category category) {
        ImageView image = row.findViewById(R.id.ivPhoto);
        ImageView icon = row.findViewById(R.id.ivCategory);
        icon.setImageResource(categoryIcon(category));
        // Each category gets its own warm tile so a list without photos still looks like a market.
        int[] tone = categoryTone(category);
        icon.setColorFilter(ContextCompat.getColor(row.getContext(), tone[1]));
        if (image.getParent() instanceof View t) {
            // Tint keeps the tile's own shape (rounded thumbnails stay rounded).
            t.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(row.getContext(), tone[0])));
        }
        // Clip the photo to the rounded thumbnail tile behind it.
        if (image.getParent() instanceof View tile) tile.setClipToOutline(true);
        if (photoUrls != null && !photoUrls.isEmpty()) {
            image.setVisibility(View.VISIBLE);
            Glide.with(image).load(photoUrls.get(0)).centerCrop().into(image);
        } else {
            image.setVisibility(View.GONE);
        }
    }

    /**
     * Simple bar chart: one bar per day, week or month, height relative to the best one. With more
     * than 14 daily bars only the day of the month is shown under each bar.
     */
    static void bars(Activity a, LinearLayout container, List<SalesReport.Bucket> buckets, int barWidthDp) {
        container.removeAllViews();
        long max = 1;
        for (SalesReport.Bucket d : buckets) {
            max = Math.max(max, d.earningCentavos());
        }
        int full = dp(a, 90);
        boolean shortLabels = buckets.size() > 14;
        for (SalesReport.Bucket d : buckets) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams colParams = barWidthDp > 0
                    ? new LinearLayout.LayoutParams(dp(a, barWidthDp), ViewGroup.LayoutParams.MATCH_PARENT)
                    : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            colParams.setMargins(dp(a, 3), 0, dp(a, 3), 0);
            View bar = new View(a);
            bar.setBackgroundResource(d.earningCentavos() > 0 ? R.drawable.bg_bar : R.drawable.bg_bar_dim);
            int h = d.earningCentavos() > 0 ? Math.max(dp(a, 6), (int) (full * d.earningCentavos() / max)) : dp(a, 4);
            col.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
            TextView label = new TextView(a);
            label.setText(shortLabels && d.key().length() == 10 ? String.valueOf(Integer.parseInt(d.key().substring(8)))
                    : d.label());
            label.setTextSize(10);
            label.setTextColor(ContextCompat.getColor(a, R.color.muted));
            label.setGravity(android.view.Gravity.CENTER);
            col.addView(label);
            container.addView(col, colParams);
        }
    }
}
