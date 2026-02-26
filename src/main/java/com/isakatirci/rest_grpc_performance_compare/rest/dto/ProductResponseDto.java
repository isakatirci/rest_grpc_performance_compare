package com.isakatirci.rest_grpc_performance_compare.rest.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * ProductResponseDto — REST API yanıt nesnesi (Data Transfer Object).
 *
 * DTO pattern: Domain entity (Product) ile dış API arasındaki köprü.
 * Avantajları:
 * 1) Domain model değişse API contract bozulmaz
 * 2) API'de gereksiz alanlar (password, audit fields vb.) gizlenebilir
 * 3) Jackson serializasyonu için @Data yeterli
 *
 * @Data (Lombok): getter + setter + equals + hashCode + toString üretir.
 * @Builder: fluent oluşturma için.
 * @NoArgsConstructor: Jackson deserializasyonu için zorunlu.
 * @AllArgsConstructor: @Builder ile birlikte çalışması için.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductResponseDto {

    private Long   id;
    private String name;
    private Double price;
    private String category;
    private Integer stock;
    private String description;
}