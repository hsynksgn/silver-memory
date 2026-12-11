package com.example.aihire.service;

import com.example.aihire.exception.ResourceNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static com.example.aihire.support.SecurityTestData.app;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Yerel dosya deposu testleri: kaydet/oku/sil ve yol hilesi koruması.
 */
class LocalFileStorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalFileStorageService storage() {
        var props = app(Duration.ofSeconds(60));
        var withPath = new com.example.aihire.config.AppProperties(props.ai(), props.cors(),
                new com.example.aihire.config.AppProperties.Storage(tempDir.resolve("cv").toString()),
                props.batch(), props.interview(), props.sse(), props.rateLimit());
        return new LocalFileStorageService(withPath);
    }

    @Test
    @DisplayName("Dosya UUID anahtarla kaydedilir, okunur ve silinir; geçici dosya kalmaz")
    void storeLoadDelete() throws Exception {
        LocalFileStorageService storage = storage();
        byte[] content = {1, 2, 3};

        String key = storage.store(content);

        assertThat(key).matches("[0-9a-f-]{36}\\.pdf");
        assertThat(storage.load(key)).containsExactly(1, 2, 3);
        try (var files = Files.list(tempDir.resolve("cv"))) {
            assertThat(files).hasSize(1);
        }
        storage.delete(key);
        assertThatThrownBy(() -> storage.load(key)).isInstanceOf(ResourceNotFoundException.class);
        storage.delete(key); // zaten silinmiş dosya hata vermez
    }

    @Test
    @DisplayName("UUID biçiminde olmayan anahtar (yol hilesi) reddedilir")
    void rejectsPathTraversal() {
        LocalFileStorageService storage = storage();

        assertThatThrownBy(() -> storage.load("../../etc/passwd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.load("cv.pdf")).isInstanceOf(IllegalArgumentException.class);
    }
}
