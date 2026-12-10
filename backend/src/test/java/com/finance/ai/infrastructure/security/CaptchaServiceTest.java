package com.finance.ai.infrastructure.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Testes Unitários: CaptchaService (Imagem Visual com Distorção e HMAC)")
class CaptchaServiceTest {

    private CaptchaService captchaService;

    @BeforeEach
    void setUp() {
        captchaService = new CaptchaService();
    }

    @Test
    @DisplayName("Deve gerar desafio com imagem PNG em Base64, id e token assinado")
    void shouldGenerateChallengeWithImage() {
        var challenge = captchaService.generateChallenge();

        assertThat(challenge).isNotNull();
        assertThat(challenge.challengeId()).isNotBlank();
        assertThat(challenge.token()).isNotBlank();
        assertThat(challenge.imageBase64()).startsWith("data:image/png;base64,");
    }

    @Test
    @DisplayName("Deve rejeitar resposta incorreta do CAPTCHA")
    void shouldRejectIncorrectAnswer() {
        var challenge = captchaService.generateChallenge();

        assertThatThrownBy(() -> captchaService.validateCaptcha(challenge.token(), "ERRADO"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Código de segurança incorreto");
    }

    @Test
    @DisplayName("Deve rejeitar token nulo ou vazio")
    void shouldRejectNullOrBlankToken() {
        assertThatThrownBy(() -> captchaService.validateCaptcha(null, "123"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("obrigatória");

        assertThatThrownBy(() -> captchaService.validateCaptcha("   ", "123"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("obrigatória");
    }

    @Test
    @DisplayName("Deve rejeitar resposta nula ou vazia")
    void shouldRejectNullOrBlankAnswer() {
        var challenge = captchaService.generateChallenge();

        assertThatThrownBy(() -> captchaService.validateCaptcha(challenge.token(), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Digite o código exibido");

        assertThatThrownBy(() -> captchaService.validateCaptcha(challenge.token(), "  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Digite o código exibido");
    }

    @Test
    @DisplayName("Deve rejeitar tokens do modo instant sem assinatura HMAC (prevenção de bypass)")
    void shouldRejectUnsignedInstantCaptchaTokens() {
        long expiresAt = java.time.Instant.now().plusSeconds(180).getEpochSecond();
        String rawToken = "instant:forged-id:forged-hash:" + expiresAt;
        String token = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(rawToken.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThatThrownBy(() -> captchaService.validateCaptcha(token, "A9B2C"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("inválido");
    }

    @Test
    @DisplayName("Deve rejeitar token com assinatura HMAC violada mesmo com expiresAt no futuro distante (anti-DoS)")
    void shouldRejectForgedHmacBeforeConsumingChallengeId() {
        String rawToken = "dos-id:fake-hash:" + Long.MAX_VALUE + ":forged-signature";
        String token = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(rawToken.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThatThrownBy(() -> captchaService.validateCaptcha(token, "ABCDE"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("violado ou inválido");

        // Repetir com o mesmo challengeId deve continuar acusando assinatura inválida (não "já utilizado"),
        // comprovando que assinaturas falsas nunca poluem consumedChallengeIds.
        assertThatThrownBy(() -> captchaService.validateCaptcha(token, "ABCDE"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("violado ou inválido");
    }

    @Test
    @DisplayName("Deve impedir reutilização (anti-replay) de token assinado válido após primeira tentativa")
    void shouldPreventReplayOfSignedChallenge() {
        var challenge = captchaService.generateChallenge();

        // Primeira tentativa (mesmo com resposta errada) queima o challengeId válido
        assertThatThrownBy(() -> captchaService.validateCaptcha(challenge.token(), "ERRADO"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Código de segurança incorreto");

        // Segunda tentativa com o mesmo token deve ser rejeitada por anti-replay
        assertThatThrownBy(() -> captchaService.validateCaptcha(challenge.token(), "ERRADO"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("já foi utilizado");
    }
}
