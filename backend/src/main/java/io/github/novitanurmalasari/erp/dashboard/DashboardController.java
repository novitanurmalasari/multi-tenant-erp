package io.github.novitanurmalasari.erp.dashboard;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import io.github.novitanurmalasari.erp.customer.CustomerRepository;
import io.github.novitanurmalasari.erp.invoice.InvoiceRepository;
import io.github.novitanurmalasari.erp.invoice.InvoiceStatus;
import io.github.novitanurmalasari.erp.product.ProductDtos.ProductResponse;
import io.github.novitanurmalasari.erp.product.ProductRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Dashboard")
class DashboardController {

    static final int LOW_STOCK_THRESHOLD = 5;

    private final ProductRepository products;
    private final CustomerRepository customers;
    private final InvoiceRepository invoices;
    private final Clock clock;

    DashboardController(ProductRepository products, CustomerRepository customers, InvoiceRepository invoices,
            Clock clock) {
        this.products = products;
        this.customers = customers;
        this.invoices = invoices;
        this.clock = clock;
    }

    record StatusSummary(long count, BigDecimal amount) {
    }

    record Dashboard(long products, long customers, Map<InvoiceStatus, StatusSummary> invoices,
            long overdueInvoices, BigDecimal paidThisMonth, List<ProductResponse> lowStock) {
    }

    @GetMapping
    @Operation(summary = "Key figures for the signed-in company")
    @Transactional(readOnly = true)
    Dashboard get() {
        Map<InvoiceStatus, StatusSummary> byStatus = new EnumMap<>(InvoiceStatus.class);
        for (InvoiceStatus status : InvoiceStatus.values()) {
            byStatus.put(status, new StatusSummary(0, BigDecimal.ZERO));
        }
        invoices.totalsByStatus().forEach(total ->
                byStatus.put(total.getStatus(), new StatusSummary(total.getCount(), total.getAmount())));

        LocalDate today = LocalDate.now(clock);
        return new Dashboard(
                products.count(),
                customers.count(),
                byStatus,
                invoices.countOverdue(today),
                invoices.paidSince(today.withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC)),
                products.lowStock(LOW_STOCK_THRESHOLD, PageRequest.of(0, 5)).stream()
                        .map(ProductResponse::from).toList());
    }
}
