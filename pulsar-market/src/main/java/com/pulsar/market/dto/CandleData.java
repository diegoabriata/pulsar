package com.pulsar.market.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * OHLCV candle payload.
 *
 * Implements Serializable (JDK fallback) AND carries Jackson annotations
 * so that both JdkSerializer and GenericJackson2JsonRedisSerializer work
 * without throwing "DefaultSerializer requires a Serializable payload".
 *
 * @NoArgsConstructor  required by Jackson for deserialization.
 * @AllArgsConstructor required by @Builder.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class CandleData implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private List<Double> open;
    private List<Double> high;
    private List<Double> low;
    private List<Double> close;
    private List<Double> volume;
    private List<Long>   time;
}
