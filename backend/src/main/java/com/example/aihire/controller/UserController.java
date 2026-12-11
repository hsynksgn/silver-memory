package com.example.aihire.controller;

import com.example.aihire.dto.request.UpdateConsentsRequest;
import com.example.aihire.dto.response.UserDataExportResponse;
import com.example.aihire.dto.response.UserResponse;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.service.ConsentService;
import com.example.aihire.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Oturum açmış kullanıcının profili ve KVKK veri hakları (Bölüm 6.11, Bölüm 8).
 */
@RestController
@RequestMapping("/api/users/me")
@Tag(name = "Profil ve veri hakları")
public class UserController {

    private final UserService userService;
    private final ConsentService consentService;

    public UserController(UserService userService, ConsentService consentService) {
        this.userService = userService;
        this.consentService = consentService;
    }

    @GetMapping
    @Operation(summary = "Profil bilgisi")
    public UserResponse me(@AuthenticationPrincipal UserPrincipal principal) {
        return userService.getProfile(principal.id());
    }

    /** Profil CV'si (PDF): vektörleştirilir ve ilan önerilerinde kullanılır. */
    @PostMapping(path = "/cv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Profil CV'si yükle")
    public UserResponse uploadCv(@AuthenticationPrincipal UserPrincipal principal,
                                 @RequestParam("file") MultipartFile file) {
        return userService.uploadProfileCv(principal, file);
    }

    @PatchMapping("/consents")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Yetenek havuzu rızasını güncelle")
    public UserResponse updateConsents(@AuthenticationPrincipal UserPrincipal principal,
                                       @Valid @RequestBody UpdateConsentsRequest request) {
        return consentService.updateConsents(principal, request);
    }

    /** KVKK erişim hakkı: kullanıcının verileri JSON olarak. */
    @GetMapping("/data-export")
    @Operation(summary = "Verilerimi dışa aktar")
    public UserDataExportResponse exportData(@AuthenticationPrincipal UserPrincipal principal) {
        return consentService.exportData(principal);
    }

    /** KVKK silme hakkı: hesap ve ilişkili tüm veriler kalıcı olarak silinir. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Hesabımı ve verilerimi sil")
    public void deleteAccount(@AuthenticationPrincipal UserPrincipal principal) {
        consentService.deleteAccount(principal);
    }
}
