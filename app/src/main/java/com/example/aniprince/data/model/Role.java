package com.example.aniprince.data.model;

/**
 * Account type, stored in users/{uid}.role. Customers sign themselves up in the app; the
 * association creates FARMER, COURIER, STAFF and ADMIN accounts on its website. BUSINESS_BUYER is kept so
 * older accounts still load; new business customers are customers with the "business" label.
 */
public enum Role {
    FARMER,
    CUSTOMER,
    BUSINESS_BUYER,
    STAFF,
    ADMIN,
    /** Delivery rider, created by staff on the website; sees only the deliveries handed to them. */
    COURIER;

    public boolean isBuyer() {
        return this == CUSTOMER || this == BUSINESS_BUYER;
    }

    /** Association staff and admins: in the app they only use the Pickup screen. */
    public boolean isStaff() {
        return this == STAFF || this == ADMIN;
    }

    public boolean isCourier() {
        return this == COURIER;
    }

    /** Reads the custom claim value; returns null when the claim is missing or unknown. */
    public static Role fromClaim(Object claim) {
        if (claim == null) {
            return null;
        }
        for (Role r : values()) {
            if (r.name().equals(claim.toString())) {
                return r;
            }
        }
        return null;
    }
}
