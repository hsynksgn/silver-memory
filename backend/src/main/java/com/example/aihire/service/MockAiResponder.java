package com.example.aihire.service;

import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.dto.response.InterviewEvaluationResult;
import com.example.aihire.dto.response.InterviewQuestionResult;
import com.example.aihire.dto.response.RoadmapWeekDto;
import com.example.aihire.enums.DifficultyLevel;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * {@code ai.mock.enabled=true} iken Gemini yerine kullanılan deterministik sahte yanıtlar (Bölüm 6.5).
 * <p>
 * Sabit değer DÖNMEZ: skor, CV ile ilanın yetkinlik kesişiminden hesaplanır; mülakat puanı cevabın
 * uzunluğuna ve sorudaki kavramları içermesine göre değişir. Böylece uygulama internetsiz ve anahtarsız
 * uçtan uca denenebilir ve aynı girdi her zaman aynı çıktıyı verir (testler kararlı olur).
 * Üretilen yanıtlar gerçek yanıtlarla aynı doğrulamadan ({@link AiResponseValidator}) geçer.
 */
@Component
public class MockAiResponder {

    /** Serbest metin ilanlarda (hızlı analiz) yetkinlik çıkarmak için bilinen teknoloji adları. */
    private static final List<String> KNOWN_SKILLS = List.of(
            "Java", "Spring Boot", "Spring", "Hibernate", "JPA", "Kotlin", "Python", "Django", "FastAPI",
            "JavaScript", "TypeScript", "React", "Angular", "Vue", "Node.js", "Go", "C#", ".NET", "PHP",
            "SQL", "PostgreSQL", "MySQL", "MongoDB", "Redis", "Kafka", "RabbitMQ", "Elasticsearch",
            "Docker", "Kubernetes", "AWS", "Azure", "GCP", "Git", "CI/CD", "Jenkins", "Linux",
            "REST", "GraphQL", "Microservices", "JUnit", "Flutter", "Dart", "Swift");

    private static final Pattern PROJECT_LINE = Pattern.compile("(?iU).*\\b(proje|project|uygulama|sistem|platform)\\w*\\b.*");

    // =====================================================================
    // CV analizi
    // =====================================================================

    public AiAnalysisResult analyze(String maskedCv, JobContext job) {
        String cv = maskedCv == null ? "" : maskedCv;
        List<String> required = job.requiredSkills().isEmpty() ? skillsInText(job.description()) : job.requiredSkills();

        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String skill : required) {
            (containsSkill(cv, skill) ? matched : missing).add(skill);
        }
        // Yetkinlik çıkarılamayan serbest metin ilanda nötr bir skor verilir
        int score = required.isEmpty() ? 50 : (int) Math.round(100.0 * matched.size() / required.size());

        List<String> strengths = new ArrayList<>();
        matched.stream().limit(6).forEach(s -> strengths.add(s + " deneyimi CV'de yer alıyor"));
        if (strengths.size() < 2) {
            strengths.add("CV'de teknik projelere yer verilmiş");
        }
        if (strengths.size() < 2) {
            strengths.add("Deneyimler düzenli bir yapıda sunulmuş");
        }

        List<String> projects = projectLines(cv);
        String mainSkill = matched.isEmpty() ? (required.isEmpty() ? "kullandığınız teknolojiler" : required.getFirst()) : matched.getFirst();
        List<String> questions = List.of(
                "CV'nizdeki \"" + projectAt(projects, 0) + "\" çalışmasında " + mainSkill
                        + " ile ilgili aldığınız en önemli mimari karar neydi ve neden?",
                "\"" + projectAt(projects, 1) + "\" çalışmasında kullanıcı sayısı 10 katına çıksaydı sistemin hangi bölümü ilk zorlanırdı?",
                "\"" + projectAt(projects, 2) + "\" çalışmasında bir dış servis yanıt vermediğinde hatayı nasıl yönettiniz?");

