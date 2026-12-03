package com.example.aniprince.data.model;

/** Every change to a product's stock is logged with one of these. */
public enum MovementType {
    HARVEST_IN,
    RESERVE,
    RELEASE,
    SALE,
    RETURN_IN,
    ADJUST_IN,
    ADJUST_OUT,
    SPOILAGE_OUT;

    /** Types a farmer may post by hand; the rest are written by the order service. */
    public boolean isManualAdjustment() {
        return this == ADJUST_IN || this == ADJUST_OUT || this == SPOILAGE_OUT;
    }
}
