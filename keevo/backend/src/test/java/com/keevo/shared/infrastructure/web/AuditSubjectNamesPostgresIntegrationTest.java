package com.keevo.shared.infrastructure.web;

import com.keevo.shared.infrastructure.persistence.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P07 review — the audit subject names on a real PostgreSQL: names come back from a tenant schema and public.users,
 * and a lookup in a schema without the table never aborts the caller's transaction.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import(AuditSubjectNames.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("AuditSubjectNames on PostgreSQL")
class AuditSubjectNamesPostgresIntegrationTest extends PostgresIntegrationTest {

    private static final String SCHEMA = "kv_p07names";
    private static final String EMPTY = "kv_p07empty";

    @Autowired AuditSubjectNames names;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    private final UUID owner = UUID.randomUUID();
    private final UUID seller = UUID.randomUUID();
    private final UUID employee = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        for (String s : List.of(SCHEMA, EMPTY)) {
            jdbc.execute("DROP SCHEMA IF EXISTS " + s + " CASCADE");
            jdbc.execute("CREATE SCHEMA " + s);
        }
        jdbc.execute("CREATE TABLE " + SCHEMA + ".employees (id uuid PRIMARY KEY, user_id uuid, first_name text,"
                + " last_name text, updated_at timestamptz NOT NULL DEFAULT now())");
        jdbc.execute("CREATE TABLE " + SCHEMA + ".products (id uuid PRIMARY KEY, name text)");
        jdbc.execute("CREATE TABLE " + SCHEMA + ".stores (id uuid PRIMARY KEY, name text)");
        jdbc.update("INSERT INTO " + SCHEMA + ".employees (id, user_id, first_name, last_name) VALUES (?, ?, 'Awa', 'Ngo')",
                employee, seller);
        jdbc.update("INSERT INTO " + SCHEMA + ".products VALUES (?, 'Huile Mayor 1L')", product);
        jdbc.update("INSERT INTO " + SCHEMA + ".stores VALUES (?, 'Boutique Centre')", store);
        jdbc.update("INSERT INTO public.users (id, created_at, updated_at, is_active, failed_attempts, phone_number, "
                + "role, first_name, last_name) VALUES (?, now(), now(), true, 0, ?, 'USER', 'Paul', 'Mbida')",
                owner, "+2376" + (10000000 + (int) (Math.random() * 89999999)));
    }

    @Test
    @DisplayName("names from the tenant schema and from public.users")
    void names() {
        assertThat(names.userName(SCHEMA, seller)).isEqualTo("Awa Ngo");      // employee row
        assertThat(names.userName(SCHEMA, owner)).isEqualTo("Paul Mbida");    // account
        assertThat(names.employeeName(SCHEMA, employee)).isEqualTo("Awa Ngo");
        assertThat(names.productName(SCHEMA, product)).isEqualTo("Huile Mayor 1L");
        assertThat(names.storeName(SCHEMA, store)).isEqualTo("Boutique Centre");
        assertThat(names.productNamesById(SCHEMA, List.of(product, UUID.randomUUID())))
                .containsOnlyKeys(product);
    }

    @Test
    @DisplayName("a schema without the tables gives null and the caller's transaction stays usable")
    void missingTablesNeverPoisonTheCaller() {
        Integer after = new TransactionTemplate(transactions).execute(status -> {
            assertThat(names.productName(EMPTY, product)).isNull();
            assertThat(names.storeName(EMPTY, store)).isNull();
            assertThat(names.userName("kv_does_not_exist", seller)).isNull();
            return jdbc.queryForObject("SELECT 1", Integer.class); // would fail on an aborted transaction
        });
        assertThat(after).isEqualTo(1);
    }
}
