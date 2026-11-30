package com.keevo.invoicing.invoice.adapter.out.pdf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** P10 review — a payment method code sent by the app is printed in French, never raw. */
@DisplayName("Payment method printed on a document: French label, free text kept (P10 review)")
class PaymentMethodLabelTest {

    @Test
    void codesBecomeFrenchLabels() {
        assertThat(BrefLayoutView.methodLabel("mobile_money")).isEqualTo("Mobile Money");
        assertThat(BrefLayoutView.methodLabel("MOBILE_MONEY")).isEqualTo("Mobile Money");
        assertThat(BrefLayoutView.methodLabel("cash")).isEqualTo("Espèces");
        assertThat(BrefLayoutView.methodLabel("bank_transfer")).isEqualTo("Virement bancaire");
        assertThat(BrefLayoutView.methodLabel("card")).isEqualTo("Carte bancaire");
        assertThat(BrefLayoutView.methodLabel("other")).isEqualTo("Autre");
    }

    @Test
    void freeTextAndBlank() {
        assertThat(BrefLayoutView.methodLabel("MTN MoMo")).isEqualTo("MTN MoMo");
        assertThat(BrefLayoutView.methodLabel("Espèces")).isEqualTo("Espèces");
        assertThat(BrefLayoutView.methodLabel("  ")).isNull();
        assertThat(BrefLayoutView.methodLabel(null)).isNull();
    }
}
