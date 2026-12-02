package com.finance.ai.application.financial;

import com.finance.ai.domain.financial.*;
import com.finance.ai.domain.financial.card.CreditCard;
import com.finance.ai.domain.financial.card.CreditCardInvoice;
import com.finance.ai.domain.financial.card.CreditCardInvoiceRepository;
import com.finance.ai.domain.financial.card.CreditCardRepository;
import com.finance.ai.domain.financial.card.InvoiceStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * Caso de uso determinístico para sumarização financeira de um usuário.
 * Suporta visualização em regime de Caixa (CASH / Faturas) e Competência (ACCRUAL / Compra),
 * calcula o saldo real consolidado das contas, total em faturas abertas e Saldo Livre Real.
 * NUNCA utiliza float/double e NUNCA delega contas para inteligência artificial.
 */
@Service
public class GetFinancialSummaryUseCase {

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CreditCardRepository creditCardRepository;
    private final CreditCardInvoiceRepository invoiceRepository;

    public GetFinancialSummaryUseCase(TransactionRepository transactionRepository,
                                      AccountRepository accountRepository) {
        this(transactionRepository, accountRepository, null, null);
    }

    @Autowired
    public GetFinancialSummaryUseCase(TransactionRepository transactionRepository,
                                      AccountRepository accountRepository,
                                      @Autowired(required = false) CreditCardRepository creditCardRepository,
                                      @Autowired(required = false) CreditCardInvoiceRepository invoiceRepository) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.creditCardRepository = creditCardRepository;
        this.invoiceRepository = invoiceRepository;
    }

    @Transactional(readOnly = true)
    public FinancialSummaryResult execute(UUID userId, LocalDate startDate, LocalDate endDate) {
        return execute(userId, startDate, endDate, AccountingBasis.ACCRUAL);
    }

    @Transactional(readOnly = true)
    public FinancialSummaryResult execute(UUID userId, LocalDate startDate, LocalDate endDate, AccountingBasis basis) {
        AccountingBasis effectiveBasis = basis != null ? basis : AccountingBasis.CASH;

        List<Transaction> periodTransactions = (startDate != null && endDate != null)
                ? transactionRepository.findAllByUserIdAndPeriod(userId, startDate, endDate, effectiveBasis)
                : transactionRepository.findAllByUserId(userId);

        BigDecimal totalIncome = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        BigDecimal totalExpense = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);

        for (Transaction t : periodTransactions) {
            if (t.getStatus() == TransactionStatus.COMPLETED) {
                if (t.getType() == TransactionType.INCOME) {
                    totalIncome = totalIncome.add(t.getAmount());
                } else if (t.getType() == TransactionType.EXPENSE) {
                    totalExpense = totalExpense.add(t.getAmount());
                }
                // Prevenção de dupla contagem: TRANSFER e INVOICE_PAYMENT não distorcem o total de consumo.
            }
        }

        BigDecimal netSavings = totalIncome.subtract(totalExpense).setScale(2, RoundingMode.HALF_EVEN);

        // Saldo real consolidado das contas ativas (initial_balance + movimentações efetivadas em conta)
        List<Account> accounts = accountRepository.findAllByUserId(userId);
        Set<UUID> activeAccountIds = new HashSet<>();
        BigDecimal totalAccountBalance = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        for (Account a : accounts) {
            if (a.isActive()) {
                activeAccountIds.add(a.getId());
                totalAccountBalance = totalAccountBalance.add(a.getInitialBalance());
            }
        }

        if (!activeAccountIds.isEmpty()) {
            List<Transaction> allTransactions = (startDate == null || endDate == null)
                    ? periodTransactions
                    : transactionRepository.findAllByUserId(userId);

            // Regra contábil: Saldo em Conta (Hoje) considera APENAS movimentações efetivadas até hoje
            // (despesas/receitas projetadas para datas futuras não alteram o saldo bancário atual).
            LocalDate today = LocalDate.now();

            if (allTransactions != null) {
                for (Transaction t : allTransactions) {
                    if (t.getStatus() != TransactionStatus.COMPLETED) {
                        continue;
                    }
                    LocalDate effectiveDate = t.getSettlementDate() != null ? t.getSettlementDate() : t.getAccrualDate();
                    if (effectiveDate != null && effectiveDate.isAfter(today)) {
                        continue;
                    }
                    UUID src = t.getAccountId();
                    UUID dst = t.getDestinationAccountId();
                    boolean srcActive = src != null && activeAccountIds.contains(src);
                    boolean dstActive = dst != null && activeAccountIds.contains(dst);

                    switch (t.getType()) {
                        case INCOME -> {
                            if (srcActive) {
                                totalAccountBalance = totalAccountBalance.add(t.getAmount());
                            }
                        }
                        case EXPENSE -> {
                            // Compras vinculadas a fatura de cartão NÃO debitam a conta bancária até o pagamento da fatura
                            if (srcActive && t.getInvoiceId() == null) {
                                totalAccountBalance = totalAccountBalance.subtract(t.getAmount());
                            }
                        }
                        case INVOICE_PAYMENT -> {
                            if (srcActive) {
                                totalAccountBalance = totalAccountBalance.subtract(t.getAmount());
                            }
                        }
                        case TRANSFER -> {
                            if (srcActive) {
                                totalAccountBalance = totalAccountBalance.subtract(t.getAmount());
                            }
                            if (dstActive) {
                                totalAccountBalance = totalAccountBalance.add(t.getAmount());
                            }
                        }
                    }
                }
            }
        }

        totalAccountBalance = totalAccountBalance.setScale(2, RoundingMode.HALF_EVEN);

        // Total pendente em faturas não pagas com vencimento até o fim do período consultado (ou mês atual)
        // Parcelas de faturas futuras (meses seguintes) comprometem o limite do cartão, mas não o saldo bancário de hoje.
        LocalDate invoiceCutoff = endDate != null
                ? endDate
                : LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth());
        BigDecimal openInvoicesTotal = computeOpenInvoicesTotal(userId, invoiceCutoff);

        // Saldo Livre Real = Saldo em Conta (Hoje) - Faturas a Pagar até o período
        BigDecimal availableBalance = totalAccountBalance.subtract(openInvoicesTotal).setScale(2, RoundingMode.HALF_EVEN);

        return new FinancialSummaryResult(
                totalIncome,
                totalExpense,
                netSavings,
                totalAccountBalance,
                openInvoicesTotal,
                availableBalance,
                periodTransactions.size(),
                effectiveBasis.name()
        );
    }

    private BigDecimal computeOpenInvoicesTotal(UUID userId, LocalDate dueDateCutoff) {
        if (creditCardRepository == null || invoiceRepository == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        }

        List<CreditCard> cards = creditCardRepository.findAllByUserId(userId);
        if (cards == null || cards.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        }

        List<UUID> activeCardIds = cards.stream()
                .filter(CreditCard::isActive)
                .map(CreditCard::getId)
                .toList();
        if (activeCardIds.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        }

        List<CreditCardInvoice> invoices = invoiceRepository.findAllByCreditCardIdIn(activeCardIds);
        if (invoices == null || invoices.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        }

        List<CreditCardInvoice> unpaidInvoices = invoices.stream()
                .filter(inv -> inv.getStatus() != InvoiceStatus.PAID)
                .filter(inv -> dueDateCutoff == null || !inv.getDueDate().isAfter(dueDateCutoff))
                .toList();
        if (unpaidInvoices.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        }

        List<UUID> unpaidIds = unpaidInvoices.stream().map(CreditCardInvoice::getId).toList();
        List<Transaction> invoiceTransactions = transactionRepository.findAllByUserIdAndInvoiceIdIn(userId, unpaidIds);

        Map<UUID, BigDecimal> spentByInvoice = new HashMap<>();
        if (invoiceTransactions != null) {
            for (Transaction tx : invoiceTransactions) {
                if (tx.getInvoiceId() != null
                        && tx.getStatus() == TransactionStatus.COMPLETED
                        && tx.getType() == TransactionType.EXPENSE) {
                    spentByInvoice.merge(tx.getInvoiceId(), tx.getAmount(), BigDecimal::add);
                }
            }
        }

        BigDecimal totalPending = BigDecimal.ZERO;
        for (CreditCardInvoice inv : unpaidInvoices) {
            BigDecimal invoiceSpent = spentByInvoice.getOrDefault(inv.getId(), BigDecimal.ZERO);
            BigDecimal paid = inv.getPaidAmount() != null ? inv.getPaidAmount() : BigDecimal.ZERO;
            BigDecimal remaining = invoiceSpent.subtract(paid).max(BigDecimal.ZERO);
            totalPending = totalPending.add(remaining);
        }

        return totalPending.setScale(2, RoundingMode.HALF_EVEN);
    }
}
