package io.github.novitanurmalasari.erp.product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.novitanurmalasari.erp.common.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.springframework.http.HttpStatus;

@Entity
@Table(name = "products")
public class Product {

    /** Upper bound for stock and for one adjustment, far below the int range, so sums cannot overflow. */
    public static final int MAX_STOCK = 100_000_000;

    @Id
    private UUID id;

    @Column(nullable = false, length = 50)
    private String sku;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "stock_quantity", nullable = false)
    private int stockQuantity;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Product() {
        // for JPA
    }

    public Product(String sku, String name, BigDecimal unitPrice, int stockQuantity, Instant now) {
        this.id = UUID.randomUUID();
        this.sku = sku;
        this.name = name;
        this.unitPrice = unitPrice;
        this.stockQuantity = stockQuantity;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String name, BigDecimal unitPrice, Instant now) {
        this.name = name;
        this.unitPrice = unitPrice;
        this.updatedAt = now;
    }

    /** Positive to receive goods, negative to take them out. */
    public void adjustStock(int change, Instant now) {
        long next = (long) stockQuantity + change;
        if (next < 0) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_STOCK",
                    "Not enough stock for %s: %d available, %d needed".formatted(sku, stockQuantity, -change));
        }
        if (next > MAX_STOCK) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "STOCK_LIMIT",
                    "Stock for %s cannot exceed %d".formatted(sku, MAX_STOCK));
        }
        stockQuantity = (int) next;
        updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getSku() {
        return sku;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public int getStockQuantity() {
        return stockQuantity;
    }

    public long getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
