package com.example.aniprince;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.example.aniprince.data.domain.Qty;
import com.example.aniprince.data.model.Order;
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

    static View order(Activity a, ViewGroup parent, Order o) {
        View row = Ui.inflate(parent, R.layout.item_order);
        Ui.set(row, R.id.tvOrderNo, o.getOrderNo());
        Ui.set(row, R.id.tvParty, o.getFarmName() != null ? o.getFarmName()
                : (o.getFulfillment() == null ? "" : Ui.fulfillment(o.getFulfillment())
                + (o.getOrderReceiptNo() == null ? "" : " · " + o.getOrderReceiptNo())));
        Ui.set(row, R.id.tvItems, summary(o));
        Ui.set(row, R.id.tvDate, Ui.date(o.getPlacedAt()));
        Ui.set(row, R.id.tvTotal, Ui.money(o.getTotalCentavos()));
        TextView status = row.findViewById(R.id.tvStatus);
        status.setText(Ui.status(o.getStatus()));
        status.setBackgroundResource(Ui.statusBackground(o.getStatus()));
        row.setOnClickListener(v -> OrderDetailActivity.open(a, o.getId()));
        return row;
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
            row.setElevation(0);
            row.setPadding(h, v, h, v);
            ViewGroup.LayoutParams lp = row.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams m) {
                m.bottomMargin = 0;
                row.setLayoutParams(m);
            }
        }
        return row;
    }

    /** True when a parent up the tree is a lifted card (cards are the only raised views on a page). */
    private static boolean insideCard(View v) {
        for (View p = v; p != null; p = p.getParent() instanceof View parent ? parent : null) {
            if (p.getElevation() > 0) {
                return true;
            }
        }
        return false;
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
