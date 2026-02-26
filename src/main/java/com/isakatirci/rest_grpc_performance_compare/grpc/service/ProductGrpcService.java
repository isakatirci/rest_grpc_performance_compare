package com.isakatirci.rest_grpc_performance_compare.grpc.service;

import com.isakatirci.rest_grpc_performance_compare.domain.Product;
import com.isakatirci.rest_grpc_performance_compare.grpc.generated.*;
import com.isakatirci.rest_grpc_performance_compare.grpc.mapper.ProductGrpcMapper;
import com.isakatirci.rest_grpc_performance_compare.service.ProductService;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

import java.util.List;
import java.util.Optional;

/**
 * ProductGrpcService — gRPC servis implementasyonu.
 *
 * @GrpcService: Bu sınıfı grpc-spring-boot-starter'a kaydeder.
 * Netty gRPC server (port 9090) bu sınıfı otomatik olarak
 * ilgili RPC path'e bağlar.
 *
 * extends ProductServiceGrpc.ProductServiceImplBase:
 * protoc + grpc-java plugin tarafından product.proto'dan üretilen
 * abstract base class. Override edilecek metotlar burada tanımlanmış.
 *
 * REST controller ile karşılaştırma:
 * ┌──────────────────────────────────────────────────────────────────────┐
 * │ REST: HTTP Request  → JSON deserialize → Service → JSON serialize   │
 * │ gRPC: Protobuf bin. → Protobuf decode  → Service → Protobuf encode  │
 * │                                                                       │
 * │ Binary → Binary dönüşüm çok daha hızlı ve küçük payload             │
 * └──────────────────────────────────────────────────────────────────────┘
 *
 * StreamObserver pattern: gRPC'nin callback-based response modeli.
 * Hem unary (tek yanıt) hem streaming (çok yanıt) için kullanılır.
 * Bu örnekte tüm metotlar unary RPC.
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class ProductGrpcService extends ProductServiceGrpc.ProductServiceImplBase {

    /** Aynı business logic — REST ile ortak, protokol bağımsız */
    private final ProductService     productService;
    private final ProductGrpcMapper  grpcMapper;

    /**
     * GetProduct RPC — Tek ürün getir.
     *
     * REST karşılığı: GET /api/v1/products/{id}
     *
     * gRPC'de hata yönetimi HTTP status code değil, gRPC Status kodu kullanır.
     *   Status.NOT_FOUND → HTTP 404 eşdeğeri
     *   Status.INTERNAL  → HTTP 500 eşdeğeri
     *
     * @param request       Client'tan gelen GetProductRequest Protobuf mesajı
     * @param responseObserver Yanıt veya hata göndermek için callback arayüzü
     */
    @Override
    public void getProduct(GetProductRequest request,
                           StreamObserver<ProductMessage> responseObserver) {

        log.debug("gRPC GetProduct çağrıldı: id={}", request.getId());

        Optional<Product> product = productService.findById(request.getId());

        if (product.isEmpty()) {
            // gRPC hata modeli: HTTP 404 yerine Status.NOT_FOUND
            responseObserver.onError(
                    Status.NOT_FOUND
                            .withDescription("Ürün bulunamadı: id=" + request.getId())
                            .asRuntimeException()
            );
            return;
        }

        // Başarılı yanıt: Domain → Protobuf dönüşüm ve gönderim
        responseObserver.onNext(grpcMapper.toProto(product.get()));
        responseObserver.onCompleted(); // RPC'nin bittiğini bildir
    }

    /**
     * ListProducts RPC — Tüm ürünleri getir.
     *
     * REST karşılığı: GET /api/v1/products
     *
     * 1000 ürünlük veri:
     * - REST/JSON:    ~50-80 KB text payload + HTTP/1.1 header overhead
     * - gRPC/Protobuf: ~15-25 KB binary payload + HTTP/2 HPACK headers
     *
     * Bu fark, bulk throughput benchmark'ında en belirgin şekilde gözlemlenir.
     *
     * @param request       İstekte filtre yok, tüm ürünler döner
     * @param responseObserver Tek ProductListMessage yanıtı için gönderim arayüzü
     */
    @Override
    public void listProducts(ListProductsRequest request,
                             StreamObserver<ProductListMessage> responseObserver) {

        log.debug("gRPC ListProducts çağrıldı");

        List<Product> products = productService.findAll();

        // 1000 ürünü tek bir Protobuf mesajına paketleyip gönder
        responseObserver.onNext(grpcMapper.toProtoList(products));
        responseObserver.onCompleted();
    }

    /**
     * CreateProduct RPC — Yeni ürün oluştur.
     *
     * REST karşılığı: POST /api/v1/products
     *
     * Write (POST) operasyonunda gRPC avantajı:
     * - Request payload Protobuf ile gelir → daha küçük
     * - Response payload Protobuf ile döner → daha küçük
     * - HTTP/2 üzerinde request + response roundtrip daha hızlı
     *
     * @param request       Yeni ürün bilgilerini taşıyan Protobuf mesajı
     * @param responseObserver Kaydedilen ürünü döndürmek için gönderim arayüzü
     */
    @Override
    public void createProduct(CreateProductRequest request,
                              StreamObserver<ProductMessage> responseObserver) {

        log.debug("gRPC CreateProduct çağrıldı: name={}", request.getName());

        // Protobuf request → Domain dönüşümü
        Product product = grpcMapper.toDomain(request);

        // Business logic (her iki protokolde ortak)
        Product saved = productService.create(product);

        // Domain → Protobuf yanıt dönüşümü ve gönderim
        responseObserver.onNext(grpcMapper.toProto(saved));
        responseObserver.onCompleted();
    }
}