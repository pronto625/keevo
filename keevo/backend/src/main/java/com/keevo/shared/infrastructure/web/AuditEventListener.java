package com.keevo.shared.infrastructure.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.keevo.identity.api.UserQueryPort;
import com.keevo.shared.event.catalog.auth.AccountDeletionCancelledEvent;
import com.keevo.shared.event.catalog.auth.AccountDeletionRequestedEvent;
import com.keevo.shared.event.catalog.auth.UserAuthenticatedEvent;
import com.keevo.shared.event.catalog.auth.DeviceSessionClosedEvent;
import com.keevo.shared.event.catalog.auth.McpAccessTokenChangedEvent;
import com.keevo.shared.event.catalog.auth.WhatsAppAccountChangedEvent;
import com.keevo.shared.event.catalog.auth.UserRegisteredEvent;
import com.keevo.shared.event.catalog.auth.PasswordResetRequestedEvent;
import com.keevo.shared.event.catalog.auth.PasswordResetEvent;
import com.keevo.shared.event.catalog.module.ModuleOwnerActivationChangedEvent;
import com.keevo.shared.event.catalog.onboarding.OnboardingCompletedEvent;
import com.keevo.shared.event.catalog.category.CategoryActiveChangedEvent;
import com.keevo.shared.event.catalog.category.CategoryCreatedEvent;
import com.keevo.shared.event.catalog.category.CategoryRenamedEvent;
import com.keevo.shared.event.catalog.contact.ClientArchivedEvent;
import com.keevo.shared.event.catalog.contact.ClientUnarchivedEvent;
import com.keevo.shared.event.catalog.contact.ClientCreatedEvent;
import com.keevo.shared.event.catalog.contact.ClientMarketingConsentChangedEvent;
import com.keevo.shared.event.catalog.contact.ClientStoreChangedEvent;
import com.keevo.shared.event.catalog.invoicing.CreditNoteIssuedEvent;
import com.keevo.shared.event.catalog.invoicing.InvoiceCancelledEvent;
import com.keevo.shared.event.catalog.invoicing.QuoteCancelledEvent;
import com.keevo.shared.event.catalog.invoicing.QuoteConvertedEvent;
import com.keevo.shared.event.catalog.invoicing.InvoicePaymentRecordedEvent;
import com.keevo.shared.event.catalog.invoicing.QuoteCreatedEvent;
import com.keevo.shared.event.catalog.invoicing.InvoiceCreatedEvent;
import com.keevo.shared.event.catalog.invoicing.InvoiceIssuedEvent;
import com.keevo.shared.event.catalog.invoicing.InvoicePaidEvent;
import com.keevo.shared.event.catalog.invoicing.InvoiceSentEvent;
import com.keevo.shared.event.catalog.invoicing.InvoicingSettingsUpdatedEvent;
import com.keevo.shared.event.catalog.onboarding.CompanyProfileUpdatedEvent;
import com.keevo.shared.event.catalog.contact.SupplierArchivedEvent;
import com.keevo.shared.event.catalog.contact.SupplierUnarchivedEvent;
import com.keevo.shared.event.catalog.contact.SupplierCreatedEvent;
import com.keevo.shared.event.catalog.product.ProductCreatedEvent;
import com.keevo.shared.event.catalog.product.ProductUpdatedEvent;
import com.keevo.shared.event.catalog.product.ProductArchivedEvent;
import com.keevo.shared.event.catalog.product.ProductActivatedEvent;
import com.keevo.shared.event.catalog.product.SalePriceOverriddenEvent;
import com.keevo.shared.event.catalog.stock.MovementKind;
import com.keevo.shared.event.catalog.stock.StockAdjustedEvent;
import com.keevo.shared.event.catalog.stock.StockThresholdBreachedEvent;
import com.keevo.shared.event.catalog.sale.*;
import com.keevo.shared.event.catalog.counting.InventoryCountSavedEvent;
import com.keevo.shared.event.catalog.counting.InventoryReportGeneratedEvent;
import com.keevo.shared.event.catalog.counting.InventorySessionCancelledEvent;
import com.keevo.shared.event.catalog.counting.InventorySessionCreatedEvent;
import com.keevo.shared.event.catalog.counting.InventoryValidatedEvent;
import com.keevo.shared.event.catalog.export.DataExportedEvent;
import com.keevo.shared.event.catalog.store.StoreCreatedEvent;
import com.keevo.shared.event.catalog.store.StoreDeactivatedEvent;
import com.keevo.shared.event.catalog.store.StoreReactivatedEvent;
import com.keevo.shared.event.catalog.product.ProductStockTrackingChangedEvent;
import com.keevo.shared.event.catalog.product.ProductUnarchivedEvent;
import com.keevo.shared.event.catalog.product.ProductMergedEvent;
import com.keevo.shared.event.catalog.product.ProductPhotoUpdatedEvent;
import com.keevo.shared.event.catalog.stock.StockThresholdChangedEvent;
import com.keevo.shared.event.catalog.contact.SupplierUpdatedEvent;
import com.keevo.shared.event.catalog.contact.SupplierProductsChangedEvent;
import com.keevo.shared.event.catalog.onboarding.LeaderboardVisibilityChangedEvent;
import com.keevo.shared.event.catalog.onboarding.SaleFlowChangedEvent;
import com.keevo.shared.event.catalog.onboarding.ReportPreferencesUpdatedEvent;
import com.keevo.shared.event.catalog.store.StoreUpdatedEvent;
import com.keevo.shared.event.catalog.employee.EmployeeUpdatedEvent;
import com.keevo.shared.event.catalog.employee.EmployeeRoleChangedEvent;
import com.keevo.shared.event.catalog.employee.EmployeePasswordSetByOwnerEvent;
import com.keevo.shared.application.port.AuditPort;
import com.keevo.shared.infrastructure.export.AuditLabels;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AuditEventListener — Listens to domain events and writes immutable entries to the audit log.
 *
 * <p>GoF Pattern: Observer — reacts to domain events published via Spring's
 * ApplicationEventPublisher without coupling the domain to infrastructure.
 *
 * <p>GoF Pattern: Template Method — all {@code on()} handlers follow the same skeleton:
 * <ol>
 *   <li>Manage TenantContext if needed (public endpoints only)</li>
 *   <li>Build valueBefore (null for creation/authentication events)</li>
 *   <li>Build valueAfter JSON from event payload</li>
 *   <li>Call {@code auditPort.record()} synchronously</li>
 *   <li>Log for observability</li>
 * </ol>
 *
 * <p><b>CRITICAL — TenantContext management rules:</b>
 * <ul>
 *   <li>{@code UserRegisteredEvent} — {@code /auth/register} is PUBLIC → JwtAuthFilter bypassed
 *       → MUST explicitly set TenantContext to {@code event.schemaName()} before record() +
 *       clear in finally.</li>
 *   <li>{@code UserAuthenticatedEvent} — {@code /auth/select-tenant} is PUBLIC (receives
 *       loginToken, not access JWT) → JwtAuthFilter bypassed → MUST set TenantContext to
 *       {@code event.tenantId()} (= schemaName resolved by SelectTenantService) before record().</li>
 *   <li>{@code OnboardingCompletedEvent} — {@code /api/v1/onboarding/complete} is AUTHENTICATED →
 *       JwtAuthFilter has already set TenantContext → NO manual management needed.</li>
 * </ul>
 *
 * <p>Story 1.8 — Full audit_log persistence replacing stub implementation.
 *
 * <p><b>Story v1s-18-6 — enrichment.</b> Every handler writes an {@link AuditPort.AuditEntry} with:
 * <ul>
 *   <li>{@code storeId} — the event's store (Store events: the store itself), else the actor's
 *       assigned store resolved at write time;</li>
 *   <li>{@code entityLabel} — readable target name at action time, {@code null} when the event
 *       carries none (never a UUID);</li>
 *   <li>{@code source}/{@code deviceId} — from {@link AuditWriteContextResolver}
 *       (ONLINE / SYNC / SYSTEM);</li>
 *   <li>{@code valueBefore}/{@code valueAfter} — entity fields only; keys read by the shipped app
 *       stay in {@code valueAfter};</li>
 *   <li>{@code metadata} — pure context (store id, notes, justification, occurredAt, sale id,
 *       scope, trigger ids, ...) plus {@code actorLabel}.</li>
 * </ul>
 */
@Component
public class AuditEventListener {

    private static final Logger log = LoggerFactory.getLogger(AuditEventListener.class);

    static final String LABEL_SALE = "Vente";

