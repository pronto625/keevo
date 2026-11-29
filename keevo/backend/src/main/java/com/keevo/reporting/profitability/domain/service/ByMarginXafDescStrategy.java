package com.keevo.reporting.profitability.domain.service;

import com.keevo.reporting.profitability.domain.model.ProductProfitabilityEntry;

import java.util.Comparator;
import java.util.List;

/**
 * ByMarginXafDescStrategy — sort by grossMarginXaf descending.
 * Story 7.4, Task 5.3.
 */
public class ByMarginXafDescStrategy implements ProfitabilitySortStrategy {

    @Override
    public List<ProductProfitabilityEntry> sort(List<ProductProfitabilityEntry> entries) {
        return entries.stream()
                // P05 review (K11): products without buy price (unknown margin) after every ranked one
                .sorted(Comparator.<ProductProfitabilityEntry, Integer>comparing(e -> e.buyPriceMissing() ? 1 : 0)
                        .thenComparing(Comparator.comparingLong(ProductProfitabilityEntry::grossMarginXaf).reversed()))
                .toList();
    }
}
