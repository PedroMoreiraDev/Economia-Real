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
import java.util.*;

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
     * Caso o dia de fechamento ou vencimento seja alterado:
     * 1) Atualiza closingDate e dueDate de todas as faturas ainda em aberto (OPEN);
     * 2) Recalcula o ciclo das transações dessas faturas OPEN (caso o closingDay tenha mudado),
     *    realocando compras que caíram no novo corte e sincronizando settlementDate com o novo dueDate.
     * Faturas já fechadas (CLOSED) ou pagas (PAID) permanecem rigorosamente intactas.
     */
    @Transactional
    public CreditCard execute(UUID userId, UUID cardId, String name, BigDecimal creditLimit, int closingDay, int dueDay) {
        var existing = creditCardRepository.findByIdAndUserId(cardId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Cartão de crédito não encontrado ou não pertence ao usuário."));

        boolean closingChanged = existing.getClosingDay() != closingDay;
        boolean dueChanged = existing.getDueDay() != dueDay;
        var updated = existing.withUpdates(name, creditLimit, closingDay, dueDay);
        var saved = creditCardRepository.save(updated);

        if ((closingChanged || dueChanged) && invoiceRepository != null) {
            List<CreditCardInvoice> invoices = invoiceRepository.findAllByCreditCardId(saved.getId());
            Map<LocalDate, CreditCardInvoice> invoicesByMonth = new HashMap<>();
            List<CreditCardInvoice> openInvoices = new ArrayList<>();

            for (CreditCardInvoice inv : invoices) {
                if (inv.getStatus() == InvoiceStatus.OPEN) {
                    LocalDate newClosing = InvoiceCycleCalculator.resolveClosingDate(inv.getReferenceMonth(), saved.getClosingDay());
                    LocalDate newDue = InvoiceCycleCalculator.resolveDueDate(inv.getReferenceMonth(), saved.getClosingDay(), saved.getDueDay());

                    CreditCardInvoice effectiveInv = inv;
                    if (!newClosing.equals(inv.getClosingDate()) || !newDue.equals(inv.getDueDate())) {
                        effectiveInv = invoiceRepository.save(new CreditCardInvoice(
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
                        ));
                    }
                    invoicesByMonth.put(effectiveInv.getReferenceMonth().withDayOfMonth(1), effectiveInv);
                    openInvoices.add(effectiveInv);
                } else {
                    invoicesByMonth.put(inv.getReferenceMonth().withDayOfMonth(1), inv);
                }
            }

            if (transactionRepository != null && !openInvoices.isEmpty()) {
                for (CreditCardInvoice openInv : openInvoices) {
                    List<Transaction> txs = transactionRepository.findAllByUserIdAndInvoiceId(userId, openInv.getId());
                    for (Transaction tx : txs) {
                        CreditCardInvoice targetInv = openInv;
                        if (closingChanged && tx.getAccrualDate() != null) {
                            LocalDate targetMonth = InvoiceCycleCalculator.resolveInvoiceMonth(tx.getAccrualDate(), saved.getClosingDay());
                            CreditCardInvoice candidate = invoicesByMonth.computeIfAbsent(targetMonth, m -> {
                                LocalDate cDate = InvoiceCycleCalculator.resolveClosingDate(m, saved.getClosingDay());
                                LocalDate dDate = InvoiceCycleCalculator.resolveDueDate(m, saved.getClosingDay(), saved.getDueDay());
                                return invoiceRepository.save(CreditCardInvoice.create(saved.getId(), m, cDate, dDate));
                            });
                            // Só realoca se a fatura de destino não estiver paga
                            if (candidate.getStatus() != InvoiceStatus.PAID) {
                                targetInv = candidate;
                            }
                        }

                        var syncedTx = tx.withUpdates(
                                tx.getType(),
                                tx.getAmount(),
                                tx.getAccrualDate(),
                                targetInv.getDueDate(),
                                tx.getDescription(),
                                tx.getAccountId(),
                                tx.getDestinationAccountId(),
                                tx.getCategoryId(),
                                tx.getNotes()
                        );
                        if (!targetInv.getId().equals(tx.getInvoiceId())) {
                            syncedTx = syncedTx.withInvoice(
                                    targetInv.getId(),
                                    tx.getInstallmentNumber(),
                                    tx.getTotalInstallments(),
                                    tx.getParentTransactionId()
                            );
                        }
                        transactionRepository.save(syncedTx);
                    }
                }
            }
        }

        return saved;
    }
}
