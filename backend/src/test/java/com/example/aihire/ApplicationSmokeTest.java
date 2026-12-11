package com.example.aihire;

import com.example.aihire.support.AbstractRepositoryTest;
import com.example.aihire.support.DatabaseAvailableCondition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static com.example.aihire.support.SecurityTestData.TEST_JWT_SECRET;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Duman testi: tüm uygulama bağlamı (güvenlik, cache, async, resilience, OpenAPI, Flyway, JPA)
 * gerçek PostgreSQL ile birlikte açılabiliyor mu?
 * Bean'ler arasındaki uyumsuzluklar dilim testlerinde görünmez; ilk burada yakalanır.
 */
@ExtendWith(DatabaseAvailableCondition.class)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "jwt.secret=" + TEST_JWT_SECRET,
        "ai.mock.enabled=true"
})
class ApplicationSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        AbstractRepositoryTest.datasourceProperties(registry);
    }

    @Test
    @DisplayName("Uygulama açılır; sağlık ucu açık, Swagger varsayılan (üretim) ayarda kapalı, korumalı uçlar 401")
    void contextStarts() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        // Üretim varsayılanı: API dokümantasyonu dışarıya açılmaz
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
