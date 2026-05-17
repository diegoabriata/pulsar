package com.pulsar.signal.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "pulsar.signal")
public class SignalProperties {
    private String marketUrl = "http://pulsar-market:8081";
    private long scheduleMs = 90000;
    private List<String> cryptos  = List.of("BTCUSDT","ETHUSDT","SOLUSDT","BNBUSDT","XRPUSDT",
                                             "DOGEUSDT","ADAUSDT","AVAXUSDT","XAUUSDT");
    private List<String> stocks   = List.of("AAPL","NVDA","MSFT","TSLA","AMZN","META","GOOGL","AMD","NFLX");
    private List<String> indices  = List.of("QQQ","SPY");
    private List<String> forex    = List.of("EUR/USD","GBP/USD","USD/JPY");
}
