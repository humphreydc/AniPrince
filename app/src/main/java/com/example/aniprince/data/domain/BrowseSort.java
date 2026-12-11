package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.Unit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The orders Browse can show products in, plus the filtering, sorting and paging Browse does on
 * the phone. Firestore is only asked for active products (one equality filter, so no composite
 * index is needed); everything else happens here over that list, which keeps every page part of
 * one consistently sorted list.
 */
public enum BrowseSort {
    NAME("Name (A-Z)"),
    PRICE_LOW("Price: Low to High"),
    PRICE_HIGH("Price: High to Low"),
    NEWEST("Newest First");

    public static final int DEFAULT_PAGE = 20;
    public static final int MAX_PAGE = 50;

    private final String label;

    BrowseSort(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Null means the default, name order. */
    public static BrowseSort orDefault(BrowseSort sort) {
        return sort == null ? NAME : sort;
    }

    /** Page size actually used: the default for zero or less, never more than {@link #MAX_PAGE}. */
    public static int pageSize(int requested) {
        return requested <= 0 ? DEFAULT_PAGE : Math.min(requested, MAX_PAGE);
    }

    /** This order, with the product id as a final tiebreaker so pages never shuffle. */
    public Comparator<Product> comparator() {
        Comparator<Product> primary;
        switch (this) {
            case PRICE_LOW:
                primary = Comparator.comparingLong(Product::getPriceCentavos);
                break;
            case PRICE_HIGH:
                primary = Comparator.comparingLong(Product::getPriceCentavos).reversed();
                break;
            case NEWEST:
                primary = Comparator.comparing(Product::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
                break;
            default:
                primary = Comparator.comparing(Product::getNameLower, Comparator.nullsLast(Comparator.naturalOrder()));
        }
        return primary.thenComparing(Product::getId, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    /**
     * One page of Browse results from the active products: keeps those matching the filters
     * (a null filter matches everything), sorts them, and returns up to {@code limit} products
     * after the product with id {@code after} (from the start when {@code after} is null). If that
     * product is no longer in the list, returns an empty page.
     */
    public static List<Product> page(List<Product> active, Category category, Unit unit, boolean inStockOnly,
                                     String searchToken, BrowseSort sort, String after, int limit) {
        List<Product> matching = filter(active, category, unit, inStockOnly, searchToken, sort);
        int start = 0;
        if (after != null && !after.isEmpty()) {
            start = -1;
            for (int i = 0; i < matching.size(); i++) {
                if (after.equals(matching.get(i).getId())) {
                    start = i + 1;
                    break;
                }
            }
            if (start < 0) {
                return new ArrayList<>();
            }
        }
        int end = Math.min(matching.size(), start + pageSize(limit));
        return new ArrayList<>(matching.subList(start, end));
    }

    /**
     * Every active product matching the filters (a null filter matches everything), sorted. Browse
     * shows this whole list, a screenful at a time.
     */
    public static List<Product> filter(List<Product> active, Category category, Unit unit, boolean inStockOnly,
                                       String searchToken, BrowseSort sort) {
        return filter(active, null, category, unit, inStockOnly, searchToken, sort);
    }

    /** Same as above, kept to one farmer's products when {@code farmerId} is not null. */
    public static List<Product> filter(List<Product> active, String farmerId, Category category, Unit unit,
                                       boolean inStockOnly, String searchToken, BrowseSort sort) {
        List<Product> matching = new ArrayList<>();
        for (Product p : active) {
            if (farmerId != null && !farmerId.equals(p.getFarmerId())) continue;
            if (category != null && p.getCategory() != category) continue;
            if (unit != null && p.getUnit() != unit) continue;
            if (inStockOnly && !p.isInStock()) continue;
            if (searchToken != null && (p.getSearchKeywords() == null || !p.getSearchKeywords().contains(searchToken))) {
                continue;
            }
            matching.add(p);
        }
        matching.sort(orDefault(sort).comparator());
        return matching;
    }
}