        return new AiAnalysisResult(
                candidateName(cv),
                score,
                "Aranan " + required.size() + " yetkinliğin " + matched.size() + " tanesi CV'de bulundu. "
                        + "Skor bu orana göre hesaplandı (mock analiz).",
                matched,
                strengths,
                missing.stream().limit(8).toList(),
                "Adayın CV'si ilanla %" + score + " oranında örtüşüyor. "
                        + (missing.isEmpty() ? "Belirgin bir eksik yetkinlik görülmedi." : "Eksik yetkinlikler: " + String.join(", ", missing.stream().limit(8).toList()) + "."),
                roadmap(missing, matched),
                questions);
    }

    // =====================================================================
    // Mülakat
    // =====================================================================

    public InterviewQuestionResult firstQuestion(String maskedCv, JobContext job, DifficultyLevel difficulty) {
        return question(maskedCv, job, difficulty, 1);
    }

    public InterviewEvaluationResult evaluate(String maskedCv, JobContext job, int turnNumber, int totalTurns,
                                              DifficultyLevel difficulty, String question, String answer) {
        String text = answer == null ? "" : answer.strip();
        int words = text.isEmpty() ? 0 : text.split("\\s+").length;
        // Sorudaki uzun kelimelerin (kavramların) cevapta geçme oranı
        Set<String> concepts = keywords(question);
        long covered = concepts.stream().filter(c -> text.toLowerCase(Locale.ROOT).contains(c)).count();
        int keywordBonus = concepts.isEmpty() ? 0 : (int) Math.round(30.0 * covered / concepts.size());
        int score = Math.min(100, Math.min(70, words * 2) + keywordBonus);

        boolean last = turnNumber >= totalTurns;
        DifficultyLevel next = score >= 80 ? difficulty.harder() : score < 50 ? difficulty.easier() : difficulty;
        InterviewQuestionResult nextQuestion = last
                ? new InterviewQuestionResult("", "")
                : question(maskedCv, job, next, turnNumber + 1);

        return new InterviewEvaluationResult(
                score,
                words >= 20 ? List.of("Cevap konuyu yeterli ayrıntıyla ele alıyor") : List.of(),
                words < 20 ? List.of("Cevap daha fazla teknik ayrıntı ve gerekçe içermeli") : List.of(),
                "İdeal cevap, alınan kararı alternatifleriyle karşılaştırıp somut bir örnekle gerekçelendirir (mock değerlendirme).",
                nextQuestion,
                last ? "Mülakat tamamlandı. Cevaplar ortalama olarak " + (score >= 50 ? "yeterli" : "geliştirilmesi gereken")
                        + " düzeyde; gerekçelendirme ve ölçeklenme konularına odaklanmanız önerilir (mock değerlendirme)." : "");
    }

    private InterviewQuestionResult question(String maskedCv, JobContext job, DifficultyLevel difficulty, int turnNumber) {
        List<String> skills = job.requiredSkills().isEmpty() ? skillsInText(job.description()) : job.requiredSkills();
        String skill = skills.isEmpty() ? "kullandığınız teknoloji" : skills.get((turnNumber - 1) % skills.size());
        String project = projectAt(projectLines(maskedCv == null ? "" : maskedCv), turnNumber - 1);
        String text = switch (difficulty) {
            case EASY -> "\"" + project + "\" çalışmanızda " + skill + " kullanmayı neden seçtiniz?";
            case MEDIUM -> "\"" + project + "\" çalışmanızda " + skill + " yerine başka bir alternatif kullansaydınız neler değişirdi?";
            case HARD -> "\"" + project + "\" çalışmanızda " + skill + " katmanı yük altında hata verse veri tutarlılığını nasıl korurdunuz?";
        };
        return new InterviewQuestionResult(text, project);
    }

    // =====================================================================
    // Yardımcılar
    // =====================================================================

    private static List<RoadmapWeekDto> roadmap(List<String> missing, List<String> matched) {
        List<String> topics = new ArrayList<>(missing);
        matched.forEach(s -> topics.add("İleri seviye " + s));
        if (topics.isEmpty()) {
            topics.add("Sistem tasarımı temelleri");
        }
        List<RoadmapWeekDto> weeks = new ArrayList<>();
        for (int week = 1; week <= 4; week++) {
            String topic = topics.get((week - 1) % topics.size());
            weeks.add(new RoadmapWeekDto(week, topic,
                    topic + " konusunda küçük bir örnek proje geliştirip GitHub'a yükleyin.",
                    topic + " ile çalışan, testleri olan bir örnek uygulama."));
        }
        return weeks;
    }

    /** Serbest metinde geçen bilinen teknolojiler. */
    static List<String> skillsInText(String text) {
        if (text == null) {
            return List.of();
        }
        return KNOWN_SKILLS.stream().filter(skill -> containsSkill(text, skill)).toList();
    }

    /** Yetkinlik metinde ayrı bir kelime olarak geçiyor mu? ("Java", "JavaScript" içinde eşleşmez.) */
    static boolean containsSkill(String text, String skill) {
        Pattern pattern = Pattern.compile("(?iU)(?<![\\p{L}\\p{N}])" + Pattern.quote(skill.trim()) + "(?![\\p{L}\\p{N}])");
        return pattern.matcher(text).find();
    }

    private static List<String> projectLines(String cv) {
        return cv.lines()
                .map(String::strip)
                .filter(line -> line.length() >= 8 && PROJECT_LINE.matcher(line).matches())
                .map(line -> line.length() > 80 ? line.substring(0, 80) : line)
                .limit(5)
                .toList();
    }

    private static String projectAt(List<String> projects, int index) {
        return projects.isEmpty() ? "CV'nizdeki en kapsamlı proje" : projects.get(index % projects.size());
    }

    /** İlk satır 2-4 kelimelik, yalnızca harflerden oluşan bir ifadeyse ad sayılır. */
    private static String candidateName(String cv) {
        String first = cv.lines().map(String::strip).filter(l -> !l.isEmpty()).findFirst().orElse("");
        return first.length() <= 60 && first.matches("(?U)\\p{L}+(\\s+\\p{L}+){1,3}") ? first : "";
    }

    private static Set<String> keywords(String question) {
        Set<String> result = new LinkedHashSet<>();
        if (question == null) {
            return result;
        }
        for (String word : question.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}+#.]+")) {
            if (word.length() >= 5) {
                result.add(word);
            }
        }
        return result;
    }
}
