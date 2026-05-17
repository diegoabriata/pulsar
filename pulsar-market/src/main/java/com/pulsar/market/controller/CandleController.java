package com.pulsar.market.controller;

import com.pulsar.market.dto.CandleData;
import com.pulsar.market.service.BinanceCandleService;
import com.pulsar.market.service.TwelveDataCandleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Optional;

/**
 * GET /api/market/candle?symbol=BTCUSDT&tf=15m
 *
 * Routing logic:
 *   – Symbol ends with "USDT" → Binance  (all crypto pairs + XAUUSDT)
 *   – Everything else         → Twelve Data (stocks, indices, forex)
 *
 * This means:
 *   BTCUSDT, ETHUSDT, XAUUSDT … → Binance
 *   AAPL, NVDA, QQQ, SPY, EUR/USD … → Twelve Data
 */
@RestController
@RequestMapping("/api/market")
@RequiredArgsConstructor @Slf4j
public class CandleController {

    private final BinanceCandleService    binance;
    private final TwelveDataCandleService twelveData;

    @GetMapping("/candle")
    public ResponseEntity<CandleData> candle(
            @RequestParam String symbol,
            @RequestParam(defaultValue = "15m") String tf) {

        Optional<CandleData> result = isBinanceSymbol(symbol)
                ? binance.fetch(symbol, tf)
                : twelveData.fetch(symbol, tf);

        return result.map(ResponseEntity::ok)
                     .orElse(ResponseEntity.noContent().build());
    }

    /** Crypto pairs traded on Binance end with USDT (or BTC/ETH/BNB, but we only use USDT) */
    private boolean isBinanceSymbol(String symbol) {
        return symbol != null && symbol.toUpperCase().endsWith("USDT");
    }
}
