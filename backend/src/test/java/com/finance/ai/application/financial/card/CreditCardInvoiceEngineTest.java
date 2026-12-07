package com.finance.ai.application.financial.card;

import com.finance.ai.application.financial.GetFinancialSummaryUseCase;
import com.finance.ai.application.financial.importer.ImportBankStatementUseCase;
import com.finance.ai.application.financial.importer.MerchantCategoryClassifier;
import com.finance.ai.domain.financial.*;
import com.finance.ai.domain.financial.card.*;
import com.finance.ai.domain.financial.importer.ImportBatchRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes do Motor Profissional de Faturas, Caixa vs. Competência e Saldo Livre Real")
class CreditCardInvoiceEngineTest {

    @Mock private CreditCardRepository creditCardRepository;
    @Mock private CreditCardInvoiceRepository invoiceRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private ImportBatchRepository importBatchRepository;
    @Mock private MerchantCategoryClassifier merchantCategoryClassifier;

    @Test
    @DisplayName("InvoiceCycleCalculator: fatura fecha dia 10 -> compras de 11/11 a 10/12 caem juntas em Dezembro, 11/12 vai para Janeiro")
    void shouldResolveInvoiceMonthsCorrectlyAroundClosingDay10() {
        // Compra em 05/11 -> fatura de Novembro (fecha 10/11)
        assertThat(InvoiceCycleCalculator.resolveInvoiceMonth(LocalDate.of(2026, 11, 5), 10))
                .isEqualTo(LocalDate.of(2026, 11, 1));

        // Compra em 11/11 (após fechamento) -> fatura de Dezembro (fecha 10/12)
        assertThat(InvoiceCycleCalculator.resolveInvoiceMonth(LocalDate.of(2026, 11, 11), 10))
                .isEqualTo(LocalDate.of(2026, 12, 1));

        // Compra em 01/12 e 10/12 -> fatura de Dezembro (fecha 10/12)
        assertThat(InvoiceCycleCalculator.resolveInvoiceMonth(LocalDate.of(2026, 12, 1), 10))
                .isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(InvoiceCycleCalculator.resolveInvoiceMonth(LocalDate.of(2026, 12, 10), 10))
                .isEqualTo(LocalDate.of(2026, 12, 1));

        // Compra em 11/12 -> fatura de Janeiro (fecha 10/01/2027)
        assertThat(InvoiceCycleCalculator.resolveInvoiceMonth(LocalDate.of(2026, 12, 11), 10))
                .isEqualTo(LocalDate.of(2027, 1, 1));

        // Vencimento dia 17 (após fechamento dia 10): vence no mesmo mês
        assertThat(InvoiceCycleCalculator.resolveDueDate(LocalDate.of(2026, 12, 1), 10, 17))
                .isEqualTo(LocalDate.of(2026, 12, 17));

        // Vencimento dia 05 (menor que fechamento dia 25): vence no mês seguinte
        assertThat(InvoiceCycleCalculator.resolveDueDate(LocalDate.of(2026, 12, 1), 25, 5))
                .isEqualTo(LocalDate.of(2027, 1, 5));
    }

