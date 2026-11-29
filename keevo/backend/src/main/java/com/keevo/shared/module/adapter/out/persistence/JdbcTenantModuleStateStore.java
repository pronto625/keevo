package com.keevo.shared.module.adapter.out.persistence;

import com.keevo.identity.api.PlanKind;

import com.keevo.shared.infrastructure.persistence.TenantSchema;
import com.keevo.shared.module.TenantModuleStatus;
import com.keevo.shared.module.application.port.TenantModuleProvisioningPort;
import com.keevo.shared.module.application.port.TenantModuleStatePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * JDBC adapter of {@link TenantModuleStatePort} on {@code public.tenant_modules} (Story 13.2). One query per call:
 * the tenant is resolved from its schema name ({@code public.tenants.schema_name}, UNIQUE) and its rows are
 * left-joined (status, {@code expires_at}, {@code grace_until}, {@code tier} — Story 13.5), so an unknown tenant (no row at all) is told apart from a tenant without module rows (one row with
 * a null module id); the tenant's subscription plan is then read apart (Story 13.10a, {@link #readPlan}). A {@code DELETED} tenant counts as unknown (like every other public reader).
 * Schema-qualified, bind parameters only.
 *
 * <p>Story 13.4: also the write side used by the module provisioner ({@link TenantModuleProvisioningPort}):
 * {@code provisioned_version} updates, the {@code ACTIVE}/{@code FREE} row of a free module provisioned without a
 * row, and the list of live tenants.
 */
@Component
@DependsOnDatabaseInitialization
public class JdbcTenantModuleStateStore implements TenantModuleStatePort, TenantModuleProvisioningPort {

    private static final Logger log = LoggerFactory.getLogger(JdbcTenantModuleStateStore.class);

    /**
     * Story 19.13 — the owner-disabled modules ({@code public.tenant_module_activation}, PK prefix {@code tenant_id})
     * come in the same statement, aggregated once per tenant by the lateral subquery (no extra round trip).
     */
    static final String FIND_STATUSES_SQL = """
            SELECT t.id AS tenant_id, t.code AS tenant_code, od.ids AS owner_disabled,
                   tm.module_id, tm.status, tm.expires_at, tm.grace_until, tm.tier, tm.origin
            FROM public.tenants t
            CROSS JOIN LATERAL (SELECT array_agg(a.module_id) AS ids FROM public.tenant_module_activation a
                                WHERE a.tenant_id = t.id AND NOT a.activated) od
            LEFT JOIN public.tenant_modules tm ON tm.tenant_id = t.id
            WHERE t.schema_name = ? AND t.status <> 'DELETED'
            """;

    /**
     * Story 13.10a — the tenant's plan, as {@code TenantPlanQuery} reads it (oldest row; {@code id} breaks a tie on
     * {@code created_at}). {@code %s} is a schema name validated by {@link TenantSchema}, double-quoted. Story 19.7a:
     * the plan's kind is joined from the catalogue ({@code public.plans}; {@code null} for a code it does not know).
     */
    static final String FIND_PLAN_SQL = "SELECT s.plan_type, s.status, s.expires_at, p.kind "
            + "FROM \"%s\".subscriptions s LEFT JOIN public.plans p ON p.code = s.plan_type "
            + "ORDER BY s.created_at ASC, s.id ASC LIMIT 1";

    /**
     * P07 decision 1 — the latest plan change and whether the company comes from V1, in the same statement (one row
     * per tenant: the flag, then the cause / time of the latest event, null without any).
     */
    static final String LAST_PLAN_EVENT_SQL = "SELECT t.migrated_from_v1, e.cause, e.occurred_at "
            + "FROM public.tenants t LEFT JOIN LATERAL (SELECT ev.cause, ev.occurred_at FROM public.tenant_plan_events ev "
            + "WHERE ev.tenant_id = t.id ORDER BY ev.occurred_at DESC, ev.id DESC LIMIT 1) e ON TRUE WHERE t.id = ?";

    /** Story 13.10a — the tenant's latest plan change (an {@code EXPIRY} downgrade anchors the grace). */

    /** Seconds a plan read may take before it is abandoned ({@link Plan#UNREADABLE}). */
    static final int PLAN_QUERY_TIMEOUT_SECONDS = 3;

    /** PostgreSQL {@code undefined_table}: the tenant has no {@code subscriptions} table (no plan). */
    private static final String UNDEFINED_TABLE = "42P01";

    static final String UPDATE_PROVISIONED_VERSION_SQL = """
            UPDATE public.tenant_modules tm SET provisioned_version = ?
            FROM public.tenants t
            WHERE tm.tenant_id = t.id AND t.schema_name = ? AND t.status <> 'DELETED' AND tm.module_id = ?
              AND (tm.provisioned_version IS NULL
                   OR string_to_array(tm.provisioned_version, '.')::numeric[] <= string_to_array(?, '.')::numeric[])
            """;

