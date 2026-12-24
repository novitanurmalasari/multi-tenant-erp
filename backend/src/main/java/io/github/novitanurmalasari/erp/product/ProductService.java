package io.github.novitanurmalasari.erp.product;

import java.time.Clock;
import java.util.UUID;

import io.github.novitanurmalasari.erp.audit.AuditAction;
import io.github.novitanurmalasari.erp.audit.AuditLog;
import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.common.PageResponse;
import io.github.novitanurmalasari.erp.common.Versions;
import io.github.novitanurmalasari.erp.product.ProductDtos.CreateProductRequest;
import io.github.novitanurmalasari.erp.product.ProductDtos.ProductResponse;
import io.github.novitanurmalasari.erp.product.ProductDtos.UpdateProductRequest;
import io.github.novitanurmalasari.erp.tenant.CurrentTenant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository products;
    private final AuditLog audit;
    private final Clock clock;

    ProductService(ProductRepository products, AuditLog audit, Clock clock) {
        this.products = products;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(String search, int page, int size) {
        return PageResponse.of(products.search(search == null ? "" : search.strip(),
                PageRequest.of(page, size, Sort.by("name"))), ProductResponse::from);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(UUID id) {
        return ProductResponse.from(find(id));
    }

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        String sku = request.sku().strip().toUpperCase();
        if (products.existsBySkuIgnoreCase(sku)) {
            throw new BusinessException(HttpStatus.CONFLICT, "SKU_TAKEN", "SKU %s already exists".formatted(sku));
        }
        Product product = new Product(sku, request.name().strip(), request.unitPrice(), request.initialStock(),
                clock.instant());
        try {
            // Flushed here, so a parallel request with the same SKU hits the unique constraint now
            // and gets a clear 409, instead of an error at commit time.
            return ProductResponse.from(products.saveAndFlush(product));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(HttpStatus.CONFLICT, "SKU_TAKEN", "SKU %s already exists".formatted(sku));
        }
    }

    @Transactional
    public ProductResponse update(UUID id, UpdateProductRequest request) {
        Product product = find(id);
        Versions.require(request.version(), product.getVersion());
        if (product.getUnitPrice().compareTo(request.unitPrice()) != 0) {
            audit.record(AuditAction.PRODUCT_PRICE_CHANGED, CurrentTenant.require(),
                    "%s: %s -> %s".formatted(product.getSku(), product.getUnitPrice().toPlainString(),
                            request.unitPrice().toPlainString()));
        }
        product.update(request.name().strip(), request.unitPrice(), clock.instant());
        return ProductResponse.from(product);
    }

    @Transactional
    public ProductResponse adjustStock(UUID id, int change, String reason) {
        Product product = products.lockAll(java.util.List.of(id)).stream().findFirst()
                .orElseThrow(() -> BusinessException.notFound("product", id));
        product.adjustStock(change, clock.instant());
        audit.record(AuditAction.STOCK_ADJUSTED, CurrentTenant.require(), "%s: %+d%s".formatted(product.getSku(),
                change, reason == null || reason.isBlank() ? "" : " (" + reason.strip() + ")"));
        return ProductResponse.from(product);
    }

    private Product find(UUID id) {
        return products.findById(id).orElseThrow(() -> BusinessException.notFound("product", id));
    }
}
