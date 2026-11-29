package com.keevo.commerce.sale.adapter.in.rest.dto;

import com.keevo.shared.event.catalog.sale.DayClosureSummary;

import java.time.Instant;
import java.util.UUID;

/**
 * DayClosureSummaryDto — Response DTO for day closure summary.
 * Story 4.4 — Clôture Journalière & Historique des Ventes
 */
public record DayClosureSummaryDto(
        int totalSales,
        int totalRevenue,
        String topProductId,
        String topProductName,
        int topProductQty,
        int cashAmount,
        int momoAmount,
        int pendingSalesCount,
        int pendingSalesTotal,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        java.util.List<TopProductDto> topProducts // P07 (C-10): the 3 best sellers; absent where not computed
) {
    /** P07 — one best seller of the closure: name, units, revenue (FCFA). */
    public record TopProductDto(String productName, int quantity, long revenue) {
    }

    /** Without the top list (unchanged shape). */
    public DayClosureSummaryDto(int totalSales, int totalRevenue, String topProductId, String topProductName,
                                int topProductQty, int cashAmount, int momoAmount, int pendingSalesCount,
                                int pendingSalesTotal) {
        this(totalSales, totalRevenue, topProductId, topProductName, topProductQty, cashAmount, momoAmount,
                pendingSalesCount, pendingSalesTotal, null);
    }

    /** The same summary with its best sellers. */
    public DayClosureSummaryDto withTopProducts(java.util.List<TopProductDto> top) {
        return new DayClosureSummaryDto(totalSales, totalRevenue, topProductId, topProductName, topProductQty,
                cashAmount, momoAmount, pendingSalesCount, pendingSalesTotal, top);
    }

    public static DayClosureSummaryDto fromDomain(DayClosureSummary summary) {
        return new DayClosureSummaryDto(
                summary.totalSales(),
                summary.totalRevenue(),
                summary.topProductId(),
                summary.topProductName(),
                summary.topProductQty(),
                summary.cashAmount(),
                summary.momoAmount(),
                summary.pendingSalesCount(),
                summary.pendingSalesTotal(),
                summary.topProducts() == null ? null : summary.topProducts().stream()
                        .map(t -> new TopProductDto(t.productName(), t.quantity(), t.revenue())).toList()
        );
    }
}
