package com.isakatirci.rest_grpc_performance_compare.benchmark.model;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * BenchmarkScenario — Benchmark test senaryolarının enum tanımı.
 *
 * Her senaryo, REST ve gRPC arasındaki farklı bir performans boyutunu ölçer.
 * Aynı senaryo her iki protokol için de çalıştırılır, böylece elma-elma kıyası yapılır.
 */
public enum BenchmarkScenario {

    /**
     * Tek öğe okuma — Latency (gecikme süresi) ölçümü.
     *
     * Amacı: Protokol connection overhead'ini ve serializasyon farkını ölçmek.
     * Beklenen sonuç: gRPC, HTTP/2 binary framing sayesinde daha düşük latency gösterir.
     * Her iterasyon için GET /api/v1/products/{id} veya gRPC GetProduct çağrısı yapılır.
     */
    SINGLE_GET_LATENCY("Tek Ürün GET (Latency)"),

    /**
     * 1000 öğeli liste okuma — Throughput + payload boyutu ölçümü.
     *
     * Amacı: Serialization/deserialization hızı ve network transfer boyutunu kıyaslamak.
     * Beklenen sonuç: Protobuf binary format, JSON'a göre ~60-70% daha küçük payload → belirgin hız farkı.
     * Her iterasyon için GET /api/v1/products (tüm liste) veya gRPC ListProducts çağrısı yapılır.
     */
    BULK_LIST_THROUGHPUT("1000 Ürün Listesi (Throughput)"),

    /**
     * Yeni kayıt oluşturma — Write performansı ölçümü.
     *
     * Amacı: POST/create operasyonunda request + response boyutu ve hızını kıyaslamak.
     * Beklenen sonuç: gRPC, daha küçük request payload + HTTP/2 avantajıyla öne geçer.
     * Her iterasyon için POST /api/v1/products veya gRPC CreateProduct çağrısı yapılır.
     */
    POST_CREATE_WRITE("Yeni Ürün Oluşturma (Write)"),

    /**
     * Eşzamanlı istekler — Concurrency ve multiplexing ölçümü.
     *
     * Amacı: HTTP/2 stream multiplexing'in, HTTP/1.1'e göre avantajını ölçmek.
     * HTTP/1.1: Her request kendi TCP bağlantısını birleştirir → head-of-line blocking.
     * HTTP/2: Tüm request'ler tek bağlantı üzerinde stream'lere bölünür → multiplexing.
     * 50 thread eşzamanlı başlatılır, hepsi aynı anda istek gönderir.
     * Beklenen sonuç: gRPC concurrent senaryoda en büyük TPS avantajını gösterir.
     */
    CONCURRENT_REQUESTS("50 Eşzamanlı İstek (Concurrency)");

    /** Kullanıcı arayüzünde gösterilecek Türkçe açıklama */
    private final String displayName;

    BenchmarkScenario(String displayName) {
        this.displayName = displayName;
    }

    /**
     * @JsonValue: Jackson bu enum'u serialize ederken direkt displayName string'ini kullanır.
     * Örn: SINGLE_GET_LATENCY → "Tek Ürün GET (Latency)"
     * JavaScript tarafında comp.scenario doğrudan string olarak gelir.
     */
    @JsonValue
    public String getDisplayName() {
        return displayName;
    }
}