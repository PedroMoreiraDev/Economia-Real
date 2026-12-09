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

        if (type == TransactionType.TRANSFER && destinationAccountId != null) {
            accountRepository.findByIdAndUserId(destinationAccountId, userId)
                    .orElseThrow(() -> new IllegalArgumentException("Conta de destino não encontrada ou não pertence ao usuário."));
        }

        // Prevenção contra IDOR: validação de pertencimento da categoria ao usuário
        if (categoryId != null && categoryRepository != null) {
            categoryRepository.findByIdAndUserId(categoryId, userId)
                    .orElseThrow(() -> new IllegalArgumentException("Categoria informada não existe ou não pertence ao usuário."));
        }

        String existingPrefix = extractRecurringPrefix(existing.getNotes());
        String userNotePart = (notes != null && !notes.isBlank() && (existingPrefix == null || !notes.contains(existingPrefix)))
                ? " | " + notes.trim()
                : "";
        String finalNotes = notes;
        if (existingPrefix != null) {
            if (notes == null || notes.isBlank() || !notes.contains(existingPrefix)) {
                String typeLabel = resolveRecurringTypeLabel(existingPrefix, type);
                String existingCounter = extractRecurringCounter(existing.getNotes());
                finalNotes = existingPrefix + existingCounter + " | " + typeLabel + description.trim() + userNotePart;
            }
        }

        var updated = existing.withUpdates(
                type,
                amount,
                accrualDate,
                settlementDate,
                description,
                accountId,
                destinationAccountId,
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
            String typeLabel = resolveRecurringTypeLabel(prefix, type);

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
                            destinationAccountId,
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
                        int maxSettlementDays = monthDate.lengthOfMonth();
                        int sDay = newSettlementDay != null ? newSettlementDay : targetDay;
                        futureSettlement = monthDate.withDayOfMonth(Math.min(sDay, maxSettlementDays));
                    }

                    String counter = totalSeries > 1 ? " (" + (pastCount + i + 1) + "/" + totalSeries + ")" : "";
                    String futureNotes = prefix + counter + " | " + typeLabel + description.trim() + userNotePart;

                    Transaction linkedTx = existingByYearMonth.get(ym);
                    if (linkedTx != null) {
                        var updatedFuture = linkedTx.withUpdates(
                                type,
                                amount,
                                futureAccrual,
                                futureSettlement,
                                description.trim(),
                                accountId,
                                destinationAccountId,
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
                                description.trim(),
                                accountId,
                                destinationAccountId,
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
                        if (linkedTx.getSettlementDate() != null) {
                            int maxSettlementDays = linkedTx.getSettlementDate().lengthOfMonth();
                            int sDay = newSettlementDay != null ? newSettlementDay : newDay;
                            futureSettlement = linkedTx.getSettlementDate().withDayOfMonth(Math.min(sDay, maxSettlementDays));
                        }

                        // Preserva a chave e contador da recorrência nas notas
                        String futureCounter = extractRecurringCounter(linkedTx.getNotes());
                        String futureNotes = prefix + futureCounter + " | " + typeLabel + description.trim() + userNotePart;

                        var updatedFuture = linkedTx.withUpdates(
                                type,
                                amount,
                                futureAccrual,
                                futureSettlement,
                                description.trim(),
                                accountId,
                                destinationAccountId,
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
