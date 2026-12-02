package com.finance.ai.presentation.financial.card;

import com.finance.ai.application.financial.card.*;
import com.finance.ai.domain.financial.Transaction;
import com.finance.ai.domain.financial.card.CreditCard;
import com.finance.ai.domain.financial.card.CreditCardInvoice;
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
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/credit-cards")
@Tag(name = "Cartões de Crédito", description = "Gestão de cartões, compras parceladas e liquidação de faturas")
@SecurityRequirement(name = "bearerAuth")
public class CreditCardController {

    private final CreateCreditCardUseCase createCreditCardUseCase;
    private final ListCreditCardsUseCase listCreditCardsUseCase;
    private final CreateCreditCardPurchaseUseCase createPurchaseUseCase;
    private final ListInvoicesUseCase listInvoicesUseCase;
    private final PayInvoiceUseCase payInvoiceUseCase;
    private final UpdateCreditCardUseCase updateCreditCardUseCase;
    private final DeleteCreditCardUseCase deleteCreditCardUseCase;

    public CreditCardController(CreateCreditCardUseCase createCreditCardUseCase,
                                ListCreditCardsUseCase listCreditCardsUseCase,
                                CreateCreditCardPurchaseUseCase createPurchaseUseCase,
                                ListInvoicesUseCase listInvoicesUseCase,
                                PayInvoiceUseCase payInvoiceUseCase) {
        this(createCreditCardUseCase, listCreditCardsUseCase, createPurchaseUseCase,
                listInvoicesUseCase, payInvoiceUseCase, null, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public CreditCardController(CreateCreditCardUseCase createCreditCardUseCase,
                                ListCreditCardsUseCase listCreditCardsUseCase,
                                CreateCreditCardPurchaseUseCase createPurchaseUseCase,
                                ListInvoicesUseCase listInvoicesUseCase,
                                PayInvoiceUseCase payInvoiceUseCase,
                                @org.springframework.beans.factory.annotation.Autowired(required = false) UpdateCreditCardUseCase updateCreditCardUseCase,
                                @org.springframework.beans.factory.annotation.Autowired(required = false) DeleteCreditCardUseCase deleteCreditCardUseCase) {
        this.createCreditCardUseCase = createCreditCardUseCase;
        this.listCreditCardsUseCase = listCreditCardsUseCase;
        this.createPurchaseUseCase = createPurchaseUseCase;
        this.listInvoicesUseCase = listInvoicesUseCase;
        this.payInvoiceUseCase = payInvoiceUseCase;
        this.updateCreditCardUseCase = updateCreditCardUseCase;
        this.deleteCreditCardUseCase = deleteCreditCardUseCase;
    }

    @PostMapping
    @Operation(summary = "Cadastra um novo cartão de crédito para o usuário (com saldo opcional já acumulado na fatura aberta)")
    public ResponseEntity<CreditCardResponse> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateCardRequest request) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var card = (request.initialOpenInvoiceAmount() != null && request.initialOpenInvoiceAmount().compareTo(BigDecimal.ZERO) > 0)
                ? createCreditCardUseCase.execute(
                        user.userId(),
                        request.name(),
                        request.creditLimit(),
                        request.closingDay(),
                        request.dueDay(),
                        request.initialOpenInvoiceAmount())
                : createCreditCardUseCase.execute(
                        user.userId(),
                        request.name(),
                        request.creditLimit(),
                        request.closingDay(),
                        request.dueDay());

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(card));
    }

    @GetMapping
    @Operation(summary = "Lista todos os cartões de crédito do usuário autenticado")
    public ResponseEntity<List<CreditCardResponse>> list(@AuthenticationPrincipal AuthenticatedUser user) {
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var cards = listCreditCardsUseCase.execute(user.userId());
        var response = cards.stream().map(this::toResponse).toList();
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualiza nome, limite, dia de fechamento e vencimento de um cartão do usuário")
    public ResponseEntity<CreditCardResponse> update(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateCardRequest request) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        if (updateCreditCardUseCase == null) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();

        var updated = updateCreditCardUseCase.execute(
                user.userId(),
                id,
                request.name(),
                request.creditLimit(),
                request.closingDay(),
                request.dueDay()
        );

        return ResponseEntity.ok(toResponse(updated));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Exclui um cartão de crédito do usuário (preservando o histórico de lançamentos no extrato)")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        if (deleteCreditCardUseCase == null) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();

        deleteCreditCardUseCase.execute(user.userId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/purchases")
    @Operation(summary = "Registra uma compra (à vista ou parcelada) no cartão de crédito")
    public ResponseEntity<CreditCardPurchaseResult> createPurchase(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @Valid @RequestBody CreatePurchaseRequest request) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var result = createPurchaseUseCase.execute(
                user.userId(),
                id,
                request.description(),
                request.totalAmount(),
                request.installments() != null ? request.installments() : 1,
                request.purchaseDate() != null ? request.purchaseDate() : LocalDate.now(),
                request.categoryId(),
                request.notes()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @GetMapping("/{id}/invoices")
    @Operation(summary = "Lista as faturas geradas de um cartão com total consolidado e valor restante")
    public ResponseEntity<List<InvoiceResponse>> listInvoices(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var summaries = listInvoicesUseCase.executeDetailed(user.userId(), id);
        var response = summaries.stream().map(this::toInvoiceResponse).toList();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}/invoices/{invoiceId}/transactions")
    @Operation(summary = "Lista os lançamentos individuais pertencentes a uma fatura específica")
    public ResponseEntity<List<InvoiceTransactionResponse>> listInvoiceTransactions(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @PathVariable UUID invoiceId) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var transactions = listInvoicesUseCase.listInvoiceTransactions(user.userId(), id, invoiceId);
        var response = transactions.stream().map(this::toInvoiceTransactionResponse).toList();
        return ResponseEntity.ok(response);
    }

    @PostMapping("/invoices/{invoiceId}/pay")
    @Operation(summary = "Registra o pagamento da fatura com débito em conta bancária (sem dupla contagem)")
    public ResponseEntity<InvoiceResponse> payInvoice(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID invoiceId,
            @Valid @RequestBody PayInvoiceRequest request) {

        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        var invoice = payInvoiceUseCase.execute(
                user.userId(),
                invoiceId,
                request.accountId(),
                request.paymentAmount(),
                request.paymentDate() != null ? request.paymentDate() : LocalDate.now()
        );

        return ResponseEntity.ok(toInvoiceResponse(invoice));
    }

    private CreditCardResponse toResponse(CreditCard c) {
        return new CreditCardResponse(
                c.getId().toString(),
                c.getName(),
                c.getCreditLimit(),
                c.getClosingDay(),
                c.getDueDay(),
                c.isActive(),
                c.getCreatedAt().toString()
        );
    }

    private InvoiceResponse toInvoiceResponse(ListInvoicesUseCase.InvoiceSummary s) {
        var i = s.invoice();
        return new InvoiceResponse(
                i.getId().toString(),
                i.getCreditCardId().toString(),
                i.getReferenceMonth().toString(),
                i.getClosingDate().toString(),
                i.getDueDate().toString(),
                i.getStatus().name(),
                s.totalAmount(),
                i.getPaidAmount(),
                s.remainingAmount(),
                s.transactionCount(),
                i.getPaidAt() != null ? i.getPaidAt().toString() : null
        );
    }

    private InvoiceResponse toInvoiceResponse(CreditCardInvoice i) {
        BigDecimal paid = i.getPaidAmount() != null ? i.getPaidAmount().setScale(2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        return new InvoiceResponse(
                i.getId().toString(),
                i.getCreditCardId().toString(),
                i.getReferenceMonth().toString(),
                i.getClosingDate().toString(),
                i.getDueDate().toString(),
                i.getStatus().name(),
                paid,
                paid,
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN),
                0,
                i.getPaidAt() != null ? i.getPaidAt().toString() : null
        );
    }

    private InvoiceTransactionResponse toInvoiceTransactionResponse(Transaction t) {
        return new InvoiceTransactionResponse(
                t.getId().toString(),
                t.getDescription(),
                t.getAmount(),
                t.getAccrualDate().toString(),
                t.getSettlementDate() != null ? t.getSettlementDate().toString() : null,
                t.getCategoryId() != null ? t.getCategoryId().toString() : null,
                t.getInstallmentNumber(),
                t.getTotalInstallments(),
                t.getNotes()
        );
    }

    public record CreateCardRequest(
            @NotBlank String name,
            @NotNull @Positive BigDecimal creditLimit,
            @NotNull @Min(1) @Max(31) Integer closingDay,
            @NotNull @Min(1) @Max(31) Integer dueDay,
            @PositiveOrZero BigDecimal initialOpenInvoiceAmount
    ) {
        public CreateCardRequest(String name, BigDecimal creditLimit, Integer closingDay, Integer dueDay) {
            this(name, creditLimit, closingDay, dueDay, null);
        }
    }

    public record UpdateCardRequest(
            @NotBlank String name,
            @NotNull @PositiveOrZero BigDecimal creditLimit,
            @NotNull @Min(1) @Max(31) Integer closingDay,
            @NotNull @Min(1) @Max(31) Integer dueDay
    ) {}

    public record CreatePurchaseRequest(
            @NotBlank String description,
            @NotNull @Positive BigDecimal totalAmount,
            @Min(1) @Max(48) Integer installments,
            LocalDate purchaseDate,
            UUID categoryId,
            String notes
    ) {}

    public record PayInvoiceRequest(
            @NotNull UUID accountId,
            @NotNull @Positive BigDecimal paymentAmount,
            LocalDate paymentDate
    ) {}

    public record CreditCardResponse(
            String id,
            String name,
            BigDecimal creditLimit,
            int closingDay,
            int dueDay,
            boolean active,
            String createdAt
    ) {}

    public record InvoiceResponse(
            String id,
            String creditCardId,
            String referenceMonth,
            String closingDate,
            String dueDate,
            String status,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal remainingAmount,
            int transactionCount,
            String paidAt
    ) {}

    public record InvoiceTransactionResponse(
            String id,
            String description,
            BigDecimal amount,
            String accrualDate,
            String settlementDate,
            String categoryId,
            Integer installmentNumber,
            Integer totalInstallments,
            String notes
    ) {}
}
