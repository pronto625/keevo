package com.keevo.shared.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.keevo.shared.application.port.AuditPort;
import com.keevo.shared.event.catalog.auth.UserAuthenticatedEvent;
import com.keevo.shared.event.catalog.counting.InventoryCountSavedEvent;
import com.keevo.shared.event.catalog.employee.EmployeePasswordSetByOwnerEvent;
import com.keevo.shared.event.catalog.employee.EmployeeUpdatedEvent;
import com.keevo.shared.event.catalog.invoicing.InvoicePaidEvent;
import com.keevo.shared.event.catalog.invoicing.InvoicePaymentRecordedEvent;
import com.keevo.shared.event.catalog.product.ProductActivatedEvent;
import com.keevo.shared.event.catalog.sale.SaleManuallyValidatedEvent;
import com.keevo.shared.event.catalog.sale.StockForcedZeroEvent;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * P07 (AUD-4, AUD-6) — the object of the entries whose event carries only an id is named at write time, the names of
 * the products forced to zero sit next to their ids, and a payment method code is written in French.
 */
class AuditEventListenerSubjectTest {

    private static final String SCHEMA = "kv_test07";
    private final UUID user = UUID.randomUUID();
    private final UUID employee = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();

    private AuditPort audit;
    private AuditEventListener listener;

    /** Names as the database would give them, without a database. */
    private final AuditSubjectNames names = new AuditSubjectNames(null, null) {
        @Override
        public String userName(String schema, UUID id) {
            return SCHEMA.equals(schema) && user.equals(id) ? "Awa Ngo" : null;
        }

        @Override
        public String employeeName(String schema, UUID id) {
            return SCHEMA.equals(schema) && employee.equals(id) ? "Paul Mbida" : null;
        }

        @Override
        public String productName(String schema, UUID id) {
            return SCHEMA.equals(schema) && product.equals(id) ? "Huile Mayor 1L" : null;
        }

        @Override
        public String storeName(String schema, UUID id) {
            return SCHEMA.equals(schema) && store.equals(id) ? "Boutique Centre" : null;
        }

        @Override
        public Map<UUID, String> productNamesById(String schema, Collection<UUID> ids) {
            Map<UUID, String> m = new java.util.HashMap<>();
            ids.forEach(id -> {
                String n = productName(schema, id);
                if (n != null) m.put(id, n);
            });
            return m;
        }
    };

    @BeforeEach
    void setUp() {
        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        TenantContext.setCurrentTenant(SCHEMA);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private AuditPort.AuditEntry written() {
        ArgumentCaptor<AuditPort.AuditEntry> entry = ArgumentCaptor.forClass(AuditPort.AuditEntry.class);
        verify(audit).record(entry.capture());
        return entry.getValue();
    }

    @Test
    @DisplayName("Connexion: the user's name is the object")
    void login() {
        TenantContext.clear(); // the public select-tenant endpoint: the listener binds the event's schema
        listener.on(new UserAuthenticatedEvent(user, SCHEMA, "EMPLOYEE", "10.0.0.1", Instant.now()));
        assertThat(written().entityLabel()).isEqualTo("Awa Ngo");
    }

    @Test
    @DisplayName("Employé modifié / Mot de passe défini: the employee's name is the object")
    void employee() {
        listener.on(new EmployeeUpdatedEvent(user, SCHEMA, employee, List.of("firstName"), Instant.now()));
        assertThat(written().entityLabel()).isEqualTo("Paul Mbida");
        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new EmployeePasswordSetByOwnerEvent(user, SCHEMA, employee, Instant.now()));
        assertThat(written().entityLabel()).isEqualTo("Paul Mbida");
    }

