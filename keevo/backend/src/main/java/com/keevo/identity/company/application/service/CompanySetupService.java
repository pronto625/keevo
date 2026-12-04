package com.keevo.identity.company.application.service;

import com.keevo.identity.company.application.service.CompanyProfileService.FullProfile;
import com.keevo.identity.company.domain.model.CompanyCategory;
import com.keevo.identity.onboarding.domain.port.in.SetupSectorOnboardingUseCase;
import com.keevo.store.api.StoreCommandPort;
import com.keevo.store.api.StoreProfilePatch;
import com.keevo.store.api.StoreQueryPort;
import com.keevo.store.api.StoreType;
import com.keevo.store.api.StoreView;
import com.keevo.store.api.UpdateStoreInput;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Story 22.19 (D2) — the end of the app's sign-up steps ({@code POST /account/company/setup/complete}): marks them
 * finished and runs the sector onboarding once (sector from the company category: template categories, preferences,
 * module activation rules), in one transaction. Idempotent: a second call changes nothing.
 *
 * <p>The first shop is created with the company (before the category is chosen), so it had no category and the app
 * showed « Autres » although the merchant had picked « Mode &amp; Vêtements »: every active shop (never a warehouse) still
 * without a category takes the company's (test E2E du 04/12/2026). A category already set is never overwritten.
 */
@Service
public class CompanySetupService {

    private final CompanyProfileService profiles;
    private final SetupSectorOnboardingUseCase onboarding;
    private final StoreQueryPort storeQueries;
    private final StoreCommandPort storeCommands;

    public CompanySetupService(CompanyProfileService profiles, SetupSectorOnboardingUseCase onboarding,
                               StoreQueryPort storeQueries, StoreCommandPort storeCommands) {
        this.profiles = profiles;
        this.onboarding = onboarding;
        this.storeQueries = storeQueries;
        this.storeCommands = storeCommands;
    }

    @Transactional
    public FullProfile complete(String tenantSchema, UUID actorId) {
        FullProfile profile = profiles.completeSetup(tenantSchema);
        onboarding.onboardIfAbsent(CompanyCategory.sector(profile.category()), profile.displayName(), actorId);
        CompanyCategory.of(profile.category()).ifPresent(category -> {
            for (StoreView store : storeQueries.findAllActive(tenantSchema)) {
                if (store.type() == StoreType.STORE && store.category() == null) {
                    storeCommands.update(tenantSchema, new UpdateStoreInput(store.id(), store.name(), store.address(),
                            store.phone(), actorId, new StoreProfilePatch(category, null, null, null, null)));
                }
            }
        });
        return profile;
    }
}
