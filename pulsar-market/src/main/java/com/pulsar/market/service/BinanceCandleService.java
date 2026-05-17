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
 * Fetches OHLCV candles from Binance for all USDT pairs (crypto + XAUUSDT).
 * Rate-limit free for public endpoints.
 */
@Service @RequiredArgsConstructor @Slf4j
public class BinanceCandleService {

    private final MarketProperties props;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient   HTTP   = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    /**
     * Maps internal TF names to Binance interval strings.
     * 4h → "4h", 15m → "15m", 1h → "1h", 5m → "5m"
     */
    private String toBinanceTf(String tf) {
        return switch (tf) {
            case "5m"  -> "5m";
            case "15m" -> "15m";
            case "1h"  -> "1h";
            case "4h"  -> "4h";
            default    -> tf;
        };
    }

    @Cacheable(value = "candles", key = "#symbol + #tf")
    public Optional<CandleData> fetch(String symbol, String tf) {
        try {
            String interval = toBinanceTf(tf);
            // 200 candles is enough for EMA50 + MACD(26+9) + buffer
            String url = props.getBinanceBaseUrl()
                    + "/api/v3/klines?symbol=" + symbol
                    + "&interval=" + interval + "&limit=200";

            HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url))
                    .timeout(Duration.ofSeconds(10)).GET().build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());

            if (resp.statusCode() != 200) {
                log.warn("Binance {} {}: HTTP {}", symbol, tf, resp.statusCode());
                return Optional.empty();
            }

            JsonNode arr = MAPPER.readTree(resp.body());
            if (!arr.isArray() || arr.size() == 0) return Optional.empty();

            List<Double> open = new ArrayList<>(), high = new ArrayList<>(),
                         low  = new ArrayList<>(), close = new ArrayList<>(),
                         vol  = new ArrayList<>();
            List<Long>   time = new ArrayList<>();

            for (JsonNode k : arr) {
                time .add(k.get(0).asLong());
                open .add(k.get(1).asDouble());
                high .add(k.get(2).asDouble());
                low  .add(k.get(3).asDouble());
                close.add(k.get(4).asDouble());
                vol  .add(k.get(5).asDouble());
            }

            return Optional.of(CandleData.builder()
                    .open(open).high(high).low(low).close(close).volume(vol).time(time).build());

        } catch (Exception e) {
            log.warn("Binance {} {}: {}", symbol, tf, e.getMessage());
            return Optional.empty();
        }
    }
}
