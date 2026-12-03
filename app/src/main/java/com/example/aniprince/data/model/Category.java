package com.example.aniprince.data.model;

/** The four categories allowed by the brief. */
public enum Category {
    VEGETABLES("Vegetables"),
    FRUITS("Fruits"),
    GRAINS("Grains"),
    ROOT_CROPS("Root Crops");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
