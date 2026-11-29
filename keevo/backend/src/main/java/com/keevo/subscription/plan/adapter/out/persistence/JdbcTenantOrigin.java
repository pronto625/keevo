package com.keevo.subscription.plan.adapter.out.persistence;

import com.keevo.shared.capability.entitlement.TenantOriginQuery;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * P07 decision 1 — {@link TenantOriginQuery} over {@code public.tenants.migrated_from_v1} (public V95), one indexed
 * lookup on the unique {@code schema_name}. Schema-qualified, so it reads the same row whatever the search_path.
 */
@Component
public class JdbcTenantOrigin implements TenantOriginQuery {

    static final String SQL = "SELECT migrated_from_v1 FROM public.tenants WHERE schema_name = ?";

    private final JdbcTemplate jdbc;

    public JdbcTenantOrigin(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean migratedFromV1(String tenantSchema) {
        if (tenantSchema == null) {
            return false;
        }
        List<Boolean> flags = jdbc.queryForList(SQL, Boolean.class, tenantSchema);
        return !flags.isEmpty() && Boolean.TRUE.equals(flags.get(0));
    }
}
