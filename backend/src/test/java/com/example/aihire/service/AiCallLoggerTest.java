package com.example.aihire.service;

import com.example.aihire.entity.AiCallLog;
import com.example.aihire.enums.AiOperation;
import com.example.aihire.repository.AiCallLogRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AiCallLogger testleri: kaydın içeriği, ayrı transaction ve loglama hatasının asla dışarı sızmaması.
 */
class AiCallLoggerTest {

    private final AiCallLogRepository repository = mock(AiCallLogRepository.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final AiCallLogger logger = new AiCallLogger(repository, transactionManager);

    @Test
    @DisplayName("Kayıt REQUIRES_NEW transaction'da yazılır; alanlar doğru doldurulur")
    void recordsEntry() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        CallStats stats = new CallStats();
        stats.attempt();
        stats.httpStatus(503);
        stats.attempt();
        stats.httpStatus(200);

        logger.record(AiOperation.CV_ANALYSIS, "m".repeat(60), 120, 80, 1500, true, stats);

        ArgumentCaptor<AiCallLog> captor = ArgumentCaptor.forClass(AiCallLog.class);
        verify(repository).save(captor.capture());
        AiCallLog entry = captor.getValue();
        assertThat(entry.getModel()).hasSize(50);
        assertThat(entry.isSuccess()).isTrue();
        assertThat(entry.getHttpStatus()).isEqualTo(200);
        assertThat(entry.getRetryCount()).isEqualTo(1);
        verify(transactionManager).getTransaction(argThat(
                (TransactionDefinition d) -> d.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
    }

    @Test
    @DisplayName("Transaction açılamazsa (örn. bağlantı havuzu dolu) istisna çağırana sızmaz")
    void transactionStartFailureIsSwallowed() {
        when(transactionManager.getTransaction(any())).thenThrow(new CannotCreateTransactionException("havuz dolu"));

        assertThatCode(() -> logger.record(AiOperation.EMBEDDING, "m", null, null, 10, true, new CallStats()))
                .doesNotThrowAnyException();
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Kayıt veya commit hatası da çağırana sızmaz")
    void saveAndCommitFailuresAreSwallowed() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(repository.save(any())).thenThrow(new IllegalStateException("db"));
        assertThatCode(() -> logger.record(AiOperation.CV_ANALYSIS, "m", null, null, 10, false, new CallStats()))
                .doesNotThrowAnyException();

        org.mockito.Mockito.doReturn(null).when(repository).save(any());
        doThrow(new org.springframework.transaction.TransactionSystemException("commit")).when(transactionManager).commit(any());
        assertThatCode(() -> logger.record(AiOperation.CV_ANALYSIS, "m", null, null, 10, true, new CallStats()))
                .doesNotThrowAnyException();
    }
}
