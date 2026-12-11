package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * A farmer's public profile for customers: who they are and every product they have listed.
 * Built on the phone from the active products (farmer and farm details are copied onto each
 * product, and farmer accounts themselves are private), so no extra query or index is needed.
 */
public final class FarmerProfile {

    public final String farmerId;
    public final String name;
    public final String farmName;
    public final String town;
    /** In-stock products first, then sold out; each group A to Z. */
    public final List<Product> products;
    public final int onSale;
    public final Set<Category> categories;

    private FarmerProfile(String farmerId, String name, String farmName, String town, List<Product> products,
                          int onSale, Set<Category> categories) {
        this.farmerId = farmerId;
        this.name = name;
        this.farmName = farmName;
        this.town = town;
        this.products = products;
        this.onSale = onSale;
        this.categories = categories;
    }

    /** The profile of {@code farmerId} from the active products, or null when they have none listed. */
    public static FarmerProfile of(List<Product> active, String farmerId) {
        if (farmerId == null) return null;
        List<Product> mine = new ArrayList<>();
        for (Product p : active) {
            if (farmerId.equals(p.getFarmerId())) mine.add(p);
        }
        if (mine.isEmpty()) return null;
        mine.sort(Comparator.comparing((Product p) -> !p.isInStock())
                .thenComparing(Product::getNameLower, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Product::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        int onSale = 0;
        Set<Category> categories = EnumSet.noneOf(Category.class);
        String name = null;
        String farm = null;
        String town = "";
        for (Product p : mine) {
            if (p.isInStock()) onSale++;
            if (p.getCategory() != null) categories.add(p.getCategory());
            if (name == null && notBlank(p.getFarmerName())) name = p.getFarmerName().trim();
            if (farm == null && notBlank(p.getFarmName())) farm = p.getFarmName().trim();
            if (town.isEmpty()) town = town(p);
        }
        return new FarmerProfile(farmerId, name, farm, town, mine, onSale, categories);
    }

    /** The farmer's name, or the farm's name when the products carry no farmer name. */
    public String displayName() {
        return name != null ? name : farmName != null ? farmName : "";
    }

    /** The farm's name when it says something the display name doesn't, else null. */
    public String farmLine() {
        return farmName != null && !farmName.equals(displayName()) ? farmName : null;
    }

    /** "Municipality, Province", either part alone, or "" when neither is set. */
    public static String town(Product p) {
        String m = notBlank(p.getFarmMunicipality()) ? p.getFarmMunicipality().trim() : null;
        String pr = notBlank(p.getFarmProvince()) ? p.getFarmProvince().trim() : null;
        if (m == null) return pr == null ? "" : pr;
        return pr == null ? m : m + ", " + pr;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
