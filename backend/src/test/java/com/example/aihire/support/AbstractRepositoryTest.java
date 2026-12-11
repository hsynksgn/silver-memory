package com.example.aihire.support;

import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Tüm repository testlerinin ortak temel sınıfı.
 * <p>
 * Testler H2 gibi sahte bir veritabanında DEĞİL, gerçek PostgreSQL + pgvector üzerinde çalışır;
 * çünkü projenin kritik sorguları (vektör araması, jsonb, kısmi unique index, DISTINCT ON)
 * yalnızca PostgreSQL'de vardır.
 * <p>
 * Veritabanı iki yoldan sağlanır:
 * <ol>
 *   <li><b>Varsayılan:</b> Testcontainers, Docker'da {@code pgvector/pgvector:pg16} konteyneri başlatır.
 *       Bilgisayarında Docker Desktop açık olmalıdır.</li>
 *   <li><b>Docker yoksa:</b> {@code TEST_DB_URL} ortam değişkeni verilirse (örn.
 *       {@code jdbc:postgresql://localhost:5432/ai_hire_test}) konteyner başlatılmaz, o veritabanı kullanılır.
 *       Kullanıcı adı/şifre {@code TEST_DB_USERNAME} / {@code TEST_DB_PASSWORD} ile verilir.</li>
 * </ol>
 * {@code @DataJpaTest} her testi bir transaction içinde çalıştırır ve sonunda geri alır (rollback);
 * böylece testler birbirinin verisini görmez.
 */
// Docker da TEST_DB_URL de yoksa testler hata vermek yerine açıklayıcı mesajla atlanır.
// Bu koşul Spring bağlamı açılmadan ÖNCE değerlendirilir.
@ExtendWith(DatabaseAvailableCondition.class)
@DataJpaTest
// Spring'in veritabanını gömülü (embedded) bir veritabanıyla değiştirmesini engeller
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public abstract class AbstractRepositoryTest {

    /** pgvector eklentisi yüklü resmi PostgreSQL 16 imajı. */
    private static final DockerImageName PGVECTOR_IMAGE =
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres");

    /** Tüm test sınıfları aynı konteyneri paylaşır (her sınıf için yeniden başlatılmaz). */
    private static PostgreSQLContainer container;

    /** Test başlamadan önce veritabanı bağlantı bilgilerini Spring'e verir (tam bağlam testleri de kullanır; aynı konteyner paylaşılır). */
    @DynamicPropertySource
    public static void datasourceProperties(DynamicPropertyRegistry registry) {
        String externalUrl = System.getenv("TEST_DB_URL");
        if (externalUrl != null && !externalUrl.isBlank()) {
            // Harici veritabanı (Docker gerektirmez)
            registry.add("spring.datasource.url", () -> externalUrl);
            registry.add("spring.datasource.username", () -> envOrDefault("TEST_DB_USERNAME", "postgres"));
            registry.add("spring.datasource.password", () -> envOrDefault("TEST_DB_PASSWORD", "postgres"));
        } else {
            // Testcontainers ile geçici bir veritabanı
            PostgreSQLContainer db = startContainerOnce();
            registry.add("spring.datasource.url", db::getJdbcUrl);
            registry.add("spring.datasource.username", db::getUsername);
            registry.add("spring.datasource.password", db::getPassword);
        }
    }

    /** Konteyneri ilk çağrıda başlatır; sonraki çağrılarda aynı konteyneri döner. */
    private static synchronized PostgreSQLContainer startContainerOnce() {
        if (container == null) {
            container = new PostgreSQLContainer(PGVECTOR_IMAGE);
            container.start();
        }
        return container;
    }

    private static String envOrDefault(String name, String defaultValue) {
        String value = System.getenv(name);
        return (value == null || value.isBlank()) ? defaultValue : value;
    }
}
