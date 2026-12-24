package io.github.novitanurmalasari.erp.invoice;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class InvoiceDtos {

    private InvoiceDtos() {
    }

    public record CreateInvoiceRequest(
            @NotNull UUID customerId,
            @NotNull LocalDate dueDate,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal taxRate,
            @Size(max = 500) String notes,
            @NotEmpty @Size(max = 50) List<@Valid @NotNull LineRequest> lines) {
    }

    /** {@code unitPrice} is optional: without it the product's current price is used. */
    public record LineRequest(
            @NotNull UUID productId,
            @NotNull @Min(1) @Max(100_000) Integer quantity,
            @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal unitPrice) {
    }

    public record CustomerRef(UUID id, String name) {
    }

    public record LineResponse(int lineNo, UUID productId, String description, int quantity, BigDecimal unitPrice,
            BigDecimal lineTotal) {
    }

    public record InvoiceSummary(UUID id, String number, InvoiceStatus status, CustomerRef customer,
            LocalDate issueDate, LocalDate dueDate, BigDecimal total, boolean overdue) {

        static InvoiceSummary from(Invoice invoice, LocalDate today) {
            return new InvoiceSummary(invoice.getId(), invoice.getNumber(), invoice.getStatus(),
                    new CustomerRef(invoice.getCustomer().getId(), invoice.getCustomer().getName()),
                    invoice.getIssueDate(), invoice.getDueDate(), invoice.getTotal(), invoice.isOverdue(today));
        }
    }

    public record InvoiceResponse(UUID id, String number, InvoiceStatus status, CustomerRef customer,
            LocalDate issueDate, LocalDate dueDate, BigDecimal taxRate, BigDecimal subtotal, BigDecimal taxAmount,
            BigDecimal total, String notes, boolean overdue, Instant paidAt, Instant createdAt,
            List<LineResponse> lines) {

        static InvoiceResponse from(Invoice invoice, LocalDate today) {
            List<LineResponse> lines = invoice.getLines().stream()
                    .map(line -> new LineResponse(line.getLineNo(), line.getProduct().getId(), line.getDescription(),
                            line.getQuantity(), line.getUnitPrice(), line.getLineTotal()))
                    .toList();
            return new InvoiceResponse(invoice.getId(), invoice.getNumber(), invoice.getStatus(),
                    new CustomerRef(invoice.getCustomer().getId(), invoice.getCustomer().getName()),
                    invoice.getIssueDate(), invoice.getDueDate(), invoice.getTaxRate(), invoice.getSubtotal(),
                    invoice.getTaxAmount(), invoice.getTotal(), invoice.getNotes(), invoice.isOverdue(today),
                    invoice.getPaidAt(), invoice.getCreatedAt(), lines);
        }
    }
}
