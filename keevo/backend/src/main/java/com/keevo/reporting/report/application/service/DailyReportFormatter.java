package com.keevo.reporting.report.application.service;

import com.keevo.reporting.report.domain.model.EndOfDayReportData;
import com.keevo.reporting.report.domain.model.EndOfDayReportData.EmployeeEntry;
import com.keevo.reporting.report.domain.model.EndOfDayReportData.TopProductEntry;
import org.springframework.stereotype.Component;

import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * DailyReportFormatter — formats EndOfDayReportData into the WhatsApp text template.
 * Story 7.2 — Task 6.2 (GREEN).
 *
 * <p>Pure function — no side effects. Fully unit-testable.
 * Implements the emoji-rich French format from AC3.
 */
@Component
public class DailyReportFormatter {

    private static final Locale FR = Locale.FRENCH;
    private static final DateTimeFormatter FR_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", FR);
    private static final DateTimeFormatter FR_TIME = DateTimeFormatter.ofPattern("HH'h'mm");

    /**
     * Format the report data into a WhatsApp-ready string.
     */
    public String format(EndOfDayReportData data) {
        String closureType = data.isAutomatic() ? "Auto" : "Manuel";
        String formattedDate = data.reportDate().format(FR_DATE);
        String formattedTime = data.closeTime().format(FR_TIME);

        StringBuilder sb = new StringBuilder();
        sb.append("📊 Rapport global — ").append(data.storeName()).append("\n");
        sb.append("📅 ").append(formattedDate)
          .append(" | ⏰ ").append(formattedTime)
          .append(" (").append(closureType).append(")").append("\n");
        appendPeriod(sb, data);
        sb.append("\n");

        if (data.totalSales() == 0) {
            // P05 (K18): with a period line, « aujourd'hui » would contradict it
            sb.append(hasPeriod(data) ? "Aucune vente enregistrée sur la période." : "Aucune vente enregistrée aujourd'hui.");
            return sb.toString();
        }

        // Revenue section
        sb.append("💰 CA Total : ").append(formatXAF(data.totalRevenue())).append(" FCFA\n");
        sb.append("🛍 Ventes : ").append(data.totalSales())
          .append(" | 🧺 Panier moyen : ").append(formatXAF(data.avgBasket())).append(" FCFA\n");
        sb.append("💵 Cash : ").append(formatXAF(data.cashAmount())).append(" FCFA")
          .append(" | 📱 MoMo : ").append(formatXAF(data.momoAmount())).append(" FCFA\n");

        // Top products
        List<TopProductEntry> top = data.topProducts();
        if (!top.isEmpty()) {
            sb.append("\n🏆 Top produits :\n");
            for (int i = 0; i < top.size(); i++) {
                TopProductEntry p = top.get(i);
                sb.append(i + 1).append(". ")
                  .append(p.name()).append(" — ")
                  .append(p.qty()).append(" vendu(s) — ")
                  .append(formatXAF(p.revenue())).append(" FCFA\n");
            }
        }

        // Employee breakdown
        List<EmployeeEntry> employees = data.employeeBreakdown();
        if (!employees.isEmpty()) {
            sb.append("\n👤 Équipe :\n");
            for (EmployeeEntry emp : employees) {
                sb.append("• ").append(emp.name())
                  .append(" : ").append(emp.salesCount())
                  .append(emp.salesCount() > 1 ? " ventes — " : " vente — ")
                  .append(formatXAF(emp.revenue())).append(" FCFA\n");
            }
        }

        // Stock alerts
        sb.append("\n📦 Alertes stock : ").append(data.lowStockCount())
          .append(" produit(s) en rupture");

        // Pending sales (only if any)
        if (data.pendingSalesCount() > 0) {
            sb.append("\n⏳ Ventes en attente : ").append(data.pendingSalesCount())
              .append(" (").append(formatXAF(data.pendingSalesTotal())).append(" FCFA)");
        }

        return sb.toString();
    }

