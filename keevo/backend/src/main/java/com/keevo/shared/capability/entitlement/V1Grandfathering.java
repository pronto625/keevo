package com.keevo.shared.capability.entitlement;

import com.keevo.identity.api.PlanKind;

import java.util.Set;

/**
 * P07 decision 1 (owner, 29/11/2026) — a company that already used Keevo V1 keeps, on the free plan, what V1 gave it
 * for free: the modules below stay entitled and the employee limit is V1's (3). A company is « from V1 » when
 * {@code public.tenants.migrated_from_v1} is true (public V95: created before the refonte's first public migration, or
 * carrying a V1-era plan event). A new free company keeps today's rules. {@code exports} (XLSX/PDF, Premium in V1),
 * {@code expenses} (not in V1) and {@code multi-store} stay as today. The owner's on/off choice and the super-admin's
 * rows still win (they are applied on top). Pure rule, no I/O.
 */
public final class V1Grandfathering {

    /** The paid modules a V1 company keeps on the free plan. */
    public static final Set<String> MODULES =
            Set.of("alerts", "report-config", "advanced-reports", "profitability", "counting");

    /** V1's free-plan employee limit ({@code PlanType.FREE} of V1 2.0.1). */
    public static final int FREE_EMPLOYEES = 3;

    private V1Grandfathering() {
    }

    /** Whether the module is entitled because the company comes from V1 and is on a free plan. */
    public static boolean grants(boolean migratedFromV1, PlanKind kind, String moduleId) {
        return migratedFromV1 && kind == PlanKind.FREE && moduleId != null && MODULES.contains(moduleId);
    }

    /**
     * The view with V1's employee limit for a V1 company on a free plan (the total and the per-store limit raised to
     * {@value #FREE_EMPLOYEES} when lower; unlimited stays unlimited); any other view unchanged.
     */
    public static PlanView apply(PlanView view, boolean migratedFromV1) {
        if (view == null || !migratedFromV1 || view.kind() != PlanKind.FREE) {
            return view;
        }
        return new PlanView(view.planType(), view.kind(), view.active(), view.expiresAt(), view.maxStores(),
                view.maxProducts(), employeeLimit(view.maxEmployees(), true, view.kind()),
                employeeLimit(view.maxEmployeesPerStore(), true, view.kind()));
    }

    /**
     * The one rule for an employee limit (total or per store): V1's {@value #FREE_EMPLOYEES} for a V1 company on a free
     * plan when the plan's limit is lower; unlimited ({@code null}) stays unlimited; anything else unchanged.
     */
    public static Integer employeeLimit(Integer limit, boolean migratedFromV1, PlanKind kind) {
        if (limit == null || !migratedFromV1 || kind != PlanKind.FREE) {
            return limit;
        }
        return Math.max(limit, FREE_EMPLOYEES);
    }
}
