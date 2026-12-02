package com.finance.ai.domain.financial.card;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CreditCardInvoiceRepository {
    List<CreditCardInvoice> findAllByCreditCardId(UUID creditCardId);

    default List<CreditCardInvoice> findAllByCreditCardIdIn(Collection<UUID> creditCardIds) {
        return List.of();
    }

    Optional<CreditCardInvoice> findByCreditCardIdAndReferenceMonth(UUID creditCardId, LocalDate referenceMonth);
    Optional<CreditCardInvoice> findById(UUID id);
    CreditCardInvoice save(CreditCardInvoice invoice);
}
