package com.finance.ai.application.financial.card;

import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.TransactionType;
import com.finance.ai.domain.financial.card.CreditCardInvoice;
import com.finance.ai.domain.financial.card.CreditCardInvoiceRepository;
import com.finance.ai.domain.financial.card.CreditCardRepository;
import com.finance.ai.domain.financial.card.InstallmentSplitter;
import com.finance.ai.domain.financial.card.InvoiceCycleCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class CreateCreditCardPurchaseUseCase {

    private final CreditCardRepository creditCardRepository;
    private final CreditCardInvoiceRepository invoiceRepository;
    private final TransactionRepository transactionRepository;
    private final com.finance.ai.domain.financial.CategoryRepository categoryRepository;

    public CreateCreditCardPurchaseUseCase(CreditCardRepository creditCardRepository,
                                           CreditCardInvoiceRepository invoiceRepository,
                                           TransactionRepository transactionRepository) {
        this(creditCardRepository, invoiceRepository, transactionRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public CreateCreditCardPurchaseUseCase(CreditCardRepository creditCardRepository,
                                           CreditCardInvoiceRepository invoiceRepository,
                                           TransactionRepository transactionRepository,
                                           @org.springframework.beans.factory.annotation.Autowired(required = false) com.finance.ai.domain.financial.CategoryRepository categoryRepository) {
        this.creditCardRepository = creditCardRepository;
        this.invoiceRepository = invoiceRepository;
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional
    public CreditCardPurchaseResult execute(UUID userId, UUID creditCardId, String description,
                                            BigDecimal totalAmount, int installmentsCount,
                                            LocalDate purchaseDate, UUID categoryId, String notes) {

        var card = creditCardRepository.findByIdAndUserId(creditCardId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Cartão de crédito não encontrado ou não pertence ao usuário."));

        if (!card.isActive()) {
            throw new IllegalStateException("O cartão de crédito está inativo.");
        }

        // Prevenção contra IDOR: validação de pertencimento da categoria ao usuário
        if (categoryId != null && categoryRepository != null) {
            categoryRepository.findByIdAndUserId(categoryId, userId)
                    .orElseThrow(() -> new IllegalArgumentException("Categoria informada não existe ou não pertence ao usuário."));
        }

        var installmentAmounts = InstallmentSplitter.split(totalAmount, installmentsCount);
        LocalDate firstInvoiceMonth = InvoiceCycleCalculator.resolveInvoiceMonth(purchaseDate, card.getClosingDay());

        List<CreditCardPurchaseResult.InstallmentInfo> installmentInfos = new ArrayList<>();
        UUID parentTransactionId = null;

        for (int i = 0; i < installmentsCount; i++) {
            int installmentNumber = i + 1;
            BigDecimal amount = installmentAmounts.get(i);
            LocalDate invoiceMonth = firstInvoiceMonth.plusMonths(i);

            var invoice = getOrCreateInvoice(card.getId(), card.getClosingDay(), card.getDueDay(), invoiceMonth);

            String desc = installmentsCount > 1
                    ? String.format("%s (%d/%d)", description.trim(), installmentNumber, installmentsCount)
                    : description.trim();

            // Competência: primeira parcela na data da compra; demais parcelas nos meses subsequentes
            LocalDate accrualDate = i == 0 ? purchaseDate : purchaseDate.plusMonths(i);

            var transaction = Transaction.create(
                    userId,
                    TransactionType.EXPENSE,
                    amount,
                    accrualDate,
                    invoice.getDueDate(),
                    desc,
                    null, // Compras no cartão não debitam conta corrente imediatamente
                    null,
                    categoryId,
                    notes
            ).withInvoice(
                    invoice.getId(),
                    installmentsCount > 1 ? installmentNumber : null,
                    installmentsCount > 1 ? installmentsCount : null,
                    parentTransactionId
            );

            var saved = transactionRepository.save(transaction);
            if (i == 0 && installmentsCount > 1) {
                parentTransactionId = saved != null ? saved.getId() : transaction.getId();
            }

            installmentInfos.add(new CreditCardPurchaseResult.InstallmentInfo(
                    installmentNumber,
                    amount,
                    invoiceMonth,
                    invoice.getId()
            ));
        }

        UUID resultPurchaseId = parentTransactionId != null ? parentTransactionId : UUID.randomUUID();
        return new CreditCardPurchaseResult(
                resultPurchaseId,
                description,
                totalAmount,
                installmentsCount,
                installmentInfos
        );
    }

    private CreditCardInvoice getOrCreateInvoice(UUID cardId, int closingDay, int dueDay, LocalDate invoiceMonth) {
        return invoiceRepository.findByCreditCardIdAndReferenceMonth(cardId, invoiceMonth)
                .orElseGet(() -> {
                    LocalDate closingDate = InvoiceCycleCalculator.resolveClosingDate(invoiceMonth, closingDay);
                    LocalDate dueDate = InvoiceCycleCalculator.resolveDueDate(invoiceMonth, closingDay, dueDay);
                    var newInvoice = CreditCardInvoice.create(cardId, invoiceMonth, closingDate, dueDate);
                    return invoiceRepository.save(newInvoice);
                });
    }
}
