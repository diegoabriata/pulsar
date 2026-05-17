package com.pulsar.signal.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pulsar.signal.model.SignalRow;
import com.pulsar.signal.repository.SignalRowRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/signals")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class SignalController {

    private final SignalRowRepository repo;
    private final RedisTemplate<String, Object> redis;
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @GetMapping("/table")
    public List<SignalRow> table(
            @RequestParam(required = false) String market,
            @RequestParam(required = false) String bias,
            @RequestParam(defaultValue = "0") double minConfidence) {
        return repo.findTop200ByOrderByGeneratedAtDesc().stream()
                .filter(r -> market == null || market.isBlank() || r.getMarket().equalsIgnoreCase(market))
                .filter(r -> bias   == null || bias.isBlank()   || r.getBias().equalsIgnoreCase(bias))
                .filter(r -> r.getConfidence() >= minConfidence)
                .toList();
    }

    @GetMapping("/latest")
    @SuppressWarnings("unchecked")
    public List<SignalRow> latest() {
        Object v = redis.opsForValue().get("signals:latest");
        if (v instanceof List<?> raw)
            return raw.stream().map(item -> MAPPER.convertValue(item, SignalRow.class)).toList();
        return repo.findTop200ByOrderByGeneratedAtDesc();
    }
}
