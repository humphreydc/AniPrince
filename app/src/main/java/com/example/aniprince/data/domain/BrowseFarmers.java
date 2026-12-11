package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Product;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The farmers a buyer can pick on Browse to see one farmer's listing. Worked out on the phone from
 * the active products Browse already read (farmer and farm details are copied onto each product),
 * so no extra Firestore read or index is needed.
 */
public final class BrowseFarmers {

    private BrowseFarmers() {
    }

    /** One farmer with products on sale, and how many of their products are in stock. */
    public static final class Farmer {
        public final String id;
        public final String name;
        public final String farmName;
        public final String town;
        public int productCount;

        Farmer(String id, String name, String farmName, String town) {
            this.id = id;
            this.name = name;
            this.farmName = farmName;
            this.town = town;
        }

        /** The farmer's name, or the farm's name when the product has no farmer name. */
        public String displayName() {
            if (name != null && !name.trim().isEmpty()) return name.trim();
            if (farmName != null && !farmName.trim().isEmpty()) return farmName.trim();
            return "";
        }
    }

    /** "Municipality, Province", either part alone, or "" when neither is set. */
    public static String town(Product p) {
        String m = blankToNull(p.getFarmMunicipality());
        String pr = blankToNull(p.getFarmProvince());
        if (m == null) return pr == null ? "" : pr;
        return pr == null ? m : m + ", " + pr;
    }

    /**
     * Every farmer with at least one in-stock product in {@code active}, sorted by name (A to Z,
     * ignoring case), each with their in-stock product count. Products without a farmer id are skipped.
     */
    public static List<Farmer> list(List<Product> active) {
        Map<String, Farmer> byId = new LinkedHashMap<>();
        for (Product p : active) {
            if (p.getFarmerId() == null || !p.isInStock()) continue;
            Farmer f = byId.get(p.getFarmerId());
            if (f == null) {
                f = new Farmer(p.getFarmerId(), p.getFarmerName(), p.getFarmName(), town(p));
                byId.put(f.id, f);
            }
            f.productCount++;
        }
        List<Farmer> farmers = new ArrayList<>(byId.values());
        farmers.sort(Comparator.comparing((Farmer f) -> f.displayName().toLowerCase(Locale.ROOT))
                .thenComparing(f -> f.id));
        return farmers;
    }

    /** The farmer with this id from {@link #list}, or null when they have nothing in stock. */
    public static Farmer find(List<Farmer> farmers, String id) {
        if (id == null) return null;
        for (Farmer f : farmers) {
            if (id.equals(f.id)) return f;
        }
        return null;
    }

    private static String blankToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }
}
