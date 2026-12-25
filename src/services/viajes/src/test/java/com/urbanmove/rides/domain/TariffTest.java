package com.urbanmove.rides.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TariffTest {

    private static final Tariff TARIFF = new Tariff(new Money(new BigDecimal("0.20"), "EUR"));

    @ParameterizedTest(name = "{0} s cuestan {1} EUR")
    @CsvSource({"0, 0.00", "1, 0.20", "60, 0.20", "61, 0.40", "720, 2.40", "3600, 12.00"})
    void chargesEachStartedMinute(long seconds, String expected) {
        assertThat(TARIFF.costOf(Duration.ofSeconds(seconds)))
                .isEqualTo(new Money(new BigDecimal(expected), "EUR"));
    }

    @Test
    void rejectsANegativeDuration() {
        assertThatThrownBy(() -> TARIFF.costOf(Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void moneyHasTwoDecimalsAndAnIsoCurrency() {
        assertThat(new Money(new BigDecimal("2.4"), "EUR").amount()).isEqualByComparingTo("2.40")
                .hasToString("2.40");
        assertThatThrownBy(() -> new Money(new BigDecimal("-0.01"), "EUR"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Money(BigDecimal.ONE, "eur")).isInstanceOf(IllegalArgumentException.class);
    }
}
