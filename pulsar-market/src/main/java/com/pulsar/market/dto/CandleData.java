package com.pulsar.market.dto;

import lombok.Builder;
import lombok.Data;
import java.util.List;

@Data @Builder
public class CandleData {
    private List<Double> open;
    private List<Double> high;
    private List<Double> low;
    private List<Double> close;
    private List<Double> volume;
    private List<Long>   time;
}
