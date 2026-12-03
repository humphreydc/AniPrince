package com.example.aniprince.data.domain;

import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;

/**
 * Stock of one product in hundredths of its unit. {@code available} can still be ordered;
 * {@code reserved} is held by PENDING orders. Every method returns a new value.
 *
 * <pre>
 *  place order       available − q   reserved + q
 *  farmer accepts                    reserved − q   (sold)
 *  reject / cancel   available + q   reserved − q   (while PENDING)
 *  cancel later      available + q                  (after acceptance: goods return to the farm)
 *  harvest posted    available + q
 * </pre>
 */
public record StockLevel(long available, long reserved) {

    public StockLevel {
        if (available < 0 || reserved < 0) {
            throw new AppException(ErrorCode.STOCK_INCONSISTENT, "Stock cannot be negative");
        }
    }

    public StockLevel reserve(long qty, String productName) {
        if (qty > available) {
            throw new AppException(ErrorCode.INSUFFICIENT_STOCK,
                    "Only " + Qty.format(available) + " left of " + productName);
        }
        return new StockLevel(available - qty, reserved + qty);
    }

    public StockLevel release(long qty) {
        requireReserved(qty);
        return new StockLevel(available + qty, reserved - qty);
    }

    public StockLevel commitSale(long qty) {
        requireReserved(qty);
        return new StockLevel(available, reserved - qty);
    }

    public StockLevel restock(long qty) {
        return new StockLevel(Math.addExact(available, qty), reserved);
    }

    public StockLevel remove(long qty, String productName) {
        if (qty > available) {
            throw new AppException(ErrorCode.INSUFFICIENT_STOCK, "Cannot remove " + Qty.format(qty)
                    + "; only " + Qty.format(available) + " of " + productName + " is unreserved");
        }
        return new StockLevel(available - qty, reserved);
    }

    public boolean inStock() {
        return available > 0;
    }

    private void requireReserved(long qty) {
        if (qty > reserved) {
            throw new AppException(ErrorCode.STOCK_INCONSISTENT,
                    "Reserved stock is lower than the order quantity; check the inventory log");
        }
    }
}
