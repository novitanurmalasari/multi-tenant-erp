package io.github.novitanurmalasari.erp.invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.customer.Customer;
import io.github.novitanurmalasari.erp.product.Product;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.springframework.http.HttpStatus;

@Entity
@Table(name = "invoices")
public class Invoice {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    @Id
    private UUID id;

    @Column(length = 30)
    private String number;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InvoiceStatus status;

    @Column(name = "issue_date")
    private LocalDate issueDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "tax_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal taxRate;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal taxAmount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal total;

    @Column(length = 500)
    private String notes;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private List<InvoiceLine> lines = new ArrayList<>();

    protected Invoice() {
        // for JPA
    }

    Invoice(Customer customer, LocalDate dueDate, BigDecimal taxRate, String notes, Instant now) {
        this.id = UUID.randomUUID();
        this.customer = customer;
        this.status = InvoiceStatus.DRAFT;
        this.dueDate = dueDate;
        this.taxRate = taxRate;
        this.notes = notes;
        this.createdAt = now;
        this.updatedAt = now;
        recalculate();
    }

    void addLine(Product product, int quantity, BigDecimal unitPrice) {
        lines.add(new InvoiceLine(this, lines.size() + 1, product, quantity, unitPrice));
        recalculate();
    }

    void issue(String invoiceNumber, LocalDate today, Instant now) {
        requireStatus(InvoiceStatus.DRAFT, "issued");
        this.number = invoiceNumber;
        this.issueDate = today;
        this.status = InvoiceStatus.ISSUED;
        this.updatedAt = now;
    }

    void markPaid(Instant now) {
        requireStatus(InvoiceStatus.ISSUED, "paid");
        this.status = InvoiceStatus.PAID;
        this.paidAt = now;
        this.updatedAt = now;
    }

    void markVoid(Instant now) {
        requireStatus(InvoiceStatus.ISSUED, "voided");
        this.status = InvoiceStatus.VOID;
        this.updatedAt = now;
    }

    void requireDraft(String action) {
        requireStatus(InvoiceStatus.DRAFT, action);
    }

    boolean isOverdue(LocalDate today) {
        return status == InvoiceStatus.ISSUED && dueDate.isBefore(today);
    }

    private void requireStatus(InvoiceStatus expected, String action) {
        if (status != expected) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_INVOICE_STATUS",
                    "A %s invoice cannot be %s".formatted(status.name().toLowerCase(), action));
        }
    }

    private void recalculate() {
        subtotal = lines.stream().map(InvoiceLine::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        taxAmount = subtotal.multiply(taxRate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        total = subtotal.add(taxAmount);
    }

    public UUID getId() {
        return id;
    }

    public String getNumber() {
        return number;
    }

    public Customer getCustomer() {
        return customer;
    }

    public InvoiceStatus getStatus() {
        return status;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<InvoiceLine> getLines() {
        return lines;
    }
}
