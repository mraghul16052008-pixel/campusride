package com.campusride.fees;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Validates the original decimal text before any database numeric coercion. */
public final class CanonicalMoney {
    private static final Pattern FORMAT = Pattern.compile("(?:0|[1-9][0-9]{0,16})\\.[0-9]{2}");

    private CanonicalMoney() {}

    public static void requireSupportedCurrency(String currency) {
        if (!"INR".equals(currency)) {
            throw new IllegalArgumentException("Only INR is supported");
        }
    }

    public static BigDecimal parseOptionalNonNegative(String input) {
        if (input == null) return null;
        if (!FORMAT.matcher(input).matches()) throw new IllegalArgumentException("Amount must be canonical decimal text with two fractional digits");
        return new BigDecimal(input);
    }

    public static BigDecimal parsePositive(String input) {
        if (input == null || !FORMAT.matcher(input).matches()) {
            throw new IllegalArgumentException("Amount must be canonical decimal text with two fractional digits");
        }
        BigDecimal value = new BigDecimal(input);
        if (value.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        return value;
    }
}
