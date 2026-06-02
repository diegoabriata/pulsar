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
import java.util.concurrent.locks.ReentrantLock;

@Service @RequiredArgsConstructor @Slf4j
public class TwelveDataCandleService {

    private final MarketProperties props;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String BASE = "https://api.twelvedata.com";

    // 1 petición cada 8s → 7.5 req/min, por debajo del límite de 8
    private static final long MIN_INTERVAL_MS = 1_000;
    private static final ReentrantLock LOCK = new ReentrantLock(true);
    private static volatile long lastCallMs = 0;

    private void throttle() throws InterruptedException {
        LOCK.lockInterruptibly();
        try {
            long now = System.currentTimeMillis();
            long elapsed = now - lastCallMs;
            if (elapsed < MIN_INTERVAL_MS) {
                Thread.sleep(MIN_INTERVAL_MS - elapsed);
            }
            lastCallMs = System.currentTimeMillis();
        } finally {
            LOCK.unlock();
        }
    }

    private String toTwelveTf(String tf) {
        return switch (tf) {
            case "1m"  -> "1min";
            case "5m"  -> "5min";
            case "15m" -> "15min";
            case "30m" -> "30min";
            case "1h"  -> "1h";
            case "2h"  -> "2h";
            case "4h"  -> "4h";
            case "8h"  -> "8h";
            case "1d"  -> "1day";
            case "1w"  -> "1week";
            default    -> tf;
        };
    }

    @Cacheable(value = "candles", key = "#symbol + ':' + #tf + '_td'", unless = "#result == null")
    public CandleData fetch(String symbol, String tf) {
        try {
            throttle();

            String url = BASE + "/time_series"
                    + "?symbol=" + symbol
                    + "&interval=" + toTwelveTf(tf)
                    + "&outputsize=200"
                    + "&order=ASC"
                    + "&apikey=" + props.getTwelveDataKey();

            HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url))
                    .timeout(Duration.ofSeconds(12)).GET().build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());

            if (resp.statusCode() != 200) {
                log.warn("TwelveData {} {}: HTTP {}", symbol, tf, resp.statusCode());
                return null;
            }

            JsonNode root = MAPPER.readTree(resp.body());
            if (root.has("code") && root.get("code").asInt() != 200) {
                log.warn("TwelveData {} {}: API error {}", symbol, tf, root.path("message").asText());
                return null;
            }

            JsonNode values = root.path("values");
            if (!values.isArray() || values.size() == 0) return null;

            List<Double> open = new ArrayList<>(), high = new ArrayList<>(),
                    low = new ArrayList<>(), close = new ArrayList<>(),
                    vol = new ArrayList<>();
            List<Long> time = new ArrayList<>();

            for (JsonNode v : values) {
                open.add(v.path("open").asDouble());
                high.add(v.path("high").asDouble());
                low.add(v.path("low").asDouble());
                close.add(v.path("close").asDouble());
                double rawVol = v.path("volume").isMissingNode() ? 1.0 : v.path("volume").asDouble();
                vol.add(rawVol == 0 ? 1.0 : rawVol);
                time.add(0L);
            }

            return CandleData.builder()
                    .open(open).high(high).low(low).close(close).volume(vol).time(time).build();

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("TwelveData {} {}: {}", symbol, tf, e.getMessage());
            return null;
        }
    }
}