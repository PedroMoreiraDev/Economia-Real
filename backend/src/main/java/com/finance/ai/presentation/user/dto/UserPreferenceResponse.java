package com.finance.ai.presentation.user.dto;

public record UserPreferenceResponse(
        boolean onboardingCompleted,
        Integer invoiceClosingDay
) {}

