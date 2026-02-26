package com.isakatirci.rest_grpc_performance_compare.benchmark.runner;

import com.isakatirci.rest_grpc_performance_compare.benchmark.model.BenchmarkScenario;
import com.isakatirci.rest_grpc_performance_compare.benchmark.model.ScenarioMetrics;
import com.isakatirci.rest_grpc_performance_compare.grpc.generated.*;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * GrpcBenchmarkRunner — HTTP/2 + Protobuf protokolü için benchmark runner.
 *
 * REST runner ile aynı senaryoları, birebir aynı metodoloji ile çalıştırır.
 * Tek fark: HTTP istemcisi yerine gRPC BlockingStub kullanılır.
 *
 * @GrpcClient anotasyonu:
 * grpc-spring-boot-starter'a özel bir BeanPostProcessor tarafından işlenir.
 * "localGrpcServer" ismi, application.properties'deki:
 *   grpc.client.localGrpcServer.address=static://localhost:9090
 * satırıyla eşleşir. Stub alanının NON-FINAL olması şart — field injection.
 *
 * gRPC'nin neden daha hızlı olması bekleniyor:
 * 1. Protobuf binary format: JSON'a göre ~60-70% küçük payload
 * 2. HTTP/2 header sıkıştırma (HPACK): Her istekte header overhead azalır
 * 3. HTTP/2 multiplexing: Tek TCP bağlantısı üzerinde paralel stream'ler
 * 4. Persistent connection: Her istekte yeni TCP handshake yok
 * 5. Protobuf serializasyon hızı: JSON parser'den ~5-10x hızlı
 */
@Slf4j
@Component
public class GrpcBenchmarkRunner implements BenchmarkRunner {

    /** Benchmark için sabit ürün ID'si — REST runner ile aynı ID */
    private static final long BENCHMARK_PRODUCT_ID = 42L;

    @Value("${benchmark.warmup-iterations:100}")
    private int warmupIterations;

    @Value("${benchmark.iterations:500}")
    private int iterations;

    @Value("${benchmark.concurrent-threads:50}")
    private int concurrentThreads;

    /**
     * gRPC blocking stub — grpc-spring-boot-starter'in @GrpcClient ile inject ettuğu alan.
     *
     * NON-FINAL: grpc-spring-boot-starter, @GrpcClient işlamini field injection
     * ile gerçekleştirir. Constructor injection DESTEKLENMEZ.
     * BeanPostProcessor, bu alanı Spring bean oluşturduktan sonra inject eder.
     *
     * "localGrpcServer" → application.properties:
     *   grpc.client.localGrpcServer.address=static://localhost:9090
     *   grpc.client.localGrpcServer.negotiation-type=PLAINTEXT
     */
    @GrpcClient("localGrpcServer")
    private ProductServiceGrpc.ProductServiceBlockingStub blockingStub;

    @Override
    public String getProtocolName() {
        return "gRPC";
    }

    @Override
    public ScenarioMetrics run(BenchmarkScenario scenario) {
        log.info("gRPC Benchmark başlıyor: senaryo={}", scenario.getDisplayName());

        return switch (scenario) {
            case SINGLE_GET_LATENCY    -> runSingleGetLatency();
            case BULK_LIST_THROUGHPUT  -> runBulkListThroughput();
            case POST_CREATE_WRITE     -> runPostCreateWrite();
            case CONCURRENT_REQUESTS   -> runConcurrentRequests();
        };
    }

    // =========================================================================
    // SENARYO 1: Tek ürün GetProduct RPC — latency ölçümü
    // =========================================================================

    private ScenarioMetrics runSingleGetLatency() {
        // Warm-up: gRPC channel'ın ilk bağlantı kurma maliyetini ve
        // JIT compilation'ı bertaraf etmek için
        GetProductRequest warmupRequest = GetProductRequest.newBuilder()
                .setId(BENCHMARK_PRODUCT_ID)
                .build();

        for (int i = 0; i < warmupIterations; i++) {
            blockingStub.getProduct(warmupRequest);
        }

        GetProductRequest request = GetProductRequest.newBuilder()
                .setId(BENCHMARK_PRODUCT_ID)
                .build();

        long[] latenciesNs = new long[iterations];
        int successCount = 0;
        int errorCount   = 0;

        long totalStart = System.nanoTime();

        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            try {
                ProductMessage product = blockingStub.getProduct(request);
                if (product != null) {
                    successCount++;
                }
            } catch (Exception e) {
                log.warn("gRPC GetProduct hatası: {}", e.getMessage());
                errorCount++;
            }
            latenciesNs[i] = System.nanoTime() - start;
        }

