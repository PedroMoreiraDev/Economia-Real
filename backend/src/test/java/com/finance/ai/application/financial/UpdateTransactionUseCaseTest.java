package com.finance.ai.application.financial;

import com.finance.ai.domain.financial.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes de Caso de Uso: UpdateTransactionUseCase (Edição Segura e Anti-IDOR)")
class UpdateTransactionUseCaseTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private UpdateTransactionUseCase updateUseCase;

    private final UUID userId = UUID.randomUUID();
    private final UUID transactionId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private Transaction existingTransaction;

    @BeforeEach
    void setUp() {
        existingTransaction = Transaction.create(
                userId,
                TransactionType.EXPENSE,
                new BigDecimal("150.00"),
                LocalDate.of(2026, 10, 5),
                LocalDate.of(2026, 10, 5),
                "Mercado Sem Nome",
                accountId,
                null,
                null,
                "Lançamento antigo"
        );
    }

    @Test
    @DisplayName("Deve atualizar os campos da transação com sucesso mantendo o ID original e atualizando timestamp")
    void shouldUpdateTransactionSuccessfully() {
        when(transactionRepository.findByIdAndUserId(transactionId, userId))
                .thenReturn(Optional.of(existingTransaction));

        var account = Account.create(userId, "Banco Inter", AccountType.CHECKING, BigDecimal.ZERO);
        when(accountRepository.findByIdAndUserId(accountId, userId))
                .thenReturn(Optional.of(account));

        when(transactionRepository.save(any(Transaction.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        var updated = updateUseCase.execute(
                userId,
                transactionId,
                TransactionType.EXPENSE,
                new BigDecimal("199.90"),
                LocalDate.of(2026, 10, 8),
                LocalDate.of(2026, 10, 8),
                "Supermercado Pão de Açúcar",
                accountId,
                null,
                categoryId,
                "Ajustado na conferência do extrato"
        );

        assertThat(updated).isNotNull();
        assertThat(updated.getId()).isEqualTo(existingTransaction.getId());
        assertThat(updated.getDescription()).isEqualTo("Supermercado Pão de Açúcar");
        assertThat(updated.getAmount()).isEqualByComparingTo(new BigDecimal("199.90"));
        assertThat(updated.getAccrualDate()).isEqualTo(LocalDate.of(2026, 10, 8));
        assertThat(updated.getCategoryId()).isEqualTo(categoryId);
        assertThat(updated.getNotes()).isEqualTo("Ajustado na conferência do extrato");

        verify(transactionRepository).save(any(Transaction.class));
    }

    @Test
    @DisplayName("Deve lançar exceção se transação não for encontrada para o usuário autenticado (Anti-IDOR)")
    void shouldThrowExceptionWhenTransactionNotFoundOrNotOwned() {
        when(transactionRepository.findByIdAndUserId(transactionId, userId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> updateUseCase.execute(
                userId,
                transactionId,
                TransactionType.EXPENSE,
                new BigDecimal("50.00"),
                LocalDate.now(),
                LocalDate.now(),
                "Desc",
                null,
                null,
                null,
                null
        )).isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("não encontrada ou não pertence ao usuário");
    }

    @Test
    @DisplayName("Deve lançar exceção se conta de origem não pertencer ao usuário autenticado")
    void shouldThrowExceptionWhenAccountNotOwned() {
        when(transactionRepository.findByIdAndUserId(transactionId, userId))
                .thenReturn(Optional.of(existingTransaction));

        when(accountRepository.findByIdAndUserId(accountId, userId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> updateUseCase.execute(
                userId,
                transactionId,
                TransactionType.EXPENSE,
                new BigDecimal("50.00"),
                LocalDate.now(),
                LocalDate.now(),
                "Desc",
                accountId,
                null,
                null,
                null
        )).isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("Conta de origem não encontrada ou não pertence ao usuário");
    }

    @Test
    @DisplayName("Ao editar compra parcelada com vencimento no mês seguinte (updateFutureRecurring), deve preservar numeração 2/3 e 3/3 e avançar o mês de vencimento corretamente")
    void shouldPreserveInstallmentNumberAndAdvanceSettlementMonthWhenUpdatingFutureRecurring() {
        UUID groupId = UUID.randomUUID();
        String prefix = "RECURRING_EXPENSE:" + groupId;

        var p1 = Transaction.create(
                userId, TransactionType.EXPENSE, new BigDecimal("118.34"),
                LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 13),
                "Inditex Brasil - Parcela 1/3", accountId, null, null,
                prefix + " (1/3) | Importado via OFX"
        );
        var p2 = Transaction.create(
                userId, TransactionType.EXPENSE, new BigDecimal("118.33"),
                LocalDate.of(2026, 12, 29), LocalDate.of(2027, 1, 13),
                "Inditex Brasil - Parcela 2/3", accountId, null, null,
                prefix + " (2/3) | Importado via OFX [Parcela futura 2/3 projetada automaticamente]"
        );
        var p3 = Transaction.create(
                userId, TransactionType.EXPENSE, new BigDecimal("118.33"),
                LocalDate.of(2027, 1, 29), LocalDate.of(2027, 2, 13),
                "Inditex Brasil - Parcela 3/3", accountId, null, null,
                prefix + " (3/3) | Importado via OFX [Parcela futura 3/3 projetada automaticamente]"
        );

        java.util.Map<UUID, Transaction> store = new java.util.LinkedHashMap<>();
        store.put(p1.getId(), p1);
        store.put(p2.getId(), p2);
        store.put(p3.getId(), p3);

        var account = Account.create(userId, "Nubank", AccountType.CHECKING, BigDecimal.ZERO);
        when(transactionRepository.findByIdAndUserId(p1.getId(), userId)).thenReturn(Optional.of(p1));
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserIdAndNotesStartingWith(userId, prefix))
                .thenAnswer(inv -> new java.util.ArrayList<>(store.values()));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction saved = inv.getArgument(0);
            store.put(saved.getId(), saved);
            return saved;
        });

        // Usuário edita a parcela 1/3 (ex.: atribui categoria) mantendo "Atualizar esta e futuras" com 3 meses
        updateUseCase.execute(
                userId, p1.getId(), TransactionType.EXPENSE, new BigDecimal("118.34"),
                LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 13),
                "Inditex Brasil - Parcela 1/3", accountId, null, categoryId,
                "", true, 3
        );

        assertThat(store).hasSize(3);
        var updatedP1 = store.get(p1.getId());
        var updatedP2 = store.get(p2.getId());
        var updatedP3 = store.get(p3.getId());

        assertThat(updatedP1.getDescription()).isEqualTo("Inditex Brasil - Parcela 1/3");
        assertThat(updatedP1.getSettlementDate()).isEqualTo(LocalDate.of(2026, 12, 13));

        // 2/3 deve preservar "2/3" na descrição e manter vencimento em Janeiro/2027 (NÃO Dezembro/2026!)
        assertThat(updatedP2.getDescription()).isEqualTo("Inditex Brasil - Parcela 2/3");
        assertThat(updatedP2.getAccrualDate()).isEqualTo(LocalDate.of(2026, 12, 29));
        assertThat(updatedP2.getSettlementDate()).isEqualTo(LocalDate.of(2027, 1, 13));
        assertThat(updatedP2.getCategoryId()).isEqualTo(categoryId);

        // 3/3 deve preservar "3/3" na descrição e manter vencimento em Fevereiro/2027
        assertThat(updatedP3.getDescription()).isEqualTo("Inditex Brasil - Parcela 3/3");
        assertThat(updatedP3.getAccrualDate()).isEqualTo(LocalDate.of(2027, 1, 29));
        assertThat(updatedP3.getSettlementDate()).isEqualTo(LocalDate.of(2027, 2, 13));
        assertThat(updatedP3.getCategoryId()).isEqualTo(categoryId);
    }
}
