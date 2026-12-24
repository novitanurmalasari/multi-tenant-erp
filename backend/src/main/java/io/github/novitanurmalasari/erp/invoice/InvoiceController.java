package io.github.novitanurmalasari.erp.invoice;

import java.net.URI;
import java.util.UUID;

import io.github.novitanurmalasari.erp.common.PageResponse;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.CreateInvoiceRequest;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.InvoiceResponse;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.InvoiceSummary;
import io.github.novitanurmalasari.erp.tenant.Companies;
import io.github.novitanurmalasari.erp.tenant.CurrentTenant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invoices")
@Tag(name = "Invoices")
class InvoiceController {

    private final InvoiceService invoices;
    private final InvoicePdf pdf;
    private final Companies companies;

    InvoiceController(InvoiceService invoices, InvoicePdf pdf, Companies companies) {
        this.invoices = invoices;
        this.pdf = pdf;
        this.companies = companies;
    }

    @GetMapping
    @Operation(summary = "List invoices, newest first, by status and/or number / customer name")
    PageResponse<InvoiceSummary> list(@RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return invoices.list(status, search, page, size);
    }

    @GetMapping("/{id}")
    InvoiceResponse get(@PathVariable UUID id) {
        return invoices.get(id);
    }

    @GetMapping(value = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "The invoice as a PDF document (drafts and voided invoices are marked as such)")
    ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        InvoiceResponse invoice = invoices.get(id);
        byte[] document = pdf.render(invoice, companies.name(CurrentTenant.require()));
        String filename = invoice.number() != null ? invoice.number() + ".pdf"
                : "draft-" + id.toString().substring(0, 8) + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build()
                        .toString())
                // Business data: not to be kept by shared caches or the browser cache.
                .cacheControl(CacheControl.noStore())
                .body(document);
    }

    @PostMapping
    @Operation(summary = "Create a draft invoice")
    ResponseEntity<InvoiceResponse> create(@Valid @RequestBody CreateInvoiceRequest request) {
        InvoiceResponse invoice = invoices.create(request);
        return ResponseEntity.created(URI.create("/api/invoices/" + invoice.id())).body(invoice);
    }

    @PostMapping("/{id}/issue")
    @Operation(summary = "Issue a draft: take the goods out of stock and assign the invoice number")
    InvoiceResponse issue(@PathVariable UUID id) {
        return invoices.issue(id);
    }

    @PostMapping("/{id}/pay")
    @Operation(summary = "Mark an issued invoice as paid")
    InvoiceResponse pay(@PathVariable UUID id) {
        return invoices.markPaid(id);
    }

    @PostMapping("/{id}/void")
    @Operation(summary = "Void an issued, unpaid invoice and put the goods back in stock")
    InvoiceResponse voidInvoice(@PathVariable UUID id) {
        return invoices.markVoid(id);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a draft invoice")
    ResponseEntity<Void> delete(@PathVariable UUID id) {
        invoices.deleteDraft(id);
        return ResponseEntity.noContent().build();
    }
}
