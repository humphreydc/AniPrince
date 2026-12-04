package com.example.aniprince.data.domain;

/**
 * The orders Browse can show products in. Each maps to one Firestore field and direction, so the
 * sort happens in the query and cursor paging (startAfter) stays correct across pages.
 * Firestore adds the document id as a final tiebreaker, so products with equal prices or names
 * keep a stable order between pages.
 */
public enum BrowseSort {
    NAME("Name (A-Z)", "nameLower", false),
    PRICE_LOW("Price: Low to High", "priceCentavos", false),
    PRICE_HIGH("Price: High to Low", "priceCentavos", true),
    NEWEST("Newest First", "createdAt", true);

    public static final int DEFAULT_PAGE = 20;
    public static final int MAX_PAGE = 50;

    private final String label;
    private final String field;
    private final boolean descending;

    BrowseSort(String label, String field, boolean descending) {
        this.label = label;
        this.field = field;
        this.descending = descending;
    }

    public String label() {
        return label;
    }

    /** The product field the query orders by. */
    public String field() {
        return field;
    }

    public boolean descending() {
        return descending;
    }

    /** Null means the default, name order. */
    public static BrowseSort orDefault(BrowseSort sort) {
        return sort == null ? NAME : sort;
    }

    /** Page size actually used: the default for zero or less, never more than {@link #MAX_PAGE}. */
    public static int pageSize(int requested) {
        return requested <= 0 ? DEFAULT_PAGE : Math.min(requested, MAX_PAGE);
    }
}
