package com.keevo.commerce.sale.adapter.out.persistence;

import com.keevo.shared.infrastructure.persistence.PostgresIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P07 review — the sale extras on a real PostgreSQL: the registered client's name and phone, and for a cancelled sale
 * the time and the justification of its SALE_CANCELLED audit entry (never the sale's last change).
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import(JdbcSaleExtras.class)
@DisplayName("JdbcSaleExtras on PostgreSQL")
class JdbcSaleExtrasPostgresIntegrationTest extends PostgresIntegrationTest {

    @Autowired JdbcSaleExtras extras;
    @Autowired JdbcTemplate jdbc;

    @Test
    @DisplayName("client, cancellation time from the audit entry and reason; a sale without client nor cancellation")
    void extras() {
        UUID client = UUID.randomUUID();
        jdbc.update("INSERT INTO clients (id, name, phone, archived, created_at, updated_at) "
                + "VALUES (?, 'Marie Ngo', '+237699445577', false, now(), now())", client);
        Instant sold = Instant.parse("2026-11-28T09:00:00Z");
        Instant cancelledAt = Instant.parse("2026-11-28T15:30:00Z");
        Instant touchedLater = Instant.parse("2026-11-29T08:00:00Z");
        UUID cancelled = sale(client, "CANCELLED", sold, touchedLater);
        UUID plain = sale(null, "COMPLETED", sold, sold);
        jdbc.update("INSERT INTO audit_log (id, entity_type, entity_id, action, user_id, occurred_at, metadata) "
                + "VALUES (?, 'Sale', ?, 'SALE_CANCELLED', ?, ?, '{\"justification\":\"Erreur de saisie\"}'::jsonb)",
                UUID.randomUUID(), cancelled, UUID.randomUUID(), Timestamp.from(cancelledAt));

        var found = extras.find(List.of(cancelled, plain));

        assertThat(found.get(cancelled).clientName()).isEqualTo("Marie Ngo");
        assertThat(found.get(cancelled).clientPhone()).isEqualTo("+237699445577");
        assertThat(found.get(cancelled).cancelledAt()).isEqualTo(cancelledAt);
        assertThat(found.get(cancelled).updatedAt()).isEqualTo(touchedLater);
        assertThat(found.get(cancelled).cancellationReason()).isEqualTo("Erreur de saisie");
        assertThat(found.get(plain).clientName()).isNull();
        assertThat(found.get(plain).cancelledAt()).isNull();
        assertThat(found.get(plain).cancellationReason()).isNull();
    }

    private UUID sale(UUID client, String status, Instant occurredAt, Instant updatedAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO sales (id, created_at, employee_id, occurred_at, payment_mode, status, store_id, "
                        + "total_amount, discount_amount, client_id, updated_at) "
                        + "VALUES (?, ?, ?, ?, 'CASH', ?, ?, 4500, 0, ?, ?)",
                id, Timestamp.from(occurredAt), UUID.randomUUID(), Timestamp.from(occurredAt), status,
                UUID.randomUUID(), client, Timestamp.from(updatedAt));
        return id;
    }
}
