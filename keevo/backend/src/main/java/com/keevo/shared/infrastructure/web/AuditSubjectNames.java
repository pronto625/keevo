package com.keevo.shared.infrastructure.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * AuditSubjectNames — P07 (AUD-6): the readable name of the object of an audit entry whose event carries only an id
 * (a user, an employee, a product, a store), read once when the entry is written (never at read time, never per row
 * of a page). Every query names the tenant schema explicitly, so it works whatever the connection's search_path (the
 * login of {@code /auth/select-tenant} runs on a public connection). Best effort: any failure gives {@code null}, the
 * entry is still written (the app then shows the object type, as before).
 *
 * <p>Pattern: Null Object — {@link #NONE} answers {@code null} for every lookup (unit tests, no database).
 */
@Component
public class AuditSubjectNames {

    private static final Logger log = LoggerFactory.getLogger(AuditSubjectNames.class);
    private static final Pattern SCHEMA = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");

    /** No database: every name is unknown. */
    public static final AuditSubjectNames NONE = new AuditSubjectNames(null);

    private final JdbcTemplate jdbc;

    public AuditSubjectNames(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** « Prénom Nom » of a user in this company: his employee row, else his account; null when unknown. */
    public String userName(String schema, UUID userId) {
        if (userId == null) return null;
        return one(schema, "SELECT COALESCE("
                + "(SELECT NULLIF(TRIM(CONCAT_WS(' ', e.first_name, e.last_name)), '') FROM %s.employees e "
                + " WHERE e.user_id = ? ORDER BY e.updated_at DESC LIMIT 1),"
                + "(SELECT NULLIF(TRIM(CONCAT_WS(' ', u.first_name, u.last_name)), '') FROM public.users u WHERE u.id = ?))",
                userId, userId);
    }

    /** « Prénom Nom » of an employee row (or of the employee whose user id this is); null when unknown. */
    public String employeeName(String schema, UUID employeeId) {
        if (employeeId == null) return null;
        return one(schema, "SELECT NULLIF(TRIM(CONCAT_WS(' ', e.first_name, e.last_name)), '') FROM %s.employees e "
                + "WHERE e.id = ? OR e.user_id = ? ORDER BY (e.id = ?) DESC LIMIT 1", employeeId, employeeId, employeeId);
    }

    public String productName(String schema, UUID productId) {
        if (productId == null) return null;
        return one(schema, "SELECT p.name FROM %s.products p WHERE p.id = ?", productId);
    }

    public String storeName(String schema, UUID storeId) {
        if (storeId == null) return null;
        return one(schema, "SELECT s.name FROM %s.stores s WHERE s.id = ?", storeId);
    }

    /** Names of several products in one query, in the order of {@code ids} (unknown ones left out). */
    public List<String> productNames(String schema, Collection<UUID> ids) {
        if (ids == null || ids.isEmpty() || jdbc == null || !valid(schema)) return List.of();
        try {
            Map<UUID, String> byId = new LinkedHashMap<>();
            jdbc.query(String.format("SELECT p.id, p.name FROM %s.products p WHERE p.id = ANY (?)", quote(schema)),
                    ps -> ps.setArray(1, ps.getConnection().createArrayOf("uuid", ids.toArray())),
                    rs -> {
                        byId.put(rs.getObject(1, UUID.class), rs.getString(2));
                    });
            return ids.stream().distinct().map(byId::get).filter(n -> n != null && !n.isBlank()).toList();
        } catch (RuntimeException e) {
            log.warn("AUDIT: product names not resolved ({})", e.getClass().getSimpleName());
            return List.of();
        }
    }

    private String one(String schema, String sql, Object... args) {
        if (jdbc == null || !valid(schema)) return null;
        try {
            List<String> rows = jdbc.queryForList(String.format(sql, quote(schema)), String.class, args);
            String name = rows.isEmpty() ? null : rows.get(0);
            return name == null || name.isBlank() ? null : name.strip();
        } catch (RuntimeException e) {
            log.warn("AUDIT: subject name not resolved ({})", e.getClass().getSimpleName());
            return null;
        }
    }

    private static boolean valid(String schema) {
        return schema != null && SCHEMA.matcher(schema).matches();
    }

    private static String quote(String schema) {
        return '"' + schema + '"';
    }
}
