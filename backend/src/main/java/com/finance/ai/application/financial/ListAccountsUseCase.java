package com.finance.ai.application.financial;

import com.finance.ai.domain.financial.Account;
import com.finance.ai.domain.financial.AccountBalanceCalculator;
import com.finance.ai.domain.financial.AccountRepository;
import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ListAccountsUseCase {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    @Autowired
    public ListAccountsUseCase(AccountRepository accountRepository,
                               TransactionRepository transactionRepository) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    public ListAccountsUseCase(AccountRepository accountRepository) {
        this(accountRepository, null);
    }

    public record AccountWithBalance(Account account, BigDecimal currentBalance) {}

    @Transactional(readOnly = true)
    public List<Account> execute(UUID userId) {
        return accountRepository.findAllByUserId(userId);
    }

    @Transactional(readOnly = true)
    public List<AccountWithBalance> executeWithBalances(UUID userId) {
        List<Account> accounts = accountRepository.findAllByUserId(userId);
        if (accounts.isEmpty()) {
            return List.of();
        }
        List<Transaction> transactions = transactionRepository != null
                ? transactionRepository.findAllByUserId(userId)
                : List.of();
        Map<UUID, BigDecimal> balances = AccountBalanceCalculator.computeCurrentBalances(
                accounts, transactions, LocalDate.now()
        );
        return accounts.stream()
                .map(acc -> new AccountWithBalance(acc, balances.getOrDefault(acc.getId(), acc.getInitialBalance())))
                .toList();
    }
}
