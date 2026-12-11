package com.example.aihire.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Uygulama genelinde kullanılan saat.
 * <p>
 * Servisler {@code Instant.now()} yerine bu {@link Clock}'u kullanır; testlerde sabit veya
 * ileri sarılabilen bir saat verilerek süre dolumu (JWT, SSE ticket, mülakat oturumu) kolayca test edilir.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
