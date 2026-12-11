package com.example.aihire.mapper;

import com.example.aihire.dto.response.ApplicationDetailResponse;
import com.example.aihire.dto.response.ApplicationResponse;
import com.example.aihire.dto.response.BatchUploadResponse;
import com.example.aihire.dto.response.CandidateComparisonDto;
import com.example.aihire.dto.response.RoadmapWeekDto;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.BatchUploadItem;
import com.example.aihire.entity.json.RoadmapWeek;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Başvuru entity'sini çeşitli API yanıtlarına çevirir.
 * <p>
 * DİKKAT: {@link #toResponse} ve {@link #toDetail} ilanın başlığını okur; bu yüzden çağrılmadan önce
 * başvurunun ilanı yüklenmiş olmalıdır (JOIN FETCH veya @EntityGraph). Aksi halde open-in-view
 * kapalı olduğu için transaction dışında LazyInitializationException oluşur.
 */
@Component
public class ApplicationMapper {

    /** Liste görünümü için özet. */
    public ApplicationResponse toResponse(Application app) {
        return new ApplicationResponse(
                app.getId(),
                app.getJob().getId(),
                app.getJob().getTitle(),
                app.getJob().getCompanyName(),
                app.getSource(),
                candidateId(app),
                app.getCandidateFullName(),
                app.getStatus(),
                app.getAiMatchScore(),
                app.isSuspiciousScore(),
                app.getErrorMessage(),
                app.getAppliedAt(),
                app.getAnalyzedAt());
    }

    /** Detay görünümü: AI analizinin tamamı. */
    public ApplicationDetailResponse toDetail(Application app) {
        return new ApplicationDetailResponse(
                app.getId(),
                app.getJob().getId(),
                app.getJob().getTitle(),
                app.getJob().getCompanyName(),
                app.getSource(),
                candidateId(app),
                app.getCandidateFullName(),
                app.getCandidateEmail(),
                app.getStatus(),
                app.getAiMatchScore(),
                app.getAiScoreRationale(),
                nullSafe(app.getAiMatchedSkills()),
                nullSafe(app.getAiStrengths()),
                nullSafe(app.getAiMissingSkills()),
                app.getAiSummary(),
                toRoadmapDtos(app.getCareerRoadmap()),
                nullSafe(app.getProjectVerificationQuestions()),
                app.isSuspiciousScore(),
                app.getErrorMessage(),
                app.getAnalysisAttempts(),
                app.getAppliedAt(),
                app.getAnalyzedAt(),
                app.getDecidedAt());
    }

    /** Karşılaştırma matrisinin bir satırı (ilan bilgisi gerekmez). */
    public CandidateComparisonDto toComparison(Application app) {
        return new CandidateComparisonDto(
                app.getId(),
                app.getCandidateFullName(),
                app.getSource(),
                app.getStatus(),
                app.getAiMatchScore(),
                app.getAiScoreRationale(),
                nullSafe(app.getAiMatchedSkills()),
                nullSafe(app.getAiMissingSkills()),
                nullSafe(app.getAiStrengths()),
                nullSafe(app.getProjectVerificationQuestions()),
                app.isSuspiciousScore());
    }

    /**
     * Toplu yüklemedeki dosya sonucu. Başvuru oluştuysa analiz durumu ve skor başvurudan alınır;
     * hata mesajı önce dosyanınki (okunamadı / tekrar), yoksa analizinki gösterilir.
     */
    public BatchUploadResponse.BatchItemResponse toBatchItem(BatchUploadItem item) {
        Application app = item.getApplication();
        return new BatchUploadResponse.BatchItemResponse(
                item.getId(),
                item.getFileName(),
                item.getStatus(),
                app != null ? app.getId() : null,
                app != null ? app.getCandidateFullName() : null,
                app != null ? app.getStatus() : null,
                app != null ? app.getAiMatchScore() : null,
                item.getErrorMessage() != null ? item.getErrorMessage() : (app != null ? app.getErrorMessage() : null));
    }

    /** Entity'deki yol haritası haftalarını yanıt DTO'suna çevirir. */
    public List<RoadmapWeekDto> toRoadmapDtos(List<RoadmapWeek> weeks) {
        if (weeks == null) {
            return List.of();
        }
        return weeks.stream()
                .map(w -> new RoadmapWeekDto(w.weekNumber(), w.focusTopic(), w.actionableTask(), w.expectedOutcome()))
                .toList();
    }

    /** AI sonucundaki yol haritasını entity'de saklanacak biçime çevirir. */
    public List<RoadmapWeek> toRoadmapEntities(List<RoadmapWeekDto> weeks) {
        if (weeks == null) {
            return List.of();
        }
        return weeks.stream()
                .map(w -> new RoadmapWeek(w.weekNumber(), w.focusTopic(), w.actionableTask(), w.expectedOutcome()))
                .toList();
    }

    /** Aday nesnesinin yalnızca id'si okunur (lazy proxy'yi başlatmaz). İK yüklemelerinde null döner. */
    private static Long candidateId(Application app) {
        return app.getCandidate() != null ? app.getCandidate().getId() : null;
    }

    /** Analiz bitmemiş başvurularda null olan listeleri istemci için boş listeye çevirir. */
    private static List<String> nullSafe(List<String> list) {
        return list == null ? List.of() : List.copyOf(list);
    }
}
