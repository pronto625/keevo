package com.keevo.shared.infrastructure.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * AuditSubjectNames — P07 (AUD-6): the readable name of the object of an audit entry whose event carries only an id
 * (a user, an employee, a product, a store), read once when the entry is written (never at read time, never per row
 * of a page).
 *
 * <p>Isolation (P07 review): every lookup runs in its own read-only transaction ({@code REQUIRES_NEW}, its own
 * connection), so a failing statement can never abort the caller's business transaction — PostgreSQL would otherwise
 * refuse every later statement of it. Every query names the tenant schema explicitly (it works whatever the
 * connection's search_path, e.g. the public login of {@code /auth/select-tenant}), and a table the schema does not
 * have is checked first ({@code to_regclass}) instead of failing. Any failure gives {@code null}: the entry is still
 * written (the app then shows the object type, as before).
 *
 * <p>Store names are memoised for the current transaction (an inventory count saved line by line, or a sync batch,
 * costs one lookup per store, not one per count).
 *
 * <p>Pattern: Null Object — {@link #NONE} answers {@code null} for every lookup (unit tests, no database).
 */
@Component
public class AuditSubjectNames {

    private static final Logger log = LoggerFactory.getLogger(AuditSubjectNames.class);
    private static final Pattern SCHEMA = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");

    /** No database: every name is unknown. */
    public static final AuditSubjectNames NONE = new AuditSubjectNames(null, null);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate isolated;

    @Autowired
    public AuditSubjectNames(JdbcTemplate jdbc, PlatformTransactionManager transactions) {
        this.jdbc = jdbc;
        if (transactions != null) {
            TransactionTemplate t = new TransactionTemplate(transactions);
            t.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            t.setReadOnly(true);
            this.isolated = t;
        } else {
            this.isolated = null;
        }
    }

    /** « Prénom Nom » of a user in this company: his employee row, else his account; null when unknown. */
    public String userName(String schema, UUID userId) {
        if (userId == null) return null;
        return one(schema, "employees", "SELECT COALESCE("
                + "(SELECT NULLIF(TRIM(CONCAT_WS(' ', e.first_name, e.last_name)), '') FROM %s.employees e "
                + " WHERE e.user_id = ? ORDER BY e.updated_at DESC LIMIT 1),"
                + "(SELECT NULLIF(TRIM(CONCAT_WS(' ', u.first_name, u.last_name)), '') FROM public.users u WHERE u.id = ?))",
                userId, userId);
    }

    /** « Prénom Nom » of an employee row (or of the employee whose user id this is); null when unknown. */
    public String employeeName(String schema, UUID employeeId) {
        if (employeeId == null) return null;
        return one(schema, "employees", "SELECT NULLIF(TRIM(CONCAT_WS(' ', e.first_name, e.last_name)), '') "
                + "FROM %s.employees e WHERE e.id = ? OR e.user_id = ? ORDER BY (e.id = ?) DESC LIMIT 1",
                employeeId, employeeId, employeeId);
    }

    public String productName(String schema, UUID productId) {
        if (productId == null) return null;
        return one(schema, "products", "SELECT p.name FROM %s.products p WHERE p.id = ?", productId);
    }

    /** Memoised for the current transaction (key: schema + store). */
    public String storeName(String schema, UUID storeId) {
        if (storeId == null) return null;
        Map<String, String> memo = transactionMemo();
        String key = schema + "/" + storeId;
        if (memo != null && memo.containsKey(key)) {
            return memo.get(key);
        }
        String name = one(schema, "stores", "SELECT s.name FROM %s.stores s WHERE s.id = ?", storeId);
        if (memo != null) {
            memo.put(key, name);
        }
        return name;
    }

    /** Names of several products in one query, by id (unknown ones absent). */
    public Map<UUID, String> productNamesById(String schema, Collection<UUID> ids) {
        if (ids == null || ids.isEmpty() || jdbc == null || !valid(schema)) return Map.of();
        Map<UUID, String> found = isolatedRead(() -> {
            if (!tablePresent(schema, "products")) return Map.of();
            Map<UUID, String> byId = new LinkedHashMap<>();
            jdbc.query(String.format("SELECT p.id, p.name FROM %s.products p WHERE p.id = ANY (?)", quote(schema)),
                    ps -> ps.setArray(1, ps.getConnection().createArrayOf("uuid", ids.toArray())),
                    rs -> {
                        byId.put(rs.getObject(1, UUID.class), rs.getString(2));
                    });
            return byId;
        });
        return found == null ? Map.of() : found;
    }

    /** Names of several products in one query, in the order of {@code ids} (unknown ones left out). */
    public List<String> productNames(String schema, Collection<UUID> ids) {
        Map<UUID, String> byId = productNamesById(schema, ids);
        return ids == null ? List.of()
                : ids.stream().distinct().map(byId::get).filter(n -> n != null && !n.isBlank()).toList();
    }

    private String one(String schema, String table, String sql, Object... args) {
        if (jdbc == null || !valid(schema)) return null;
        return isolatedRead(() -> {
            if (!tablePresent(schema, table)) return null;
            List<String> rows = jdbc.queryForList(String.format(sql, quote(schema)), String.class, args);
            String name = rows.isEmpty() ? null : rows.get(0);
            return name == null || name.isBlank() ? null : name.strip();
        });
    }

    /** Runs the read in its own read-only transaction; any failure gives null (logged). */
    private <T> T isolatedRead(Supplier<T> read) {
        try {
            return isolated != null ? isolated.execute(status -> read.get()) : read.get();
        } catch (RuntimeException e) {
            log.warn("AUDIT: subject name not resolved ({})", e.getClass().getSimpleName());
            return null;
        }
    }

    private boolean tablePresent(String schema, String table) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass(?) IS NOT NULL", Boolean.class,
                quote(schema) + "." + table));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> transactionMemo() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return null;
        }
        Object key = AuditSubjectNames.class;
        Map<String, String> memo = (Map<String, String>) TransactionSynchronizationManager.getResource(key);
        if (memo == null) {
            Map<String, String> created = new HashMap<>();
            TransactionSynchronizationManager.bindResource(key, created);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(key);
                }
            });
            memo = created;
        }
        return memo;
    }

    private static boolean valid(String schema) {
        return schema != null && SCHEMA.matcher(schema).matches();
    }

    private static String quote(String schema) {
        return '"' + schema + '"';
    }
}
