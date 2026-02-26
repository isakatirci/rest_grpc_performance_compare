package com.isakatirci.rest_grpc_performance_compare.benchmark.runner;

import com.isakatirci.rest_grpc_performance_compare.benchmark.model.BenchmarkScenario;
import com.isakatirci.rest_grpc_performance_compare.benchmark.model.ScenarioMetrics;
import com.isakatirci.rest_grpc_performance_compare.rest.dto.ProductRequestDto;
import com.isakatirci.rest_grpc_performance_compare.rest.dto.ProductResponseDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * RestBenchmarkRunner — HTTP/1.1 + JSON protokolü için benchmark runner.
 *
 * RestTemplate: Spring'in senkron (blocking) HTTP istemcisi.
 * GrpcBenchmarkRunner'daki BlockingStub ile aynı execution model.
 * Adil karşılaştırma için her iki runner da blocking I/O kullanır.
 *
 * Ölçüm metodolojisi:
 * 1. Warm-up: warmupIterations kadar istek yapılır, süreler ölçülmez.
 *    Amacı: JVM JIT derleyicisini "ısıtmak" — ilk birkaç istek
 *    interpreted mode'da çalışır, sonrakiler native code'da.
 *    Warm-up olmadan ilk istekler ~10x daha yavaş olur ve ortalamayı bozar.
 *
 * 2. Gerçek ölçüm: iterations kadar istek yapılır, nanosecond hassasiyetle ölçülür.
 *    System.nanoTime(): CPU cycle bazlı, monoton artan, yüksek hassasiyetli.
 *    System.currentTimeMillis() değil — OS tick resolution (~15ms Windows'ta) yetersiz.
 *
 * 3. Percentile hesabı: Sorted array üzerinde index-based interpolasyon.
 *    Harici stats kütüphanesi gerekmez.
 */
@Slf4j
@Component
public class RestBenchmarkRunner implements BenchmarkRunner {

    /** REST sunucusunun temel URL'i */
    private static final String BASE_URL = "http://localhost:8080/api/v1/products";

    /** Benchmark için sabit ürün ID'si (1-1000 arası mevcut) */
    private static final long BENCHMARK_PRODUCT_ID = 42L;

    @Value("${benchmark.warmup-iterations:100}")
    private int warmupIterations;

    @Value("${benchmark.iterations:500}")
    private int iterations;

    @Value("${benchmark.concurrent-threads:50}")
    private int concurrentThreads;

    /**
     * RestTemplate konfigürasyonu:
     * - Connection timeout: 5s (benchmark bağlantı kuramıyorsa kısa fail)
     * - Read timeout: 30s (büyük bulk response için yeterli)
     * Varsayılan ayarlar ile başlatıldı — production'da timeout konfigürasyonu önerilir.
     */
    private final RestTemplate restTemplate = new RestTemplate();

    @Override
    public String getProtocolName() {
        return "REST";
    }

    /**
     * Senaryo dispatcher — hangi senaryo çalışacak, hangi metot çağrılacak.
     * Switch expression (Java 14+) → okunabilir, tip güvenli dispatch.
     */
    @Override
    public ScenarioMetrics run(BenchmarkScenario scenario) {
        log.info("REST Benchmark başlıyor: senaryo={}", scenario.getDisplayName());

        return switch (scenario) {
            case SINGLE_GET_LATENCY    -> runSingleGetLatency();
            case BULK_LIST_THROUGHPUT  -> runBulkListThroughput();
            case POST_CREATE_WRITE     -> runPostCreateWrite();
            case CONCURRENT_REQUESTS   -> runConcurrentRequests();
        };
    }

    // =========================================================================
    // SENARYO 1: Tek ürün GET — latency ölçümü
    // =========================================================================

    /**
     * Her iterasyonda GET /api/v1/products/{id} çağrısı yapar.
     * Beklenen: gRPC bu senaryoda ~20-40% daha hızlı olmalı.
     */
    private ScenarioMetrics runSingleGetLatency() {
        // Warm-up: JIT compiler'ı RestTemplate code path'ini native'e derlesin
        for (int i = 0; i < warmupIterations; i++) {
            restTemplate.getForEntity(BASE_URL + "/" + BENCHMARK_PRODUCT_ID, ProductResponseDto.class);
        }

        long[] latenciesNs = new long[iterations];
        int successCount = 0;
        int errorCount   = 0;

        long totalStart = System.nanoTime();

        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            try {
                ResponseEntity<ProductResponseDto> response =
                        restTemplate.getForEntity(BASE_URL + "/" + BENCHMARK_PRODUCT_ID, ProductResponseDto.class);

                if (response.getStatusCode().is2xxSuccessful()) {
                    successCount++;
                }
            } catch (Exception e) {
                log.warn("REST SingleGet hatası: {}", e.getMessage());
                errorCount++;
            }
            latenciesNs[i] = System.nanoTime() - start;
        }

        long totalNs = System.nanoTime() - totalStart;
        return buildMetrics(BenchmarkScenario.SINGLE_GET_LATENCY, latenciesNs, totalNs, successCount, errorCount);
    }

    // =========================================================================
    // SENARYO 2: 1000 ürün listesi GET — throughput + payload boyutu
    // =========================================================================

    /**
     * Her iterasyonda GET /api/v1/products çağrısı yapar (1000 ürün döner).
     * Beklenen: En büyük fark bu senaryoda — JSON vs Protobuf payload boyutu.
     * JSON ~50-80KB, Protobuf ~15-25KB → transfer + deserializasyon farkı.
     */
    private ScenarioMetrics runBulkListThroughput() {
        // Warm-up
        for (int i = 0; i < warmupIterations; i++) {
            restTemplate.getForEntity(BASE_URL, ProductResponseDto[].class);
        }

        long[] latenciesNs = new long[iterations];
        int successCount = 0;
        int errorCount   = 0;

        long totalStart = System.nanoTime();

        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            try {
                ResponseEntity<ProductResponseDto[]> response =
                        restTemplate.getForEntity(BASE_URL, ProductResponseDto[].class);

                if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                    successCount++;
                }
            } catch (Exception e) {
                log.warn("REST BulkList hatası: {}", e.getMessage());
                errorCount++;
            }
            latenciesNs[i] = System.nanoTime() - start;
        }

        long totalNs = System.nanoTime() - totalStart;
        return buildMetrics(BenchmarkScenario.BULK_LIST_THROUGHPUT, latenciesNs, totalNs, successCount, errorCount);
    }

    // =========================================================================
    // SENARYO 3: POST ürün oluşturma — write performansı
    // =========================================================================

    /**
     * Her iterasyonda POST /api/v1/products çağrısı yapar.
     * Beklenen: gRPC ~20-40% daha hızlı (binary request + response).
     */
    private ScenarioMetrics runPostCreateWrite() {
        // Benchmark POST request'i için sabit veri
        ProductRequestDto benchmarkRequest = ProductRequestDto.builder()
                .name("Benchmark Test Ürünü")
                .price(999.99)
                .category("Test Kategori")
                .stock(100)
                .description("Bu ürün REST benchmark testi sırasında oluşturuldu. " +
                        "Açıklama alanı gerçekçi payload boyutu için uzun tutuldu.")
                .build();

        // Warm-up
        for (int i = 0; i < warmupIterations; i++) {
            restTemplate.postForEntity(BASE_URL, benchmarkRequest, ProductResponseDto.class);
        }

        long[] latenciesNs = new long[iterations];
        int successCount = 0;
        int errorCount   = 0;

        long totalStart = System.nanoTime();

        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            try {
                ResponseEntity<ProductResponseDto> response =
                        restTemplate.postForEntity(BASE_URL, benchmarkRequest, ProductResponseDto.class);

                if (response.getStatusCode().is2xxSuccessful()) {
                    successCount++;
                }
            } catch (Exception e) {
                log.warn("REST PostCreate hatası: {}", e.getMessage());
                errorCount++;
            }
            latenciesNs[i] = System.nanoTime() - start;
        }

        long totalNs = System.nanoTime() - totalStart;
        return buildMetrics(BenchmarkScenario.POST_CREATE_WRITE, latenciesNs, totalNs, successCount, errorCount);
    }

    // =========================================================================
    // SENARYO 4: Eşzamanlı istekler — HTTP/1.1 concurrency limiti
    // =========================================================================

    /**
     * 50 thread aynı anda GET isteği gönderir.
     * CyclicBarrier: Tüm thread'lerin aynı anda başlamasını garantiler.
     * CountDownLatch: Ana thread tüm işçi thread'lerin bitmesini bekler.
     *
     * HTTP/1.1 dezavantajı burada belirginleşir:
     * Her request yeni veya pooled bağlantı → head-of-line blocking riski.
     * Tomcat thread pool limiti altında tüm istekler işlenir.
     * gRPC HTTP/2 multiplexing → tek TCP bağlantısı üzerinde 50 stream.
     */
    private ScenarioMetrics runConcurrentRequests() {
        // concurrent senaryoda daha az iterasyon yeterli (toplam = threads * rounds)
        int rounds = iterations / concurrentThreads;
        if (rounds < 1) rounds = 1;
        int totalRequests = rounds * concurrentThreads;

        long[] latenciesNs    = new long[totalRequests];
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger errorCount   = new AtomicInteger(0);
        AtomicInteger requestIndex = new AtomicInteger(0);

        // Warm-up: Senkron, JIT ısınması için
        for (int i = 0; i < Math.min(warmupIterations, 20); i++) {
            restTemplate.getForEntity(BASE_URL + "/" + BENCHMARK_PRODUCT_ID, ProductResponseDto.class);
        }

        ExecutorService executor = Executors.newFixedThreadPool(concurrentThreads);
        // CyclicBarrier: Tüm thread'ler hazır olana kadar bekler, sonra hepsi aynı anda başlar
        // Bu, gerçek concurrent load'u simüle eder
        CyclicBarrier startGate = new CyclicBarrier(concurrentThreads);

        long totalStart = System.nanoTime();

        List<Future<?>> futures = new ArrayList<>();

        for (int round = 0; round < rounds; round++) {
            for (int t = 0; t < concurrentThreads; t++) {
                final int idx = requestIndex.getAndIncrement();
                futures.add(executor.submit(() -> {
                    try {
                        // Tüm thread'ler bu engelde bekler → synchronized start
                        startGate.await(10, TimeUnit.SECONDS);

                        long start = System.nanoTime();
                        ResponseEntity<ProductResponseDto> response =
                                restTemplate.getForEntity(BASE_URL + "/" + BENCHMARK_PRODUCT_ID, ProductResponseDto.class);
                        latenciesNs[idx] = System.nanoTime() - start;

                        if (response.getStatusCode().is2xxSuccessful()) {
                            successCount.incrementAndGet();
                        }
                    } catch (Exception e) {
                        log.warn("REST Concurrent istek hatası: {}", e.getMessage());
                        errorCount.incrementAndGet();
                        latenciesNs[idx] = 0;
                    }
                }));
            }
            // Her round sonunda barrier'ı sıfırla
        }

        // Tüm görevlerin tamamlanmasını bekle (max 120 saniye)
        for (Future<?> f : futures) {
            try { f.get(120, TimeUnit.SECONDS); }
            catch (Exception e) { log.warn("REST concurrent future error: {}", e.getMessage()); }
        }

        executor.shutdown();
        long totalNs = System.nanoTime() - totalStart;

        // Sıfır latency'leri (hatalı istekler) filtrele
        long[] validLatencies = Arrays.stream(latenciesNs)
                .filter(l -> l > 0)
                .toArray();

        return buildMetrics(BenchmarkScenario.CONCURRENT_REQUESTS, validLatencies, totalNs,
                successCount.get(), errorCount.get());
    }

    // =========================================================================
    // METRİK HESAPLAMA — Her iki runner için ortak mantık
    // =========================================================================

    /**
     * Toplanan nanosecond latency'lerden ScenarioMetrics hesaplar.
     *
     * Percentile hesabı:
     * Dizi sıralanır, sonra index interpolasyonu yapılır.
     * p95 = index[n * 0.95], p99 = index[n * 0.99]
     * Harici stats kütüphanesi gerektirmez.
     *
     * @param scenario      Hangi senaryo
     * @param latenciesNs   Nanosecond cinsinden latency dizisi
     * @param totalNs       Tüm benchmark'ın toplam süresi (ns)
     * @param successCount  Başarılı istek sayısı
     * @param errorCount    Hatalı istek sayısı
     * @return Hesaplanmış metrikler (ms cinsinden)
     */
    private ScenarioMetrics buildMetrics(BenchmarkScenario scenario,
                                          long[] latenciesNs,
                                          long totalNs,
                                          int successCount,
                                          int errorCount) {
        if (latenciesNs.length == 0) {
            return ScenarioMetrics.builder()
                    .scenarioName(scenario.getDisplayName())
                    .protocol(getProtocolName())
                    .avgLatencyMs(0)
                    .minLatencyMs(0)
                    .maxLatencyMs(0)
                    .p95LatencyMs(0)
                    .p99LatencyMs(0)
                    .totalTimeMs(totalNs / 1_000_000.0)
                    .requestsPerSecond(0)
                    .iterations(0)
                    .successCount(0)
                    .errorCount(errorCount)
                    .build();
        }

        // Percentile hesabı için dizi sıralama (in-place, orijinal dizi değişir ama kullanılmıyor)
        long[] sorted = Arrays.copyOf(latenciesNs, latenciesNs.length);
        Arrays.sort(sorted);

        double avgNs    = Arrays.stream(sorted).average().orElse(0);
        double minNs    = sorted[0];
        double maxNs    = sorted[sorted.length - 1];
        double p95Ns    = sorted[(int) (sorted.length * 0.95)];
        double p99Ns    = sorted[(int) (sorted.length * 0.99)];
        double totalMs  = totalNs / 1_000_000.0;  // ns → ms dönüşümü
        double rps      = (latenciesNs.length / (totalMs / 1000.0)); // requests/second

        return ScenarioMetrics.builder()
                .scenarioName(scenario.getDisplayName())
                .protocol(getProtocolName())
                .avgLatencyMs(avgNs / 1_000_000.0)
                .minLatencyMs(minNs / 1_000_000.0)
                .maxLatencyMs(maxNs / 1_000_000.0)
                .p95LatencyMs(p95Ns / 1_000_000.0)
                .p99LatencyMs(p99Ns / 1_000_000.0)
                .totalTimeMs(totalMs)
                .requestsPerSecond(rps)
                .iterations(latenciesNs.length)
                .successCount(successCount)
                .errorCount(errorCount)
                .build();
    }
}