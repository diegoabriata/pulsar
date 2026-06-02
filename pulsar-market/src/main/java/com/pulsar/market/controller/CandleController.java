package com.pulsar.market.controller;

import com.pulsar.market.dto.CandleData;
import com.pulsar.market.service.BinanceCandleService;
import com.pulsar.market.service.TwelveDataCandleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/market")
@RequiredArgsConstructor
public class CandleController {

    private final BinanceCandleService binance;
    private final TwelveDataCandleService twelveData;

    @GetMapping("/candle")
    public ResponseEntity<CandleData> candle(
            @RequestParam String symbol,
            @RequestParam String tf) {

        if (symbol.endsWith("USDT") || symbol.equals("XAUUSDT")) {
            CandleData data = binance.fetch(symbol, tf);
            if (data != null) return ResponseEntity.ok(data);
        }

        CandleData data = twelveData.fetch(symbol, tf);
        if (data != null) return ResponseEntity.ok(data);

        return ResponseEntity.noContent().build();
    }
}