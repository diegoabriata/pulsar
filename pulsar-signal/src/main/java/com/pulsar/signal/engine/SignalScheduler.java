package com.pulsar.signal.engine;

import com.pulsar.signal.config.SignalProperties;
import com.pulsar.signal.model.SignalRow;
import com.pulsar.signal.repository.SignalRowRepository;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class SignalScheduler {

    private final ConfluenceEngine              engine;
    private final SignalProperties              props;
    private final SignalRowRepository           repo;
    private final RedisTemplate<String, Object> redis;

    private final ExecutorService pool = Executors.newFixedThreadPool(12);

    @Scheduled(
            fixedDelayString = "${pulsar.signal.schedule-ms:360000}",
            initialDelay     = 20_000
    )
    public void run() {
        int total = props.getStocks().size()  + props.getCryptos().size()
                  + props.getIndices().size() + props.getForex().size();

        log.info("Signal cycle start — {} symbols (crypto:{} stocks:{} indices:{} forex:{})",
                total,
                props.getCryptos().size(), props.getStocks().size(),
                props.getIndices().size(), props.getForex().size());

        List<Callable<Optional<SignalRow>>> tasks = new ArrayList<>(total);
        props.getCryptos() .forEach(s -> tasks.add(() -> engine.analyse(s, "CRYPTO")));
        props.getStocks()  .forEach(s -> tasks.add(() -> engine.analyse(s, "STOCK")));
        props.getIndices() .forEach(s -> tasks.add(() -> engine.analyse(s, "INDEX")));
        props.getForex()   .forEach(s -> tasks.add(() -> engine.analyse(s, "FOREX")));

        List<SignalRow> saved = new ArrayList<>();

        try {
            List<Future<Optional<SignalRow>>> futures =
                    pool.invokeAll(tasks, 300, TimeUnit.SECONDS);

            for (Future<Optional<SignalRow>> f : futures) {
                try {
                    f.get().ifPresent(row -> {
                        boolean recent = repo.existsByAssetAndGeneratedAtAfter(
                                row.getAsset(),
                                Instant.now().minusSeconds(300)
                        );
                        if (!recent) {
                            repo.save(row);
                            saved.add(row);
                        }
                    });
                } catch (CancellationException e) {
                    log.warn("Signal task cancelled — cycle timeout exceeded");
                } catch (ExecutionException e) {
                    log.warn("Signal task error: {}",
                            e.getCause() != null ? e.getCause().getMessage() : e.getMessage());
                } catch (Exception e) {
                    log.warn("Signal task unexpected error: {}", e.getMessage());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Signal cycle interrupted");
        }

        if (!saved.isEmpty()) redis.opsForValue().set("signals:latest", saved);
        log.info("Signal cycle done — {} signals saved", saved.size());
    }

    @PreDestroy
    public void shutdown() {
        pool.shutdown();
        try {
            if (!pool.awaitTermination(30, TimeUnit.SECONDS)) pool.shutdownNow();
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
