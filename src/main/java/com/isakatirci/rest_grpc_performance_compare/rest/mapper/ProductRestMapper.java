package com.isakatirci.rest_grpc_performance_compare.rest.mapper;

import com.isakatirci.rest_grpc_performance_compare.domain.Product;
import com.isakatirci.rest_grpc_performance_compare.rest.dto.ProductRequestDto;
import com.isakatirci.rest_grpc_performance_compare.rest.dto.ProductResponseDto;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * ProductRestMapper — Domain ↔ DTO dönüşüm katmanı.
 *
 * Neden ayrı mapper sınıfı?
 * SOLID — Single Responsibility: Controller sadece HTTP protokolü yönetir,
 * dönüşüm mantığı bu sınıfta izole edilir.
 *
 * MapStruct gibi code-generator yerine manuel mapper:
 * - Harici bağımlılık eklenmeden temiz kod
 * - Dönüşüm mantığı şeffaf ve okunabilir
 * - Test edilebilirlik: mock gerektirmez
 *
 * @Component: Spring IoC container'a kaydeder, controller'a inject edilir.
 */
@Component
public class ProductRestMapper {

    /**
     * Domain → Response DTO dönüşümü.
     * Her REST GET yanıtında kullanılır.
     *
     * @param product Domain entity
     * @return Serialize edilecek DTO
     */
    public ProductResponseDto toResponseDto(Product product) {
        return ProductResponseDto.builder()
                .id(product.getId())
                .name(product.getName())
                .price(product.getPrice())
                .category(product.getCategory())
                .stock(product.getStock())
                .description(product.getDescription())
                .build();
    }

    /**
     * Request DTO → Domain dönüşümü.
     * REST POST isteğinde kullanılır.
     * ID alınmaz — repository tarafından atanır.
     *
     * @param requestDto Client'tan gelen istek
     * @return ID'siz domain nesnesi
     */
    public Product toDomain(ProductRequestDto requestDto) {
        return Product.builder()
                .name(requestDto.getName())
                .price(requestDto.getPrice())
                .category(requestDto.getCategory())
                .stock(requestDto.getStock())
                .description(requestDto.getDescription())
                .build();
    }

    /**
     * Domain listesi → DTO listesi toplu dönüşüm.
     * Bulk GET endpoint'inde kullanılır (1000 ürün benchmark).
     * Stream + Collectors.toList() → fonksiyonel, okunabilir.
     *
     * @param products Domain listesi
     * @return DTO listesi
     */
    public List<ProductResponseDto> toResponseDtoList(List<Product> products) {
        return products.stream()
                .map(this::toResponseDto)
                .collect(Collectors.toList());
    }
}