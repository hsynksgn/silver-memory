package com.example.aihire.mapper;

import com.example.aihire.dto.response.InterviewSessionResponse;
import com.example.aihire.dto.response.InterviewTurnResponse;
import com.example.aihire.dto.response.TurnFeedbackDto;
import com.example.aihire.entity.InterviewSession;
import com.example.aihire.entity.InterviewTurn;
import com.example.aihire.entity.json.TurnFeedback;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Mülakat oturumu ve turlarını API yanıtına çevirir.
 * {@link #toSessionResponse} turları okuduğu için oturum turlarıyla birlikte yüklenmiş olmalıdır
 * (InterviewSessionRepository.findDetailById).
 */
@Component
public class InterviewMapper {

    public InterviewSessionResponse toSessionResponse(InterviewSession session) {
        List<InterviewTurnResponse> turns = session.getTurns().stream()
                .map(this::toTurnResponse)
                .toList();
        return new InterviewSessionResponse(
                session.getId(),
                session.getApplication().getId(),
                session.getStatus(),
                session.getCurrentDifficulty(),
                session.getCurrentTurn(),
                session.getOverallScore(),
                session.getSummaryFeedback(),
                session.isSharedWithRecruiter(),
                session.getStartedAt(),
                session.getCompletedAt(),
                session.getExpiresAt(),
                turns);
    }

    public InterviewTurnResponse toTurnResponse(InterviewTurn turn) {
        return new InterviewTurnResponse(
                turn.getTurnNumber(),
                turn.getDifficulty(),
                turn.getReferencedCvProject(),
                turn.getQuestionText(),
                turn.getCandidateAnswer(),
                turn.getAiScore(),
                toFeedbackDto(turn.getAiFeedback()),
                turn.getAskedAt(),
                turn.getAnsweredAt(),
                turn.getTimeSpentSeconds());
    }

    /** Entity'deki geri bildirimi DTO'ya çevirir; cevaplanmamış turda null döner. */
    public TurnFeedbackDto toFeedbackDto(TurnFeedback feedback) {
        if (feedback == null) {
            return null;
        }
        return new TurnFeedbackDto(
                feedback.correctPoints() == null ? List.of() : List.copyOf(feedback.correctPoints()),
                feedback.missedConcepts() == null ? List.of() : List.copyOf(feedback.missedConcepts()),
                feedback.idealApproach());
    }

    /** AI'dan gelen geri bildirim DTO'sunu entity'de saklanacak biçime çevirir. */
    public TurnFeedback toFeedbackEntity(TurnFeedbackDto dto) {
        if (dto == null) {
            return null;
        }
        return new TurnFeedback(dto.correctPoints(), dto.missedConcepts(), dto.idealApproach());
    }
}
