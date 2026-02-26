package com.isakatirci.rest_grpc_performance_compare.repository;

import com.isakatirci.rest_grpc_performance_compare.domain.Product;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * InMemoryProductRepository — ConcurrentHashMap tabanlı bellek içi repository.
 *
 * Neden in-memory?
 * Benchmark'ın amacı gRPC vs REST protokol farkını ölçmek.
 * Gerçek bir DB kullanılsaydı disk/network I/O benchmark sonuçlarını
 * gölgelerdi. In-memory storage ile:
 *   - Saf protokol + serializasyon farkı ölçülür
 *   - Deterministik, tekrarlanabilir sonuçlar elde edilir
 *   - Harici bağımlılık (DB, Docker vb.) gerekmez
 *
 * Thread Safety:
 * ConcurrentHashMap → birden fazla thread eşzamanlı okuma/yazma güvenli.
 * AtomicLong      → race condition olmadan benzersiz ID üretimi.
 * Bu, 50 concurrent thread ile yapılan benchmark testlerinde önemli.
 */
@Repository
public class InMemoryProductRepository implements ProductRepository {

    /**
     * Ana veri yapısı: id → Product haritası.
     * ConcurrentHashMap, HashMap'in thread-safe versiyonu.
     * Tüm bucket'lara değil sadece hedef segment'e lock koyar → yüksek throughput.
     */
    private final Map<Long, Product> store = new ConcurrentHashMap<>();

    /**
     * Atomik ID üreticisi.
     * AtomicLong.incrementAndGet() → Synchronized block gerekmeden
     * benzersiz, artan ID üretir (lock-free CAS operasyonu).
     */
    private final AtomicLong idSequence = new AtomicLong(0);

    @Override
    public Optional<Product> findById(Long id) {
        // ConcurrentHashMap get() → lock-free read, O(1) karmaşıklık
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<Product> findAll() {
        // Yeni ArrayList kopyası dönerek dış dünyadan store izolasyonu sağlanır.
        // Caller'ın dönen listeyi modifiye etmesi store'u etkilemez.
        return Collections.unmodifiableList(new ArrayList<>(store.values()));
    }

    @Override
    public Product save(Product product) {
        // ID null ise yeni kayıt → auto-increment
        // ID dolu ise upsert (var olanın üzerine yaz)
        Long assignedId = (product.getId() != null)
                ? product.getId()
                : idSequence.incrementAndGet();

        // Immutable Product'ı yeni ID ile yeniden oluştur (Lombok @Builder toBuilder)
        Product savedProduct = Product.builder()
                .id(assignedId)
                .name(product.getName())
                .price(product.getPrice())
                .category(product.getCategory())
                .stock(product.getStock())
                .description(product.getDescription())
                .build();

        store.put(assignedId, savedProduct);
        return savedProduct;
    }

    @Override
    public long count() {
        return store.size();
    }
}