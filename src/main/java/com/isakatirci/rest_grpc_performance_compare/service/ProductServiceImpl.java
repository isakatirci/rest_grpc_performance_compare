package com.isakatirci.rest_grpc_performance_compare.service;

import com.isakatirci.rest_grpc_performance_compare.domain.Product;
import com.isakatirci.rest_grpc_performance_compare.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * ProductServiceImpl — Business logic implementasyonu.
 *
 * SOLID — Single Responsibility Principle:
 * Sadece ürün business logic'ini yönetir.
 * HTTP veya gRPC protokol detaylarını bilmez.
 *
 * SOLID — Open/Closed Principle:
 * Yeni bir özellik (caching, validation vb.) decorator pattern ile
 * bu sınıfa dokunmadan eklenebilir.
 *
 * @Slf4j (Lombok): logger alanını otomatik oluşturur.
 * @RequiredArgsConstructor (Lombok): final alanlar için constructor injection.
 * Field injection (@Autowired) yerine constructor injection kullanılır —
 * test edilebilirlik ve immutability açısından best practice.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    /** Repository bağımlılığı — interface üzerinden enjekte, concrete'e değil */
    private final ProductRepository productRepository;

    @Override
    public Optional<Product> findById(Long id) {
        log.debug("Ürün aranıyor: id={}", id);
        return productRepository.findById(id);
    }

    @Override
    public List<Product> findAll() {
        log.debug("Tüm ürünler listeleniyor, toplam={}", productRepository.count());
        return productRepository.findAll();
    }

    @Override
    public Product create(Product product) {
        log.debug("Yeni ürün oluşturuluyor: name={}", product.getName());
        Product saved = productRepository.save(product);
        log.debug("Ürün oluşturuldu: id={}", saved.getId());
        return saved;
    }

    @Override
    public long count() {
        return productRepository.count();
    }
}