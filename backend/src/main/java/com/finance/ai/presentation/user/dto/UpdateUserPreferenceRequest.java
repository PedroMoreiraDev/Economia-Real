package com.finance.ai.presentation.user.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record UpdateUserPreferenceRequest(
        Boolean onboardingCompleted,
        @Min(value = 1, message = "O dia de fechamento da fatura deve ser no mínimo 1.")
        @Max(value = 31, message = "O dia de fechamento da fatura deve ser no máximo 31.")
        Integer invoiceClosingDay,
        Boolean clearInvoiceClosingDay
) {}

