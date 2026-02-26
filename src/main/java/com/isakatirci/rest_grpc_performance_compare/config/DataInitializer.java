package com.isakatirci.rest_grpc_performance_compare.config;

import com.isakatirci.rest_grpc_performance_compare.domain.Product;
import com.isakatirci.rest_grpc_performance_compare.service.ProductService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * DataInitializer — Uygulama başlangıcında test verilerini yükler.
 *
 * @PostConstruct: Spring tüm bean'leri inject ettikten sonra, uygulama
 * dış dünyaya açılmadan önce bu metodu çalıştırır.
 * Bu aşamada 1000 ürün oluşturulur — bulk benchmark için yeterli veri hacmi.
 *
 * Neden 1000 ürün?
 * Bulk GET benchmark'ta 1000 ürünlük liste:
 *   - REST/JSON: ~50-80 KB payload
 *   - gRPC/Protobuf: ~15-25 KB payload (~60-70% daha küçük)
 * Bu fark throughput ve latency'de açıkça ölçülebilir.
 *
 * Veri çeşitliliği gerçekçi payload boyutu için önemli:
 * Farklı uzunluklarda string'ler, farklı fiyat aralıkları
 * ortalama gerçek dünya verisi simüle eder.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer {

    private static final int INITIAL_PRODUCT_COUNT = 1000;

    /** Ürün kategorileri — çeşitli string uzunlukları için */
    private static final String[] CATEGORIES = {
            "Elektronik", "Bilgisayar ve Tablet", "Telefon ve Aksesuar",
            "Ev Aletleri", "Giyim ve Moda", "Spor ve Outdoor",
            "Kitap ve Müzik", "Oyun ve Oyuncak", "Otomotiv",
            "Bahçe ve Yapı Market"
    };

    /** Ürün adı prefix'leri — gerçekçi isim üretimi için */
    private static final String[] PRODUCT_PREFIXES = {
            "Pro", "Ultra", "Smart", "Turbo", "Eco", "Max",
            "Mini", "Super", "Alpha", "Prime"
    };

    /** Ürün adı suffix'leri */
    private static final String[] PRODUCT_NAMES = {
            "Laptop", "Tablet", "Telefon", "Kulaklık", "Klavye",
            "Mouse", "Monitör", "Yazıcı", "Kamera", "Hoparlör",
            "Şarj Cihazı", "Kablo", "Çanta", "Stand", "Soğutucu"
    };

    private final ProductService productService;

    /**
     * Uygulama hazır olduğunda 1000 test ürünü oluşturur.
     * Her ürün farklı alan uzunlukları ile gerçekçi payload simüle eder.
     */
    @PostConstruct
    public void initializeTestData() {
        log.info("Test verileri yükleniyor... Hedef: {} ürün", INITIAL_PRODUCT_COUNT);

        for (int i = 1; i <= INITIAL_PRODUCT_COUNT; i++) {
            productService.create(buildProduct(i));
        }

        log.info("Test verileri hazır. Toplam ürün: {}", productService.count());
    }

    /**
     * Index numarasına göre deterministik ürün oluşturur.
     * Aynı index her zaman aynı ürünü üretir → tekrarlanabilir benchmark.
     *
     * @param index 1'den başlayan ürün sırası
     * @return Oluşturulan ürün (ID'siz — service tarafından ID atanır)
     */
    private Product buildProduct(int index) {
        String prefix   = PRODUCT_PREFIXES[index % PRODUCT_PREFIXES.length];
        String name     = PRODUCT_NAMES[index % PRODUCT_NAMES.length];
        String category = CATEGORIES[index % CATEGORIES.length];

        // Fiyat: 100 ile 50.000 TL arasında değişken fiyatlar
        double price = 100.0 + (index * 49.9 % 49900);

        // Stok: 0 ile 999 arasında
        int stock = index % 1000;

        // Açıklama: gerçekçi uzunlukta Türkçe metin
        // Uzun description, benchmark'ta payload boyutu farkını belirginleştirir
        String description = String.format(
                "%s %s - Yüksek kaliteli %s kategorisinde öne çıkan bu ürün, "
                        + "dayanıklı yapısı ve modern tasarımıyla dikkat çekmektedir. "
                        + "Ürün kodu: PRD-%05d. Garanti süresi: 2 yıl.",
                prefix, name, category, index
        );

        return Product.builder()
                .name(prefix + " " + name + " " + index)
                .price(Math.round(price * 100.0) / 100.0)
                .category(category)
                .stock(stock)
                .description(description)
                .build();
    }
}