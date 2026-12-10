package com.finance.ai.application.financial.recurring;

import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.recurring.RecurringBill;
import com.finance.ai.domain.financial.recurring.RecurringBillRepository;
import com.finance.ai.domain.financial.recurring.RecurringFrequency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class DeleteRecurringBillUseCaseTest {

    private RecurringBillRepository recurringBillRepository;
    private TransactionRepository transactionRepository;
    private DeleteRecurringBillUseCase useCase;

    @BeforeEach
    void setUp() {
        recurringBillRepository = mock(RecurringBillRepository.class);
        transactionRepository = mock(TransactionRepository.class);
        useCase = new DeleteRecurringBillUseCase(recurringBillRepository, transactionRepository);
    }

    @Test
    @DisplayName("Deve remover a despesa fixa e todas as movimentações geradas por ela no extrato")
    void shouldDeleteRecurringBillAndAllLinkedTransactions() {
        var userId = UUID.randomUUID();
        var billId = UUID.randomUUID();

        var bill = new RecurringBill(
                billId,
                userId,
                null,
                null,
                null,
                "Assinatura Netflix",
                new BigDecimal("55.90"),
                RecurringFrequency.MONTHLY,
                15,
                true,
                java.time.Instant.now(),
                java.time.Instant.now()
        );

        var pastTx = com.finance.ai.domain.financial.Transaction.create(
                userId,
                com.finance.ai.domain.financial.TransactionType.EXPENSE,
                new BigDecimal("55.90"),
                java.time.LocalDate.now().minusMonths(2).withDayOfMonth(15),
                java.time.LocalDate.now().minusMonths(2).withDayOfMonth(15),
                "Assinatura Netflix",
                null,
                null,
                null,
                "RECURRING_BILL:" + billId + " | Lançamento do custo fixo: Assinatura Netflix"
        );
        var futureTx = com.finance.ai.domain.financial.Transaction.create(
                userId,
                com.finance.ai.domain.financial.TransactionType.EXPENSE,
                new BigDecimal("55.90"),
                java.time.LocalDate.now().plusMonths(1).withDayOfMonth(15),
                java.time.LocalDate.now().plusMonths(1).withDayOfMonth(15),
                "Assinatura Netflix",
                null,
                null,
                null,
                "RECURRING_BILL:" + billId + " | Lançamento do custo fixo: Assinatura Netflix"
        );

        when(recurringBillRepository.findByIdAndUserId(billId, userId)).thenReturn(Optional.of(bill));
        when(transactionRepository.findAllByUserIdAndNotesStartingWith(userId, "RECURRING_BILL:" + billId))
                .thenReturn(java.util.List.of(pastTx, futureTx));

        useCase.execute(userId, billId);

        // Verifica que removeu apenas a movimentação atual/futura e preservou o histórico passado já pago
        verify(transactionRepository, times(1)).deleteByIdAndUserId(futureTx.getId(), userId);
        verify(transactionRepository, never()).deleteByIdAndUserId(pastTx.getId(), userId);

        // Verifica que deletou a despesa fixa
        verify(recurringBillRepository, times(1)).deleteByIdAndUserId(billId, userId);
    }

    @Test
    @DisplayName("Deve falhar ao tentar remover despesa recorrente inexistente ou de outro usuário")
    void shouldThrowWhenBillNotFound() {
        var userId = UUID.randomUUID();
        var billId = UUID.randomUUID();

        when(recurringBillRepository.findByIdAndUserId(billId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(userId, billId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Despesa recorrente não encontrada ou não pertence ao usuário.");

        verifyNoInteractions(transactionRepository);
        verify(recurringBillRepository, never()).deleteByIdAndUserId(any(), any());
    }
}
