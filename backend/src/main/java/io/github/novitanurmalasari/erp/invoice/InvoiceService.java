package io.github.novitanurmalasari.erp.invoice;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.github.novitanurmalasari.erp.audit.AuditAction;
import io.github.novitanurmalasari.erp.audit.AuditLog;
import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.common.PageResponse;
import io.github.novitanurmalasari.erp.customer.Customer;
import io.github.novitanurmalasari.erp.customer.CustomerService;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.CreateInvoiceRequest;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.InvoiceResponse;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.InvoiceSummary;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.LineRequest;
import io.github.novitanurmalasari.erp.product.Product;
import io.github.novitanurmalasari.erp.product.ProductRepository;
import io.github.novitanurmalasari.erp.tenant.CurrentTenant;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class InvoiceService {

    private final InvoiceRepository invoices;
    private final ProductRepository products;
    private final CustomerService customers;
    private final InvoiceNumberGenerator numbers;
    private final AuditLog audit;
    private final MeterRegistry metrics;
    private final Clock clock;

    InvoiceService(InvoiceRepository invoices, ProductRepository products, CustomerService customers,
            InvoiceNumberGenerator numbers, AuditLog audit, MeterRegistry metrics, Clock clock) {
        this.audit = audit;
        this.metrics = metrics;
        this.invoices = invoices;
        this.products = products;
        this.customers = customers;
        this.numbers = numbers;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceSummary> list(InvoiceStatus status, String search, int page, int size) {
        LocalDate today = today();
        return PageResponse.of(invoices.search(status, search == null ? "" : search.strip(),
                        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))),
                invoice -> InvoiceSummary.from(invoice, today));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse get(UUID id) {
        return InvoiceResponse.from(findWithLines(id), today());
    }

    @Transactional
    public InvoiceResponse create(CreateInvoiceRequest request) {
        Customer customer = customers.find(request.customerId());
        Map<UUID, Product> productsById = products.findAllById(
                        request.lines().stream().map(LineRequest::productId).distinct().toList())
                .stream().collect(Collectors.toMap(Product::getId, Function.identity()));

        Invoice invoice = new Invoice(customer, request.dueDate(), request.taxRate(),
                request.notes() == null || request.notes().isBlank() ? null : request.notes().strip(),
                clock.instant());
        for (LineRequest line : request.lines()) {
            Product product = productsById.get(line.productId());
            if (product == null) {
                throw BusinessException.notFound("product", line.productId());
            }
            invoice.addLine(product, line.quantity(),
                    line.unitPrice() != null ? line.unitPrice() : product.getUnitPrice());
        }
        return InvoiceResponse.from(invoices.save(invoice), today());
    }

    /** Takes the goods out of stock and gives the invoice its number, all or nothing. */
    @Transactional
    public InvoiceResponse issue(UUID id) {
        Timer.Sample timing = Timer.start(metrics);
        try {
            Invoice invoice = lockForChange(id);
            invoice.requireDraft("issued");
            Instant now = clock.instant();
            changeStock(invoice, -1, now);
            LocalDate today = today();
            invoice.issue(numbers.next(today.getYear()), today, now);
            countAfterCommit("issued");
            return InvoiceResponse.from(invoice, today);
        } finally {
            // Includes the time spent waiting for row locks held by parallel issues.
            timing.stop(metrics.timer("erp.invoice.issue"));
        }
    }

    @Transactional
    public InvoiceResponse markPaid(UUID id) {
        Invoice invoice = lockForChange(id);
        invoice.markPaid(clock.instant());
        countAfterCommit("paid");
        return InvoiceResponse.from(invoice, today());
    }

    /** Cancels an issued, unpaid invoice and puts the goods back in stock. */
    @Transactional
    public InvoiceResponse markVoid(UUID id) {
        Invoice invoice = lockForChange(id);
        Instant now = clock.instant();
        invoice.markVoid(now);
        changeStock(invoice, +1, now);
        countAfterCommit("voided");
        audit.record(AuditAction.INVOICE_VOIDED, CurrentTenant.require(),
                "%s, %s".formatted(invoice.getNumber(), invoice.getTotal().toPlainString()));
        return InvoiceResponse.from(invoice, today());
    }

    @Transactional
    public void deleteDraft(UUID id) {
        Invoice invoice = lockForChange(id);
        invoice.requireDraft("deleted");
        invoices.delete(invoice);
    }

    /** Counts business events for the metrics, only once the change is really saved. */
    private void countAfterCommit(String event) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                metrics.counter("erp.invoices", "event", event).increment();
            }
        });
    }

    /** direction -1 takes the invoiced quantities out of stock, +1 puts them back. */
    private void changeStock(Invoice invoice, int direction, Instant now) {
        Map<UUID, Integer> quantities = new TreeMap<>();
        invoice.getLines().forEach(line -> quantities.merge(line.getProduct().getId(), line.getQuantity(), Integer::sum));
        for (Product product : products.lockAll(quantities.keySet())) {
            product.adjustStock(direction * quantities.get(product.getId()), now);
        }
    }

    /** Locks the invoice row, then loads it with its lines (the same, now current, instance). */
    private Invoice lockForChange(UUID id) {
        invoices.lockById(id).orElseThrow(() -> BusinessException.notFound("invoice", id));
        return findWithLines(id);
    }

    private Invoice findWithLines(UUID id) {
        return invoices.findWithLinesById(id).orElseThrow(() -> BusinessException.notFound("invoice", id));
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
