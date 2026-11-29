package com.keevo.commerce.sale.adapter.out.persistence.impl;

import com.keevo.shared.event.catalog.sale.DayClosureSummary;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** P07 (C-10) — the stored best sellers round-trip through day_closures.top_products; absent stays null. */
class DayClosureTopProductsJsonTest {

    @Test
    void roundTrip() {
        var top = List.of(new DayClosureSummary.TopProduct("Riz 5 kg", 5, 25000));
        assertThat(DayClosureRepositoryAdapter.readTop(DayClosureRepositoryAdapter.writeTop(top))).isEqualTo(top);
        assertThat(DayClosureRepositoryAdapter.writeTop(List.of())).isEqualTo("[]");
        assertThat(DayClosureRepositoryAdapter.writeTop(null)).isNull();
        assertThat(DayClosureRepositoryAdapter.readTop(null)).isNull();
        assertThat(DayClosureRepositoryAdapter.readTop("not json")).isNull();
    }
}
