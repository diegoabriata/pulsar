package com.pulsar.signal.engine;

import com.pulsar.signal.config.SignalProperties;
import com.pulsar.signal.model.SignalRow;
import com.pulsar.signal.repository.SignalRowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.*;

@Service @RequiredArgsConstructor @Slf4j
public class SignalScheduler {

    private final ConfluenceEngine engine;
    private final SignalProperties props;
    private final SignalRowRepository repo;
    private final RedisTemplate<String, Object> redis;

    @Scheduled(fixedDelayString = "${pulsar.signal.schedule-ms:90000}", initialDelay = 20000)
    public void run() {
        int total = props.getStocks().size() + props.getCryptos().size()
                  + props.getIndices().size() + props.getForex().size();
        log.info("Signal cycle start — {} symbols (crypto:{} stocks:{} indices:{} forex:{})",
                total,
                props.getCryptos().size(), props.getStocks().size(),
                props.getIndices().size(), props.getForex().size());

        List<Callable<Optional<SignalRow>>> tasks = new ArrayList<>();
        props.getCryptos() .forEach(s -> tasks.add(() -> engine.analyse(s, "CRYPTO")));
        props.getStocks()  .forEach(s -> tasks.add(() -> engine.analyse(s, "STOCK")));
        props.getIndices() .forEach(s -> tasks.add(() -> engine.analyse(s, "INDEX")));
        props.getForex()   .forEach(s -> tasks.add(() -> engine.analyse(s, "FOREX")));

        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<SignalRow> saved = new ArrayList<>();
        try {
            for (Future<Optional<SignalRow>> f : pool.invokeAll(tasks, 60, TimeUnit.SECONDS)) {
                try { f.get().ifPresent(row -> { repo.save(row); saved.add(row); }); }
                catch (CancellationException e) { log.warn("Task cancelled (timeout)"); }
                catch (Exception e) { log.warn("Task error: {}", e.getMessage()); }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
        }

        if (!saved.isEmpty()) redis.opsForValue().set("signals:latest", saved);
        log.info("Signal cycle done — {} signals saved", saved.size());
    }
}