    @Test
    @DisplayName("CreateCreditCardPurchaseUseCase: vincula invoiceId, centavo residual na 1a parcela e parentTransactionId")
    void shouldLinkInstallmentsToInvoicesWithResidualCentOnFirstInstallment() {
        UUID userId = UUID.randomUUID();
        var card = CreditCard.create(userId, "Nubank", new BigDecimal("8000.00"), 10, 17);

        when(creditCardRepository.findByIdAndUserId(card.getId(), userId)).thenReturn(Optional.of(card));
        when(invoiceRepository.findByCreditCardIdAndReferenceMonth(eq(card.getId()), any())).thenReturn(Optional.empty());
        when(invoiceRepository.save(any(CreditCardInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        var useCase = new CreateCreditCardPurchaseUseCase(creditCardRepository, invoiceRepository, transactionRepository);

        // Compra de R$ 100,00 em 3x no dia 03/12 (antes do fechamento dia 10)
        var result = useCase.execute(userId, card.getId(), "Supermercado", new BigDecimal("100.00"), 3, LocalDate.of(2026, 12, 3), null, null);

        assertThat(result.installments()).hasSize(3);
        assertThat(result.installments().get(0).amount()).isEqualByComparingTo("33.34");
        assertThat(result.installments().get(1).amount()).isEqualByComparingTo("33.33");
        assertThat(result.installments().get(2).amount()).isEqualByComparingTo("33.33");

        var captor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(3)).save(captor.capture());
        List<Transaction> saved = captor.getAllValues();

        // 1a parcela: vence 17/12, vinculada à fatura de Dezembro, sem accountId
        assertThat(saved.get(0).getAccountId()).isNull();
        assertThat(saved.get(0).getInvoiceId()).isNotNull();
        assertThat(saved.get(0).getAccrualDate()).isEqualTo(LocalDate.of(2026, 12, 3));
        assertThat(saved.get(0).getSettlementDate()).isEqualTo(LocalDate.of(2026, 12, 17));
        assertThat(saved.get(0).getInstallmentNumber()).isEqualTo(1);
        assertThat(saved.get(0).getTotalInstallments()).isEqualTo(3);
        assertThat(saved.get(0).getParentTransactionId()).isNull();

        // 2a e 3a parcelas apontam para a 1a parcela como parentTransactionId
        assertThat(saved.get(1).getParentTransactionId()).isEqualTo(saved.get(0).getId());
        assertThat(saved.get(1).getSettlementDate()).isEqualTo(LocalDate.of(2027, 1, 17));
        assertThat(saved.get(2).getParentTransactionId()).isEqualTo(saved.get(0).getId());
        assertThat(saved.get(2).getSettlementDate()).isEqualTo(LocalDate.of(2027, 2, 17));
    }

    @Test
    @DisplayName("GetFinancialSummaryUseCase: calcula Saldo em Conta, Faturas em Aberto e Saldo Livre Real corretamente")
    void shouldCalculateAccountBalanceOpenInvoicesAndAvailableBalance() {
        UUID userId = UUID.randomUUID();
        var account = Account.create(userId, "Conta Principal", AccountType.CHECKING, new BigDecimal("5000.00"));
        var card = CreditCard.create(userId, "Cartão Principal", new BigDecimal("10000.00"), 10, 17);
        var decInvoice = CreditCardInvoice.create(card.getId(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 17));

        // Salário na conta (+3000) + PIX despesa na conta (-1000) -> Conta = 5000 + 3000 - 1000 = 7000
        LocalDate today = LocalDate.now();
        var salary = Transaction.create(userId, TransactionType.INCOME, new BigDecimal("3000.00"), today.minusDays(1), today.minusDays(1), "Salário", account.getId(), null, null, null);
        var pixRent = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("1000.00"), today.minusDays(1), today.minusDays(1), "Aluguel PIX", account.getId(), null, null, null);
        // Despesa futura projetada em conta (-9999) NÃO deve afetar o Saldo em Conta de hoje!
        var futureExpense = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("9999.00"), today.plusMonths(2), today.plusMonths(2), "Projeção Futura", account.getId(), null, null, null);
        // Compras no cartão (20/11 = 800, 03/12 = 1000) -> Fatura aberta = 1800, NÃO debita conta ainda!
        var cardNov = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("800.00"), LocalDate.of(2026, 11, 20), LocalDate.of(2026, 12, 17), "Mercado Nov", null, null, null, null)
                .withInvoice(decInvoice.getId(), null, null, null);
        var cardDec = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("1000.00"), LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 17), "Restaurante Dez", null, null, null, null)
                .withInvoice(decInvoice.getId(), null, null, null);
        // Fatura futura (Jan/2027) não deve ser descontada do Saldo Livre Real do mês de Dezembro!
        var janInvoice = CreditCardInvoice.create(card.getId(), LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 17));

        List<Transaction> periodTxs = List.of(salary, pixRent, cardNov, cardDec);
        List<Transaction> allTxs = List.of(salary, pixRent, futureExpense, cardNov, cardDec);

        when(accountRepository.findAllByUserId(userId)).thenReturn(List.of(account));
        when(creditCardRepository.findAllByUserId(userId)).thenReturn(List.of(card));
        when(invoiceRepository.findAllByCreditCardIdIn(List.of(card.getId()))).thenReturn(List.of(decInvoice, janInvoice));
        when(transactionRepository.findAllByUserId(userId)).thenReturn(allTxs);
        when(transactionRepository.findAllByUserIdAndPeriod(userId, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), AccountingBasis.CASH))
                .thenReturn(periodTxs);
        when(transactionRepository.findAllByUserIdAndInvoiceIdIn(userId, List.of(decInvoice.getId())))
                .thenReturn(List.of(cardNov, cardDec));

        var useCase = new GetFinancialSummaryUseCase(transactionRepository, accountRepository, creditCardRepository, invoiceRepository);
        var summary = useCase.execute(userId, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), AccountingBasis.CASH);

        // No modo CAIXA de Dezembro: despesas incluem PIX (1000) + fatura de 10/12 (800 + 1000) = 2800
        assertThat(summary.totalIncome()).isEqualByComparingTo("3000.00");
        assertThat(summary.totalExpense()).isEqualByComparingTo("2800.00");
        assertThat(summary.netSavings()).isEqualByComparingTo("200.00");
        // Saldo em conta = 5000 + 3000 - 1000 = 7000
        assertThat(summary.totalAccountBalance()).isEqualByComparingTo("7000.00");
        // Faturas em aberto = 1800
        assertThat(summary.openInvoicesTotal()).isEqualByComparingTo("1800.00");
        // Saldo Livre Real = 7000 - 1800 = 5200
        assertThat(summary.availableBalance()).isEqualByComparingTo("5200.00");
        assertThat(summary.accountingBasis()).isEqualTo("CASH");
    }

    @Test
    @DisplayName("ImportBankStatementUseCase: classifica débito de 'Pagamento de Fatura' em extrato bancário como INVOICE_PAYMENT sem dupla contagem")
    void shouldClassifyBankStatementInvoicePaymentAsInvoicePayment() throws Exception {
        UUID userId = UUID.randomUUID();
        var account = Account.create(userId, "Conta Corrente", AccountType.CHECKING, new BigDecimal("5000.00"));

        when(accountRepository.findByIdAndUserId(account.getId(), userId)).thenReturn(Optional.of(account));
        when(transactionRepository.findAllByUserId(userId)).thenReturn(List.of());
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(importBatchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String csv = "date,title,amount\n2026-12-17,PAGAMENTO DE FATURA NUBANK,-1800.00\n2026-12-05,SUPERMERCADO EXTRA,-250.00\n";
        var useCase = new ImportBankStatementUseCase(accountRepository, transactionRepository, importBatchRepository, merchantCategoryClassifier, creditCardRepository, invoiceRepository);

        var result = useCase.execute(userId, account.getId(), null, null, "extrato_dez.csv", csv.getBytes(StandardCharsets.UTF_8), false);

        assertThat(result.importedCount()).isEqualTo(2);
        assertThat(result.message()).contains("pagamento(s) de fatura classificado(s) automaticamente");

        var captor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(2)).save(captor.capture());

        var pgto = captor.getAllValues().stream().filter(t -> t.getDescription().contains("FATURA")).findFirst().orElseThrow();
        var mercado = captor.getAllValues().stream().filter(t -> t.getDescription().contains("EXTRA")).findFirst().orElseThrow();

        assertThat(pgto.getType()).isEqualTo(TransactionType.INVOICE_PAYMENT);
        assertThat(mercado.getType()).isEqualTo(TransactionType.EXPENSE);
    }

    @Test
    @DisplayName("CreateCreditCardUseCase: onboarding com saldo inicial da fatura aberta cria fatura e lançamento de ajuste sem alterar saldo bancário")
    void shouldCreateInitialOpenInvoiceEntryOnCardOnboarding() {
        UUID userId = UUID.randomUUID();
        when(creditCardRepository.save(any(CreditCard.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceRepository.findByCreditCardIdAndReferenceMonth(any(), any())).thenReturn(Optional.empty());
        when(invoiceRepository.save(any(CreditCardInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        var useCase = new CreateCreditCardUseCase(creditCardRepository, invoiceRepository, transactionRepository);
        var card = useCase.execute(userId, "Itaú Black", new BigDecimal("12000.00"), 10, 17, new BigDecimal("650.00"));

        assertThat(card.getName()).isEqualTo("Itaú Black");
        var txCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(txCaptor.capture());
        var tx = txCaptor.getValue();

        assertThat(tx.getAccountId()).isNull();
        assertThat(tx.getInvoiceId()).isNotNull();
        assertThat(tx.getAmount()).isEqualByComparingTo("650.00");
        assertThat(tx.getDescription()).contains("Saldo anterior da fatura");
    }

    @Test
    @DisplayName("UpdateCreditCardUseCase: atualiza dados do cartão e sincroniza apenas faturas OPEN preservando faturas PAID")
    void shouldUpdateCardAndSyncOnlyOpenInvoices() {
        UUID userId = UUID.randomUUID();
        var card = CreditCard.create(userId, "Nubank Antigo", new BigDecimal("5000.00"), 10, 17);
        var openInvoice = CreditCardInvoice.create(card.getId(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 17));
        var paidInvoice = CreditCardInvoice.create(card.getId(), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 17));
        paidInvoice.registerPayment(new BigDecimal("500.00"), java.time.Instant.now());

        var openTx = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("200.00"),
                LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 17), "Compra Dez", null, null, null, null)
                .withInvoice(openInvoice.getId(), null, null, null);

        when(creditCardRepository.findByIdAndUserId(card.getId(), userId)).thenReturn(Optional.of(card));
        when(creditCardRepository.save(any(CreditCard.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceRepository.findAllByCreditCardId(card.getId())).thenReturn(List.of(openInvoice, paidInvoice));
        when(invoiceRepository.save(any(CreditCardInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactionRepository.findAllByUserIdAndInvoiceId(userId, openInvoice.getId())).thenReturn(List.of(openTx));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        var useCase = new UpdateCreditCardUseCase(creditCardRepository, invoiceRepository, transactionRepository);
        var updated = useCase.execute(userId, card.getId(), "Nubank Ultravioleta", new BigDecimal("12000.00"), 12, 20);

        assertThat(updated.getName()).isEqualTo("Nubank Ultravioleta");
        assertThat(updated.getCreditLimit()).isEqualByComparingTo("12000.00");
        assertThat(updated.getClosingDay()).isEqualTo(12);
        assertThat(updated.getDueDay()).isEqualTo(20);

        var invCaptor = ArgumentCaptor.forClass(CreditCardInvoice.class);
        verify(invoiceRepository, times(1)).save(invCaptor.capture());
        assertThat(invCaptor.getValue().getId()).isEqualTo(openInvoice.getId());
        assertThat(invCaptor.getValue().getClosingDate()).isEqualTo(LocalDate.of(2026, 12, 12));
        assertThat(invCaptor.getValue().getDueDate()).isEqualTo(LocalDate.of(2026, 12, 20));

        var txCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(1)).save(txCaptor.capture());
        assertThat(txCaptor.getValue().getSettlementDate()).isEqualTo(LocalDate.of(2026, 12, 20));
    }

    @Test
    @DisplayName("UpdateCreditCardUseCase: ao reduzir dia de fechamento (10 -> 6), realoca compra do dia 08/11 da fatura de Nov para Dez")
    void shouldReallocateOpenInvoiceTransactionsWhenClosingDayShrinks() {
        UUID userId = UUID.randomUUID();
        var card = CreditCard.create(userId, "Nubank", new BigDecimal("16000.00"), 10, 17);
        var novInvoice = CreditCardInvoice.create(card.getId(), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 17));
        var decInvoice = CreditCardInvoice.create(card.getId(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 17));

        // Compra feita dia 08/11: com fechamento 10 estava em Nov; com fechamento 6 pertence a Dez (vence 10/12)!
        var txDay8 = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("150.00"),
                LocalDate.of(2026, 11, 8), LocalDate.of(2026, 11, 17), "Restaurante", null, null, null, null)
                .withInvoice(novInvoice.getId(), null, null, null);

        when(creditCardRepository.findByIdAndUserId(card.getId(), userId)).thenReturn(Optional.of(card));
        when(creditCardRepository.save(any(CreditCard.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceRepository.findAllByCreditCardId(card.getId())).thenReturn(List.of(novInvoice, decInvoice));
        when(invoiceRepository.save(any(CreditCardInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactionRepository.findAllByUserIdAndInvoiceId(userId, novInvoice.getId())).thenReturn(List.of(txDay8));
        when(transactionRepository.findAllByUserIdAndInvoiceId(userId, decInvoice.getId())).thenReturn(List.of());
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        var useCase = new UpdateCreditCardUseCase(creditCardRepository, invoiceRepository, transactionRepository);
        useCase.execute(userId, card.getId(), "Nubank", new BigDecimal("16000.00"), 6, 10);

        var txCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(txCaptor.capture());
        assertThat(txCaptor.getValue().getInvoiceId()).isEqualTo(decInvoice.getId());
        assertThat(txCaptor.getValue().getSettlementDate()).isEqualTo(LocalDate.of(2026, 12, 10));
    }

    @Test
    @DisplayName("DeleteCreditCardUseCase: valida ownership Anti-IDOR e exclui cartão do usuário")
    void shouldDeleteCardOwnedByUser() {
        UUID userId = UUID.randomUUID();
        var card = CreditCard.create(userId, "Cartão Teste", new BigDecimal("3000.00"), 10, 17);
        when(creditCardRepository.findByIdAndUserId(card.getId(), userId)).thenReturn(Optional.of(card));

        var useCase = new DeleteCreditCardUseCase(creditCardRepository);
        useCase.execute(userId, card.getId());

        verify(creditCardRepository).deleteByIdAndUserId(card.getId(), userId);
    }

    @Test
    @DisplayName("OFX Cartão: importa 2 compras iguais no mesmo dia com FITIDs distintos, vincula estornos em qualquer ordem, revincula órfãos e fecha fatura no centavo")
    void shouldHandleSameDayFitIdsCardRefundsAndOrphansAccurately() throws Exception {
        UUID userId = UUID.randomUUID();
        var card = CreditCard.create(userId, "Nubank", new BigDecimal("16000.00"), 5, 14);
        var decInvoice = CreditCardInvoice.create(card.getId(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 14));

        // 1) Parcela órfã de cartão excluído anteriormente (invoiceId=null, accountId=null)
        var orphanNov6 = Transaction.create(userId, TransactionType.EXPENSE, new BigDecimal("110.00"),
                LocalDate.of(2026, 11, 6), LocalDate.of(2026, 11, 10),
                "Cresci e Perdi Umuaram - Parcela 3/3", null, null, null, TransactionOrigin.CSV_IMPORT, "Importado via CSV");

        // OFX real:
        // - 2 compras idênticas no mesmo dia (01/12, R$ 46,75) com FITIDs diferentes -> AMBAS devem entrar
        // - Compra -46,79 (28/11) ANTES do estorno +46,79 (mesmo FITID) -> ambos vinculados à fatura, saldo líquido 0
        // - Estorno +53,33 (21/11) ANTES da compra -53,33 (mesmo FITID) -> ambos vinculados à fatura, saldo líquido 0
        // - Parcela 3/3 de 06/11 (R$ 110,00) -> revincula o registro órfão sem duplicar
        // - Pagamento recebido (+4036,39) -> ignorado na fatura
        // Total líquido esperado da fatura = 46,75 + 46,75 + 110,00 = 203,50
        String ofx = """
                OFXHEADER:100
                <OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><BANKTRANLIST>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261201000000[-3:BRT]</DTPOSTED><TRNAMT>-46.75</TRNAMT><FITID>fit-keeta-1</FITID><MEMO>KeetaBR - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261201000000[-3:BRT]</DTPOSTED><TRNAMT>-46.75</TRNAMT><FITID>fit-keeta-2</FITID><MEMO>KeetaBR - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261128000000[-3:BRT]</DTPOSTED><TRNAMT>-46.79</TRNAMT><FITID>fit-ifood-ref</FITID><MEMO>iFood - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>CREDIT</TRNTYPE><DTPOSTED>20261128000000[-3:BRT]</DTPOSTED><TRNAMT>46.79</TRNAMT><FITID>fit-ifood-ref</FITID><MEMO>iFood - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>CREDIT</TRNTYPE><DTPOSTED>20261121000000[-3:BRT]</DTPOSTED><TRNAMT>53.33</TRNAMT><FITID>fit-keeta-ref</FITID><MEMO>KeetaBR - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261121000000[-3:BRT]</DTPOSTED><TRNAMT>-53.33</TRNAMT><FITID>fit-keeta-ref</FITID><MEMO>KeetaBR - NuPay</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>CREDIT</TRNTYPE><DTPOSTED>20261109000000[-3:BRT]</DTPOSTED><TRNAMT>4036.39</TRNAMT><FITID>fit-pgto</FITID><MEMO>Pagamento recebido</MEMO></STMTTRN>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20261106000000[-3:BRT]</DTPOSTED><TRNAMT>-110.00</TRNAMT><FITID>fit-cresci</FITID><MEMO>Cresci e Perdi Umuaram - Parcela 3/3</MEMO></STMTTRN>
                </BANKTRANLIST></CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1></OFX>
                """;

        Map<UUID, Transaction> dbStore = new LinkedHashMap<>();
        dbStore.put(orphanNov6.getId(), orphanNov6);

        when(creditCardRepository.findByIdAndUserId(card.getId(), userId)).thenReturn(Optional.of(card));
        when(invoiceRepository.findByCreditCardIdAndReferenceMonth(card.getId(), LocalDate.of(2026, 12, 1)))
                .thenReturn(Optional.of(decInvoice));
        when(transactionRepository.findAllByUserId(userId)).thenAnswer(inv -> new ArrayList<>(dbStore.values()));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction tx = inv.getArgument(0);
            dbStore.put(tx.getId(), tx);
            return tx;
        });
        when(importBatchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var importUseCase = new ImportBankStatementUseCase(
                accountRepository, transactionRepository, importBatchRepository,
                merchantCategoryClassifier, creditCardRepository, invoiceRepository
        );

        // 1a importação
        var firstRun = importUseCase.execute(
                userId, null, card.getId(), null, "Nubank_2026-12-13.ofx",
                ofx.getBytes(StandardCharsets.UTF_8), true
        );
        assertThat(firstRun.importedCount()).isEqualTo(7); // 6 novos + 1 órfão revinculado
        assertThat(firstRun.skippedCount()).isEqualTo(1);  // Pagamento recebido ignorado
        assertThat(dbStore).hasSize(7); // Órfão atualizado no mesmo ID (zero duplicata!)

        // Todos os 7 registros devem estar vinculados à fatura de Dezembro
        assertThat(dbStore.values()).allSatisfy(tx -> {
            assertThat(tx.getInvoiceId()).isEqualTo(decInvoice.getId());
            assertThat(tx.getSettlementDate()).isEqualTo(LocalDate.of(2026, 12, 14));
        });

        // 2a importação do MESMO OFX: 100% idempotente (0 novos, 8 ignorados!)
        var secondRun = importUseCase.execute(
                userId, null, card.getId(), null, "Nubank_2026-12-13.ofx",
                ofx.getBytes(StandardCharsets.UTF_8), true
        );
        assertThat(secondRun.importedCount()).isEqualTo(0);
        assertThat(secondRun.skippedCount()).isEqualTo(8);
        assertThat(dbStore).hasSize(7);

        // Valida ListInvoicesUseCase: total líquido da fatura = 46.75 + 46.75 + 110.00 = 203.50 (estornos abatidos!)
        when(invoiceRepository.findAllByCreditCardId(card.getId())).thenReturn(List.of(decInvoice));
        when(transactionRepository.findAllByUserIdAndInvoiceIdIn(userId, List.of(decInvoice.getId())))
                .thenReturn(new ArrayList<>(dbStore.values()));

        var listInvoices = new ListInvoicesUseCase(creditCardRepository, invoiceRepository, transactionRepository);
        var summaries = listInvoices.executeDetailed(userId, card.getId());
        assertThat(summaries).hasSize(1);
        assertThat(summaries.get(0).totalAmount()).isEqualByComparingTo("203.50");
        assertThat(summaries.get(0).remainingAmount()).isEqualByComparingTo("203.50");

        // Valida GetFinancialSummaryUseCase: totalIncome = 0 (estorno não é receita!), totalExpense = 203.50, openInvoicesTotal = 203.50
        when(accountRepository.findAllByUserId(userId)).thenReturn(List.of());
        when(creditCardRepository.findAllByUserId(userId)).thenReturn(List.of(card));
        when(invoiceRepository.findAllByCreditCardIdIn(List.of(card.getId()))).thenReturn(List.of(decInvoice));
        when(transactionRepository.findAllByUserIdAndPeriod(userId, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), AccountingBasis.CASH))
                .thenReturn(new ArrayList<>(dbStore.values()));

        var summaryUseCase = new GetFinancialSummaryUseCase(transactionRepository, accountRepository, creditCardRepository, invoiceRepository);
        var summary = summaryUseCase.execute(userId, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), AccountingBasis.CASH);
        assertThat(summary.totalIncome()).isEqualByComparingTo("0.00");
        assertThat(summary.totalExpense()).isEqualByComparingTo("203.50");
        assertThat(summary.openInvoicesTotal()).isEqualByComparingTo("203.50");
    }
}
