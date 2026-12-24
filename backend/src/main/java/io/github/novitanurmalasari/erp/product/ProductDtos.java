package io.github.novitanurmalasari.erp.product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ProductDtos {

    private ProductDtos() {
    }

    public record CreateProductRequest(
            @NotBlank @Size(max = 50) @Pattern(regexp = "[A-Za-z0-9._-]+", message = "letters, digits, '.', '_' or '-' only") String sku,
            @NotBlank @Size(max = 150) String name,
            @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal unitPrice,
            @NotNull @Min(0) @Max(Product.MAX_STOCK) Integer initialStock) {
    }

    /** version: the version the client loaded; an edit of an outdated copy is refused. */
    public record UpdateProductRequest(
            @NotBlank @Size(max = 150) String name,
            @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal unitPrice,
            @NotNull Long version) {
    }

    public record StockAdjustmentRequest(
            @NotNull @Min(-Product.MAX_STOCK) @Max(Product.MAX_STOCK) Integer change,
            @Size(max = 200) String reason) {
    }

    public record ProductResponse(UUID id, String sku, String name, BigDecimal unitPrice, int stockQuantity,
            long version, Instant updatedAt) {

        public static ProductResponse from(Product product) {
            return new ProductResponse(product.getId(), product.getSku(), product.getName(), product.getUnitPrice(),
                    product.getStockQuantity(), product.getVersion(), product.getUpdatedAt());
        }
    }
}
