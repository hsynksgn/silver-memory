package com.example.aihire.config;

import com.example.aihire.exception.AiDeadlineExceededException;
import com.example.aihire.exception.ExternalAiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Yeniden deneme kararının spesifikasyonla (yalnızca 429, 500, 503 ve zaman aşımı) uyumunu doğrular.
 */
class TransientAiFailurePredicateTest {

    @Test
    @DisplayName("429, 500, 503, zaman aşımı ve geçici AI hatası yeniden denenir")
    void transientFailures() {
        assertThat(TransientAiFailurePredicate.isTransient(HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "", null, null, null))).isTrue();
        assertThat(TransientAiFailurePredicate.isTransient(HttpServerErrorException.create(HttpStatus.INTERNAL_SERVER_ERROR, "", null, null, null))).isTrue();
        assertThat(TransientAiFailurePredicate.isTransient(HttpServerErrorException.create(HttpStatus.SERVICE_UNAVAILABLE, "", null, null, null))).isTrue();
        assertThat(TransientAiFailurePredicate.isTransient(new ResourceAccessException("zaman aşımı", new SocketTimeoutException()))).isTrue();
        assertThat(new TransientAiFailurePredicate().shouldRetry(null, new ExternalAiException("x", true, null))).isTrue();
    }

    @Test
    @DisplayName("400, 401, 404, 502, kalıcı AI hatası ve diğer hatalar yeniden denenmez")
    void permanentFailures() {
        assertThat(TransientAiFailurePredicate.isTransient(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "", null, null, null))).isFalse();
        assertThat(TransientAiFailurePredicate.isTransient(HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "", null, null, null))).isFalse();
        assertThat(TransientAiFailurePredicate.isTransient(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "", null, null, null))).isFalse();
        assertThat(TransientAiFailurePredicate.isTransient(HttpServerErrorException.create(HttpStatus.BAD_GATEWAY, "", null, null, null))).isFalse();
        assertThat(TransientAiFailurePredicate.isTransient(new ExternalAiException("x", false, null))).isFalse();
        assertThat(TransientAiFailurePredicate.isTransient(new IllegalStateException())).isFalse();
        // Süre sınırı doldu: geçici bir hatadır (503) ama yeniden denemek sınırı aşmak demektir
        assertThat(new TransientAiFailurePredicate().shouldRetry(null, new AiDeadlineExceededException())).isFalse();
    }
}
