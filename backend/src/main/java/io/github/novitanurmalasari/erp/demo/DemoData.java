package io.github.novitanurmalasari.erp.demo;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.github.novitanurmalasari.erp.auth.AppUser;
import io.github.novitanurmalasari.erp.auth.AppUserRepository;
import io.github.novitanurmalasari.erp.auth.Role;
import io.github.novitanurmalasari.erp.auth.TenantProvisioning;
import io.github.novitanurmalasari.erp.customer.CustomerDtos.CustomerRequest;
import io.github.novitanurmalasari.erp.customer.CustomerService;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.CreateInvoiceRequest;
import io.github.novitanurmalasari.erp.invoice.InvoiceDtos.LineRequest;
import io.github.novitanurmalasari.erp.invoice.InvoiceService;
import io.github.novitanurmalasari.erp.product.ProductDtos.CreateProductRequest;
import io.github.novitanurmalasari.erp.product.ProductService;
import io.github.novitanurmalasari.erp.tenant.CurrentTenant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * With the "demo" profile, fills an empty database with one sample company so the
 * app can be tried right away. Sign in as demo@example.com (ADMIN) or staff@example.com
 * (STAFF), both with demo12345. Created directly, so it works with self sign-up switched off.
 */
@Component
@Profile("demo")
class DemoData implements ApplicationRunner {

    static final String EMAIL = "demo@example.com";
    static final String STAFF_EMAIL = "staff@example.com";
    private static final String PASSWORD = "demo12345";
    private static final Logger log = LoggerFactory.getLogger(DemoData.class);

    private final AppUserRepository users;
    private final TenantProvisioning provisioning;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final ProductService products;
    private final CustomerService customers;
    private final InvoiceService invoices;

    DemoData(AppUserRepository users, TenantProvisioning provisioning, PasswordEncoder passwordEncoder, Clock clock,
            ProductService products, CustomerService customers, InvoiceService invoices) {
        this.users = users;
        this.provisioning = provisioning;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.products = products;
        this.customers = customers;
        this.invoices = invoices;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByEmailIgnoreCase(EMAIL)) {
            return;
        }
        AppUser admin = provisioning.createCompany("Toko Maju Jaya", "Demo Admin", EMAIL,
                passwordEncoder.encode(PASSWORD));
        users.save(new AppUser(admin.getTenant(), "Sari Staff", STAFF_EMAIL, passwordEncoder.encode(PASSWORD),
                Role.STAFF, clock.instant()));
        actAs(admin.getTenant().getId());
        try {
            fill();
        } finally {
            SecurityContextHolder.clearContext();
        }
        log.info("Demo company created. Sign in as {} (admin) or {} (staff) / {}", EMAIL, STAFF_EMAIL, PASSWORD);
    }

    private void fill() {
        UUID laptop = product("LP-14", "Laptop 14\" Core i5", "8750000", 12);
        UUID monitor = product("MN-24", "Monitor 24\" IPS", "1899000", 3);
        UUID keyboard = product("KB-MX", "Mechanical keyboard", "649000", 25);
        UUID mouse = product("MS-WL", "Wireless mouse", "189000", 40);
        UUID cable = product("CB-HD", "HDMI cable 2 m", "75000", 4);

        UUID kantor = customer("PT Sinar Kantor", "finance@sinarkantor.co.id", "+62 21 555 0101", "Jl. Sudirman 12, Jakarta");
        UUID sekolah = customer("SMA Harapan Bangsa", "tu@harapanbangsa.sch.id", "+62 22 555 0202", "Jl. Dago 45, Bandung");
        UUID studio = customer("Studio Kreatif Nusantara", "hello@kreatifnusantara.id", "+62 274 555 0303", null);

        LocalDate today = LocalDate.now();
        UUID paid = invoice(kantor, today.plusDays(14), "PO-2024-118", List.of(line(laptop, 2), line(mouse, 2)));
        invoices.issue(paid);
        invoices.markPaid(paid);
        invoices.issue(invoice(sekolah, today.plusDays(30), null, List.of(line(monitor, 1), line(keyboard, 10))));
        invoices.issue(invoice(studio, today.minusDays(3), "Second reminder sent", List.of(line(cable, 2))));
        invoice(kantor, today.plusDays(14), null, List.of(line(keyboard, 3)));
    }

    private UUID product(String sku, String name, String price, int stock) {
        return products.create(new CreateProductRequest(sku, name, new BigDecimal(price), stock)).id();
    }

    private UUID customer(String name, String email, String phone, String address) {
        return customers.create(new CustomerRequest(name, email, phone, address, null)).id();
    }

    private UUID invoice(UUID customer, LocalDate due, String notes, List<LineRequest> lines) {
        return invoices.create(new CreateInvoiceRequest(customer, due, new BigDecimal("11"), notes, lines)).id();
    }

    private static LineRequest line(UUID product, int quantity) {
        return new LineRequest(product, quantity, null);
    }

    /** Runs the seeding as if a user of that company were signed in, so tenant isolation applies. */
    private static void actAs(UUID tenantId) {
        Jwt jwt = Jwt.withTokenValue("demo-seed").header("alg", "none").subject(UUID.randomUUID().toString())
                .claim(CurrentTenant.CLAIM, tenantId.toString()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
