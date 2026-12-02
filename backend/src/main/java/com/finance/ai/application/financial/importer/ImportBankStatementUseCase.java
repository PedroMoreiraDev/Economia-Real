package com.finance.ai.application.financial.importer;

import com.finance.ai.domain.financial.Account;
import com.finance.ai.domain.financial.AccountRepository;
import com.finance.ai.domain.financial.AccountType;
import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionOrigin;
import com.finance.ai.domain.financial.TransactionRepository;
import com.finance.ai.domain.financial.TransactionType;
import com.finance.ai.domain.financial.card.CreditCard;
import com.finance.ai.domain.financial.card.CreditCardInvoice;
import com.finance.ai.domain.financial.card.CreditCardInvoiceRepository;
import com.finance.ai.domain.financial.card.CreditCardRepository;
import com.finance.ai.domain.financial.card.InvoiceCycleCalculator;
import com.finance.ai.domain.financial.importer.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ImportBankStatementUseCase {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final ImportBatchRepository importBatchRepository;
    private final MerchantCategoryClassifier merchantCategoryClassifier;
    private final CreditCardRepository creditCardRepository;
    private final CreditCardInvoiceRepository invoiceRepository;
    private final OfxParser ofxParser = new OfxParser();
    private final CsvParser csvParser = new CsvParser();
    private final ExcelParser excelParser = new ExcelParser();
    private final PdfInvoiceParser pdfParser = new PdfInvoiceParser();
    private final InstallmentDetector installmentDetector = new InstallmentDetector();

    public ImportBankStatementUseCase(AccountRepository accountRepository,
                                      TransactionRepository transactionRepository,
                                      ImportBatchRepository importBatchRepository,
                                      MerchantCategoryClassifier merchantCategoryClassifier) {
        this(accountRepository, transactionRepository, importBatchRepository, merchantCategoryClassifier, null, null);
    }

    @Autowired
    public ImportBankStatementUseCase(AccountRepository accountRepository,
                                      TransactionRepository transactionRepository,
                                      ImportBatchRepository importBatchRepository,
                                      MerchantCategoryClassifier merchantCategoryClassifier,
                                      @Autowired(required = false) CreditCardRepository creditCardRepository,
                                      @Autowired(required = false) CreditCardInvoiceRepository invoiceRepository) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.importBatchRepository = importBatchRepository;
        this.merchantCategoryClassifier = merchantCategoryClassifier;
        this.creditCardRepository = creditCardRepository;
        this.invoiceRepository = invoiceRepository;
    }

    @Transactional
    public ImportStatementResult execute(UUID userId, UUID accountId, String fileName, byte[] fileBytes) throws IOException {
        return execute(userId, accountId, null, null, fileName, fileBytes, null);
    }

    @Transactional
    public ImportStatementResult execute(UUID userId, UUID accountId, String fileName, byte[] fileBytes, Boolean isCreditCard) throws IOException {
        return execute(userId, accountId, null, null, fileName, fileBytes, isCreditCard);
    }

    @Transactional
    public ImportStatementResult execute(UUID userId, UUID accountId, UUID creditCardId, LocalDate invoiceReferenceMonth,
                                         String fileName, byte[] fileBytes, Boolean isCreditCard) throws IOException {
        CreditCard targetCard = null;
        UUID targetAccountId = null;

        if (creditCardId != null) {
            if (creditCardRepository == null || invoiceRepository == null) {
                throw new IllegalStateException("Módulo de cartões de crédito indisponível para importação.");
            }
            targetCard = creditCardRepository.findByIdAndUserId(creditCardId, userId)
                    .orElseThrow(() -> new IllegalArgumentException("Cartão de crédito não encontrado ou não pertence ao usuário."));
            if (!targetCard.isActive()) {
                throw new IllegalStateException("O cartão de crédito selecionado está inativo.");
            }
        } else {
            targetAccountId = accountId;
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

        boolean detectedCard = targetCard != null
                || Boolean.TRUE.equals(isCreditCard)
                || (isCreditCard == null && isCardFileName(cleanName))
                || "PDF".equals(fileType);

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

        var existingTransactions = transactionRepository.findAllByUserId(userId);
        Set<String> existingSignatures = new HashSet<>();
        Map<String, Transaction> existingInstallmentMap = new HashMap<>();

        for (var tx : existingTransactions) {
            boolean matchesScope = (targetCard != null)
                    ? (tx.getInvoiceId() != null || tx.getAccountId() == null)
                    : (targetAccountId.equals(tx.getAccountId()) || tx.getAccountId() == null);
            if (matchesScope) {
                String sig = tx.getAccrualDate() + "|" + tx.getAmount() + "|" + tx.getDescription().toLowerCase().trim();
                existingSignatures.add(sig);

                var matchOpt = installmentDetector.detect(tx.getDescription());
                if (matchOpt.isPresent()) {
                    var m = matchOpt.get();
                    var ym = java.time.YearMonth.from(tx.getAccrualDate());
                    String canonicalSig = ym + "|" + tx.getAmount() + "|" + m.cleanMerchant() + "|" + m.current() + "/" + m.total();
                    existingInstallmentMap.put(canonicalSig, tx);
                }
            }
        }

        int importedCount = 0;
        int skippedCount = 0;
        int invoicePaymentsDetected = 0;
        var batchId = UUID.randomUUID();
        Map<String, UUID> batchRecurringGroupIds = new HashMap<>();
        Map<LocalDate, CreditCardInvoice> invoiceCache = new HashMap<>();

        for (var item : parsedItems) {
            String itemSig = item.date() + "|" + item.amount() + "|" + item.description().toLowerCase().trim();

            TransactionType type;
            if (isInvoicePaymentDescription(item.description())) {
                // Prevenção crítica de dupla contagem: tanto em débito de conta corrente quanto em crédito de fatura
                type = TransactionType.INVOICE_PAYMENT;
                invoicePaymentsDetected++;
            } else if (item.isExpense()) {
                type = TransactionType.EXPENSE;
            } else {
                type = TransactionType.INCOME;
            }

            // Em fatura de cartão, linhas de pagamento da fatura anterior já são liquidadas pela conta corrente
            if (targetCard != null && type == TransactionType.INVOICE_PAYMENT) {
                skippedCount++;
                continue;
            }

            var origin = switch (fileType) {
                case "OFX" -> TransactionOrigin.OFX_IMPORT;
                case "EXCEL" -> TransactionOrigin.EXCEL_IMPORT;
                default -> TransactionOrigin.CSV_IMPORT;
            };

            UUID categoryId = null;
            if (type == TransactionType.EXPENSE || type == TransactionType.INCOME) {
                categoryId = merchantCategoryClassifier.resolveCategoryId(userId, item.description());
            }

            var itemMatchOpt = (detectedCard || type == TransactionType.EXPENSE)
                    ? installmentDetector.detect(item.description())
                    : java.util.Optional.<InstallmentDetector.InstallmentMatch>empty();

            String canonicalSig = null;
            UUID recurringGroupId = null;
            if (itemMatchOpt.isPresent()) {
                var m = itemMatchOpt.get();
                var ym = java.time.YearMonth.from(item.date());
                canonicalSig = ym + "|" + item.amount() + "|" + m.cleanMerchant() + "|" + m.current() + "/" + m.total();
                if (m.total() > 1 && type == TransactionType.EXPENSE) {
                    String groupKey = m.cleanMerchant() + "|" + m.total() + "|" + item.amount();
                    recurringGroupId = batchRecurringGroupIds.computeIfAbsent(
                            groupKey,
                            k -> resolveRecurringGroupId(existingTransactions, m, item.amount(), UUID.randomUUID())
                    );
                }
            }

            // Se destino for Cartão de Crédito, resolve a fatura correta pelo ciclo de fechamento (ou mês informado)
            CreditCardInvoice resolvedInvoice = null;
            LocalDate resolvedInvoiceMonth = null;
            if (targetCard != null && type == TransactionType.EXPENSE) {
                resolvedInvoiceMonth = (invoiceReferenceMonth != null)
                        ? invoiceReferenceMonth.withDayOfMonth(1)
                        : InvoiceCycleCalculator.resolveInvoiceMonth(item.date(), targetCard.getClosingDay());
                resolvedInvoice = getOrCreateInvoiceCached(targetCard, resolvedInvoiceMonth, invoiceCache);
            }

            LocalDate settlementDate = resolvedInvoice != null ? resolvedInvoice.getDueDate() : item.date();

            boolean isExactDuplicate = existingSignatures.contains(itemSig);
            boolean isInstallmentDuplicate = canonicalSig != null && existingInstallmentMap.containsKey(canonicalSig);

            if (isExactDuplicate || isInstallmentDuplicate) {
                skippedCount++;

                if (isInstallmentDuplicate) {
                    var existingTx = existingInstallmentMap.get(canonicalSig);
                    if (existingTx.getNotes() != null && existingTx.getNotes().contains("projetada automaticamente")) {
                        String notesPrefix = (recurringGroupId != null)
                                ? "RECURRING_EXPENSE:" + recurringGroupId + " (" + itemMatchOpt.get().current() + "/" + itemMatchOpt.get().total() + ") | "
                                : "";
                        var updated = existingTx.withUpdates(
                                existingTx.getType(),
                                existingTx.getAmount(),
                                item.date(),
                                settlementDate,
                                item.description(),
                                targetCard != null ? null : existingTx.getAccountId(),
                                existingTx.getDestinationAccountId(),
                                existingTx.getCategoryId(),
                                notesPrefix + "Importado via " + fileType + (item.externalId() != null ? " [ID: " + item.externalId() + "]" : "") + " [Conciliado com fatura]"
                        );
                        if (resolvedInvoice != null) {
                            updated = updated.withInvoice(
                                    resolvedInvoice.getId(),
                                    itemMatchOpt.get().current(),
                                    itemMatchOpt.get().total(),
                                    existingTx.getParentTransactionId()
                            );
                        }
                        transactionRepository.save(updated);
                        existingInstallmentMap.put(canonicalSig, updated);
                    }
                }
            } else {
                String notesPrefix = (recurringGroupId != null)
                        ? "RECURRING_EXPENSE:" + recurringGroupId + " (" + itemMatchOpt.get().current() + "/" + itemMatchOpt.get().total() + ") | "
                        : "";

                var transaction = Transaction.create(
                        userId,
                        type,
                        item.amount(),
                        item.date(),
                        settlementDate,
                        item.description(),
                        targetAccountId,
                        null,
                        categoryId,
                        origin,
                        notesPrefix + "Importado via " + fileType + (item.externalId() != null ? " [ID: " + item.externalId() + "]" : "")
                );

                if (resolvedInvoice != null) {
                    Integer instNum = itemMatchOpt.map(InstallmentDetector.InstallmentMatch::current).orElse(null);
                    Integer instTot = itemMatchOpt.map(InstallmentDetector.InstallmentMatch::total).orElse(null);
                    transaction = transaction.withInvoice(resolvedInvoice.getId(), instNum, instTot, null);
                }

                transactionRepository.save(transaction);
                existingSignatures.add(itemSig);
                if (canonicalSig != null) {
                    existingInstallmentMap.put(canonicalSig, transaction);
                }
                importedCount++;
            }

            // PROJEÇÃO DE PARCELAS FUTURAS
            if (itemMatchOpt.isPresent() && type == TransactionType.EXPENSE) {
                var m = itemMatchOpt.get();
                if (m.current() < m.total()) {
                    for (int p = m.current() + 1; p <= m.total(); p++) {
                        int monthsAhead = p - m.current();
                        LocalDate futureDate = item.date().plusMonths(monthsAhead);
                        String futureDesc = installmentDetector.generateNextInstallmentDescription(item.description(), m, p);
                        var futureYm = java.time.YearMonth.from(futureDate);
                        String futureCanonicalSig = futureYm + "|" + item.amount() + "|" + m.cleanMerchant() + "|" + p + "/" + m.total();
                        String futureExactSig = futureDate + "|" + item.amount() + "|" + futureDesc.toLowerCase().trim();

                        if (!existingInstallmentMap.containsKey(futureCanonicalSig) && !existingSignatures.contains(futureExactSig)) {
                            String futureNotesPrefix = (recurringGroupId != null)
                                    ? "RECURRING_EXPENSE:" + recurringGroupId + " (" + p + "/" + m.total() + ") | "
                                    : "";

                            CreditCardInvoice futureInvoice = null;
                            if (targetCard != null && resolvedInvoiceMonth != null) {
                                futureInvoice = getOrCreateInvoiceCached(targetCard, resolvedInvoiceMonth.plusMonths(monthsAhead), invoiceCache);
                            }
                            LocalDate futureSettlement = futureInvoice != null ? futureInvoice.getDueDate() : futureDate;

                            var futureTx = Transaction.create(
                                    userId,
                                    TransactionType.EXPENSE,
                                    item.amount(),
                                    futureDate,
                                    futureSettlement,
                                    futureDesc,
                                    targetAccountId,
                                    null,
                                    categoryId,
                                    origin,
                                    futureNotesPrefix + "Importado via " + fileType + " [Parcela futura " + p + "/" + m.total() + " projetada automaticamente]"
                            );
                            if (futureInvoice != null) {
                                futureTx = futureTx.withInvoice(futureInvoice.getId(), p, m.total(), null);
                            }

                            transactionRepository.save(futureTx);
                            existingSignatures.add(futureExactSig);
                            existingInstallmentMap.put(futureCanonicalSig, futureTx);
                            importedCount++;
                        }
                    }
                }
            }
        }

        // Registra o lote para auditoria (vinculado à conta bancária ou ao cartão de crédito)
        var batch = new ImportBatch(
                batchId,
                userId,
                targetAccountId,
                targetCard != null ? targetCard.getId() : null,
                cleanName,
                fileType,
                importedCount,
                skippedCount,
                "COMPLETED",
                java.time.Instant.now()
        );
        importBatchRepository.save(batch);

        // Calcula o mês de referência predominante
        String referenceMonth = null;
        String referenceMonthDisplay = null;
        if (targetCard != null && invoiceReferenceMonth != null) {
            var ym = java.time.YearMonth.from(invoiceReferenceMonth);
            referenceMonth = ym.toString();
            referenceMonthDisplay = formatYearMonthPtBr(ym);
        } else if (!parsedItems.isEmpty()) {
            var monthCounts = parsedItems.stream()
                    .filter(item -> item.date() != null)
                    .map(item -> java.time.YearMonth.from(item.date()))
                    .collect(java.util.stream.Collectors.groupingBy(ym -> ym, java.util.stream.Collectors.counting()));

            if (!monthCounts.isEmpty()) {
                java.time.YearMonth predominantMonth = monthCounts.entrySet().stream()
                        .max(Map.Entry.<java.time.YearMonth, Long>comparingByValue()
                                .thenComparing(Map.Entry.comparingByKey()))
                        .map(Map.Entry::getKey)
                        .orElse(java.time.YearMonth.now());

                referenceMonth = predominantMonth.toString();
                referenceMonthDisplay = formatYearMonthPtBr(predominantMonth);
            }
        }

        StringBuilder msg = new StringBuilder();
        if (targetCard != null) {
            msg.append(String.format("Fatura do cartão %s importada: %d lançamento(s) alocado(s)", targetCard.getName(), importedCount));
            if (referenceMonthDisplay != null) {
                msg.append(" em ").append(referenceMonthDisplay);
            }
            msg.append(String.format(", %d duplicado(s) ignorado(s).", skippedCount));
        } else if (referenceMonthDisplay != null) {
            msg.append(String.format("Importação concluída: %d novos lançamentos em %s, %d duplicados ignorados.",
                    importedCount, referenceMonthDisplay, skippedCount));
        } else {
            msg.append(String.format("Importação concluída: %d novos lançamentos importados, %d duplicados ignorados.",
                    importedCount, skippedCount));
        }

        if (invoicePaymentsDetected > 0 && targetCard == null) {
            msg.append(String.format(" (%d pagamento(s) de fatura classificado(s) automaticamente para evitar dupla contagem.)", invoicePaymentsDetected));
        }

        return new ImportStatementResult(
                batchId,
                cleanName,
                fileType,
                importedCount,
                skippedCount,
                msg.toString(),
                referenceMonth,
                referenceMonthDisplay
        );
    }

    private CreditCardInvoice getOrCreateInvoiceCached(CreditCard card, LocalDate invoiceMonth, Map<LocalDate, CreditCardInvoice> cache) {
        LocalDate normalized = invoiceMonth.withDayOfMonth(1);
        return cache.computeIfAbsent(normalized, m ->
                invoiceRepository.findByCreditCardIdAndReferenceMonth(card.getId(), m)
                        .orElseGet(() -> {
                            LocalDate closingDate = InvoiceCycleCalculator.resolveClosingDate(m, card.getClosingDay());
                            LocalDate dueDate = InvoiceCycleCalculator.resolveDueDate(m, card.getClosingDay(), card.getDueDay());
                            return invoiceRepository.save(CreditCardInvoice.create(card.getId(), m, closingDate, dueDate));
                        })
        );
    }

    private String formatYearMonthPtBr(java.time.YearMonth ym) {
        String monthName = switch (ym.getMonthValue()) {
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
        return monthName + " de " + ym.getYear();
    }

    private boolean isCardFileName(String name) {
        String lower = name.toLowerCase();
        return lower.contains("fatura")
                || lower.contains("cartao")
                || lower.contains("cartão")
                || lower.contains("card")
                || lower.contains("nubank")
                || lower.contains("credito")
                || lower.contains("crédito")
                || lower.contains("invoice");
    }

    private boolean isInvoicePaymentDescription(String desc) {
        if (desc == null) return false;
        String lower = desc.toLowerCase();
        return lower.contains("pagamento de fatura")
                || lower.contains("pagamento fatura")
                || lower.contains("pagamento recebido")
                || lower.contains("pagamento efetuado")
                || lower.contains("pgto fatura")
                || lower.contains("pagto fatura")
                || lower.contains("pgto cartao")
                || lower.contains("pgto cartão")
                || lower.contains("deb aut fatura")
                || lower.contains("debito automatico fatura")
                || lower.contains("débito automático fatura")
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
