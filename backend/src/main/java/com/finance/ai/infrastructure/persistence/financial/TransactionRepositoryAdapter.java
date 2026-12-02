package com.finance.ai.infrastructure.persistence.financial;

import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class TransactionRepositoryAdapter implements TransactionRepository {

    private final TransactionSpringDataRepository jpa;

    TransactionRepositoryAdapter(TransactionSpringDataRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<Transaction> findAllByUserId(UUID userId) {
        return jpa.findAllByUserIdOrderByAccrualDateDescCreatedAtDesc(userId)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public org.springframework.data.domain.Page<Transaction> findAllByUserId(UUID userId, org.springframework.data.domain.Pageable pageable) {
        return jpa.findAllByUserId(userId, pageable).map(this::toDomain);
    }

    @Override
    public List<Transaction> findAllByUserIdAndPeriod(UUID userId, LocalDate startDate, LocalDate endDate) {
        return jpa.findAllByUserIdAndPeriod(userId, startDate, endDate)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public org.springframework.data.domain.Page<Transaction> findAllByUserIdAndPeriod(UUID userId, LocalDate startDate, LocalDate endDate, org.springframework.data.domain.Pageable pageable) {
        return jpa.findAllByUserIdAndPeriod(userId, startDate, endDate, pageable).map(this::toDomain);
    }

    @Override
    public List<Transaction> findAllByUserIdAndSettlementPeriod(UUID userId, LocalDate startDate, LocalDate endDate) {
        return jpa.findAllByUserIdAndSettlementPeriod(userId, startDate, endDate)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public org.springframework.data.domain.Page<Transaction> findAllByUserIdAndSettlementPeriod(UUID userId, LocalDate startDate, LocalDate endDate, org.springframework.data.domain.Pageable pageable) {
        return jpa.findAllByUserIdAndSettlementPeriod(userId, startDate, endDate, pageable).map(this::toDomain);
    }

    @Override
    public List<Transaction> findAllByUserIdAndInvoiceId(UUID userId, UUID invoiceId) {
        return jpa.findAllByUserIdAndInvoiceId(userId, invoiceId)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<Transaction> findAllByUserIdAndInvoiceIdIn(UUID userId, Collection<UUID> invoiceIds) {
        if (invoiceIds == null || invoiceIds.isEmpty()) {
            return List.of();
        }
        return jpa.findAllByUserIdAndInvoiceIdIn(userId, invoiceIds)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<Transaction> findByIdAndUserId(UUID id, UUID userId) {
        return jpa.findByIdAndUserId(id, userId).map(this::toDomain);
    }

    @Override
    public List<Transaction> findAllByUserIdAndNotesStartingWith(UUID userId, String notesPrefix) {
        return jpa.findAllByUserIdAndNotesStartingWith(userId, notesPrefix)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Transaction save(Transaction transaction) {
        var entity = toJpaEntity(transaction);
        var saved = jpa.save(entity);
        return toDomain(saved);
    }

    @Override
    public void deleteByIdAndUserId(UUID id, UUID userId) {
        jpa.deleteByIdAndUserId(id, userId);
    }

    @Override
    public void deleteAllByUserIdAndNotesStartingWith(UUID userId, String notesPrefix) {
        jpa.deleteAllByUserIdAndNotesStartingWith(userId, notesPrefix);
    }

    private Transaction toDomain(TransactionJpaEntity e) {
        return new Transaction(
                e.getId(),
                e.getUserId(),
                e.getType(),
                e.getAmount(),
                e.getAccrualDate(),
                e.getSettlementDate(),
                e.getDescription(),
                e.getAccountId(),
                e.getDestinationAccountId(),
                e.getInvoiceId(),
                e.getCategoryId(),
                e.getStatus(),
                e.getOrigin(),
                e.getInstallmentNumber(),
                e.getTotalInstallments(),
                e.getParentTransactionId(),
                e.getNotes(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }

    private TransactionJpaEntity toJpaEntity(Transaction t) {
        return new TransactionJpaEntity(
                t.getId(),
                t.getUserId(),
                t.getType(),
                t.getAmount(),
                t.getAccrualDate(),
                t.getSettlementDate(),
                t.getDescription(),
                t.getAccountId(),
                t.getDestinationAccountId(),
                t.getInvoiceId(),
                t.getCategoryId(),
                t.getStatus(),
                t.getOrigin(),
                t.getInstallmentNumber(),
                t.getTotalInstallments(),
                t.getParentTransactionId(),
                t.getNotes(),
                t.getCreatedAt(),
                t.getUpdatedAt()
        );
    }
}
