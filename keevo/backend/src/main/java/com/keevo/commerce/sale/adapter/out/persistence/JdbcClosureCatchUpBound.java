package com.keevo.commerce.sale.adapter.out.persistence;

import com.keevo.commerce.sale.domain.port.out.ClosureCatchUpBoundPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * P07 decision 4 (review) — {@link ClosureCatchUpBoundPort}: one aggregate over the tenant's audit log, driven by
 * {@code idx_audit_log_action_occurred (action, occurred_at DESC)} for the three actions. Schema-qualified (the
 * scheduler runs outside any request). The preference diff only holds the fields that changed, so
 * {@code "eodReportEnabled":true} in {@code value_after} means it was switched on.
 */
@Component
public class JdbcClosureCatchUpBound implements ClosureCatchUpBoundPort {

    private static final Pattern SCHEMA = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");

    static final String SQL = "SELECT MAX(a.occurred_at) FROM \"%s\".audit_log a WHERE "
            + "(a.action = 'REPORT_PREFERENCES_UPDATED' AND a.value_after LIKE '%%\"eodReportEnabled\":true%%') "
            + "OR (a.action = 'MODULE_ENABLED_BY_OWNER' AND a.value_after LIKE '%%\"module\":\"Point de vente\"%%') "
            + "OR (a.action = 'STORE_REACTIVATED' AND a.entity_id = ?)";

    private final JdbcTemplate jdbc;

    public JdbcClosureCatchUpBound(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Instant> lastEnabledAt(String tenantSchema, UUID storeId) {
        if (tenantSchema == null || !SCHEMA.matcher(tenantSchema).matches()) {
            return Optional.empty();
        }
        Timestamp at = jdbc.queryForObject(String.format(SQL, tenantSchema), Timestamp.class, storeId);
        return Optional.ofNullable(at).map(Timestamp::toInstant);
    }
}
