package com.example.aihire.security;

import com.example.aihire.dto.response.ErrorResponse;
import com.example.aihire.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Güvenlik filtrelerinden (401, 403, 429) standart {@link ErrorResponse} JSON'u yazar.
 * <p>
 * Bu hatalar DispatcherServlet'e ulaşmadan filtre zincirinde oluştuğu için
 * {@code GlobalExceptionHandler} onları göremez; istemci yine de aynı biçimi almalıdır.
 */
public class SecurityErrorWriter {

    private final JsonMapper jsonMapper;

    public SecurityErrorWriter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public void write(HttpServletRequest request, HttpServletResponse response, ErrorCode code) throws IOException {
        write(request, response, code, null);
    }

    public void write(HttpServletRequest request, HttpServletResponse response, ErrorCode code, String message)
            throws IOException {
        if (response.isCommitted()) {
            return;
        }
        ErrorResponse body = ErrorResponse.of(code, message, request.getRequestURI(), null);
        response.setStatus(code.getStatus().value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(jsonMapper.writeValueAsString(body));
        response.getWriter().flush();
    }
}
