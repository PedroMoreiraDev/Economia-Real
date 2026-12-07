package com.finance.ai.application.financial.card;

import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.TransactionStatus;
import com.finance.ai.domain.financial.TransactionType;
import com.finance.ai.domain.financial.card.CreditCardInvoice;
import com.finance.ai.domain.financial.card.CreditCardInvoiceRepository;
import com.finance.ai.domain.financial.card.CreditCardRepository;
import com.finance.ai.domain.financial.card.InvoiceStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class ListInvoicesUseCase {

    private final CreditCardRepository creditCardRepository;
    private final CreditCardInvoiceRepository invoiceRepository;
    private final TransactionRepository transactionRepository;

    public ListInvoicesUseCase(CreditCardRepository creditCardRepository,
                               CreditCardInvoiceRepository invoiceRepository) {
        this(creditCardRepository, invoiceRepository, null);
    }

    @Autowired
    public ListInvoicesUseCase(CreditCardRepository creditCardRepository,
                               CreditCardInvoiceRepository invoiceRepository,
                               @Autowired(required = false) TransactionRepository transactionRepository) {
        this.creditCardRepository = creditCardRepository;
        this.invoiceRepository = invoiceRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional(readOnly = true)
    public List<CreditCardInvoice> execute(UUID userId, UUID creditCardId) {
        creditCardRepository.findByIdAndUserId(creditCardId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Cartão de crédito não encontrado ou não pertence ao usuário."));

        return invoiceRepository.findAllByCreditCardId(creditCardId);
    }

    /**
     * Retorna todas as faturas do cartão enriquecidas com total de lançamentos,
     * saldo restante a pagar e contagem de itens em 1 única consulta (sem N+1).
     */
    @Transactional(readOnly = true)
    public List<InvoiceSummary> executeDetailed(UUID userId, UUID creditCardId) {
        var invoices = execute(userId, creditCardId);
        if (invoices.isEmpty()) {
            return List.of();
        }

        Map<UUID, BigDecimal> totalsByInvoice = new HashMap<>();
        Map<UUID, Integer> countsByInvoice = new HashMap<>();

        if (transactionRepository != null) {
            List<UUID> invoiceIds = invoices.stream().map(CreditCardInvoice::getId).toList();
            List<Transaction> txs = transactionRepository.findAllByUserIdAndInvoiceIdIn(userId, invoiceIds);
            for (Transaction tx : txs) {
                if (tx.getInvoiceId() != null && tx.getStatus() == TransactionStatus.COMPLETED) {
                    if (tx.getType() == TransactionType.EXPENSE) {
                        totalsByInvoice.merge(tx.getInvoiceId(), tx.getAmount(), BigDecimal::add);
                        countsByInvoice.merge(tx.getInvoiceId(), 1, Integer::sum);
                    } else if (tx.isCardInvoiceCredit()) {
                        // Estornos/créditos na fatura abatem o valor devido no ciclo
                        totalsByInvoice.merge(tx.getInvoiceId(), tx.getAmount().negate(), BigDecimal::add);
                        countsByInvoice.merge(tx.getInvoiceId(), 1, Integer::sum);
                    }
                }
            }
        }

        List<InvoiceSummary> summaries = new ArrayList<>(invoices.size());
        for (CreditCardInvoice inv : invoices) {
            BigDecimal total = totalsByInvoice.getOrDefault(inv.getId(), BigDecimal.ZERO)
                    .max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_EVEN);
            BigDecimal paid = inv.getPaidAmount() != null
                    ? inv.getPaidAmount().setScale(2, RoundingMode.HALF_EVEN)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
            BigDecimal remaining = inv.getStatus() == InvoiceStatus.PAID
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN)
                    : total.subtract(paid).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_EVEN);

            summaries.add(new InvoiceSummary(
                    inv,
                    total,
                    remaining,
                    countsByInvoice.getOrDefault(inv.getId(), 0)
            ));
        }
        return summaries;
    }

    /**
     * Lista os lançamentos pertencentes a uma fatura específica, validando isolamento por usuário (Anti-IDOR).
     */
    @Transactional(readOnly = true)
    public List<Transaction> listInvoiceTransactions(UUID userId, UUID creditCardId, UUID invoiceId) {
        creditCardRepository.findByIdAndUserId(creditCardId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Cartão de crédito não encontrado ou não pertence ao usuário."));

        var invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura não encontrada."));

        if (!invoice.getCreditCardId().equals(creditCardId)) {
            throw new IllegalArgumentException("Fatura informada não pertence ao cartão selecionado.");
        }

        if (transactionRepository == null) {
            return List.of();
        }
        return transactionRepository.findAllByUserIdAndInvoiceId(userId, invoiceId);
    }

    public record InvoiceSummary(
            CreditCardInvoice invoice,
            BigDecimal totalAmount,
            BigDecimal remainingAmount,
            int transactionCount
    ) {}
}
