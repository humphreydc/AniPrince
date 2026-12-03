package com.example.aniprince.data.model;

/**
 * Selling units. Only units that can be weighed allow fractions (2.5 kg is fine, 2.5 sacks is not).
 * Add a constant here to support another unit; Firestore stores the constant name.
 */
public enum Unit {
    KILOGRAM("kg", true),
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
