package io.github.novitanurmalasari.erp.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param loginFailuresPerEmail  wrong passwords for one e-mail within 15 minutes (password guessing)
 * @param loginFailuresPerIp     wrong passwords from one address within 15 minutes (trying many e-mails)
 * @param signupsPerIp           companies registered from one address within an hour; each one creates
 *                               a database schema, so this keeps the database from being flooded
 * @param passwordResetsPerHour  reset links per e-mail and per address within an hour (no mail-bombing)
 * @param store                  MEMORY (one instance) or REDIS (shared by every instance)
 */
@ConfigurationProperties("app.rate-limit")
public record RateLimitProperties(int loginFailuresPerEmail, int loginFailuresPerIp, int signupsPerIp,
        int passwordResetsPerHour, Store store) {

    public enum Store {
        MEMORY, REDIS
    }

    public RateLimitProperties {
        if (store == null) {
            store = Store.MEMORY;
        }
    }
}
