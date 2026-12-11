package com.example.aihire.config;

import com.example.aihire.enums.UserRole;
import com.example.aihire.service.AuthService;
import com.example.aihire.service.JobPostingService;
import com.example.aihire.support.AbstractServiceIntegrationTest;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Demo veri: yalnızca dev profilinde yüklenir, şifre yoksa hiçbir şey eklemez, ikinci çalıştırmada tekrar eklemez.
 */
class DataInitializerIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private AuthService authService;
    @Autowired
    private JobPostingService jobPostingService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ApplicationContext context;
    @Autowired
    private Validator validator;

    @Test
    @DisplayName("dev profili dışında DataInitializer bean'i oluşturulmaz")
    void notLoadedOutsideDev() {
        assertThat(context.getBeansOfType(DataInitializer.class)).isEmpty();
    }

    @Test
    @DisplayName("Şifre verilirse demo İK, demo aday ve 3 ilan eklenir; ikinci çalıştırma tekrar eklemez")
    void seedsOnce() {
        DataInitializer initializer =
                new DataInitializer(authService, jobPostingService, userRepository, validator, "Demo1234");

        initializer.run(null);
        initializer.run(null);

        assertThat(userRepository.count()).isEqualTo(2);
        assertThat(jobPostingRepository.count()).isEqualTo(3);
        var recruiter = userRepository.findAuthByEmail(DataInitializer.RECRUITER_EMAIL).orElseThrow();
        assertThat(recruiter.getRole()).isEqualTo(UserRole.RECRUITER);
        assertThat(passwordEncoder.matches("Demo1234", recruiter.getPassword())).isTrue(); // hash'lenmiş
        assertThat(userRepository.findAuthByEmail(DataInitializer.CANDIDATE_EMAIL)).isPresent();
    }

    @Test
    @DisplayName("Şifre boşsa demo veri eklenmez")
    void skipsWithoutPassword() {
        new DataInitializer(authService, jobPostingService, userRepository, validator, " ").run(null);

        assertThat(userRepository.count()).isZero();
        assertThat(jobPostingRepository.count()).isZero();
    }

    @Test
    @DisplayName("Şifre kayıt kurallarına uymuyorsa (kısa veya rakamsız) demo veri eklenmez")
    void skipsWeakPassword() {
        new DataInitializer(authService, jobPostingService, userRepository, validator, "1").run(null);
        new DataInitializer(authService, jobPostingService, userRepository, validator, "sadeceharf").run(null);

        assertThat(userRepository.count()).isZero();
        assertThat(jobPostingRepository.count()).isZero();
    }
}
