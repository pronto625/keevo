package com.keevo.inventory.counting.adapter.in.rest;

import com.keevo.inventory.counting.domain.port.out.InventorySessionRepository;
import com.keevo.inventory.counting.adapter.in.rest.dto.InventoryGapReportResponseDto;
import com.keevo.shared.event.catalog.counting.InventoryReportGeneratedEvent;
import com.keevo.inventory.counting.domain.model.InventoryGapReport;
import com.keevo.inventory.counting.domain.port.in.GenerateGapReportQuery;
import com.keevo.inventory.counting.domain.port.in.GenerateGapReportUseCase;
import com.keevo.inventory.counting.domain.service.InventoryReportTextFormatter;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.infrastructure.web.ApiResponseWrapper;
import com.keevo.shared.module.RequiresEntitlement;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;
import com.keevo.shared.infrastructure.security.CurrentActor;

/**
 * REST controller for inventory gap report generation and export.
 * Story 6.3 — Gap Analysis Report.
 */
@RestController
@RequestMapping("/api/v1/inventory/sessions/{sessionId}")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','EMPLOYEE','VIEWER')")
@Tag(name = "Inventory Report", description = "Inventory gap report generation and export")
public class InventoryReportController {

    private final GenerateGapReportUseCase generateGapReportUseCase;
    private final InventoryReportTextFormatter textFormatter;
    private final ApplicationEventPublisher eventPublisher;
    private final InventorySessionRepository sessionRepository; // Story 16.13 (reprise): read scope

    private com.keevo.identity.api.UserQueryPort users; // P07 (S1): the actor's first name; null in unit tests

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setUsers(com.keevo.identity.api.UserQueryPort users) {
        this.users = users;
    }

    public InventoryReportController(GenerateGapReportUseCase generateGapReportUseCase,
                                      InventoryReportTextFormatter textFormatter,
                                      ApplicationEventPublisher eventPublisher,
                                      InventorySessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
        this.generateGapReportUseCase = generateGapReportUseCase;
        this.textFormatter = textFormatter;
        this.eventPublisher = eventPublisher;
    }

    @Operation(summary = "Generate gap analysis report for an inventory session")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Gap report generated"),
            @ApiResponse(responseCode = "404", description = "Session not found")
    })
    @RequiresEntitlement(value = "counting", access = RequiresEntitlement.Access.READ)
    @GetMapping("/gap-report")
    public ResponseEntity<ApiResponseWrapper<InventoryGapReportResponseDto>> getGapReport(
            @PathVariable UUID sessionId) {
        UUID actorId = extractActorId();
        CountingReadScope.requireSessionReadable(sessionRepository, sessionId); // 16.13 (reprise): before computing
        InventoryGapReport report = generateGapReportUseCase.execute(
                new GenerateGapReportQuery(sessionId, actorId));

        publishAuditEvent(sessionId, actorId, report.getStoreId());

        return ResponseEntity.ok(ApiResponseWrapper.ok(
                InventoryGapReportResponseDto.fromDomain(report)));
    }

    @Operation(summary = "Get WhatsApp-formatted text report")
    @RequiresEntitlement(value = "counting", access = RequiresEntitlement.Access.READ)
    @GetMapping("/gap-report/text")
    public ResponseEntity<ApiResponseWrapper<String>> getGapReportText(
            @PathVariable UUID sessionId,
            @RequestParam(required = false) String format) {
        UUID actorId = extractActorId();
        CountingReadScope.requireSessionReadable(sessionRepository, sessionId); // 16.13 (reprise): before computing
        InventoryGapReport report = generateGapReportUseCase.execute(
                new GenerateGapReportQuery(sessionId, actorId));
        // P07 (S1) — signed with the actor's first name, never his number: the token's first name, else his account's
        // (one primary-key read — an owner's token carries none), else the role label (« Le propriétaire »); the
        // optional format=detailed gives every shortage and surplus (V1 « Télécharger le rapport »)
        String signature = signature(actorFirstName(actorId));
        String text = DETAILED.equalsIgnoreCase(format)
                ? textFormatter.formatDetailedText(report, signature)
                : textFormatter.formatWhatsApp(report, signature);
        return ResponseEntity.ok(ApiResponseWrapper.ok(text));
    }

    static final String DETAILED = "detailed";
    /** Defensive only: CurrentActor.actorLabel() always gives a role label when the token has no first name. */
    static final String SIGNATURE_FALLBACK = "Propriétaire";

    /** The token's first name, else the account's, else the role label. */
    String actorFirstName(UUID actorId) {
        String label = CurrentActor.actorLabel();
        if (CurrentActor.authentication() != null
                && CurrentActor.authentication().getDetails() instanceof com.keevo.shared.infrastructure.security.AuthDetails ad
                && ad.firstName() != null && !ad.firstName().isBlank()) {
            return label;
        }
        if (users != null) {
            var name = users.findFirstName(actorId);
            if (name.isPresent()) {
                return name.get();
            }
        }
        return label;
    }

    static String signature(String actorLabel) {
        return actorLabel == null || actorLabel.isBlank() ? SIGNATURE_FALLBACK : actorLabel.strip();
    }

    private UUID extractActorId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return UUID.fromString(auth.getName());
    }

    private void publishAuditEvent(UUID sessionId, UUID actorId, UUID storeId) {
        String tenantId = TenantContext.getCurrentTenant();
        eventPublisher.publishEvent(new InventoryReportGeneratedEvent(
                sessionId, actorId, tenantId, Instant.now(), storeId));
    }
}
