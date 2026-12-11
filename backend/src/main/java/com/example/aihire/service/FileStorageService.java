package com.example.aihire.service;

/**
 * Orijinal CV PDF'lerinin saklandığı depo.
 * <p>
 * Arayüz olarak tanımlanır; şu an yerel diskte ({@link LocalFileStorageService}) saklanır,
 * ileride MinIO / S3'e geçmek için yalnızca yeni bir uygulama yazmak yeterlidir.
 * Anahtarlar sunucu tarafından üretilen UUID'lerdir; kullanıcının verdiği dosya adı ASLA yol olarak kullanılmaz.
 */
public interface FileStorageService {

    /**
     * Dosyayı saklar.
     *
     * @return veritabanına yazılacak anahtar (örn. {@code 3f2a...-....pdf})
     */
    String store(byte[] content);

    /**
     * Dosyayı okur.
     *
     * @throws com.example.aihire.exception.ResourceNotFoundException dosya yoksa
     */
    byte[] load(String key);

    /** Dosyayı siler; dosya zaten yoksa sessizce geçer. */
    void delete(String key);
}
