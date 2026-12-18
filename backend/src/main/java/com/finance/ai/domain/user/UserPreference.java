package com.finance.ai.domain.user;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class UserPreference {
    private final UUID userId;
    private final boolean onboardingCompleted;
    private final Integer invoiceClosingDay;
    private final Instant createdAt;
    private final Instant updatedAt;

    public UserPreference(UUID userId, boolean onboardingCompleted, Instant createdAt, Instant updatedAt) {
        this(userId, onboardingCompleted, null, createdAt, updatedAt);
    }

    public UserPreference(UUID userId, boolean onboardingCompleted, Integer invoiceClosingDay, Instant createdAt, Instant updatedAt) {
        this.userId = Objects.requireNonNull(userId, "ID do usuário é obrigatório.");
        this.onboardingCompleted = onboardingCompleted;
        this.invoiceClosingDay = validateClosingDay(invoiceClosingDay);
        this.createdAt = Objects.requireNonNull(createdAt, "Data de criação é obrigatória.");
        this.updatedAt = updatedAt != null ? updatedAt : createdAt;
    }

    private static Integer validateClosingDay(Integer closingDay) {
        if (closingDay != null && (closingDay < 1 || closingDay > 31)) {
            throw new IllegalArgumentException("O dia de fechamento da fatura deve estar entre 1 e 31.");
        }
        return closingDay;
    }

    public static UserPreference createDefault(UUID userId) {
        var now = Instant.now();
        return new UserPreference(userId, false, null, now, now);
    }

    public UserPreference withOnboardingCompleted(boolean completed) {
        return new UserPreference(this.userId, completed, this.invoiceClosingDay, this.createdAt, Instant.now());
    }

    public UserPreference withInvoiceClosingDay(Integer closingDay) {
        return new UserPreference(this.userId, this.onboardingCompleted, closingDay, this.createdAt, Instant.now());
    }

    public UUID getUserId() { return userId; }
    public boolean isOnboardingCompleted() { return onboardingCompleted; }
    public Integer getInvoiceClosingDay() { return invoiceClosingDay; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}

