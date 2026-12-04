package com.example.aniprince.data.model;

/**
 * Every change to a product's stock is logged in stockMovements with one of these. The association
 * writes INTAKE, ADJUST, RETURNED (back to the farmer) and SPOILED on its website; orders write
 * RESERVE, RELEASE, SALE and RETURN_TO_STOCK. The older constants are kept so old logs still load.
 */
public enum MovementType {
    INTAKE,
    RESERVE,
    RELEASE,
    SALE,
    RETURN_TO_STOCK,
    RETURNED,
    SPOILED,
    ADJUST,
    HARVEST_IN,
    RETURN_IN,
    ADJUST_IN,
    ADJUST_OUT,
    SPOILAGE_OUT;

    /** Goods that left the association unsold: given back to the farmer or thrown away. */
    public boolean isUnsold() {
        return this == RETURNED || this == SPOILED || this == SPOILAGE_OUT;
    }
}
