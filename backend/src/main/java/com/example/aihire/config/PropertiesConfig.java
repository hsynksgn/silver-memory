package com.example.aihire.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Tip güvenli ayar sınıflarını (record) Spring'e tanıtır.
 * <p>
 * Tarama ({@code @ConfigurationPropertiesScan}) yerine açık liste kullanılır; böylece
 * dilim testleri ({@code @WebMvcTest} vb.) yalnızca ihtiyaç duyduklarında bu sınıfı import eder.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({
        AppProperties.class,
        JwtProperties.class,
        GeminiProperties.class,
        AiProperties.class
})
public class PropertiesConfig {
}
