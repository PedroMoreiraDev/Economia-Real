package com.finance.ai.presentation.financial;

import com.finance.ai.application.financial.CreateTransactionUseCase;
import com.finance.ai.application.financial.UpdateTransactionUseCase;
import com.finance.ai.application.financial.DeleteTransactionUseCase;
import com.finance.ai.application.financial.FinancialSummaryResult;
import com.finance.ai.application.financial.GetFinancialSummaryUseCase;
import com.finance.ai.application.financial.ListTransactionsUseCase;
import com.finance.ai.application.financial.BatchUpdateTransactionCategoryUseCase;
import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.TransactionDateMode;
import com.finance.ai.domain.financial.TransactionType;
import com.finance.ai.infrastructure.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Transações", description = "Lançamentos financeiros de receitas, despesas e transferências")
@SecurityRequirement(name = "bearerAuth")
public class TransactionController {

    private final CreateTransactionUseCase createTransactionUseCase;
    private final UpdateTransactionUseCase updateTransactionUseCase;
    private final DeleteTransactionUseCase deleteTransactionUseCase;
    private final ListTransactionsUseCase listTransactionsUseCase;
    private final GetFinancialSummaryUseCase getFinancialSummaryUseCase;
    private final BatchUpdateTransactionCategoryUseCase batchUpdateTransactionCategoryUseCase;

    public TransactionController(CreateTransactionUseCase createTransactionUseCase,
                                 UpdateTransactionUseCase updateTransactionUseCase,
                                 DeleteTransactionUseCase deleteTransactionUseCase,
                                 ListTransactionsUseCase listTransactionsUseCase,
                                 GetFinancialSummaryUseCase getFinancialSummaryUseCase,
                                 BatchUpdateTransactionCategoryUseCase batchUpdateTransactionCategoryUseCase) {
        this.createTransactionUseCase = createTransactionUseCase;
        this.updateTransactionUseCase = updateTransactionUseCase;
        this.deleteTransactionUseCase = deleteTransactionUseCase;
        this.listTransactionsUseCase = listTransactionsUseCase;
        this.getFinancialSummaryUseCase = getFinancialSummaryUseCase;
        this.batchUpdateTransactionCategoryUseCase = batchUpdateTransactionCategoryUseCase;
    }

