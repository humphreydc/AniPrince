package com.example.aniprince.data.error;

/** Business error codes. The HTTP-style status is kept for logging and for mapping to messages. */
public enum ErrorCode {
    VALIDATION(400),
    INVALID_QUANTITY(400),
    UNAUTHENTICATED(401),
    FORBIDDEN(403),
    NOT_FOUND(404),
    ALREADY_REGISTERED(409),
    INSUFFICIENT_STOCK(409),
    PRODUCT_UNAVAILABLE(409),
    INVALID_TRANSITION(409),
    EMPTY_CART(409),
    STOCK_INCONSISTENT(409),
    PAYMENT_STATE(409);

    private final int httpStatus;

    ErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }
}
