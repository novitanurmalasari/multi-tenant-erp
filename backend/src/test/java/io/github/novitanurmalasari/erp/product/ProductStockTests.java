package io.github.novitanurmalasari.erp.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;

import io.github.novitanurmalasari.erp.common.BusinessException;
import org.junit.jupiter.api.Test;

class ProductStockTests {

    private static final Instant NOW = Instant.parse("2026-03-10T08:00:00Z");

    @Test
    void stockGoesUpAndDown() {
        Product product = product(10);
        product.adjustStock(5, NOW);
        product.adjustStock(-15, NOW);
        assertThat(product.getStockQuantity()).isZero();
    }

    @Test
    void neverBelowZeroAndUnchangedWhenRefused() {
        Product product = product(2);
        assertThatThrownBy(() -> product.adjustStock(-3, NOW)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getMessage()).contains("2 available, 3 needed"));
        assertThat(product.getStockQuantity()).isEqualTo(2);
    }

    @Test
    void cannotOverflowTheIntRange() {
        Product product = product(Product.MAX_STOCK - 1);
        assertThatThrownBy(() -> product.adjustStock(Integer.MAX_VALUE, NOW))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.code()).isEqualTo("STOCK_LIMIT"));
        assertThatThrownBy(() -> product.adjustStock(Integer.MIN_VALUE, NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.code()).isEqualTo("INSUFFICIENT_STOCK"));
        assertThat(product.getStockQuantity()).isEqualTo(Product.MAX_STOCK - 1);
    }

    private static Product product(int stock) {
        return new Product("SKU-1", "Thing", new BigDecimal("1000.00"), stock, NOW);
    }
}
