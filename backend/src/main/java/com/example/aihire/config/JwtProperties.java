package com.example.aihire.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * {@code jwt.*} ayarları.
 *
 * @param secret     HMAC imzalama anahtarı ({@code JWT_SECRET}); en az 32 bayt olmalıdır
 * @param expiration token geçerlilik süresi; sade sayı verilirse milisaniye kabul edilir
 *                   ({@code jwt.expiration=86400000} = 24 saat)
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
        String secret,
        @DefaultValue("24h") Duration expiration
) {

    /** Sırrın loglara veya hata mesajlarına düşmemesi için toString maskelenir. */
    @Override
    public String toString() {
        return "JwtProperties[secret=***, expiration=" + expiration + "]";
    }
}
