package io.github.novitanurmalasari.erp.auth;

public enum Role {
    /** Runs the platform: onboards, suspends and deletes companies. Sees no company's business data. */
    SUPER_ADMIN,
    /** Manages a company: its users, products, prices, stock and voiding invoices. */
    ADMIN,
    /** Works in a company: customers, draft, issued and paid invoices; reads everything else. */
    STAFF;

    public boolean isCompanyRole() {
        return this != SUPER_ADMIN;
    }
}
