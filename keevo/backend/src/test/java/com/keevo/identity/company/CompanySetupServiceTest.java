package com.keevo.identity.company;

import com.keevo.identity.company.application.service.CompanyProfileService;
import com.keevo.identity.company.application.service.CompanySetupService;
import com.keevo.identity.company.domain.model.CompanyCategory;
import com.keevo.identity.onboarding.domain.model.SectorType;
import com.keevo.identity.onboarding.domain.port.in.SetupSectorOnboardingUseCase;
import com.keevo.store.api.StoreCategory;
import com.keevo.store.api.StoreCommandPort;
import com.keevo.store.api.StoreQueryPort;
import com.keevo.store.api.StoreType;
import com.keevo.store.api.StoreView;
import com.keevo.store.api.UpdateStoreInput;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DisplayName("CompanySetupService — Story 22.19 (D2, D9)")
class CompanySetupServiceTest {

    @Test
    @DisplayName("setup/complete marks the steps and runs the sector onboarding of the category")
    void completeRunsSectorOnboarding() {
        CompanyProfileService profiles = mock(CompanyProfileService.class);
        SetupSectorOnboardingUseCase onboarding = mock(SetupSectorOnboardingUseCase.class);
        UUID owner = UUID.randomUUID();
        var profile = new CompanyProfileService.FullProfile(null, "Épicerie Aicha", null, "food", null, null, null,
                null, null, "CM", false, true);
        when(profiles.completeSetup("kv_s1")).thenReturn(profile);

        assertThat(new CompanySetupService(profiles, onboarding, mock(StoreQueryPort.class), mock(StoreCommandPort.class))
                .complete("kv_s1", owner)).isSameAs(profile);

        verify(onboarding).onboardIfAbsent(SectorType.FOOD_GROCERY, "Épicerie Aicha", owner);
    }

    private static StoreView store(String name, StoreCategory category) {
        return new StoreView(UUID.randomUUID(), name, StoreType.STORE, "Akwa", "+237690000001", true, Instant.now(),
                Instant.now(), category, null, null, null, "CM", false);
    }

    @Test
    @DisplayName("the shops still without a category take the company's; a chosen category and a warehouse are kept")
    void shopsTakeTheCompanyCategory() {
        CompanyProfileService profiles = mock(CompanyProfileService.class);
        StoreQueryPort queries = mock(StoreQueryPort.class);
        StoreCommandPort commands = mock(StoreCommandPort.class);
        UUID owner = UUID.randomUUID();
        when(profiles.completeSetup("kv_s1")).thenReturn(new CompanyProfileService.FullProfile(null, "Boutique Marie",
                null, "fashion", null, null, null, null, null, "CM", false, true));
        StoreView first = store("Boutique Marie", null);
        StoreView chosen = store("Boutique Bonapriso", StoreCategory.OTHER);
        StoreView warehouse = new StoreView(UUID.randomUUID(), "Entrepôt", StoreType.WAREHOUSE, null, null, true,
                Instant.now(), Instant.now(), null, null, null, null, "CM", false);
        when(queries.findAllActive("kv_s1")).thenReturn(List.of(first, chosen, warehouse));

        new CompanySetupService(profiles, mock(SetupSectorOnboardingUseCase.class), queries, commands).complete("kv_s1", owner);

        ArgumentCaptor<UpdateStoreInput> update = ArgumentCaptor.forClass(UpdateStoreInput.class);
        verify(commands, times(1)).update(eq("kv_s1"), update.capture());
        assertThat(update.getValue().storeId()).isEqualTo(first.id());
        assertThat(update.getValue().name()).isEqualTo("Boutique Marie");
        assertThat(update.getValue().address()).isEqualTo("Akwa");
        assertThat(update.getValue().phone()).isEqualTo("+237690000001");
        assertThat(update.getValue().profile().category()).isEqualTo("fashion");
    }

    @Test
    @DisplayName("no company category: the shops are left as they are")
    void noCategoryNoChange() {
        CompanyProfileService profiles = mock(CompanyProfileService.class);
        StoreQueryPort queries = mock(StoreQueryPort.class);
        StoreCommandPort commands = mock(StoreCommandPort.class);
        when(profiles.completeSetup("kv_s1")).thenReturn(new CompanyProfileService.FullProfile(null, "Boutique",
                null, null, null, null, null, null, null, "CM", false, true));

        new CompanySetupService(profiles, mock(SetupSectorOnboardingUseCase.class), queries, commands)
                .complete("kv_s1", UUID.randomUUID());

        verifyNoInteractions(queries, commands);
    }

    @Test
    @DisplayName("category → sector: the Bref import table, OTHER for the rest or none")
    void sectors() {
        assertThat(CompanyCategory.sector("food")).isEqualTo(SectorType.FOOD_GROCERY);
        assertThat(CompanyCategory.sector("fashion")).isEqualTo(SectorType.CLOTHING);
        assertThat(CompanyCategory.sector("telecom")).isEqualTo(SectorType.ELECTRONICS);
        assertThat(CompanyCategory.sector("automotive")).isEqualTo(SectorType.HARDWARE);
        assertThat(CompanyCategory.sector("beauty")).isEqualTo(SectorType.OTHER);
        assertThat(CompanyCategory.sector(null)).isEqualTo(SectorType.OTHER);
    }

    @Test
    @DisplayName("the accepted categories are listed by their French labels, never raw keys")
    void acceptedInFrench() {
        assertThat(CompanyCategory.accepted()).contains("Immobilier", "Alimentation", "Mode et vêtements")
                .doesNotContain("real_estate");
    }

    @Test
    @DisplayName("a French label from the message is accepted too (case and accents ignored)")
    void labelsAccepted() {
        assertThat(CompanyCategory.resolve("Immobilier")).contains("real_estate");
        assertThat(CompanyCategory.resolve("beaute et cosmetiques")).contains("beauty");
        assertThat(CompanyCategory.resolve(" food ")).contains("food");
        assertThat(CompanyCategory.resolve("Boulangerie")).isEmpty();
    }
}
