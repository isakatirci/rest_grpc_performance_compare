package com.isakatirci.rest_grpc_performance_compare.service;

import com.isakatirci.rest_grpc_performance_compare.domain.Product;

import java.util.List;
import java.util.Optional;

/**
 * ProductService — Business logic interface.
 *
 * SOLID — Dependency Inversion Principle:
 * REST controller ve gRPC service bu interface'e bağımlıdır.
 * Her iki iletişim protokolü (REST + gRPC) aynı business logic'i kullanır.
 * Bu mimari, "protokol" ile "iş mantığı"nı birbirinden ayırır —
 * Clean Architecture'ın core prensibi.
 */
public interface ProductService {

    /**
     * ID'ye göre ürün getirir.
     * @param id Ürün kimliği
     * @return Bulunan ürün veya boş Optional
     */
    Optional<Product> findById(Long id);

    /**
     * Tüm ürünleri getirir.
     * @return Tüm ürünlerin değiştirilemez listesi
     */
    List<Product> findAll();

    /**
     * Yeni ürün oluşturur.
     * @param product ID'siz ürün modeli
     * @return ID atanmış, kaydedilmiş ürün
     */
    Product create(Product product);

    /**
     * Toplam ürün sayısını döner.
     * @return Kayıt adedi
     */
    long count();
}