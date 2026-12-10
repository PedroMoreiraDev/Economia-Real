package com.finance.ai.application.financial.recurring;

import com.finance.ai.application.financial.CreateTransactionUseCase;
import com.finance.ai.application.financial.card.CreateCreditCardPurchaseUseCase;
import com.finance.ai.application.financial.recurring.dto.PayRecurringBillCommand;
import com.finance.ai.domain.financial.TransactionType;
import com.finance.ai.domain.financial.recurring.RecurringBillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
public class PayRecurringBillUseCase {

    private final RecurringBillRepository recurringBillRepository;
    private final CreateTransactionUseCase createTransactionUseCase;
    private final CreateCreditCardPurchaseUseCase createCreditCardPurchaseUseCase;

    public PayRecurringBillUseCase(RecurringBillRepository recurringBillRepository,
                                  CreateTransactionUseCase createTransactionUseCase,
                                  CreateCreditCardPurchaseUseCase createCreditCardPurchaseUseCase) {
        this.recurringBillRepository = recurringBillRepository;
        this.createTransactionUseCase = createTransactionUseCase;
        this.createCreditCardPurchaseUseCase = createCreditCardPurchaseUseCase;
    }

    @Transactional
    public void execute(UUID authenticatedUserId, UUID billId, PayRecurringBillCommand cmd) {
        var bill = recurringBillRepository.findByIdAndUserId(billId, authenticatedUserId)
                .orElseThrow(() -> new IllegalArgumentException("Despesa recorrente não encontrada ou não pertence ao usuário."));

        boolean hasExplicitPaymentDate = cmd != null && cmd.paymentDate() != null;
        LocalDate basePaymentDate = hasExplicitPaymentDate
                ? cmd.paymentDate()
                : bill.calculateDueDate(LocalDate.now());

        boolean explicitAccountOnly = cmd != null && cmd.accountId() != null && cmd.creditCardId() == null;
        UUID targetCardId = explicitAccountOnly
                ? null
                : ((cmd != null && cmd.creditCardId() != null) ? cmd.creditCardId() : bill.getCreditCardId());

        UUID targetAccountId = (cmd != null && cmd.accountId() != null)
                ? cmd.accountId()
                : bill.getAccountId();

        int monthsToLaunch = (cmd != null && cmd.replicateMonths() != null && cmd.replicateMonths() > 0)
                ? cmd.replicateMonths()
                : 1;

        if (monthsToLaunch > 60) {
            throw new IllegalArgumentException("O período máximo de replicação de despesas é de 60 meses.");
        }

        for (int i = 0; i < monthsToLaunch; i++) {
            String counter = monthsToLaunch > 1 ? " (" + (i + 1) + "/" + monthsToLaunch + ")" : "";
            String notes = "RECURRING_BILL:" + bill.getId() + counter + " | Lançamento do custo fixo: " + bill.getDescription();

            LocalDate paymentDate;
            if (i == 0 && hasExplicitPaymentDate) {
                // Preserva a data exata escolhida pelo usuário para o lançamento atual
                paymentDate = basePaymentDate;
            } else if (bill.getFrequency() == com.finance.ai.domain.financial.recurring.RecurringFrequency.WEEKLY) {
                paymentDate = basePaymentDate.plusWeeks(i);
            } else if (bill.getFrequency() == com.finance.ai.domain.financial.recurring.RecurringFrequency.YEARLY) {
                LocalDate targetYearDate = basePaymentDate.plusYears(i);
                int maxDay = targetYearDate.lengthOfMonth();
                paymentDate = targetYearDate.withDayOfMonth(Math.min(bill.getDayOfMonth(), maxDay));
            } else {
                LocalDate targetMonthDate = basePaymentDate.plusMonths(i);
                int maxDay = targetMonthDate.lengthOfMonth();
                int targetDay = Math.min(bill.getDayOfMonth(), maxDay);
                paymentDate = targetMonthDate.withDayOfMonth(targetDay);
            }

            if (targetCardId != null) {
                createCreditCardPurchaseUseCase.execute(
                        authenticatedUserId,
                        targetCardId,
                        bill.getDescription(),
                        bill.getAmount(),
                        1,
                        paymentDate,
                        bill.getCategoryId(),
                        notes
                );
            } else {
                createTransactionUseCase.execute(
                        authenticatedUserId,
                        TransactionType.EXPENSE,
                        bill.getAmount(),
                        paymentDate,
                        paymentDate,
                        bill.getDescription(),
                        targetAccountId,
                        null,
                        bill.getCategoryId(),
                        notes
                );
            }
        }
    }
}
