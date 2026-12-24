package io.github.novitanurmalasari.erp.common;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class VersionsTests {

    @Test
    void theSameVersionPasses() {
        assertThatCode(() -> Versions.require(3L, 3)).doesNotThrowAnyException();
    }

    @Test
    void anOutdatedVersionIsAConflict() {
        assertThatThrownBy(() -> Versions.require(2L, 3))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    org.assertj.core.api.Assertions.assertThat(e.code()).isEqualTo("CONCURRENT_UPDATE");
                    org.assertj.core.api.Assertions.assertThat(e.status().value()).isEqualTo(409);
                });
    }

    @Test
    void aMissingVersionIsABadRequest() {
        assertThatThrownBy(() -> Versions.require(null, 0))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.code()).isEqualTo("VERSION_REQUIRED"));
    }
}
