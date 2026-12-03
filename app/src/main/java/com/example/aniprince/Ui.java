package com.example.aniprince;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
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
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.PaymentMethod;
import com.example.aniprince.data.model.PaymentStatus;
import com.example.aniprince.data.model.Role;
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

    /** What a quantity dialog collected. */
    record QuantityInput(Date date, int typeIndex, BigDecimal quantity, String note) {
    }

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
            v.setPadding(bars.left, top == null ? bars.top : 0, bars.right, bottom == null ? bars.bottom : 0);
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

    /** Asks for one line of text, e.g. a rejection reason or a GCash reference. */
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

    /**
     * Quantity dialog for harvests and stock corrections.
     *
     * @param types  choices for a type spinner, or null to hide it
     * @param withDate show a harvest date picker (defaults to today)
     */
    static void quantityDialog(Activity a, String title, String hint, String[] types, boolean withDate,
                               String noteHint, Consumer<QuantityInput> done) {
        View view = LayoutInflater.from(a).inflate(R.layout.dialog_quantity, null, false);
        set(view, R.id.tvDialogHint, hint);
        Spinner type = view.findViewById(R.id.spType);
        if (types != null) {
            type.setVisibility(View.VISIBLE);
            type.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, types));
        }
        TextView dateView = view.findViewById(R.id.tvDate);
        Date[] picked = {new Date()};
        if (withDate) {
            dateView.setVisibility(View.VISIBLE);
            dateView.setText(a.getString(R.string.common_harvested_on, day(picked[0])));
            dateView.setOnClickListener(v -> pickDate(a, picked[0], d -> {
                picked[0] = d;
                dateView.setText(a.getString(R.string.common_harvested_on, day(d)));
            }));
        }
        ((EditText) view.findViewById(R.id.etReason)).setHint(noteHint);
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(view)
                .setPositiveButton(R.string.common_save, (d, w) -> done.accept(new QuantityInput(picked[0],
                        types == null ? 0 : type.getSelectedItemPosition(),
                        number(view.findViewById(R.id.etQty)), text(view.findViewById(R.id.etReason)))))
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

    /** Date picker that does not allow future dates. */
    static void pickDate(Activity a, Date initial, Consumer<Date> done) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(AppRules.ZONE));
        c.setTime(initial);
        DatePickerDialog dialog = new DatePickerDialog(a, (view, y, m, d) -> {
            Calendar picked = Calendar.getInstance(TimeZone.getTimeZone(AppRules.ZONE));
            picked.set(y, m, d, 12, 0, 0);
            done.accept(picked.getTime());
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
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
        return Qty.format(hundredths) + " " + unit.symbol();
    }

    static String price(long centavos, Unit unit) {
        return money(centavos) + " / " + unit.symbol();
    }

    static String emoji(Category c) {
        if (c == null) {
            return "🧺";
        }
        return switch (c) {
            case VEGETABLES -> "🥬";
            case FRUITS -> "🍎";
            case GRAINS -> "🌾";
            case ROOT_CROPS -> "🍠";
        };
    }

    static String unitLabel(Unit u) {
        return switch (u) {
            case KILOGRAM -> "Kilogram (kg)";
            case SACK -> "Sack";
            case BUNDLE -> "Bundle";
            case PIECE -> "Piece";
            case TRAY -> "Tray";
            case CRATE -> "Crate";
            case DOZEN -> "Dozen";
        };
    }

    static String status(OrderStatus s) {
        return switch (s) {
            case PENDING -> "Pending";
            case ACCEPTED -> "Accepted";
            case REJECTED -> "Rejected";
            case CANCELLED -> "Cancelled";
            case OUT_FOR_DELIVERY -> "Out for delivery";
            case READY_FOR_PICKUP -> "Ready for pickup";
            case COMPLETED -> "Completed";
        };
    }

    static int statusBackground(OrderStatus s) {
        return switch (s) {
            case PENDING -> R.drawable.bg_status_pending;
            case ACCEPTED, OUT_FOR_DELIVERY, READY_FOR_PICKUP -> R.drawable.bg_status_preparing;
            case COMPLETED -> R.drawable.bg_status_delivered;
            case REJECTED, CANCELLED -> R.drawable.bg_status_cancelled;
        };
    }

    static String payment(PaymentMethod m) {
        return switch (m) {
            case CASH_ON_DELIVERY -> "Cash on delivery";
            case CASH_ON_PICKUP -> "Cash on pickup";
            case GCASH -> "GCash";
            case MAYA -> "Maya";
            case BANK_TRANSFER -> "Bank transfer";
        };
    }

    static String paymentStatus(PaymentStatus s) {
        return switch (s) {
            case UNPAID -> "Not paid yet";
            case FOR_VERIFICATION -> "Payment sent, waiting for the farmer to confirm";
            case PAID -> "Paid";
            case REFUND_PENDING -> "Refund due to the buyer";
            case REFUNDED -> "Refunded";
        };
    }

    static String role(Role r) {
        return switch (r) {
            case FARMER -> "Farmer";
            case CUSTOMER -> "Customer";
            case BUSINESS_BUYER -> "Business buyer";
        };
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

    static int dp(Context c, int dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    // ----------------------------------------------------------------------------- visuals

    /** Product photo if there is one, otherwise the category emoji. */
    static void photo(View row, List<String> photoUrls, Category category) {
        ImageView image = row.findViewById(R.id.ivPhoto);
        TextView emoji = row.findViewById(R.id.tvEmoji);
        emoji.setText(emoji(category));
        if (photoUrls != null && !photoUrls.isEmpty()) {
            image.setVisibility(View.VISIBLE);
            Glide.with(image).load(photoUrls.get(0)).centerCrop().into(image);
        } else {
            image.setVisibility(View.GONE);
        }
    }

    /** Simple bar chart: one bar per day, height relative to the busiest day. */
    static void bars(Activity a, LinearLayout container, List<SalesReport.DaySales> days, String labelPattern,
                     int barWidthDp) {
        container.removeAllViews();
        long max = 1;
        for (SalesReport.DaySales d : days) {
            max = Math.max(max, d.revenueCentavos());
        }
        int full = dp(a, 90);
        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        in.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
        for (SalesReport.DaySales d : days) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams colParams = barWidthDp > 0
                    ? new LinearLayout.LayoutParams(dp(a, barWidthDp), ViewGroup.LayoutParams.MATCH_PARENT)
                    : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            colParams.setMargins(dp(a, 3), 0, dp(a, 3), 0);
            View bar = new View(a);
            bar.setBackgroundResource(d.revenueCentavos() > 0 ? R.drawable.bg_bar : R.drawable.bg_bar_dim);
            int h = d.revenueCentavos() > 0 ? Math.max(dp(a, 6), (int) (full * d.revenueCentavos() / max)) : dp(a, 4);
            col.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
            TextView label = new TextView(a);
            String text = d.day();
            try {
                text = format(labelPattern, in.parse(d.day()));
            } catch (java.text.ParseException ignored) {
                // keep the ISO day
            }
            label.setText(text);
            label.setTextSize(10);
            label.setTextColor(ContextCompat.getColor(a, R.color.text_muted));
            label.setGravity(android.view.Gravity.CENTER);
            col.addView(label);
            container.addView(col, colParams);
        }
    }
}
