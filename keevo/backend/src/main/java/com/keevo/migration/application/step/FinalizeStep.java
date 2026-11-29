package com.keevo.migration.application.step;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.keevo.migration.application.ImportRun;
import com.keevo.migration.application.ImportStep;
import com.keevo.migration.application.MigrationUnitOfWork;
import com.keevo.migration.domain.model.Canonical;
import com.keevo.migration.domain.model.MigrationRecord;
import com.keevo.migration.domain.port.out.MigrationRecordStore;
import com.keevo.shared.application.port.AuditPort;
import com.keevo.shared.module.ModuleProvisioner;
import com.keevo.shared.module.ProvisioningResult;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static com.keevo.migration.domain.model.MigrationRecord.BREF_USER;
import static com.keevo.migration.domain.model.MigrationRecord.TENANT_IMPORTED;

/**
 * Story 24.6, §10.2 step 12 — the end of an import: the tables of every module the company may now use (its plan is
 * the one 24.5 applied) through {@link ModuleProvisioner#provisionActiveModules} (idempotent: history reads when up to
 * date; no notification, no event), then — once per company — the audit entry {@value #ACTION}
 * {@code {source: bref, counts}} in the company's journal, with its record (owner → {@code tenant_imported}) in the same
 * tenant transaction. The counts are those of the run that writes it.
 *
 * <p>Cost: the provisioning (one lock + history reads per installed module), ≤ 1 audit count + 1 audit insert + 1
 * record.
 */
@Component
@Order(140)
class FinalizeStep implements ImportStep {

    static final String ACTION = "TENANT_IMPORTED";
    static final String ENTITY_TYPE = "Tenant";
    static final String ENTITY_LABEL = "Import depuis Bref Point";
    static final String MODULES_PROVISIONED = "modulesProvisioned";

    /**
     * P07 (AUD-5) — each import counter written again as its own metadata key (labelled in
     * {@code AuditLabels.CONTEXT}, one « Contexte » line per count: « Clients importés : 12 »); {@code counts} stays
     * for compatibility (hidden). A counter missing here is not flattened (it stays in {@code counts} only).
     */
    static final Map<String, String> FLAT_COUNT_KEYS = Map.ofEntries(
            Map.entry(ImportRun.TENANTS_CREATED, "entreprisesCreees"),
            Map.entry(ImportRun.USERS_CREATED, "comptesCrees"),
            Map.entry(ImportRun.MEMBERSHIPS_CREATED, "accesCrees"),
            Map.entry(ImportRun.STORES_CREATED, "boutiquesImportees"),
            Map.entry(ImportRun.LOGOS_IMPORTED, "logosImportes"),
            Map.entry(ImportRun.EMPLOYEES_CREATED, "employesImportes"),
            Map.entry(ImportRun.ALREADY_IMPORTED, "elementsDejaImportes"),
            Map.entry(ImportRun.MEMBERS_SKIPPED_DELETED, "membresSupprimesIgnores"),
            Map.entry(ImportRun.ACCOUNTS_LINKED, "comptesRelies"),
            Map.entry(ImportRun.MEMBERS_INVITED, "membresInvites"),
            Map.entry(ImportRun.AUTHENTICATORS_IMPORTED, "connexionsImportees"),
            Map.entry(ImportRun.CATEGORIES_CREATED, "categoriesImportees"),
            Map.entry(ImportRun.PRODUCTS_CREATED, "produitsImportes"),
            Map.entry(ImportRun.PRODUCTS_MERGED, "produitsFusionnes"),
            Map.entry(ImportRun.CLIENTS_CREATED, "clientsImportes"),
            Map.entry(DocumentsStep.QUOTES_CREATED, "devisImportes"),
            Map.entry(DocumentsStep.INVOICES_CREATED, "facturesImportees"),
            Map.entry(DocumentsStep.INVOICE_LINES_CREATED, "lignesDeFactureImportees"),
            Map.entry(DocumentsStep.PAYMENTS_CREATED, "paiementsImportes"),
            Map.entry(ExpensesStep.EXPENSES_CREATED, "depensesImportees"),
            Map.entry(PortalIndexStep.INDEXED, "facturesDuPortailIndexees"),
            Map.entry(AnnexesStep.ACCOUNTS_IMPORTED, "comptesWhatsappImportes"),
            Map.entry(AnnexesStep.TEMPLATES_IMPORTED, "modelesWhatsappImportes"),
            Map.entry(AnnexesStep.CAMPAIGNS_IMPORTED, "campagnesWhatsappImportees"),
            Map.entry(AnnexesStep.RECIPIENTS_IMPORTED, "destinatairesWhatsappImportes"),
            Map.entry(AnnexesStep.MESSAGES_IMPORTED, "messagesWhatsappImportes"),
            Map.entry(AnnexesStep.CONVERSATIONS_IMPORTED, "conversationsIaImportees"),
            Map.entry(AnnexesStep.NOTIFICATIONS_IMPORTED, "notificationsImportees"),
            Map.entry(AnnexesStep.WEB_PUSH_IMPORTED, "abonnementsWebPushImportes"),
            Map.entry(MonetisationStep.PLANS_APPLIED, "forfaitsAppliques"),
            Map.entry(MonetisationStep.PAYMENT_REQUESTS_IMPORTED, "demandesDePaiementImportees"),
            Map.entry(MonetisationStep.PAYMENTS_RECORDED, "paiementsEnregistres"),
            Map.entry(MonetisationStep.APP_STORE_SUBSCRIPTIONS, "abonnementsStoreImportes"),
            Map.entry(MonetisationStep.APP_STORE_EVENTS, "evenementsStoreImportes"),
            Map.entry(MonetisationStep.CREDIT_IMPORTED_XAF, "creditImporteFcfa"),
            Map.entry(MonetisationStep.SMS_UNITS_IMPORTED, "unitesSmsImportees"),
            Map.entry(MonetisationStep.COUNTERS_IMPORTED, "compteursImportes"),
            Map.entry(MODULES_PROVISIONED, "modulesInstalles"));

