package com.example.aihire.security;

import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.time.Duration;
import java.util.Objects;

/**
 * Tek bir rate limit kuralı: hangi uç, ne kadar istek, hangi süre, kime göre sayılır.
 * <p>
 * Örnek: {@code POST /api/auth/login} → 10 istek / dakika, IP başına.
 * Yol kalıbı Spring'in {@link PathPattern} sözdizimini kullanır ({@code *} = tek yol parçası).
 */
public final class RateLimitRule {

    /** Kotanın kime göre tutulduğu. */
    public enum KeyType {
        /** İstemci IP adresi (giriş/kayıt gibi kimliksiz uçlar için). */
        IP,
        /** Oturum açmış kullanıcının id'si. */
        USER
    }

    private final String name;
    private final HttpMethod method;
    private final PathPattern pattern;
    private final long capacity;
    private final Duration period;
    private final KeyType keyType;

    private RateLimitRule(String name, HttpMethod method, String pathPattern, long capacity, Duration period, KeyType keyType) {
        if (capacity < 1 || period == null || period.isZero() || period.isNegative()) {
            throw new IllegalArgumentException("Rate limit kapasitesi ve süresi pozitif olmalı: " + name);
        }
        this.name = Objects.requireNonNull(name);
        this.method = Objects.requireNonNull(method);
        this.pattern = PathPatternParser.defaultInstance.parse(pathPattern);
        this.capacity = capacity;
        this.period = period;
        this.keyType = Objects.requireNonNull(keyType);
    }

    public static RateLimitRule of(String name, HttpMethod method, String pathPattern,
                                   long capacity, Duration period, KeyType keyType) {
        return new RateLimitRule(name, method, pathPattern, capacity, period, keyType);
    }

    /** İstek bu kurala uyuyor mu? (HTTP metodu ve yol, context path hariç) */
    public boolean matches(String httpMethod, String path) {
        return method.matches(httpMethod) && pattern.matches(PathContainer.parsePath(path));
    }

    public String name() {
        return name;
    }

    public long capacity() {
        return capacity;
    }

    public Duration period() {
        return period;
    }

    public KeyType keyType() {
        return keyType;
    }

    @Override
    public String toString() {
        return name + "[" + method + " " + pattern.getPatternString() + " " + capacity + "/" + period + " " + keyType + "]";
    }
}
