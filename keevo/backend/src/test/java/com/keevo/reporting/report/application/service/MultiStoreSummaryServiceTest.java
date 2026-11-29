package com.keevo.reporting.report.application.service;

import com.keevo.store.store.adapter.in.api.StoreApiTestSupport;
import com.keevo.shared.capability.notification.WhatsAppSender;
import com.keevo.identity.api.OwnerRecipientResolver;
import com.keevo.reporting.report.domain.model.DeliveryStatus;
import com.keevo.reporting.report.domain.model.EndOfDayReport;
import com.keevo.reporting.report.domain.model.ReportType;
import com.keevo.reporting.report.domain.port.in.GenerateEndOfDayReportUseCase.GenerateReportCommand;
import com.keevo.reporting.report.domain.port.out.EndOfDayReportRepository;
import com.keevo.store.store.domain.port.out.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.*;

/**
 * MultiStoreSummaryServiceTest — TDD GREEN tests for combined multi-store report logic.
 * Story 7.2 — Task 2.4.
 */
@ExtendWith(MockitoExtension.class)
class MultiStoreSummaryServiceTest {

    // 12.2d: the store / identity / subscription API adapters require an explicit, current tenant schema
    @org.junit.jupiter.api.BeforeEach
    void bindTenantContext() {
        com.keevo.shared.infrastructure.persistence.TenantContext.setCurrentTenant("kv_test01");
    }

    @org.junit.jupiter.api.AfterEach
    void clearTenantContext12d() {
        com.keevo.shared.infrastructure.persistence.TenantContext.clear();
    }

    @Mock private EndOfDayReportRepository reportRepository;
    @Mock private StoreRepository storeRepository;
    @Mock private WhatsAppSender whatsAppSender;
    @Mock private DailyReportFormatter formatter;
    @Mock private OwnerRecipientResolver ownerRecipientResolver;

    private MultiStoreSummaryService service;
    private GenerateReportCommand command;

    @BeforeEach
    void setUp() {
        com.keevo.shared.capability.notification.WhatsAppSenderMocks.forwardNotifications(whatsAppSender);
        // P05 (K18): a real WhatsApp provider is configured (without one, reports stay IN_APP_ONLY)
        org.mockito.Mockito.lenient().when(whatsAppSender.isConfigured()).thenReturn(true);
        service = new MultiStoreSummaryService(reportRepository, StoreApiTestSupport.queryPort(storeRepository),
                whatsAppSender, formatter, ownerRecipientResolver);
        command = new GenerateReportCommand(UUID.randomUUID(), UUID.randomUUID(),
                "kv_test01", false, Instant.now(), null);
    }

    private EndOfDayReport stubReport(UUID storeId, String name, int revenue, int sales) {
        return EndOfDayReport.createNew("kv_test01", storeId, name,
                null,
                null,  // actorName
                ReportType.DAILY, LocalDate.now(), "Contenu", revenue, sales, false);
    }

    @Test
    void p07_silentCatchUp_noCombinedSummary() {
        var silent = new GenerateReportCommand(UUID.randomUUID(), null, "kv_test01", true, Instant.now(), null,
                Instant.now(), null, null, null, true);
        service.checkAndGenerateCombinedSummary(silent);
        verifyNoInteractions(reportRepository, whatsAppSender);
        verify(storeRepository, never()).countActive();
    }

    @Test
    void checkAndGenerate_whenSingleStore_shouldDoNothing() {
        when(storeRepository.countActive()).thenReturn(1);
        service.checkAndGenerateCombinedSummary(command);
        verify(reportRepository, never()).allStoresClosedForDate(anyString(), any(), anyInt());
    }

    @Test
    void checkAndGenerate_whenNotAllStoresClosed_shouldDoNothing() {
        when(storeRepository.countActive()).thenReturn(3);
        when(reportRepository.allStoresClosedForDate(anyString(), any(), eq(3))).thenReturn(false);
        service.checkAndGenerateCombinedSummary(command);
        verify(reportRepository, never()).save(any());
    }