    private final ModuleProvisioner provisioner;
    private final AuditPort audit;
    private final MigrationRecordStore records;
    private final MigrationUnitOfWork uow;
    private final ObjectMapper json;

    FinalizeStep(ModuleProvisioner provisioner, AuditPort audit, MigrationRecordStore records,
                 MigrationUnitOfWork uow, ObjectMapper json) {
        this.provisioner = provisioner;
        this.audit = audit;
        this.records = records;
        this.uow = uow;
        this.json = json;
    }

    @Override
    public String label() {
        return "modules et journal";
    }

    @Override
    public Set<String> targetTables() {
        return Set.of(TENANT_IMPORTED);
    }

    @Override
    public void run(ImportRun run) {
        String schema = run.tenantSchema();
        // never inside a transaction: Flyway commits each module script on its own connection
        List<ProvisioningResult> results = provisioner.provisionActiveModules(schema);
        run.count(MODULES_PROVISIONED, (int) results.stream().filter(r -> r.migrationsApplied() > 0).count());
        if (run.imported(BREF_USER, run.ownerId(), TENANT_IMPORTED)) {
            run.count(ImportRun.ALREADY_IMPORTED, 1);
            return;
        }
        String metadata = metadata(run.counts());
        MigrationRecord record = new MigrationRecord(TENANT_IMPORTED, run.tenantId(), BREF_USER, run.ownerId(),
                Canonical.sha256(run.snapshot().owner().canonical()), null);
        uow.tenant(schema, () -> {
            // the audit writes in its own transaction (audit-on-attempt): an entry committed by a run whose record
            // was lost is found here, never written twice
            if (audit.count(new AuditPort.AuditQuery(null, null, null, null, ACTION, ENTITY_TYPE, run.tenantId()))
                    == 0) {
                audit.record(new AuditPort.AuditEntry(run.actorId(), schema, ACTION, ENTITY_TYPE, run.tenantId(),
                        null, null, null, ENTITY_LABEL, null, "SYSTEM", metadata));
            }
            records.insert(run.batchId(), run.ownerId(), List.of(record));
            return null;
        });
        run.remember(List.of(record));
    }

    /**
     * {@code {"source": "bref", "counts": {…}, "clientsImportes": 12, …}} — counters sorted by name (a stable text),
     * then each known counter flattened under its French key (P07, AUD-5), in the same order.
     */
    String metadata(Map<String, Integer> counts) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("source", "bref");
        TreeMap<String, Integer> sorted = new TreeMap<>(counts);
        m.put("counts", sorted);
        sorted.forEach((key, value) -> {
            String flat = FLAT_COUNT_KEYS.get(key);
            if (flat != null && value != null) m.put(flat, value);
        });
        try {
            return json.writeValueAsString(m);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("audit metadata not serializable", e);
        }
    }
}
