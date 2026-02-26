package com.isakatirci.rest_grpc_performance_compare.domain;

import lombok.Builder;
import lombok.Value;

/**
 * Product — Uygulamanın temel domain entity'si.
 *
 * SOLID — Single Responsibility Principle:
 * Bu sınıf yalnızca "bir ürünün veri modelini" temsil eder.
 * Serializasyon, persistence veya business logic içermez.
 *
 * @Value (Lombok): Tüm alanlar final, tüm getter'lar otomatik üretilir.
 * Immutable (değiştirilemez) nesne → thread-safe, side-effect yok.
 * Concurrent benchmark testlerinde race condition riski sıfır.
 *
 * @Builder (Lombok): Fluent builder pattern — okunabilir nesne oluşturma.
 * Örnek: Product.builder().id(1L).name("Laptop").price(15000.0).build()
 */
@Value
@Builder
public class Product {

    /** Benzersiz ürün kimliği — repository tarafından AtomicLong ile üretilir */
    Long   id;

    /** Ürün adı — benchmark payload'ına string veri katkısı */
    String name;

    /** Fiyat (TL) — double → Protobuf'ta 8 byte, JSON'da değişken boyut */
    Double price;

    /** Kategori — string alan, payload boyutunu artırır */
    String category;

    /** Stok miktarı — int32 Protobuf, JSON'da int */
    Integer stock;

    /** Açıklama — uzun string, payload farkını belirginleştirir */
    String description;
}