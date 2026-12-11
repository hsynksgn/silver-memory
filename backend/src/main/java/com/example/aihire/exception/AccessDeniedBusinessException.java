package com.example.aihire.exception;

/**
 * Kullanıcı kimliği doğrulanmış ama bu işlemi yapmaya yetkisi yok (403).
 * <p>
 * Not: Başka bir kullanıcının KAYDINA erişim denemelerinde bu değil,
 * {@link ResourceNotFoundException} kullanılır (kaydın varlığı sızdırılmasın diye).
 */
public class AccessDeniedBusinessException extends ApiException {

    public AccessDeniedBusinessException(String message) {
        super(ErrorCode.ACCESS_DENIED, message);
    }
}
