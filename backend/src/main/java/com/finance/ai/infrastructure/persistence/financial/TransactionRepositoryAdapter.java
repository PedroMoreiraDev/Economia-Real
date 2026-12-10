package com.finance.ai.infrastructure.persistence.financial;

import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionDateMode;
import com.finance.ai.domain.financial.TransactionRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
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
    public List<Transaction> findAllByUserIdAndPeriod(UUID userId, LocalDate startDate, LocalDate endDate, TransactionDateMode dateMode) {
        if (dateMode == TransactionDateMode.SETTLEMENT) {
            return jpa.findAllByUserIdAndSettlementPeriod(userId, startDate, endDate)
                    .stream()
                    .map(this::toDomain)
                    .toList();
        }
        return findAllByUserIdAndPeriod(userId, startDate, endDate);
    }

    @Override
    public org.springframework.data.domain.Page<Transaction> findAllByUserIdAndPeriod(UUID userId, LocalDate startDate, LocalDate endDate, TransactionDateMode dateMode, org.springframework.data.domain.Pageable pageable) {
        if (dateMode == TransactionDateMode.SETTLEMENT) {
            return jpa.findAllByUserIdAndSettlementPeriod(userId, startDate, endDate, pageable).map(this::toDomain);
        }
        return findAllByUserIdAndPeriod(userId, startDate, endDate, pageable);
    }

    @Override
    public Optional<Transaction> findByIdAndUserId(UUID id, UUID userId) {
        return jpa.findByIdAndUserId(id, userId).map(this::toDomain);
    }

    @Override
    public List<Transaction> findAllByUserIdAndNotesStartingWith(UUID userId, String notesPrefix) {
        if (notesPrefix == null || notesPrefix.isBlank()) {
            return List.of();
        }
        // A coluna notes é criptografada em repouso (AES-256-GCM com IV aleatório),
        // portanto consultas SQL LIKE não encontram o texto claro. Filtramos em memória
        // após a descriptografia automática do JPA, mantendo estrito isolamento por userId.
        return jpa.findAllByUserIdOrderByAccrualDateDescCreatedAtDesc(userId)
                .stream()
                .filter(e -> e.getNotes() != null
                        && (e.getNotes().startsWith(notesPrefix) || e.getNotes().contains(notesPrefix)))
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
    public void deleteAllByUserId(UUID userId) {
        if (userId == null) {
            return;
        }
        jpa.deleteAllByUserId(userId);
        jpa.flush();
    }

    @Override
    public void deleteAllByUserIdAndNotesStartingWith(UUID userId, String notesPrefix) {
        if (notesPrefix == null || notesPrefix.isBlank()) {
            return;
        }
        // Filtra após descriptografia em memória pelo mesmo motivo (AES-256-GCM em notes).
        var matching = jpa.findAllByUserIdOrderByAccrualDateDescCreatedAtDesc(userId)
                .stream()
                .filter(e -> e.getNotes() != null
                        && (e.getNotes().startsWith(notesPrefix) || e.getNotes().contains(notesPrefix)))
                .toList();
        if (!matching.isEmpty()) {
            jpa.deleteAll(matching);
        }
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
                e.getCategoryId(),
                e.getStatus(),
                e.getOrigin(),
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
                t.getCategoryId(),
                t.getStatus(),
                t.getOrigin(),
                t.getNotes(),
                t.getCreatedAt(),
                t.getUpdatedAt()
        );
    }
}
