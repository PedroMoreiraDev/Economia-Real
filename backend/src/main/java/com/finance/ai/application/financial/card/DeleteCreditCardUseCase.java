package com.finance.ai.application.financial.card;

import com.finance.ai.domain.financial.card.CreditCardRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class DeleteCreditCardUseCase {

    private final CreditCardRepository creditCardRepository;

    public DeleteCreditCardUseCase(CreditCardRepository creditCardRepository) {
        this.creditCardRepository = creditCardRepository;
    }

    /**
     * Exclui um cartão pertencente ao usuário autenticado (Anti-IDOR).
     * As transações históricas vinculadas preservam-se no extrato (ON DELETE SET NULL na FK invoice_id).
     */
    @Transactional
    public void execute(UUID userId, UUID cardId) {
        creditCardRepository.findByIdAndUserId(cardId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Cartão de crédito não encontrado ou não pertence ao usuário."));

        creditCardRepository.deleteByIdAndUserId(cardId, userId);
    }
}
