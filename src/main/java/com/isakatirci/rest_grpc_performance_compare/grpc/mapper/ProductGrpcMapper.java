package com.isakatirci.rest_grpc_performance_compare.grpc.mapper;

import com.isakatirci.rest_grpc_performance_compare.domain.Product;
import com.isakatirci.rest_grpc_performance_compare.grpc.generated.ProductMessage;
import com.isakatirci.rest_grpc_performance_compare.grpc.generated.ProductListMessage;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * ProductGrpcMapper — Domain ↔ Protobuf mesaj dönüşüm katmanı.
 *
 * REST mapper'ın gRPC karşılığı.
 * Domain entity'lerini Protobuf generated sınıflarına dönüştürür.
 *
 * Dönüşüm hızı neden önemli?
 * Benchmark sırasında her RPC çağrısında bu dönüşüm yapılır.
 * Protobuf builder pattern, Java reflection kullanmaz → çok hızlı.
 * Jackson'ın JSON serializasyonu reflection-based → daha yavaş.
 * Bu fark, benchmark sonuçlarına yansıyan önemli bir etkendir.
 */
@Component
public class ProductGrpcMapper {

    /**
     * Domain → Protobuf mesaj dönüşümü.
     * gRPC service metotları yanıt dönerken bu metodu kullanır.
     *
     * Protobuf builder → immutable, thread-safe mesaj nesnesi üretir.
     * JSON serialization'ın aksine, alan adları wire-format'ta yer almaz —
     * sadece field numaraları (1, 2, 3...) iletilir. Bu, payload boyutunu dramatik
     * şekilde küçültür.
     *
     * @param product Domain entity
     * @return Protobuf mesajı (binary serializasyon için hazır)
     */
    public ProductMessage toProto(Product product) {
        return ProductMessage.newBuilder()
                .setId(product.getId())
                .setName(product.getName())
                .setPrice(product.getPrice())
                .setCategory(product.getCategory())
                .setStock(product.getStock())
                .setDescription(product.getDescription())
                .build();
    }

    /**
     * Protobuf mesaj → Domain dönüşümü.
     * gRPC CreateProduct RPC'sinde client'tan gelen mesajı domain'e çevirir.
     *
     * @param proto Protobuf mesajı
     * @return Domain entity (ID'siz)
     */
    public Product toDomain(com.isakatirci.rest_grpc_performance_compare.grpc.generated.CreateProductRequest proto) {
        return Product.builder()
                .name(proto.getName())
                .price(proto.getPrice())
                .category(proto.getCategory())
                .stock(proto.getStock())
                .description(proto.getDescription())
                .build();
    }

    /**
     * Domain listesi → Protobuf liste mesajı dönüşümü.
     * ListProducts RPC'sinde tüm products aynı anda iletilmek üzere paketlenir.
     *
     * Protobuf "repeated" alan → Java'da List olarak erişilir.
     * 1000 ürünlük liste JSON'da ~50-80KB iken Protobuf'ta ~15-25KB olur.
     *
     * @param products Domain listesi
     * @return Tek mesaj içinde paketlenmiş ürün listesi
     */
    public ProductListMessage toProtoList(List<Product> products) {
        ProductListMessage.Builder builder = ProductListMessage.newBuilder()
                .setTotal(products.size());

        // Her ürünü Protobuf mesajına dönüştür ve listeye ekle
        products.stream()
                .map(this::toProto)
                .forEach(builder::addProducts);

        return builder.build();
    }
}