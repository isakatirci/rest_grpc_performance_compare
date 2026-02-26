package com.isakatirci.rest_grpc_performance_compare.benchmark.model;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;
import java.util.List;

/**
 * BenchmarkReport — Tüm benchmark sonuçlarını kapsayan rapor nesnesi.
 *
 * Bu nesne JSON olarak /benchmark/results endpoint'inden döner
 * ve HTML dashboard tarafından consume edilir.
 *
 * Her senaryo için REST ve gRPC metrikleri yan yana tutulur,
 * böylece karşılaştırma hesaplamaları hem backend'de hem frontend'de yapılabilir.
 */
@Value
@Builder
public class BenchmarkReport {

    /** Benchmark'ın başladığı zaman damgası */
    LocalDateTime startTime;

    /** Benchmark'ın tamamlandığı zaman damgası */
    LocalDateTime endTime;

    /** Toplam benchmark süresi (ms) */
    long totalDurationMs;

    /** Dört senaryonun karşılaştırmalı sonuçları */
    List<ScenarioComparison> scenarioComparisons;

    /** Benchmark parametreleri (iterasyon sayısı, thread sayısı vb.) */
    BenchmarkConfig config;

    /**
     * ScenarioComparison — Tek bir senaryo için REST vs gRPC kıyaslaması.
     *
     * İç sınıf olarak tanımlandı çünkü sadece BenchmarkReport bağlamında anlam ifade eder.
     * Bu, Principle of Least Exposure (minimum erişim açığa çıkarma) pratiği.
     */
    @Value
    @Builder
    public static class ScenarioComparison {

        /** Hangi senaryo (SINGLE_GET_LATENCY, BULK_LIST_THROUGHPUT vb.) */
        BenchmarkScenario scenario;

        /** REST protokolünün ölçüm sonuçları */
        ScenarioMetrics restMetrics;

        /** gRPC protokolünün ölçüm sonuçları */
        ScenarioMetrics grpcMetrics;

        /**
         * Hız farkı yüzdesi: pozitif = gRPC daha hızlı, negatif = REST daha hızlı.
         * Formül: ((REST avgLatency - gRPC avgLatency) / REST avgLatency) * 100
         */
        double grpcSpeedAdvantagePercent;

        /**
         * Kazanan protokol: "gRPC" veya "REST"
         * Düşük latency kazanır (avg latency bazlı).
         */
        String winner;

        /**
         * Hız farkı açıklaması — dashboard'da gösterilecek metin.
         * Örnek: "gRPC %340 daha hızlı" veya "REST %5 daha hızlı"
         */
        String winnerDescription;
    }

    /**
     * BenchmarkConfig — Benchmark koşullarını belgeler.
     * Sonuçların tekrar üretilebilmesi için bu bilgiler raporda tutulur.
     */
    @Value
    @Builder
    public static class BenchmarkConfig {
        int    warmupIterations;
        int    iterations;
        int    concurrentThreads;
        String jvmVersion;
        int    availableProcessors;
    }
}