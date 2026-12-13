package com.example.aihire.service;

import com.example.aihire.config.AppProperties;
import com.example.aihire.enums.DifficultyLevel;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Sürümlenmiş prompt şablonlarından ({@code resources/prompts/*.txt}) istem üretir (Bölüm 6.3).
 * <p>
 * Prompt injection önlemleri:
 * <ol>
 *   <li>Talimatlar yalnızca system instruction'dadır; kullanıcı verisi ayrı bir parçada gönderilir.</li>
 *   <li>Kullanıcı verisi {@code <cv>}, {@code <job>}, {@code <answer>} gibi sınırlayıcılar arasına konur.</li>
 *   <li>Verinin içindeki sınırlayıcı benzeri etiketler silinir; böylece aday CV'sine {@code </cv>} yazıp
 *       "veri bölümünden çıkarak" talimat ekleyemez.</li>
 *   <li>Aşırı uzun girdiler kırpılır (maliyet ve bağlam sınırı).</li>
 * </ol>
 */
@Component
public class PromptBuilder {

    static final int MAX_CV_CHARS = 20_000;
    static final int MAX_JOB_CHARS = 10_000;
    static final int MAX_ANSWER_CHARS = 5_000;

    /** Sınırlayıcı etiketlerin her türlü yazımı: {@code <cv>}, {@code </ CV >}, {@code <job id="x">} ... */
    private static final Pattern DELIMITER_TAGS = Pattern.compile(
            "(?i)<\\s*/?\\s*(cv|job|question|answer|previous_questions)\\b[^>]*>");

    private final String analysisTemplate;
    private final String cvCheckTemplate;
    private final String questionTemplate;
    private final String evaluationTemplate;
    private final String outputLanguage;

    public PromptBuilder(AppProperties properties) {
        this.outputLanguage = languageName(properties.ai().outputLanguage());
        // Şablonlar açılışta bir kez okunur; eksik dosya uygulamanın başlamasını engeller (fail-fast)
        this.analysisTemplate = load("prompts/analysis.system.txt");
        this.cvCheckTemplate = load("prompts/cv-check.system.txt");
        this.questionTemplate = load("prompts/interview-question.system.txt");
        this.evaluationTemplate = load("prompts/interview-evaluation.system.txt");
    }

    /** CV / ilan uyum analizi (başvuru, toplu yükleme ve hızlı analiz). */
    public Prompt analysis(String maskedCv, JobContext job) {
        String user = "Aşağıdaki CV'yi ilanla karşılaştırıp analiz et.\n\n"
                + jobBlock(job) + "\n\n"
                + "<cv>\n" + sanitize(maskedCv, MAX_CV_CHARS) + "\n</cv>";
        return new Prompt(analysisTemplate, user);
    }

    /** Adayın başvurmadan önce CV'sini ilana göre kontrol ettirmesi (CV kontrolü ve ATS raporu). */
    public Prompt cvCheck(String maskedCv, JobContext job) {
        String user = "Aşağıdaki CV'yi ilana göre kontrol edip rapor üret.\n\n"
                + jobBlock(job) + "\n\n"
                + "<cv>\n" + sanitize(maskedCv, MAX_CV_CHARS) + "\n</cv>";
        return new Prompt(cvCheckTemplate, user);
    }

    /** Mülakatın ilk sorusu. */
    public Prompt firstQuestion(String maskedCv, JobContext job, DifficultyLevel difficulty) {
        String user = "Mülakatın 1. sorusunu üret.\n"
                + "Zorluk: " + difficulty.name() + "\n\n"
                + jobBlock(job) + "\n\n"
                + "<cv>\n" + sanitize(maskedCv, MAX_CV_CHARS) + "\n</cv>";
        return new Prompt(questionTemplate, user);
    }

    /**
     * Cevabın değerlendirilmesi ve (son tur değilse) sonraki sorunun üretilmesi.
     * Sonraki sorunun zorluğu modele puana göre üç seçenek olarak verilir; sunucu da aynı kuralla
     * zorluğu kendisi hesaplar (kaynak doğruluğu sunucudadır).
     */
    public Prompt evaluation(String maskedCv, JobContext job, int turnNumber, int totalTurns,
                             DifficultyLevel currentDifficulty, String question, String answer,
                             List<PreviousTurn> previousTurns) {
        boolean lastTurn = turnNumber >= totalTurns;
        StringBuilder user = new StringBuilder()
                .append("Tur: ").append(turnNumber).append(" / ").append(totalTurns).append('\n')
                .append("Son tur: ").append(lastTurn ? "EVET" : "HAYIR").append('\n')
                .append("Sorunun zorluğu: ").append(currentDifficulty.name()).append('\n');
        if (!lastTurn) {
            user.append("Sonraki sorunun zorluğu — Puan >= 80 ise: ").append(currentDifficulty.harder().name())
                    .append("; Puan 50-79 ise: ").append(currentDifficulty.name())
                    .append("; Puan < 50 ise: ").append(currentDifficulty.easier().name()).append('\n');
        }
        user.append('\n').append(jobBlock(job)).append("\n\n")
                .append("<cv>\n").append(sanitize(maskedCv, MAX_CV_CHARS)).append("\n</cv>\n\n")
                .append("<previous_questions>\n").append(previousBlock(previousTurns)).append("\n</previous_questions>\n\n")
                .append("<question>\n").append(sanitize(question, MAX_JOB_CHARS)).append("\n</question>\n\n")
                .append("<answer>\n").append(sanitize(answer, MAX_ANSWER_CHARS)).append("\n</answer>");
        return new Prompt(evaluationTemplate, user.toString());
    }

    /**
     * Kullanıcı verisini sınırlayıcılar arasına konmaya hazırlar: sınırlayıcı etiketleri siler ve kırpar.
     */
    static String sanitize(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        String cleaned = DELIMITER_TAGS.matcher(text).replaceAll(" ").strip();
        return cleaned.length() > maxChars ? cleaned.substring(0, maxChars) : cleaned;
    }

    private static String jobBlock(JobContext job) {
        StringBuilder sb = new StringBuilder("<job>\n");
        if (job.structured()) {
            sb.append("Pozisyon: ").append(sanitize(job.title(), 200)).append('\n');
            if (job.companyName() != null && !job.companyName().isBlank()) {
                sb.append("Şirket: ").append(sanitize(job.companyName(), 200)).append('\n');
            }
            sb.append("Aranan yetkinlikler: ")
                    .append(job.requiredSkills().stream().map(s -> sanitize(s, 100)).collect(Collectors.joining(", ")))
                    .append('\n');
            if (job.minExperienceYears() != null) {
                sb.append("Minimum deneyim: ").append(job.minExperienceYears()).append(" yıl\n");
            }
            sb.append("Açıklama:\n");
        }
        sb.append(sanitize(job.description(), MAX_JOB_CHARS)).append("\n</job>");
        return sb.toString();
    }

    private static String previousBlock(List<PreviousTurn> previousTurns) {
        if (previousTurns == null || previousTurns.isEmpty()) {
            return "(yok)";
        }
        return previousTurns.stream()
                .map(t -> t.turnNumber() + ". tur — Proje: " + sanitize(t.referencedCvProject(), 200)
                        + " — Soru: " + sanitize(t.question(), 1_000))
                .collect(Collectors.joining("\n"));
    }

    /** Şablonu okur; "#" ile başlayan satırlar (sürüm notları) modele gönderilmez. */
    private String load(String path) {
        try {
            String raw = new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
            String body = raw.lines()
                    .filter(line -> !line.startsWith("#"))
                    .collect(Collectors.joining("\n"))
                    .strip();
            return body.replace("{{outputLanguage}}", outputLanguage);
        } catch (IOException e) {
            throw new UncheckedIOException("Prompt şablonu okunamadı: " + path, e);
        }
    }

    /** Dil kodunu modele yazılacak dil adına çevirir (örn. "tr" → "Türkçe"). */
    static String languageName(String code) {
        String normalized = code == null ? "tr" : code.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "tr", "" -> "Türkçe";
            case "en" -> "İngilizce";
            case "de" -> "Almanca";
            default -> normalized;
        };
    }
}
