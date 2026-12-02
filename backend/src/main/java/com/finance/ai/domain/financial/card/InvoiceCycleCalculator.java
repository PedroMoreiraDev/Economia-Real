package com.finance.ai.domain.financial.card;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Serviço de domínio puro responsável pelo cálculo determinístico de ciclos de fatura
 * (mês de referência, data de fechamento e data de vencimento) para cartões de crédito.
 */
public final class InvoiceCycleCalculator {

    private InvoiceCycleCalculator() {
    }

    /**
     * Determina o mês de referência (dia 1 do mês) da fatura onde uma compra realizada
     * em {@code purchaseDate} será alocada dado o {@code closingDay} do cartão.
     *
     * <p>Regra de mercado: compras realizadas até o dia de fechamento (inclusive) entram
     * na fatura do mês corrente; compras após o fechamento entram na fatura do mês seguinte.</p>
     */
    public static LocalDate resolveInvoiceMonth(LocalDate purchaseDate, int closingDay) {
        Objects.requireNonNull(purchaseDate, "Data da compra é obrigatória.");
        validateDay(closingDay, "Dia de fechamento");

        int effectiveClosingDay = Math.min(closingDay, purchaseDate.lengthOfMonth());
        if (purchaseDate.getDayOfMonth() <= effectiveClosingDay) {
            return purchaseDate.withDayOfMonth(1);
        }
        return purchaseDate.plusMonths(1).withDayOfMonth(1);
    }

    /**
     * Calcula a data exata de fechamento para o mês de referência informado,
     * respeitando meses mais curtos (ex.: fevereiro com 28/29 dias).
     */
    public static LocalDate resolveClosingDate(LocalDate referenceMonth, int closingDay) {
        Objects.requireNonNull(referenceMonth, "Mês de referência é obrigatório.");
        validateDay(closingDay, "Dia de fechamento");

        LocalDate normalized = referenceMonth.withDayOfMonth(1);
        int effectiveClosing = Math.min(closingDay, normalized.lengthOfMonth());
        return normalized.withDayOfMonth(effectiveClosing);
    }

    /**
     * Calcula a data de vencimento da fatura.
     * Se {@code dueDay < closingDay}, o vencimento ocorre no mês seguinte ao fechamento.
     */
    public static LocalDate resolveDueDate(LocalDate referenceMonth, int closingDay, int dueDay) {
        Objects.requireNonNull(referenceMonth, "Mês de referência é obrigatório.");
        validateDay(closingDay, "Dia de fechamento");
        validateDay(dueDay, "Dia de vencimento");

        LocalDate normalized = referenceMonth.withDayOfMonth(1);
        if (dueDay < closingDay) {
            LocalDate nextMonth = normalized.plusMonths(1);
            int effectiveDue = Math.min(dueDay, nextMonth.lengthOfMonth());
            return nextMonth.withDayOfMonth(effectiveDue);
        }
        int effectiveDue = Math.min(dueDay, normalized.lengthOfMonth());
        return normalized.withDayOfMonth(effectiveDue);
    }

    private static void validateDay(int day, String label) {
        if (day < 1 || day > 31) {
            throw new IllegalArgumentException(label + " deve estar entre 1 e 31.");
        }
    }
}
