package com.finance.ai.infrastructure.persistence.financial;

import com.finance.ai.domain.financial.TransactionOrigin;
import com.finance.ai.domain.financial.TransactionStatus;
import com.finance.ai.domain.financial.TransactionType;
import com.finance.ai.infrastructure.security.encryption.EncryptedStringConverter;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "transactions")
public class TransactionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private TransactionType type;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "accrual_date", nullable = false)
    private LocalDate accrualDate;

    @Column(name = "settlement_date")
    private LocalDate settlementDate;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "description", nullable = false)
    private String description;

    @Column(name = "account_id")
    private UUID accountId;

    @Column(name = "destination_account_id")
    private UUID destinationAccountId;

    @Column(name = "invoice_id")
    private UUID invoiceId;

    @Column(name = "category_id")
    private UUID categoryId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TransactionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", nullable = false, length = 20)
    private TransactionOrigin origin;

    @Column(name = "installment_number")
    private Integer installmentNumber;

    @Column(name = "total_installments")
    private Integer totalInstallments;

    @Column(name = "parent_transaction_id")
    private UUID parentTransactionId;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "notes")
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TransactionJpaEntity() {}

    public TransactionJpaEntity(UUID id, UUID userId, TransactionType type, BigDecimal amount,
                                LocalDate accrualDate, LocalDate settlementDate, String description,
                                UUID accountId, UUID destinationAccountId, UUID invoiceId, UUID categoryId,
                                TransactionStatus status, TransactionOrigin origin,
                                Integer installmentNumber, Integer totalInstallments, UUID parentTransactionId,
                                String notes, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.userId = userId;
        this.type = type;
        this.amount = amount;
        this.accrualDate = accrualDate;
        this.settlementDate = settlementDate;
        this.description = description;
        this.accountId = accountId;
        this.destinationAccountId = destinationAccountId;
        this.invoiceId = invoiceId;
        this.categoryId = categoryId;
        this.status = status;
        this.origin = origin;
        this.installmentNumber = installmentNumber;
        this.totalInstallments = totalInstallments;
        this.parentTransactionId = parentTransactionId;
        this.notes = notes;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public TransactionType getType() { return type; }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getAccrualDate() { return accrualDate; }
    public LocalDate getSettlementDate() { return settlementDate; }
    public String getDescription() { return description; }
    public UUID getAccountId() { return accountId; }
    public UUID getDestinationAccountId() { return destinationAccountId; }
    public UUID getInvoiceId() { return invoiceId; }
    public UUID getCategoryId() { return categoryId; }
    public TransactionStatus getStatus() { return status; }
    public TransactionOrigin getOrigin() { return origin; }
    public Integer getInstallmentNumber() { return installmentNumber; }
    public Integer getTotalInstallments() { return totalInstallments; }
    public UUID getParentTransactionId() { return parentTransactionId; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
