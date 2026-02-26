package com.isakatirci.rest_grpc_performance_compare.rest.controller;

import com.isakatirci.rest_grpc_performance_compare.domain.Product;
import com.isakatirci.rest_grpc_performance_compare.rest.dto.ProductRequestDto;
import com.isakatirci.rest_grpc_performance_compare.rest.dto.ProductResponseDto;
import com.isakatirci.rest_grpc_performance_compare.rest.mapper.ProductRestMapper;
import com.isakatirci.rest_grpc_performance_compare.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * ProductRestController — REST API katmanı.
 *
 * Bu controller, benchmark sırasında gRPC ile karşılaştırılacak
 * REST endpoint'lerini sağlar. Tomcat üzerinde HTTP/1.1 + JSON protokolü.
 *
 * Karşılaştırma noktaları:
 * ┌─────────────────────┬──────────────────────────────┬──────────────────────┐
 * │ Özellik             │ REST (bu controller)         │ gRPC                 │
 * ├─────────────────────┼──────────────────────────────┼──────────────────────┤
 * │ Protokol            │ HTTP/1.1                     │ HTTP/2               │
 * │ Serializasyon       │ JSON (text, verbose)         │ Protobuf (binary)    │
 * │ Payload boyutu      │ Büyük                        │ ~60-70% daha küçük   │
 * │ Multiplexing        │ Yok (connection per req)     │ Var (tek bağlantı)   │
 * │ Header sıkıştırma   │ Yok                          │ HPACK sıkıştırma     │
 * └─────────────────────┴──────────────────────────────┴──────────────────────┘
 *
 * @RestController: @Controller + @ResponseBody — JSON yanıt otomatik
 * @RequestMapping: Tüm endpoint'ler /api/v1/products altında
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductRestController {

    private final ProductService    productService;
    private final ProductRestMapper productRestMapper;

    /**
     * GET /api/v1/products/{id}
     * Benchmark: Single GET latency testi için kullanılır.
     *
     * HTTP 200 OK  → Ürün bulundu
     * HTTP 404     → Ürün bulunamadı
     */
    @GetMapping("/{id}")
    public ResponseEntity<ProductResponseDto> getProduct(@PathVariable Long id) {
        return productService.findById(id)
                .map(productRestMapper::toResponseDto)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * GET /api/v1/products
     * Benchmark: Bulk throughput + payload size testi için kullanılır.
     *
     * 1000 ürünlük JSON yanıt ~50-80 KB olur.
     * gRPC karşılığı aynı 1000 ürünü ~15-25 KB'da iletir.
     * Bu fark throughput benchmark'ta net biçimde gözlemlenir.
     */
    @GetMapping
    public ResponseEntity<List<ProductResponseDto>> listProducts() {
        List<ProductResponseDto> products = productRestMapper.toResponseDtoList(
                productService.findAll()
        );
        return ResponseEntity.ok(products);
    }

    /**
     * POST /api/v1/products
     * Benchmark: Write (POST create) performansı testi için kullanılır.
     *
     * HTTP 201 Created → Ürün başarıyla oluşturuldu
     */
    @PostMapping
    public ResponseEntity<ProductResponseDto> createProduct(
            @RequestBody ProductRequestDto requestDto) {

        Product product    = productRestMapper.toDomain(requestDto);
        Product saved      = productService.create(product);
        ProductResponseDto response = productRestMapper.toResponseDto(saved);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * GET /api/v1/products/count
     * Toplam ürün sayısını döner — dashboard bilgi paneli için.
     */
    @GetMapping("/count")
    public ResponseEntity<Long> getCount() {
        return ResponseEntity.ok(productService.count());
    }
}