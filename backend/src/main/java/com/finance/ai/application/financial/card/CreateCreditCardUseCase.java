package com.finance.ai.application.financial.card;

import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.TransactionType;
import com.finance.ai.domain.financial.card.CreditCard;
import com.finance.ai.domain.financial.card.CreditCardInvoice;
import com.finance.ai.domain.financial.card.CreditCardInvoiceRepository;
import com.finance.ai.domain.financial.card.CreditCardRepository;
import com.finance.ai.domain.financial.card.InvoiceCycleCalculator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Service
public class CreateCreditCardUseCase {

    private final CreditCardRepository creditCardRepository;
    private final CreditCardInvoiceRepository invoiceRepository;
    private final TransactionRepository transactionRepository;

    public CreateCreditCardUseCase(CreditCardRepository creditCardRepository) {
        this(creditCardRepository, null, null);
    }

    @Autowired
    public CreateCreditCardUseCase(CreditCardRepository creditCardRepository,
                                   @Autowired(required = false) CreditCardInvoiceRepository invoiceRepository,
                                   @Autowired(required = false) TransactionRepository transactionRepository) {
        this.creditCardRepository = creditCardRepository;
        this.invoiceRepository = invoiceRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public CreditCard execute(UUID userId, String name, BigDecimal creditLimit, int closingDay, int dueDay) {
        return execute(userId, name, creditLimit, closingDay, dueDay, null);
    }

    /**
     * Cadastra um novo cartão e, opcionalmente, registra o saldo já acumulado na fatura aberta
     * do ciclo atual (onboarding no meio do mês sem distorcer o saldo bancário).
     */
    @Transactional
    public CreditCard execute(UUID userId, String name, BigDecimal creditLimit, int closingDay, int dueDay,
                              BigDecimal initialOpenInvoiceAmount) {
        var card = CreditCard.create(userId, name, creditLimit, closingDay, dueDay);
        var savedCard = creditCardRepository.save(card);

        if (initialOpenInvoiceAmount != null
                && initialOpenInvoiceAmount.compareTo(BigDecimal.ZERO) > 0
                && invoiceRepository != null
                && transactionRepository != null) {
            LocalDate today = LocalDate.now();
            LocalDate invoiceMonth = InvoiceCycleCalculator.resolveInvoiceMonth(today, savedCard.getClosingDay());
            LocalDate closingDate = InvoiceCycleCalculator.resolveClosingDate(invoiceMonth, savedCard.getClosingDay());
            LocalDate dueDate = InvoiceCycleCalculator.resolveDueDate(invoiceMonth, savedCard.getClosingDay(), savedCard.getDueDay());

            var invoice = invoiceRepository.findByCreditCardIdAndReferenceMonth(savedCard.getId(), invoiceMonth)
                    .orElseGet(() -> invoiceRepository.save(
                            CreditCardInvoice.create(savedCard.getId(), invoiceMonth, closingDate, dueDate)
                    ));

            var openingTx = Transaction.create(
                    userId,
                    TransactionType.EXPENSE,
                    initialOpenInvoiceAmount,
                    today,
                    invoice.getDueDate(),
                    "Saldo anterior da fatura (" + savedCard.getName() + ")",
                    null,
                    null,
                    null,
                    "Valor acumulado na fatura aberta informado no cadastro do cartão"
            ).withInvoice(invoice.getId(), null, null, null);

            transactionRepository.save(openingTx);
        }

        return savedCard;
    }
}
