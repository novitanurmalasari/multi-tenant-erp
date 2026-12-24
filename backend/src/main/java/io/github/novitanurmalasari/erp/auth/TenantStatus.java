package io.github.novitanurmalasari.erp.auth;

public enum TenantStatus {
    ACTIVE,
    /** Nobody of the company can sign in, and tokens already handed out are refused. */
    SUSPENDED
}
