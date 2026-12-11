package com.example.aihire.statemachine;

import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static com.example.aihire.enums.ApplicationStatus.ANALYZED;
import static com.example.aihire.enums.ApplicationStatus.FAILED;
import static com.example.aihire.enums.ApplicationStatus.PROCESSING;
import static com.example.aihire.enums.ApplicationStatus.REJECTED;
import static com.example.aihire.enums.ApplicationStatus.SHORTLISTED;
import static com.example.aihire.enums.ApplicationStatus.WITHDRAWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Durum makinesinin spesifikasyondaki tabloyla birebir aynı davrandığını doğrular.
 * Test, tüm (taraf x mevcut durum x hedef durum) kombinasyonlarını tek tek dener (3 x 6 x 6 = 108 durum).
 */
class ApplicationStatusTransitionsTest {

    /** Beklenen izinli geçişler, spesifikasyon tablosundan bağımsız olarak "taraf:kaynak>hedef" biçiminde. */
    private static final Set<String> EXPECTED_ALLOWED = Set.of(
            "SYSTEM:PROCESSING>ANALYZED",
            "SYSTEM:PROCESSING>FAILED",
            "RECRUITER:ANALYZED>SHORTLISTED",
            "RECRUITER:ANALYZED>REJECTED",
            "RECRUITER:SHORTLISTED>REJECTED",
            "RECRUITER:REJECTED>SHORTLISTED",
            "RECRUITER:FAILED>PROCESSING",
            "CANDIDATE:FAILED>PROCESSING",
            "CANDIDATE:PROCESSING>WITHDRAWN",
            "CANDIDATE:ANALYZED>WITHDRAWN",
            "CANDIDATE:FAILED>WITHDRAWN");

    @Test
    @DisplayName("Tüm kombinasyonlar spesifikasyon tablosuyla aynı sonucu verir")
    void matchesSpecificationTableExactly() {
        for (TransitionActor actor : TransitionActor.values()) {
            for (ApplicationStatus from : ApplicationStatus.values()) {
                for (ApplicationStatus to : ApplicationStatus.values()) {
                    boolean expected = EXPECTED_ALLOWED.contains(actor + ":" + from + ">" + to);
                    assertThat(ApplicationStatusTransitions.isAllowed(from, to, actor))
                            .as("%s: %s -> %s", actor, from, to)
                            .isEqualTo(expected);
                }
            }
        }
    }

    @Test
    @DisplayName("Aday, karar verilmiş (SHORTLISTED/REJECTED) başvuruyu geri çekemez")
    void candidateCannotWithdrawDecidedApplication() {
        assertThat(ApplicationStatusTransitions.isAllowed(SHORTLISTED, WITHDRAWN, TransitionActor.CANDIDATE)).isFalse();
        assertThat(ApplicationStatusTransitions.isAllowed(REJECTED, WITHDRAWN, TransitionActor.CANDIDATE)).isFalse();
    }

    @Test
    @DisplayName("validate: izinli geçişte hata vermez, izinsizde açıklayıcı 409 hatası fırlatır")
    void validateThrowsForInvalidTransition() {
        assertThatCode(() -> ApplicationStatusTransitions.validate(ANALYZED, SHORTLISTED, TransitionActor.RECRUITER))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> ApplicationStatusTransitions.validate(PROCESSING, SHORTLISTED, TransitionActor.RECRUITER))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("PROCESSING")
                .hasMessageContaining("SHORTLISTED");
    }

    @Test
    @DisplayName("Mülakat yalnızca analizi tamamlanmış başvurular için açılabilir")
    void interviewEligibility() {
        assertThat(ApplicationStatusTransitions.isInterviewEligible(ANALYZED)).isTrue();
        assertThat(ApplicationStatusTransitions.isInterviewEligible(SHORTLISTED)).isTrue();
        assertThat(ApplicationStatusTransitions.isInterviewEligible(REJECTED)).isTrue();
        assertThat(ApplicationStatusTransitions.isInterviewEligible(PROCESSING)).isFalse();
        assertThat(ApplicationStatusTransitions.isInterviewEligible(FAILED)).isFalse();
        assertThat(ApplicationStatusTransitions.isInterviewEligible(WITHDRAWN)).isFalse();
    }

    @Test
    @DisplayName("En fazla 3 analiz denemesi yapılabilir")
    void retryLimit() {
        assertThat(ApplicationStatusTransitions.canRetryAnalysis(1)).isTrue();
        assertThat(ApplicationStatusTransitions.canRetryAnalysis(2)).isTrue();
        assertThat(ApplicationStatusTransitions.canRetryAnalysis(3)).isFalse();
    }
}