    /**
     * Format a personal employee report (no team section, personalized header).
     */
    public String formatEmployee(EndOfDayReportData data) {
        String closureType = data.isAutomatic() ? "Auto" : "Manuel";
        String formattedDate = data.reportDate().format(FR_DATE);
        String formattedTime = data.closeTime().format(FR_TIME);

        StringBuilder sb = new StringBuilder();
        String employeePart = (data.employeeName() != null && !data.employeeName().isBlank())
                ? " | " + data.employeeName()
                : "";
        sb.append("📊 Rapport du jour — ").append(data.storeName()).append(employeePart).append("\n");
        sb.append("📅 ").append(formattedDate)
          .append(" | ⏰ ").append(formattedTime)
          .append(" (").append(closureType).append(")").append("\n");
        appendPeriod(sb, data);
        sb.append("\n");

        if (data.totalSales() == 0) {
            sb.append("Aucune vente enregistrée.");
            return sb.toString();
        }

        sb.append("💰 Votre CA : ").append(formatXAF(data.totalRevenue())).append(" FCFA\n");
        sb.append("🛍 Ventes : ").append(data.totalSales())
          .append(" | 🧺 Panier moyen : ").append(formatXAF(data.avgBasket())).append(" FCFA\n");
        sb.append("💵 Cash : ").append(formatXAF(data.cashAmount())).append(" FCFA")
          .append(" | 📱 MoMo : ").append(formatXAF(data.momoAmount())).append(" FCFA\n");

        List<TopProductEntry> top = data.topProducts();
        if (!top.isEmpty()) {
            sb.append("\n🏆 Vos top produits :\n");
            for (int i = 0; i < top.size(); i++) {
                TopProductEntry p = top.get(i);
                sb.append(i + 1).append(". ")
                  .append(p.name()).append(" — ")
                  .append(p.qty()).append(" vendu(s) — ")
                  .append(formatXAF(p.revenue())).append(" FCFA\n");
            }
        }

        if (data.pendingSalesCount() > 0) {
            sb.append("\n⏳ Ventes en attente : ").append(data.pendingSalesCount())
              .append(" (").append(formatXAF(data.pendingSalesTotal())).append(" FCFA)");
        }

        return sb.toString();
    }

    /**
     * Format a multi-store combined summary section to append to a report or send separately.
     */
    public String formatCombinedSummary(String date, List<StoreRevenuePair> stores, int totalRevenue, int totalSales) {
        return formatCombinedSummary(date, stores, totalRevenue, totalSales, null, null);
    }

    /**
     * P05 (K18) — the combined summary with its real period: {@code periodStart} (the earliest period start of the
     * included store reports) before {@code reportDate} adds « 🗓 Période : du … au … ».
     */
    public String formatCombinedSummary(String date, List<StoreRevenuePair> stores, int totalRevenue, int totalSales,
                                        java.time.LocalDate periodStart, java.time.LocalDate reportDate) {
        StringBuilder sb = new StringBuilder();
        sb.append("\n📊 Résumé multi-boutiques — ").append(date).append("\n");
        if (periodStart != null && reportDate != null && periodStart.isBefore(reportDate)) {
            sb.append(PERIOD_PREFIX).append(periodStart.format(FR_DATE))
              .append(" au ").append(reportDate.format(FR_DATE)).append("\n");
        }
        sb.append("💰 CA Total toutes boutiques : ").append(formatXAF(totalRevenue)).append(" FCFA\n");
        sb.append("🛍 Total ventes : ").append(totalSales).append("\n");
        for (StoreRevenuePair store : stores) {
            sb.append("🏪 ").append(store.name()).append(" : ").append(formatXAF(store.revenue())).append(" FCFA\n");
        }
        return sb.toString();
    }

    public record StoreRevenuePair(String name, int revenue) {}

    // ── Helpers ──────────────────────────────────────────────────────────────

    /**
     * P05 (K18) — an automatic closure that caught up days never closed (decision D1) counts more than its date: the
     * report states its real period, « 🗓 Période : du 23 novembre 2026 au 28 novembre 2026 ». Nothing when the report
     * covers its own day only.
     */
    private void appendPeriod(StringBuilder sb, EndOfDayReportData data) {
        if (hasPeriod(data)) {
            sb.append(PERIOD_PREFIX).append(data.periodStart().format(FR_DATE))
              .append(" au ").append(data.reportDate().format(FR_DATE)).append("\n");
        }
    }

    private static boolean hasPeriod(EndOfDayReportData data) {
        return data.periodStart() != null && data.reportDate() != null && data.periodStart().isBefore(data.reportDate());
    }

    static final String PERIOD_PREFIX = "🗓 Période : du ";

    /**
     * P05 (K18) — the period start written in a store report's text by {@link #appendPeriod} (read back by the
     * combined summary, which is built from the stored store reports); empty when the report has no period line.
     */
    public static java.util.Optional<java.time.LocalDate> periodStartOf(String content) {
        if (content == null) return java.util.Optional.empty();
        int at = content.indexOf(PERIOD_PREFIX);
        if (at < 0) return java.util.Optional.empty();
        int from = at + PERIOD_PREFIX.length();
        int to = content.indexOf(" au ", from);
        if (to < 0) return java.util.Optional.empty();
        try {
            return java.util.Optional.of(java.time.LocalDate.parse(content.substring(from, to), FR_DATE));
        } catch (java.time.format.DateTimeParseException e) {
            return java.util.Optional.empty();
        }
    }

    private String formatXAF(int amount) {
        return NumberFormat.getNumberInstance(FR).format(amount);
    }
}
