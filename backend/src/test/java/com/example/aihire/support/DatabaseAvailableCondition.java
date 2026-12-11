package com.example.aihire.support;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.testcontainers.DockerClientFactory;

/**
 * Veritabanı testlerinin çalışabilmesi için bir PostgreSQL kaynağı olup olmadığını kontrol eden JUnit koşulu.
 * <p>
 * Kaynak yoksa testler HATA vermek yerine açıklayıcı bir mesajla ATLANIR (skipped).
 * Böylece Docker kapalıyken 30+ anlamsız "ApplicationContext failure" hatası yerine
 * tek ve net bir uyarı görülür.
 * <p>
 * Kaynak sayılan durumlar:
 * <ol>
 *   <li>{@code TEST_DB_URL} ortam değişkeni verilmiş (harici PostgreSQL), veya</li>
 *   <li>Docker çalışıyor (Testcontainers konteyner başlatabilir).</li>
 * </ol>
 * CI ortamında testlerin sessizce atlanmasını istemiyorsan {@code REQUIRE_DB_TESTS=true} ver:
 * bu durumda kaynak yoksa testler atlanmaz, Testcontainers'ın kendi hatasıyla başarısız olur.
 */
public class DatabaseAvailableCondition implements ExecutionCondition {

    /** Docker kontrolü bir kez yapılır; her test sınıfı için tekrar sorgulanmaz. */
    private static volatile Boolean dockerAvailable;

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        if (isSet("TEST_DB_URL")) {
            return ConditionEvaluationResult.enabled("TEST_DB_URL ile harici veritabanı kullanılıyor");
        }
        if (isDockerAvailable()) {
            return ConditionEvaluationResult.enabled("Docker bulundu, Testcontainers kullanılacak");
        }
        if ("true".equalsIgnoreCase(System.getenv("REQUIRE_DB_TESTS"))) {
            // CI: atlamak yerine çalıştır, Testcontainers hatası görünür olsun
            return ConditionEvaluationResult.enabled("REQUIRE_DB_TESTS=true: veritabanı testleri zorunlu");
        }
        return ConditionEvaluationResult.disabled(
                "Veritabanı testleri ATLANDI: Docker bulunamadı ve TEST_DB_URL verilmedi. "
                        + "Docker Desktop'ı başlatıp 'docker version' komutunun çalıştığını kontrol edin "
                        + "veya pgvector eklentili bir PostgreSQL için TEST_DB_URL verin.");
    }

    private static boolean isDockerAvailable() {
        if (dockerAvailable == null) {
            synchronized (DatabaseAvailableCondition.class) {
                if (dockerAvailable == null) {
                    boolean available;
                    try {
                        available = DockerClientFactory.instance().isDockerAvailable();
                    } catch (RuntimeException e) {
                        available = false;
                    }
                    dockerAvailable = available;
                }
            }
        }
        return dockerAvailable;
    }

    private static boolean isSet(String name) {
        String value = System.getenv(name);
        return value != null && !value.isBlank();
    }
}
