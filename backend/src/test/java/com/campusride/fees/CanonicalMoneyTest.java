package com.campusride.fees;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CanonicalMoneyTest {
    @Test void acceptsExactPositiveAmountsWithoutRounding() {
        assertThat(CanonicalMoney.parsePositive("0.01")).isEqualTo(new BigDecimal("0.01"));
        assertThat(CanonicalMoney.parsePositive("99999999999999999.99")).isEqualTo(new BigDecimal("99999999999999999.99"));
        assertThat(CanonicalMoney.parsePositive("1250.00").scale()).isEqualTo(2);
    }

    @Test void optionalValuesAllowZeroWithoutInventingMissingAmounts() {
        assertThat(CanonicalMoney.parseOptionalNonNegative(null)).isNull();
        assertThat(CanonicalMoney.parseOptionalNonNegative("0.00")).isEqualTo(new BigDecimal("0.00"));
        for (String invalid : new String[] {"-1.00", "1.005", "NaN", "100000000000000000.00"})
            assertThatThrownBy(() -> CanonicalMoney.parseOptionalNonNegative(invalid)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void acceptsOnlyTheApprovedCurrency() {
        CanonicalMoney.requireSupportedCurrency("INR");
        for (String currency : new String[] {null, "", "inr", "USD", " INR"}) {
            assertThatThrownBy(() -> CanonicalMoney.requireSupportedCurrency(currency))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test void rejectsNoncanonicalOrInvalidOriginalValues() {
        for (String input : new String[] {null, "", "0.00", "-1.00", "+1.00", "1.005", "10.999", "1.000", "1", "1.0", "01.00", " 1.00", "1.00 ", "1e2", "NaN", "Infinity", "100000000000000000.00", "١.٠٠"}) {
            assertThatThrownBy(() -> CanonicalMoney.parsePositive(input))
                .as("invalid input %s", input).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
