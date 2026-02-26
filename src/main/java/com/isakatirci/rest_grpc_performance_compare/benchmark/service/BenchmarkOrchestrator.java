package com.isakatirci.rest_grpc_performance_compare.benchmark.service;

import com.isakatirci.rest_grpc_performance_compare.benchmark.model.BenchmarkReport;
import com.isakatirci.rest_grpc_performance_compare.benchmark.model.BenchmarkReport.BenchmarkConfig;
import com.isakatirci.rest_grpc_performance_compare.benchmark.model.BenchmarkReport.ScenarioComparison;
import com.isakatirci.rest_grpc_performance_compare.benchmark.model.BenchmarkScenario;
import com.isakatirci.rest_grpc_performance_compare.benchmark.model.ScenarioMetrics;
import com.isakatirci.rest_grpc_performance_compare.benchmark.runner.BenchmarkRunner;
import com.isakatirci.rest_grpc_performance_compare.benchmark.runner.GrpcBenchmarkRunner;
import com.isakatirci.rest_grpc_performance_compare.benchmark.runner.RestBenchmarkRunner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * BenchmarkOrchestrator — Tüm benchmark sürecini yöneten koordinatör servis.
 *
 * Sorumlulukları:
 * 1. Her senaryoyu sırayla REST runner ve gRPC runner ile çalıştırmak
 * 2. Sonuçları karşılaştırarak kazananı ve avantaj yüzdesini belirlemek
 * 3. BenchmarkReport nesnesi oluşturmak
 * 4. Canlı durum güncellemeleri sağlamak (UI polling için)
 *
 * @Async ile işaretlenen runBenchmark metodu, HTTP request thread'ini
 * bloke etmez. Kullanıcı "Başlat" butonuna tıkladığında hemen yanıt alır,
 * benchmark arka planda çalışır, UI polling ile sonuçları takip eder.
 *
 * Thread Safety:
 * AtomicReference: lastReport ve currentStatus için thread-safe okuma/yazma.
 * İki thread aynı anda (Async benchmark thread + HTTP request thread)
 * bu değerlere erişebilir.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BenchmarkOrchestrator {

    private final RestBenchmarkRunner restRunner;
    private final GrpcBenchmarkRunner grpcRunner;

    @Value("${benchmark.warmup-iterations:100}")
    private int warmupIterations;

    @Value("${benchmark.iterations:500}")
    private int iterations;

    @Value("${benchmark.concurrent-threads:50}")
    private int concurrentThreads;

    /**
     * Son tamamlanan benchmark raporu.
     * AtomicReference: Async thread yazar, HTTP thread okur → thread-safe.
     * null ise henüz benchmark çalıştırılmamış.
     */
    private final AtomicReference<BenchmarkReport> lastReport = new AtomicReference<>(null);

    /**
     * Benchmark durumu — UI'ın göstereceği ilerleme metni.
     * Örnek: "Çalışıyor: Bulk GET — REST testi..."
     */
    private final AtomicReference<String> currentStatus = new AtomicReference<>("Bekleniyor");

    /**
     * Benchmark çalışıyor mu? Double-start'ı önlemek için.
     */
    private final AtomicReference<Boolean> isRunning = new AtomicReference<>(false);

    /**
     * Tüm benchmark sürecini başlatır.
     *
     * @Async: Bu metot Spring'in async executor'unda çalışır, HTTP thread'ini bloke etmez.
     * AppConfig'de @EnableAsync ve ThreadPoolTaskExecutor yapılandırması gerekir.
     *
     * Sıralama mantığı:
     * Her senaryo için önce REST çalışır, sonra gRPC.
     * Aynı senaryo art arda çalışması, JVM durumunu her iki protokol için eşit tutar.
     * (Alternatif: Tüm REST → tüm gRPC — ama bu JVM warm-up bias'ı doğurabilir)
     */
    @Async("benchmarkExecutor")
    public void runBenchmark() {
        // Eğer benchmark zaten çalışıyorsa başlatma
        if (!isRunning.compareAndSet(false, true)) {
            log.warn("Benchmark zaten çalışıyor, yeni istek atlandı.");
            return;
        }

        log.info("=== BENCHMARK BAŞLIYOR ===");
        LocalDateTime startTime = LocalDateTime.now();
        long startNs = System.nanoTime();

        List<ScenarioComparison> comparisons = new ArrayList<>();

        try {
            // 4 senaryoyu sırayla çalıştır
            for (BenchmarkScenario scenario : BenchmarkScenario.values()) {

                // REST ölçümü
                currentStatus.set("Çalışıyor: " + scenario.getDisplayName() + " — REST testi...");
                log.info("REST senaryo çalışıyor: {}", scenario.getDisplayName());
                ScenarioMetrics restMetrics = restRunner.run(scenario);

                // gRPC ölçümü
                currentStatus.set("Çalışıyor: " + scenario.getDisplayName() + " — gRPC testi...");
                log.info("gRPC senaryo çalışıyor: {}", scenario.getDisplayName());
                ScenarioMetrics grpcMetrics = grpcRunner.run(scenario);

                // Karşılaştırma hesapla
                ScenarioComparison comparison = buildComparison(scenario, restMetrics, grpcMetrics);
                comparisons.add(comparison);

                log.info("Senaryo tamamlandı: {} | REST avg={}ms | gRPC avg={}ms | Kazanan={}",
                        scenario.getDisplayName(),
                        String.format("%.2f", restMetrics.getAvgLatencyMs()),
                        String.format("%.2f", grpcMetrics.getAvgLatencyMs()),
                        comparison.getWinner());
            }

            long totalMs = (System.nanoTime() - startNs) / 1_000_000L;
            LocalDateTime endTime = LocalDateTime.now();

            BenchmarkReport report = BenchmarkReport.builder()
                    .startTime(startTime)
                    .endTime(endTime)
                    .totalDurationMs(totalMs)
                    .scenarioComparisons(comparisons)
                    .config(buildConfig())
                    .build();

            lastReport.set(report);
            currentStatus.set("Tamamlandı");
            log.info("=== BENCHMARK TAMAMLANDI === Toplam süre: {}ms", totalMs);

        } catch (Exception e) {
            log.error("Benchmark sırasında hata oluştu", e);
            currentStatus.set("Hata: " + e.getMessage());
        } finally {
            isRunning.set(false);
        }
    }

    /**
     * Son benchmark raporu.
     * @return Rapor nesnesi veya null (henüz çalıştırılmadıysa)
     */
    public BenchmarkReport getLastReport() {
        return lastReport.get();
    }

    /**
     * Benchmark'ın anlık durumunu döner.
     * UI bu endpoint'i her 2 saniyede bir poll eder.
     * @return Durum metni
     */
    public String getCurrentStatus() {
        return currentStatus.get();
    }

    /**
     * Benchmark şu an çalışıyor mu?
     * @return true = aktif çalışıyor
     */
    public boolean isRunning() {
        return isRunning.get();
    }

    // =========================================================================
    // ÖZEL YARDIMCI METOTLAR
    // =========================================================================

    /**
     * REST ve gRPC metriklerini karşılaştıran ScenarioComparison oluşturur.
     *
     * Avantaj hesabı:
     * Düşük ortalama latency = daha iyi performans.
     * Yüzde fark = (kaybeden - kazanan) / kaybeden * 100
     *
     * Örnek:
     * REST avg = 10ms, gRPC avg = 3ms
     * gRPC avantaj = (10 - 3) / 10 * 100 = %70 daha hızlı
     */
    private ScenarioComparison buildComparison(BenchmarkScenario scenario,
                                               ScenarioMetrics restMetrics,
                                               ScenarioMetrics grpcMetrics) {

        double restAvg = restMetrics.getAvgLatencyMs();
        double grpcAvg = grpcMetrics.getAvgLatencyMs();

        // Sıfıra bölme koruması
        if (restAvg <= 0 || grpcAvg <= 0) {
            return ScenarioComparison.builder()
                    .scenario(scenario)
                    .restMetrics(restMetrics)
                    .grpcMetrics(grpcMetrics)
                    .grpcSpeedAdvantagePercent(0)
                    .winner("N/A")
                    .winnerDescription("Yeterli veri yok")
                    .build();
        }

        String winner;
        double advantagePercent;
        String winnerDescription;

        if (grpcAvg < restAvg) {
            // gRPC kazandı
            advantagePercent = ((restAvg - grpcAvg) / restAvg) * 100.0;
            winner = "gRPC";
            winnerDescription = String.format("gRPC %%%.0f daha hızlı", advantagePercent);
        } else if (restAvg < grpcAvg) {
            // REST kazandı (nadiren olur, ama veriyi doğru yansıtmalıyız)
            advantagePercent = -((grpcAvg - restAvg) / grpcAvg) * 100.0;
            winner = "REST";
            winnerDescription = String.format("REST %%%.0f daha hızlı", Math.abs(advantagePercent));
        } else {
            // Eşit (pratikte olmaz)
            advantagePercent = 0;
            winner = "Eşit";
            winnerDescription = "Fark yok";
        }

        return ScenarioComparison.builder()
                .scenario(scenario)
                .restMetrics(restMetrics)
                .grpcMetrics(grpcMetrics)
                .grpcSpeedAdvantagePercent(advantagePercent)
                .winner(winner)
                .winnerDescription(winnerDescription)
                .build();
    }

    /**
     * Benchmark'ın çalıştığı ortam bilgilerini toplar.
     * Sonuçların yorumlanabilmesi için önemli — farklı JVM/CPU'larda farklı sonuç çıkabilir.
     */
    private BenchmarkConfig buildConfig() {
        return BenchmarkConfig.builder()
                .warmupIterations(warmupIterations)
                .iterations(iterations)
                .concurrentThreads(concurrentThreads)
                .jvmVersion(System.getProperty("java.version"))
                .availableProcessors(Runtime.getRuntime().availableProcessors())
                .build();
    }
}