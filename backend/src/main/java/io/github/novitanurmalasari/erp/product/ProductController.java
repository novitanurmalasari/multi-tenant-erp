package io.github.novitanurmalasari.erp.product;

import java.net.URI;
import java.util.UUID;

import io.github.novitanurmalasari.erp.common.PageResponse;
import io.github.novitanurmalasari.erp.product.ProductDtos.CreateProductRequest;
import io.github.novitanurmalasari.erp.product.ProductDtos.ProductResponse;
import io.github.novitanurmalasari.erp.product.ProductDtos.StockAdjustmentRequest;
import io.github.novitanurmalasari.erp.product.ProductDtos.UpdateProductRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
@Tag(name = "Products")
class ProductController {

    private final ProductService products;

    ProductController(ProductService products) {
        this.products = products;
    }

    @GetMapping
    @Operation(summary = "List products, optionally searching by name or SKU")
    PageResponse<ProductResponse> list(@RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return products.list(search, page, size);
    }

    @GetMapping("/{id}")
    ProductResponse get(@PathVariable UUID id) {
        return products.get(id);
    }

    @PostMapping
    @Operation(summary = "Create a product")
    ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProductRequest request) {
        ProductResponse product = products.create(request);
        return ResponseEntity.created(URI.create("/api/products/" + product.id())).body(product);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change name and price")
    ProductResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateProductRequest request) {
        return products.update(id, request);
    }

    @PostMapping("/{id}/stock-adjustments")
    @Operation(summary = "Receive goods (positive change) or write stock off (negative change)")
    ProductResponse adjustStock(@PathVariable UUID id, @Valid @RequestBody StockAdjustmentRequest request) {
        return products.adjustStock(id, request.change(), request.reason());
    }
}
