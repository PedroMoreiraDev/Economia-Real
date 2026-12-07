package com.finance.ai.application.financial;

import com.finance.ai.domain.financial.Account;
import com.finance.ai.domain.financial.AccountBalanceCalculator;
import com.finance.ai.domain.financial.AccountRepository;
import com.finance.ai.domain.financial.AccountType;
import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Caso de uso para atualizar nome, tipo e/ou conciliar o saldo real de uma conta bancária do usuário.
 *
 * Quando {@code targetCurrentBalance} é fornecido (ex.: "Quanto tenho no banco hoje?"),
 * o sistema calcula deterministicamente o {@code initial_balance} necessário para que o saldo
 * calculado hoje feche exatamente no valor informado, sem alterar nenhuma transação histórica.
 */
@Service
public class UpdateAccountUseCase {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    public UpdateAccountUseCase(AccountRepository accountRepository,
                                TransactionRepository transactionRepository) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    public record UpdatedAccountResult(Account account, BigDecimal currentBalance) {}

    @Transactional
    public UpdatedAccountResult execute(UUID userId,
                                        UUID accountId,
                                        String name,
                                        AccountType type,
                                        BigDecimal initialBalance,
                                        BigDecimal targetCurrentBalance) {
        Account existing = accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Conta não encontrada."));

        List<Transaction> userTransactions = transactionRepository.findAllByUserId(userId);
        Map<UUID, BigDecimal> netMovements = AccountBalanceCalculator.computeNetMovementsByAccount(
                List.of(existing.getId()), userTransactions, LocalDate.now()
        );
        BigDecimal moved = netMovements.getOrDefault(existing.getId(), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN));

        BigDecimal resolvedInitialBalance;
        if (targetCurrentBalance != null) {
            resolvedInitialBalance = AccountBalanceCalculator.resolveInitialBalanceForTarget(targetCurrentBalance, moved);
        } else if (initialBalance != null) {
            resolvedInitialBalance = initialBalance.setScale(2, RoundingMode.HALF_EVEN);
        } else {
            resolvedInitialBalance = existing.getInitialBalance();
        }

        Account updated = existing.updateDetails(name, type, resolvedInitialBalance);
        Account saved = accountRepository.save(updated);
        BigDecimal currentBalance = saved.getInitialBalance().add(moved).setScale(2, RoundingMode.HALF_EVEN);

        return new UpdatedAccountResult(saved, currentBalance);
    }
}
