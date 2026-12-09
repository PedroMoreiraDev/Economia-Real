package com.finance.ai.application.financial;

import com.finance.ai.domain.financial.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes de Edição e Exclusão de Lançamentos Recorrentes (Sem Duplicação)")
class RecurringTransactionsEditDeleteTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private AccountRepository accountRepository;

    @Test
    @DisplayName("UpdateTransactionUseCase: editar entrada recorrente atualiza atual e próximos SEM criar duplicatas")
    void shouldUpdateRecurringIncomeAndFutureMonthsWithoutDuplicating() {
        UUID userId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        String prefix = "RECURRING_INCOME:" + groupId;

        var m1 = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("1000.00"),
                LocalDate.of(2027, 1, 9), LocalDate.of(2027, 1, 9), "teste", null, null, null,
                prefix + " - Entrada recorrente: teste (1/3)");
        var m2 = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("1000.00"),
                LocalDate.of(2027, 2, 9), LocalDate.of(2027, 2, 9), "teste", null, null, null,
                prefix + " - Entrada recorrente: teste (2/3)");
        var m3 = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("1000.00"),
                LocalDate.of(2027, 3, 9), LocalDate.of(2027, 3, 9), "teste", null, null, null,
                prefix + " - Entrada recorrente: teste (3/3)");

        Map<UUID, Transaction> store = new LinkedHashMap<>();
        store.put(m1.getId(), m1);
        store.put(m2.getId(), m2);
        store.put(m3.getId(), m3);

        when(transactionRepository.findByIdAndUserId(m2.getId(), userId)).thenAnswer(inv -> Optional.ofNullable(store.get(m2.getId())));
        when(transactionRepository.findAllByUserIdAndNotesStartingWith(userId, prefix))
                .thenAnswer(inv -> store.values().stream()
                        .filter(t -> t.getNotes() != null && t.getNotes().contains(prefix))
                        .toList());
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction tx = inv.getArgument(0);
            store.put(tx.getId(), tx);
            return tx;
        });

        var useCase = new UpdateTransactionUseCase(transactionRepository, accountRepository);

        // Edita mês 2 (Fev/27) com valor 1300.00 mantendo os 2 meses restantes (Fev + Mar -> replicateMonths=2)
        useCase.execute(userId, m2.getId(), TransactionType.INCOME, new BigDecimal("1300.00"),
                LocalDate.of(2027, 2, 9), LocalDate.of(2027, 2, 9),
                "teste", null, null, null, null, true, 2);

        // Deve continuar com EXATAMENTE 3 registros (zero duplicatas!)
        assertThat(store).hasSize(3);
        // Mês 1 (passado) preservado intacto em R$ 1000,00
        assertThat(store.get(m1.getId()).getAmount()).isEqualByComparingTo("1000.00");
        // Mês 2 (atual) e Mês 3 (futuro) atualizados para R$ 1300,00 mantendo seus mesmos IDs
        assertThat(store.get(m2.getId()).getAmount()).isEqualByComparingTo("1300.00");
        assertThat(store.get(m3.getId()).getAmount()).isEqualByComparingTo("1300.00");
        assertThat(store.get(m2.getId()).getNotes()).contains(prefix).contains("(2/3)");
        assertThat(store.get(m3.getId()).getNotes()).contains(prefix).contains("(3/3)");
    }

    @Test
    @DisplayName("UpdateTransactionUseCase: editar despesa recorrente preserva prefixo RECURRING_EXPENSE e não duplica")
    void shouldUpdateRecurringExpensePreservingPrefixWithoutDuplicating() {
        UUID userId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        String prefix = "RECURRING_EXPENSE:" + groupId;

        var m1 = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("150.00"),
                LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 10), "Internet", null, null, null,
                prefix + " - Despesa recorrente: Internet (1/2)");
        var m2 = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("150.00"),
                LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 10), "Internet", null, null, null,
                prefix + " - Despesa recorrente: Internet (2/2)");

        Map<UUID, Transaction> store = new LinkedHashMap<>();
        store.put(m1.getId(), m1);
        store.put(m2.getId(), m2);

        when(transactionRepository.findByIdAndUserId(m1.getId(), userId)).thenAnswer(inv -> Optional.ofNullable(store.get(m1.getId())));
        when(transactionRepository.findAllByUserIdAndNotesStartingWith(userId, prefix))
                .thenAnswer(inv -> store.values().stream()
                        .filter(t -> t.getNotes() != null && t.getNotes().contains(prefix))
                        .toList());
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction tx = inv.getArgument(0);
            store.put(tx.getId(), tx);
            return tx;
        });

        var useCase = new UpdateTransactionUseCase(transactionRepository, accountRepository);

        useCase.execute(userId, m1.getId(), TransactionType.EXPENSE, new BigDecimal("180.00"),
                LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 10),
                "Internet Fibra", null, null, null, null, true, 2);

        assertThat(store).hasSize(2);
        assertThat(store.get(m1.getId()).getAmount()).isEqualByComparingTo("180.00");
        assertThat(store.get(m1.getId()).getDescription()).isEqualTo("Internet Fibra");
        assertThat(store.get(m1.getId()).getNotes()).contains(prefix);
        assertThat(store.get(m2.getId()).getAmount()).isEqualByComparingTo("180.00");
        assertThat(store.get(m2.getId()).getDescription()).isEqualTo("Internet Fibra");
        assertThat(store.get(m2.getId()).getNotes()).contains(prefix);
    }

    @Test
    @DisplayName("DeleteTransactionUseCase: excluir recorrente com deleteFutureRecurring=true apaga atual e futuros preservando passados")
    void shouldDeleteCurrentAndFutureRecurringTransactionsPreservingPast() {
        UUID userId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        String prefix = "RECURRING_INCOME:" + groupId;

        var past = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("1300.00"),
                LocalDate.of(2027, 1, 9), LocalDate.of(2027, 1, 9), "teste", null, null, null,
                prefix + " (1/3) | Entrada recorrente: teste");
        var current = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("1300.00"),
                LocalDate.of(2027, 2, 9), LocalDate.of(2027, 2, 9), "teste", null, null, null,
                prefix + " (2/3) | Entrada recorrente: teste");
        var future = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("1300.00"),
                LocalDate.of(2027, 3, 9), LocalDate.of(2027, 3, 9), "teste", null, null, null,
                prefix + " (3/3) | Entrada recorrente: teste");

        when(transactionRepository.findByIdAndUserId(current.getId(), userId)).thenReturn(Optional.of(current));
        when(transactionRepository.findAllByUserIdAndNotesStartingWith(userId, prefix))
                .thenReturn(List.of(past, current, future));

        var deleteUseCase = new DeleteTransactionUseCase(transactionRepository);
        deleteUseCase.execute(userId, current.getId(), true);

        verify(transactionRepository, never()).deleteByIdAndUserId(past.getId(), userId);
        verify(transactionRepository, times(1)).deleteByIdAndUserId(current.getId(), userId);
        verify(transactionRepository, times(1)).deleteByIdAndUserId(future.getId(), userId);
    }

    @Test
    @DisplayName("DeleteTransactionUseCase: suporta RECURRING_BILL e sempre remove o lançamento atual mesmo se busca retornar vazia")
    void shouldDeleteRecurringBillAndAlwaysDeleteCurrentTransaction() {
        UUID userId = UUID.randomUUID();
        UUID billId = UUID.randomUUID();
        String prefix = "RECURRING_BILL:" + billId;

        var current = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("200.00"),
                LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 10), "Academia", null, null, null,
                prefix + " (1/12) | Lançamento do custo fixo: Academia");

        when(transactionRepository.findByIdAndUserId(current.getId(), userId)).thenReturn(Optional.of(current));
        when(transactionRepository.findAllByUserIdAndNotesStartingWith(userId, prefix)).thenReturn(List.of());

        var deleteUseCase = new DeleteTransactionUseCase(transactionRepository);
        deleteUseCase.execute(userId, current.getId(), true);

        verify(transactionRepository, times(1)).deleteByIdAndUserId(current.getId(), userId);
    }
}