    static final String INSERT_ACTIVE_FREE_SQL = """
            INSERT INTO public.tenant_modules (tenant_id, module_id, status, tier, activated_at, provisioned_version,
                                               origin)
            SELECT t.id, ?, 'ACTIVE', 'FREE', now(), ?, 'SYSTEM'
            FROM public.tenants t
            WHERE t.schema_name = ? AND t.status <> 'DELETED'
            ON CONFLICT (tenant_id, module_id) DO UPDATE SET provisioned_version = EXCLUDED.provisioned_version
            WHERE public.tenant_modules.provisioned_version IS NULL
               OR string_to_array(public.tenant_modules.provisioned_version, '.')::numeric[]
                  <= string_to_array(EXCLUDED.provisioned_version, '.')::numeric[]
            """;

    static final String LIVE_TENANTS_SQL = """
            SELECT t.code, t.schema_name,
                   EXISTS (SELECT 1 FROM pg_catalog.pg_namespace n WHERE n.nspname = t.schema_name) AS schema_present
            FROM public.tenants t WHERE t.status <> 'DELETED' ORDER BY t.code
            """;

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    public JdbcTenantModuleStateStore(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Map<String, Row>> findRows(String tenantSchema) {
        return findTenantRows(tenantSchema).map(TenantRows::rows);
    }

    @Override
    public Optional<TenantRows> findTenantRows(String tenantSchema) {
        String schema = TenantSchema.validate(tenantSchema);
        Map<String, Row> rows = new LinkedHashMap<>();
        boolean[] tenantFound = {false};
        Object[] tenant = new Object[2];
        Set<String> ownerDisabled = new HashSet<>();
        jdbc.query(FIND_STATUSES_SQL, rs -> {
            if (!tenantFound[0]) {
                tenant[0] = rs.getObject("tenant_id", UUID.class);
                tenant[1] = rs.getString("tenant_code");
                java.sql.Array ids = rs.getArray("owner_disabled");
                if (ids != null) {
                    for (Object id : (Object[]) ids.getArray()) {
                        if (id != null) {
                            ownerDisabled.add(id.toString());
                        }
                    }
                }
            }
            tenantFound[0] = true;
            String moduleId = rs.getString("module_id");
            if (moduleId == null) {
                return;
            }
            String code = rs.getString("status");
            TenantModuleStatus status = TenantModuleStatus.fromCode(code).orElseGet(() -> {
                // the column CHECK makes this unreachable; never let an unexpected value activate a module
                log.warn("Module registry: unexpected tenant_modules status for module '{}' — treated as DISABLED",
                        moduleId);
                return TenantModuleStatus.DISABLED;
            });
            // V29: expires_at / grace_until are TIMESTAMPTZ — read as OffsetDateTime (an absolute instant, never
            // reinterpreted in the JVM default zone like java.sql.Timestamp would be)
            rows.put(moduleId, new Row(status, instant(rs.getObject("expires_at", OffsetDateTime.class)),
                    instant(rs.getObject("grace_until", OffsetDateTime.class)), rs.getString("tier"),
                    rs.getString("origin")));
        }, schema);
        if (!tenantFound[0]) {
            return Optional.empty();
        }
        return Optional.of(new TenantRows(rows, readPlan(schema, (UUID) tenant[0], (String) tenant[1]),
                ownerDisabled));
    }

    /**
     * Story 13.10a review — the plan is read <b>apart</b> from the module rows, on a dedicated connection (outside
     * the caller's transaction, so a failure can never poison it), with a short timeout: a fault in a tenant's
     * {@code subscriptions} (missing column, lock, unexpected value) only affects the paid modules, which are then
     * granted for this request (ERROR logged with the tenant code). A missing {@code subscriptions} table means no
     * plan ({@link Plan#NONE}).
     */
    Plan readPlan(String schema, UUID tenantId, String tenantCode) {
        try (Connection connection = dataSource.getConnection()) {
            return readPlan(connection, schema, tenantId);
        } catch (SQLException | RuntimeException e) {
            log.error("Module registry: plan of tenant {} unreadable ({}) — paid modules granted for this request",
                    tenantCode, e.getClass().getSimpleName());
            return Plan.UNREADABLE;
        }
    }

    /**
     * The plan read itself on the given connection (Story 16.5: shared with {@code JdbcPlanModuleRowStore}, which
     * reads it on the caller's transaction so an uncommitted plan change is seen): oldest {@code subscriptions} row,
     * then the latest {@code tenant_plan_events} cause. A missing {@code subscriptions} table → {@link Plan#NONE};
     * any other fault is thrown.
     */
    static Plan readPlan(Connection connection, String schema, UUID tenantId) throws SQLException {
        return readPlan(connection, schema, tenantId, false);
    }

    /**
     * @param forUpdate lock the subscription row ({@code FOR UPDATE}, Story 16.5 review): the plan-module row sync
     *                  serialises with the subscription writers, which hold that row lock until they commit
     */
    static Plan readPlan(Connection connection, String schema, UUID tenantId, boolean forUpdate) throws SQLException {
        Plan plan;
        String sql = FIND_PLAN_SQL.formatted(TenantSchema.validate(schema)) + (forUpdate ? " FOR UPDATE OF s" : "");
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setQueryTimeout(PLAN_QUERY_TIMEOUT_SECONDS);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Plan.NONE;
                }
                String kind = rs.getString("kind");
                plan = new Plan(rs.getString("plan_type"), kind != null ? PlanKind.valueOf(kind) : null,
                        rs.getString("status"), instant(rs.getObject("expires_at", OffsetDateTime.class)), null,
                        false);
            }
        } catch (SQLException e) {
            if (UNDEFINED_TABLE.equals(e.getSQLState())) {
                return Plan.NONE;
            }
            throw e;
        }
        Instant expiryDowngradeAt = null;
        boolean migratedFromV1 = false;
        try (PreparedStatement ps = connection.prepareStatement(LAST_PLAN_EVENT_SQL)) {
            ps.setQueryTimeout(PLAN_QUERY_TIMEOUT_SECONDS);
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    migratedFromV1 = rs.getBoolean("migrated_from_v1");
                    if ("EXPIRY".equals(rs.getString("cause"))) {
                        expiryDowngradeAt = instant(rs.getObject("occurred_at", OffsetDateTime.class));
                    }
                }
            }
        }
        return new Plan(plan.planType(), plan.kind(), plan.status(), plan.expiresAt(), expiryDowngradeAt, false,
                migratedFromV1);
    }

    private static Instant instant(OffsetDateTime value) {
        return value != null ? value.toInstant() : null;
    }

    @Override
    public int updateProvisionedVersion(String tenantSchema, String moduleId, String version) {
        String schema = TenantSchema.validate(tenantSchema);
        return jdbc.update(UPDATE_PROVISIONED_VERSION_SQL, version, schema, moduleId, version);
    }

    @Override
    public int insertActiveFree(String tenantSchema, String moduleId, String version) {
        String schema = TenantSchema.validate(tenantSchema);
        return jdbc.update(INSERT_ACTIVE_FREE_SQL, moduleId, version, schema);
    }

    static final String PROVISIONED_VERSIONS_SQL = """
            SELECT t.schema_name, tm.provisioned_version
            FROM public.tenants t
            JOIN public.tenant_modules tm ON tm.tenant_id = t.id
            WHERE t.status <> 'DELETED' AND tm.module_id = ? AND tm.provisioned_version IS NOT NULL
            """;

    @Override
    public Map<String, String> provisionedVersions(String moduleId) {
        Map<String, String> versions = new LinkedHashMap<>();
        jdbc.query(PROVISIONED_VERSIONS_SQL, rs -> {
            versions.put(rs.getString("schema_name"), rs.getString("provisioned_version"));
        }, moduleId);
        return versions;
    }

    static final String PROVISIONED_VERSIONS_MANY_SQL = """
            SELECT t.schema_name, tm.module_id, tm.provisioned_version
            FROM public.tenants t
            JOIN public.tenant_modules tm ON tm.tenant_id = t.id
            WHERE t.status <> 'DELETED' AND tm.module_id = ANY (?) AND tm.provisioned_version IS NOT NULL
            """;

    /** Story 16.12 — one query for every live tenant and every requested module. */
    @Override
    public Map<String, Map<String, String>> provisionedVersions(java.util.Collection<String> moduleIds) {
        Map<String, Map<String, String>> versions = new LinkedHashMap<>();
        if (moduleIds.isEmpty()) {
            return versions;
        }
        jdbc.query(con -> {
            java.sql.PreparedStatement ps = con.prepareStatement(PROVISIONED_VERSIONS_MANY_SQL);
            ps.setArray(1, con.createArrayOf("varchar", moduleIds.toArray()));
            return ps;
        }, (org.springframework.jdbc.core.RowCallbackHandler) rs -> versions
                .computeIfAbsent(rs.getString("schema_name"), k -> new LinkedHashMap<>())
                .put(rs.getString("module_id"), rs.getString("provisioned_version")));
        return versions;
    }

    /** Story 16.12 — one row by schema name (logs only). */
    @Override
    public Optional<String> tenantCode(String tenantSchema) {
        return jdbc.query("SELECT code FROM public.tenants WHERE schema_name = ? LIMIT 1",
                (rs, i) -> rs.getString(1), tenantSchema).stream().findFirst();
    }

    @Override
    public List<LiveTenant> liveTenants() {
        return jdbc.query(LIVE_TENANTS_SQL,
                (rs, i) -> new LiveTenant(rs.getString("code"), rs.getString("schema_name"),
                        rs.getBoolean("schema_present")));
    }
}
