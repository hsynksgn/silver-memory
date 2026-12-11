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
 * Swagger açıldığında ({@code SWAGGER_ENABLED=true}, dev profilinin varsayılanı) dokümantasyon
 * giriş yapmadan okunabilir ve JWT güvenlik şemasını içerir.
 */
@ExtendWith(DatabaseAvailableCondition.class)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "jwt.secret=" + TEST_JWT_SECRET,
        "ai.mock.enabled=true",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=true"
})
class SwaggerEnabledSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        AbstractRepositoryTest.datasourceProperties(registry);
    }

    @Test
    @DisplayName("Swagger açıkken /v3/api-docs herkese açık ve bearer şeması tanımlı")
    void apiDocsAvailableWhenEnabled() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
    }
}
