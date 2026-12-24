package io.github.novitanurmalasari.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.novitanurmalasari.erp.tenant.TenantSchemas;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

/** Every company gets its own PostgreSQL schema; the shared "public" schema holds no business data. */
class TenantSchemaTests extends IntegrationTest {

    private static final List<String> BUSINESS_TABLES =
            List.of("customers", "invoice_counters", "invoice_lines", "invoices", "products");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TenantSchemas tenantSchemas;

    @Test
    void signUpCreatesAnOwnSchemaThatHoldsTheCompanysData() throws Exception {
        JsonNode company = register("Schema Co", "schema.co@example.com");
        String token = company.get("accessToken").asText();
        String schema = schemaOf(company);

        assertThat(schema).matches("tenant_[0-9a-f]{32}");
        assertThat(tablesIn(schema)).containsAll(BUSINESS_TABLES);
        assertThat(tablesIn("public")).doesNotContainAnyElementsOf(BUSINESS_TABLES);

        createProduct(token, "IN-SCHEMA", "1000", 5);
        assertThat(jdbc.queryForObject("SELECT sku FROM \"" + schema + "\".products", String.class))
                .isEqualTo("IN-SCHEMA");
    }

    @Test
    void everyTenantSchemaHasAllMigrationsAndTheQueryIndexes() throws Exception {
        String schema = schemaOf(register("Indexed Co", "indexed.co@example.com"));

        assertThat(jdbc.queryForList("SELECT version FROM \"" + schema
                + "\".flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank", String.class))
                .containsExactly("1", "2", "3");
        assertThat(jdbc.queryForList("SELECT indexname FROM pg_indexes WHERE schemaname = ?", String.class, schema))
                .contains("idx_customers_name", "idx_products_name", "idx_invoices_created",
                        "idx_invoices_status_created", "idx_invoices_status_due", "idx_invoices_status_paid",
                        "idx_invoices_customer", "idx_invoice_lines_invoice", "idx_invoice_lines_product");
    }

    @Test
    void startupMigrationReachesEveryTenantAndCanRunAgain() throws Exception {
        String first = schemaOf(register("First Co", "first.co@example.com"));
        String second = schemaOf(register("Second Co", "second.co@example.com"));

        tenantSchemas.afterSingletonsInstantiated();

        for (String schema : List.of(first, second)) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM \"" + schema
                    + "\".flyway_schema_history WHERE success AND version IS NOT NULL", Integer.class)).isEqualTo(3);
        }
    }

    @Test
    void rejectedSignUpLeavesNoSchemaBehind() throws Exception {
        register("Original Co", "duplicate.co@example.com");
        int schemasBefore = tenantSchemaCount();

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"companyName":"Copycat","fullName":"Copy","email":"duplicate.co@example.com","password":"secret-pass-1"}"""))
                .andExpect(status().isConflict());

        assertThat(tenantSchemaCount()).isEqualTo(schemasBefore);
    }

    private JsonNode register(String company, String email) throws Exception {
        String body = """
                {"companyName":"%s","fullName":"Admin","email":"%s","password":"secret-pass-1"}"""
                .formatted(company, email);
        String response = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }

    private String schemaOf(JsonNode registration) {
        return jdbc.queryForObject("SELECT schema_name FROM public.tenants WHERE id = ?::uuid", String.class,
                registration.get("user").get("tenantId").asText());
    }

    private List<String> tablesIn(String schema) {
        return jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = ?",
                String.class, schema);
    }

    private int tenantSchemaCount() {
        return jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.schemata WHERE schema_name LIKE 'tenant\\_%'", Integer.class);
    }
}
