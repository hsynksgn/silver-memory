package com.example.aihire.config;

import com.example.aihire.dto.request.CreateJobRequest;
import com.example.aihire.dto.request.RegisterRequest;
import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.service.AuthService;
import com.example.aihire.service.JobPostingService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Yerel geliştirme için örnek veri: bir demo İK, bir demo aday ve üç aktif ilan.
 * <p>
 * Yalnızca {@code dev} profilinde çalışır. Demo şifresi koda yazılmaz; {@code DEMO_PASSWORD} ortam değişkeninden
 * okunur; boşsa veya kayıt kurallarına uymuyorsa örnek veri eklenmez. Demo İK zaten varsa hiçbir şey yapılmaz
 * (her açılışta tekrar eklenmez).
 * Kayıt ve ilan oluşturma gerçek servisler üzerinden yapılır; böylece şifre hash'lenir ve ilan vektörleri üretilir.
 */
@Component
@Profile("dev")
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    static final String RECRUITER_EMAIL = "demo-ik@aihire.local";
    static final String CANDIDATE_EMAIL = "demo-aday@aihire.local";

    private final AuthService authService;
    private final JobPostingService jobPostingService;
    private final UserRepository userRepository;
    private final Validator validator;
    private final String demoPassword;

    public DataInitializer(AuthService authService, JobPostingService jobPostingService, UserRepository userRepository,
                           Validator validator, @Value("${app.demo.password:}") String demoPassword) {
        this.authService = authService;
        this.jobPostingService = jobPostingService;
        this.userRepository = userRepository;
        this.validator = validator;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (demoPassword == null || demoPassword.isBlank()) {
            log.info("DEMO_PASSWORD tanımlı değil; demo kullanıcılar ve ilanlar eklenmedi");
            return;
        }
        if (userRepository.existsByEmail(RECRUITER_EMAIL)) {
            log.info("Demo veri zaten mevcut; tekrar eklenmedi");
            return;
        }
        RegisterRequest recruiterRequest = new RegisterRequest("Demo İK Uzmanı", RECRUITER_EMAIL, demoPassword,
                UserRole.RECRUITER, "İnsan Kaynakları Uzmanı", true, false);
        RegisterRequest candidateRequest = new RegisterRequest("Demo Aday", CANDIDATE_EMAIL, demoPassword,
                UserRole.CANDIDATE, "Yazılım Geliştirici", true, true);
        // Servis doğrudan çağrıldığı için controller'daki @Valid burada yok; kayıt ucuyla aynı kurallar
        // (şifre en az 8 karakter, harf + rakam) elle uygulanır. Zayıf şifreyle demo hesap açılmaz.
        Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(recruiterRequest);
        if (!violations.isEmpty()) {
            log.warn("DEMO_PASSWORD kayıt kurallarına uymuyor ({}); demo veri eklenmedi",
                    violations.stream().map(ConstraintViolation::getMessage).sorted().toList());
            return;
        }
        Long recruiterId = authService.register(recruiterRequest).user().id();
        authService.register(candidateRequest);

        UserPrincipal recruiter = userRepository.findAuthById(recruiterId).map(UserPrincipal::from).orElseThrow();
        for (CreateJobRequest job : demoJobs()) {
            jobPostingService.create(recruiter, job);
        }
        log.info("Demo veri eklendi: {} (İK), {} (aday), {} ilan", RECRUITER_EMAIL, CANDIDATE_EMAIL, demoJobs().size());
    }

    static List<CreateJobRequest> demoJobs() {
        return List.of(
                new CreateJobRequest("Java Backend Geliştirici", "Demo Teknoloji A.Ş.",
                        "Spring Boot ile REST API geliştirecek, PostgreSQL veritabanı tasarımında görev alacak ve "
                                + "Docker ile servisleri paketleyecek bir geliştirici arıyoruz.",
                        List.of("Java", "Spring Boot", "PostgreSQL", "Docker"), 2),
                new CreateJobRequest("React Frontend Geliştirici", "Demo Yazılım Ltd.",
                        "TypeScript ve React ile kullanıcı arayüzleri geliştirecek, REST API'lerle entegrasyon yapacak "
                                + "ve bileşen testleri yazacak bir geliştirici arıyoruz.",
                        List.of("React", "TypeScript", "REST", "Jest"), 1),
                new CreateJobRequest("Stajyer Yazılım Geliştirici", "Demo Teknoloji A.Ş.",
                        "Java veya Python bilgisi olan, Git kullanabilen ve öğrenmeye açık stajyer arkadaş arıyoruz.",
                        List.of("Java", "Python", "Git", "SQL"), 0));
    }
}
