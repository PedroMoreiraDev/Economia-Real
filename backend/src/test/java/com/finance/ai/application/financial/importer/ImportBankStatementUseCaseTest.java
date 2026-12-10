package com.finance.ai.application.financial.importer;

import com.finance.ai.domain.financial.Account;
import com.finance.ai.domain.financial.AccountRepository;
import com.finance.ai.domain.financial.AccountType;
import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionOrigin;
import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.TransactionType;
import com.finance.ai.domain.financial.importer.ImportBatch;
import com.finance.ai.domain.financial.importer.ImportBatchRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes de Caso de Uso: ImportBankStatementUseCase (Deduplicação Inteligente)")
class ImportBankStatementUseCaseTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private ImportBatchRepository importBatchRepository;

    @Mock
    private MerchantCategoryClassifier merchantCategoryClassifier;

    @InjectMocks
    private ImportBankStatementUseCase importUseCase;

    @Test
    @DisplayName("Deve importar novo lançamento e ignorar lançamento já existente com mesma data, valor e descrição")
    void shouldImportNewAndSkipDuplicateTransactions() throws IOException {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        var account = Account.create(userId, "Itaú Corrente", AccountType.CHECKING, new BigDecimal("1000.00"));
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(account));

        // Transação pré-existente
        var existingTx = Transaction.create(
                userId,
                TransactionType.EXPENSE,
                new BigDecimal("50.00"),
                LocalDate.of(2026, 10, 5),
                LocalDate.of(2026, 10, 5),
                "Restaurante Sabor",
                accountId,
                null,
                null,
                "Lançamento manual anterior"
        );
        when(transactionRepository.findAllByUserId(userId)).thenReturn(List.of(existingTx));

        // Conteúdo CSV: uma transação duplicada e uma nova
        String csvContent = """
                Data,Descricao,Valor
                2026-10-05,Restaurante Sabor,-50.00
                2026-10-06,Combustivel Posto,-120.00
                """;

        when(importBatchRepository.save(any(ImportBatch.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = importUseCase.execute(userId, accountId, "extrato_outubro.csv", csvContent.getBytes(StandardCharsets.UTF_8));

        assertThat(result).isNotNull();
        assertThat(result.importedCount()).isEqualTo(1); // Somente Combustível Posto
        assertThat(result.skippedCount()).isEqualTo(1);  // Restaurante Sabor duplicado foi ignorado!
        assertThat(result.fileType()).isEqualTo("CSV");

        verify(transactionRepository, times(1)).save(any(Transaction.class));
        verify(importBatchRepository).save(any(ImportBatch.class));
    }

    @Test
    @DisplayName("Deve importar compras de fatura de cartão como despesas (EXPENSE) e pagamento como INVOICE_PAYMENT")
    void shouldImportCreditCardInvoicePurchasesAsExpenses() throws IOException {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        var account = Account.create(userId, "Nubank", AccountType.CHECKING, BigDecimal.ZERO);
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserId(userId)).thenReturn(List.of());

        String csvContent = """
                date,category,title,amount
                2026-10-01,alimentacao,Almoco Executivo,48.00
                2026-10-05,,Pagamento de fatura,-48.00
                """;

        when(importBatchRepository.save(any(ImportBatch.class))).thenAnswer(inv -> inv.getArgument(0));

        when(merchantCategoryClassifier.resolveCategoryId(eq(userId), anyString())).thenReturn(UUID.randomUUID());

        var result = importUseCase.execute(userId, accountId, "fatura_nubank.csv", csvContent.getBytes(StandardCharsets.UTF_8));

        assertThat(result.importedCount()).isEqualTo(2);

        org.mockito.ArgumentCaptor<Transaction> txCaptor = org.mockito.ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(2)).save(txCaptor.capture());

        var savedTransactions = txCaptor.getAllValues();

        // 1. Compra de almoço deve ser DESPESA (EXPENSE) e não receita!
        var purchase = savedTransactions.get(0);
        assertThat(purchase.getDescription()).isEqualTo("Almoco Executivo");
        assertThat(purchase.getAmount()).isEqualByComparingTo(new BigDecimal("48.00"));
        assertThat(purchase.getType()).isEqualTo(TransactionType.EXPENSE);
        assertThat(purchase.getOrigin()).isEqualTo(TransactionOrigin.CSV_IMPORT);
        assertThat(purchase.getCategoryId()).isNotNull();

        // 2. Pagamento de fatura deve ser INVOICE_PAYMENT para não distorcer receitas/despesas
        var payment = savedTransactions.get(1);
        assertThat(payment.getDescription()).isEqualTo("Pagamento de fatura");
        assertThat(payment.getAmount()).isEqualByComparingTo(new BigDecimal("48.00"));
        assertThat(payment.getType()).isEqualTo(TransactionType.INVOICE_PAYMENT);
        assertThat(payment.getOrigin()).isEqualTo(TransactionOrigin.CSV_IMPORT);
    }

    @Test
    @DisplayName("Deve importar lançamentos de planilha Excel (.xlsx) atribuindo EXCEL_IMPORT e calculando mês de referência")
    void shouldImportTransactionsFromExcelFile() throws IOException {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        var account = Account.create(userId, "Banco Inter", AccountType.CHECKING, BigDecimal.ZERO);
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserId(userId)).thenReturn(List.of());
        when(importBatchRepository.save(any(ImportBatch.class))).thenAnswer(inv -> inv.getArgument(0));

        byte[] xlsxBytes;
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             var out = new java.io.ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Extrato");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("Data");
            header.createCell(1).setCellValue("Descrição");
            header.createCell(2).setCellValue("Valor");

            var row1 = sheet.createRow(1);
            row1.createCell(0).setCellValue("2026-10-15");
            row1.createCell(1).setCellValue("Rendimento Aplicação");
            row1.createCell(2).setCellValue(350.00);

            workbook.write(out);
            xlsxBytes = out.toByteArray();
        }

        var result = importUseCase.execute(userId, accountId, "extrato_outubro.xlsx", xlsxBytes);

        assertThat(result.importedCount()).isEqualTo(1);
        assertThat(result.skippedCount()).isEqualTo(0);
        assertThat(result.fileType()).isEqualTo("EXCEL");
        assertThat(result.referenceMonth()).isEqualTo("2026-10");

        org.mockito.ArgumentCaptor<Transaction> txCaptor = org.mockito.ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(txCaptor.capture());

        var savedTx = txCaptor.getValue();
        assertThat(savedTx.getDescription()).isEqualTo("Rendimento Aplicação");
        assertThat(savedTx.getAmount()).isEqualByComparingTo(new BigDecimal("350.00"));
        assertThat(savedTx.getType()).isEqualTo(TransactionType.INCOME);
        assertThat(savedTx.getOrigin()).isEqualTo(TransactionOrigin.EXCEL_IMPORT);
    }

    @Test
    @DisplayName("Fatura OFX com estornos pareados (CREDIT antes ou depois do DEBIT) deve anular ambos os lados e manter duas compras legítimas de mesmo valor com FITIDs distintos")
    void shouldCancelPairedCardRefundsAndKeepDistinctFitIdPurchases() throws IOException {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        var account = Account.create(userId, "Nubank", AccountType.CHECKING, BigDecimal.ZERO);

        java.util.Map<UUID, Transaction> store = new java.util.LinkedHashMap<>();
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserId(userId)).thenAnswer(inv -> new java.util.ArrayList<>(store.values()));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction tx = inv.getArgument(0);
            store.put(tx.getId(), tx);
            return tx;
        });
        when(importBatchRepository.save(any(ImportBatch.class))).thenAnswer(inv -> inv.getArgument(0));

        // Reproduz exatamente a fatura Nubank_2026-12-13_(1).ofx:
        // - KeetaBR 53,33 com CREDIT antes do DEBIT (mesmo FITID) -> deve anular (0 INCOME, 0 EXPENSE)
        // - iFood 46,79 com DEBIT antes do CREDIT (mesmo FITID) -> deve anular (0 INCOME, 0 EXPENSE)
        // - Duas compras reais KeetaBR 46,75 no mesmo dia com FITIDs diferentes -> ambas devem ser importadas
        // - Pagamento recebido 4036,39 -> INVOICE_PAYMENT
        String ofxContent = """
                <OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><BANKTRANLIST>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261201000000[-3:BRT]</DTPOSTED><TRNAMT>-46.75</TRNAMT><FITID>6b0f6b3d-cafc-4ddb-8870-919449491343</FITID><MEMO>KeetaBR - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261201000000[-3:BRT]</DTPOSTED><TRNAMT>-46.75</TRNAMT><FITID>6b0f641b-042f-419e-850f-3c4cf9610b19</FITID><MEMO>KeetaBR - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261128000000[-3:BRT]</DTPOSTED><TRNAMT>-46.79</TRNAMT><FITID>6b0abdb2-104d-403e-80cb-f850a8fd2cb8</FITID><MEMO>iFood - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>CREDIT</TRNTYPE><DTPOSTED>20261128000000[-3:BRT]</DTPOSTED><TRNAMT>46.79</TRNAMT><FITID>6b0abdb2-104d-403e-80cb-f850a8fd2cb8</FITID><MEMO>iFood - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>CREDIT</TRNTYPE><DTPOSTED>20261121000000[-3:BRT]</DTPOSTED><TRNAMT>53.33</TRNAMT><FITID>6b023979-3cb9-4fea-995a-29a1be4488e6</FITID><MEMO>KeetaBR - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261121000000[-3:BRT]</DTPOSTED><TRNAMT>-53.33</TRNAMT><FITID>6b023979-3cb9-4fea-995a-29a1be4488e6</FITID><MEMO>KeetaBR - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>CREDIT</TRNTYPE><DTPOSTED>20261109000000[-3:BRT]</DTPOSTED><TRNAMT>4036.39</TRNAMT><FITID>6af205cf-29c2-4a93-961e-2632471504f8</FITID><MEMO>Pagamento recebido</MEMO></STMTTRN>
                </BANKTRANLIST></CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1></OFX>
                """;

        var firstImport = importUseCase.execute(
                userId, accountId, "Nubank_2026-12-13_(1).ofx",
                ofxContent.getBytes(StandardCharsets.UTF_8), true, LocalDate.of(2026, 12, 13)
        );

        // Apenas 3 lançamentos devem ser gravados: as 2 compras reais de R$ 46,75 + 1 Pagamento recebido
        assertThat(firstImport.importedCount()).isEqualTo(3);
        assertThat(firstImport.skippedCount()).isEqualTo(4); // Os 2 pares de estorno anulados (4 linhas)
        assertThat(store).hasSize(3);

        var incomes = store.values().stream().filter(t -> t.getType() == TransactionType.INCOME).toList();
        var expenses = store.values().stream().filter(t -> t.getType() == TransactionType.EXPENSE).toList();
        var payments = store.values().stream().filter(t -> t.getType() == TransactionType.INVOICE_PAYMENT).toList();

        // ZERO entradas falsas!
        assertThat(incomes).isEmpty();
        // Exatamente as 2 compras reais de R$ 46,75 (total R$ 93,50) com vencimento em 13/12/2026
        assertThat(expenses).hasSize(2);
        BigDecimal totalExpense = expenses.stream().map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(totalExpense).isEqualByComparingTo(new BigDecimal("93.50"));
        assertThat(expenses).allMatch(e -> LocalDate.of(2026, 12, 13).equals(e.getSettlementDate()));
        // 1 pagamento de fatura
        assertThat(payments).hasSize(1);

        // Reimportação idempotente: deve ignorar tudo sem duplicar
        var secondImport = importUseCase.execute(
                userId, accountId, "Nubank_2026-12-13_(1).ofx",
                ofxContent.getBytes(StandardCharsets.UTF_8), true, LocalDate.of(2026, 12, 13)
        );
        assertThat(secondImport.importedCount()).isEqualTo(0);
        assertThat(store).hasSize(3);
    }

    @Test
    @DisplayName("Estorno avulso em fatura de cartão (compra feita em mês anterior) jamais deve virar INCOME em Minhas Entradas")
    void shouldNeverClassifyUnmatchedCreditCardRefundAsIncome() throws IOException {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        var account = Account.create(userId, "Nubank", AccountType.CHECKING, BigDecimal.ZERO);

        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserId(userId)).thenReturn(List.of());
        when(importBatchRepository.save(any(ImportBatch.class))).thenAnswer(inv -> inv.getArgument(0));

        String ofxContent = """
                <OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><BANKTRANLIST>
                <STMTTRN><TRNTYPE>CREDIT</TRNTYPE><DTPOSTED>20261202000000[-3:BRT]</DTPOSTED><TRNAMT>53.33</TRNAMT><FITID>fit-refund-only</FITID><MEMO>Estorno de KeetaBR - NuPay</MEMO></STMTTRN>
                </BANKTRANLIST></CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1></OFX>
                """;

        var result = importUseCase.execute(userId, accountId, "Nubank_2026-12-13.ofx", ofxContent.getBytes(StandardCharsets.UTF_8), true);
        assertThat(result.importedCount()).isEqualTo(1);

        org.mockito.ArgumentCaptor<Transaction> txCaptor = org.mockito.ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(txCaptor.capture());

        Transaction saved = txCaptor.getValue();
        assertThat(saved.getType()).isEqualTo(TransactionType.INVOICE_PAYMENT);
        assertThat(saved.getNotes()).contains("Crédito/Estorno em fatura");
    }

    @Test
    @DisplayName("Fatura CSV de cartão (padrão Nubank) com estorno negativo sem a palavra 'estorno' deve anular a compra em vez de criar 2 despesas")
    void shouldCancelNegativeRefundInCreditCardCsvInsteadOfCreatingSecondExpense() throws IOException {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        var account = Account.create(userId, "Nubank", AccountType.CHECKING, BigDecimal.ZERO);

        java.util.Map<UUID, Transaction> store = new java.util.LinkedHashMap<>();
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserId(userId)).thenAnswer(inv -> new java.util.ArrayList<>(store.values()));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction tx = inv.getArgument(0);
            store.put(tx.getId(), tx);
            return tx;
        });
        when(importBatchRepository.save(any(ImportBatch.class))).thenAnswer(inv -> inv.getArgument(0));

        String csvContent = """
                date,title,amount
                2026-11-21,KeetaBR - NuPay,53.33
                2026-11-21,KeetaBR - NuPay,-53.33
                2026-11-22,Supermercado Central,120.00
                """;

        var result = importUseCase.execute(
                userId, accountId, "nubank-2026-12.csv",
                csvContent.getBytes(StandardCharsets.UTF_8), true, LocalDate.of(2026, 12, 13)
        );

        assertThat(result.importedCount()).isEqualTo(1);
        assertThat(result.skippedCount()).isEqualTo(2);
        assertThat(store).hasSize(1);
        var only = store.values().iterator().next();
        assertThat(only.getDescription()).isEqualTo("Supermercado Central");
        assertThat(only.getType()).isEqualTo(TransactionType.EXPENSE);
        assertThat(only.getAmount()).isEqualByComparingTo("120.00");
        assertThat(only.getSettlementDate()).isEqualTo(LocalDate.of(2026, 12, 13));
    }
}
