package com.finance.ai.application.financial.card;

import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.card.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class UpdateCreditCardUseCase {

    private final CreditCardRepository creditCardRepository;
    private final CreditCardInvoiceRepository invoiceRepository;
    private final TransactionRepository transactionRepository;

    public UpdateCreditCardUseCase(CreditCardRepository creditCardRepository) {
        this(creditCardRepository, null, null);
    }

    @Autowired
    public UpdateCreditCardUseCase(CreditCardRepository creditCardRepository,
                                   @Autowired(required = false) CreditCardInvoiceRepository invoiceRepository,
                                   @Autowired(required = false) TransactionRepository transactionRepository) {
        this.creditCardRepository = creditCardRepository;
        this.invoiceRepository = invoiceRepository;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Atualiza dados do cartão garantindo isolamento Anti-IDOR.
     * Caso o dia de fechamento ou vencimento seja alterado, sincroniza automaticamente
     * as datas das faturas ainda em aberto (OPEN) e o settlementDate de seus lançamentos,
     * preservando intactas faturas já fechadas ou pagas.
     */
    @Transactional
    public CreditCard execute(UUID userId, UUID cardId, String name, BigDecimal creditLimit, int closingDay, int dueDay) {
        var existing = creditCardRepository.findByIdAndUserId(cardId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Cartão de crédito não encontrado ou não pertence ao usuário."));

        boolean cycleChanged = existing.getClosingDay() != closingDay || existing.getDueDay() != dueDay;
        var updated = existing.withUpdates(name, creditLimit, closingDay, dueDay);
        var saved = creditCardRepository.save(updated);

        if (cycleChanged && invoiceRepository != null) {
            List<CreditCardInvoice> invoices = invoiceRepository.findAllByCreditCardId(saved.getId());
            for (CreditCardInvoice inv : invoices) {
                if (inv.getStatus() == InvoiceStatus.OPEN) {
                    LocalDate newClosing = InvoiceCycleCalculator.resolveClosingDate(inv.getReferenceMonth(), saved.getClosingDay());
                    LocalDate newDue = InvoiceCycleCalculator.resolveDueDate(inv.getReferenceMonth(), saved.getClosingDay(), saved.getDueDay());

                    if (!newClosing.equals(inv.getClosingDate()) || !newDue.equals(inv.getDueDate())) {
                        var updatedInv = new CreditCardInvoice(
                                inv.getId(),
                                inv.getCreditCardId(),
                                inv.getReferenceMonth(),
                                newClosing,
                                newDue,
                                inv.getStatus(),
                                inv.getPaidAmount(),
                                inv.getPaidAt(),
                                inv.getCreatedAt(),
                                Instant.now()
                        );
                        invoiceRepository.save(updatedInv);

                        if (transactionRepository != null) {
                            List<Transaction> txs = transactionRepository.findAllByUserIdAndInvoiceId(userId, inv.getId());
                            for (Transaction tx : txs) {
                                var syncedTx = tx.withUpdates(
                                        tx.getType(),
                                        tx.getAmount(),
                                        tx.getAccrualDate(),
                                        newDue,
                                        tx.getDescription(),
                                        tx.getAccountId(),
                                        tx.getDestinationAccountId(),
                                        tx.getCategoryId(),
                                        tx.getNotes()
                                );
                                transactionRepository.save(syncedTx);
                            }
                        }
                    }
                }
            }
        }

        return saved;
    }
}
