package com.keevo.reporting.report.application.service;

import com.keevo.reporting.report.domain.model.EndOfDayReportData;
import com.keevo.reporting.report.domain.model.EndOfDayReportData.EmployeeEntry;
import com.keevo.reporting.report.domain.model.EndOfDayReportData.TopProductEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DailyReportFormatterTest — TDD GREEN tests for WhatsApp text formatting.
 * Story 7.2 — Task 1.3.
 *
 * <p>Pure unit tests — no mocks needed.
 */
class DailyReportFormatterTest {

    private DailyReportFormatter formatter;

    @BeforeEach
    void setUp() {
        formatter = new DailyReportFormatter();
    }

    private EndOfDayReportData sampleData(int sales, int revenue) {
        return new EndOfDayReportData(
                "Boutique Kinshasa",
                LocalDate.of(2026, 5, 15),
                LocalTime.of(20, 30),
                false,
                false,
                sales,
                revenue,
                100000,
                50000,
                sales > 0 ? revenue / sales : 0,
                List.of(new TopProductEntry("iPhone 14", 3, 90000),
                         new TopProductEntry("Câble USB", 5, 10000)),
                List.of(new EmployeeEntry("Alice", 8, 120000),
                        new EmployeeEntry("Propriétaire", 1, 3000)),
                2,
                1,
                5000,
                null
        );
    }

    @Test
    void format_salesCountAgreesInNumber() {
        // Device test: « Jean Kamga : 1 ventes ».
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("• Alice : 8 ventes — ")
                .contains("• Propriétaire : 1 vente — ")
                .doesNotContain("1 ventes");
    }

    @Test
    void format_shouldContainStoreName() {
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("Boutique Kinshasa");
    }

    @Test
    void format_shouldContainDate() {
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("15 mai 2026");
    }

    @Test
    void format_shouldContainClosureTime() {
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("20h30");
    }

    @Test
    void format_shouldContainClosureTypeManuel() {
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("Manuel");
    }

    @Test
    void format_shouldContainTotalRevenue() {
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("FCFA");
    }

    @Test
    void format_shouldContainTopProductEntry() {
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("iPhone 14");
    }

    @Test
    void format_shouldContainEmployeeName() {
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("Alice");
    }

    @Test
    void format_whenNoSales_shouldReturnAucuneVenteMessage() {
        EndOfDayReportData empty = new EndOfDayReportData(
                "Boutique Test", LocalDate.now(), LocalTime.NOON, true,
                false,
                0, 0, 0, 0, 0,
                List.of(), List.of(), 0, 0, 0, null
        );
        String result = formatter.format(empty);
        assertThat(result).contains("Aucune vente");
    }

    @Test
    void format_shouldContainLowStockAlert() {
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("Alertes stock");
    }

    @Test
    void format_shouldContainPendingSalesIfAny() {
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("attente");
    }

    @Test
    void format_automaticClosure_shouldContainAutoLabel() {
        EndOfDayReportData autoData = new EndOfDayReportData(
                "Boutique Auto", LocalDate.now(), LocalTime.MIDNIGHT, true,
                false,
                2, 30000, 20000, 10000, 15000,
                List.of(), List.of(), 0, 0, 0, null
        );
        String result = formatter.format(autoData);
        assertThat(result).contains("Auto");
    }
    @Test
    void format_globalReport_titleContainsRapportGlobal() {
        // Story 7.6 AC5: global report header = "Rapport global — <storeName>"
        String result = formatter.format(sampleData(5, 150000));
        assertThat(result).contains("Rapport global \u2014 Boutique Kinshasa");
    }

    @Test
    void formatEmployee_titleContainsRapportDuJourAndEmployeeName() {
        // Story 7.6 AC5: employee report header = "Rapport du jour — <storeName> | <employeeName>"
        EndOfDayReportData empData = new EndOfDayReportData(
                "Boutique Kinshasa",
                LocalDate.of(2026, 5, 15),
                LocalTime.of(20, 30),
                false, false,
                3, 60000, 60000, 0, 20000,
                List.of(), List.of(), 0, 0, 0,
                "Alice Dupont"
        );
        String result = formatter.formatEmployee(empData);
        assertThat(result).contains("Rapport du jour \u2014 Boutique Kinshasa");
        assertThat(result).contains("Alice Dupont");
    }
    // ── P05 (K18): a catching-up closure states its real period ──

    @Test
    void format_catchingUpReport_statesItsRealPeriod() {
        String result = formatter.format(sampleData(5, 150000).withPeriodStart(LocalDate.of(2026, 5, 10)));
        assertThat(result).contains("🗓 Période : du 10 mai 2026 au 15 mai 2026\n");
        String emp = formatter.formatEmployee(sampleData(5, 150000).withPeriodStart(LocalDate.of(2026, 5, 10)));
        assertThat(emp).contains("Période : du 10 mai 2026 au 15 mai 2026");
    }

    @Test
    void format_sameDayReport_hasNoPeriodLine_andKeepsItsLayout() {
        String result = formatter.format(sampleData(5, 150000).withPeriodStart(LocalDate.of(2026, 5, 15)));
        assertThat(result).doesNotContain("Période").contains("(Manuel)\n\n💰");
        assertThat(sampleData(5, 150000).withPeriodStart(LocalDate.of(2026, 5, 15)).periodStart()).isNull();
    }

    @Test
    void p05_combinedSummary_statesThePeriod_andTheStoreLineIsReadBack() {
        String combined = formatter.formatCombinedSummary("28 novembre 2026", List.of(), 0, 0,
                LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 28));
        assertThat(combined).contains("🗓 Période : du 23 novembre 2026 au 28 novembre 2026");
        assertThat(formatter.formatCombinedSummary("28 novembre 2026", List.of(), 0, 0,
                LocalDate.of(2026, 11, 28), LocalDate.of(2026, 11, 28))).doesNotContain("Période");

        String store = formatter.format(sampleData(5, 150000).withPeriodStart(LocalDate.of(2026, 5, 10)));
        assertThat(DailyReportFormatter.periodStartOf(store)).contains(LocalDate.of(2026, 5, 10));
        assertThat(DailyReportFormatter.periodStartOf("Contenu")).isEmpty();
    }

    @Test
    void p05_noSaleOverACaughtUpPeriod_doesNotSayToday() {
        String result = formatter.format(sampleData(0, 0).withPeriodStart(LocalDate.of(2026, 5, 10)));
        assertThat(result).contains("Période").contains("Aucune vente enregistrée sur la période.")
                .doesNotContain("aujourd'hui");
        assertThat(formatter.format(sampleData(0, 0))).contains("Aucune vente enregistrée aujourd'hui.");
    }
}