    /**
     * P05 (K19) — the object of a sale entry when its amount is known: « Vente de 4 500 FCFA » (French thousands
     * separator, a plain space), built from the event — no read; « Vente » otherwise.
     */
    static String saleLabel(long amount) {
        if (amount <= 0) {
            return LABEL_SALE;
        }
        String digits = Long.toString(amount);
        StringBuilder grouped = new StringBuilder(digits.length() + digits.length() / 3);
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                grouped.append(' ');
            }
            grouped.append(digits.charAt(i));
        }
        return LABEL_SALE + " de " + grouped + " FCFA";
    }
    static final String LABEL_DAY_CLOSURE = "Clôture de journée";
    static final String LABEL_INVENTORY = "Inventaire";
    static final String LABEL_INVENTORY_COUNT = "Comptage d'inventaire";

    private final AuditPort auditPort;
    private final ObjectMapper objectMapper;
    private final UserQueryPort userQuery;
    private final AuditWriteContextResolver contextResolver;
    private final AuditSubjectNames names;

    @Autowired
    public AuditEventListener(AuditPort auditPort, ObjectMapper objectMapper,
                              UserQueryPort userQuery,
                              AuditWriteContextResolver contextResolver,
                              AuditSubjectNames names) {
        this.auditPort       = auditPort;
        this.objectMapper    = objectMapper;
        this.userQuery       = userQuery;
        this.contextResolver = contextResolver;
        this.names           = names != null ? names : AuditSubjectNames.NONE;
    }

    public AuditEventListener(AuditPort auditPort, ObjectMapper objectMapper,
                              UserQueryPort userQuery,
                              AuditWriteContextResolver contextResolver) {
        this(auditPort, objectMapper, userQuery, contextResolver, AuditSubjectNames.NONE);
    }

    /** Convenience for unit tests — uses a stateless resolver. */
    public AuditEventListener(AuditPort auditPort, ObjectMapper objectMapper,
                              UserQueryPort userQuery) {
        this(auditPort, objectMapper, userQuery, new AuditWriteContextResolver());
    }

    /** P07 (AUD-6) — the schema the names are read from: the bound tenant, else the event's. */
    private static String schema(String eventTenant) {
        String bound = TenantContext.getCurrentTenant();
        return bound != null ? bound : eventTenant;
    }

    // ── Identity ──────────────────────────────────────────────────────────────

    /**
     * Handle user registered event.
     *
     * <p><b>PUBLIC endpoint</b> — JwtAuthFilter bypassed → TenantContext NOT set.
     * Listener MUST set TenantContext manually before calling auditPort.record().
     */
    @EventListener
    public void on(UserRegisteredEvent event) {
        TenantContext.setCurrentTenant(event.schemaName()); // MANDATORY: /auth/register bypasses JwtAuthFilter
        try {
            write(event.userId(), event.schemaName(), "USER_REGISTERED", "User", event.userId(),
                    null,
                    map("tenantCode", event.tenantCode(), "schemaName", event.schemaName()),
                    null, null, null, null);
            log.info("AUDIT: user_registered userId={} schema={}", event.userId(), event.schemaName());
        } finally {
            TenantContext.clear(); // always clear — thread may be reused for next request
        }
    }

    /**
     * Handle user authenticated event (two-step login: select-tenant).
     *
     * <p><b>PUBLIC endpoint</b> — {@code /auth/select-tenant} receives a {@code loginToken}
     * (scope=login_pending), NOT a full access JWT. JwtAuthFilter bypasses the request →
     * TenantContext NOT set. {@code event.tenantId()} holds the schemaName resolved by
     * SelectTenantService.
     */
    @EventListener
    public void on(UserAuthenticatedEvent event) {
        // /auth/select-tenant is public (loginToken ≠ access JWT) — JwtAuthFilter does not run
        // event.tenantId() = schemaName (kv_xxxxxx) resolved by SelectTenantService before publishing
        TenantContext.setCurrentTenant(event.tenantId());
        try {
            write(event.userId(), event.tenantId(), "USER_AUTHENTICATED", "User", event.userId(),
                    null,
                    map("role", event.role()),
                    null, names.userName(event.tenantId(), event.userId()), // P07 (AUD-6)
                    map("ip", event.ipAddress() != null ? event.ipAddress() : "unknown"),
                    null);
            log.info("AUDIT: user_authenticated userId={} schema={}", event.userId(), event.tenantId());
        } finally {
            TenantContext.clear();
        }
    }

    /**
     * Handle onboarding completed event.
     *
     * <p><b>AUTHENTICATED endpoint</b> — {@code /api/v1/onboarding/complete} requires a valid
     * access JWT. JwtAuthFilter has already set TenantContext → NO manual management needed.
     */
    @EventListener
    public void on(OnboardingCompletedEvent event) {
        // Authenticated endpoint — JwtAuthFilter already set TenantContext; NO manual set/clear
        write(event.actorId(), event.tenantId(), "ONBOARDING_COMPLETED", "Tenant", event.actorId(),
                null,
                map("sectorType", event.sectorType().name(),
                        "storeName", event.storeName(),
                        "categoriesCreated", event.categoriesCreated()),
                null, event.storeName(), null, null);
        log.info("AUDIT: onboarding_completed tenantId={} sector={} storeName={} categoriesCreated={} actorId={}",
                event.tenantId(), event.sectorType(), event.storeName(),
                event.categoriesCreated(), event.actorId());
    }

    // ── Product Events (Story 2.1) ───────────────────────────────────────────

    @EventListener
    public void on(ProductCreatedEvent event) {
        write(event.actorId(), event.tenantId(), "PRODUCT_CREATED", "Product", event.productId(),
                null,
                map("productName", event.productName(), "productSku", event.productSku()),
                null, event.productName(), null, event.actorName());
        log.info("AUDIT: product_created productId={} productName={} tenantId={} actorId={}",
                event.productId(), event.productName(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(ProductUpdatedEvent event) {
        writeRaw(event.actorId(), event.tenantId(), "PRODUCT_UPDATED", "Product", event.productId(),
                event.valueBefore(),  // JSON from event (field-by-field)
                event.valueAfter(),   // JSON from event
                null, event.productName(), null, null);
        log.info("AUDIT: product_updated productId={} productName={} tenantId={} actorId={}",
                event.productId(), event.productName(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(ProductPhotoUpdatedEvent event) {
        // French values only (v1s-16-20): the history shows them as is.
        write(event.actorId(), event.tenantId(), "PRODUCT_PHOTO_UPDATED", "Product", event.productId(),
                map("photo", event.hadPhoto() ? "Photo présente" : "Aucune photo"),
                map("photo", event.hasPhoto() ? (event.hadPhoto() ? "Photo remplacée" : "Photo ajoutée")
                        : "Photo supprimée"),
                null, event.productName(), null, event.actorName());
        log.info("AUDIT: product_photo_updated productId={} hasPhoto={} tenantId={} actorId={}",
                event.productId(), event.hasPhoto(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(ProductArchivedEvent event) {
        write(event.actorId(), event.tenantId(), "PRODUCT_ARCHIVED", "Product", event.productId(),
                null,
                map("productName", event.productName(), "productSku", event.productSku(), "archived", true),
                null, event.productName(), null, null);
        log.info("AUDIT: product_archived productId={} productName={} tenantId={} actorId={}",
                event.productId(), event.productName(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(ProductUnarchivedEvent event) {
        write(event.actorId(), event.tenantId(), "PRODUCT_UNARCHIVED", "Product", event.productId(),
                null,
                map("productName", event.productName(), "productSku", event.productSku(), "archived", false),
                null, event.productName(), null, null);
        log.info("AUDIT: product_unarchived productId={} productName={} tenantId={} actorId={}",
                event.productId(), event.productName(), event.tenantId(), event.actorId());
    }

    /** Story 20.1 — « Produit fusionné »: both names, never an id (the merged product is the audited entity). */
    @EventListener
    public void on(ProductMergedEvent event) {
        write(event.actorId(), event.tenantId(), "PRODUCT_MERGED", "Product", event.sourceProductId(),
                null,
                map("productName", event.sourceProductName(), "mergedInto", event.targetProductName(),
                        "archived", true),
                null, event.sourceProductName(), null, null);
        log.info("AUDIT: product_merged sourceId={} targetId={} tenantId={} actorId={}",
                event.sourceProductId(), event.targetProductId(), event.tenantId(), event.actorId());
    }

    /** Story 17.12 — « Suivi du stock activé / désactivé » (French labels only, no technical value). */
    @EventListener
    public void on(ProductStockTrackingChangedEvent event) {
        write(event.actorId(), event.tenantId(),
                event.tracked() ? "STOCK_TRACKING_ENABLED" : "STOCK_TRACKING_DISABLED", "Product", event.productId(),
                null,
                map("productName", event.productName()),
                null, event.productName(), null, null);
        log.info("AUDIT: stock_tracking_{} productId={} tenantId={} actorId={}",
                event.tracked() ? "enabled" : "disabled", event.productId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(StockThresholdChangedEvent event) {
        write(event.actorId(), event.tenantId(), "STOCK_THRESHOLD_UPDATED", "Product", event.productId(),
                map("threshold", event.previousThreshold()),
                map("productName", event.productName(), "threshold", event.newThreshold()),
                null, event.productName(), null, null);
        log.info("AUDIT: stock_threshold_updated productId={} {}→{} tenantId={} actorId={}",
                event.productId(), event.previousThreshold(), event.newThreshold(),
                event.tenantId(), event.actorId());
    }

    /**
     * Handle sale price override event (Epic 4 — POS). entityType="PriceOverride" so that
     * compliance queries can filter by entity type.
     */
    @EventListener
    public void on(SalePriceOverriddenEvent event) {
        write(event.actorId(), event.tenantId(), "PRICE_OVERRIDDEN", "PriceOverride", event.productId(),
                map("cataloguePrice", event.cataloguePrice()),
                map("appliedPrice", event.appliedPrice(),
                        "productName", event.productName() != null ? event.productName() : ""),
                null, event.productName(),
                map("saleId", event.saleId() != null ? event.saleId().toString() : null,
                        "occurredAt", str(event.occurredAt())),
                null);
        log.info("AUDIT: price_overridden productId={} cataloguePrice={} appliedPrice={} tenantId={} actorId={}",
                event.productId(), event.cataloguePrice(), event.appliedPrice(),
                event.tenantId(), event.actorId());
    }

    // ── Stock Events (Story 2.3) ──────────────────────────────────────────────

    @EventListener
    public void on(StockAdjustedEvent event) {
        write(event.actorId(), event.tenantId(), "STOCK_ADJUSTED", "StockMovement", event.productId(),
                map("quantityBefore", event.quantityBefore()),
                map("movementType", event.movementType().name(),
                        "quantityChange", event.quantityChange(),
                        "quantityAfter", event.quantityAfter()),
                event.storeId(), event.productName(),
                map("storeId", str(event.storeId()),
                        "variantId", str(event.variantId()),
                        "notes", event.notes(),
                        // v1s-16-23: where the goods went / came from (null → dropped by writeRaw)
                        "destinationStoreName", event.movementType() == MovementKind.TRANSFER_OUT
                                ? event.counterpartStoreName() : null,
                        "sourceStoreName", event.movementType() == MovementKind.TRANSFER_IN
                                ? event.counterpartStoreName() : null),
                event.actorName());
        log.info("AUDIT: stock_adjusted productId={} type={} before={} change={} after={} tenantId={}",
                event.productId(), event.movementType(), event.quantityBefore(),
                event.quantityChange(), event.quantityAfter(), event.tenantId());
    }

    @EventListener
    public void on(StockThresholdBreachedEvent event) {
        write(event.actorId(), event.tenantId(), "STOCK_THRESHOLD_BREACHED", "StockAlert", event.productId(),
                null,
                map("productName", event.productName(),
                        "currentQuantity", event.currentQuantity(),
                        "threshold", event.threshold()),
                event.storeId(), event.productName(),
                map("storeId", str(event.storeId())),
                null);
        log.warn("AUDIT: stock_threshold_breached productId={} product={} qty={} threshold={} tenantId={}",
                event.productId(), event.productName(), event.currentQuantity(),
                event.threshold(), event.tenantId());
    }

    // ── Contact Events (Story 2.5) ────────────────────────────────────────────

    @EventListener
    public void on(ClientCreatedEvent event) {
        write(event.actorId(), event.tenantId(), "CLIENT_CREATED", "Client", event.clientId(),
                null, map("name", event.name()), null, event.name(), null, null);
        log.info("AUDIT: client_created clientId={} tenantId={} actorId={}",
                event.clientId(), event.tenantId(), event.actorId());
    }

    /** P07 — « Client modifié »: the fields that changed, before → after. */
    @EventListener
    public void on(com.keevo.shared.event.catalog.contact.ClientUpdatedEvent event) {
        write(event.actorId(), event.tenantId(), "CLIENT_UPDATED", "Client", event.clientId(),
                event.before().isEmpty() ? null : event.before(), event.after(),
                event.storeId(), event.name(), null, null);
        log.info("AUDIT: client_updated clientId={} fields={} tenantId={} actorId={}",
                event.clientId(), event.after().keySet(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(ClientArchivedEvent event) {
        write(event.actorId(), event.tenantId(), "CLIENT_ARCHIVED", "Client", event.clientId(),
                null, map("name", event.name(), "archived", true), null, event.name(), null, null);
        log.info("AUDIT: client_archived clientId={} tenantId={} actorId={}",
                event.clientId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(ClientUnarchivedEvent event) {
        write(event.actorId(), event.tenantId(), "CLIENT_UNARCHIVED", "Client", event.clientId(),
                map("archived", true), map("name", event.name(), "archived", false),
                null, event.name(), null, null);
        log.info("AUDIT: client_unarchived clientId={} tenantId={} actorId={}",
                event.clientId(), event.tenantId(), event.actorId());
    }

    /** Story 20.2 — consent to marketing messages recorded or withdrawn by the team (REST or sync). */
    @EventListener
    public void on(ClientMarketingConsentChangedEvent event) {
        String action = event.consent() ? "CLIENT_MARKETING_CONSENT_GIVEN" : "CLIENT_MARKETING_CONSENT_WITHDRAWN";
        write(event.actorId(), event.tenantId(), action, "Client", event.clientId(),
                map("marketingConsent", !event.consent()), map("name", event.name(), "marketingConsent", event.consent()),
                event.storeId(), event.name(), null, null);
        log.info("AUDIT: client_marketing_consent clientId={} consent={} tenantId={} actorId={}",
                event.clientId(), event.consent(), event.tenantId(), event.actorId());
    }

    /** Story 20.2 — the owner moved a client to another store (store names only, never ids). */
    @EventListener
    public void on(ClientStoreChangedEvent event) {
        write(event.actorId(), event.tenantId(), "CLIENT_STORE_CHANGED", "Client", event.clientId(),
                map("storeName", event.fromStoreName()), map("name", event.name(), "storeName", event.toStoreName()),
                event.toStoreId(), event.name(), null, null);
        log.info("AUDIT: client_store_changed clientId={} tenantId={} actorId={}",
                event.clientId(), event.tenantId(), event.actorId());
    }

    /** v1s-14-15 — REST create or sync CREATE_CATEGORY. */
    @EventListener
    public void on(CategoryCreatedEvent event) {
        write(event.actorId(), event.tenantId(), "CATEGORY_CREATED", "Category", event.categoryId(),
                null,
                map("name", event.name(),
                        "parentId", event.parentId() != null ? event.parentId().toString() : null),
                null, event.name(), null, null);
        log.info("AUDIT: category_created categoryId={} tenantId={} actorId={}",
                event.categoryId(), event.tenantId(), event.actorId());
    }

    /** v1s-14-15 — toggle (REST/sync) or REST delete. */
    @EventListener
    public void on(CategoryActiveChangedEvent event) {
        write(event.actorId(), event.tenantId(),
                event.active() ? "CATEGORY_ACTIVATED" : "CATEGORY_DEACTIVATED",
                "Category", event.categoryId(),
                map("active", !event.active()),
                map("name", event.name(), "active", event.active()),
                null, event.name(), null, null);
        log.info("AUDIT: category_{} categoryId={} tenantId={} actorId={}",
                event.active() ? "activated" : "deactivated",
                event.categoryId(), event.tenantId(), event.actorId());
    }

    /** v1s-14-15 — REST rename or sync RENAME_CATEGORY. */
    @EventListener
    public void on(CategoryRenamedEvent event) {
        write(event.actorId(), event.tenantId(), "CATEGORY_RENAMED", "Category", event.categoryId(),
                map("name", event.oldName()),
                map("name", event.newName()),
                null, event.newName(), null, null);
        log.info("AUDIT: category_renamed categoryId={} tenantId={} actorId={}",
                event.categoryId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(SupplierCreatedEvent event) {
        write(event.actorId(), event.tenantId(), "SUPPLIER_CREATED", "Supplier", event.supplierId(),
                null, map("name", event.name()), null, event.name(), null, null);
        log.info("AUDIT: supplier_created supplierId={} tenantId={} actorId={}",
                event.supplierId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(SupplierArchivedEvent event) {
        write(event.actorId(), event.tenantId(), "SUPPLIER_ARCHIVED", "Supplier", event.supplierId(),
                null, map("name", event.name(), "archived", true), null, event.name(), null, null);
        log.info("AUDIT: supplier_archived supplierId={} tenantId={} actorId={}",
                event.supplierId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(SupplierUpdatedEvent event) {
        write(event.actorId(), event.tenantId(), "SUPPLIER_UPDATED", "Supplier", event.supplierId(),
                event.before(), event.after(),
                null, event.supplierName(), null, null);
        log.info("AUDIT: supplier_updated supplierId={} fields={} tenantId={} actorId={}",
                event.supplierId(), event.after().keySet(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(SupplierProductsChangedEvent event) {
        write(event.actorId(), event.tenantId(), "SUPPLIER_PRODUCTS_UPDATED", "Supplier", event.supplierId(),
                map("productCount", event.previousCount()),
                map("productCount", event.newCount(),
                        "productsAdded", event.added(), "productsRemoved", event.removed()),
                null, event.supplierName(), null, null);
        log.info("AUDIT: supplier_products_updated supplierId={} +{} -{} tenantId={} actorId={}",
                event.supplierId(), event.added(), event.removed(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(SupplierUnarchivedEvent event) {
        write(event.actorId(), event.tenantId(), "SUPPLIER_UNARCHIVED", "Supplier", event.supplierId(),
                map("archived", true), map("name", event.name(), "archived", false),
                null, event.name(), null, null);
        log.info("AUDIT: supplier_unarchived supplierId={} tenantId={} actorId={}",
                event.supplierId(), event.tenantId(), event.actorId());
    }

    // ── Store Events (Story 3.1) — store column = the store itself ───────────

    @EventListener
    public void on(StoreCreatedEvent event) {
        write(event.actorId(), event.tenantId(), "STORE_CREATED", "Store", event.storeId(),
                null, map("name", event.name(), "type", event.type().name()),
                event.storeId(), event.name(), null, null);
        log.info("AUDIT: store_created storeId={} name={} type={} tenantId={} actorId={}",
                event.storeId(), event.name(), event.type(), event.tenantId(), event.actorId());
    }

    /**
     * {@code valueBefore} / {@code valueAfter} hold the fields that changed (Story 19.12: name, address, phone, Bref
     * fields — null when none did). An edit always carries {@code newName} / {@code name} in {@code valueAfter} (keys
     * read by the shipped app); a logo-only event carries only the logo change.
     */
    @EventListener
    public void on(StoreUpdatedEvent event) {
        Map<String, Object> after;
        if (event.after().containsKey("logo")) {
            after = new LinkedHashMap<>(event.after());
        } else {
            after = new LinkedHashMap<>(map("newName", event.newName(), "name", event.newName()));
            after.putAll(event.after());
        }
        write(event.actorId(), event.tenantId(), "STORE_UPDATED", "Store", event.storeId(),
                event.before().isEmpty() ? null : event.before(), after,
                event.storeId(), event.newName(), null, null);
        log.info("AUDIT: store_updated storeId={} newName={} tenantId={} actorId={}",
                event.storeId(), event.newName(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(StoreReactivatedEvent event) {
        write(event.actorId(), event.tenantId(), "STORE_REACTIVATED", "Store", event.storeId(),
                null, map("name", event.name(), "deactivated", false),
                event.storeId(), event.name(), null, null);
        log.info("AUDIT: store_reactivated storeId={} name={} tenantId={} actorId={}",
                event.storeId(), event.name(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(StoreDeactivatedEvent event) {
        write(event.actorId(), event.tenantId(), "STORE_DEACTIVATED", "Store", event.storeId(),
                null, map("name", event.name(), "deactivated", true),
                event.storeId(), event.name(), null, null);
        log.info("AUDIT: store_deactivated storeId={} name={} tenantId={} actorId={}",
                event.storeId(), event.name(), event.tenantId(), event.actorId());
    }

    // ── Employee events (Story 14.11) — events carry no name → label null ────

    @EventListener
    public void on(EmployeeUpdatedEvent event) {
        write(event.actorId(), event.tenantId(), "EMPLOYEE_UPDATED", "Employee", event.employeeId(),
                null, map("fieldsChanged", frenchFields(event.fieldsChanged())), null,
                names.employeeName(schema(event.tenantId()), event.employeeId()), null, null); // P07 (AUD-6)
        log.info("AUDIT: employee_updated employeeId={} fieldsChanged={} tenantId={} actorId={}",
                event.employeeId(), event.fieldsChanged(), event.tenantId(), event.actorId());
    }

    /** P07 — « Employé ajouté » (V1 parity): the member's name, store and role — never his phone. */
    @EventListener
    public void on(com.keevo.shared.event.catalog.employee.EmployeeAddedEvent event) {
        String store = names.storeName(schema(event.tenantId()), event.storeId());
        write(event.actorId(), event.tenantId(), "EMPLOYEE_CREATED", "Employee", event.employeeId(),
                null, map("name", event.fullName(), "storeName", store, "role", event.role()),
                event.storeId(), event.fullName() != null ? event.fullName()
                        : names.employeeName(schema(event.tenantId()), event.employeeId()), null, null);
        log.info("AUDIT: employee_created employeeId={} tenantId={} actorId={}",
                event.employeeId(), event.tenantId(), event.actorId());
    }

    /** P07 — « Employé désactivé » / « Employé réactivé ». */
    @EventListener
    public void on(com.keevo.shared.event.catalog.employee.EmployeeActiveChangedEvent event) {
        String name = event.fullName() != null && !event.fullName().isBlank() ? event.fullName()
                : names.employeeName(schema(event.tenantId()), event.employeeId());
        write(event.actorId(), event.tenantId(), event.active() ? "EMPLOYEE_REACTIVATED" : "EMPLOYEE_DEACTIVATED",
                "Employee", event.employeeId(), map("accountActive", !event.active()), // P07: « Compte actif »
                map("name", name, "accountActive", event.active()), null, name, null, null);
        log.info("AUDIT: employee_{} employeeId={} tenantId={} actorId={}", event.active() ? "reactivated"
                : "deactivated", event.employeeId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(EmployeeRoleChangedEvent event) {
        write(event.actorId(), event.tenantId(), "EMPLOYEE_ROLE_CHANGED", "Employee", event.employeeId(),
                map("role", event.previousRole()),
                map("role", event.newRole()),
                null, names.employeeName(schema(event.tenantId()), event.employeeId()), null, null); // P07
        log.info("AUDIT: employee_role_changed employeeId={} {}→{} tenantId={} actorId={}",
                event.employeeId(), event.previousRole(), event.newRole(),
                event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(EmployeePasswordSetByOwnerEvent event) {
        write(event.actorId(), event.tenantId(), "EMPLOYEE_PASSWORD_SET_BY_OWNER", "Employee",
                event.employeeId(),
                null, map("forcedReset", true), null,
                names.employeeName(schema(event.tenantId()), event.employeeId()), null, null); // P07 (AUD-6)
        log.info("AUDIT: employee_password_set_by_owner employeeId={} tenantId={} actorId={}",
                event.employeeId(), event.tenantId(), event.actorId());
    }

    // ── Device sessions (Story 16.11) ────────────────────────────────────────

    static final String ACTION_DEVICE_SESSION_CLOSED = "DEVICE_SESSION_CLOSED";
    static final String ACTION_DEVICE_SESSIONS_CLOSED = "DEVICE_SESSIONS_CLOSED";
    static final String ACTION_DEVICE_SESSION_REPLAY_REVOKED = "DEVICE_SESSION_REPLAY_REVOKED";
    static final String ACTION_USER_LOGGED_OUT = "USER_LOGGED_OUT"; // P07 — « Déconnexion »

    /**
     * « Appareil déconnecté » / « Toutes les autres sessions fermées » / « Session coupée par
     * sécurité ». The replay case comes from the public {@code /auth/refresh}: no TenantContext is
     * set, so the event's account is bound for the write and restored afterwards.
     */
    @EventListener
    public void on(DeviceSessionClosedEvent event) {
        String action = switch (event.scope()) {
            case ONE -> ACTION_DEVICE_SESSION_CLOSED;
            case ALL_OTHERS -> ACTION_DEVICE_SESSIONS_CLOSED;
            case REPLAY -> ACTION_DEVICE_SESSION_REPLAY_REVOKED;
            case LOGOUT -> ACTION_USER_LOGGED_OUT; // P07
        };
        if (event.tenantId() == null) {
            return; // a session without company (login pending): nothing to write in a company's history
        }
        UUID actor = event.actorId() != null ? event.actorId() : event.targetUserId();
        String previous = TenantContext.getCurrentTenant();
        boolean bind = previous == null || !previous.equals(event.tenantId());
        if (bind) {
            TenantContext.setCurrentTenant(event.tenantId());
        }
        try {
            write(actor, event.tenantId(), action, "User", event.targetUserId(),
                    null, map("sessions", event.sessions()),
                    null, deviceObject(event), null, null);
        } finally {
            if (bind) {
                if (previous == null) TenantContext.clear();
                else TenantContext.setCurrentTenant(previous);
            }
        }
        log.info("AUDIT: {} targetUser={} sessions={} tenantId={} actorId={}",
                action.toLowerCase(java.util.Locale.ROOT), event.targetUserId(), event.sessions(),
                event.tenantId(), event.actorId());
    }

    static final String ACTION_MCP_TOKEN_CREATED = "MCP_TOKEN_CREATED";
    static final String ACTION_MCP_TOKEN_REVOKED = "MCP_TOKEN_REVOKED";

    /**
     * Story 21.9 — « Accès IA externe créé » / « Accès IA externe révoqué »: the token's name only (never the token
     * nor its hash).
     */
    @EventListener
    public void on(McpAccessTokenChangedEvent event) {
        String action = event.change() == McpAccessTokenChangedEvent.Change.CREATED
                ? ACTION_MCP_TOKEN_CREATED : ACTION_MCP_TOKEN_REVOKED;
        write(event.actorId(), event.tenantId(), action, "McpAccessToken", event.tokenId(),
                null, null, null, event.tokenName(), null, null);
        log.info("AUDIT: {} tenantId={} actorId={}", action.toLowerCase(java.util.Locale.ROOT), event.tenantId(),
                event.actorId());
    }

    // ── WhatsApp Business of the company (Story 21.5) ───────────────────────

    static final String ACTION_WHATSAPP_ACCOUNT_CONNECTED = "WHATSAPP_ACCOUNT_CONNECTED";
    static final String ACTION_WHATSAPP_ACCOUNT_DISCONNECTED = "WHATSAPP_ACCOUNT_DISCONNECTED";

    /** Story 21.5 — the number as Meta displays it is the label; the access token is never part of the event. */
    @EventListener
    public void on(WhatsAppAccountChangedEvent event) {
        String action = event.change() == WhatsAppAccountChangedEvent.Change.CONNECTED
                ? ACTION_WHATSAPP_ACCOUNT_CONNECTED : ACTION_WHATSAPP_ACCOUNT_DISCONNECTED;
        write(event.actorId(), event.tenantId(), action, "WhatsAppAccount", event.accountId(),
                null, null, null, event.displayPhoneNumber() == null ? "WhatsApp Business"
                        : event.displayPhoneNumber(), null, null);
        log.info("AUDIT: {} tenantId={} actorId={}", action.toLowerCase(java.util.Locale.ROOT), event.tenantId(),
                event.actorId());
    }

    /** Story 21.6 — a WhatsApp campaign of the company: created, changed, launched, scheduled, cancelled, deleted, sent. */
    @EventListener
    public void on(com.keevo.shared.event.catalog.campaign.WhatsAppCampaignChangedEvent event) {
        String action = "WHATSAPP_CAMPAIGN_" + event.change().name();
        // the end of a send and a scheduled start are facts of the platform: the system actor (audit_log.user_id NOT NULL)
        UUID actor = event.actorId() == null ? com.keevo.shared.event.catalog.onboarding.SaleFlowChangedEvent.SYSTEM_ACTOR
                : event.actorId();
        write(actor, event.tenantId(), action, "WhatsAppCampaign", event.campaignId(), null, null, null,
                event.name(), event.detail() == null ? null : Map.of("detail", event.detail()), null);
        log.info("AUDIT: {} tenantId={} actorId={}", action.toLowerCase(java.util.Locale.ROOT), event.tenantId(),
                event.actorId());
    }

    // ── Account deletion events (Story 14.5, FR91) ──────────────────────────

    @EventListener
    public void on(ReportPreferencesUpdatedEvent event) {
        write(event.actorId(), event.tenantId(), "REPORT_PREFERENCES_UPDATED", "Tenant", event.preferencesId(),
                event.before(), event.after(),
                null, "Préférences des rapports", null, null);
        log.info("AUDIT: report_preferences_updated fields={} tenantId={} actorId={}",
                event.after().keySet(), event.tenantId(), event.actorId());
    }

    /** Story 17.2 — « Classement partagé avec les employés / masqué aux employés » (French labels only). */
    @EventListener
    public void on(LeaderboardVisibilityChangedEvent event) {
        write(event.actorId(), event.tenantId(),
                event.visibleToEmployees() ? "LEADERBOARD_SHARED_WITH_EMPLOYEES" : "LEADERBOARD_HIDDEN_FROM_EMPLOYEES",
                "Tenant", event.preferencesId(),
                null, null,
                null, "Classement des vendeurs", null, null);
        log.info("AUDIT: leaderboard_{} tenantId={} actorId={}",
                event.visibleToEmployees() ? "shared_with_employees" : "hidden_from_employees",
                event.tenantId(), event.actorId());
    }

    /**
     * Story 19.12 — « Parcours de vente modifié », before → after in French (« Caisse » / « Documents »). A change made
     * by the Bref importer may come without a bound tenant: the event's tenant is bound for the write and restored.
     */
    @EventListener
    public void on(SaleFlowChangedEvent event) {
        String previous = TenantContext.getCurrentTenant();
        boolean bind = previous == null || !previous.equals(event.tenantId());
        if (bind) {
            TenantContext.setCurrentTenant(event.tenantId());
        }
        try {
            write(event.actorId(), event.tenantId(), "SALE_FLOW_UPDATED", "Tenant", event.preferencesId(),
                    event.beforeLabel() == null ? null : map("defaultSaleFlow", event.beforeLabel()),
                    map("defaultSaleFlow", event.afterLabel()),
                    null, "Parcours de vente", null, null);
        } finally {
            if (bind) {
                if (previous == null) TenantContext.clear();
                else TenantContext.setCurrentTenant(previous);
            }
        }
        log.info("AUDIT: sale_flow_updated after={} tenantId={} actorId={}", event.afterLabel(), event.tenantId(),
                event.actorId());
    }

    /**
     * Story 19.13 — « Module activé / désactivé par le propriétaire » (« Mes modules »), labelled with the module's
     * French display name; entity = the tenant ({@code Tenant}, its {@code public.tenants.id}). Distinct from the
     * super-admin MODULE_ACTIVATED / MODULE_DEACTIVATED.
     */
    @EventListener
    public void on(ModuleOwnerActivationChangedEvent event) {
        String previous = TenantContext.getCurrentTenant();
        boolean bind = previous == null || !previous.equals(event.tenantId());
        if (bind) {
            TenantContext.setCurrentTenant(event.tenantId());
        }
        try {
            write(event.actorId(), event.tenantId(),
                    event.activated() ? "MODULE_ENABLED_BY_OWNER" : "MODULE_DISABLED_BY_OWNER", "Tenant",
                    event.tenantUuid(), null, map("module", event.moduleDisplayName()),
                    null, event.moduleDisplayName(), null, null);
        } finally {
            if (bind) {
                if (previous == null) TenantContext.clear();
                else TenantContext.setCurrentTenant(previous);
            }
        }
        log.info("AUDIT: module_{}_by_owner module={} tenantId={} actorId={}",
                event.activated() ? "enabled" : "disabled", event.moduleId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(AccountDeletionRequestedEvent event) {
        write(event.actorId(), event.tenantId().toString(), "ACCOUNT_DELETION_REQUESTED", "Tenant",
                event.tenantId(),
                null, map("scheduledDeletionAt", str(event.scheduledDeletionAt())),
                null, null, null, null);
        log.info("AUDIT: account_deletion_requested tenantId={} actorId={} scheduledDeletion={}",
                event.tenantId(), event.actorId(), event.scheduledDeletionAt());
    }

    @EventListener
    public void on(AccountDeletionCancelledEvent event) {
        write(event.actorId(), event.tenantId().toString(), "ACCOUNT_DELETION_CANCELLED", "Tenant",
                event.tenantId(),
                null, map("cancelledAt", str(event.cancelledAt())),
                null, null, null, null);
        log.info("AUDIT: account_deletion_cancelled tenantId={} actorId={}",
                event.tenantId(), event.actorId());
    }

    /** Story 22.19 (D17) — a user changed his own name; only the names that changed, before → after. */
    @EventListener
    public void on(com.keevo.shared.event.catalog.auth.UserProfileUpdatedEvent event) {
        Map<String, Object> before = new LinkedHashMap<>();
        Map<String, Object> after = new LinkedHashMap<>();
        if (!java.util.Objects.equals(event.firstNameBefore(), event.firstName())) {
            before.put("firstName", event.firstNameBefore());
            after.put("firstName", event.firstName());
        }
        if (!java.util.Objects.equals(event.lastNameBefore(), event.lastName())) {
            before.put("lastName", event.lastNameBefore());
            after.put("lastName", event.lastName());
        }
        String fullName = (event.firstName() + " " + event.lastName()).strip();
        write(event.userId(), event.tenantId(), "PROFILE_UPDATED", "User", event.userId(),
                before, after, null, fullName, null, fullName);
        log.info("AUDIT: profile_updated userId={} tenantId={}", event.userId(), event.tenantId());
    }

    // ── Sale events (Story 4.1 / 4.3) ────────────────────────────────────────

    @EventListener
    public void on(SaleCompletedEvent event) {
        write(event.getActorId(), event.getTenantId(), "SALE_COMPLETED", "Sale", event.getSaleId(),
                null,
                map("totalAmount", event.getTotalAmount(),
                        "discountAmount", event.getDiscountAmount(),
                        "itemsSnapshot", event.getItemsSnapshot()),
                event.getStoreId(), saleLabel(event.getTotalAmount()), // P05 (K19)
                map("storeId", str(event.getStoreId()), "occurredAt", str(event.getOccurredAt())),
                null);
        log.info("AUDIT: sale_completed saleId={} storeId={} total={} discount={} tenantId={} actorId={}",
                event.getSaleId(), event.getStoreId(), event.getTotalAmount(),
                event.getDiscountAmount(), event.getTenantId(), event.getActorId());
    }

    @EventListener
    public void on(ProductActivatedEvent event) {
        write(event.actorId(), event.tenantId(), "PRODUCT_ACTIVATED", "Product", event.productId(),
                map("status", "DRAFT"), map("status", "ACTIVE"),
                null, names.productName(schema(event.tenantId()), event.productId()), null, null); // P07 (AUD-6)
        log.info("AUDIT: product_activated productId={} tenantId={} actorId={}",
                event.productId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(SalePendingValidationEvent event) {
        write(event.actorId(), event.tenantId(), "SALE_PENDING_VALIDATION", "Sale", event.saleId(),
                null,
                map("status", "PENDING_VALIDATION",
                        "draftProductIds", event.draftProductIds().stream().map(UUID::toString).toList(),
                        "totalAmount", event.totalAmount()),
                event.storeId(), saleLabel(event.totalAmount()), // P05 (K19)
                map("storeId", str(event.storeId())),
                null);
        log.info("AUDIT: sale_pending_validation saleId={} tenantId={} actorId={}",
                event.saleId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(SaleAutoValidatedEvent event) {
        write(event.actorId(), event.tenantId(), "SALE_AUTO_VALIDATED", "Sale", event.saleId(),
                map("status", "PENDING_VALIDATION"), map("status", "COMPLETED"),
                event.storeId(), LABEL_SALE,
                map("triggerProductId", str(event.triggerProductId())),
                null);
        log.info("AUDIT: sale_auto_validated saleId={} triggeredBy={} tenantId={}",
                event.saleId(), event.triggerProductId(), event.tenantId());
    }

    @EventListener
    public void on(SaleManuallyValidatedEvent event) {
        write(event.actorId(), event.tenantId(), "SALE_MANUALLY_VALIDATED", "Sale", event.saleId(),
                map("status", "PENDING_VALIDATION"), map("status", "COMPLETED"),
                event.storeId(), LABEL_SALE,
                map("justification", event.justification(),
                        "forcedProducts", event.forcedProducts().stream().map(UUID::toString).toList(),
                        // P07 (AUD-6) — the names next to the ids (one query), null when none is known
                        "forcedProductNames", forcedNames(event)),
                null);
        log.info("AUDIT: sale_manually_validated saleId={} forcedProducts={} tenantId={}",
                event.saleId(), event.forcedProducts().size(), event.tenantId());
    }

    @EventListener
    public void on(SaleCancelledEvent event) {
        // P07 — « a annulé une vente de 4 500 FCFA » (V1): the total and the store in the entry, the amount in its object
        write(event.actorId(), event.tenantId(), "SALE_CANCELLED", "Sale", event.saleId(),
                null,
                map("status", "CANCELLED", "itemsSnapshot", event.itemsSnapshot(),
                        "totalAmount", event.totalAmount(),
                        "storeName", names.storeName(schema(event.tenantId()), event.storeId())),
                event.storeId(), event.totalAmount() == null ? LABEL_SALE : saleLabel(event.totalAmount()),
                map("justification", event.justification() != null ? event.justification() : ""),
                null);
        log.info("AUDIT: sale_cancelled saleId={} tenantId={} actorId={}",
                event.saleId(), event.tenantId(), event.actorId());
    }

    /** Field-by-field: before/after are the sale item snapshots; justification is context. */
    @EventListener
    public void on(SaleCorrectedEvent event) {
        writeRaw(event.actorId(), event.tenantId(), "SALE_CORRECTED", "Sale", event.saleId(),
                event.beforeSnapshot(), event.afterSnapshot(),
                event.storeId(), event.totalAmount() == null ? LABEL_SALE : saleLabel(event.totalAmount()), // P07
                map("justification", event.justification()),
                null);
        log.info("AUDIT: sale_corrected saleId={} tenantId={} actorId={}",
                event.saleId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(StockForcedZeroEvent event) {
        write(event.actorId(), event.tenantId(), "STOCK_FORCED_ZERO", "StockLevel", event.productId(),
                null,
                map("requestedQuantity", event.requestedQuantity(),
                        "availableQuantity", event.availableQuantity()),
                event.storeId(), event.productName() != null && !event.productName().isBlank() // P07 (AUD-6)
                        ? event.productName() : names.productName(schema(event.tenantId()), event.productId()),
                map("storeId", str(event.storeId())),
                null);
        log.info("AUDIT: stock_forced_zero productId={} storeId={} requested={} available={}",
                event.productId(), event.storeId(), event.requestedQuantity(), event.availableQuantity());
    }

    // ── Day Closure Events (Story 4.4) ───────────────────────────────────────

    @EventListener
    public void on(DayClosedEvent event) {
        write(event.actorId(), event.tenantId(), "DAY_CLOSED", "DayClosure", event.closureId(),
                null,
                map("totalSales", event.summary().totalSales(),
                        "totalRevenue", event.summary().totalRevenue()),
                event.storeId(), LABEL_DAY_CLOSURE,
                map("storeId", str(event.storeId()),
                        "isAutomatic", event.isAutomatic(),
                        "occurredAt", str(event.occurredAt())),
                null);
        log.info("AUDIT: day_closed closureId={} storeId={} isAutomatic={} totalSales={} totalRevenue={} tenantId={} actorId={}",
                event.closureId(), event.storeId(), event.isAutomatic(),
                event.summary().totalSales(), event.summary().totalRevenue(),
                event.tenantId(), event.actorId());
    }

    // ── Inventory (Story 6.1 – 6.4) ─────────────────────────────────────────

    @EventListener
    public void on(InventorySessionCreatedEvent event) {
        write(event.actorId(), event.tenantId(), "INVENTORY_SESSION_CREATED", "InventorySession",
                event.sessionId(),
                null, map("status", "IN_PROGRESS"),
                event.storeId(), LABEL_INVENTORY,
                map("storeId", str(event.storeId()),
                        "scope", event.scope().name(),
                        "occurredAt", str(event.occurredAt())),
                null);
        log.info("AUDIT: inventory_session_created sessionId={} storeId={} scope={} tenantId={} actorId={}",
                event.sessionId(), event.storeId(), event.scope(),
                event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(InventorySessionCancelledEvent event) {
        write(event.actorId(), event.tenantId(), "INVENTORY_SESSION_CANCELLED", "InventorySession",
                event.sessionId(),
                map("status", "IN_PROGRESS"), map("status", "CANCELLED"),
                event.storeId(), LABEL_INVENTORY,
                map("cancelledBy", str(event.actorId()), "occurredAt", str(event.occurredAt())),
                null);
        log.info("AUDIT: inventory_session_cancelled sessionId={} tenantId={} actorId={}",
                event.sessionId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(InventoryCountSavedEvent event) {
        write(event.actorId(), event.tenantId(), "INVENTORY_COUNT_SAVED", "InventoryCount",
                event.countId(),
                null,
                map("productId", str(event.productId()),
                        "variantId", str(event.variantId()),
                        "theoretical", event.theoretical(),
                        "physical", event.physical(),
                        "ecart", event.ecart()),
                event.storeId(), inventoryCountLabel(event), // P07 (AUD-6) — the store, else « Comptage d'inventaire »
                map("sessionId", str(event.sessionId()), "occurredAt", str(event.occurredAt())),
                null);
        log.info("AUDIT: inventory_count_saved countId={} sessionId={} productId={} ecart={} tenantId={}",
                event.countId(), event.sessionId(), event.productId(), event.ecart(), event.tenantId());
    }

    @EventListener
    public void on(InventoryReportGeneratedEvent event) {
        write(event.actorId(), event.tenantId(), "INVENTORY_REPORT_GENERATED", "InventorySession",
                event.sessionId(),
                null, null,
                event.storeId(), LABEL_INVENTORY,
                map("occurredAt", str(event.occurredAt())),
                null);
        log.info("AUDIT: inventory_report_generated sessionId={} tenantId={} actorId={}",
                event.sessionId(), event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(InventoryValidatedEvent event) {
        write(event.actorId(), event.tenantId(), "INVENTORY_VALIDATED", "InventorySession",
                event.sessionId(),
                map("status", "IN_PROGRESS"),
                map("status", "VALIDATED", "adjustmentCount", event.adjustmentCount()),
                event.storeId(), LABEL_INVENTORY,
                map("occurredAt", str(event.occurredAt())),
                null);
        log.info("AUDIT: inventory_validated sessionId={} adjustments={} tenantId={} actorId={}",
                event.sessionId(), event.adjustmentCount(), event.tenantId(), event.actorId());
    }

    // ── Export (Story v1s-18-1) ──────────────────────────────────────────────

    /**
     * Every accepted export (direct or background), published on the request thread so the entry
     * keeps source ONLINE, the actor label and the device.
     */
    @EventListener
    public void on(DataExportedEvent event) {
        List<String> names = event.datasetLabels().size() == event.datasets().size()
                ? event.datasetLabels() : event.datasets(); // French labels, keys as fallback
        // P07 — « Export Excel — Ventes » (the format as the owner names it, never « XLSX »)
        String label = "Export " + com.keevo.shared.infrastructure.export.ExportValues.frLabel(AuditLabels.VALUES, event.format()) + " — "
                + String.join(", ", names);
        write(event.actorId(), event.tenantId(), "DATA_EXPORTED", "Export", event.exportId(),
                null,
                map("format", event.format(),
                        "datasets", event.datasets(),
                        "storeId", str(event.storeId()),
                        "from", str(event.from()),
                        "to", str(event.to()),
                        "criteria", new java.util.TreeMap<>(event.criteria()),
                        "rowCount", event.rowCount(),
                        "mode", event.mode()),
                event.storeId(), label,
                map("occurredAt", str(event.occurredAt())),
                null);
        log.info("AUDIT: data_exported exportId={} format={} datasets={} rows={} mode={} tenantId={} actorId={}",
                event.exportId(), event.format(), event.datasets(), event.rowCount(), event.mode(),
                event.tenantId(), event.actorId());
    }

    // ── Invoicing (Story 14.1) — label = the invoice number (never a UUID) ───────

    @EventListener
    public void on(InvoiceCreatedEvent event) {
        write(event.actorId(), event.tenantId(), "INVOICE_CREATED", "Invoice", event.invoiceId(),
                null, map("clientName", event.clientName(), "totalAmount", event.totalTtc()),
                null, "brouillon de " + event.clientName(), null, null);
        log.info("AUDIT: invoice_created tenantId={} actorId={}", event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(InvoiceIssuedEvent event) {
        write(event.actorId(), event.tenantId(), "INVOICE_ISSUED", "Invoice", event.invoiceId(),
                null, map("invoiceNumber", event.number(), "clientName", event.clientName(),
                        "totalAmount", event.totalTtc()),
                null, event.number(), null, null);
        log.info("AUDIT: invoice_issued number={} tenantId={} actorId={}", event.number(), event.tenantId(),
                event.actorId());
    }

    /** Story 15.5 — detail « payée le 30/10/2026 » (the day the client paid, Africa/Douala; may be back-dated). */
    @EventListener
    public void on(InvoicePaidEvent event) {
        write(event.actorId(), event.tenantId(), "INVOICE_PAID", "Invoice", event.invoiceId(),
                null, map("invoiceNumber", event.number(), "clientName", event.clientName(),
                        "totalAmount", event.totalTtc(),
                        "paymentMethod", AuditLabels.paymentMethodLabel(event.paymentMethod())), // P07 (AUD-4)
                null, event.number(), map("detail", paidDetail(event.paidAt())), null);
        log.info("AUDIT: invoice_paid number={} tenantId={} actorId={}", event.number(), event.tenantId(),
                event.actorId());
    }

    @EventListener
    public void on(InvoiceCancelledEvent event) {
        write(event.actorId(), event.tenantId(), "INVOICE_CANCELLED", "Invoice", event.invoiceId(),
                null, map("invoiceNumber", event.number(), "clientName", event.clientName(),
                        "totalAmount", event.totalTtc()),
                null, event.number(), map("reason", event.reason()), null);
        log.info("AUDIT: invoice_cancelled number={} tenantId={} actorId={}", event.number(), event.tenantId(),
                event.actorId());
    }

    /**
     * Story 20.4 — a payment received, an instalment scheduled or settled. Label = the invoice number (« brouillon de
     * X » for an instalment scheduled on a draft), detail « 30 000 FCFA reçus le 06/11/2026 » / « 50 000 FCFA à régler
     * le 30/11/2026 » / « 50 000 FCFA réglés le 06/11/2026 » (never a UUID).
     */
    @EventListener
    public void on(InvoicePaymentRecordedEvent event) {
        String action = switch (event.kind()) {
            case RECEIVED -> "INVOICE_PAYMENT_RECEIVED";
            case SCHEDULED -> "INVOICE_INSTALMENT_SCHEDULED";
            case SETTLED -> "INVOICE_INSTALMENT_SETTLED";
            case UPDATED -> "INVOICE_INSTALMENT_UPDATED"; // Story 22.19 (D8)
        };
        String amount = com.keevo.shared.domain.XafAmounts.group(event.amount()) + " FCFA";
        String detail = switch (event.kind()) {
            case SCHEDULED, UPDATED ->
                    amount + " à régler le " + (event.dueDate() == null ? "" : PAID_DAY.format(event.dueDate()));
            case RECEIVED -> amount + " reçus le " + day(event.paidAt());
            case SETTLED -> amount + " réglés le " + day(event.paidAt());
        };
        // Story 22.19 (D8) — an instalment change keeps what it was
        Map<String, Object> before = event.kind() == InvoicePaymentRecordedEvent.Kind.UPDATED
                ? map("amount", event.previousAmount(),
                        "dueDate", event.previousDueDate() == null ? null : PAID_DAY.format(event.previousDueDate()))
                : null;
        write(event.actorId(), event.tenantId(), action, "Invoice", event.invoiceId(),
                before, map("invoiceNumber", event.number(), "clientName", event.clientName(),
                        "amount", event.amount(),
                        "paymentMethod", AuditLabels.paymentMethodLabel(event.method())), // P07 (AUD-4)
                null, event.number() != null ? event.number()
                        : event.clientName() != null ? "brouillon de " + event.clientName() : "brouillon de facture",
                map("detail", detail), null);
        log.info("AUDIT: {} number={} tenantId={} actorId={}", action.toLowerCase(java.util.Locale.ROOT),
                event.number(), event.tenantId(), event.actorId());
    }

    static final String UNKNOWN_PRODUCT = "Produit inconnu";

    /**
     * P07 (AUD-6) — names of the products forced to zero, aligned with {@code forcedProducts} (« Produit inconnu »
     * for a missing one): carried by the event (sale line names), else one lookup for the whole list; null when no
     * product was forced.
     */
    private List<String> forcedNames(SaleManuallyValidatedEvent event) {
        List<UUID> ids = event.forcedProducts();
        if (ids == null || ids.isEmpty()) return null;
        List<String> carried = event.forcedProductNames();
        if (carried != null && carried.size() == ids.size()) {
            return carried.stream().map(n -> n == null || n.isBlank() ? UNKNOWN_PRODUCT : n).toList();
        }
        java.util.Map<UUID, String> byId = names.productNamesById(schema(event.tenantId()), ids);
        return ids.stream().map(id -> byId.getOrDefault(id, UNKNOWN_PRODUCT)).toList();
    }

    /** P07 (AUD-6) — the counted store's name, or « Comptage d'inventaire » when it is unknown. */
    private String inventoryCountLabel(InventoryCountSavedEvent event) {
        String store = names.storeName(schema(event.tenantId()), event.storeId());
        return store == null ? LABEL_INVENTORY_COUNT : store;
    }

    static final String UNKNOWN_DEVICE = "Appareil inconnu";
    static final String OTHER_DEVICES = "Tous les autres appareils";

    /**
     * P07 — the object of a device-session entry: the device's readable label (« Redmi 13C · Android 15 »), its
     * technical fingerprint cut after the first « · » (a build string with « / » or « : », as the app's deviceName
     * does); « Tous les autres appareils » for a « close all others »; « Appareil inconnu » without label.
     */
    static String deviceObject(com.keevo.shared.event.catalog.auth.DeviceSessionClosedEvent event) {
        if (event.scope() == com.keevo.shared.event.catalog.auth.DeviceSessionClosedEvent.Scope.ALL_OTHERS) {
            return OTHER_DEVICES;
        }
        return readableDevice(event.deviceLabel());
    }

    static String readableDevice(String label) {
        if (label == null || label.isBlank()) return UNKNOWN_DEVICE;
        String[] parts = label.strip().split("\\s*·\\s*");
        StringBuilder kept = new StringBuilder(parts[0]);
        for (int i = 1; i < parts.length; i++) {
            if (parts[i].contains("/") || parts[i].contains(":")) break; // a build fingerprint: technical
            kept.append(" · ").append(parts[i]);
        }
        return kept.toString().strip();
    }

    /** P07 — the changed fields of an employee in French (« Boutique », « Prénom »…), never a raw key. */
    static List<String> frenchFields(List<String> fields) {
        if (fields == null) return null;
        return fields.stream().map(f -> AuditLabels.FIELDS.getOrDefault(f,
                com.keevo.shared.infrastructure.export.ExportValues.humanize(f))).toList();
    }

    private static String day(java.time.Instant at) {
        return at == null ? "" : PAID_DAY.format(at.atZone(com.keevo.shared.domain.time.KeevoZones.WAT));
    }

    // ── Quotes (Story 20.3) — label = the quote reference DV-XXXXXXXX (never a UUID) ──────────────────────

    @EventListener
    public void on(QuoteCreatedEvent event) {
        write(event.actorId(), event.tenantId(), "QUOTE_CREATED", "Quote", event.quoteId(),
                null, map("quoteReference", event.reference(), "clientName", event.clientName(),
                        "totalAmount", event.totalTtc()),
                null, event.reference(), map("detail", "pour " + event.clientName()), null);
        log.info("AUDIT: quote_created tenantId={} actorId={}", event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(QuoteConvertedEvent event) {
        write(event.actorId(), event.tenantId(), "QUOTE_CONVERTED", "Quote", event.quoteId(),
                null, map("quoteReference", event.reference(), "invoiceNumber", event.invoiceNumber(),
                        "clientName", event.clientName(), "totalAmount", event.totalTtc()),
                null, event.reference(), map("detail", "Devis converti en facture " + event.invoiceNumber()), null);
        log.info("AUDIT: quote_converted number={} tenantId={} actorId={}", event.invoiceNumber(), event.tenantId(),
                event.actorId());
    }

    @EventListener
    public void on(QuoteCancelledEvent event) {
        write(event.actorId(), event.tenantId(), "QUOTE_CANCELLED", "Quote", event.quoteId(),
                null, map("quoteReference", event.reference(), "clientName", event.clientName(),
                        "totalAmount", event.totalTtc()),
                null, event.reference(), map("reason", event.reason()), null);
        log.info("AUDIT: quote_cancelled tenantId={} actorId={}", event.tenantId(), event.actorId());
    }

    /** Story 14.7 — label = the credit note number, detail « sur la facture FAC-… » (never a UUID). */
    @EventListener
    public void on(CreditNoteIssuedEvent event) {
        write(event.actorId(), event.tenantId(), "CREDIT_NOTE_ISSUED", "CreditNote", event.creditNoteId(),
                null, map("creditNoteNumber", event.number(), "invoiceNumber", event.invoiceNumber(),
                        "totalAmount", event.totalTtc()),
                null, event.number(), map("detail", "sur la facture " + event.invoiceNumber()), null);
        log.info("AUDIT: credit_note_issued number={} tenantId={} actorId={}", event.number(), event.tenantId(),
                event.actorId());
    }

    /**
     * Story 14.2 — label = the invoice number, detail = the masked WhatsApp number (never the full one). Story 20.7:
     * a quote is audited « Devis envoyé » on the quote, label {@code DV-…}. Story 20.8: the channel ({@code channel}
     * = WHATSAPP / SMS / EMAIL, shown « WhatsApp » / « SMS » / « E-mail ») and the masked phone or email.
     */
    @EventListener
    public void on(InvoiceSentEvent event) {
        write(event.actorId(), event.tenantId(), event.quote() ? "QUOTE_SENT" : "INVOICE_SENT",
                event.quote() ? "Quote" : "Invoice", event.invoiceId(),
                null, map(event.quote() ? "quoteReference" : "invoiceNumber", event.number(),
                        "clientName", event.clientName(),
                        "totalAmount", event.totalTtc(), "sentTo", event.maskedPhone(),
                        "channel", event.channelOrDefault()),
                null, event.number(), null, null);
        log.info("AUDIT: invoice_sent channel={} number={} tenantId={} actorId={}", event.channelOrDefault(),
                event.number(), event.tenantId(), event.actorId());
    }

    /** Story 14.2 — the company identity (designation / logo) shown on invoices and export documents. */
    @EventListener
    public void on(CompanyProfileUpdatedEvent event) {
        write(event.actorId(), event.tenantId(), "COMPANY_PROFILE_UPDATED", "Tenant", event.tenantUuid(),
                event.before() == null || event.before().isEmpty() ? null : event.before(),
                event.after() == null || event.after().isEmpty() ? null : event.after(),
                null, event.displayName(), null, null);
        log.info("AUDIT: company_profile_updated fields={} tenantId={} actorId={}",
                event.after() == null ? java.util.Set.of() : event.after().keySet(), event.tenantId(),
                event.actorId());
    }

    // ── Story 20.7 — layouts, signatures, public links, document defaults (label = DV-… / FAC-…, never a UUID) ──

    @EventListener
    public void on(com.keevo.shared.event.catalog.invoicing.InvoiceSignatureChangedEvent event) {
        write(event.actorId(), event.tenantId(), event.removed() ? "INVOICE_SIGNATURE_REMOVED" : "INVOICE_SIGNED",
                event.quote() ? "Quote" : "Invoice", event.invoiceId(), null, null, null, event.reference(),
                map("detail", event.roleLabel()), null);
        log.info("AUDIT: invoice_signature removed={} tenantId={} actorId={}", event.removed(), event.tenantId(),
                event.actorId());
    }

    @EventListener
    public void on(com.keevo.shared.event.catalog.invoicing.InvoiceLayoutChangedEvent event) {
        String detail = event.templateLabel() + (event.ticketWidth() == null ? "" : " — " + event.ticketWidth());
        write(event.actorId(), event.tenantId(), "INVOICE_LAYOUT_CHANGED", event.quote() ? "Quote" : "Invoice",
                event.invoiceId(), null, null, null, event.reference(), map("detail", detail), null);
        log.info("AUDIT: invoice_layout_changed tenantId={} actorId={}", event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(com.keevo.shared.event.catalog.invoicing.InvoiceLinkRotatedEvent event) {
        write(event.actorId(), event.tenantId(), "INVOICE_LINK_ROTATED", event.quote() ? "Quote" : "Invoice",
                event.invoiceId(), null, null, null, event.reference(),
                map("detail", "Les liens partagés auparavant ne s'ouvrent plus"), null);
        log.info("AUDIT: invoice_link_rotated tenantId={} actorId={}", event.tenantId(), event.actorId());
    }

    @EventListener
    public void on(com.keevo.shared.event.catalog.invoicing.DocumentPreferencesUpdatedEvent event) {
        write(event.actorId(), event.tenantId(), "INVOICE_DOCUMENT_SETTINGS_UPDATED", "InvoicingSettings",
                InvoicingSettingsUpdatedEvent.SETTINGS_ENTITY_ID, null, null, null, "Modèles et liens des documents",
                map("detail", event.templateLabel() + " — " + event.ticketWidth() + " — lien valable "
                        + event.publicLinkDays() + " jours"
                        + (event.logoWatermark() == null ? ""
                                : " — logo en filigrane : " + (event.logoWatermark() ? "oui" : "non"))), null);
        log.info("AUDIT: invoice_document_settings_updated tenantId={} actorId={}", event.tenantId(),
                event.actorId());
    }

    @EventListener
    public void on(InvoicingSettingsUpdatedEvent event) {
        String label = event.legalName() != null && !event.legalName().isBlank()
                ? event.legalName() : "Paramètres de facturation";
        write(event.actorId(), event.tenantId(), "INVOICING_SETTINGS_UPDATED", "InvoicingSettings",
                InvoicingSettingsUpdatedEvent.SETTINGS_ENTITY_ID, null, map("name", event.legalName()),
                null, label, null, null);
        log.info("AUDIT: invoicing_settings_updated tenantId={} actorId={}", event.tenantId(), event.actorId());
    }

    // ── Password reset (Story 14.12) — cross-tenant, best-effort ────────────

    /**
     * <b>PUBLIC endpoint</b> — /auth/forgot-password has no JWT, no TenantContext.
     * Audits in EVERY tenant where the user has a membership. Anti-PII: only userId is logged.
     */
    @EventListener
    public void on(PasswordResetRequestedEvent event) {
        auditInEveryMembership(event.userId(), "PASSWORD_RESET_REQUESTED", "password_reset_requested");
    }

    /** Same cross-tenant loop as {@link PasswordResetRequestedEvent}. */
    @EventListener
    public void on(PasswordResetEvent event) {
        auditInEveryMembership(event.userId(), "PASSWORD_RESET", "password_reset");
    }

    private void auditInEveryMembership(UUID userId, String action, String logName) {
        List<String> schemas = userQuery.findMembershipSchemas(userId);
        for (String schema : schemas) {
            TenantContext.setCurrentTenant(schema);
            try {
                write(userId, schema, action, "User", userId,
                        null, map("userId", userId.toString()), null, null, null, null);
                log.info("AUDIT: {} userId={} schema={}", logName, userId, schema);
            } catch (Exception e) {
                // Best-effort audit per tenant — one tenant's audit failure must NOT
                // skip remaining tenants nor propagate to the caller (which would roll
                // back the outer @Transactional and fail the user's password reset).
                log.error("AUDIT FAILED: {} userId={} schema={} error={}",
                        logName, userId, schema, e.getMessage(), e);
            } finally {
                TenantContext.clear();
            }
        }
    }

    // ── Template Method helpers ───────────────────────────────────────────────

    /**
     * Build and record one enriched entry (maps serialized to JSON).
     *
     * @param storeId        event store, or null → actor's assigned store (resolver fallback)
     * @param entityLabel    readable target label, or null
     * @param context        pure context for {@code metadata} (null values dropped)
     * @param eventActorName actor display name carried by the event; preferred over the
     *                       resolver label when non-blank
     */
    private void write(UUID actorId, String tenantId, String action, String entityType, UUID entityId,
                       Map<String, Object> before, Map<String, Object> after,
                       UUID storeId, String entityLabel, Map<String, Object> context,
                       String eventActorName) {
        writeRaw(actorId, tenantId, action, entityType, entityId,
                before != null ? toJson(before) : null,
                after != null ? toJson(after) : null,
                storeId, entityLabel, context, eventActorName);
    }

    private void writeRaw(UUID actorId, String tenantId, String action, String entityType, UUID entityId,
                          String valueBefore, String valueAfter,
                          UUID storeId, String entityLabel, Map<String, Object> context,
                          String eventActorName) {
        AuditWriteContextResolver.WriteContext ctx = contextResolver.resolve();
        Map<String, Object> metadata = new LinkedHashMap<>();
        if (context != null) {
            context.forEach((k, v) -> {
                if (v != null) metadata.put(k, v);
            });
        }
        // The event's real actor name beats the resolver label (a role fallback when no firstName).
        String eventName = blankToNull(eventActorName);
        String actorLabel = eventName != null ? eventName : ctx.actorLabel();
        if (actorLabel != null) metadata.put("actorLabel", actorLabel);

        auditPort.record(new AuditPort.AuditEntry(
                actorId, tenantId, action, entityType, entityId,
                valueBefore, valueAfter,
                storeId != null ? storeId : ctx.fallbackStoreId(),
                truncate(blankToNull(entityLabel), 200),
                ctx.deviceId(),
                ctx.source(),
                metadata.isEmpty() ? null : toJson(metadata)));
    }

    private static final java.time.format.DateTimeFormatter PAID_DAY =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** « payée le 30/10/2026 », null when the payment time is unknown. */
    static String paidDetail(java.time.Instant paidAt) {
        return paidAt == null ? null
                : "payée le " + PAID_DAY.format(paidAt.atZone(com.keevo.shared.domain.time.KeevoZones.WAT));
    }

    /** Insertion-ordered map that tolerates null values (unlike {@code Map.of}). */
    private static Map<String, Object> map(Object... keyValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            m.put((String) keyValues[i], keyValues[i + 1]);
        }
        return m;
    }

    private static String str(Object o) {
        return o != null ? o.toString() : null;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    /** Cut at {@code max} chars without splitting a surrogate pair. */
    private static String truncate(String s, int max) {
        if (s == null || s.length() <= max) return s;
        int end = Character.isHighSurrogate(s.charAt(max - 1)) ? max - 1 : max;
        return s.substring(0, end);
    }

    /**
     * Serialize an object to a JSON string.
     * Returns "{}" on error — the entry is still written, the failure is logged as an error.
     */
    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            log.error("AUDIT_SERIALIZATION_FAILED AuditEventListener: failed to serialize audit JSON — using {{}}: {}",
                    e.getMessage(), e);
            return "{}";
        }
    }
}
