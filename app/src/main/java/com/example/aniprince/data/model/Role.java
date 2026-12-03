package com.example.aniprince.data.model;

/** Account type, stored in the users document and in the Firebase Auth custom claim "role". */
public enum Role {
    FARMER,
    CUSTOMER,
    BUSINESS_BUYER;

    public boolean isBuyer() {
        return this == CUSTOMER || this == BUSINESS_BUYER;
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
