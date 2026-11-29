package com.keevo.commerce.sale.adapter.in.rest;

import com.keevo.commerce.sale.adapter.in.SalesReadScope;
import com.keevo.commerce.sale.adapter.in.rest.dto.SaleHistoryItemDto;
import com.keevo.commerce.sale.domain.model.Sale;
import com.keevo.commerce.sale.domain.port.in.GetSalesHistoryUseCase;
import com.keevo.commerce.sale.domain.port.out.SaleExtrasPort;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.web.ApiResponseWrapper;
import com.keevo.shared.module.RequiresEntitlement;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * P07 (AUD-3) — {@code GET /api/v1/sales/{id}}: one sale as a {@link SaleHistoryItemDto} with its items and extras
 * (« Voir la vente » from the audit log when the sale is not on the phone). Read scope = the history's
 * ({@link SalesReadScope}): the owner reads any sale; a store member only a sale of his store (and only his own when
 * he does not see the whole store's sales). Anything else answers 404 « Vente introuvable » — never a hint that the
 * sale exists elsewhere. Cost: one sale read (+ items) and one extras statement.
 */
@RestController
@RequestMapping("/api/v1/sales")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','EMPLOYEE','VIEWER')")
public class SaleDetailController {

    static final String NOT_FOUND = "Vente introuvable";

    private final GetSalesHistoryUseCase sales;
    private final SalesReadScope scope;
    private final SaleExtrasPort extras;

    public SaleDetailController(GetSalesHistoryUseCase sales, SalesReadScope scope, SaleExtrasPort extras) {
        this.sales = sales;
        this.scope = scope;
        this.extras = extras;
    }

    @RequiresEntitlement(value = "pos", access = RequiresEntitlement.Access.READ)
    @GetMapping("/{id:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}}")
    public ResponseEntity<ApiResponseWrapper<SaleHistoryItemDto>> getSale(@PathVariable UUID id) {
        Sale sale = sales.findSale(id).orElseThrow(SaleDetailController::notFound);
        SalesReadScope.Resolved resolved;
        try {
            resolved = scope.resolve(sale.getStoreId(), null);
        } catch (DomainException e) {
            throw notFound(); // another store, or no store: the sale does not exist for this actor
        }
        // P07 review — a member only reads a sale of HIS store: a sale without store (resolve(null) falls back to
        // his store) or of another store does not exist for him; the owner reads any sale
        if (!com.keevo.shared.infrastructure.security.CurrentActor.isOwner()
                && (sale.getStoreId() == null || !sale.getStoreId().equals(resolved.store()))) {
            throw notFound();
        }
        if (resolved.ownSalesOnly() && !resolved.employeeFilter().equals(sale.getEmployeeId())) {
            throw notFound();
        }
        SaleExtrasPort.Extras x = extras.find(List.of(sale.getId())).get(sale.getId());
        return ResponseEntity.ok(ApiResponseWrapper.ok(SaleHistoryItemDto.of(sale, x)));
    }

    private static DomainException notFound() {
        return DomainException.userFacing(ErrorCode.SALE_NOT_FOUND, NOT_FOUND);
    }
}
