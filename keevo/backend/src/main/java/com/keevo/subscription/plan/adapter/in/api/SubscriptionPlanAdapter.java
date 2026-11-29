package com.keevo.subscription.plan.adapter.in.api;

import com.keevo.identity.api.PlanKind;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.capability.entitlement.PlanLimitCheck;
import com.keevo.shared.capability.entitlement.PlanProfile;
import com.keevo.shared.capability.entitlement.PlanView;
import com.keevo.shared.capability.entitlement.TenantPlanQuery;
import com.keevo.subscription.plan.application.service.PlanLimitGuard;
import com.keevo.subscription.plan.domain.model.Subscription;
import com.keevo.subscription.plan.domain.port.out.SubscriptionRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.function.IntSupplier;

/**
 * Implements {@link TenantPlanQuery} and {@link PlanLimitCheck} (Story 12.2d) over the
 * tenant-bound {@link SubscriptionRepository} and {@link PlanLimitGuard}. No transaction of its own:
 * the check runs in the caller's transaction, before its guarded write.
 */
@Component
class SubscriptionPlanAdapter implements TenantPlanQuery, PlanLimitCheck {

    private final SubscriptionRepository subscriptionRepository;
    private final PlanLimitGuard planLimitGuard;
    private final com.keevo.shared.capability.entitlement.TenantOriginQuery origin; // P07 decision 1

    SubscriptionPlanAdapter(SubscriptionRepository subscriptionRepository, PlanLimitGuard planLimitGuard) {
        this(subscriptionRepository, planLimitGuard, com.keevo.shared.capability.entitlement.TenantOriginQuery.NONE);
    }

    @org.springframework.beans.factory.annotation.Autowired
    SubscriptionPlanAdapter(SubscriptionRepository subscriptionRepository, PlanLimitGuard planLimitGuard,
                            com.keevo.shared.capability.entitlement.TenantOriginQuery origin) {
        this.subscriptionRepository = subscriptionRepository;
        this.planLimitGuard = planLimitGuard;
        this.origin = origin;
    }

    @Override
    public Optional<PlanView> findCurrentPlan(String tenantSchema) {
        TenantContext.requireCurrent(tenantSchema);
        return subscriptionRepository.findActivePlan()
                .map(s -> view(s, planLimitGuard.kind(s.getPlanType()), planLimitGuard.profile(s.getPlanType())));
    }

    /**
     * P07 decision 1 — the employee checks only: a V1 company on the free plan keeps V1's employee limit. The flag is
     * read here (one indexed lookup, free plans only), never for the product / store checks.
     */
    private PlanView withV1Employees(PlanView plan) {
        if (plan == null || plan.kind() != com.keevo.identity.api.PlanKind.FREE) {
            return plan;
        }
        return com.keevo.shared.capability.entitlement.V1Grandfathering.apply(plan,
                origin.migratedFromV1(TenantContext.getCurrentTenant()));
    }

    @Override
    public void checkStoreLimit(PlanView plan, int currentStores) {
        planLimitGuard.checkStoreLimit(requirePlan(plan), currentStores);
    }

    @Override
    public void checkProductLimit(PlanView plan, IntSupplier currentProducts) {
        planLimitGuard.checkProductLimit(requirePlan(plan), currentProducts);
    }

    @Override
    public int remainingProducts(PlanView plan, IntSupplier currentProducts) {
        return planLimitGuard.remainingProducts(requirePlan(plan), currentProducts);
    }

    @Override
    public void checkEmployeeLimit(PlanView plan, int currentEmployees) {
        planLimitGuard.checkEmployeeLimit(withV1Employees(requirePlan(plan)), currentEmployees);
    }

    @Override
    public void checkStoreEmployeeLimit(PlanView plan, int currentInStore) {
        planLimitGuard.checkStoreEmployeeLimit(withV1Employees(requirePlan(plan)), currentInStore);
    }

    private static PlanView requirePlan(PlanView plan) {
        if (plan == null) {
            throw new DomainException(ErrorCode.SUBSCRIPTION_NOT_FOUND, "Aucun abonnement actif");
        }
        return plan;
    }

    static PlanView view(Subscription s, PlanKind kind, PlanProfile profile) {
        return new PlanView(s.getPlanType(), kind, s.isActive(), s.getExpiresAt(), profile);
    }
}
