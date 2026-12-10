package com.example.aniprince;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.PaymentStatus;
import com.example.aniprince.data.model.OrderLine;
import com.example.aniprince.data.model.Product;

/** Fills the list rows used on several screens. */
final class Rows {

    private Rows() {
    }

    /**
     * Product card. Cards sit two to a line: each call fills the open slot of the last line or
     * starts a new one, so callers just keep adding to a vertical list.
     */
    static View product(Activity a, ViewGroup parent, Product p) {
        android.widget.LinearLayout line = openLine(parent);
        View card = LayoutInflater.from(a).inflate(R.layout.item_product, line, false);
        android.widget.LinearLayout.LayoutParams lp = (android.widget.LinearLayout.LayoutParams) card.getLayoutParams();
        int gap = Ui.dp(a, 6);
        boolean first = line.getChildCount() == 0;
        if (first) lp.setMarginEnd(gap); else lp.setMarginStart(gap);
        line.addView(card, lp);
        if (first) {
            // Holds the right-hand slot open so a lone last card keeps half the width.
            View spacer = new View(a);
            spacer.setTag("spacer");
            android.widget.LinearLayout.LayoutParams sp = new android.widget.LinearLayout.LayoutParams(0, 0, 1f);
            sp.setMarginStart(gap);
            line.addView(spacer, sp);
        }
        card.setClipToOutline(true);

        Ui.photo(card, p.getPhotoUrls(), p.getCategory());
        Ui.set(card, R.id.tvName, p.getName());
        String where = (p.getFarmName() == null ? "" : p.getFarmName())
                + (p.getFarmMunicipality() == null ? "" : ", " + p.getFarmMunicipality());
        Ui.set(card, R.id.tvFarm, where);
        Ui.set(card, R.id.tvPrice, Ui.money(p.getPriceCentavos()));
        Ui.set(card, R.id.tvUnit, p.getUnit() == null ? "" : "/ " + p.getUnit().symbol());

        TextView stock = card.findViewById(R.id.tvStock);
        boolean low = p.isInStock() && p.getAvailableHundredths() <= LOW_STOCK_HUNDREDTHS;
        stock.setText(!p.isInStock() ? a.getString(R.string.product_stock_out)
                : a.getString(low ? R.string.product_stock_only : R.string.product_stock_left,
                Ui.qty(p.getAvailableHundredths(), p.getUnit())));
        stock.setTextColor(a.getColor(low ? R.color.gold_ink : R.color.muted));

        TextView badge = card.findViewById(R.id.tvBadge);
        String badgeText = !p.isInStock() ? a.getString(R.string.product_badge_sold_out) : badge(a, p);
        badge.setText(badgeText == null ? "" : badgeText);
        badge.setVisibility(badgeText == null ? View.GONE : View.VISIBLE);
        card.findViewById(R.id.flPhoto).setAlpha(p.isInStock() ? 1f : 0.55f);

        card.setOnClickListener(v -> ProductDetailActivity.open(a, p.getId()));
        return card;
    }

    /** "Only 5 kg left" below this much stock (5 units). */
    private static final long LOW_STOCK_HUNDREDTHS = 500;

    /** The open two-card line at the end of a list, or a new one. */
    private static android.widget.LinearLayout openLine(ViewGroup parent) {
        int n = parent.getChildCount();
        if (n > 0 && parent.getChildAt(n - 1) instanceof android.widget.LinearLayout last
                && "productLine".equals(last.getTag())) {
            View spacer = last.findViewWithTag("spacer");
            if (spacer != null) {
                last.removeView(spacer);
                return last;
            }
        }
        android.widget.LinearLayout line = new android.widget.LinearLayout(parent.getContext());
        line.setTag("productLine");
        line.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        line.setClipChildren(false);
        line.setClipToPadding(false);
        line.setBaselineAligned(false);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(parent.getContext(), 12);
        parent.addView(line, lp);
        return line;
    }

    /** Freshness ("Harvested today") within a week, otherwise savings against the market price. */
    private static String badge(Activity a, Product p) {
        String harvested = p.getHarvestDate();
        if (harvested != null && harvested.length() >= 10) {
            try {
                long days = java.time.temporal.ChronoUnit.DAYS.between(
                        java.time.LocalDate.parse(harvested.substring(0, 10)), java.time.LocalDate.now());
                if (days == 0) return a.getString(R.string.product_badge_today);
                if (days == 1) return a.getString(R.string.product_badge_yesterday);
                if (days > 1 && days <= 3) return a.getString(R.string.product_badge_days, (int) days);
            } catch (java.time.format.DateTimeParseException ignored) {
                // Unknown date format: fall through to the savings badge.
            }
        }
        Long market = p.getMarketPricePerKgCentavos();
        Long grams = p.getPackWeightGrams();
        if (market != null && grams != null && grams > 0 && market > 0) {
            long perKg = Math.round(p.getPriceCentavos() * 1000.0 / grams);
            long pct = Math.round((market - perKg) * 100.0 / market);
            if (pct >= 5) return a.getString(R.string.product_badge_savings, (int) pct);
        }
        return null;
    }

