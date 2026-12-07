package com.finance.ai.application.financial;

import com.finance.ai.domain.financial.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes de Saldo Atual, Conciliação e Edição de Contas Bancárias")
class AccountBalanceAndUpdateTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Test
    @DisplayName("ListAccountsUseCase: calcula currentBalance por conta ignorando projeções futuras e compras no cartão")
    void shouldListAccountsWithAccurateCurrentBalance() {
        UUID userId = UUID.randomUUID();
        LocalDate today = LocalDate.now();
        var checking = Account.create(userId, "Conta Principal", AccountType.CHECKING, new BigDecimal("1000.00"));
        var savings = Account.create(userId, "Reserva", AccountType.SAVINGS, new BigDecimal("500.00"));

        var income = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("4000.00"),
                today.minusDays(2), today.minusDays(2), "Salário", checking.getId(), null, null, null);
        var pix = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("1200.50"),
                today.minusDays(1), today.minusDays(1), "Aluguel", checking.getId(), null, null, null);
        var cardPurchase = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("900.00"),
                today.minusDays(1), today.minusDays(1), "Compra Cartão", checking.getId(), null, null, null)
                .withInvoice(UUID.randomUUID(), null, null, null);
        var invoicePayment = Transaction.create(userId, TransactionType.INVOICE_PAYMENT, new BigDecimal("300.00"),
                today, today, "Pgto Fatura", checking.getId(), null, null, null);
        var transferToSavings = Transaction.create(userId, TransactionType.TRANSFER, new BigDecimal("500.00"),
                today, today, "Aporte Reserva", checking.getId(), savings.getId(), null, null);
        var futureProjected = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("9999.00"),
                today.plusDays(15), today.plusDays(15), "Projeção Futura", checking.getId(), null, null, null);

        when(accountRepository.findAllByUserId(userId)).thenReturn(List.of(checking, savings));
        when(transactionRepository.findAllByUserId(userId)).thenReturn(List.of(
                income, pix, cardPurchase, invoicePayment, transferToSavings, futureProjected
        ));

        var useCase = new ListAccountsUseCase(accountRepository, transactionRepository);
        var results = useCase.executeWithBalances(userId);

        assertThat(results).hasSize(2);
        // Checking: 1000 + 4000 - 1200.50 - 300 - 500 = 2999.50 (ignora cardPurchase e futureProjected)
        assertThat(results.get(0).currentBalance()).isEqualByComparingTo("2999.50");
        // Savings: 500 + 500 = 1000.00
        assertThat(results.get(1).currentBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("UpdateAccountUseCase: reconcilia initial_balance automaticamente a partir do saldo real informado hoje")
    void shouldReconcileInitialBalanceFromTargetCurrentBalance() {
        UUID userId = UUID.randomUUID();
        LocalDate today = LocalDate.now();
        var account = Account.create(userId, "Conta Principal", AccountType.CHECKING, BigDecimal.ZERO);

        // Movimentações até hoje: +12000.00 - 10980.70 = +1019.30
        var income = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("12000.00"),
                today.minusDays(10), today.minusDays(10), "Entradas", account.getId(), null, null, null);
        var expense = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("10980.70"),
                today.minusDays(5), today.minusDays(5), "Saídas", account.getId(), null, null, null);
        var future = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("15619.17"),
                today.plusMonths(2), today.plusMonths(2), "Projeções 2027", account.getId(), null, null, null);

        when(accountRepository.findByIdAndUserId(account.getId(), userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserId(userId)).thenReturn(List.of(income, expense, future));
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

        var useCase = new UpdateAccountUseCase(accountRepository, transactionRepository);

        // Usuário informa que hoje tem R$ 5.400,00 no banco
        var result = useCase.execute(userId, account.getId(), "Nubank Conta", AccountType.CHECKING, null, new BigDecimal("5400.00"));

        assertThat(result.account().getName()).isEqualTo("Nubank Conta");
        // initialBalance necessário = 5400.00 - 1019.30 = 4380.70
        assertThat(result.account().getInitialBalance()).isEqualByComparingTo("4380.70");
        assertThat(result.currentBalance()).isEqualByComparingTo("5400.00");

        var captor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(captor.capture());
        assertThat(captor.getValue().getInitialBalance()).isEqualByComparingTo("4380.70");
    }

    @Test
    @DisplayName("UpdateAccountUseCase: suporta ajuste para saldo zero ou negativo (cheque especial)")
    void shouldSupportZeroAndNegativeTargetBalances() {
        UUID userId = UUID.randomUUID();
        LocalDate today = LocalDate.now();
        var account = Account.create(userId, "Conta Principal", AccountType.CHECKING, BigDecimal.ZERO);

        var income = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("1000.00"),
                today.minusDays(1), today.minusDays(1), "Entrada", account.getId(), null, null, null);

        when(accountRepository.findByIdAndUserId(account.getId(), userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserId(userId)).thenReturn(List.of(income));
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

        var useCase = new UpdateAccountUseCase(accountRepository, transactionRepository);

        // Saldo real hoje: -250.50 -> initialBalance = -250.50 - 1000.00 = -1250.50
        var result = useCase.execute(userId, account.getId(), "Conta Principal", AccountType.CHECKING, null, new BigDecimal("-250.50"));

        assertThat(result.account().getInitialBalance()).isEqualByComparingTo("-1250.50");
        assertThat(result.currentBalance()).isEqualByComparingTo("-250.50");
    }

    @Test
    @DisplayName("UpdateAccountUseCase: bloqueia atualização de conta de outro usuário (Anti-IDOR)")
    void shouldRejectUpdatingAccountOfAnotherUser() {
        UUID ownerId = UUID.randomUUID();
        UUID attackerId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        when(accountRepository.findByIdAndUserId(accountId, attackerId)).thenReturn(Optional.empty());

        var useCase = new UpdateAccountUseCase(accountRepository, transactionRepository);

        assertThatThrownBy(() -> useCase.execute(attackerId, accountId, "Hack", AccountType.CHECKING, null, new BigDecimal("9999.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Conta não encontrada");
    }
}
