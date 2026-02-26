package com.isakatirci.rest_grpc_performance_compare.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * AppConfig — Uygulama genelindeki konfigürasyonlar.
 *
 * @EnableAsync: @Async anotasyonunu aktive eder.
 * Bu olmadan BenchmarkOrchestrator'daki @Async metotları
 * senkron (blocking) olarak çalışır — UI'ı bloke eder.
 *
 * Özel ThreadPoolTaskExecutor ("benchmarkExecutor"):
 * Spring'in varsayılan async executor'ı yerine özel pool kullanıyoruz.
 * Neden? Benchmark uzun süren bir işlem — ayrı thread pool ile
 * uygulamanın diğer async işlemlerini etkilemez.
 */
@Configuration
@EnableAsync
public class AppConfig {

    /**
     * Benchmark görevleri için özel thread pool.
     *
     * - corePoolSize(2): Normalde 2 thread hazır tutulur
     * - maxPoolSize(4): Yoğun dönemde 4'e çıkabilir
     * - queueCapacity(1): Maksimum 1 bekleyen benchmark (çift-başlatmayı önler)
     * - threadNamePrefix: Log'larda "benchmark-" ile başlayan thread adı görünür
     *
     * BenchmarkOrchestrator.runBenchmark() bu executor'da çalışır.
     * @Async("benchmarkExecutor") ile eşleşir.
     */
    @Bean(name = "benchmarkExecutor")
    public Executor benchmarkExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(1);
        executor.setThreadNamePrefix("benchmark-");
        executor.initialize();
        return executor;
    }
}