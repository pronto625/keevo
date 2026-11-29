package com.keevo.reporting.report.domain.model;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * EndOfDayReportData — Value object holding all raw data needed to format a report.
 * Story 7.2 — Rapport End-of-Day
 *
 * <p>Assembled by EndOfDayReportBuilder from multiple SQL queries.
 * isForEmployee=true → personal report for one employee (no team section).
 * isForEmployee=false → store-level report visible to owner.
 */
public record EndOfDayReportData(
        String storeName,
        LocalDate reportDate,
        LocalTime closeTime,
        boolean isAutomatic,
        boolean isForEmployee,
        int totalSales,
        int totalRevenue,
        int cashAmount,
        int momoAmount,
        int avgBasket,
        List<TopProductEntry> topProducts,
        List<EmployeeEntry> employeeBreakdown,
        int lowStockCount,
        int pendingSalesCount,
        int pendingSalesTotal,
        String employeeName,  // nullable; set for per-employee reports (Story 7.6)
        // P05 (K18) — nullable: the day of the earliest sale the report counts, set only when it is BEFORE reportDate
        // (an automatic closure catching up days never closed, decision D1); the text then states the real period
        LocalDate periodStart
) {
    /** Without a period (a report covering its own day only) — unchanged shape for every existing caller. */
    public EndOfDayReportData(String storeName, LocalDate reportDate, LocalTime closeTime, boolean isAutomatic,
                              boolean isForEmployee, int totalSales, int totalRevenue, int cashAmount, int momoAmount,
                              int avgBasket, List<TopProductEntry> topProducts, List<EmployeeEntry> employeeBreakdown,
                              int lowStockCount, int pendingSalesCount, int pendingSalesTotal, String employeeName) {
        this(storeName, reportDate, closeTime, isAutomatic, isForEmployee, totalSales, totalRevenue, cashAmount,
                momoAmount, avgBasket, topProducts, employeeBreakdown, lowStockCount, pendingSalesCount,
                pendingSalesTotal, employeeName, null);
    }

    /** P05 (K18) — the same data with the real start day of the period ({@code null} or not before the date → none). */
    public EndOfDayReportData withPeriodStart(LocalDate start) {
        LocalDate kept = start != null && reportDate != null && start.isBefore(reportDate) ? start : null;
        return new EndOfDayReportData(storeName, reportDate, closeTime, isAutomatic, isForEmployee, totalSales,
                totalRevenue, cashAmount, momoAmount, avgBasket, topProducts, employeeBreakdown, lowStockCount,
                pendingSalesCount, pendingSalesTotal, employeeName, kept);
    }

    public record TopProductEntry(String name, int qty, int revenue) {}
    public record EmployeeEntry(String name, int salesCount, int revenue) {}
}
