package com.pulsar.market.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "pulsar.market")
public class MarketProperties {
    private String twelveDataKey = "demo";
    private String binanceBaseUrl = "https://api.binance.com";
}
