package io.github.novitanurmalasari.erp.common;

import org.springframework.http.HttpStatus;

/**
 * Optimistic locking for edits made in a form: the client sends back the version it loaded,
 * and an edit based on an outdated copy is refused instead of silently overwriting someone
 * else's newer change ("lost update"). The entity's @Version also guards against two
 * transactions running at the same moment.
 */
public final class Versions {

    private Versions() {
    }

    public static void require(Long sent, long current) {
        if (sent == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VERSION_REQUIRED",
                    "Send the version of the record you edited");
        }
        if (sent != current) {
            throw new BusinessException(HttpStatus.CONFLICT, "CONCURRENT_UPDATE",
                    "Someone else changed this record in the meantime. Reload it and try again.");
        }
    }
}