    @Test
    @DisplayName("Produit activé / Stock forcé à zéro: the product's name is the object")
    void product() {
        listener.on(new ProductActivatedEvent(product, user, SCHEMA, Instant.now()));
        assertThat(written().entityLabel()).isEqualTo("Huile Mayor 1L");
        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new StockForcedZeroEvent(product, store, 5, 2, user, SCHEMA, Instant.now()));
        assertThat(written().entityLabel()).isEqualTo("Huile Mayor 1L");
    }

    @Test
    @DisplayName("Comptage enregistré: the store's name is the object, the plain label when unknown")
    void inventoryCount() {
        listener.on(new InventoryCountSavedEvent(UUID.randomUUID(), UUID.randomUUID(), product, null, 4, 3, -1,
                user, SCHEMA, Instant.now(), store));
        assertThat(written().entityLabel()).isEqualTo("Boutique Centre");
        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new InventoryCountSavedEvent(UUID.randomUUID(), UUID.randomUUID(), product, null, 4, 3, -1,
                user, SCHEMA, Instant.now(), UUID.randomUUID()));
        assertThat(written().entityLabel()).isEqualTo("Comptage d'inventaire");
    }

    @Test
    @DisplayName("Vente validée: forcedProductNames lists the known names next to forcedProducts")
    void forcedProducts() throws Exception {
        listener.on(new SaleManuallyValidatedEvent(UUID.randomUUID(), user, "Arrivage", List.of(product, other),
                SCHEMA, Instant.now(), store));
        Map<?, ?> metadata = new ObjectMapper().readValue(written().metadataJson(), Map.class);
        assertThat(metadata.get("forcedProducts")).isEqualTo(List.of(product.toString(), other.toString()));
        // aligned with forcedProducts: an unknown product is « Produit inconnu »
        assertThat(metadata.get("forcedProductNames")).isEqualTo(List.of("Huile Mayor 1L", "Produit inconnu"));
    }

    @Test
    @DisplayName("review — names carried by the events are used as they are (no lookup)")
    void carriedNames() throws Exception {
        listener.on(new StockForcedZeroEvent(other, store, 5, 2, user, SCHEMA, Instant.now(), "Savon Azur"));
        assertThat(written().entityLabel()).isEqualTo("Savon Azur");
        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new SaleManuallyValidatedEvent(UUID.randomUUID(), user, "Arrivage", List.of(other, product),
                SCHEMA, Instant.now(), store, java.util.Arrays.asList("Savon Azur", null)));
        Map<?, ?> metadata = new ObjectMapper().readValue(written().metadataJson(), Map.class);
        assertThat(metadata.get("forcedProductNames")).isEqualTo(List.of("Savon Azur", "Produit inconnu"));
    }

    @Test
    @DisplayName("Facture payée / Paiement reçu: the payment method code is written in French")
    void paymentMethod() throws Exception {
        listener.on(new InvoicePaidEvent(UUID.randomUUID(), "FAC-1", "Client", 4500, "mobile_money", Instant.now(),
                user, SCHEMA, Instant.now()));
        assertThat(new ObjectMapper().readValue(written().valueAfter(), Map.class).get("paymentMethod"))
                .isEqualTo("Mobile Money");
        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new InvoicePaymentRecordedEvent(UUID.randomUUID(), "FAC-1", "Client",
                InvoicePaymentRecordedEvent.Kind.RECEIVED, 1000, null, Instant.now(), "cash", user, SCHEMA,
                Instant.now()));
        assertThat(new ObjectMapper().readValue(written().valueAfter(), Map.class).get("paymentMethod"))
                .isEqualTo("Espèces");
    }

    @Test
    @DisplayName("P07 device pass — employee added / deactivated / reactivated, role change named, client updated, logout")
    void teamClientsAndLogout() throws Exception {
        listener.on(new com.keevo.shared.event.catalog.employee.EmployeeAddedEvent(user, SCHEMA, employee,
                "Test Septieme", store, "EMPLOYEE", Instant.now()));
        AuditPort.AuditEntry added = written();
        assertThat(added.action()).isEqualTo("EMPLOYEE_CREATED");
        assertThat(added.entityLabel()).isEqualTo("Test Septieme");
        assertThat(new ObjectMapper().readValue(added.valueAfter(), Map.class))
                .containsEntry("storeName", "Boutique Centre").containsEntry("role", "EMPLOYEE");

        for (boolean active : new boolean[]{false, true}) {
            audit = mock(AuditPort.class);
            listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
            listener.on(new com.keevo.shared.event.catalog.employee.EmployeeActiveChangedEvent(user, SCHEMA, employee,
                    "Test Septieme", active, Instant.now()));
            assertThat(written().action()).isEqualTo(active ? "EMPLOYEE_REACTIVATED" : "EMPLOYEE_DEACTIVATED");
        }

        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new com.keevo.shared.event.catalog.employee.EmployeeRoleChangedEvent(user, SCHEMA, employee,
                "EMPLOYEE", "MANAGER", Instant.now()));
        assertThat(written().entityLabel()).isEqualTo("Paul Mbida");

        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new EmployeeUpdatedEvent(user, SCHEMA, employee, List.of("storeId", "firstName"), Instant.now()));
        assertThat(new ObjectMapper().readValue(written().valueAfter(), Map.class).get("fieldsChanged"))
                .isEqualTo(List.of("Boutique", "Prénom"));

        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new com.keevo.shared.event.catalog.contact.ClientUpdatedEvent(UUID.randomUUID(), "Marie Ngo",
                Map.of("address", "Akwa"), Map.of("address", "Bonapriso"), store, user, SCHEMA, Instant.now()));
        AuditPort.AuditEntry client = written();
        assertThat(client.action()).isEqualTo("CLIENT_UPDATED");
        assertThat(client.entityLabel()).isEqualTo("Marie Ngo");

        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new com.keevo.shared.event.catalog.auth.DeviceSessionClosedEvent(user, SCHEMA, user,
                com.keevo.shared.event.catalog.auth.DeviceSessionClosedEvent.Scope.LOGOUT, "Redmi 13C", 1,
                Instant.now()));
        assertThat(written().action()).isEqualTo("USER_LOGGED_OUT");
    }

    @Test
    @DisplayName("P07 device pass — a closed device session is named, its fingerprint cut")
    void deviceSessionObject() {
        assertThat(AuditEventListener.readableDevice("Redmi 13C · Android 15")).isEqualTo("Redmi 13C · Android 15");
        assertThat(AuditEventListener.readableDevice(
                "Redmi 13C · Redmi/gale_global/gale:15/AP3A.240905.015.A2/OS2.0.208.0.VGPMIXM:user/release-keys 15"))
                .isEqualTo("Redmi 13C");
        assertThat(AuditEventListener.readableDevice(null)).isEqualTo("Appareil inconnu");
        listener.on(new com.keevo.shared.event.catalog.auth.DeviceSessionClosedEvent(user, SCHEMA, user,
                com.keevo.shared.event.catalog.auth.DeviceSessionClosedEvent.Scope.ALL_OTHERS, null, 2, Instant.now()));
        assertThat(written().entityLabel()).isEqualTo("Tous les autres appareils");
    }

    @Test
    @DisplayName("P07 device pass — a cancelled / corrected sale carries its total (« une vente de 4 500 FCFA ») and store")
    void cancelledSaleTotal() throws Exception {
        listener.on(new com.keevo.shared.event.catalog.sale.SaleCancelledEvent(UUID.randomUUID(), user,
                "Erreur de saisie", "[]", SCHEMA, Instant.now(), store, 4500L));
        AuditPort.AuditEntry cancelled = written();
        assertThat(cancelled.entityLabel()).isEqualTo("Vente de 4 500 FCFA");
        Map<?, ?> after = new ObjectMapper().readValue(cancelled.valueAfter(), Map.class);
        assertThat(after.get("totalAmount")).isEqualTo(4500);
        assertThat(after.get("storeName")).isEqualTo("Boutique Centre");

        audit = mock(AuditPort.class);
        listener = new AuditEventListener(audit, new ObjectMapper(), null, new AuditWriteContextResolver(), names);
        listener.on(new com.keevo.shared.event.catalog.sale.SaleCorrectedEvent(UUID.randomUUID(), user, "Prix", "[]",
                "[]", SCHEMA, Instant.now(), store, List.of(), 3000L, null, "CASH"));
        assertThat(written().entityLabel()).isEqualTo("Vente de 3 000 FCFA");
    }
}
