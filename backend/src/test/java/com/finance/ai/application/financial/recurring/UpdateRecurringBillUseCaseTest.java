package com.finance.ai.application.financial.recurring;

import com.finance.ai.application.financial.recurring.dto.UpdateRecurringBillCommand;
import com.finance.ai.domain.financial.*;
import com.finance.ai.domain.financial.card.CreditCardRepository;
import com.finance.ai.domain.financial.recurring.RecurringBill;
import com.finance.ai.domain.financial.recurring.RecurringBillRepository;
import com.finance.ai.domain.financial.recurring.RecurringFrequency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UpdateRecurringBillUseCaseTest {

    private RecurringBillRepository recurringBillRepository;
    private CategoryRepository categoryRepository;
    private AccountRepository accountRepository;
    private CreditCardRepository creditCardRepository;
    private TransactionRepository transactionRepository;
    private UpdateRecurringBillUseCase useCase;

    @BeforeEach
    void setUp() {
        recurringBillRepository = mock(RecurringBillRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        accountRepository = mock(AccountRepository.class);
        creditCardRepository = mock(CreditCardRepository.class);
        transactionRepository = mock(TransactionRepository.class);

        useCase = new UpdateRecurringBillUseCase(
                recurringBillRepository,
                categoryRepository,
                accountRepository,
                creditCardRepository,
                transactionRepository
        );
    }

    @Test
    @DisplayName("Deve atualizar a despesa fixa e sincronizar movimentações do extrato deste mês e dos meses futuros")
    void shouldUpdateBillAndSyncPresentAndFutureTransactions() {
        var userId = UUID.randomUUID();
        var billId = UUID.randomUUID();
        var oldCatId = UUID.randomUUID();
        var newCatId = UUID.randomUUID();

        var bill = new RecurringBill(
                billId,
                userId,
                oldCatId,
                null,
                null,
                "Internet 300MB",
                new BigDecimal("99.90"),
                RecurringFrequency.MONTHLY,
                10,
                true,
                Instant.now(),
                Instant.now()
        );

        when(recurringBillRepository.findByIdAndUserId(billId, userId)).thenReturn(Optional.of(bill));
        when(categoryRepository.findByIdAndUserId(newCatId, userId)).thenReturn(Optional.of(mock(Category.class)));
        when(recurringBillRepository.save(any(RecurringBill.class))).thenAnswer(i -> i.getArgument(0));

        // Simula três transações geradas: uma em mês passado (deve permanecer intacta), uma no mês atual e uma no mês futuro
        LocalDate pastDate = LocalDate.now().minusMonths(1).withDayOfMonth(10);
        LocalDate currentDate = LocalDate.now().withDayOfMonth(10);
        LocalDate futureDate = LocalDate.now().plusMonths(1).withDayOfMonth(10);

        var txMonthPast = new Transaction(
                UUID.randomUUID(),
                userId,
                TransactionType.EXPENSE,
                new BigDecimal("99.90"),
                pastDate,
                pastDate,
                "Internet 300MB",
                null,
                null,
                oldCatId,
                TransactionStatus.COMPLETED,
                TransactionOrigin.MANUAL,
                "RECURRING_BILL:" + billId + " - Lançamento da despesa fixa: Internet 300MB",
                Instant.now(),
                Instant.now()
        );

        var txMonthCurrent = new Transaction(
                UUID.randomUUID(),
                userId,
                TransactionType.EXPENSE,
                new BigDecimal("99.90"),
                currentDate,
                currentDate,
                "Internet 300MB",
                null,
                null,
                oldCatId,
                TransactionStatus.COMPLETED,
                TransactionOrigin.MANUAL,
                "RECURRING_BILL:" + billId + " - Lançamento da despesa fixa: Internet 300MB",
                Instant.now(),
                Instant.now()
        );

        var txMonthFuture = new Transaction(
                UUID.randomUUID(),
                userId,
                TransactionType.EXPENSE,
                new BigDecimal("99.90"),
                futureDate,
                futureDate,
                "Internet 300MB",
                null,
                null,
                oldCatId,
                TransactionStatus.COMPLETED,
                TransactionOrigin.MANUAL,
                "RECURRING_BILL:" + billId + " - Lançamento da despesa fixa: Internet 300MB",
                Instant.now(),
                Instant.now()
        );

        when(transactionRepository.findAllByUserIdAndNotesStartingWith(userId, "RECURRING_BILL:" + billId))
                .thenReturn(List.of(txMonthPast, txMonthCurrent, txMonthFuture));

        var cmd = new UpdateRecurringBillCommand(
                "Internet Fibra 600MB",
                new BigDecimal("129.90"),
                RecurringFrequency.MONTHLY,
                20, // Mudou o dia de 10 para 20
                newCatId,
                null,
                null,
                true
        );

        var response = useCase.execute(userId, billId, cmd);

        assertThat(response.description()).isEqualTo("Internet Fibra 600MB");
        assertThat(response.amount()).isEqualByComparingTo(new BigDecimal("129.90"));
        assertThat(response.dayOfMonth()).isEqualTo(20);

        // Verifica que apenas mês atual e futuro foram atualizados (mês passado preservado intacto)
        ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(2)).save(captor.capture());

        List<Transaction> updatedTxs = captor.getAllValues();
        assertThat(updatedTxs).noneMatch(t -> t.getId().equals(txMonthPast.getId()));

        Transaction updatedCurrent = updatedTxs.stream()
                .filter(t -> t.getId().equals(txMonthCurrent.getId()))
                .findFirst().orElseThrow();
        Transaction updatedFuture = updatedTxs.stream()
                .filter(t -> t.getId().equals(txMonthFuture.getId()))
                .findFirst().orElseThrow();

        // Validação da transação do mês atual
        assertThat(updatedCurrent.getDescription()).isEqualTo("Internet Fibra 600MB");
        assertThat(updatedCurrent.getAmount()).isEqualByComparingTo(new BigDecimal("129.90"));
        assertThat(updatedCurrent.getCategoryId()).isEqualTo(newCatId);
        assertThat(updatedCurrent.getAccrualDate()).isEqualTo(currentDate.withDayOfMonth(20));
        assertThat(updatedCurrent.getNotes()).contains("RECURRING_BILL:" + billId);

        // Validação da transação do mês futuro
        assertThat(updatedFuture.getDescription()).isEqualTo("Internet Fibra 600MB");
        assertThat(updatedFuture.getAmount()).isEqualByComparingTo(new BigDecimal("129.90"));
        assertThat(updatedFuture.getCategoryId()).isEqualTo(newCatId);
        assertThat(updatedFuture.getAccrualDate()).isEqualTo(futureDate.withDayOfMonth(20));
        assertThat(updatedFuture.getNotes()).contains("RECURRING_BILL:" + billId);
    }

    @Test
    @DisplayName("Deve falhar ao tentar atualizar despesa recorrente inexistente")
    void shouldThrowWhenBillNotFound() {
        var userId = UUID.randomUUID();
        var billId = UUID.randomUUID();

        when(recurringBillRepository.findByIdAndUserId(billId, userId)).thenReturn(Optional.empty());

        var cmd = new UpdateRecurringBillCommand(
                "Aluguel",
                new BigDecimal("2000.00"),
                RecurringFrequency.MONTHLY,
                5,
                null,
                null,
                null,
                true
        );

        assertThatThrownBy(() -> useCase.execute(userId, billId, cmd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Despesa recorrente não encontrada ou não pertence ao usuário.");

        verifyNoInteractions(transactionRepository);
    }

    @Test
    @DisplayName("Deve atualizar a despesa fixa e estender a projeção para novos meses quando replicateMonths for informado")
    void shouldUpdateBillAndExtendProjection() {
        var userId = UUID.randomUUID();
        var billId = UUID.randomUUID();
        var createTxUseCase = mock(com.finance.ai.application.financial.CreateTransactionUseCase.class);
        var createCardUseCase = mock(com.finance.ai.application.financial.card.CreateCreditCardPurchaseUseCase.class);

        var customUseCase = new UpdateRecurringBillUseCase(
                recurringBillRepository,
                categoryRepository,
                accountRepository,
                creditCardRepository,
                transactionRepository,
                createTxUseCase,
                createCardUseCase
        );

        var bill = new RecurringBill(
                billId,
                userId,
                null,
                null,
                null,
                "Netflix",
                new BigDecimal("55.90"),
                RecurringFrequency.MONTHLY,
                10,
                true,
                Instant.now(),
                Instant.now()
        );

        when(recurringBillRepository.findByIdAndUserId(billId, userId)).thenReturn(Optional.of(bill));
        when(recurringBillRepository.save(any(RecurringBill.class))).thenAnswer(i -> i.getArgument(0));

        // Simula apenas 1 transação já existente no mês de novembro
        var txNov = new Transaction(
                UUID.randomUUID(),
                userId,
                TransactionType.EXPENSE,
                new BigDecimal("55.90"),
                LocalDate.of(2026, 11, 10),
                LocalDate.of(2026, 11, 10),
                "Netflix",
                null,
                null,
                null,
                TransactionStatus.COMPLETED,
                TransactionOrigin.MANUAL,
                "RECURRING_BILL:" + billId,
                Instant.now(),
                Instant.now()
        );
        when(transactionRepository.findAllByUserIdAndNotesStartingWith(eq(userId), eq("RECURRING_BILL:" + billId)))
                .thenReturn(List.of(txNov));

        // Usuário atualiza valor para 59.90 e pede projeção de 3 meses a partir de 2026-11-01
        var cmd = new UpdateRecurringBillCommand(
                "Netflix Premium",
                new BigDecimal("59.90"),
                RecurringFrequency.MONTHLY,
                10,
                null,
                null,
                null,
                true,
                3,
                LocalDate.of(2026, 11, 1)
        );

        var res = customUseCase.execute(userId, billId, cmd);

        assertThat(res.description()).isEqualTo("Netflix Premium");
        assertThat(res.amount()).isEqualByComparingTo(new BigDecimal("59.90"));

        // O mês existente (novembro) deve ter sido atualizado no repositório
        verify(transactionRepository).save(any(Transaction.class));

        // Os 2 novos meses (dezembro e janeiro) devem ter sido criados via CreateTransactionUseCase
        verify(createTxUseCase, times(2)).execute(
                eq(userId),
                eq(TransactionType.EXPENSE),
                eq(new BigDecimal("59.90")),
                any(LocalDate.class),
                any(LocalDate.class),
                eq("Netflix Premium"),
                isNull(),
                isNull(),
                isNull(),
                contains("RECURRING_BILL:" + billId)
        );
    }
}