    @PostMapping
    @Operation(summary = "Registra uma nova transação financeira para o usuário")
    public ResponseEntity<TransactionResponse> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateTransactionRequest request) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var transaction = createTransactionUseCase.execute(
                user.userId(),
                request.type(),
                request.amount(),
                request.accrualDate(),
                request.settlementDate(),
                request.description(),
                request.accountId(),
                request.destinationAccountId(),
                request.categoryId(),
                request.notes(),
                request.replicateMonths()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(transaction));
    }

    @GetMapping
    @Operation(summary = "Lista transações do usuário autenticado com filtro opcional por data (gasto ou vencimento da fatura)")
    public ResponseEntity<List<TransactionResponse>> list(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "dateMode", required = false, defaultValue = "ACCRUAL") TransactionDateMode dateMode) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var transactions = (dateMode == TransactionDateMode.SETTLEMENT)
                ? listTransactionsUseCase.execute(user.userId(), startDate, endDate, TransactionDateMode.SETTLEMENT)
                : listTransactionsUseCase.execute(user.userId(), startDate, endDate);
        var progressMap = listTransactionsUseCase.getRecurringProgressMap(user.userId(), transactions);
        var response = transactions.stream().map(t -> toResponse(t, progressMap)).toList();
        return ResponseEntity.ok(response);
    }

    private static final java.util.Set<String> ALLOWED_SORT_FIELDS = java.util.Set.of(
            "accrualDate", "settlementDate", "amount", "createdAt", "type", "status"
    );

    @GetMapping("/paged")
    @Operation(summary = "Lista transações paginadas do usuário autenticado")
    public ResponseEntity<org.springframework.data.domain.Page<TransactionResponse>> listPaged(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "dateMode", required = false, defaultValue = "ACCRUAL") TransactionDateMode dateMode,
            @org.springframework.data.web.PageableDefault(size = 30, sort = "accrualDate", direction = org.springframework.data.domain.Sort.Direction.DESC) org.springframework.data.domain.Pageable pageable) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        int safePage = Math.max(0, pageable.getPageNumber());
        int safeSize = Math.min(Math.max(1, pageable.getPageSize()), 100);
        var validOrders = pageable.getSort().stream()
                .filter(order -> ALLOWED_SORT_FIELDS.contains(order.getProperty()))
                .toList();
        var safeSort = validOrders.isEmpty()
                ? org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "accrualDate")
                : org.springframework.data.domain.Sort.by(validOrders);
        var safePageable = org.springframework.data.domain.PageRequest.of(safePage, safeSize, safeSort);

        var transactionsPage = (dateMode == TransactionDateMode.SETTLEMENT)
                ? listTransactionsUseCase.executePaged(user.userId(), startDate, endDate, TransactionDateMode.SETTLEMENT, safePageable)
                : listTransactionsUseCase.executePaged(user.userId(), startDate, endDate, safePageable);
        var progressMap = listTransactionsUseCase.getRecurringProgressMap(user.userId(), transactionsPage.getContent());
        var responsePage = transactionsPage.map(t -> toResponse(t, progressMap));
        return ResponseEntity.ok(responsePage);
    }

    @GetMapping("/summary")
    @Operation(summary = "Obtém métricas determinísticas consolidadas (receitas, despesas e saldos)")
    public ResponseEntity<FinancialSummaryResult> getSummary(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "dateMode", required = false, defaultValue = "ACCRUAL") TransactionDateMode dateMode) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var summary = (dateMode == TransactionDateMode.SETTLEMENT)
                ? getFinancialSummaryUseCase.execute(user.userId(), startDate, endDate, TransactionDateMode.SETTLEMENT)
                : getFinancialSummaryUseCase.execute(user.userId(), startDate, endDate);
        return ResponseEntity.ok(summary);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualiza os dados de uma movimentação existente do usuário")
    public ResponseEntity<TransactionResponse> update(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTransactionRequest request) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var updated = updateTransactionUseCase.execute(
                user.userId(),
                id,
                request.type(),
                request.amount(),
                request.accrualDate(),
                request.settlementDate(),
                request.description(),
                request.accountId(),
                request.destinationAccountId(),
                request.categoryId(),
                request.notes(),
                request.updateFutureRecurring() != null && request.updateFutureRecurring(),
                request.replicateMonths()
        );

        return ResponseEntity.ok(toResponse(updated));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Exclui uma movimentação financeira do usuário")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean deleteFutureRecurring) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        deleteTransactionUseCase.execute(user.userId(), id, deleteFutureRecurring);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/batch-delete")
    @Operation(summary = "Exclui múltiplas movimentações financeiras do usuário em lote")
    public ResponseEntity<Void> deleteBatch(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @NotNull @Size(min = 1, max = 200, message = "O lote de exclusão deve conter entre 1 e 200 itens.") @RequestBody List<UUID> transactionIds) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        deleteTransactionUseCase.executeBatch(user.userId(), transactionIds);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/batch-category")
    @Operation(summary = "Atualiza a categoria de múltiplas movimentações do usuário em lote")
    public ResponseEntity<BatchCategoryUpdateResponse> updateBatchCategory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody BatchUpdateCategoryRequest request) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        int updatedCount = batchUpdateTransactionCategoryUseCase.execute(user.userId(), request.transactionIds(), request.categoryId());
        return ResponseEntity.ok(new BatchCategoryUpdateResponse(updatedCount, "Categorias atualizadas com sucesso."));
    }

    private TransactionResponse toResponse(Transaction t) {
        return toResponse(t, null);
    }

    private TransactionResponse toResponse(Transaction t, java.util.Map<UUID, ListTransactionsUseCase.RecurringProgress> progressMap) {
        ListTransactionsUseCase.RecurringProgress prog = progressMap != null ? progressMap.get(t.getId()) : null;
        return new TransactionResponse(
                t.getId().toString(),
                t.getType().name(),
                t.getAmount(),
                t.getAccrualDate().toString(),
                t.getSettlementDate() != null ? t.getSettlementDate().toString() : null,
                t.getDescription(),
                t.getAccountId() != null ? t.getAccountId().toString() : null,
                t.getDestinationAccountId() != null ? t.getDestinationAccountId().toString() : null,
                t.getCategoryId() != null ? t.getCategoryId().toString() : null,
                t.getStatus().name(),
                t.getOrigin().name(),
                t.getNotes(),
                t.getCreatedAt().toString(),
                prog != null ? prog.current() : null,
                prog != null ? prog.total() : null,
                prog != null ? prog.remaining() : null
        );
    }

    public record CreateTransactionRequest(
            @NotNull TransactionType type,
            @NotNull @Positive BigDecimal amount,
            @NotNull LocalDate accrualDate,
            LocalDate settlementDate,
            @NotBlank @Size(max = 255, message = "A descrição não pode exceder 255 caracteres.") String description,
            UUID accountId,
            UUID destinationAccountId,
            UUID categoryId,
            @Size(max = 1000, message = "As observações não podem exceder 1000 caracteres.") String notes,
            @Min(value = 1, message = "O período de replicação deve ser no mínimo 1 mês.")
            @Max(value = 60, message = "O período de replicação não pode exceder 60 meses.")
            Integer replicateMonths
    ) {}

    public record UpdateTransactionRequest(
            @NotNull TransactionType type,
            @NotNull @Positive BigDecimal amount,
            @NotNull LocalDate accrualDate,
            LocalDate settlementDate,
            @NotBlank @Size(max = 255, message = "A descrição não pode exceder 255 caracteres.") String description,
            UUID accountId,
            UUID destinationAccountId,
            UUID categoryId,
            @Size(max = 1000, message = "As observações não podem exceder 1000 caracteres.") String notes,
            Boolean updateFutureRecurring,
            @Min(value = 1, message = "O período de replicação deve ser no mínimo 1 mês.")
            @Max(value = 60, message = "O período de replicação não pode exceder 60 meses.")
            Integer replicateMonths
    ) {}

    public record TransactionResponse(
            String id,
            String type,
            BigDecimal amount,
            String accrualDate,
            String settlementDate,
            String description,
            String accountId,
            String destinationAccountId,
            String categoryId,
            String status,
            String origin,
            String notes,
            String createdAt,
            Integer recurringCurrent,
            Integer recurringTotal,
            Integer recurringRemaining
    ) {}

    public record BatchUpdateCategoryRequest(
            @NotNull @Size(min = 1, max = 200, message = "O lote deve conter entre 1 e 200 itens.") List<UUID> transactionIds,
            @NotNull(message = "Categoria de destino é obrigatória.") UUID categoryId
    ) {}

    public record BatchCategoryUpdateResponse(
            int updatedCount,
            String message
    ) {}
}
