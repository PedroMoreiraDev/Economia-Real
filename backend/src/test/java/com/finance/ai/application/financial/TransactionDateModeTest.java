package com.finance.ai.application.financial;

import com.finance.ai.application.financial.importer.ImportBankStatementUseCase;
import com.finance.ai.application.financial.importer.MerchantCategoryClassifier;
import com.finance.ai.domain.financial.*;
import com.finance.ai.domain.financial.importer.ImportBatch;
import com.finance.ai.domain.financial.importer.ImportBatchRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes de Visualização por Data do Gasto (ACCRUAL) vs. Vencimento da Fatura (SETTLEMENT)")
class TransactionDateModeTest {

    @Mock private AccountRepository accountRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private ImportBatchRepository importBatchRepository;
    @Mock private MerchantCategoryClassifier merchantCategoryClassifier;

    @Test
    @DisplayName("Importação com invoiceDueDate grava compra na data real do gasto (accrualDate) e vencimento em settlementDate, projetando parcelas futuras")
    void shouldSaveAccrualDateAndInvoiceSettlementDateAndProjectFutureDueDates() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        var account = Account.create(userId, "Conta Principal", AccountType.CHECKING, BigDecimal.ZERO);

        Map<UUID, Transaction> store = new LinkedHashMap<>();
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserId(userId)).thenAnswer(inv -> new ArrayList<>(store.values()));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction tx = inv.getArgument(0);
            store.put(tx.getId(), tx);
            return tx;
        });
        when(importBatchRepository.save(any(ImportBatch.class))).thenAnswer(inv -> inv.getArgument(0));

        // Fatura com vencimento em 13/01/2027 e compras feitas em 06/12 e 07/12/2026
        String ofx = """
                <OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><BANKTRANLIST>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261207000000[-3:BRT]</DTPOSTED><TRNAMT>-34.90</TRNAMT><FITID>f1</FITID><MEMO>Amazon Prime Canais</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261206000000[-3:BRT]</DTPOSTED><TRNAMT>-118.33</TRNAMT><FITID>f2</FITID><MEMO>Inditex Brasil - Parcela 2/3</MEMO></STMTTRN>
                </BANKTRANLIST></CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1></OFX>
                """;

        var importUseCase = new ImportBankStatementUseCase(
                accountRepository, transactionRepository, importBatchRepository, merchantCategoryClassifier
        );

        var result = importUseCase.execute(
                userId, accountId, "Nubank_2027-01-13.ofx",
                ofx.getBytes(StandardCharsets.UTF_8), true, LocalDate.of(2027, 1, 13)
        );

        assertThat(result.importedCount()).isEqualTo(3); // 2 compras + parcela futura 3/3

        var amazon = store.values().stream().filter(t -> t.getDescription().contains("Amazon")).findFirst().orElseThrow();
        assertThat(amazon.getAccrualDate()).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(amazon.getSettlementDate()).isEqualTo(LocalDate.of(2027, 1, 13));

        var inditex2 = store.values().stream().filter(t -> t.getDescription().contains("2/3")).findFirst().orElseThrow();
        assertThat(inditex2.getAccrualDate()).isEqualTo(LocalDate.of(2026, 12, 6));
        assertThat(inditex2.getSettlementDate()).isEqualTo(LocalDate.of(2027, 1, 13));

        var inditex3 = store.values().stream().filter(t -> t.getDescription().contains("3/3")).findFirst().orElseThrow();
        assertThat(inditex3.getAccrualDate()).isEqualTo(LocalDate.of(2027, 1, 6));
        assertThat(inditex3.getSettlementDate()).isEqualTo(LocalDate.of(2027, 2, 13));
    }

    @Test
    @DisplayName("GetFinancialSummaryUseCase: alterna corretamente entre ACCRUAL (data do gasto) e SETTLEMENT (vencimento da fatura)")
    void shouldCalculateSummaryByAccrualOrSettlementDateMode() {
        UUID userId = UUID.randomUUID();
        var decPurchaseDueJan = Transaction.create(
                userId, TransactionType.EXPENSE, new BigDecimal("287.33"),
                LocalDate.of(2026, 12, 6), LocalDate.of(2027, 1, 13),
                "Fatura Nubank", null, null, null, "Importado via OFX"
        );

        when(accountRepository.findAllByUserId(userId)).thenReturn(List.of());
        when(transactionRepository.findAllByUserIdAndPeriod(userId, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)))
                .thenReturn(List.of());
        when(transactionRepository.findAllByUserIdAndPeriod(userId, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), TransactionDateMode.SETTLEMENT))
                .thenReturn(List.of(decPurchaseDueJan));

        var summaryUseCase = new GetFinancialSummaryUseCase(transactionRepository, accountRepository);

        // Em Jan/2027 por Data do Gasto (ACCRUAL): R$ 0,00 (a compra foi em Dez/2026)
        var accrualJan = summaryUseCase.execute(userId, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), TransactionDateMode.ACCRUAL);
        assertThat(accrualJan.totalExpense()).isEqualByComparingTo("0.00");

        // Em Jan/2027 por Vencimento da Fatura (SETTLEMENT): R$ 287,33 (vence em 13/01/2027!)
        var settlementJan = summaryUseCase.execute(userId, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), TransactionDateMode.SETTLEMENT);
        assertThat(settlementJan.totalExpense()).isEqualByComparingTo("287.33");
    }
}
