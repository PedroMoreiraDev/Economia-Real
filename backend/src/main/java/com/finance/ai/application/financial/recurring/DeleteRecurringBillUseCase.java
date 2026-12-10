package com.finance.ai.application.financial.recurring;

import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.recurring.RecurringBillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class DeleteRecurringBillUseCase {

    private final RecurringBillRepository recurringBillRepository;
    private final TransactionRepository transactionRepository;

    public DeleteRecurringBillUseCase(RecurringBillRepository recurringBillRepository,
                                      TransactionRepository transactionRepository) {
        this.recurringBillRepository = recurringBillRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public void execute(UUID authenticatedUserId, UUID billId) {
        var existing = recurringBillRepository.findByIdAndUserId(billId, authenticatedUserId)
                .orElseThrow(() -> new IllegalArgumentException("Despesa recorrente não encontrada ou não pertence ao usuário."));

        // Remove apenas movimentações do mês atual e futuras, preservando o histórico de meses passados já pagos
        String prefix = "RECURRING_BILL:" + existing.getId();
        var firstDayOfCurrentMonth = java.time.LocalDate.now().withDayOfMonth(1);
        var linkedTransactions = transactionRepository.findAllByUserIdAndNotesStartingWith(authenticatedUserId, prefix);
        for (var tx : linkedTransactions) {
            if (!tx.getAccrualDate().isBefore(firstDayOfCurrentMonth)) {
                transactionRepository.deleteByIdAndUserId(tx.getId(), authenticatedUserId);
            }
        }

        // Remove o registro da despesa fixa
        recurringBillRepository.deleteByIdAndUserId(existing.getId(), authenticatedUserId);
    }
}
