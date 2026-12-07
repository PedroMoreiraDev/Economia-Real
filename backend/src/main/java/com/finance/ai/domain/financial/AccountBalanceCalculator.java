package com.finance.ai.domain.financial;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * Serviço de domínio puro e determinístico para cálculo de saldo bancário atual das contas.
 * Fonte única de verdade compartilhada entre resumo financeiro, listagem e ajuste de contas.
 *
 * Regras contábeis:
 * - Considera apenas transações COMPLETED efetivadas até a data de referência (<= referenceDate).
 * - Compras vinculadas a fatura de cartão (invoiceId != null) não debitam a conta bancária;
 *   o débito ocorre apenas no lançamento INVOICE_PAYMENT.
 * - Precisão estritamente BigDecimal escala 2 com RoundingMode.HALF_EVEN.
 */
public final class AccountBalanceCalculator {

    private AccountBalanceCalculator() {
    }

    /**
     * Calcula o saldo líquido das movimentações efetivadas até {@code referenceDate} para cada conta ativa,
     * SEM somar o initial_balance.
     */
    public static Map<UUID, BigDecimal> computeNetMovementsByAccount(
            Collection<UUID> accountIds,
            List<Transaction> transactions,
            LocalDate referenceDate) {

        Map<UUID, BigDecimal> movements = new HashMap<>();
        if (accountIds == null || accountIds.isEmpty()) {
            return movements;
        }
        Set<UUID> trackedIds = new HashSet<>(accountIds);
        for (UUID id : trackedIds) {
            movements.put(id, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN));
        }

        if (transactions == null || transactions.isEmpty()) {
            return movements;
        }

        LocalDate cutoff = referenceDate != null ? referenceDate : LocalDate.now();

        for (Transaction t : transactions) {
            if (t == null || t.getStatus() != TransactionStatus.COMPLETED) {
                continue;
            }
            LocalDate effectiveDate = t.getSettlementDate() != null ? t.getSettlementDate() : t.getAccrualDate();
            if (effectiveDate != null && effectiveDate.isAfter(cutoff)) {
                continue;
            }

            UUID src = t.getAccountId();
            UUID dst = t.getDestinationAccountId();
            boolean srcTracked = src != null && trackedIds.contains(src);
            boolean dstTracked = dst != null && trackedIds.contains(dst);

            switch (t.getType()) {
                case INCOME -> {
                    if (srcTracked) {
                        movements.put(src, movements.get(src).add(t.getAmount()));
                    }
                }
                case EXPENSE -> {
                    if (srcTracked && t.getInvoiceId() == null) {
                        movements.put(src, movements.get(src).subtract(t.getAmount()));
                    }
                }
                case INVOICE_PAYMENT -> {
                    if (srcTracked) {
                        movements.put(src, movements.get(src).subtract(t.getAmount()));
                    }
                }
                case TRANSFER -> {
                    if (srcTracked) {
                        movements.put(src, movements.get(src).subtract(t.getAmount()));
                    }
                    if (dstTracked) {
                        movements.put(dst, movements.get(dst).add(t.getAmount()));
                    }
                }
            }
        }

        movements.replaceAll((k, v) -> v.setScale(2, RoundingMode.HALF_EVEN));
        return movements;
    }

    /**
     * Calcula o saldo atual consolidado (initial_balance + movimentações efetivadas até referenceDate)
     * para cada conta fornecida.
     */
    public static Map<UUID, BigDecimal> computeCurrentBalances(
            List<Account> accounts,
            List<Transaction> transactions,
            LocalDate referenceDate) {

        Map<UUID, BigDecimal> balances = new LinkedHashMap<>();
        if (accounts == null || accounts.isEmpty()) {
            return balances;
        }

        List<UUID> ids = accounts.stream().map(Account::getId).toList();
        Map<UUID, BigDecimal> netMovements = computeNetMovementsByAccount(ids, transactions, referenceDate);

        for (Account account : accounts) {
            BigDecimal initial = account.getInitialBalance() != null
                    ? account.getInitialBalance()
                    : BigDecimal.ZERO;
            BigDecimal moved = netMovements.getOrDefault(account.getId(), BigDecimal.ZERO);
            balances.put(account.getId(), initial.add(moved).setScale(2, RoundingMode.HALF_EVEN));
        }

        return balances;
    }

    /**
     * Calcula qual initial_balance é necessário para que a conta feche exatamente no saldo real informado hoje.
     * Fórmula: requiredInitialBalance = targetCurrentBalance - netMovementsUpToToday.
     */
    public static BigDecimal resolveInitialBalanceForTarget(
            BigDecimal targetCurrentBalance,
            BigDecimal netMovementsUpToToday) {
        BigDecimal target = targetCurrentBalance != null ? targetCurrentBalance : BigDecimal.ZERO;
        BigDecimal moved = netMovementsUpToToday != null ? netMovementsUpToToday : BigDecimal.ZERO;
        return target.subtract(moved).setScale(2, RoundingMode.HALF_EVEN);
    }
}