        long totalNs = System.nanoTime() - totalStart;
        return buildMetrics(BenchmarkScenario.SINGLE_GET_LATENCY, latenciesNs, totalNs, successCount, errorCount);
    }

    // =========================================================================
    // SENARYO 2: 1000 ürün ListProducts RPC — throughput + payload boyutu
    // =========================================================================

    /**
     * Bu senaryoda Protobuf'un JSON'a karşı avantajı en net görülür.
     *
     * Protobuf binary encoding örneği:
     * Alan "name": "Laptop" → JSON: 15 byte ("name": "Laptop")
     *                         Protobuf: 8 byte (field tag + length + data)
     * Bu fark 1000 ürün × 6 alan = 6000 alan için katlanarak artar.
     */
    private ScenarioMetrics runBulkListThroughput() {
        ListProductsRequest warmupRequest = ListProductsRequest.newBuilder().build();

        for (int i = 0; i < warmupIterations; i++) {
            blockingStub.listProducts(warmupRequest);
        }

        ListProductsRequest request = ListProductsRequest.newBuilder().build();

        long[] latenciesNs = new long[iterations];
        int successCount = 0;
        int errorCount   = 0;

        long totalStart = System.nanoTime();

        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            try {
                ProductListMessage list = blockingStub.listProducts(request);
                if (list != null && list.getTotal() > 0) {
                    successCount++;
                }
            } catch (Exception e) {
                log.warn("gRPC ListProducts hatası: {}", e.getMessage());
                errorCount++;
            }
            latenciesNs[i] = System.nanoTime() - start;
        }

        long totalNs = System.nanoTime() - totalStart;
        return buildMetrics(BenchmarkScenario.BULK_LIST_THROUGHPUT, latenciesNs, totalNs, successCount, errorCount);
    }

    // =========================================================================
    // SENARYO 3: CreateProduct RPC — write performansı
    // =========================================================================

    private ScenarioMetrics runPostCreateWrite() {
        // Benchmark için sabit request nesnesi (her iterasyonda yeniden build etmekten kaçın)
        CreateProductRequest warmupReq = buildCreateRequest();

        for (int i = 0; i < warmupIterations; i++) {
            blockingStub.createProduct(warmupReq);
        }

        CreateProductRequest request = buildCreateRequest();

        long[] latenciesNs = new long[iterations];
        int successCount = 0;
        int errorCount   = 0;

        long totalStart = System.nanoTime();

        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            try {
                ProductMessage created = blockingStub.createProduct(request);
                if (created != null && created.getId() > 0) {
                    successCount++;
                }
            } catch (Exception e) {
                log.warn("gRPC CreateProduct hatası: {}", e.getMessage());
                errorCount++;
            }
            latenciesNs[i] = System.nanoTime() - start;
        }

        long totalNs = System.nanoTime() - totalStart;
        return buildMetrics(BenchmarkScenario.POST_CREATE_WRITE, latenciesNs, totalNs, successCount, errorCount);
    }

    /**
     * Test için sabit CreateProductRequest oluşturur.
     * REST runner'daki ProductRequestDto ile aynı içerik → adil karşılaştırma.
     */
    private CreateProductRequest buildCreateRequest() {
        return CreateProductRequest.newBuilder()
                .setName("Benchmark Test Ürünü")
                .setPrice(999.99)
                .setCategory("Test Kategori")
                .setStock(100)
                .setDescription("Bu ürün gRPC benchmark testi sırasında oluşturuldu. " +
                        "Açıklama alanı gerçekçi payload boyutu için uzun tutuldu.")
                .build();
    }

    // =========================================================================
    // SENARYO 4: Eşzamanlı GetProduct RPC'leri — HTTP/2 multiplexing avantajı
    // =========================================================================

    /**
     * HTTP/2 multiplexing burada parlar:
     * 50 thread aynı ManagedChannel üzerinden RPC gönderir.
     * gRPC, bu 50 isteği tek TCP bağlantısındaki 50 ayrı HTTP/2 stream'e böler.
     *
     * REST'te her thread ayrı HTTP/1.1 bağlantısı kullanır (veya pooldan alır).
     * Head-of-line blocking: Bir bağlantıdaki gecikme diğerini bekletir.
     *
     * Bu fark, 50 concurrent thread ile çalıştığında TPS (transactions/sec) farkına
     * çok net yansır: gRPC genellikle 3-5x daha yüksek TPS gösterir.
     */
    private ScenarioMetrics runConcurrentRequests() {
        int rounds = iterations / concurrentThreads;
        if (rounds < 1) rounds = 1;
        int totalRequests = rounds * concurrentThreads;

        long[] latenciesNs    = new long[totalRequests];
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger errorCount   = new AtomicInteger(0);
        AtomicInteger requestIndex = new AtomicInteger(0);

        GetProductRequest request = GetProductRequest.newBuilder()
                .setId(BENCHMARK_PRODUCT_ID)
                .build();

        // Warm-up
        for (int i = 0; i < Math.min(warmupIterations, 20); i++) {
            blockingStub.getProduct(request);
        }

        ExecutorService executor = Executors.newFixedThreadPool(concurrentThreads);
        // CyclicBarrier: REST runner ile aynı — tam eşzamanlı başlangıç garantisi
        CyclicBarrier startGate = new CyclicBarrier(concurrentThreads);

        long totalStart = System.nanoTime();

        List<Future<?>> futures = new ArrayList<>();

        for (int round = 0; round < rounds; round++) {
            for (int t = 0; t < concurrentThreads; t++) {
                final int idx = requestIndex.getAndIncrement();
                futures.add(executor.submit(() -> {
                    try {
                        startGate.await(10, TimeUnit.SECONDS);

                        long start = System.nanoTime();
                        ProductMessage product = blockingStub.getProduct(request);
                        latenciesNs[idx] = System.nanoTime() - start;

                        if (product != null) {
                            successCount.incrementAndGet();
                        }
                    } catch (Exception e) {
                        log.warn("gRPC Concurrent istek hatası: {}", e.getMessage());
                        errorCount.incrementAndGet();
                        latenciesNs[idx] = 0;
                    }
                }));
            }
        }

        for (Future<?> f : futures) {
            try { f.get(120, TimeUnit.SECONDS); }
            catch (Exception e) { log.warn("gRPC concurrent future error: {}", e.getMessage()); }
        }

        executor.shutdown();
        long totalNs = System.nanoTime() - totalStart;

        long[] validLatencies = Arrays.stream(latenciesNs)
                .filter(l -> l > 0)
                .toArray();

        return buildMetrics(BenchmarkScenario.CONCURRENT_REQUESTS, validLatencies, totalNs,
                successCount.get(), errorCount.get());
    }

    // =========================================================================
    // METRİK HESAPLAMA — RestBenchmarkRunner ile aynı formül
    // =========================================================================

    /**
     * REST runner'daki buildMetrics ile birebir aynı hesaplama.
     * DRY prensibi açısından bu kod bir utility sınıfına taşınabilir,
     * ancak her runner'ın bağımsızlığı (self-contained) tercih edildi.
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
                    .avgLatencyMs(0).minLatencyMs(0).maxLatencyMs(0)
                    .p95LatencyMs(0).p99LatencyMs(0)
                    .totalTimeMs(totalNs / 1_000_000.0)
                    .requestsPerSecond(0)
                    .iterations(0)
                    .successCount(0).errorCount(errorCount)
                    .build();
        }

        long[] sorted = Arrays.copyOf(latenciesNs, latenciesNs.length);
        Arrays.sort(sorted);

        double avgNs   = Arrays.stream(sorted).average().orElse(0);
        double minNs   = sorted[0];
        double maxNs   = sorted[sorted.length - 1];
        double p95Ns   = sorted[(int) (sorted.length * 0.95)];
        double p99Ns   = sorted[(int) (sorted.length * 0.99)];
        double totalMs = totalNs / 1_000_000.0;
        double rps     = latenciesNs.length / (totalMs / 1000.0);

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