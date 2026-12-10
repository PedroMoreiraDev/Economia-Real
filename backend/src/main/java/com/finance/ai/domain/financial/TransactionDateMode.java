package com.finance.ai.domain.financial;

/**
 * Critério de data utilizado para filtrar e consolidar movimentações em um período mensal:
 * - ACCRUAL: Data do gasto / competência (accrual_date) — padrão da plataforma.
 * - SETTLEMENT: Data de vencimento da fatura / liquidação (COALESCE(settlement_date, accrual_date)).
 */
public enum TransactionDateMode {
    ACCRUAL,
    SETTLEMENT
}
