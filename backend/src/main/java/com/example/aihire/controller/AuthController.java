package com.example.aihire.controller;

import com.example.aihire.dto.request.LoginRequest;
import com.example.aihire.dto.request.RegisterRequest;
import com.example.aihire.dto.response.AuthResponse;
import com.example.aihire.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Kimlik uçları (Bölüm 8, Kimlik & Profil). Herkese açıktır; IP başına dakikada 10 istekle sınırlıdır.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Kimlik")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** Kayıt: KVKK rızası zorunlu, yetenek havuzu rızası isteğe bağlı (yalnızca aday). Yanıtta JWT döner. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Kayıt ol")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /** Giriş: e-posta + şifre → JWT. */
    @PostMapping("/login")
    @Operation(summary = "Giriş yap")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }
}
