package com.keevo.shared.module.application;

import com.keevo.identity.api.PlanKind;
import com.keevo.identity.api.PlanType;
import com.keevo.shared.capability.entitlement.PlanView;
import com.keevo.shared.capability.entitlement.V1Grandfathering;
import com.keevo.shared.module.ModuleCategory;
import com.keevo.shared.module.ModuleManifest;
import com.keevo.shared.module.ModuleState;
import com.keevo.shared.module.TenantModuleStatus;
import com.keevo.shared.module.application.port.TenantModuleStatePort.Plan;
import com.keevo.shared.module.application.port.TenantModuleStatePort.Row;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.keevo.shared.module.TestModuleCatalogs.loaded;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * P07 decision 1 — a company from Keevo V1 ({@code migrated_from_v1}) on the free plan keeps V1's free modules (alerts,
 * report-config, advanced-reports, profitability, counting) and V1's 3 employees; a new free company does not;
 * exports / expenses / multi-store stay paid; ADMIN rows and the owner's choice still win.
 */
class V1GrandfatheringRulesTest {

    private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");
    private static final Plan FREE = new Plan("FREE", PlanKind.FREE, "ACTIVE", null, null, false);
    private static final Plan FREE_V1 = FREE.withMigratedFromV1(true);

    private static ModuleManifest paid(String id) {
        return loaded(id, ModuleCategory.PREMIUM, false).manifest();
    }

    private static ModuleState state(String module, Plan plan, Map<String, Row> rows, Set<String> ownerOff) {
        return ModuleStateRules.stateOf(paid(module), Optional.of(rows), plan, null, ownerOff, NOW);
    }

    @Test
    @DisplayName("flagged FREE tenant: the 5 V1 modules are enabled (no row, and over a PLAN row DISABLED)")
    void flaggedFree() {
        for (String module : V1Grandfathering.MODULES) {
            assertThat(state(module, FREE_V1, Map.of(), Set.of())).as(module).isEqualTo(ModuleState.ENABLED);
            Row planRow = new Row(TenantModuleStatus.DISABLED, null, null, "FREE", Row.ORIGIN_PLAN);
            assertThat(state(module, FREE_V1, Map.of(module, planRow), Set.of())).as(module)
                    .isEqualTo(ModuleState.ENABLED);
            assertThat(PlanModuleRows.granted(FREE_V1, null, module)).isTrue();
            assertThat(PlanModuleRows.rowFor(FREE_V1, NOW, PlanModuleRows.granted(FREE_V1, null, module)).status())
                    .as("plan sync writes ACTIVE, never re-disables").isEqualTo(TenantModuleStatus.ACTIVE);
        }
    }

    @Test
    @DisplayName("new FREE tenant: the same modules stay locked")
    void newFree() {
        for (String module : V1Grandfathering.MODULES) {
            assertThat(state(module, FREE, Map.of(), Set.of())).as(module).isEqualTo(ModuleState.DISABLED);
            assertThat(PlanModuleRows.granted(FREE, null, module)).isFalse();
        }
    }

    @Test
    @DisplayName("exports, expenses and multi-store stay paid even for a V1 company")
    void othersStayPaid() {
        for (String module : List.of("exports", "expenses", "multi-store")) {
            assertThat(state(module, FREE_V1, Map.of(), Set.of())).as(module).isEqualTo(ModuleState.DISABLED);
        }
    }

    @Test
    @DisplayName("an ADMIN row and the owner's choice still win")
    void adminAndOwnerWin() {
        Row adminOff = new Row(TenantModuleStatus.DISABLED, null, null, "FREE", "ADMIN");
        assertThat(state("counting", FREE_V1, Map.of("counting", adminOff), Set.of()))
                .isEqualTo(ModuleState.DISABLED);
        assertThat(state("counting", FREE_V1, Map.of(), Set.of("counting"))).isEqualTo(ModuleState.DISABLED);
    }

    @Test
    @DisplayName("employee limit: 3 for a V1 company on the free plan, unchanged otherwise")
    void employees() {
        PlanView free = new PlanView(PlanType.FREE, PlanKind.FREE, true, null, 1, 500, 1, 1);
        PlanView v1 = V1Grandfathering.apply(free, true);
        assertThat(v1.maxEmployees()).isEqualTo(3);
        assertThat(v1.maxEmployeesPerStore()).isEqualTo(3);
        assertThat(v1.maxStores()).isEqualTo(1);
        assertThat(V1Grandfathering.apply(free, false).maxEmployees()).isEqualTo(1);
        PlanView business = new PlanView(PlanType.FREE, PlanKind.PAID, true, null, null, null, 10, null);
        assertThat(V1Grandfathering.apply(business, true).maxEmployees()).isEqualTo(10);
    }
}
