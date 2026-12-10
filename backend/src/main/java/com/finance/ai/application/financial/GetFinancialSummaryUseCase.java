package com.finance.ai.application.financial;

import com.finance.ai.domain.financial.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Caso de uso determinístico para sumarização financeira de um usuário.
 * NUNCA utiliza float/double e NUNCA delega contas para inteligência artificial.
 */
@Service
public class GetFinancialSummaryUseCase {

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;

    public GetFinancialSummaryUseCase(TransactionRepository transactionRepository,
                                     AccountRepository accountRepository) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public FinancialSummaryResult execute(UUID userId, LocalDate startDate, LocalDate endDate) {
        return execute(userId, startDate, endDate, TransactionDateMode.ACCRUAL);
    }

    @Transactional(readOnly = true)
    public FinancialSummaryResult execute(UUID userId, LocalDate startDate, LocalDate endDate, TransactionDateMode dateMode) {
        var transactions = (startDate != null && endDate != null)
                ? (dateMode == TransactionDateMode.SETTLEMENT
                        ? transactionRepository.findAllByUserIdAndPeriod(userId, startDate, endDate, TransactionDateMode.SETTLEMENT)
                        : transactionRepository.findAllByUserIdAndPeriod(userId, startDate, endDate))
                : transactionRepository.findAllByUserId(userId);

        var totalIncome = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        var totalExpense = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);

        for (var t : transactions) {
            if (t.getStatus() == TransactionStatus.COMPLETED) {
                if (isSavingsGoalMovement(t.getNotes())) {
                    // Aportes e resgates de metas são realocações de patrimônio, não receitas nem despesas de consumo
                    continue;
                }
                if (t.getType() == TransactionType.INCOME) {
                    totalIncome = totalIncome.add(t.getAmount());
                } else if (t.getType() == TransactionType.EXPENSE) {
                    totalExpense = totalExpense.add(t.getAmount());
                }
                // Prevenção de dupla contagem: TRANSFER e INVOICE_PAYMENT não distorcem o total de consumo.
            }
        }

        var netSavings = totalIncome.subtract(totalExpense).setScale(2, RoundingMode.HALF_EVEN);

        // Saldo real consolidado das contas ativas (initialBalance + entradas vinculadas - saídas vinculadas)
        var accounts = accountRepository.findAllByUserId(userId);
        var activeAccountIds = new java.util.HashSet<UUID>();
        var totalAccounts = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        for (var a : accounts) {
            if (a.isActive()) {
                activeAccountIds.add(a.getId());
                totalAccounts = totalAccounts.add(a.getInitialBalance());
            }
        }

        if (!activeAccountIds.isEmpty()) {
            var allUserTxs = (startDate != null && endDate != null)
                    ? transactionRepository.findAllByUserId(userId)
                    : transactions;
            if (allUserTxs != null) {
                for (var t : allUserTxs) {
                    if (t.getStatus() != TransactionStatus.COMPLETED) {
                        continue;
                    }
                    UUID srcAcc = t.getAccountId();
                    UUID dstAcc = t.getDestinationAccountId();
                    if (t.getType() == TransactionType.INCOME) {
                        if (srcAcc != null && activeAccountIds.contains(srcAcc)) {
                            totalAccounts = totalAccounts.add(t.getAmount());
                        }
                    } else if (t.getType() == TransactionType.EXPENSE || t.getType() == TransactionType.INVOICE_PAYMENT) {
                        if (srcAcc != null && activeAccountIds.contains(srcAcc)) {
                            totalAccounts = totalAccounts.subtract(t.getAmount());
                        }
                    } else if (t.getType() == TransactionType.TRANSFER) {
                        if (srcAcc != null && activeAccountIds.contains(srcAcc)) {
                            totalAccounts = totalAccounts.subtract(t.getAmount());
                        }
                        if (dstAcc != null && activeAccountIds.contains(dstAcc)) {
                            totalAccounts = totalAccounts.add(t.getAmount());
                        }
                    }
                }
            }
        }
        totalAccounts = totalAccounts.setScale(2, RoundingMode.HALF_EVEN);

        return new FinancialSummaryResult(
                totalIncome,
                totalExpense,
                netSavings,
                totalAccounts,
                transactions.size()
        );
    }

    private static boolean isSavingsGoalMovement(String notes) {
        if (notes == null || notes.isBlank()) {
            return false;
        }
        return notes.startsWith("SAVINGS_GOAL_DEPOSIT:") || notes.startsWith("SAVINGS_GOAL_WITHDRAW:");
    }
}
