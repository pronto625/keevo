package com.keevo.shared.capability.entitlement;

/**
 * P07 decision 1 — whether a company comes from Keevo V1 ({@code public.tenants.migrated_from_v1}), read by the plan
 * views (employee limit, {@link V1Grandfathering}). Implemented over JDBC in the subscription module.
 */
public interface TenantOriginQuery {

    /** @return true when the tenant of this schema is flagged {@code migrated_from_v1}; false when unknown */
    boolean migratedFromV1(String tenantSchema);

    /** No company is from V1 (unit tests). */
    TenantOriginQuery NONE = schema -> false;
}
