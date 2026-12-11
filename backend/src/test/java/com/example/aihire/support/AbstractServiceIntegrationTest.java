package com.example.aihire.support;

import com.example.aihire.config.AsyncConfig;
import com.example.aihire.config.CacheConfig;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.JobPostingRepository;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.service.GeminiService;
import com.example.aihire.service.SseNotificationService;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.function.BooleanSupplier;

import static com.example.aihire.support.SecurityTestData.TEST_JWT_SECRET;

/**
 * Servis entegrasyon testlerinin ortak temeli: tüm uygulama bağlamı + gerçek PostgreSQL (Testcontainers)
 * + mock AI ({@code ai.mock.enabled=true}; dış servis çağrılmaz).
 * <p>
 * Async analiz gerçek iş parçacığı havuzunda çalışır (üretimdeki gibi); testler {@link #awaitAnalysisIdle()} ile
 * kuyruğun boşalmasını bekler. Async işler kendi transaction'larında commit ettiği için test transaction'ı
 * geri alınamaz; bu yüzden her testten önce tablolar boşaltılır. Dosyalar geçici bir klasöre yazılır.
 */
@ExtendWith(DatabaseAvailableCondition.class)
@SpringBootTest
@TestPropertySource(properties = {
        "jwt.secret=" + TEST_JWT_SECRET,
        "ai.mock.enabled=true",
        "app.rate-limit.enabled=false"
})
public abstract class AbstractServiceIntegrationTest {

    private static final Path STORAGE = createStorage();

    @Autowired
    protected JdbcTemplate jdbcTemplate;
    @Autowired
    protected UserRepository userRepository;
    @Autowired
    protected JobPostingRepository jobPostingRepository;
    @Autowired
    private CacheManager cacheManager;
    @Autowired
    @Qualifier(AsyncConfig.ANALYSIS_EXECUTOR)
    private ThreadPoolTaskExecutor analysisExecutor;

    /** Gönderilen SSE olaylarını doğrulamak için (gerçek davranış korunur). */
    @MockitoSpyBean
    protected SseNotificationService sseNotificationService;

    /** Gerektiğinde AI hatası taklit etmek için (varsayılan: gerçek mock AI). */
    @MockitoSpyBean
    protected GeminiService geminiService;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        AbstractRepositoryTest.datasourceProperties(registry);
        registry.add("app.storage.path", STORAGE::toString);
    }

    /**
     * Testten önce VE sonra çalışır. Sonrası da gerekir: bu testler veriyi gerçekten commit eder ve aynı veritabanını
     * kullanan repository testleri ({@code @DataJpaTest}, boş tablo varsayar) sırada arkadan gelebilir.
     */
    @BeforeEach
    @AfterEach
    void cleanState() {
        awaitAnalysisIdle(); // önceki testin arka plan işi bu testin verisine yazmasın
        jdbcTemplate.execute("""
                TRUNCATE users, job_postings, batch_uploads, batch_upload_items, applications,
                         interview_sessions, interview_turns, ai_call_logs RESTART IDENTITY CASCADE
                """);
        List.of(CacheConfig.JOB_DETAILS, CacheConfig.JOB_STATS, CacheConfig.RECOMMENDED_JOBS)
                .forEach(name -> cacheManager.getCache(name).clear());
    }

    // ------------------------------------------------------------------ bekleme

    /** Analiz havuzunda çalışan ve kuyrukta bekleyen iş kalmayana kadar bekler (en fazla 20 sn). */
    protected void awaitAnalysisIdle() {
        ThreadPoolExecutor pool = analysisExecutor.getThreadPoolExecutor();
        // taskCount = kuyruktaki + çalışan + biten; eşitlik bekleyen iş kalmadığı anlamına gelir.
        // (getActiveCount kullanılmaz: iş kuyruktan alınıp henüz "aktif" sayılmadığı anda 0 görünebilir.)
        await(() -> pool.getTaskCount() == pool.getCompletedTaskCount(), "analiz kuyruğu boşalmadı");
    }

    /** Koşul sağlanana kadar bekler; arka plan işlerinin sonucunu doğrulamak için. */
    protected static void await(BooleanSupplier condition, String message) {
        long deadline = System.nanoTime() + 20_000_000_000L;
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Zaman aşımı: " + message);
            }
            Thread.onSpinWait();
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
    }

    // ------------------------------------------------------------------ veri

    protected User saveUser(String email, UserRole role, boolean poolConsent) {
        User user = TestData.user(email, role);
        user.setTalentPoolConsent(poolConsent);
        user.setTalentPoolConsentAt(poolConsent ? Instant.now() : null);
        return userRepository.save(user);
    }

    protected JobPosting saveJob(User recruiter, String title, List<String> skills) {
        JobPosting job = TestData.job(recruiter, title, null);
        job.setRequiredSkills(skills);
        return jobPostingRepository.save(job);
    }

    protected static UserPrincipal principal(User user) {
        return new UserPrincipal(user.getId(), user.getEmail(), user.getPassword(), user.getRole());
    }

    /** Benzersiz (her çağrıda farklı hash'li) CV PDF'i. */
    protected static MockMultipartFile cvFile(String name, String extraLine) {
        return new MockMultipartFile("file", name, "application/pdf",
                TestPdfs.pdf(1, TestPdfs.SAMPLE_CV + "\nNot: " + extraLine));
    }

    protected static long storedFileCount() {
        try (var files = Files.list(STORAGE)) {
            return files.filter(p -> p.toString().endsWith(".pdf")).count();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path createStorage() {
        try {
            return Files.createTempDirectory("aihire-test-" + UUID.randomUUID());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
