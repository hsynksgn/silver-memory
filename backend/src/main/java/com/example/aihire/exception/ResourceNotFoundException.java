package com.example.aihire.exception;

/**
 * İstenen kayıt yok veya isteği yapan kullanıcıya ait değil (404).
 * <p>
 * Sahiplik ihlallerinde de bu exception kullanılır; böylece başka bir kullanıcının
 * kaydının var olup olmadığı bile dışarı sızdırılmaz (IDOR koruması).
 */
public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String message) {
        super(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    /**
     * Standart mesajla exception üretir. Örnek: {@code of("Başvuru", 42)} -> "Başvuru bulunamadı: 42"
     */
    public static ResourceNotFoundException of(String resourceName, Object id) {
        return new ResourceNotFoundException(resourceName + " bulunamadı: " + id);
    }
}