    /** Items shown on an order card before "+ N more". */
    private static final int ORDER_CARD_ITEMS = 3;

    static View order(Activity a, ViewGroup parent, Order o) {
        View row = Ui.inflate(parent, R.layout.item_order);
        OrderStatus st = o.getStatus();
        Ui.set(row, R.id.tvOrderNo, title(a, o));
        Ui.set(row, R.id.tvDate, a.getString(R.string.order_card_placed, Ui.date(o.getPlacedAt()),
                o.getItemCount(), o.getItemCount() == 1 ? "" : "s") + " · " + o.getOrderNo());

        // Status: tinted pill and a matching icon tile.
        int bg = Ui.statusBackground(st);
        int ink = a.getColor(statusInk(st));
        TextView status = row.findViewById(R.id.tvStatus);
        status.setText(Ui.status(a, st));
        status.setBackgroundResource(bg);
        status.setTextColor(ink);
        android.widget.ImageView icon = row.findViewById(R.id.ivStatus);
        icon.setBackgroundResource(bg);
        icon.setImageResource(statusIcon(o));
        icon.setColorFilter(ink);

        // Progress track for orders still moving.
        View track = row.findViewById(R.id.llTrack);
        int step = step(st);
        if (step < 0) {
            track.setVisibility(View.GONE);
        } else {
            android.widget.LinearLayout bars = row.findViewById(R.id.llTrackBars);
            for (int i = 0; i < 4; i++) {
                View seg = new View(a);
                seg.setBackgroundResource(i <= step ? R.drawable.bg_track_on : R.drawable.bg_track_off);
                android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (i > 0) lp.setMarginStart(Ui.dp(a, 4));
                bars.addView(seg, lp);
            }
            Ui.set(row, R.id.tvTrackNote, trackNote(a, o));
        }

        // Items with their own totals.
        android.widget.LinearLayout items = row.findViewById(R.id.llItems);
        int shown = 0;
        int total = 0;
        for (String id : o.getProductIds()) {
            OrderLine l = o.getItems().get(id);
            if (l == null) {
                continue;
            }
            total++;
            if (shown >= ORDER_CARD_ITEMS) {
                continue;
            }
            shown++;
            View line = LayoutInflater.from(a).inflate(R.layout.item_order_line, items, false);
            ((android.widget.ImageView) line.findViewById(R.id.ivLineIcon)).setImageResource(Ui.categoryIcon(l.getCategory()));
            Ui.set(line, R.id.tvLineName, l.getProductName());
            Ui.set(line, R.id.tvLineQty, "× " + Ui.qty(l.getQuantityHundredths(), l.getUnit()));
            Ui.set(line, R.id.tvLineTotal, Ui.money(l.getLineTotalCentavos()));
            items.addView(line);
        }
        if (total > shown) {
            TextView more = new TextView(a);
            more.setText(a.getString(R.string.order_card_more, total - shown));
            more.setTextColor(a.getColor(R.color.muted));
            more.setTextSize(12);
            more.setPadding(Ui.dp(a, 34), Ui.dp(a, 2), 0, Ui.dp(a, 2));
            items.addView(more);
        }

        // Footer: how it reaches the buyer, payment, total.
        TextView party = row.findViewById(R.id.tvParty);
        boolean delivery = o.getFulfillment() == FulfillmentMethod.DELIVERY;
        party.setText(delivery ? a.getString(R.string.order_card_delivery) : a.getString(R.string.order_card_pickup));
        android.graphics.drawable.Drawable d = a.getDrawable(delivery ? R.drawable.ic_truck : R.drawable.ic_store);
        if (d != null) {
            d = d.mutate();
            d.setTint(a.getColor(R.color.leaf));
            int sz = Ui.dp(a, 16);
            d.setBounds(0, 0, sz, sz);
            party.setCompoundDrawablesRelative(d, null, null, null);
        }
        String paid = Ui.paymentStatus(a, o.getPaymentStatus());
        String method = Ui.payment(a, o.getPaymentMethod());
        Ui.set(row, R.id.tvPaid, method.isEmpty() ? paid : method + " · " + paid);
        TextView paidView = row.findViewById(R.id.tvPaid);
        paidView.setTextColor(a.getColor(o.getPaymentStatus() == PaymentStatus.PAID ? R.color.leaf : R.color.muted));
        Ui.set(row, R.id.tvTotal, Ui.money(o.getTotalCentavos()));
        row.setOnClickListener(v -> OrderDetailActivity.open(a, o.getId()));
        return row;
    }

