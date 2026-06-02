package com.pulsar.signal.engine;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class IndicatorsTest {

    @Test
    void rsi_above_90_when_all_gains() {
        List<Double> prices = List.of(
            1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0,
            8.0, 9.0, 10.0, 11.0, 12.0, 13.0, 14.0, 15.0
        );
        assertThat(Indicators.rsi(prices, 14)).isGreaterThan(90.0);
    }

    @Test
    void rsi_below_10_when_all_losses() {
        List<Double> prices = List.of(
            15.0, 14.0, 13.0, 12.0, 11.0, 10.0, 9.0,
            8.0,  7.0,  6.0,  5.0,  4.0,  3.0,  2.0, 1.0
        );
        assertThat(Indicators.rsi(prices, 14)).isLessThan(10.0);
    }

    @Test
    void rsi_returns_50_when_insufficient_data() {
        assertThat(Indicators.rsi(List.of(1.0, 2.0), 14)).isEqualTo(50.0);
    }

    @Test
    void macd_returns_three_components() {
        List<Double> prices = new ArrayList<>();
        for (int i = 1; i <= 50; i++) prices.add((double) i);
        double[] result = Indicators.macd(prices, 12, 26, 9);
        assertThat(result).hasSize(3);
    }

    @Test
    void macd_returns_zeros_when_insufficient_data() {
        List<Double> prices = List.of(1.0, 2.0, 3.0);
        double[] result = Indicators.macd(prices, 12, 26, 9);
        assertThat(result).containsExactly(0.0, 0.0, 0.0);
    }

    @Test
    void atr_is_positive_with_valid_data() {
        List<Double> high  = List.of(11.0,12.0,13.0,12.0,14.0,13.0,15.0,14.0,16.0,15.0,17.0,16.0,18.0,17.0,19.0);
        List<Double> low   = List.of(9.0, 10.0,11.0,10.0,12.0,11.0,13.0,12.0,14.0,13.0,15.0,14.0,16.0,15.0,17.0);
        List<Double> close = List.of(10.0,11.0,12.0,11.0,13.0,12.0,14.0,13.0,15.0,14.0,16.0,15.0,17.0,16.0,18.0);
        assertThat(Indicators.atr(high, low, close, 14)).isPositive();
    }

    @Test
    void support_returns_minimum_in_lookback_window() {
        List<Double> lows = List.of(10.0, 8.0, 9.0, 7.0, 11.0, 6.0, 12.0);
        assertThat(Indicators.support(lows, 3)).isEqualTo(6.0);
    }

    @Test
    void resistance_returns_maximum_in_lookback_window() {
        List<Double> highs = List.of(10.0, 8.0, 9.0, 7.0, 11.0, 6.0, 12.0);
        assertThat(Indicators.resistance(highs, 3)).isEqualTo(12.0);
    }
}
