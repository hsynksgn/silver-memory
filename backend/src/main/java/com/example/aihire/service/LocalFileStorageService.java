package com.example.aihire.service;

import com.example.aihire.config.AppProperties;
import com.example.aihire.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * PDF'leri yerel diskte ({@code app.storage.path}, Docker'da {@code cv-storage} volume'ü) saklar.
 * <p>
 * Güvenlik: anahtar yalnızca {@code <uuid>.pdf} biçiminde olabilir; {@code ../} gibi yol hileleriyle
 * depolama klasörünün dışındaki dosyalara erişilemez.
 * Yazma önce geçici dosyaya yapılır, sonra yeniden adlandırılır; yarım yazılmış dosya hiçbir zaman görünmez.
 */
@Service
public class LocalFileStorageService implements FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorageService.class);

    /** Kabul edilen tek anahtar biçimi: küçük harf UUID + .pdf */
    private static final Pattern KEY_PATTERN =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.pdf");

    private final Path root;

    public LocalFileStorageService(AppProperties properties) {
        this.root = Path.of(properties.storage().path()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            // Klasör oluşturulamıyorsa uygulama CV kaydedemez; açılışta fark edilsin
            throw new IllegalStateException("CV depolama klasörü oluşturulamadı: " + root, e);
        }
    }

    @Override
    public String store(byte[] content) {
        String key = UUID.randomUUID() + ".pdf";
        Path target = resolve(key);
        try {
            Path temp = Files.createTempFile(root, "upload-", ".tmp");
            try {
                Files.write(temp, content);
                moveIntoPlace(temp, target);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("CV dosyası kaydedilemedi", e);
        }
        return key;
    }

    @Override
    public byte[] load(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (NoSuchFileException e) {
            throw new ResourceNotFoundException("CV dosyası bulunamadı.");
        } catch (IOException e) {
            throw new UncheckedIOException("CV dosyası okunamadı", e);
        }
    }

    @Override
    public void delete(String key) {
        if (key == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            // Silinemeyen dosya işlemi (örn. hesap silme) durdurmamalı; loglanır
            log.warn("CV dosyası silinemedi: {}", key, e);
        }
    }

    /** Anahtarı doğrulayıp depolama klasörü içindeki yola çevirir. */
    private Path resolve(String key) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalArgumentException("Geçersiz dosya anahtarı");
        }
        Path path = root.resolve(key).normalize();
        // Desen zaten engeller; ikinci bir güvence olarak klasör dışına çıkılmadığı kontrol edilir
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Geçersiz dosya anahtarı");
        }
        return path;
    }

    private static void moveIntoPlace(Path temp, Path target) throws IOException {
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
