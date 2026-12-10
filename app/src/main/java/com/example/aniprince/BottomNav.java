package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.aniprince.data.model.Role;

/**
 * The bottom bar on every main screen. Farmers: Dashboard, Products, Sales, Profile.
 * Customers and business buyers: Home, Orders, Cart, Donate, Profile. Couriers: Deliveries, Profile.
 */
final class BottomNav {

    enum Tab { HOME, PRODUCTS, SALES, ORDERS, CART, DONATE, PROFILE, DELIVERIES }

    private record Item(Tab tab, int label, int icon, Class<? extends Activity> screen) {
    }

    private static final int[] TABS = {R.id.navTab1, R.id.navTab2, R.id.navTab3, R.id.navTab4, R.id.navTab5};
    private static final int[] ICONS = {R.id.navIcon1, R.id.navIcon2, R.id.navIcon3, R.id.navIcon4, R.id.navIcon5};
    private static final int[] LABELS = {R.id.navLabel1, R.id.navLabel2, R.id.navLabel3, R.id.navLabel4, R.id.navLabel5};

    private BottomNav() {
    }

    static void setup(Activity activity, Role role, Tab current) {
        View bar = activity.findViewById(R.id.bottomNav);
        if (bar == null) {
            return;
        }
        if (bar.getVisibility() != View.VISIBLE) {
            bar.setVisibility(View.VISIBLE);   // hidden by default where a layout is shared (activity_list)
            androidx.core.view.ViewCompat.requestApplyInsets(activity.findViewById(R.id.main));
        }
        Item[] items = role == Role.COURIER
                ? new Item[]{
                        new Item(Tab.DELIVERIES, R.string.nav_deliveries, R.drawable.ic_truck, CourierActivity.class),
                        new Item(Tab.PROFILE, R.string.nav_profile, R.drawable.ic_person, ProfileActivity.class)}
                : role == Role.FARMER
                ? new Item[]{
                        new Item(Tab.HOME, R.string.nav_dashboard, R.drawable.ic_dashboard, FarmerHomeActivity.class),
                        new Item(Tab.PRODUCTS, R.string.nav_products, R.drawable.ic_store, MyProductsActivity.class),
                        new Item(Tab.SALES, R.string.nav_sales, R.drawable.ic_list, SalesReportActivity.class),
                        new Item(Tab.PROFILE, R.string.nav_profile, R.drawable.ic_person, ProfileActivity.class)}
                : new Item[]{
                        new Item(Tab.HOME, R.string.nav_home, R.drawable.ic_home, BuyerHomeActivity.class),
                        new Item(Tab.ORDERS, R.string.nav_orders, R.drawable.ic_list, OrdersActivity.class),
                        new Item(Tab.CART, R.string.nav_cart, R.drawable.ic_cart, CartActivity.class),
                        new Item(Tab.DONATE, R.string.nav_donate, R.drawable.ic_favorite, DonateActivity.class),
                        new Item(Tab.PROFILE, R.string.nav_profile, R.drawable.ic_person, ProfileActivity.class)};
        int active = ContextCompat.getColor(activity, R.color.leaf);
        int inactive = ContextCompat.getColor(activity, R.color.nav_inactive);
        for (int i = items.length; i < TABS.length; i++) {
            activity.findViewById(TABS[i]).setVisibility(View.GONE);   // farmers have four tabs
        }
        for (int i = 0; i < items.length; i++) {
            activity.findViewById(TABS[i]).setVisibility(View.VISIBLE);
            Item item = items[i];
            boolean selected = item.tab() == current;
            ImageView icon = activity.findViewById(ICONS[i]);
            TextView label = activity.findViewById(LABELS[i]);
            icon.setImageResource(item.icon());
            icon.setColorFilter(selected ? active : inactive);
            icon.setBackgroundResource(selected ? R.drawable.bg_nav_indicator : 0);
            label.setText(item.label());
            label.setTextColor(selected ? active : inactive);
            Ui.weight(label, selected);
            View tab = activity.findViewById(TABS[i]);
            tab.setOnClickListener(v -> {
                if (!selected) {
                    Intent intent = new Intent(activity, item.screen());
                    intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                    activity.startActivity(intent);
                    Transitions.fade(activity);
                }
            });
        }
    }
}
