package com.example.aniprince.data.domain;

import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.Unit;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Quantities are stored as whole hundredths of a unit: 250 means 2.50 kg, 300 means 3 sacks.
 * Integers keep the arithmetic exact in Java and let the Firestore security rules check it.
 */
public final class Qty {

    public static final long MAX_HUNDREDTHS = 100_000_000L; // 1,000,000 units

    private Qty() {
    }

    public static BigDecimal toDecimal(long hundredths) {
        return BigDecimal.valueOf(hundredths, 2);
    }

    /** Validates a quantity a person typed (e.g. 2.5) for the unit and returns it in hundredths. */
    public static long require(BigDecimal raw, Unit unit, String field) {
        if (raw == null) {
            throw new AppException(ErrorCode.INVALID_QUANTITY, field + " is required");
        }
        if (raw.signum() <= 0) {
            throw new AppException(ErrorCode.INVALID_QUANTITY, field + " must be greater than zero");
        }
        BigDecimal stripped = raw.stripTrailingZeros();
        if (stripped.scale() > 2) {
            throw new AppException(ErrorCode.INVALID_QUANTITY, field + " can have at most two decimal places");
        }
        long hundredths = raw.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
        if (hundredths > MAX_HUNDREDTHS) {
            throw new AppException(ErrorCode.INVALID_QUANTITY, field + " is too large");
        }
        return requireValid(hundredths, unit, field);
    }

    /** Validates a quantity that is already in hundredths (e.g. read from a cart document). */
    public static long requireValid(long hundredths, Unit unit, String field) {
        if (hundredths <= 0) {
            throw new AppException(ErrorCode.INVALID_QUANTITY, field + " must be greater than zero");
        }
        if (!unit.allowsFraction() && hundredths % 100 != 0) {
            throw new AppException(ErrorCode.INVALID_QUANTITY, field + " must be a whole number of " + unit.symbol());
        }
        return hundredths;
    }

    /** 250 → "2.5", 300 → "3". */
    public static String format(long hundredths) {
        if (hundredths == 0) {
            return "0";
        }
        return toDecimal(hundredths).stripTrailingZeros().toPlainString();
    }
}
