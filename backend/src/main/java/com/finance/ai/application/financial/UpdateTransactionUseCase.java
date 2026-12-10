package com.finance.ai.application.financial;

import com.finance.ai.domain.financial.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Caso de uso para edição de uma transação existente do usuário.
 * Garante estritamente o isolamento de dados do usuário (anti-IDOR) e a integridade de contas.
 */
@Service
public class UpdateTransactionUseCase {

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final com.finance.ai.domain.financial.importer.InstallmentDetector installmentDetector =
            new com.finance.ai.domain.financial.importer.InstallmentDetector();

    public UpdateTransactionUseCase(TransactionRepository transactionRepository,
                                  AccountRepository accountRepository) {
        this(transactionRepository, accountRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public UpdateTransactionUseCase(TransactionRepository transactionRepository,
                                  AccountRepository accountRepository,
                                  @org.springframework.beans.factory.annotation.Autowired(required = false) CategoryRepository categoryRepository) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional
    public Transaction execute(UUID userId, UUID transactionId, TransactionType type, BigDecimal amount,
                               LocalDate accrualDate, LocalDate settlementDate,
                               String description, UUID accountId, UUID destinationAccountId,
                               UUID categoryId, String notes) {
        return execute(userId, transactionId, type, amount, accrualDate, settlementDate,
                description, accountId, destinationAccountId, categoryId, notes, true);
    }

    @Transactional
    public Transaction execute(UUID userId, UUID transactionId, TransactionType type, BigDecimal amount,
                               LocalDate accrualDate, LocalDate settlementDate,
                               String description, UUID accountId, UUID destinationAccountId,
                               UUID categoryId, String notes, Boolean updateFutureRecurring) {
        return execute(userId, transactionId, type, amount, accrualDate, settlementDate,
                description, accountId, destinationAccountId, categoryId, notes, updateFutureRecurring, null);
    }

    @Transactional
    public Transaction execute(UUID userId, UUID transactionId, TransactionType type, BigDecimal amount,
                               LocalDate accrualDate, LocalDate settlementDate,
                               String description, UUID accountId, UUID destinationAccountId,
                               UUID categoryId, String notes, Boolean updateFutureRecurring,
                               Integer replicateMonths) {

        var existing = transactionRepository.findByIdAndUserId(transactionId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Transação não encontrada ou não pertence ao usuário."));

        if (accountId != null) {
            accountRepository.findByIdAndUserId(accountId, userId)
                    .orElseThrow(() -> new IllegalArgumentException("Conta de origem não encontrada ou não pertence ao usuário."));
        }

        if (destinationAccountId != null) {
            accountRepository.findByIdAndUserId(destinationAccountId, userId)
                    .orElseThrow(() -> new IllegalArgumentException("Conta de destino não encontrada ou não pertence ao usuário."));
        }
        UUID effectiveDestinationAccountId = (type == TransactionType.TRANSFER) ? destinationAccountId : null;

        // Prevenção contra IDOR: validação de pertencimento da categoria ao usuário
        if (categoryId != null && categoryRepository != null) {
            categoryRepository.findByIdAndUserId(categoryId, userId)
                    .orElseThrow(() -> new IllegalArgumentException("Categoria informada não existe ou não pertence ao usuário."));
        }

        String existingPrefix = extractRecurringPrefix(existing.getNotes());
        String cleanUserNote = extractManualUserNote(notes, existingPrefix);
        String userNotePart = !cleanUserNote.isBlank() ? " | " + cleanUserNote : "";
        String finalNotes = notes;
        if (existingPrefix != null) {
            String typeLabel = resolveRecurringTypeLabel(existingPrefix, type);
            String existingCounter = extractRecurringCounter(existing.getNotes());
            finalNotes = existingPrefix + existingCounter + " | " + typeLabel + description.trim() + userNotePart;
        }

        var updated = existing.withUpdates(
                type,
                amount,
                accrualDate,
                settlementDate,
                description,
                accountId,
                effectiveDestinationAccountId,
                categoryId,
                finalNotes
        );

        var saved = transactionRepository.save(updated);

        // Se for uma movimentação recorrente e o usuário optou por atualizar os meses futuros
        if (Boolean.TRUE.equals(updateFutureRecurring) && existingPrefix != null) {
            String prefix = existingPrefix;
            var linked = transactionRepository.findAllByUserIdAndNotesStartingWith(userId, prefix);
            int newDay = accrualDate.getDayOfMonth();
            Integer newSettlementDay = settlementDate != null ? settlementDate.getDayOfMonth() : null;
            Long settlementMonthOffset = settlementDate != null
                    ? java.time.temporal.ChronoUnit.MONTHS.between(
                            java.time.YearMonth.from(accrualDate),
                            java.time.YearMonth.from(settlementDate))
                    : null;
            String typeLabel = resolveRecurringTypeLabel(prefix, type);
            var currentInstallmentMatch = installmentDetector.detect(description.trim());

            if (replicateMonths != null && replicateMonths > 0) {
                int monthsToProject = Math.min(replicateMonths, 60);
                java.time.YearMonth currentYm = java.time.YearMonth.from(accrualDate);

                // Conta quantas ocorrências passadas (anteriores ao mês editado) existem no grupo
                int pastCount = 0;
                java.util.Map<java.time.YearMonth, Transaction> existingByYearMonth = new java.util.HashMap<>();
                for (Transaction linkedTx : linked) {
                    if (linkedTx.getId().equals(saved.getId())) {
                        continue;
                    }
                    java.time.YearMonth txYm = java.time.YearMonth.from(linkedTx.getAccrualDate());
                    if (txYm.isBefore(currentYm)) {
                        pastCount++;
                    } else if (!txYm.equals(currentYm)) {
                        existingByYearMonth.putIfAbsent(txYm, linkedTx);
                    }
                }

                int totalSeries = pastCount + monthsToProject;
                java.util.Set<java.time.YearMonth> targetYearMonths = new java.util.HashSet<>();
                targetYearMonths.add(currentYm);

                // Atualiza as notas do lançamento atual (i = 0) com a contagem coerente, SEM nunca criar duplicata
                String currentCounter = totalSeries > 1 ? " (" + (pastCount + 1) + "/" + totalSeries + ")" : "";
                String currentNotes = prefix + currentCounter + " | " + typeLabel + description.trim() + userNotePart;
                if (!currentNotes.equals(saved.getNotes())) {
                    saved = transactionRepository.save(saved.withUpdates(
                            type,
                            amount,
                            accrualDate,
                            settlementDate,
                            description.trim(),
                            accountId,
                            effectiveDestinationAccountId,
                            categoryId,
                            currentNotes
                    ));
                }

                for (int i = 1; i < monthsToProject; i++) {
                    LocalDate monthDate = accrualDate.plusMonths(i);
                    java.time.YearMonth ym = java.time.YearMonth.from(monthDate);
                    targetYearMonths.add(ym);

                    int maxDays = monthDate.lengthOfMonth();
                    int targetDay = Math.min(newDay, maxDays);
                    LocalDate futureAccrual = monthDate.withDayOfMonth(targetDay);

                    LocalDate futureSettlement = null;
                    if (settlementDate != null) {
                        LocalDate targetSettlementMonth = settlementDate.plusMonths(i);
                        int maxSettlementDays = targetSettlementMonth.lengthOfMonth();
                        int sDay = newSettlementDay != null ? newSettlementDay : targetDay;
                        futureSettlement = targetSettlementMonth.withDayOfMonth(Math.min(sDay, maxSettlementDays));
                    }

                    String futureDescription = resolveFutureInstallmentDescription(description.trim(), currentInstallmentMatch, i);
                    String counter = totalSeries > 1 ? " (" + (pastCount + i + 1) + "/" + totalSeries + ")" : "";
                    String futureNotes = prefix + counter + " | " + typeLabel + futureDescription + userNotePart;

                    Transaction linkedTx = existingByYearMonth.get(ym);
                    if (linkedTx != null) {
                        var updatedFuture = linkedTx.withUpdates(
                                type,
                                amount,
                                futureAccrual,
                                futureSettlement,
                                futureDescription,
                                accountId,
                                effectiveDestinationAccountId,
                                categoryId,
                                futureNotes
                        );
                        transactionRepository.save(updatedFuture);
                    } else {
                        var newTx = Transaction.create(
                                userId,
                                type,
                                amount,
                                futureAccrual,
                                futureSettlement,
                                futureDescription,
                                accountId,
                                effectiveDestinationAccountId,
                                categoryId,
                                futureNotes
                        );
                        transactionRepository.save(newTx);
                    }
                }

                // Remove transações futuras vinculadas que ultrapassem o novo limite projetado
                for (Transaction linkedTx : linked) {
                    if (linkedTx.getId().equals(saved.getId())) {
                        continue;
                    }
                    java.time.YearMonth ym = java.time.YearMonth.from(linkedTx.getAccrualDate());
                    if (ym.isAfter(currentYm) && !targetYearMonths.contains(ym)) {
                        transactionRepository.deleteByIdAndUserId(linkedTx.getId(), userId);
                    }
                }
            } else {
                for (Transaction linkedTx : linked) {
                    // Sincroniza apenas as transações futuras (ou da mesma data se outro id)
                    if (!linkedTx.getId().equals(existing.getId()) && !linkedTx.getAccrualDate().isBefore(existing.getAccrualDate())) {
                        LocalDate currentAccrual = linkedTx.getAccrualDate();
                        int maxDays = currentAccrual.lengthOfMonth();
                        LocalDate futureAccrual = currentAccrual.withDayOfMonth(Math.min(newDay, maxDays));

                        LocalDate futureSettlement = null;
                        if (settlementDate != null && settlementMonthOffset != null) {
                            LocalDate targetSettlementMonth = futureAccrual.plusMonths(settlementMonthOffset);
                            int maxSettlementDays = targetSettlementMonth.lengthOfMonth();
                            int sDay = newSettlementDay != null ? newSettlementDay : newDay;
                            futureSettlement = targetSettlementMonth.withDayOfMonth(Math.min(sDay, maxSettlementDays));
                        } else if (linkedTx.getSettlementDate() != null) {
                            int maxSettlementDays = linkedTx.getSettlementDate().lengthOfMonth();
                            futureSettlement = linkedTx.getSettlementDate().withDayOfMonth(Math.min(newDay, maxSettlementDays));
                        }

                        int monthDelta = (int) Math.max(0, java.time.temporal.ChronoUnit.MONTHS.between(
                                java.time.YearMonth.from(accrualDate),
                                java.time.YearMonth.from(futureAccrual)));
                        String futureDescription = resolveFutureInstallmentDescription(description.trim(), currentInstallmentMatch, monthDelta);

                        // Preserva a chave e contador da recorrência nas notas
                        String futureCounter = extractRecurringCounter(linkedTx.getNotes());
                        String futureNotes = prefix + futureCounter + " | " + typeLabel + futureDescription + userNotePart;

                        var updatedFuture = linkedTx.withUpdates(
                                type,
                                amount,
                                futureAccrual,
                                futureSettlement,
                                futureDescription,
                                accountId,
                                effectiveDestinationAccountId,
                                categoryId,
                                futureNotes
                        );
                        transactionRepository.save(updatedFuture);
                    }
                }
            }
        }

        return saved;
    }

    private String resolveFutureInstallmentDescription(
            String baseDescription,
            java.util.Optional<com.finance.ai.domain.financial.importer.InstallmentDetector.InstallmentMatch> matchOpt,
            int monthsAhead) {
        if (matchOpt.isEmpty() || monthsAhead <= 0) {
            return baseDescription;
        }
        var m = matchOpt.get();
        int targetInstallment = m.current() + monthsAhead;
        if (targetInstallment <= m.total()) {
            return installmentDetector.generateNextInstallmentDescription(baseDescription, m, targetInstallment);
        }
        return baseDescription;
    }

    private static String resolveRecurringTypeLabel(String prefix, TransactionType type) {
        if (prefix.startsWith("RECURRING_BILL:")) {
            return "Lançamento do custo fixo: ";
        }
        if (prefix.startsWith("RECURRING_EXPENSE:") || type == TransactionType.EXPENSE) {
            return "Despesa recorrente: ";
        }
        return "Entrada recorrente: ";
    }

    private static String extractRecurringCounter(String notes) {
        if (notes == null) {
            return "";
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\(\\d+/\\d+\\)").matcher(notes);
        return m.find() ? " " + m.group() : "";
    }

    private static String extractManualUserNote(String rawNotes, String existingPrefix) {
        if (rawNotes == null || rawNotes.isBlank()) {
            return "";
        }
        String trimmed = rawNotes.trim();
        if (existingPrefix != null && trimmed.contains(existingPrefix)) {
            int lastPipe = trimmed.lastIndexOf('|');
            if (lastPipe >= 0 && lastPipe < trimmed.length() - 1) {
                String candidate = trimmed.substring(lastPipe + 1).trim();
                if (!isSyntheticRecurringLabel(candidate)) {
                    return candidate;
                }
            }
            return "";
        }
        if (isSyntheticRecurringLabel(trimmed)) {
            return "";
        }
        return trimmed;
    }

    private static boolean isSyntheticRecurringLabel(String text) {
        if (text == null || text.isBlank()) return true;
        String lower = text.trim().toLowerCase();
        return lower.equals("custo fixo programado")
                || lower.startsWith("lançamento do custo fixo:")
                || lower.startsWith("despesa recorrente:")
                || lower.startsWith("entrada recorrente:");
    }

    public static String extractRecurringPrefix(String notes) {
        if (notes == null) {
            return null;
        }
        int idx = notes.indexOf("RECURRING_INCOME:");
        if (idx < 0) {
            idx = notes.indexOf("RECURRING_EXPENSE:");
        }
        if (idx < 0) {
            idx = notes.indexOf("RECURRING_BILL:");
        }
        if (idx < 0) {
            return null;
        }
        String sub = notes.substring(idx);
        int spaceIdx = sub.indexOf(' ');
        int pipeIdx = sub.indexOf('|');
        int endIdx = sub.length();
        if (spaceIdx > 0 && spaceIdx < endIdx) endIdx = spaceIdx;
        if (pipeIdx > 0 && pipeIdx < endIdx) endIdx = pipeIdx;
        return sub.substring(0, endIdx).trim();
    }
}
