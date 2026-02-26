package com.isakatirci.rest_grpc_performance_compare.benchmark.controller;

import com.isakatirci.rest_grpc_performance_compare.benchmark.model.BenchmarkReport;
import com.isakatirci.rest_grpc_performance_compare.benchmark.service.BenchmarkOrchestrator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * BenchmarkController — Benchmark sürecini HTTP üzerinden yönetir.
 *
 * @Controller (değil @RestController): HTML dashboard dosyasını serve edebilmek için.
 * JSON dönen metotlara @ResponseBody eklenir.
 *
 * Endpoint'ler:
 * GET  /benchmark          → HTML dashboard'u aç (index.html)
 * POST /benchmark/run      → Benchmark'ı başlat (async)
 * GET  /benchmark/status   → Anlık durum sorgula (polling için)
 * GET  /benchmark/results  → Son raporu JSON olarak al
 *
 * UI'ın çalışma akışı:
 * 1. Kullanıcı /benchmark adresini açar → HTML dashboard yüklenir
 * 2. "Başlat" butonuna tıklar → POST /benchmark/run
 * 3. Dashboard her 2 saniyede GET /benchmark/status poll eder
 * 4. Status "Tamamlandı" döndüğünde GET /benchmark/results çağrılır
 * 5. JSON sonuçlar Chart.js ile görselleştirilir
 */
@Slf4j
@Controller
@RequestMapping("/benchmark")
@RequiredArgsConstructor
public class BenchmarkController {

    private final BenchmarkOrchestrator orchestrator;

    /**
     * GET /benchmark
     * Statik HTML dashboard'u serve eder.
     * Spring Boot, "index.html" döndürdüğümüzde src/main/resources/static/index.html'i bulur.
     */
    @GetMapping
    public String dashboard() {
        return "forward:/index.html";
    }

    /**
     * POST /benchmark/run
     * Benchmark'ı arka planda başlatır.
     *
     * @Async sayesinde hemen yanıt döner, benchmark thread'i bloke etmez.
     * Eğer zaten çalışıyorsa 409 Conflict döner.
     *
     * @return 202 Accepted: Benchmark başlatıldı
     *         409 Conflict: Zaten çalışıyor
     */
    @PostMapping("/run")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> startBenchmark() {
        if (orchestrator.isRunning()) {
            return ResponseEntity.status(409).body(Map.of(
                    "status", "already_running",
                    "message", "Benchmark zaten çalışıyor. Tamamlanmasını bekleyin."
            ));
        }

        log.info("Benchmark başlatma isteği alındı");
        orchestrator.runBenchmark();  // Async — hemen döner

        return ResponseEntity.accepted().body(Map.of(
                "status", "started",
                "message", "Benchmark başlatıldı. /benchmark/status ile takip edebilirsiniz."
        ));
    }

    /**
     * GET /benchmark/status
     * UI'ın her 2 saniyede bir poll ettiği durum endpoint'i.
     *
     * @return Durum metni ve isRunning flag'i
     *         Örnek yanıt: {"status":"Çalışıyor: Bulk GET — gRPC testi...","running":true}
     */
    @GetMapping("/status")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getStatus() {
        return ResponseEntity.ok(Map.of(
                "status",  orchestrator.getCurrentStatus(),
                "running", orchestrator.isRunning(),
                "hasResults", orchestrator.getLastReport() != null
        ));
    }

    /**
     * GET /benchmark/results
     * Son tamamlanan benchmark'ın JSON raporunu döner.
     *
     * @return 200 OK + BenchmarkReport JSON
     *         204 No Content: Henüz benchmark çalıştırılmadı
     */
    @GetMapping("/results")
    @ResponseBody
    public ResponseEntity<BenchmarkReport> getResults() {
        BenchmarkReport report = orchestrator.getLastReport();

        if (report == null) {
            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.ok(report);
    }
}