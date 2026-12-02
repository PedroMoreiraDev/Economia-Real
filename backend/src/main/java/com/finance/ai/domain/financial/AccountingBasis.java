package com.finance.ai.domain.financial;

/**
 * Regime contábil utilizado para agrupamento e visualização de movimentações por período.
 * <ul>
 *   <li>{@link #CASH}: Regime de Caixa / Faturas — considera a data de liquidação ou vencimento da fatura ({@code settlementDate}).</li>
 *   <li>{@link #ACCRUAL}: Regime de Competência — considera a data efetiva em que a compra ou receita foi contratada ({@code accrualDate}).</li>
 * </ul>
 */
public enum AccountingBasis {
    CASH,
    ACCRUAL;

    public static AccountingBasis fromStringOrDefault(String value, AccountingBasis fallback) {
        if (value == null || value.isBlank()) {
            return fallback != null ? fallback : CASH;
        }
        String normalized = value.trim().toUpperCase();
        return switch (normalized) {
            case "CASH", "CAIXA", "INVOICE", "FATURA" -> CASH;
            case "ACCRUAL", "COMPETENCIA", "COMPETÊNCIA", "PURCHASE" -> ACCRUAL;
            default -> fallback != null ? fallback : CASH;
        };
    }
}
