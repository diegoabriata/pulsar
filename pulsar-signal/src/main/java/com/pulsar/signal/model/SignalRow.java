package com.pulsar.signal.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "signals", indexes = {
    @Index(name = "idx_generated_at", columnList = "generatedAt DESC"),
    @Index(name = "idx_market",        columnList = "market")
})
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class SignalRow {

    @Id @Column(length = 36)
    private String id;

    @PrePersist
    public void prePersist() {
        if (id == null) id = UUID.randomUUID().toString();
    }

    @Column(nullable = false, length = 20) private String asset;
    @Column(nullable = false, length = 10) private String market;     // CRYPTO | STOCK | INDEX | FOREX
    @Column(nullable = false, length = 5)  private String timeframe;
    @Column(nullable = false, length = 6)  private String bias;       // LONG | SHORT

    private double entryPrice;
    private double stopLoss;
    private double takeProfit1;
    private double takeProfit2;
    private double riskReward;
    private double confidence;
    private double confluence;
    private double rsi;
    private double macdHist;
    private double ema20;
    private double ema50;
    private double atr;
    private double volumeRatio;

    @Column(length = 600)
    private String summary;

    @Builder.Default
    @Column(nullable = false)
    private Instant generatedAt = Instant.now();
}
