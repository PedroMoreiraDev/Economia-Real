package com.finance.ai.domain.financial;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository {
    List<Transaction> findAllByUserId(UUID userId);
    Page<Transaction> findAllByUserId(UUID userId, Pageable pageable);
    List<Transaction> findAllByUserIdAndPeriod(UUID userId, LocalDate startDate, LocalDate endDate);
    Page<Transaction> findAllByUserIdAndPeriod(UUID userId, LocalDate startDate, LocalDate endDate, Pageable pageable);

    default List<Transaction> findAllByUserIdAndSettlementPeriod(UUID userId, LocalDate startDate, LocalDate endDate) {
        return findAllByUserIdAndPeriod(userId, startDate, endDate);
    }

    default Page<Transaction> findAllByUserIdAndSettlementPeriod(UUID userId, LocalDate startDate, LocalDate endDate, Pageable pageable) {
        return findAllByUserIdAndPeriod(userId, startDate, endDate, pageable);
    }

    default List<Transaction> findAllByUserIdAndPeriod(UUID userId, LocalDate startDate, LocalDate endDate, AccountingBasis basis) {
        if (basis == AccountingBasis.CASH) {
            return findAllByUserIdAndSettlementPeriod(userId, startDate, endDate);
        }
        return findAllByUserIdAndPeriod(userId, startDate, endDate);
    }

    default Page<Transaction> findAllByUserIdAndPeriod(UUID userId, LocalDate startDate, LocalDate endDate, AccountingBasis basis, Pageable pageable) {
        if (basis == AccountingBasis.CASH) {
            return findAllByUserIdAndSettlementPeriod(userId, startDate, endDate, pageable);
        }
        return findAllByUserIdAndPeriod(userId, startDate, endDate, pageable);
    }

    default List<Transaction> findAllByUserIdAndInvoiceId(UUID userId, UUID invoiceId) {
        return List.of();
    }

    default List<Transaction> findAllByUserIdAndInvoiceIdIn(UUID userId, Collection<UUID> invoiceIds) {
        return List.of();
    }

    List<Transaction> findAllByUserIdAndNotesStartingWith(UUID userId, String notesPrefix);
    Optional<Transaction> findByIdAndUserId(UUID id, UUID userId);
    Transaction save(Transaction transaction);
    void deleteByIdAndUserId(UUID id, UUID userId);
    void deleteAllByUserIdAndNotesStartingWith(UUID userId, String notesPrefix);
}
