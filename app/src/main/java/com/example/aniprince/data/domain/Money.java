package com.example.aniprince.data.domain;

import com.example.aniprince.data.error.AppException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;

/** Money is stored as whole centavos (long) so totals add up exactly. */
public final class Money {

    private static final BigDecimal MAX_PESOS = new BigDecimal("10000000");

    private Money() {
    }

    /** Converts a peso amount typed by a person (e.g. 45.50) to centavos, rejecting bad values. */
    public static long toCentavos(BigDecimal pesos, String field) {
        if (pesos == null) {
            throw AppException.invalid(field + " is required");
        }
        if (pesos.signum() <= 0) {
            throw AppException.invalid(field + " must be greater than zero");
        }
        if (pesos.compareTo(MAX_PESOS) > 0) {
            throw AppException.invalid(field + " is too large");
        }
        if (pesos.stripTrailingZeros().scale() > 2) {
            throw AppException.invalid(field + " can have at most two decimal places");
        }
        return pesos.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
    }

    /**
     * unit price × quantity, rounded half-up to the centavo, in integers only:
     * (price × hundredths + 50) / 100. The security rules check the same formula.
     */
    public static long lineTotal(long unitPriceCentavos, long quantityHundredths) {
        return Math.floorDiv(Math.addExact(Math.multiplyExact(unitPriceCentavos, quantityHundredths), 50), 100);
    }

    public static String format(long centavos) {
        return "₱" + new DecimalFormat("#,##0.00").format(BigDecimal.valueOf(centavos, 2));
    }
}
