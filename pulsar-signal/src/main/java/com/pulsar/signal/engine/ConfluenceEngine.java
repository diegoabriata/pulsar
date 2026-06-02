package com.pulsar.signal.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsar.signal.config.SignalProperties;
import com.pulsar.signal.model.SignalRow;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ConfluenceEngine {

    private final SignalProperties props;
    private final ObjectMapper     objectMapper;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static final double W_RSI  = 0.20;
    private static final double W_MACD = 0.20;
    private static final double W_EMA  = 0.20;
    private static final double W_VOL  = 0.15;
    private static final double W_MTF  = 0.25;

    public Optional<SignalRow> analyse(String symbol, String market) {
        try {
            JsonNode c15 = fetchCandle(symbol, "15m");
            JsonNode c4h = fetchCandle(symbol, "4h");
            if (c15 == null || c4h == null) return Optional.empty();

            List<Double> close15 = dd(c15, "close");
            List<Double> high15  = dd(c15, "high");
            List<Double> low15   = dd(c15, "low");
            List<Double> vol15   = dd(c15, "volume");
            List<Double> close4h = dd(c4h, "close");

            if (close15.size() < 30 || close4h.size() < 15) return Optional.empty();

            double price     = close15.get(close15.size() - 1);
            double rsi15     = Indicators.rsi(close15, 14);
            double[] macd15  = Indicators.macd(close15, 12, 26, 9);
            double ema20     = Indicators.emaFull(close15, 20);
            double ema50     = Indicators.emaFull(close15, 50);
            double atr15     = Indicators.atr(high15, low15, close15, 14);
            double volR      = Indicators.volumeRatio(vol15);
            double rsi4h     = Indicators.rsi(close4h, 14);
            double[] macd4h  = Indicators.macd(close4h, 12, 26, 9);
            double ema20_4h  = Indicators.emaFull(close4h, 20);
            double ema50_4h  = Indicators.emaFull(close4h, 50);

            double rsiScore  = rsi15 < 35 ? 1.0 : rsi15 > 65 ? -1.0 : rsi15 < 50 ? 0.35 : -0.35;
            double macdScore = macd15[2] > 0 ? 1.0 : -1.0;
            if (atr15 > 0 && Math.abs(macd15[2]) < atr15 * 0.05) macdScore *= 0.4;
            double emaScore  = (atr15 > 0 && Math.abs(ema20 - ema50) < atr15 * 0.3)
                    ? 0.0 : ema20 > ema50 ? 1.0 : -1.0;
            double volScore  = volR > 1.3 ? 1.0 : volR < 0.7 ? -0.2 : 0.4;

            boolean bull4h = ema20_4h >= ema50_4h && rsi4h < 68  && macd4h[2] >= -atr15 * 0.1;
            boolean bear4h = ema20_4h <  ema50_4h && rsi4h > 32  && macd4h[2] <=  atr15 * 0.1;
            double mtfScore = bull4h ? 1.0 : bear4h ? -1.0 : 0.0;

            if (Math.abs(mtfScore) < 0.5) return Optional.empty();

            double raw = rsiScore  * W_RSI
                       + macdScore * W_MACD
                       + emaScore  * W_EMA
                       + volScore  * W_VOL
                       + mtfScore  * W_MTF;

            if (Math.abs(raw) < 0.25) return Optional.empty();

            String bias = raw > 0 ? "LONG" : "SHORT";
            double conf = r(Math.abs(raw) * 100, 1);

            double slDist;
            if ("LONG".equals(bias)) {
                double swing = price - Indicators.support(low15, 20);
                slDist = Math.max(atr15 * 1.2, Math.max(swing, atr15 * 0.8));
            } else {
                double swing = Indicators.resistance(high15, 20) - price;
                slDist = Math.max(atr15 * 1.2, Math.max(swing, atr15 * 0.8));
            }
            slDist = Math.max(slDist, price * 0.002);

            double entry = price;
            double sl    = "LONG".equals(bias) ? entry - slDist : entry + slDist;
            double tp1   = "LONG".equals(bias) ? entry + slDist * 1.5 : entry - slDist * 1.5;
            double tp2   = "LONG".equals(bias) ? entry + slDist * 2.5 : entry - slDist * 2.5;

            double confidence = conf;
            if (volR > 1.5)                                       confidence = Math.min(confidence + 5, 97);
            if (atr15 > 0 && Math.abs(ema20 - ema50) > atr15)    confidence = Math.min(confidence + 4, 97);
            if (rsi15 < 30 || rsi15 > 70)                         confidence = Math.min(confidence + 4, 97);

            int    dp      = decimalPlaces(price);
            String summary = buildSummary(bias, rsi15, macd15, ema20, ema50,
                                          volR, rsi4h, ema20_4h, ema50_4h);

            return Optional.of(SignalRow.builder()
                    .asset(symbol).market(market).timeframe("15m").bias(bias)
                    .entryPrice(r(entry, dp)).stopLoss(r(sl, dp))
                    .takeProfit1(r(tp1, dp)).takeProfit2(r(tp2, dp))
                    .riskReward(r(2.5, 2))
                    .confidence(r(confidence, 1)).confluence(conf)
                    .rsi(r(rsi15, 1)).macdHist(r(macd15[2], 6))
                    .ema20(r(ema20, dp)).ema50(r(ema50, dp))
                    .atr(r(atr15, dp)).volumeRatio(r(volR, 2))
                    .summary(summary).generatedAt(Instant.now())
                    .build());

        } catch (Exception e) {
            log.warn("Engine error {}: {}", symbol, e.getMessage());
            return Optional.empty();
        }
    }

    private JsonNode fetchCandle(String symbol, String tf) {
        try {
            String encoded = URLEncoder.encode(symbol, StandardCharsets.UTF_8);
            String url     = props.getMarketUrl()
                    + "/api/market/candle?symbol=" + encoded + "&tf=" + tf;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(90))   // ← único cambio
                    .GET()
                    .build();

            HttpResponse<String> resp =
                    HTTP.send(request, HttpResponse.BodyHandlers.ofString());

            if (resp.statusCode() != 200) return null;

            JsonNode n = objectMapper.readTree(resp.body());
            return (n.has("close") && !n.path("close").isEmpty()) ? n : null;

        } catch (Exception e) {
            log.debug("fetchCandle {}/{}: {}", symbol, tf, e.getMessage());
            return null;
        }
    }

    private List<Double> dd(JsonNode n, String f) {
        List<Double> l = new ArrayList<>();
        JsonNode field = n.path(f);
        if (field.isArray() && field.size() == 2 && field.get(0).isTextual()) {
            field = field.get(1);
        }
        field.forEach(x -> l.add(x.asDouble()));
        return l;
    }

    private int decimalPlaces(double price) {
        if (price >= 100)  return 2;
        if (price >= 10)   return 3;
        if (price >= 1)    return 4;
        if (price >= 0.1)  return 5;
        if (price >= 0.01) return 6;
        return 8;
    }

    private String buildSummary(String bias, double rsi, double[] macd,
                                 double ema20, double ema50, double volR,
                                 double rsi4h, double e20_4h, double e50_4h) {
        List<String> p = new ArrayList<>();
        if ("LONG".equals(bias)) {
            if (rsi < 40)        p.add("RSI oversold("    + r(rsi,  1) + ")");
            if (macd[2] > 0)     p.add("MACD bullish");
            if (ema20 > ema50)   p.add("EMA20>EMA50");
            if (e20_4h > e50_4h) p.add("4H uptrend");
        } else {
            if (rsi > 60)        p.add("RSI overbought("  + r(rsi,  1) + ")");
            if (macd[2] < 0)     p.add("MACD bearish");
            if (ema20 < ema50)   p.add("EMA20<EMA50");
            if (e20_4h < e50_4h) p.add("4H downtrend");
        }
        if (volR > 1.3) p.add("vol x" + r(volR, 1));
        if (p.isEmpty()) p.add(bias + " confluence");
        return String.join(" · ", p);
    }

    private double r(double v, int dp) {
        double f = Math.pow(10, dp);
        return Math.round(v * f) / f;
    }
}
