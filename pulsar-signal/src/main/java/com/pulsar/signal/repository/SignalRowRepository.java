package com.pulsar.signal.repository;

import com.pulsar.signal.model.SignalRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface SignalRowRepository extends JpaRepository<SignalRow, String> {

    List<SignalRow> findTop200ByOrderByGeneratedAtDesc();

    boolean existsByAssetAndGeneratedAtAfter(String asset, Instant after);

    @Query("""
        SELECT s FROM SignalRow s
        WHERE (:market IS NULL OR UPPER(s.market) = UPPER(CAST(:market AS string)))
          AND (:bias   IS NULL OR UPPER(s.bias)   = UPPER(CAST(:bias   AS string)))
          AND s.confidence >= :minConfidence
        ORDER BY s.generatedAt DESC
        LIMIT 200
        """)
    List<SignalRow> findFiltered(
            @Param("market")        String market,
            @Param("bias")          String bias,
            @Param("minConfidence") double minConfidence);
}
