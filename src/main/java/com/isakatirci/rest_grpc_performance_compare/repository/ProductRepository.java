package com.isakatirci.rest_grpc_performance_compare.repository;

import com.isakatirci.rest_grpc_performance_compare.domain.Product;

import java.util.List;
import java.util.Optional;

/**
 * ProductRepository — Repository pattern interface.
 *
 * SOLID — Dependency Inversion Principle:
 * Üst katmanlar (Service) bu abstraction'a bağımlıdır,
 * concrete implementasyon'a (InMemory, JPA, Redis vb.) değil.
 * Implementasyonu değiştirmek service kodunu hiç etkilemez.
 *
 * SOLID — Interface Segregation Principle:
 * Sadece gerçekten kullanılan operasyonlar tanımlandı.
 * Kullanılmayan metotlar interface'i şişirmez.
 */
public interface ProductRepository {

    /**
     * ID'ye göre ürün getirir.
     * @param id Ürün kimliği
     * @return Bulunan ürün veya boş Optional
     */
    Optional<Product> findById(Long id);

    /**
     * Tüm ürünleri getirir.
     * Bulk throughput benchmark için kullanılır.
     * @return Değiştirilemez ürün listesi
     */
    List<Product> findAll();

    /**
     * Yeni ürün kaydeder ve otomatik ID atanmış halini döner.
     * @param product Kaydedilecek ürün (id null olabilir)
     * @return Kayıt edilmiş ürün (id dolu)
     */
    Product save(Product product);

    /**
     * Toplam ürün sayısını döner.
     * @return Kayıt adedi
     */
    long count();
}