    @Test
    void checkAndGenerate_whenCombinedAlreadyExists_shouldDoNothing() {
        when(storeRepository.countActive()).thenReturn(2);
        when(reportRepository.allStoresClosedForDate(anyString(), any(), eq(2))).thenReturn(true);
        EndOfDayReport existing = stubReport(UUID.randomUUID(), "Toutes boutiques", 0, 0);
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY_COMBINED)))
                .thenReturn(List.of(existing));
        service.checkAndGenerateCombinedSummary(command);
        verify(reportRepository, never()).save(any());
    }

    @Test
    void checkAndGenerate_whenAllStoresClosed_shouldSaveCombinedReport() {
        when(storeRepository.countActive()).thenReturn(2);
        when(reportRepository.allStoresClosedForDate(anyString(), any(), eq(2))).thenReturn(true);
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY_COMBINED)))
                .thenReturn(List.of());
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY)))
                .thenReturn(List.of(
                        stubReport(UUID.randomUUID(), "Boutique A", 100000, 5),
                        stubReport(UUID.randomUUID(), "Boutique B", 80000, 4)
                ));
        when(formatter.formatCombinedSummary(anyString(), any(), anyInt(), anyInt(), any(), any())).thenReturn("Résumé combiné");
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(anyString())).thenReturn(Optional.empty());

        service.checkAndGenerateCombinedSummary(command);

        verify(reportRepository, atLeast(1)).save(argThat(r ->
                r.getReportType() == ReportType.DAILY_COMBINED));
    }

    @Test
    void checkAndGenerate_whenAllStoresClosed_shouldSendWhatsApp() {
        when(storeRepository.countActive()).thenReturn(2);
        when(reportRepository.allStoresClosedForDate(anyString(), any(), eq(2))).thenReturn(true);
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY_COMBINED)))
                .thenReturn(List.of());
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY)))
                .thenReturn(List.of(stubReport(UUID.randomUUID(), "A", 50000, 3)));
        when(formatter.formatCombinedSummary(anyString(), any(), anyInt(), anyInt(), any(), any())).thenReturn("Résumé");
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(anyString())).thenReturn(Optional.of("+237600000999"));

        service.checkAndGenerateCombinedSummary(command);

        verify(whatsAppSender, times(1)).sendReport(anyString(), anyString());
    }

    @Test
    void checkAndGenerate_whenDeliveryFails_shouldMarkFailed() {
        when(storeRepository.countActive()).thenReturn(2);
        when(reportRepository.allStoresClosedForDate(anyString(), any(), eq(2))).thenReturn(true);
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY_COMBINED)))
                .thenReturn(List.of());
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY)))
                .thenReturn(List.of(stubReport(UUID.randomUUID(), "A", 50000, 3)));
        when(formatter.formatCombinedSummary(anyString(), any(), anyInt(), anyInt(), any(), any())).thenReturn("Résumé");
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(anyString())).thenReturn(Optional.of("+237600000999"));
        doThrow(new RuntimeException("WhatsApp error")).when(whatsAppSender).sendReport(anyString(), anyString());

        service.checkAndGenerateCombinedSummary(command);

        // Verify the combined report was saved twice (once before delivery, once after failure)
        verify(reportRepository, times(2)).save(argThat(r ->
                r.getReportType() == ReportType.DAILY_COMBINED));
    }

    // ── P05 (K18): the combined report is « Envoyé » only after a real attempt ──

    private void allClosedWithOwnerPhone() {
        when(storeRepository.countActive()).thenReturn(2);
        when(reportRepository.allStoresClosedForDate(anyString(), any(), eq(2))).thenReturn(true);
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY_COMBINED)))
                .thenReturn(List.of());
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY)))
                .thenReturn(List.of(stubReport(UUID.randomUUID(), "A", 50000, 3)));
        when(formatter.formatCombinedSummary(anyString(), any(), anyInt(), anyInt(), any(), any())).thenReturn("Résumé");
        lenient().when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(anyString()))
                .thenReturn(Optional.of("+237600000999"));
    }

    @Test
    void p05_combinedSent_countsTheAttempt() {
        allClosedWithOwnerPhone();

        service.checkAndGenerateCombinedSummary(command);

        verify(reportRepository, atLeast(1)).save(argThat(r -> r.getReportType() == ReportType.DAILY_COMBINED
                && r.getDeliveryStatus() == com.keevo.reporting.report.domain.model.DeliveryStatus.SENT
                && r.getDeliveryAttempts() == 1));
    }

    @Test
    void p05_whatsAppNotConfigured_combinedStaysInApp() {
        allClosedWithOwnerPhone();
        when(whatsAppSender.isConfigured()).thenReturn(false);

        service.checkAndGenerateCombinedSummary(command);

        verify(reportRepository, atLeast(1)).save(argThat(r -> r.getReportType() == ReportType.DAILY_COMBINED
                && r.getDeliveryStatus() == com.keevo.reporting.report.domain.model.DeliveryStatus.IN_APP_ONLY));
        verify(whatsAppSender, never()).sendNotification(anyString(), any());
    }

    @Test
    void p05_combined_carriesTheWidestPeriodOfTheStoreReports() {
        when(storeRepository.countActive()).thenReturn(2);
        when(reportRepository.allStoresClosedForDate(anyString(), any(), eq(2))).thenReturn(true);
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY_COMBINED)))
                .thenReturn(List.of());
        EndOfDayReport caughtUp = EndOfDayReport.createNew("kv_test01", UUID.randomUUID(), "A", null, null,
                ReportType.DAILY, LocalDate.now(),
                "📊 Rapport global — A\n📅 28 novembre 2026\n🗓 Période : du 23 novembre 2026 au 28 novembre 2026\n",
                5000, 3, true);
        when(reportRepository.findByDateAndTenant(any(), anyString(), eq(ReportType.DAILY)))
                .thenReturn(List.of(caughtUp, stubReport(UUID.randomUUID(), "B", 1000, 1)));
        when(formatter.formatCombinedSummary(anyString(), any(), anyInt(), anyInt(), any(), any())).thenReturn("R");
        lenient().when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(anyString())).thenReturn(Optional.empty());

        service.checkAndGenerateCombinedSummary(command);

        verify(formatter).formatCombinedSummary(anyString(), any(), eq(6000), eq(4),
                eq(LocalDate.of(2026, 11, 23)), any());
    }
}
