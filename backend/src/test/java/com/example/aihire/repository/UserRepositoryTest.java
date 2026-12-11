package com.example.aihire.repository;

import com.example.aihire.entity.User;
import com.example.aihire.enums.UserRole;
import com.example.aihire.support.AbstractRepositoryTest;
import com.example.aihire.support.TestData;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * UserRepository ve users tablosu kurallarının testleri.
 */
class UserRepositoryTest extends AbstractRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("Kullanıcı kaydedilir ve e-postayla bulunur; zaman damgaları otomatik dolar")
    void savesAndFindsByEmail() {
        userRepository.saveAndFlush(TestData.user("aday@ornek.com", UserRole.CANDIDATE));
        entityManager.clear(); // önbelleği temizle: sonraki okuma gerçekten veritabanından gelsin

        User found = userRepository.findByEmail("aday@ornek.com").orElseThrow();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getRole()).isEqualTo(UserRole.CANDIDATE);
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isNotNull();
        assertThat(found.isTalentPoolConsent()).isFalse(); // varsayılan: havuz rızası yok
        assertThat(userRepository.existsByEmail("aday@ornek.com")).isTrue();
        assertThat(userRepository.existsByEmail("yok@ornek.com")).isFalse();
    }

    @Test
    @DisplayName("Aynı e-postayla ikinci kullanıcı kaydedilemez (uk_users_email)")
    void rejectsDuplicateEmail() {
        userRepository.saveAndFlush(TestData.user("ayni@ornek.com", UserRole.CANDIDATE));

        assertThatThrownBy(() -> userRepository.saveAndFlush(TestData.user("ayni@ornek.com", UserRole.RECRUITER)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("768 boyutlu profil vektörü veritabanına yazılıp aynen geri okunur")
    void persistsProfileEmbedding() {
        User user = TestData.user("vektor@ornek.com", UserRole.CANDIDATE);
        user.setProfileEmbedding(TestData.mix(3, 7, 0.8f));
        Long id = userRepository.saveAndFlush(user).getId();
        entityManager.clear();

        float[] reloaded = userRepository.findById(id).orElseThrow().getProfileEmbedding();

        assertThat(reloaded).hasSize(768);
        assertThat(reloaded).containsExactly(TestData.mix(3, 7, 0.8f), org.assertj.core.data.Offset.offset(1e-6f));
    }
}
