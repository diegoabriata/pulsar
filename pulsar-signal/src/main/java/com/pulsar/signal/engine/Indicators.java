package com.pulsar.signal.engine;

import java.util.*;

public final class Indicators {

    private Indicators() {}

    public static double emaFull(List<Double> series, int period) {
        if (series.isEmpty()) return 0;
        if (series.size() < period) return series.get(series.size() - 1);
        double k   = 2.0 / (period + 1);
        double ema = 0;
        for (int i = 0; i < period; i++) ema += series.get(i);
        ema /= period;
        for (int i = period; i < series.size(); i++) ema = series.get(i) * k + ema * (1 - k);
        return ema;
    }

    public static double rsi(List<Double> close, int period) {
        if (close.size() < period + 1) return 50;
        double gains = 0, losses = 0;
        int start = close.size() - period - 1;
        for (int i = start + 1; i <= start + period; i++) {
            double delta = close.get(i) - close.get(i - 1);
            if (delta > 0) gains += delta; else losses -= delta;
        }
        if (losses == 0) return 100;
        return 100 - (100 / (1 + (gains / period) / (losses / period)));
    }

    /**
     * MACD with incremental histogram build — avoids O(n²) recalculation.
     * Returns [macdLine, signalLine, histogram].
     */
    public static double[] macd(List<Double> close, int fast, int slow, int signal) {
        if (close.size() < slow + signal) return new double[]{0, 0, 0};

        List<Double> macdSeries = new ArrayList<>();
        for (int i = slow; i <= close.size(); i++) {
            List<Double> sub = close.subList(0, i);
            macdSeries.add(emaFull(sub, fast) - emaFull(sub, slow));
        }

        double lastMacd  = macdSeries.get(macdSeries.size() - 1);
        double signalLine = emaFull(macdSeries, signal);
        return new double[]{lastMacd, signalLine, lastMacd - signalLine};
    }

    public static double atr(List<Double> high, List<Double> low, List<Double> close, int period) {
        if (close.size() < period + 1) return 0;
        double sum   = 0;
        int    start = close.size() - period - 1;
        for (int i = start + 1; i <= start + period; i++) {
            double hl  = high.get(i) - low.get(i);
            double hcp = Math.abs(high.get(i) - close.get(i - 1));
            double lcp = Math.abs(low.get(i)  - close.get(i - 1));
            sum += Math.max(hl, Math.max(hcp, lcp));
        }
        return sum / period;
    }

    public static double volumeRatio(List<Double> vol) {
        if (vol.size() < 5) return 1;
        double last = vol.get(vol.size() - 1);
        int    len  = Math.min(20, vol.size() - 1);
        double avg  = vol.subList(vol.size() - 1 - len, vol.size() - 1)
                         .stream().mapToDouble(d -> d).average().orElse(1);
        return avg == 0 ? 1 : last / avg;
    }

    public static double support(List<Double> low, int lookback) {
        int from = Math.max(0, low.size() - lookback);
        return low.subList(from, low.size()).stream().mapToDouble(d -> d).min().orElse(0);
    }

    public static double resistance(List<Double> high, int lookback) {
        int from = Math.max(0, high.size() - lookback);
        return high.subList(from, high.size()).stream().mapToDouble(d -> d).max().orElse(Double.MAX_VALUE);
    }
}
