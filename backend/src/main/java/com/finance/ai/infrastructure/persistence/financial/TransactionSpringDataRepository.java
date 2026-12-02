package com.finance.ai.infrastructure.persistence.financial;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface TransactionSpringDataRepository extends JpaRepository<TransactionJpaEntity, UUID> {

    List<TransactionJpaEntity> findAllByUserIdOrderByAccrualDateDescCreatedAtDesc(UUID userId);

    org.springframework.data.domain.Page<TransactionJpaEntity> findAllByUserId(UUID userId, org.springframework.data.domain.Pageable pageable);

    @Query("SELECT t FROM TransactionJpaEntity t WHERE t.userId = :userId AND t.accrualDate >= :startDate AND t.accrualDate <= :endDate ORDER BY t.accrualDate DESC, t.createdAt DESC")
    List<TransactionJpaEntity> findAllByUserIdAndPeriod(@Param("userId") UUID userId,
                                                        @Param("startDate") LocalDate startDate,
                                                        @Param("endDate") LocalDate endDate);

    @Query("SELECT t FROM TransactionJpaEntity t WHERE t.userId = :userId AND t.accrualDate >= :startDate AND t.accrualDate <= :endDate")
    org.springframework.data.domain.Page<TransactionJpaEntity> findAllByUserIdAndPeriod(@Param("userId") UUID userId,
                                                                                        @Param("startDate") LocalDate startDate,
                                                                                        @Param("endDate") LocalDate endDate,
                                                                                        org.springframework.data.domain.Pageable pageable);

    @Query("SELECT t FROM TransactionJpaEntity t WHERE t.userId = :userId AND COALESCE(t.settlementDate, t.accrualDate) >= :startDate AND COALESCE(t.settlementDate, t.accrualDate) <= :endDate ORDER BY COALESCE(t.settlementDate, t.accrualDate) DESC, t.accrualDate DESC, t.createdAt DESC")
    List<TransactionJpaEntity> findAllByUserIdAndSettlementPeriod(@Param("userId") UUID userId,
                                                                  @Param("startDate") LocalDate startDate,
                                                                  @Param("endDate") LocalDate endDate);

    @Query("SELECT t FROM TransactionJpaEntity t WHERE t.userId = :userId AND COALESCE(t.settlementDate, t.accrualDate) >= :startDate AND COALESCE(t.settlementDate, t.accrualDate) <= :endDate")
    org.springframework.data.domain.Page<TransactionJpaEntity> findAllByUserIdAndSettlementPeriod(@Param("userId") UUID userId,
                                                                                                  @Param("startDate") LocalDate startDate,
                                                                                                  @Param("endDate") LocalDate endDate,
                                                                                                  org.springframework.data.domain.Pageable pageable);

    @Query("SELECT t FROM TransactionJpaEntity t WHERE t.userId = :userId AND t.invoiceId = :invoiceId ORDER BY t.accrualDate DESC, t.createdAt DESC")
    List<TransactionJpaEntity> findAllByUserIdAndInvoiceId(@Param("userId") UUID userId, @Param("invoiceId") UUID invoiceId);

    @Query("SELECT t FROM TransactionJpaEntity t WHERE t.userId = :userId AND t.invoiceId IN :invoiceIds ORDER BY t.accrualDate DESC, t.createdAt DESC")
    List<TransactionJpaEntity> findAllByUserIdAndInvoiceIdIn(@Param("userId") UUID userId, @Param("invoiceIds") Collection<UUID> invoiceIds);

    @Query("SELECT t FROM TransactionJpaEntity t WHERE t.userId = :userId AND t.notes LIKE CONCAT(:prefix, '%')")
    List<TransactionJpaEntity> findAllByUserIdAndNotesStartingWith(@Param("userId") UUID userId, @Param("prefix") String prefix);

    Optional<TransactionJpaEntity> findByIdAndUserId(UUID id, UUID userId);

    void deleteByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @Query("DELETE FROM TransactionJpaEntity t WHERE t.userId = :userId AND t.notes LIKE CONCAT(:prefix, '%')")
    void deleteAllByUserIdAndNotesStartingWith(@Param("userId") UUID userId, @Param("prefix") String prefix);
}
