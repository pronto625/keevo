package com.keevo.commerce.api;

/**
 * P07 (C-2, C-4) — the one statement giving a page of sales its extras, shared by the sales history
 * ({@code JdbcSaleExtras}) and the sync pull of sales ({@code SaleDeltaProvider}). Columns: {@code sale_id} (text),
 * {@code updated_at}, {@code client_name}, {@code client_phone}, {@code cancelled_at}, {@code reason}.
 *
 * <ul>
 *   <li>client: LEFT JOIN {@code clients} — a crm table: the caller first checks it exists <b>in the tenant schema</b>
 *       ({@link #CLIENTS_PRESENT}, qualified with {@code current_schema()} so the public template table is never
 *       taken for it) and passes {@code clients = false} otherwise (null columns);</li>
 *   <li>cancellation: for a CANCELLED sale, its latest {@code SALE_CANCELLED} audit entry — its {@code occurred_at}
 *       (the real cancellation time, not the sale's last change) and its {@code justification} — one LATERAL lookup
 *       driven by {@code idx_audit_log_entity (entity_type, entity_id)}.</li>
 * </ul>
 */
public final class SaleExtrasSql {

    /** Whether the tenant schema (not public) has the crm {@code clients} table. */
    public static final String CLIENTS_PRESENT =
            "SELECT to_regclass(quote_ident(current_schema()) || '.clients') IS NOT NULL";

    private SaleExtrasSql() {
    }

    /**
     * @param clients     whether {@code clients} exists in the tenant schema
     * @param idPredicate the sale-id filter on alias {@code s}, e.g. {@code "s.id = ANY (?)"} or
     *                    {@code "s.id IN (:saleIds)"}
     */
    public static String select(boolean clients, String idPredicate) {
        return "SELECT CAST(s.id AS text) AS sale_id, s.updated_at AS updated_at, "
                + (clients ? "c.name" : "CAST(NULL AS text)") + " AS client_name, "
                + (clients ? "c.phone" : "CAST(NULL AS text)") + " AS client_phone, "
                + "ca.occurred_at AS cancelled_at, NULLIF(TRIM(ca.metadata ->> 'justification'), '') AS reason "
                + "FROM sales s "
                + (clients ? "LEFT JOIN clients c ON c.id = s.client_id " : "")
                + "LEFT JOIN LATERAL (SELECT a.occurred_at, a.metadata FROM audit_log a WHERE a.entity_type = 'Sale' "
                + "AND a.entity_id = s.id AND a.action = 'SALE_CANCELLED' ORDER BY a.occurred_at DESC LIMIT 1) ca "
                + "ON s.status = 'CANCELLED' "
                + "WHERE " + idPredicate;
    }
}
