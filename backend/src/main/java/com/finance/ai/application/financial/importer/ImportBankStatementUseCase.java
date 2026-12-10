package com.finance.ai.application.financial.importer;

import com.finance.ai.domain.financial.Account;
import com.finance.ai.domain.financial.AccountRepository;
import com.finance.ai.domain.financial.AccountType;
import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionOrigin;
import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.TransactionType;
import com.finance.ai.domain.financial.importer.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ImportBankStatementUseCase {

    // Tolerância de arredondamento de centavos entre a 1ª parcela (resíduo) e as demais parcelas (ex: 118,34 vs 118,33)
    private static final BigDecimal INSTALLMENT_CENT_TOLERANCE = new BigDecimal("0.10");
    private static final java.util.regex.Pattern NOTES_EXTERNAL_ID_PATTERN = java.util.regex.Pattern.compile("\\[ID:\\s*([^\\]]+)\\]");

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final ImportBatchRepository importBatchRepository;
    private final MerchantCategoryClassifier merchantCategoryClassifier;
    private final OfxParser ofxParser = new OfxParser();
    private final CsvParser csvParser = new CsvParser();
    private final ExcelParser excelParser = new ExcelParser();
    private final PdfInvoiceParser pdfParser = new PdfInvoiceParser();
    private final InstallmentDetector installmentDetector = new InstallmentDetector();

    public ImportBankStatementUseCase(AccountRepository accountRepository,
                                     TransactionRepository transactionRepository,
                                     ImportBatchRepository importBatchRepository,
                                     MerchantCategoryClassifier merchantCategoryClassifier) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.importBatchRepository = importBatchRepository;
        this.merchantCategoryClassifier = merchantCategoryClassifier;
    }

    @Transactional
    public ImportStatementResult execute(UUID userId, UUID accountId, String fileName, byte[] fileBytes) throws IOException {
        return execute(userId, accountId, fileName, fileBytes, null, null);
    }

    @Transactional
    public ImportStatementResult execute(UUID userId, UUID accountId, String fileName, byte[] fileBytes, Boolean isCreditCard) throws IOException {
        return execute(userId, accountId, fileName, fileBytes, isCreditCard, null);
    }

    @Transactional
    public ImportStatementResult execute(UUID userId, UUID accountId, String fileName, byte[] fileBytes,
                                         Boolean isCreditCard, java.time.LocalDate invoiceDueDate) throws IOException {
        UUID targetAccountId = accountId;
        if (targetAccountId == null) {
            var userAccounts = accountRepository.findAllByUserId(userId);
            if (!userAccounts.isEmpty()) {
                targetAccountId = userAccounts.get(0).getId();
            } else {
                var defaultAccount = Account.create(userId, "Conta Principal", AccountType.CHECKING, BigDecimal.ZERO);
                targetAccountId = accountRepository.save(defaultAccount).getId();
            }
        } else {
            accountRepository.findByIdAndUserId(targetAccountId, userId)
                    .orElseThrow(() -> new IllegalArgumentException("Conta de destino não encontrada ou não pertence ao usuário."));
        }

        String cleanName = (fileName != null ? fileName : "extrato.csv").toLowerCase().trim();
        String fileType;
        if (cleanName.endsWith(".ofx")) {
            fileType = "OFX";
        } else if (cleanName.endsWith(".xlsx") || cleanName.endsWith(".xls")) {
            fileType = "EXCEL";
        } else if (cleanName.endsWith(".pdf")) {
            fileType = "PDF";
        } else {
            fileType = "CSV";
        }

        // Se o usuário informou explicitamente isCreditCard (true ou false), respeita a escolha dele;
        // caso contrário, infere pelo conteúdo OFX, tipo PDF ou palavras explícitas de cartão no nome do arquivo.
        boolean detectedCard = (isCreditCard != null)
                ? isCreditCard
                : (isCardFileName(cleanName)
                        || "PDF".equals(fileType)
                        || ("OFX".equals(fileType) && isCreditCardOfxContent(fileBytes)));

        List<ParsedTransactionItem> parsedItems;
        try (InputStream is = new ByteArrayInputStream(fileBytes)) {
            parsedItems = switch (fileType) {
                case "OFX" -> ofxParser.parse(is, detectedCard);
                case "EXCEL" -> excelParser.parse(is, detectedCard);
                case "PDF" -> pdfParser.parse(is, detectedCard);
                default -> csvParser.parse(is, detectedCard);
            };
        }

        if (parsedItems.isEmpty()) {
            return new ImportStatementResult(
                    UUID.randomUUID(),
                    cleanName,
                    fileType,
                    0,
                    0,
                    "Nenhum lançamento identificado no arquivo."
            );
        }

        // Em faturas de cartão, compras estornadas no mesmo ciclo vêm como um par (DEBIT + CREDIT de mesmo valor/FITID).
        // Anula ambos os lados para evitar tanto "despesa fantasma" quanto "entrada falsa" em Minhas Entradas.
        Set<Integer> cancelledPairIndices = detectedCard
                ? findPairedCreditCardRefundIndices(parsedItems)
                : Set.of();

        // Carrega transações existentes do usuário para deduplicação inteligente e conciliação de parcelas
        var existingTransactions = transactionRepository.findAllByUserId(userId);
        // Pré-carrega contexto de categorização uma única vez por lote (evita O(N*M) e descriptografia repetida)
        MerchantCategoryClassifier.ClassificationContext classificationContext =
                merchantCategoryClassifier != null
                        ? merchantCategoryClassifier.prepareContext(userId, existingTransactions)
                        : null;

        Set<String> existingExternalKeys = new HashSet<>();
        java.util.Map<String, Transaction> existingByExternalKey = new java.util.HashMap<>();
        java.util.Map<String, Integer> existingLegacySigCounts = new java.util.HashMap<>();
        java.util.Map<String, Integer> batchLegacySigSeenCounts = new java.util.HashMap<>();
        java.util.Map<String, Transaction> existingByLegacySig = new java.util.HashMap<>();
        java.util.Map<String, java.util.List<Transaction>> existingInstallmentsByBaseKey = new java.util.HashMap<>();

        for (var tx : existingTransactions) {
            if (targetAccountId.equals(tx.getAccountId()) || tx.getAccountId() == null) {
                String existingExtId = extractExternalIdFromNotes(tx.getNotes());
                if (existingExtId != null) {
                    String extKey = buildExternalKey(existingExtId, tx.getType());
                    existingExternalKeys.add(extKey);
                    existingByExternalKey.putIfAbsent(extKey, tx);
                } else {
                    // Assinatura sem FITID (CSV, Excel, PDF ou lançamento manual) com contagem multiset
                    String sig = buildLegacySignature(tx.getAccrualDate(), tx.getType(), tx.getAmount(), tx.getDescription());
                    existingLegacySigCounts.merge(sig, 1, Integer::sum);
                    existingByLegacySig.putIfAbsent(sig, tx);
                }

                // Chave base de parcela (sem valor exato, para tolerar diferença de centavo residual entre 1ª e demais parcelas)
                var matchOpt = installmentDetector.detect(tx.getDescription());
                if (matchOpt.isPresent()) {
                    var m = matchOpt.get();
                    var ym = java.time.YearMonth.from(tx.getAccrualDate());
                    String baseKey = buildInstallmentBaseKey(ym, m.cleanMerchant(), m.current(), m.total());
                    existingInstallmentsByBaseKey.computeIfAbsent(baseKey, k -> new java.util.ArrayList<>()).add(tx);
                }
            }
        }

        int importedCount = 0;
        int skippedCount = 0;
        var batchId = UUID.randomUUID();
        java.util.Map<String, UUID> batchRecurringGroupIds = new java.util.HashMap<>();

        for (int idx = 0; idx < parsedItems.size(); idx++) {
            if (cancelledPairIndices.contains(idx)) {
                skippedCount++;
                continue;
            }

            var item = parsedItems.get(idx);
            if (item.amount() == null || item.amount().compareTo(BigDecimal.ZERO) <= 0) {
                skippedCount++;
                continue;
            }

            TransactionType type;
            boolean isCardRefundCredit = false;
            if (item.isExpense()) {
                type = TransactionType.EXPENSE;
            } else {
                // Se for pagamento de fatura, registra como INVOICE_PAYMENT para prevenir distorção e dupla contagem
                if (isInvoicePaymentDescription(item.description())) {
                    type = TransactionType.INVOICE_PAYMENT;
                } else if (detectedCard) {
                    // Estorno/crédito avulso em fatura de cartão não é renda/salário (INCOME):
                    // registra como INVOICE_PAYMENT para não poluir "Minhas Entradas" nem distorcer receitas.
                    type = TransactionType.INVOICE_PAYMENT;
                    isCardRefundCredit = true;
                } else {
                    type = TransactionType.INCOME;
                }
            }

            String itemExtKey = (item.externalId() != null && !item.externalId().isBlank())
                    ? buildExternalKey(item.externalId().trim(), type)
                    : null;
            String itemLegacySig = buildLegacySignature(item.date(), type, item.amount(), item.description());

            var origin = switch (fileType) {
                case "OFX" -> TransactionOrigin.OFX_IMPORT;
                case "EXCEL" -> TransactionOrigin.EXCEL_IMPORT;
                default -> TransactionOrigin.CSV_IMPORT;
            };

            UUID categoryId = null;
            if ((type == TransactionType.EXPENSE || type == TransactionType.INCOME) && merchantCategoryClassifier != null) {
                categoryId = classificationContext != null
                        ? merchantCategoryClassifier.resolveCategoryId(userId, item.description(), classificationContext)
                        : merchantCategoryClassifier.resolveCategoryId(userId, item.description());
            }

            // Identifica se este item é uma compra parcelada:
            // Em faturas de cartão, aceita qualquer formato (ex: "Havan 3/5");
            // em extratos de conta corrente, só projeta se houver menção explícita "parcela"/"parc" para evitar confundir datas com parcelas.
            boolean allowInstallmentDetection = detectedCard
                    || (type == TransactionType.EXPENSE && item.description() != null
                        && item.description().toLowerCase().matches(".*\\bparc(?:ela)?\\.?\\s*\\d{1,2}.*"));
            var itemMatchOpt = allowInstallmentDetection
                    ? installmentDetector.detect(item.description())
                    : java.util.Optional.<InstallmentDetector.InstallmentMatch>empty();

            String installmentBaseKey = null;
            UUID recurringGroupId = null;
            if (itemMatchOpt.isPresent()) {
                var m = itemMatchOpt.get();
                var ym = java.time.YearMonth.from(item.date());
                installmentBaseKey = buildInstallmentBaseKey(ym, m.cleanMerchant(), m.current(), m.total());
                if (m.total() > 1 && type == TransactionType.EXPENSE) {
                    String groupKey = m.cleanMerchant() + "|" + m.total();
                    recurringGroupId = batchRecurringGroupIds.computeIfAbsent(
                            groupKey,
                            k -> resolveRecurringGroupId(existingTransactions, m, item.amount(), UUID.randomUUID())
                    );
                }
            }

            // Data de vencimento da fatura (settlementDate): quando o usuário informa para fatura de cartão,
            // preserva accrualDate na data real do gasto e grava settlementDate no vencimento da fatura.
            java.time.LocalDate resolvedSettlementDate = (detectedCard && invoiceDueDate != null && type == TransactionType.EXPENSE)
                    ? invoiceDueDate
                    : item.date();

            // Deduplicação exata (multiset para lançamentos sem FITID):
            // - Com FITID (OFX/PDF), compara por FITID+tipo e reconcilia com lançamento legado sem FITID.
            // - Sem FITID (CSV/Excel), compara a ocorrência k do arquivo contra a quantidade já existente no banco,
            //   permitindo 2 compras reais idênticas no mesmo dia (ex: 2 Ubers/pedágios) sem duplicar ao reimportar o arquivo.
            boolean isExactDuplicate;
            Transaction matchedExactTx = null;
            int seenCount = batchLegacySigSeenCounts.merge(itemLegacySig, 1, Integer::sum);
            int existingCount = existingLegacySigCounts.getOrDefault(itemLegacySig, 0);
            if (itemExtKey != null) {
                if (existingExternalKeys.contains(itemExtKey)) {
                    isExactDuplicate = true;
                    matchedExactTx = existingByExternalKey.get(itemExtKey);
                } else if (seenCount <= existingCount) {
                    isExactDuplicate = true;
                    matchedExactTx = existingByLegacySig.get(itemLegacySig);
                } else {
                    isExactDuplicate = false;
                }
            } else {
                isExactDuplicate = seenCount <= existingCount;
                if (isExactDuplicate) {
                    matchedExactTx = existingByLegacySig.get(itemLegacySig);
                }
            }

            Transaction matchedExistingInstallment = (installmentBaseKey != null)
                    ? findMatchingInstallment(existingInstallmentsByBaseKey, installmentBaseKey, item.amount())
                    : null;
            boolean isInstallmentDuplicate = matchedExistingInstallment != null;

            if (isExactDuplicate || isInstallmentDuplicate) {
                // Lançamento já existe no banco de dados para este mês!
                skippedCount++;

                // Se era uma projeção automática prévia do mês anterior, atualiza para lançamento oficial com data e valor reais da fatura
                if (isInstallmentDuplicate) {
                    var existingTx = matchedExistingInstallment;
                    boolean isProjected = existingTx.getNotes() != null && existingTx.getNotes().contains("projetada automaticamente");
                    boolean needsSettlementUpdate = detectedCard && invoiceDueDate != null
                            && !resolvedSettlementDate.equals(existingTx.getSettlementDate());
                    if (isProjected || needsSettlementUpdate) {
                        String notesPrefix = (recurringGroupId != null)
                                ? "RECURRING_EXPENSE:" + recurringGroupId + " (" + itemMatchOpt.get().current() + "/" + itemMatchOpt.get().total() + ") | "
                                : "";
                        String updatedNotes = isProjected
                                ? notesPrefix + "Importado via " + fileType + (item.externalId() != null ? " [ID: " + item.externalId() + "]" : "") + " [Conciliado com fatura]"
                                : existingTx.getNotes();
                        java.time.LocalDate updatedSettlement = (detectedCard && invoiceDueDate != null)
                                ? resolvedSettlementDate
                                : (existingTx.getSettlementDate() != null ? existingTx.getSettlementDate() : item.date());
                        var updated = existingTx.withUpdates(
                                existingTx.getType(),
                                isProjected ? item.amount() : existingTx.getAmount(),
                                isProjected ? item.date() : existingTx.getAccrualDate(),
                                updatedSettlement,
                                isProjected ? item.description() : existingTx.getDescription(),
                                existingTx.getAccountId(),
                                existingTx.getDestinationAccountId(),
                                existingTx.getCategoryId(),
                                updatedNotes
                        );
                        transactionRepository.save(updated);
                        replaceInInstallmentBucket(existingInstallmentsByBaseKey, installmentBaseKey, existingTx.getId(), updated);
                    }
                } else if (detectedCard && invoiceDueDate != null && type == TransactionType.EXPENSE && matchedExactTx != null) {
                    // Se o usuário reimportou uma fatura já existente agora informando o vencimento, enriquece settlementDate sem duplicar
                    if (!resolvedSettlementDate.equals(matchedExactTx.getSettlementDate())) {
                        var updated = matchedExactTx.withUpdates(
                                matchedExactTx.getType(),
                                matchedExactTx.getAmount(),
                                matchedExactTx.getAccrualDate(),
                                resolvedSettlementDate,
                                matchedExactTx.getDescription(),
                                matchedExactTx.getAccountId(),
                                matchedExactTx.getDestinationAccountId(),
                                matchedExactTx.getCategoryId(),
                                matchedExactTx.getNotes()
                        );
                        transactionRepository.save(updated);
                        if (itemExtKey != null) {
                            existingByExternalKey.put(itemExtKey, updated);
                        } else {
                            existingByLegacySig.put(itemLegacySig, updated);
                        }
                    }
                }
            } else {
                // Cria o lançamento atual sempre na data real do gasto (accrualDate) e vencimento na fatura (settlementDate)
                String notesPrefix = (recurringGroupId != null)
                        ? "RECURRING_EXPENSE:" + recurringGroupId + " (" + itemMatchOpt.get().current() + "/" + itemMatchOpt.get().total() + ") | "
                        : "";
                String refundSuffix = isCardRefundCredit ? " [Crédito/Estorno em fatura]" : "";

                var transaction = Transaction.create(
                        userId,
                        type,
                        item.amount(),
                        item.date(),
                        resolvedSettlementDate,
                        item.description(),
                        targetAccountId,
                        null,
                        categoryId,
                        origin,
                        notesPrefix + "Importado via " + fileType
                                + (item.externalId() != null ? " [ID: " + item.externalId() + "]" : "")
                                + refundSuffix
                );

                transactionRepository.save(transaction);
                if (itemExtKey != null) {
                    existingExternalKeys.add(itemExtKey);
                    existingByExternalKey.put(itemExtKey, transaction);
                } else {
                    existingByLegacySig.putIfAbsent(itemLegacySig, transaction);
                }
                if (installmentBaseKey != null) {
                    existingInstallmentsByBaseKey.computeIfAbsent(installmentBaseKey, k -> new java.util.ArrayList<>()).add(transaction);
                }
                importedCount++;
            }

            // PROJEÇÃO DE PARCELAS FUTURAS:
            // Se for compra parcelada (ex: Havan 3/5 ou Parcela 5/6), já lança nos meses seguintes como recorrente
            // as parcelas que faltam para pagar por completo se elas ainda não existirem no banco de dados!
            if (itemMatchOpt.isPresent() && type == TransactionType.EXPENSE) {
                var m = itemMatchOpt.get();
                if (m.current() < m.total()) {
                    for (int p = m.current() + 1; p <= m.total(); p++) {
                        int monthsAhead = p - m.current();
                        java.time.LocalDate futureDate = item.date().plusMonths(monthsAhead);
                        java.time.LocalDate futureSettlementDate = (detectedCard && invoiceDueDate != null)
                                ? invoiceDueDate.plusMonths(monthsAhead)
                                : futureDate;
                        String futureDesc = installmentDetector.generateNextInstallmentDescription(item.description(), m, p);
                        var futureYm = java.time.YearMonth.from(futureDate);
                        String futureBaseKey = buildInstallmentBaseKey(futureYm, m.cleanMerchant(), p, m.total());
                        String futureExactSig = buildLegacySignature(futureDate, TransactionType.EXPENSE, item.amount(), futureDesc);

                        Transaction existingFuture = findMatchingInstallment(existingInstallmentsByBaseKey, futureBaseKey, item.amount());

                        if (existingFuture != null) {
                            // Já existe parcela projetada neste mês futuro: se houver diferença de centavo/data/vencimento, atualiza in-place sem duplicar
                            boolean isProjectedFuture = existingFuture.getNotes() != null && existingFuture.getNotes().contains("projetada automaticamente");
                            boolean amountDiffers = existingFuture.getAmount().compareTo(item.amount()) != 0;
                            boolean dateDiffers = !existingFuture.getAccrualDate().equals(futureDate);
                            java.time.LocalDate effectiveFutureSettlement = (detectedCard && invoiceDueDate != null)
                                    ? futureSettlementDate
                                    : (existingFuture.getSettlementDate() != null ? existingFuture.getSettlementDate() : futureDate);
                            boolean settlementDiffers = !effectiveFutureSettlement.equals(existingFuture.getSettlementDate());
                            if (isProjectedFuture && (amountDiffers || dateDiffers || settlementDiffers)) {
                                var updatedFuture = existingFuture.withUpdates(
                                        existingFuture.getType(),
                                        item.amount(),
                                        futureDate,
                                        effectiveFutureSettlement,
                                        existingFuture.getDescription(),
                                        existingFuture.getAccountId(),
                                        existingFuture.getDestinationAccountId(),
                                        existingFuture.getCategoryId(),
                                        existingFuture.getNotes()
                                );
                                transactionRepository.save(updatedFuture);
                                replaceInInstallmentBucket(existingInstallmentsByBaseKey, futureBaseKey, existingFuture.getId(), updatedFuture);
                            }
                        } else if (!existingLegacySigCounts.containsKey(futureExactSig)) {
                            String futureNotesPrefix = (recurringGroupId != null)
                                    ? "RECURRING_EXPENSE:" + recurringGroupId + " (" + p + "/" + m.total() + ") | "
                                    : "";

                            var futureTx = Transaction.create(
                                    userId,
                                    TransactionType.EXPENSE,
                                    item.amount(),
                                    futureDate,
                                    futureSettlementDate,
                                    futureDesc,
                                    targetAccountId,
                                    null,
                                    categoryId,
                                    origin,
                                    futureNotesPrefix + "Importado via " + fileType + " [Parcela futura " + p + "/" + m.total() + " projetada automaticamente]"
                            );

                            transactionRepository.save(futureTx);
                            existingLegacySigCounts.merge(futureExactSig, 1, Integer::sum);
                            existingByLegacySig.putIfAbsent(futureExactSig, futureTx);
                            existingInstallmentsByBaseKey.computeIfAbsent(futureBaseKey, k -> new java.util.ArrayList<>()).add(futureTx);
                            importedCount++;
                        }
                    }
                }
            }
        }

        // Registra o lote para auditoria
        var batch = new ImportBatch(
                batchId,
                userId,
                targetAccountId,
                cleanName,
                fileType,
                importedCount,
                skippedCount,
                "COMPLETED",
                java.time.Instant.now()
        );
        importBatchRepository.save(batch);

        // Calcula o mês de referência predominante nos registros do arquivo
        String referenceMonth = null;
        String referenceMonthDisplay = null;
        if (!parsedItems.isEmpty()) {
            var monthCounts = parsedItems.stream()
                    .filter(item -> item.date() != null)
                    .map(item -> java.time.YearMonth.from(item.date()))
                    .collect(java.util.stream.Collectors.groupingBy(ym -> ym, java.util.stream.Collectors.counting()));

            if (!monthCounts.isEmpty()) {
                java.time.YearMonth predominantMonth = monthCounts.entrySet().stream()
                        .max(java.util.Map.Entry.<java.time.YearMonth, Long>comparingByValue()
                                .thenComparing(java.util.Map.Entry.comparingByKey()))
                        .map(java.util.Map.Entry::getKey)
                        .orElse(java.time.YearMonth.now());

                referenceMonth = predominantMonth.toString();
                String monthName = switch (predominantMonth.getMonthValue()) {
                    case 1 -> "Janeiro";
                    case 2 -> "Fevereiro";
                    case 3 -> "Março";
                    case 4 -> "Abril";
                    case 5 -> "Maio";
                    case 6 -> "Junho";
                    case 7 -> "Julho";
                    case 8 -> "Agosto";
                    case 9 -> "Setembro";
                    case 10 -> "Outubro";
                    case 11 -> "Novembro";
                    case 12 -> "Dezembro";
                    default -> "";
                };
                referenceMonthDisplay = monthName + " de " + predominantMonth.getYear();
            }
        }

        String message = referenceMonthDisplay != null
                ? String.format("Importação concluída: %d novos lançamentos em %s, %d duplicados ignorados.",
                        importedCount, referenceMonthDisplay, skippedCount)
                : String.format("Importação concluída: %d novos lançamentos importados, %d duplicados ignorados.",
                        importedCount, skippedCount);

        return new ImportStatementResult(
                batchId,
                cleanName,
                fileType,
                importedCount,
                skippedCount,
                message,
                referenceMonth,
                referenceMonthDisplay
        );
    }

    private String buildExternalKey(String externalId, TransactionType type) {
        return externalId.trim() + "|" + type.name();
    }

    private String buildLegacySignature(java.time.LocalDate date, TransactionType type, BigDecimal amount, String description) {
        return date + "|" + type.name() + "|" + amount + "|" + (description != null ? description.toLowerCase().trim() : "");
    }

    private String extractExternalIdFromNotes(String notes) {
        if (notes == null || notes.isBlank()) {
            return null;
        }
        var matcher = NOTES_EXTERNAL_ID_PATTERN.matcher(notes);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private boolean isCreditCardOfxContent(byte[] fileBytes) {
        if (fileBytes == null || fileBytes.length == 0) {
            return false;
        }
        int inspectLen = Math.min(fileBytes.length, 4096);
        String header = new String(fileBytes, 0, inspectLen, java.nio.charset.StandardCharsets.ISO_8859_1).toLowerCase();
        return header.contains("<creditcardmsgsrsv1>")
                || header.contains("<ccstmtrs>")
                || header.contains("<ccstmttrnrs>");
    }

    /**
     * Identifica pares de compra + estorno na mesma fatura de cartão (efeito líquido R$ 0,00).
     * Prioridade 1: mesmo FITID (externalId) e mesmo valor exato (padrão Nubank/NuPay).
     * Prioridade 2: mesma descrição normalizada (ou prefixo "estorno de ...") e mesmo valor exato.
     */
    private Set<Integer> findPairedCreditCardRefundIndices(List<ParsedTransactionItem> items) {
        Set<Integer> cancelled = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            var credit = items.get(i);
            if (credit.isExpense() || isInvoicePaymentDescription(credit.description())) {
                continue;
            }

            int matchedExpenseIdx = -1;

            // 1º: mesmo FITID (externalId) e mesmo valor exato
            if (credit.externalId() != null && !credit.externalId().isBlank()) {
                for (int j = 0; j < items.size(); j++) {
                    if (j == i || cancelled.contains(j)) continue;
                    var candidate = items.get(j);
                    if (!candidate.isExpense()) continue;
                    if (candidate.amount().compareTo(credit.amount()) == 0
                            && candidate.externalId() != null
                            && credit.externalId().trim().equalsIgnoreCase(candidate.externalId().trim())) {
                        matchedExpenseIdx = j;
                        break;
                    }
                }
            }

            // 2º: mesma descrição normalizada (ou "estorno de <descrição>") e mesmo valor exato
            if (matchedExpenseIdx < 0) {
                String normalizedCreditDesc = normalizeRefundDescription(credit.description());
                long bestDayDiff = Long.MAX_VALUE;
                for (int j = 0; j < items.size(); j++) {
                    if (j == i || cancelled.contains(j)) continue;
                    var candidate = items.get(j);
                    if (!candidate.isExpense()) continue;
                    if (candidate.amount().compareTo(credit.amount()) != 0) continue;
                    String normalizedCandidateDesc = normalizeRefundDescription(candidate.description());
                    if (!normalizedCreditDesc.isBlank() && normalizedCreditDesc.equals(normalizedCandidateDesc)) {
                        long dayDiff = (credit.date() != null && candidate.date() != null)
                                ? Math.abs(java.time.temporal.ChronoUnit.DAYS.between(credit.date(), candidate.date()))
                                : 0;
                        if (dayDiff < bestDayDiff) {
                            bestDayDiff = dayDiff;
                            matchedExpenseIdx = j;
                        }
                    }
                }
            }

            if (matchedExpenseIdx >= 0) {
                cancelled.add(i);
                cancelled.add(matchedExpenseIdx);
            }
        }
        return cancelled;
    }

    private String normalizeRefundDescription(String desc) {
        if (desc == null) return "";
        String lower = desc.toLowerCase().trim()
                .replaceAll("^estorno\\s+(de\\s+|em\\s+fatura\\s+)?", "")
                .replaceAll("^cancelamento\\s+(de\\s+)?", "")
                .replaceAll("\\s+", " ")
                .trim();
        return lower;
    }

    private String buildInstallmentBaseKey(java.time.YearMonth ym, String cleanMerchant, int current, int total) {
        return ym + "|" + cleanMerchant + "|" + current + "/" + total;
    }

    private Transaction findMatchingInstallment(java.util.Map<String, java.util.List<Transaction>> map,
                                                String baseKey,
                                                BigDecimal amount) {
        var bucket = map.get(baseKey);
        if (bucket == null || bucket.isEmpty()) {
            return null;
        }
        // 1º: preferência por valor exato
        for (Transaction tx : bucket) {
            if (tx.getAmount().compareTo(amount) == 0) {
                return tx;
            }
        }
        // 2º: tolerância de arredondamento de centavos (ex.: 1ª parcela R$ 118,34 vs 2ª parcela R$ 118,33)
        Transaction fallback = null;
        for (Transaction tx : bucket) {
            if (tx.getAmount().subtract(amount).abs().compareTo(INSTALLMENT_CENT_TOLERANCE) <= 0) {
                if (tx.getNotes() != null && tx.getNotes().contains("projetada automaticamente")) {
                    return tx;
                }
                if (fallback == null) {
                    fallback = tx;
                }
            }
        }
        return fallback;
    }

    private void replaceInInstallmentBucket(java.util.Map<String, java.util.List<Transaction>> map,
                                            String baseKey,
                                            UUID targetId,
                                            Transaction replacement) {
        var bucket = map.get(baseKey);
        if (bucket == null) {
            return;
        }
        for (int i = 0; i < bucket.size(); i++) {
            if (bucket.get(i).getId().equals(targetId)) {
                bucket.set(i, replacement);
                return;
            }
        }
    }

    private boolean isCardFileName(String name) {
        String lower = name.toLowerCase();
        return lower.contains("fatura")
                || lower.contains("cartao")
                || lower.contains("cartão")
                || lower.contains("card")
                || lower.contains("credito")
                || lower.contains("crédito")
                || lower.contains("invoice");
    }

    private boolean isInvoicePaymentDescription(String desc) {
        if (desc == null) return false;
        String lower = desc.toLowerCase();
        return lower.contains("pagamento de fatura")
                || lower.contains("pagamento recebido")
                || lower.contains("pagamento efetuado")
                || lower.contains("pgto fatura")
                || lower.contains("fatura paga");
    }

    private UUID resolveRecurringGroupId(
            List<Transaction> existingTransactions,
            InstallmentDetector.InstallmentMatch match,
            BigDecimal amount,
            UUID fallbackId) {
        if (existingTransactions == null || existingTransactions.isEmpty()) {
            return fallbackId;
        }
        for (Transaction tx : existingTransactions) {
            if (tx.getNotes() != null && tx.getNotes().contains("RECURRING_EXPENSE:")) {
                var existingMatch = installmentDetector.detect(tx.getDescription());
                if (existingMatch.isPresent()) {
                    var em = existingMatch.get();
                    if (em.cleanMerchant().equalsIgnoreCase(match.cleanMerchant()) && em.total() == match.total()) {
                        String prefix = com.finance.ai.application.financial.UpdateTransactionUseCase.extractRecurringPrefix(tx.getNotes());
                        if (prefix != null && prefix.startsWith("RECURRING_EXPENSE:")) {
                            try {
                                String idStr = prefix.substring("RECURRING_EXPENSE:".length()).trim();
                                return UUID.fromString(idStr);
                            } catch (Exception ignored) {}
                        }
                    }
                }
            }
        }
        return fallbackId;
    }
}
