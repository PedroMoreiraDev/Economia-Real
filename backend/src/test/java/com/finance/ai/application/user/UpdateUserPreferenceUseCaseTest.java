package com.finance.ai.application.user;

import com.finance.ai.domain.user.UserPreference;
import com.finance.ai.domain.user.UserPreferenceRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes Unitários: UpdateUserPreferenceUseCase")
class UpdateUserPreferenceUseCaseTest {

    @Mock
    private UserPreferenceRepository repository;

    @InjectMocks
    private UpdateUserPreferenceUseCase useCase;

    private final UUID userId = UUID.randomUUID();

    @Test
    @DisplayName("Deve salvar dia de fechamento e preservar onboardingCompleted ao atualizar apenas o fechamento")
    void deveSalvarDiaDeFechamentoPreservandoOnboarding() {
        var existing = new UserPreference(userId, true, null, Instant.now(), Instant.now());
        when(repository.findByUserId(userId)).thenReturn(Optional.of(existing));
        when(repository.save(any(UserPreference.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = useCase.execute(userId, null, 5, false);

        assertThat(result.isOnboardingCompleted()).isTrue();
        assertThat(result.getInvoiceClosingDay()).isEqualTo(5);
    }

    @Test
    @DisplayName("Deve preservar dia de fechamento quando apenas onboardingCompleted for atualizado")
    void devePreservarDiaDeFechamentoQuandoAtualizarOnboarding() {
        var existing = new UserPreference(userId, false, 10, Instant.now(), Instant.now());
        when(repository.findByUserId(userId)).thenReturn(Optional.of(existing));
        when(repository.save(any(UserPreference.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = useCase.execute(userId, true, null, null);

        assertThat(result.isOnboardingCompleted()).isTrue();
        assertThat(result.getInvoiceClosingDay()).isEqualTo(10);
    }

    @Test
    @DisplayName("Deve limpar dia de fechamento quando clearInvoiceClosingDay for true")
    void deveLimparDiaDeFechamentoQuandoSolicitado() {
        var existing = new UserPreference(userId, true, 5, Instant.now(), Instant.now());
        when(repository.findByUserId(userId)).thenReturn(Optional.of(existing));
        when(repository.save(any(UserPreference.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = useCase.execute(userId, null, null, true);

        assertThat(result.getInvoiceClosingDay()).isNull();
        assertThat(result.isOnboardingCompleted()).isTrue();
    }

    @Test
    @DisplayName("Deve rejeitar dia de fechamento fora do intervalo 1..31 no domínio")
    void deveRejeitarDiaDeFechamentoForaDoIntervalo() {
        var existing = UserPreference.createDefault(userId);
        when(repository.findByUserId(userId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> useCase.execute(userId, null, 0, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> useCase.execute(userId, null, 32, false))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
