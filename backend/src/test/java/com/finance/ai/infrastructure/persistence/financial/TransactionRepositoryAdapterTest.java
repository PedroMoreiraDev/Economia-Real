package com.finance.ai.infrastructure.persistence.financial;

import com.finance.ai.domain.financial.TransactionOrigin;
import com.finance.ai.domain.financial.TransactionStatus;
import com.finance.ai.domain.financial.TransactionType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes do Adapter de Transações para busca/exclusão de notas criptografadas")
class TransactionRepositoryAdapterTest {

    @Mock
    private TransactionSpringDataRepository jpa;

    @Test
    @DisplayName("findAllByUserIdAndNotesStartingWith e deleteAllByUserIdAndNotesStartingWith filtram após descriptografia JPA")
    void shouldFilterAndDeleteRecurringTransactionsInMemoryAfterJpaDecryption() {
        UUID userId = UUID.randomUUID();
        String prefix = "RECURRING_INCOME:" + UUID.randomUUID();

        var match1 = new TransactionJpaEntity(UUID.randomUUID(), userId, TransactionType.INCOME, new BigDecimal("1300.00"),
                LocalDate.of(2027, 2, 9), LocalDate.of(2027, 2, 9), "teste", null, null, null,
                TransactionStatus.COMPLETED, TransactionOrigin.MANUAL,
                prefix + " (1/2) | Entrada recorrente: teste", Instant.now(), Instant.now());
        var match2 = new TransactionJpaEntity(UUID.randomUUID(), userId, TransactionType.INCOME, new BigDecimal("1300.00"),
                LocalDate.of(2027, 3, 9), LocalDate.of(2027, 3, 9), "teste", null, null, null,
                TransactionStatus.COMPLETED, TransactionOrigin.MANUAL,
                prefix + " (2/2) | Entrada recorrente: teste", Instant.now(), Instant.now());
        var unrelated = new TransactionJpaEntity(UUID.randomUUID(), userId, TransactionType.EXPENSE, new BigDecimal("50.00"),
                LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 10), "Café", null, null, null,
                TransactionStatus.COMPLETED, TransactionOrigin.MANUAL,
                "Nota comum", Instant.now(), Instant.now());

        when(jpa.findAllByUserIdOrderByAccrualDateDescCreatedAtDesc(userId))
                .thenReturn(List.of(match1, match2, unrelated));

        var adapter = new TransactionRepositoryAdapter(jpa);

        var found = adapter.findAllByUserIdAndNotesStartingWith(userId, prefix);
        assertThat(found).hasSize(2);
        assertThat(found).extracting("id").containsExactlyInAnyOrder(match1.getId(), match2.getId());

        adapter.deleteAllByUserIdAndNotesStartingWith(userId, prefix);
        verify(jpa).deleteAll(List.of(match1, match2));
    }
}
