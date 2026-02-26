package com.isakatirci.rest_grpc_performance_compare.rest.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * ProductRequestDto — REST API'ye gelen yeni ürün oluşturma isteği.
 *
 * ID alınmaz — server tarafta otomatik atanır (auto-increment pattern).
 * Bu, REST best practice'ine uygundur: client ID belirlemez.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductRequestDto {

    private String  name;
    private Double  price;
    private String  category;
    private Integer stock;
    private String  description;
}