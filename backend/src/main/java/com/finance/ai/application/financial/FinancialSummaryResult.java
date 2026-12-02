package com.finance.ai.application.financial;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record FinancialSummaryResult(
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        BigDecimal netSavings,
        BigDecimal totalAccountBalance,
        BigDecimal openInvoicesTotal,
        BigDecimal availableBalance,
        long transactionCount,
        String accountingBasis
) {
    public FinancialSummaryResult(BigDecimal totalIncome,
                                  BigDecimal totalExpense,
                                  BigDecimal netSavings,
                                  BigDecimal totalAccountBalance,
                                  long transactionCount) {
        this(
                totalIncome,
                totalExpense,
                netSavings,
                totalAccountBalance,
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN),
                totalAccountBalance != null ? totalAccountBalance.setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN),
                transactionCount,
                "ACCRUAL"
        );
    }
}
