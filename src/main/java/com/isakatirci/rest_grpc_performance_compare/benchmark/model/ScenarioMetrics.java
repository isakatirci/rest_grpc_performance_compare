package com.isakatirci.rest_grpc_performance_compare.benchmark.model;

import lombok.Builder;
import lombok.Value;

/**
 * ScenarioMetrics — Tek bir senaryo + protokol için ölçüm sonuçları.
 *
 * Tüm zaman değerleri millisecond (ms) cinsinden.
 * Negatif değer olamaz — builder'da validasyon yapılmalı (defensive programming).
 *
 * Percentile (yüzdelik dilim) neden önemli?
 * Sadece ortalama latency bakarak karar vermek yanıltıcı.
 * Örneğin: Ortalama 5ms olsa bile, p99=500ms demek her 100 istekten 1'i
 * 500ms bekledi anlamına gelir — production'da bu kabul edilemez.
 *
 * p95: İsteklerin %95'i bu süreden kısa sürdü
 * p99: İsteklerin %99'u bu süreden kısa sürdü ("tail latency")
 */
@Value
@Builder
public class ScenarioMetrics {

    /** Senaryo açıklaması */
    String scenarioName;

    /** Protokol adı: "REST" veya "gRPC" */
    String protocol;

    // ===== ZAMAN METRİKLERİ (ms) =====

    /** Ortalama istek süresi (arithmetic mean) */
    double avgLatencyMs;

    /** En düşük istek süresi */
    double minLatencyMs;

    /** En yüksek istek süresi */
    double maxLatencyMs;

    /** 95. yüzdelik dilim — tail latency başlangıcı */
    double p95LatencyMs;

    /** 99. yüzdelik dilim — "worst case" practical latency */
    double p99LatencyMs;

    // ===== THROUGHPUT METRİKLERİ =====

    /** Toplam N istek için geçen süre (ms) */
    double totalTimeMs;

    /** Saniyedeki istek sayısı = iterations / (totalTimeMs / 1000) */
    double requestsPerSecond;

    /** Benchmark'ta kullanılan iterasyon sayısı */
    int iterations;

    // ===== BAŞARI ORANI =====

    /** Başarıyla tamamlanan istek sayısı (concurrent senaryoda bazıları fail olabilir) */
    int successCount;

    /** Başarısız istek sayısı (hata/exception) */
    int errorCount;
}