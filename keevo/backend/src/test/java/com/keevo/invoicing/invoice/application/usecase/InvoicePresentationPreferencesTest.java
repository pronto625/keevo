package com.keevo.invoicing.invoice.application.usecase;

import com.keevo.invoicing.invoice.domain.model.DocumentPreferences;
import com.keevo.invoicing.invoice.domain.model.InvoiceTemplate;
import com.keevo.invoicing.invoice.domain.model.TicketWidth;
import com.keevo.invoicing.invoice.domain.port.out.InvoicePresentationRepository;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceRepository;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceSignatureLimits;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceSignatureNormalizer;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceSignatureStorage;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.event.catalog.invoicing.DocumentPreferencesUpdatedEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("InvoicePresentationUseCase — document defaults, logo watermark owner-only (P10)")
class InvoicePresentationPreferencesTest {

    private static final UUID ACTOR = UUID.randomUUID();
    private final InvoicePresentationRepository presentations = mock(InvoicePresentationRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final AtomicReference<DocumentPreferences> stored = new AtomicReference<>(DocumentPreferences.DEFAULTS);
    private final InvoicePresentationUseCase useCase;

    InvoicePresentationPreferencesTest() {
        InvoiceSignatureLimits limits = mock(InvoiceSignatureLimits.class);
        when(limits.maxUploadBytes()).thenReturn(1_000_000);
        when(presentations.preferences()).thenAnswer(i -> stored.get());
        doAnswer(i -> {
            stored.set(i.getArgument(0));
            return null;
        }).when(presentations).savePreferences(any(), any(), any());
        useCase = new InvoicePresentationUseCase(mock(InvoiceRepository.class), presentations,
                mock(InvoiceSignatureStorage.class), mock(InvoiceSignatureNormalizer.class), events, limits,
                Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void as(String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                ACTOR.toString(), null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private DocumentPreferences update(Optional<Integer> days, Optional<Boolean> watermark) {
        return useCase.updatePreferences(null, null, days, watermark, ACTOR, "tenant_a");
    }

    @Test
    @DisplayName("owner: true saved and audited; absent field (V1 2.0.1 body) unchanged; null → back to false")
    void owner() {
        as("OWNER");
        assertThat(update(null, Optional.of(true)).logoWatermark()).isTrue();
        DocumentPreferences kept = useCase.updatePreferences(Optional.of(InvoiceTemplate.CLASSIC), null, null, null,
                ACTOR, "tenant_a");
        assertThat(kept.logoWatermark()).as("absent = unchanged").isTrue();
        assertThat(kept.template()).isEqualTo(InvoiceTemplate.CLASSIC);
        assertThat(update(null, Optional.empty()).logoWatermark()).as("null = default").isFalse();

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.times(3)).publishEvent(captor.capture());
        List<Boolean> flags = captor.getAllValues().stream()
                .map(e -> ((DocumentPreferencesUpdatedEvent) e).logoWatermark()).toList();
        assertThat(flags).containsExactly(true, true, false);
    }

    @Test
    @DisplayName("non-owner (custom role with INVOICE_MANAGE): changing the flag → 403 French, nothing saved")
    void nonOwnerChange() {
        as("MANAGER");
        assertThatThrownBy(() -> update(Optional.of(45), Optional.of(true)))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
                    assertThat(e.getUserMessage()).isEqualTo("Seul le propriétaire peut changer le logo en filigrane");
                });
        verify(presentations, never()).savePreferences(any(), any(), any());
        stored.set(new DocumentPreferences(null, null, null, true));
        assertThatThrownBy(() -> update(null, Optional.empty())).isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("non-owner: the current value sent back (full-object PUT) or absent is accepted")
    void nonOwnerSameValue() {
        as("EMPLOYEE");
        stored.set(new DocumentPreferences(null, TicketWidth.MM_58, null, true));
        DocumentPreferences saved = update(Optional.of(60), Optional.of(true));
        assertThat(saved.publicLinkDays()).isEqualTo(60);
        assertThat(saved.logoWatermark()).isTrue();
        assertThat(update(Optional.of(61), null).logoWatermark()).isTrue();
        stored.set(DocumentPreferences.DEFAULTS);
        assertThat(update(null, Optional.empty()).logoWatermark()).as("null when already false").isFalse();
    }
}
