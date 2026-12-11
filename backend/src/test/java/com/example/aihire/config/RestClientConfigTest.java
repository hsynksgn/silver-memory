package com.example.aihire.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static com.example.aihire.support.SecurityTestData.gemini;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParamCount;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Gemini RestClient'ının taban adres ve header ayarlarını MockRestServiceServer ile doğrular.
 */
class RestClientConfigTest {

    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta";

    @Test
    @DisplayName("API anahtarı URL'de değil x-goog-api-key header'ında gönderilir")
    void apiKeyInHeader() {
        RestClient.Builder builder = RestClientConfig.geminiRestClientBuilder(gemini("test-anahtar", "model"));
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE + "/models/m:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(RestClientConfig.API_KEY_HEADER, "test-anahtar"))
                .andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
                .andExpect(queryParamCount(0))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));

        String body = builder.build().post().uri("/models/m:generateContent").body("{}").retrieve().body(String.class);

        assertThat(body).contains("ok");
        server.verify();
    }

    @Test
    @DisplayName("Anahtar boşsa (mock mod) boş header gönderilmez")
    void noHeaderWithoutKey() {
        RestClient.Builder builder = RestClientConfig.geminiRestClientBuilder(gemini("", "model"));
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE + "/models"))
                .andExpect(headerDoesNotExist(RestClientConfig.API_KEY_HEADER))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        builder.build().get().uri("/models").retrieve().toBodilessEntity();

        server.verify();
    }
}
