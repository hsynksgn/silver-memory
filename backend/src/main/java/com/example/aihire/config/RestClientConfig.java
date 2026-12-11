package com.example.aihire.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

/**
 * Google Gemini API'si için yapılandırılmış {@link RestClient}.
 * <ul>
 *   <li>Bağlantı zaman aşımı {@code gemini.connect-timeout} (5 sn), okuma zaman aşımı {@code gemini.read-timeout} (60 sn).</li>
 *   <li>API anahtarı URL'de ({@code ?key=}) DEĞİL, {@code x-goog-api-key} header'ında gönderilir;
 *       böylece erişim loglarına ve proxy kayıtlarına düşmez.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class RestClientConfig {

    /** Gemini'nin API anahtarı header'ı. */
    public static final String API_KEY_HEADER = "x-goog-api-key";

    @Bean
    public RestClient geminiRestClient(GeminiProperties properties) {
        return geminiRestClientBuilder(properties).build();
    }

    /**
     * Bean'in kullandığı builder. Testlerde {@code MockRestServiceServer.bindTo(builder)} ile
     * aynı ayarlara sahip ama sahte sunucuya giden bir istemci üretmek için de kullanılır.
     */
    public static RestClient.Builder geminiRestClientBuilder(GeminiProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.api().baseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
        // Mock modda anahtar boş olabilir; boş header gönderilmez
        if (StringUtils.hasText(properties.api().key())) {
            builder.defaultHeader(API_KEY_HEADER, properties.api().key());
        }
        return builder;
    }
}
