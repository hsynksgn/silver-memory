package com.example.aihire;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * AI-Hire & Interview Assistant uygulamasının giriş noktası.
 * <p>
 * {@code @SpringBootApplication}; bu paketi ve alt paketlerini tarayarak
 * controller, servis, repository ve yapılandırma sınıflarını otomatik bulur.
 */
@SpringBootApplication
public class AiHireApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiHireApplication.class, args);
    }
}
