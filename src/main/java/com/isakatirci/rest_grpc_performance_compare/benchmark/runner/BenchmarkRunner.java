package com.isakatirci.rest_grpc_performance_compare.benchmark.runner;

import com.isakatirci.rest_grpc_performance_compare.benchmark.model.BenchmarkScenario;
import com.isakatirci.rest_grpc_performance_compare.benchmark.model.ScenarioMetrics;

/**
 * BenchmarkRunner — Benchmark çalıştırıcı interface.
 *
 * SOLID — Interface Segregation + Dependency Inversion:
 * Orchestrator bu interface'e bağımlıdır.
 * RestBenchmarkRunner ve GrpcBenchmarkRunner ayrı ayrı implemente eder.
 * Yeni bir protokol (GraphQL, WebSocket vb.) eklemek için sadece
 * bu interface'i implemente etmek yeterli — mevcut kodu dokunmadan.
 *
 * Strategy Pattern: Her runner farklı protokolü "strateji" olarak uygular.
 * Orchestrator hangi runner'ı kullanacağını runtime'da seçer.
 */
public interface BenchmarkRunner {

    /**
     * Verilen senaryo için benchmark'ı çalıştırır ve metrikleri döner.
     *
     * Implementasyon sorumluluğu:
     * 1. Warm-up turları yap (JIT bias'ını elemeye yönelik)
     * 2. Gerçek ölçüm iterasyonlarını çalıştır
     * 3. Latency değerlerini topla (nanosecond hassasiyetle)
     * 4. Percentile hesapla ve ScenarioMetrics oluştur
     *
     * @param scenario Hangi senaryo çalıştırılacak
     * @return Hesaplanmış metrikler
     */
    ScenarioMetrics run(BenchmarkScenario scenario);

    /**
     * Bu runner'ın hangi protokolü temsil ettiği.
     * Dashboard etiketlemesi için kullanılır.
     *
     * @return "REST" veya "gRPC"
     */
    String getProtocolName();
}