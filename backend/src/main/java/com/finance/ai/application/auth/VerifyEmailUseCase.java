package com.finance.ai.application.auth;

import com.finance.ai.domain.user.UserRepository;
import com.finance.ai.infrastructure.security.TokenProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Caso de uso: Verificação e ativação de conta por código de e-mail (6 dígitos).
 */
@Service
public class VerifyEmailUseCase {

    private final UserRepository userRepository;
    private final TokenProvider tokenProvider;

    public VerifyEmailUseCase(UserRepository userRepository, TokenProvider tokenProvider) {
        this.userRepository = userRepository;
        this.tokenProvider = tokenProvider;
    }

    @Transactional(noRollbackFor = {IllegalArgumentException.class, IllegalStateException.class})
    public AuthResult execute(String email, String code) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("E-mail é obrigatório.");
        }
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Código de verificação é obrigatório.");
        }

        var normalizedEmail = email.toLowerCase().trim();
        var user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Usuário não encontrado para o e-mail informado."));

        if (user.isEmailVerified()) {
            throw new IllegalStateException("Esta conta já foi verificada. Faça login utilizando seu e-mail e senha.");
        }

        try {
            user.verifyEmail(code);
        } catch (IllegalArgumentException | IllegalStateException e) {
            userRepository.save(user);
            throw e;
        }

        var updated = userRepository.save(user);

        var token = tokenProvider.generateAccessToken(updated.getId(), updated.getEmail());
        return new AuthResult(updated.getId().toString(), updated.getEmail(), updated.getFullName(), token);
    }
}
