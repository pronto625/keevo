package com.keevo.commerce.sale.adapter.in.rest.dto;

import com.keevo.commerce.sale.domain.model.Sale;
import com.keevo.commerce.sale.domain.port.out.SaleExtrasPort;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * SaleHistoryItemDto — Response DTO for a single sale in history.
 * Story 4.4 — Clôture Journalière & Historique des Ventes
 *
 * <p>P07 (C-2, C-4) — additive, nullable: {@code clientName} / {@code clientPhone} (the registered client, null
 * without client), {@code updatedAt} (last change), {@code cancelledAt} (= {@code updatedAt} when CANCELLED, else
 * null) and {@code cancellationReason} (the justification typed at cancellation, null when none).
 */
public record SaleHistoryItemDto(
        UUID id,
        UUID storeId,
        UUID employeeId,
        UUID clientId,
        String paymentMode,
        String mobileMoneyRef, // nullable — Mobile Money transaction reference
        int totalAmount,
        int discountAmount,
        String status,
        Instant occurredAt,
        Instant createdAt,
        List<SaleItemHistoryDto> items,
        String clientName,
        String clientPhone,
        Instant updatedAt,
        Instant cancelledAt,
        String cancellationReason
) {

    /** The line of a sale with its extras ({@link SaleExtrasPort.Extras#NONE} when unknown). */
    public static SaleHistoryItemDto of(Sale sale, SaleExtrasPort.Extras extras) {
        SaleExtrasPort.Extras x = extras != null ? extras : SaleExtrasPort.Extras.NONE;
        List<SaleItemHistoryDto> items = sale.getItems().stream()
                .map(item -> new SaleItemHistoryDto(
                        item.getId(),
                        item.getProductId(),
                        item.getVariantId(),
                        item.getProductName(),
                        item.getCatalogueUnitPrice(),
                        item.getAppliedUnitPrice(),
                        item.getQuantity(),
                        item.getSubtotal()))
                .toList();
        return new SaleHistoryItemDto(
                sale.getId(),
                sale.getStoreId(),
                sale.getEmployeeId(),
                sale.getClientId(),
                sale.getPaymentMode().name(),
                sale.getMobileMoneyRef(),
                sale.getTotalAmount(),
                sale.getDiscountAmount(),
                sale.getStatus().name(),
                sale.getOccurredAt(),
                sale.getCreatedAt(),
                items,
                x.clientName(),
                x.clientPhone(),
                x.updatedAt(),
                x.cancelledAt(),
                x.cancellationReason());
    }
}
