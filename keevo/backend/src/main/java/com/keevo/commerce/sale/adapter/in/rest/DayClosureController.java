package com.keevo.commerce.sale.adapter.in.rest;

import com.keevo.shared.infrastructure.security.CurrentActor;
import com.keevo.commerce.sale.adapter.in.rest.dto.*;
import com.keevo.commerce.sale.domain.model.DayClosure;
import com.keevo.commerce.sale.domain.port.in.CloseDayUseCase;
import com.keevo.commerce.sale.domain.port.in.CloseDayUseCase.CloseDayCommand;
import com.keevo.commerce.sale.domain.port.out.DayClosureRepository;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.security.JwtTokenProvider;
import com.keevo.shared.infrastructure.web.ApiResponseWrapper;
import com.keevo.shared.module.RequiresEntitlement;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/**
 * DayClosureController — REST controller for day closure operations.
 * Story 4.4 — Clôture Journalière & Historique des Ventes
 */
@RestController
@RequestMapping("/api/v1/day-closures")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','EMPLOYEE','VIEWER')")
public class DayClosureController {

    private static final ZoneId WAT = ZoneId.of("Africa/Lagos");

    private final CloseDayUseCase closeDayUseCase;
    private final DayClosureRepository dayClosureRepository;
    private final JwtTokenProvider jwtTokenProvider;

    /** P05 (K18) — the real period of a closure; {@code null} in tests built by hand (no period then). */
    private com.keevo.commerce.sale.application.service.ClosurePeriodService closurePeriods;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setClosurePeriods(com.keevo.commerce.sale.application.service.ClosurePeriodService closurePeriods) {
        this.closurePeriods = closurePeriods;
    }

    public DayClosureController(CloseDayUseCase closeDayUseCase,
                                 DayClosureRepository dayClosureRepository,
                                 JwtTokenProvider jwtTokenProvider) {
        this.closeDayUseCase = closeDayUseCase;
        this.dayClosureRepository = dayClosureRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    /**
     * POST /api/v1/day-closures — Manually close the day for a store.
     *
     * @return 201 Created with DayClosureResponseDto
     * @throws 409 Conflict if day already closed
     */
    @RequiresEntitlement("pos")
    @PostMapping
    public ResponseEntity<ApiResponseWrapper<DayClosureResponseDto>> closeDay(
            @Valid @RequestBody CloseDayRequestDto request,
            HttpServletRequest httpRequest) {

        // An employee closes only the day of the store they are assigned to (same guard
        // as the sync push, DayClosureSyncHandler).
        UUID assignedStoreId = CurrentActor.assignedStoreId();
        if (assignedStoreId != null && !assignedStoreId.equals(request.storeId())) {
            throw new DomainException(ErrorCode.FORBIDDEN, "Employee cannot close another store's day");
        }

        UUID actorId = extractActorId(httpRequest);
        String tenantId = extractTenantId(httpRequest);

        CloseDayCommand command = new CloseDayCommand(
                request.storeId(),
                actorId,
                tenantId,
                false, // manual closure
                request.id(),
                request.closedAt()
        );

        var closure = closeDayUseCase.closeDay(command);
        var summary = closure.getSummary();

        // Build a response DTO from the closure
        DayClosureSummaryDto summaryDto = new DayClosureSummaryDto(
                summary.totalSales(),
                summary.totalRevenue(),
                summary.topProductId(),
                summary.topProductName(),
                summary.topProductQty(),
                summary.cashAmount(),
                summary.momoAmount(),
                summary.pendingSalesCount(),
                summary.pendingSalesTotal()
        );

        DayClosureResponseDto response = withPeriod(closure, summaryDto);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.ok(response));
    }

    /**
     * GET /api/v1/day-closures?storeId={storeId}&date={date} — Get closure for a store on a date.
     * Story 12.6 — the OWNER reads any store. P05 (K23) — a store member (seller, manager, viewer with an assigned
     * store) reads the closures of HIS store only (V1: the employee sees the frozen figures of the day he closed);
     * another store, or no assigned store → 403 « Vous ne pouvez consulter que la clôture de votre boutique. ».
     *
     * @return 200 OK with DayClosureResponseDto or 404 if not found
     */
    @RequiresEntitlement(value = "pos", access = RequiresEntitlement.Access.READ)
    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','EMPLOYEE','VIEWER')")
    public ResponseEntity<ApiResponseWrapper<DayClosureResponseDto>> getClosure(
            @RequestParam UUID storeId,
            @RequestParam(required = false) String date,
            HttpServletRequest httpRequest) {

        // Defense-in-depth: explicit scope check (testable with standaloneSetup)
        if (!CurrentActor.isOwner()) {
            UUID own = CurrentActor.assignedStoreIdOrNull();
            if (own == null || !own.equals(storeId)) {
                throw DomainException.userFacing(ErrorCode.FORBIDDEN,
                        "Vous ne pouvez consulter que la clôture de votre boutique.");
            }
        }

        LocalDate closureDate = date != null ? LocalDate.parse(date) : LocalDate.now(WAT);
        String tenantId = extractTenantId(httpRequest);

        List<DayClosure> closures = dayClosureRepository.findByStoreIdAndDate(storeId, closureDate);

        if (closures.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponseWrapper.error(
                            "Aucune clôture trouvée pour cette date",
                            "NOT_FOUND",
                            "CLOSURE_NOT_FOUND",
                            null
                    ));
        }

        DayClosure closure = closures.get(0);
        DayClosureResponseDto response = withPeriod(closure, DayClosureSummaryDto.fromDomain(closure.getSummary()));

        return ResponseEntity.ok(ApiResponseWrapper.ok(response));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** P05 (K18) — the closure with the real period it counts (absent when the period service is not there). */
    private DayClosureResponseDto withPeriod(DayClosure closure, DayClosureSummaryDto summary) {
        com.keevo.commerce.sale.application.service.ClosurePeriodService.ClosurePeriod period = null;
        if (closurePeriods != null) {
            try {
                period = closurePeriods.periodOf(closure);
            } catch (RuntimeException e) {
                // the closure is saved (POST) or read (GET): never a 500 for the optional period
                org.slf4j.LoggerFactory.getLogger(DayClosureController.class).warn(
                        "Day closure {}: period not computed ({})", closure.getId(), e.getClass().getSimpleName());
            }
        }
        if (closurePeriods != null) {
            try { // P07 (C-10) — the 3 best sellers of the closure (one aggregate); optional like the period
                summary = summary.withTopProducts(closurePeriods.topProductsOf(closure).stream()
                        .map(t -> new DayClosureSummaryDto.TopProductDto(t.productName(), t.quantity(), t.revenue()))
                        .toList());
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(DayClosureController.class).warn(
                        "Day closure {}: top products not computed ({})", closure.getId(), e.getClass().getSimpleName());
            }
        }
        return new DayClosureResponseDto(closure.getId(), closure.getStoreId(), closure.getActorId(),
                closure.getClosedAt(), closure.isAutomatic(), summary,
                period == null ? null : period.start(), period == null ? null : period.end());
    }

    private UUID extractActorId(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            Claims claims = jwtTokenProvider.parseToken(token);
            String userId = claims.getSubject();
            return UUID.fromString(userId);
        }
        throw new IllegalStateException("No valid JWT token found");
    }

    private String extractTenantId(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            Claims claims = jwtTokenProvider.parseToken(token);
            return jwtTokenProvider.extractTenantId(claims);
        }
        throw new IllegalStateException("No valid JWT token found");
    }
}
