package com.finance.ai.domain;

import com.finance.ai.application.financial.DefaultCategorySeeder;
import com.finance.ai.application.financial.budget.SuggestBudgetsWithAiUseCase;
import com.finance.ai.application.financial.importer.MerchantCategoryClassifier;
import com.finance.ai.domain.financial.Category;
import com.finance.ai.domain.financial.CategoryRepository;
import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.budget.BudgetCategoryLock;
import com.finance.ai.domain.financial.card.CreditCardInvoice;
import com.finance.ai.domain.financial.card.InstallmentSplitter;
import com.finance.ai.domain.financial.importer.CsvParser;
import com.finance.ai.domain.financial.importer.ImportBatch;
import com.finance.ai.domain.financial.importer.InstallmentDetector;
import com.finance.ai.domain.financial.recurring.RecurringBill;
import com.finance.ai.domain.financial.recurring.RecurringFrequency;
import com.finance.ai.infrastructure.ai.NaturalLanguageRuleParser;
import com.finance.ai.infrastructure.security.encryption.EncryptedStringConverter;
import com.finance.ai.infrastructure.security.encryption.EncryptionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Regressão de Auditoria: Segurança, Integridade Financeira e Parsers")
class AuditRegressionFixesTest {

    @Test
    @DisplayName("ImportBatch deve aceitar tipo PDF sem reverter importação")
    void shouldAcceptPdfImportBatch() {
        var batch = ImportBatch.create(UUID.randomUUID(), UUID.randomUUID(), "fatura_nubank.pdf", "PDF", 10, 0);
        assertThat(batch.getFileType()).isEqualTo("PDF");
    }

