package com.example.aihire.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI dokümantasyonu.
 * <ul>
 *   <li>Arayüz: http://localhost:8080/swagger-ui.html</li>
 *   <li>JSON: http://localhost:8080/v3/api-docs</li>
 * </ul>
 * Yalnızca dev profilinde (veya {@code SWAGGER_ENABLED=true} ile) açıktır; üretimde iki adres de 404 döner.
 * Swagger UI'daki "Authorize" düğmesine giriş yanıtındaki token yapıştırılarak korumalı uçlar denenebilir.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    /** Swagger'daki güvenlik şemasının adı. */
    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI aiHireOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("AI-Hire & Interview Assistant API")
                        .version("v1")
                        .description("""
                                Yapay zekâ destekli işe alım ve teknik mülakat platformu.
                                Hatalar standart ErrorResponse biçiminde döner; istemci 'code' alanına göre karar vermelidir.
                                Liste uçları page, size (en fazla 100) ve sort parametrelerini destekler."""))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("POST /api/auth/login yanıtındaki token")))
                // Varsayılan olarak tüm uçlar token ister; herkese açık uçlar controller'da işaretlenir
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
