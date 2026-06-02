package com.pulsar.signal.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "pulsar.signal")
public class SignalProperties {
    private String marketUrl;
    private long scheduleMs;
    private List<String> cryptos;
    private List<String> stocks;
    private List<String> indices;
    private List<String> forex;
}
