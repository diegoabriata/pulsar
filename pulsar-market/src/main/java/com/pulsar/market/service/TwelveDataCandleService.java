package com.pulsar.market.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsar.market.config.MarketProperties;
import com.pulsar.market.dto.CandleData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/**
 * Fetches OHLCV candles from Twelve Data API.
 *
 * Covers: US Stocks (AAPL, NVDA…), Indices (QQQ/SPY),
 *         Forex (EUR/USD, GBP/USD…), Commodities (XAU/USD as TwelveData symbol).
 *
 * Free tier: 800 credits/day, 8 credits/min.
 * One /time_series call = 1 credit.
 * Pulsar with ~20 symbols × 2 TFs = 40 credits/cycle (90s) = well within free tier.
 *
 * Get your free API key at: https://twelvedata.com/pricing
 */
@Service @RequiredArgsConstructor @Slf4j
public class TwelveDataCandleService {

    private final MarketProperties props;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient   HTTP   = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String BASE = "https://api.twelvedata.com";

    /**
     * Maps internal TF → Twelve Data interval names.
     * 4h → "4h", 15m → "15min", 1h → "1h", 5m → "5min"
     */
    private String toTwelveTf(String tf) {
        return switch (tf) {
            case "5m"  -> "5min";
            case "15m" -> "15min";
            case "1h"  -> "1h";
            case "4h"  -> "4h";
            default    -> tf;
        };
    }

    @Cacheable(value = "candles", key = "#symbol + #tf + '_td'")
    public Optional<CandleData> fetch(String symbol, String tf) {
        try {
            String interval = toTwelveTf(tf);
            String url = BASE + "/time_series"
                    + "?symbol=" + symbol
                    + "&interval=" + interval
                    + "&outputsize=200"
                    + "&order=ASC"
                    + "&apikey=" + props.getTwelveDataKey();

            HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url))
                    .timeout(Duration.ofSeconds(12)).GET().build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());

            if (resp.statusCode() != 200) {
                log.warn("TwelveData {} {}: HTTP {}", symbol, tf, resp.statusCode());
                return Optional.empty();
            }

            JsonNode root = MAPPER.readTree(resp.body());

            // API returns {"code":400,"message":"..."} on bad symbol or expired key
            if (root.has("code") && root.get("code").asInt() != 200) {
                log.warn("TwelveData {} {}: {}", symbol, tf, root.path("message").asText());
                return Optional.empty();
            }

            JsonNode values = root.path("values");
            if (!values.isArray() || values.size() == 0) return Optional.empty();

            List<Double> open = new ArrayList<>(), high = new ArrayList<>(),
                         low  = new ArrayList<>(), close = new ArrayList<>(),
                         vol  = new ArrayList<>();
            List<Long>   time = new ArrayList<>();

            for (JsonNode v : values) {
                open .add(v.path("open") .asDouble());
                high .add(v.path("high") .asDouble());
                low  .add(v.path("low")  .asDouble());
                close.add(v.path("close").asDouble());
                // Forex & indices have no volume — default 1.0 so volumeRatio = 1
                double rawVol = v.path("volume").isMissingNode() ? 1.0 : v.path("volume").asDouble();
                vol  .add(rawVol == 0 ? 1.0 : rawVol);
                time .add(0L); // datetime string — not needed by engine
            }

            return Optional.of(CandleData.builder()
                    .open(open).high(high).low(low).close(close).volume(vol).time(time).build());

        } catch (Exception e) {
            log.warn("TwelveData {} {}: {}", symbol, tf, e.getMessage());
            return Optional.empty();
        }
    }
}
