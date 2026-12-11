package com.example.aihire.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code ai.*} ayarları.
 *
 * @param mock {@code ai.mock.enabled=true} iken dış API çağrılmaz; deterministik sahte yanıtlar üretilir
 */
@ConfigurationProperties(prefix = "ai")
public record AiProperties(@DefaultValue Mock mock) {

    public record Mock(@DefaultValue("false") boolean enabled) {
    }

    /** Kısa yol: mock mod açık mı? */
    public boolean mockEnabled() {
        return mock.enabled();
    }
}