    /** 0 placed, 1 accepted, 2 on the way / ready, 3 completed; -1 for rejected or cancelled. */
    private static int step(OrderStatus s) {
        if (s == null) return 0;
        return switch (s) {
            case PENDING -> 0;
            case ACCEPTED -> 1;
            case OUT_FOR_DELIVERY, READY_FOR_PICKUP -> 2;
            case COMPLETED -> 3;
            case REJECTED, CANCELLED -> -1;
        };
    }

    private static String trackNote(Activity a, Order o) {
        OrderStatus s = o.getStatus();
        if (s == null) return "";
        return switch (s) {
            case PENDING -> a.getString(R.string.order_track_pending);
            case ACCEPTED -> a.getString(R.string.order_track_accepted);
            case OUT_FOR_DELIVERY -> a.getString(R.string.order_track_delivery);
            case READY_FOR_PICKUP -> a.getString(R.string.order_track_pickup);
            case COMPLETED -> a.getString(R.string.order_track_done, Ui.date(o.getCompletedAt()));
            default -> "";
        };
    }

    private static int statusIcon(Order o) {
        OrderStatus s = o.getStatus();
        if (s == null) return R.drawable.ic_schedule;
        return switch (s) {
            case PENDING -> R.drawable.ic_schedule;
            case ACCEPTED -> R.drawable.ic_check;
            case OUT_FOR_DELIVERY -> R.drawable.ic_truck;
            case READY_FOR_PICKUP -> R.drawable.ic_store;
            case COMPLETED -> R.drawable.ic_check;
            case REJECTED, CANCELLED -> R.drawable.ic_close;
        };
    }

    /** Text colour that goes with Ui.statusBackground(). */
    static int statusInk(OrderStatus s) {
        if (s == null) return R.color.gold_ink;
        return switch (s) {
            case PENDING -> R.color.gold_ink;
            case ACCEPTED, OUT_FOR_DELIVERY, READY_FOR_PICKUP -> R.color.info;
            case COMPLETED -> R.color.leaf_dark;
            case REJECTED, CANCELLED -> R.color.danger;
        };
    }

    /** Same as {@link #row(ViewGroup, String, String, String)} with the category icon before the title. */
    static View row(ViewGroup parent, com.example.aniprince.data.model.Category category,
                    String title, String subtitle, String meta) {
        View row = row(parent, title, subtitle, meta);
        Ui.categoryLabel(row.findViewById(R.id.tvRowTitle), category);
        return row;
    }

    static View row(ViewGroup parent, String title, String subtitle, String meta) {
        View row = Ui.inflate(parent, R.layout.item_row);
        Ui.set(row, R.id.tvRowTitle, title);
        TextView sub = row.findViewById(R.id.tvRowSubtitle);
        sub.setText(subtitle == null ? "" : subtitle);
        sub.setVisibility(subtitle == null || subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        Ui.set(row, R.id.tvRowMeta, meta == null ? "" : meta);
        if (insideCard(parent)) {
            // Already inside a card: plain rows split by hairlines, not cards within a card.
            int v = Ui.dp(parent.getContext(), 10);
            int h = Ui.dp(parent.getContext(), 4);
            boolean first = parent.indexOfChild(row) == 0;
            row.setBackgroundResource(first ? 0 : R.drawable.bg_row_divider);
            row.setTag(null);
            row.setPadding(h, v, h, v);
            ViewGroup.LayoutParams lp = row.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams m) {
                m.bottomMargin = 0;
                row.setLayoutParams(m);
            }
        }
        return row;
    }

    /** True when a parent up the tree is a card (cards carry android:tag="card"). */
    private static boolean insideCard(View v) {
        for (View p = v; p != null; p = p.getParent() instanceof View parent ? parent : null) {
            if ("card".equals(p.getTag())) {
                return true;
            }
        }
        return false;
    }

    /**
     * A name people recognize an order by: its first products, e.g. "Tomatoes, Rice + 2 more".
     * The order number stays on a smaller line next to it.
     */
    static String title(android.content.Context c, Order o) {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (String id : o.getProductIds()) {
            OrderLine l = o.getItems().get(id);
            if (l != null && l.getProductName() != null && !names.contains(l.getProductName())) {
                names.add(l.getProductName());
            }
        }
        if (names.isEmpty()) {
            return c.getString(R.string.order_card_number, o.getOrderNo());
        }
        if (names.size() == 1) {
            return names.get(0);
        }
        if (names.size() == 2) {
            return c.getString(R.string.order_title_two, names.get(0), names.get(1));
        }
        return c.getString(R.string.order_title_more, names.get(0), names.get(1), names.size() - 2);
    }

    static String summary(Order o) {
        StringBuilder b = new StringBuilder();
        for (String id : o.getProductIds()) {
            OrderLine l = o.getItems().get(id);
            if (l == null) {
                continue;
            }
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(Qty.format(l.getQuantityHundredths())).append(' ')
                    .append(l.getUnit() == null ? "" : l.getUnit().symbol()).append(' ')
                    .append(l.getProductName());
        }
        return b.toString();
    }
}