    @Test
    @DisplayName("BudgetCategoryLock deve rejeitar valor negativo")
    void shouldRejectNegativeBudgetCategoryLock() {
        assertThatThrownBy(() -> BudgetCategoryLock.create(
                UUID.randomUUID(), UUID.randomUUID(), LocalDate.of(2026, 12, 1), new BigDecimal("-10.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("negativo");
    }

    @Test
    @DisplayName("CsvParser deve interpretar formato US (1,250.50) e ignorar linhas com valor 0,00")
    void shouldParseUsDecimalsAndSkipZeroAmountRows() throws Exception {
        String csv = """
                date,description,amount
                2026-12-01,"Compra Internacional","-1,250.50"
                2026-12-02,"Tarifa Isenta","0.00"
                2026-12-03,"Mercado Local","-1.250,50"
                """;
        var parser = new CsvParser();
        var items = parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), false);

        assertThat(items).hasSize(2);
        assertThat(items.get(0).amount()).isEqualByComparingTo("1250.50");
        assertThat(items.get(1).amount()).isEqualByComparingTo("1250.50");
    }

    @Test
    @DisplayName("InstallmentDetector deve ignorar datas em extratos e detectar parcelas reais")
    void shouldAvoidFalsePositivesOnDatesAndDetectRealInstallments() {
        var detector = new InstallmentDetector();

        assertThat(detector.detect("COMPRA DEBITO 04/11 MERCADO")).isEmpty();
        assertThat(detector.detect("PERIODO 01/02/2026 ATE 05/08/2026")).isEmpty();
        assertThat(detector.detect("REF 03/26 CONDOMINIO")).isEmpty();

        var match = detector.detect("Havan Umuarama 3/5");
        assertThat(match).isPresent();
        assertThat(match.get().current()).isEqualTo(3);
        assertThat(match.get().total()).isEqualTo(5);
    }

    @Test
    @DisplayName("MerchantCategoryClassifier deve priorizar marcas específicas sem sombreamento")
    void shouldPrioritizeSpecificMerchantRulesWithoutShadowing() {
        var classifier = new MerchantCategoryClassifier(mock(CategoryRepository.class), mock(DefaultCategorySeeder.class), "");

        assertThat(classifier.classifyCategoryName("EXTRAFARMA LOJA 12")).isEqualTo("Saúde");
        assertThat(classifier.classifyCategoryName("AMAZON PRIME VIDEO")).isEqualTo("Lazer");
        assertThat(classifier.classifyCategoryName("ALEATORIO COMERCIO")).isNull();
    }

    @Test
    @DisplayName("NaturalLanguageRuleParser deve tratar centavos de 1 dígito e separador de milhar")
    void shouldParseSingleDigitCentsAndThousandsInRuleParser() {
        var parser = new NaturalLanguageRuleParser();

        var r1 = parser.parse("Almoço 49 reais e 5 centavos", List.of("Alimentação"), null);
        assertThat(r1.amount()).isEqualByComparingTo("49.05");

        var r2 = parser.parse("Paguei R$ 1.200,50 de aluguel", List.of("Moradia"), null);
        assertThat(r2.amount()).isEqualByComparingTo("1200.50");
    }

    @Test
    @DisplayName("CreditCardInvoice deve bloquear segundo pagamento em fatura já paga")
    void shouldRejectDoublePaymentOnPaidInvoice() {
        var invoice = CreditCardInvoice.create(
                UUID.randomUUID(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 13));
        invoice.registerPayment(new BigDecimal("500.00"), Instant.now());

        assertThatThrownBy(() -> invoice.registerPayment(new BigDecimal("500.00"), Instant.now()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("já foi paga");
    }

    @Test
    @DisplayName("InstallmentSplitter deve rejeitar parcelamento que geraria parcelas de R$ 0,00")
    void shouldRejectZeroCentInstallments() {
        assertThatThrownBy(() -> InstallmentSplitter.split(new BigDecimal("0.05"), 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mínimo R$ 0,01 por parcela");
    }

    @Test
    @DisplayName("RecurringBill.isDueWithinDays deve detectar vencimento na virada de mês")
    void shouldDetectDueBillAcrossMonthBoundary() {
        var bill = RecurringBill.create(UUID.randomUUID(), null, null, null, "Aluguel", new BigDecimal("1500.00"), RecurringFrequency.MONTHLY, 2);
        assertThat(bill.isDueWithinDays(LocalDate.of(2026, 10, 30), 5)).isTrue();
    }

    @Test
    @DisplayName("SuggestBudgetsWithAiUseCase nunca deve sugerir valor negativo mesmo com muitas categorias e teto baixo")
    void shouldNeverSuggestNegativeBudgetLimits() {
        UUID userId = UUID.randomUUID();
        var txRepo = mock(TransactionRepository.class);
        var catRepo = mock(CategoryRepository.class);

        List<Category> manyCategories = new ArrayList<>();
        for (int i = 1; i <= 18; i++) {
            manyCategories.add(new Category(UUID.randomUUID(), userId, null, "Categoria " + i, "tag", "#1C4939", false, Instant.now(), null));
        }

        when(catRepo.findAllByUserIdOrSystemDefault(userId)).thenReturn(manyCategories);
        when(txRepo.findAllByUserIdAndPeriod(any(), any(), any())).thenReturn(List.of());

        var useCase = new SuggestBudgetsWithAiUseCase(txRepo, catRepo);
        var result = useCase.execute(userId, new BigDecimal("110.00"), LocalDate.of(2026, 12, 1));

        assertThat(result.suggestions()).allSatisfy(s ->
                assertThat(s.suggestedLimit()).isGreaterThanOrEqualTo(BigDecimal.ZERO));
        BigDecimal sum = result.suggestions().stream()
                .map(s -> s.suggestedLimit())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sum).isEqualByComparingTo("110.00");
    }

    @Test
    @DisplayName("EncryptedStringConverter deve impedir sobrescrita destrutiva com marcador [Dado Protegido]")
    void shouldBlockPersistingProtectedPlaceholder() {
        var converter = new EncryptedStringConverter();
        assertThatThrownBy(() -> converter.convertToDatabaseColumn(EncryptionService.PROTECTED_PLACEHOLDER))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("marcador de dado protegido");
    }
}
