package com.example.aniprince.data.model;

/**
 * Selling units. Listings sell whole units only (a pack, a sack, a kilogram); what one unit holds is
 * in the product's packContents. Add a constant here (and in firestore.rules) to support another
 * unit; Firestore stores the constant name.
 */
public enum Unit {
    PACK("pack", false),
    KILOGRAM("kg", false),
    SACK("sack", false),
    BUNDLE("bundle", false),
    PIECE("pc", false),
    TRAY("tray", false),
    CRATE("crate", false),
    DOZEN("dozen", false);

    private final String symbol;
    private final boolean allowsFraction;

    Unit(String symbol, boolean allowsFraction) {
        this.symbol = symbol;
        this.allowsFraction = allowsFraction;
    }

    public String symbol() {
        return symbol;
    }

    public boolean allowsFraction() {
        return allowsFraction;
    }
}
