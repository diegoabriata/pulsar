package com.pulsar.signal.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsar.signal.model.SignalRow;
import com.pulsar.signal.repository.SignalRowRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/signals")
@RequiredArgsConstructor
public class SignalController {

    private final SignalRowRepository           repo;
    private final RedisTemplate<String, Object> redis;
    private final ObjectMapper                  objectMapper;

    @GetMapping("/table")
    public List<SignalRow> table(
            @RequestParam(required = false)          String market,
            @RequestParam(required = false)          String bias,
            @RequestParam(defaultValue = "0") double minConfidence) {
        return repo.findFiltered(market, bias, minConfidence);
    }

    @GetMapping("/latest")
    @SuppressWarnings("unchecked")
    public List<SignalRow> latest() {
        Object cached = redis.opsForValue().get("signals:latest");
        if (cached instanceof List<?> raw)
            return raw.stream()
                      .map(item -> objectMapper.convertValue(item, SignalRow.class))
                      .toList();
        return repo.findTop200ByOrderByGeneratedAtDesc();
    }
}
