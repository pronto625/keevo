package com.keevo.shared.infrastructure.export;

import java.util.Map;
import java.util.Set;

import static java.util.Map.entry;

/**
 * AuditLabels — the French table of the action history (Story v1s-16-20), shared by the server
 * {@code audit_log} export and the app « Historique des actions » through the export contract
 * ({@code keevo/contracts/export-datasets.json}: {@code labels["audit_log.action"]},
 * {@code labels["audit_log.entityType"]} and the {@code audit} section). The app
 * {@code AuditPresenter} maps must stay equal to these (contract tests on both sides).
 *
 * <p>Codes, field keys and class-like object types are never written raw: an unknown one is
 * humanized ({@link ExportValues#humanize(String)}).
 */
public final class AuditLabels {

    private AuditLabels() {
    }

    /** Short French title of every action written by {@code AuditEventListener} (+ app-only codes). */
    public static final Map<String, String> ACTIONS = Map.ofEntries(
            // Account / identity
            entry("USER_REGISTERED", "Inscription"),
            entry("USER_AUTHENTICATED", "Connexion"),
            entry("PASSWORD_RESET_REQUESTED", "Réinitialisation demandée"),
            entry("PASSWORD_RESET", "Mot de passe réinitialisé"),
            entry("ONBOARDING_COMPLETED", "Configuration terminée"),
            entry("PROFILE_UPDATED", "Profil modifié"),                                       // Story 22.19
            entry("ACCOUNT_DELETION_REQUESTED", "Suppression du compte demandée"),
            entry("ACCOUNT_DELETION_CANCELLED", "Suppression du compte annulée"),
            entry("REPORT_PREFERENCES_UPDATED", "Préférences des rapports modifiées"),
            entry("LEADERBOARD_SHARED_WITH_EMPLOYEES", "Classement partagé avec les employés"), // Story 17.2
            entry("LEADERBOARD_HIDDEN_FROM_EMPLOYEES", "Classement masqué aux employés"),      // Story 17.2
            entry("SALE_FLOW_UPDATED", "Parcours de vente modifié"),                          // Story 19.12
            // Products
            entry("PRODUCT_CREATED", "Produit créé"),
            entry("PRODUCT_UPDATED", "Produit modifié"),
            entry("PRODUCT_PHOTO_UPDATED", "Photo du produit modifiée"),
            entry("PRODUCT_ARCHIVED", "Produit archivé"),
            entry("PRODUCT_UNARCHIVED", "Produit désarchivé"),
            entry("PRODUCT_ACTIVATED", "Produit activé"),
            entry("PRODUCT_MERGED", "Produit fusionné"),                 // Story 20.1
            entry("PRICE_OVERRIDDEN", "Prix modifié en caisse"),
            // Stock
            entry("STOCK_ADJUSTED", "Mouvement de stock"),
            entry("STOCK_THRESHOLD_UPDATED", "Seuil d'alerte modifié"),
            entry("STOCK_THRESHOLD_BREACHED", "Alerte de stock bas"),
            entry("STOCK_FORCED_ZERO", "Stock forcé à zéro"),
            entry("STOCK_TRACKING_ENABLED", "Suivi du stock activé"),   // Story 17.12
            entry("STOCK_TRACKING_DISABLED", "Suivi du stock désactivé"), // Story 17.12
            // Contacts
            entry("CLIENT_CREATED", "Client créé"),
            entry("CLIENT_ARCHIVED", "Client archivé"),
            entry("CLIENT_UNARCHIVED", "Client désarchivé"),
            entry("CLIENT_UPDATED", "Client modifié"),                              // P07
            entry("CLIENT_MARKETING_CONSENT_GIVEN", "Accord marketing donné"),      // Story 20.2
            entry("CLIENT_MARKETING_CONSENT_WITHDRAWN", "Accord marketing retiré"), // Story 20.2
            entry("CLIENT_STORE_CHANGED", "Client changé de boutique"),            // Story 20.2
            entry("SUPPLIER_CREATED", "Fournisseur créé"),
            entry("SUPPLIER_ARCHIVED", "Fournisseur archivé"),
            entry("SUPPLIER_UPDATED", "Fournisseur modifié"),
            entry("SUPPLIER_PRODUCTS_UPDATED", "Produits du fournisseur modifiés"),
            entry("SUPPLIER_UNARCHIVED", "Fournisseur désarchivé"),
            // Categories
            entry("CATEGORY_CREATED", "Catégorie créée"),
            entry("CATEGORY_RENAMED", "Catégorie renommée"),
            entry("CATEGORY_ACTIVATED", "Catégorie activée"),
            entry("CATEGORY_DEACTIVATED", "Catégorie désactivée"),
            // Stores
            entry("STORE_CREATED", "Boutique créée"),
            entry("STORE_UPDATED", "Boutique modifiée"),
            entry("STORE_DEACTIVATED", "Boutique désactivée"),
            entry("STORE_REACTIVATED", "Boutique réactivée"),
            // Team
            entry("EMPLOYEE_CREATED", "Employé ajouté"),
            entry("EMPLOYEE_UPDATED", "Employé modifié"),
            entry("EMPLOYEE_ROLE_CHANGED", "Rôle modifié"),
            entry("EMPLOYEE_PASSWORD_SET_BY_OWNER", "Mot de passe défini"),
            entry("EMPLOYEE_DEACTIVATED", "Employé désactivé"),                     // P07
            entry("EMPLOYEE_REACTIVATED", "Employé réactivé"),                      // P07
            // Device sessions (Story 16.11)
            entry("DEVICE_SESSION_CLOSED", "Appareil déconnecté"),
            entry("DEVICE_SESSIONS_CLOSED", "Toutes les autres sessions fermées"),
            entry("DEVICE_SESSION_REPLAY_REVOKED", "Session coupée par sécurité"),
            entry("USER_LOGGED_OUT", "Déconnexion"),                                 // P07
            // External AI access (Story 21.9)
            entry("MCP_TOKEN_CREATED", "Accès IA externe créé"),
            entry("MCP_TOKEN_REVOKED", "Accès IA externe révoqué"),
            entry("WHATSAPP_ACCOUNT_CONNECTED", "WhatsApp Business connecté"),
            entry("WHATSAPP_ACCOUNT_DISCONNECTED", "WhatsApp Business déconnecté"),
            entry("WHATSAPP_CAMPAIGN_CREATED", "Campagne WhatsApp créée"),
            entry("WHATSAPP_CAMPAIGN_UPDATED", "Campagne WhatsApp modifiée"),
            entry("WHATSAPP_CAMPAIGN_DELETED", "Campagne WhatsApp supprimée"),
            entry("WHATSAPP_CAMPAIGN_SEND_STARTED", "Envoi de campagne WhatsApp lancé"),
            entry("WHATSAPP_CAMPAIGN_SCHEDULED", "Campagne WhatsApp programmée"),
            entry("WHATSAPP_CAMPAIGN_CANCELLED", "Campagne WhatsApp annulée"),
            entry("WHATSAPP_CAMPAIGN_COMPLETED", "Campagne WhatsApp envoyée"),
            // Sales
            entry("SALE_COMPLETED", "Vente enregistrée"),
            entry("SALE_PENDING_VALIDATION", "Vente en attente"),
            entry("SALE_AUTO_VALIDATED", "Vente validée automatiquement"),
            entry("SALE_MANUALLY_VALIDATED", "Vente validée"),
            entry("SALE_CANCELLED", "Vente annulée"),
            entry("SALE_CORRECTED", "Vente corrigée"),
            // Closures / inventory
            entry("DAY_CLOSED", "Journée clôturée"),
            entry("INVENTORY_SESSION_CREATED", "Inventaire lancé"),
            entry("INVENTORY_SESSION_CANCELLED", "Inventaire annulé"),
            entry("INVENTORY_COUNT_SAVED", "Comptage enregistré"),
            entry("INVENTORY_REPORT_GENERATED", "Rapport d'inventaire"),
            entry("INVENTORY_VALIDATED", "Inventaire validé"),
            // Export
            entry("DATA_EXPORTED", "Données exportées"),
            // Modules (Story 13.8a: super-admin activation / deactivation)
            entry("MODULE_ACTIVATED", "Module activé"),
            entry("MODULE_DEACTIVATED", "Module désactivé"),
            // Modules — the owner's choice in « Mes modules » (Story 19.13)
            entry("MODULE_ENABLED_BY_OWNER", "Module activé par le propriétaire"),
            entry("MODULE_DISABLED_BY_OWNER", "Module désactivé par le propriétaire"),
            // Invoicing (Story 14.1)
            entry("INVOICE_CREATED", "Facture créée"),
            entry("INVOICE_ISSUED", "Facture émise"),
            entry("INVOICE_PAID", "Facture payée"),
            entry("INVOICE_CANCELLED", "Facture annulée"),
            entry("INVOICING_SETTINGS_UPDATED", "Paramètres de facturation modifiés"),
            entry("INVOICE_SENT", "Facture envoyée"),
            // Credit notes (Story 14.7)
            entry("CREDIT_NOTE_ISSUED", "Avoir émis"),
            // Quotes (Story 20.3)
            entry("QUOTE_CREATED", "Devis créé"),
            entry("QUOTE_CONVERTED", "Devis converti en facture"),
            entry("QUOTE_CANCELLED", "Devis annulé"),
            // Layouts, signatures, public links (Story 20.7)
            entry("QUOTE_SENT", "Devis envoyé"),
            entry("INVOICE_SIGNED", "Document signé"),
            entry("INVOICE_SIGNATURE_REMOVED", "Signature retirée"),
            entry("INVOICE_LAYOUT_CHANGED", "Modèle d'impression modifié"),
            entry("INVOICE_LINK_ROTATED", "Lien public régénéré"),
            entry("INVOICE_DOCUMENT_SETTINGS_UPDATED", "Modèles et liens des documents modifiés"),
            // Collections (Story 20.4)
            entry("INVOICE_PAYMENT_RECEIVED", "Paiement reçu"),
            entry("INVOICE_INSTALMENT_SCHEDULED", "Échéance programmée"),
            entry("INVOICE_INSTALMENT_SETTLED", "Échéance réglée"),
            entry("INVOICE_INSTALMENT_UPDATED", "Échéance modifiée"),                           // Story 22.19
            entry("COMPANY_PROFILE_UPDATED", "Identité de l'entreprise modifiée"),
            entry("ROLE_CREATED", "Rôle créé"),
            entry("ROLE_UPDATED", "Rôle modifié"),
            entry("ROLE_DELETED", "Rôle supprimé"),
            entry("ROLE_ASSIGNED", "Rôle attribué"),
            entry("TENANT_IMPORTED", "Entreprise importée depuis Bref Point"));          // Story 24.6

    /** Singular French noun of each audited object type ({@code entityType}). */
    public static final Map<String, String> ENTITY_TYPES = Map.ofEntries(
            entry("Product", "Produit"),
            entry("Sale", "Vente"),
            entry("StockMovement", "Mouvement de stock"),
            entry("StockAlert", "Alerte de stock"),
            entry("StockLevel", "Niveau de stock"),
            entry("PriceOverride", "Prix de vente"),
            entry("Client", "Client"),
            entry("Supplier", "Fournisseur"),
            entry("Category", "Catégorie"),
            entry("Store", "Boutique"),
            entry("Employee", "Employé"),
            entry("User", "Compte utilisateur"),
            entry("McpAccessToken", "Accès IA externe"),
            entry("WhatsAppAccount", "WhatsApp Business"),
            entry("WhatsAppCampaign", "Campagne WhatsApp"),
            entry("Tenant", "Compte"),
            entry("DayClosure", "Clôture de journée"),
            entry("InventorySession", "Inventaire"),
            entry("InventoryCount", "Comptage d'inventaire"),
            entry("Export", "Export de données"),
            entry("Module", "Module"),
            entry("Invoice", "Facture"),
            entry("InvoicingSettings", "Paramètres de facturation"),
            entry("CreditNote", "Avoir"),
            entry("Quote", "Devis"),
            entry("Role", "Rôle"));

    /** French label of each before/after field key. */
    public static final Map<String, String> FIELDS = Map.ofEntries(
            entry("productName", "Produit"),
            entry("productSku", "Référence"),
            entry("sku", "Référence"),
            entry("name", "Nom"),
            entry("newName", "Nouveau nom"),
            entry("firstName", "Prénom"),
            entry("lastName", "Nom de famille"),
            entry("phoneNumber", "Téléphone"),
            entry("username", "Identifiant"), // P02
            entry("storeId", "Boutique"),
            entry("type", "Type"),
            entry("archived", "Archivé"),
            entry("active", "Active"),
            entry("accountActive", "Compte actif"),                     // P07: a member's account (deactivate / reactivate)
            entry("activated", "Activée"),
            entry("deactivated", "Désactivée"),
            entry("status", "Statut"),
            entry("totalAmount", "Montant total"),
            entry("amount", "Montant"), // Story 20.4 — a payment / an instalment
            entry("discountAmount", "Remise"),
            entry("appliedPrice", "Prix appliqué"),
            entry("cataloguePrice", "Prix catalogue"),
            entry("totalRevenue", "Chiffre d'affaires"),
            entry("totalSales", "Nombre de ventes"),
            entry("price", "Prix de vente"),                               // P07: the product's sale price
            entry("minimumThreshold", "Seuil d'alerte"),                   // P07: product snapshot
            entry("trackStock", "Suivi du stock"),
            entry("categoryName", "Catégorie"),
            entry("photo", "Photo"),
            entry("sellingPrice", "Prix de vente"),
            entry("purchasePrice", "Prix d'achat"),
            entry("buyPrice", "Prix d'achat"),
            entry("costPrice", "Prix de revient"),
            entry("unitPrice", "Prix unitaire"),
            entry("transportCost", "Frais de transport"),
            entry("quantity", "Quantité"),
            entry("quantityBefore", "Quantité avant"),
            entry("quantityChange", "Variation"),
            entry("quantityAfter", "Quantité après"),
            entry("movementType", "Type de mouvement"),
            entry("currentQuantity", "Quantité actuelle"),
            entry("threshold", "Seuil d'alerte"),
            entry("lowStockThreshold", "Seuil d'alerte"),
            entry("requestedQuantity", "Quantité demandée"),
            entry("availableQuantity", "Quantité disponible"),
            entry("theoretical", "Stock théorique"),
            entry("physical", "Stock compté"),
            entry("ecart", "Écart"),
            entry("adjustmentCount", "Ajustements"),
            entry("role", "Rôle"),
            entry("baseRole", "Type de base"),
            entry("permissions", "Droits"),
            entry("stores", "Boutiques"),
            entry("member", "Membre"),
            entry("fieldsChanged", "Champs modifiés"),
            entry("forcedReset", "Changement de mot de passe imposé"),
            entry("sessions", "Sessions fermées"),
            entry("itemsSnapshot", "Articles"),
            entry("scheduledDeletionAt", "Suppression prévue le"),
            entry("cancelledAt", "Annulée le"),
            entry("storeName", "Boutique"),
            entry("sectorType", "Secteur"),
            entry("categoriesCreated", "Catégories créées"),
            entry("tenantCode", "Code du compte"),
            entry("description", "Description"),
            entry("barcode", "Code-barres"),
            entry("mergedInto", "Fusionné avec"),                       // Story 20.1
            entry("marketingConsent", "Accord marketing"),              // Story 20.2
            entry("shareClients", "Partage des clients"),               // Story 20.2 — store update diff
            entry("unit", "Unité"),
            entry("format", "Format"),
            entry("rowCount", "Nombre de lignes"),
            entry("from", "Du"),
            entry("to", "Au"),
            entry("mode", "Mode"),
            entry("phone", "Téléphone"),
            entry("address", "Adresse"),                    // Story 19.12 — store address in the update diff
            entry("email", "E-mail"),
            entry("productCount", "Nombre de produits"),
            entry("productsAdded", "Produits ajoutés"),
            entry("productsRemoved", "Produits retirés"),
            entry("eodReportEnabled", "Rapport de fin de journée"),
            entry("eodReportTime", "Heure du rapport de fin de journée"),
            entry("eodReportChannel", "Envoi du rapport de fin de journée"),
            entry("weeklyReportEnabled", "Rapport hebdomadaire"),
            entry("weeklyReportDay", "Jour du rapport hebdomadaire"),
            entry("weeklyReportTime", "Heure du rapport hebdomadaire"),
            entry("weeklyReportChannel", "Envoi du rapport hebdomadaire"),
            entry("inventoryReportEnabled", "Rapport d'inventaire"),
            entry("inventoryReportChannel", "Envoi du rapport d'inventaire"),
            entry("stockAlertEnabled", "Alertes de stock bas"),
            entry("stockAlertChannel", "Envoi des alertes de stock"),
            entry("trendNotificationEnabled", "Notifications de tendance"),
            // Modules (Story 13.8a, ModuleLifecycleService audit payload)
            entry("module", "Module"),
            entry("statut", "Statut"),
            entry("finAbonnement", "Fin de l'abonnement"),
            entry("entreprise", "Entreprise"),
            entry("donnees", "Données"),
            entry("pack", "Pack"),                                         // P07 (AUD-5) — pack applied (16.4)
            entry("modulesActives", "Modules activés"),                    // P07 (AUD-5)
            // Invoicing (Story 14.1)
            entry("invoiceNumber", "Numéro de facture"),
            entry("quoteReference", "Référence du devis"),
            entry("clientName", "Client"),
            entry("paymentMethod", "Mode de paiement"),
            // P07 — client update diff (Bref profile fields)
            entry("clientNotes", "Remarques"),
            entry("clientType", "Type de client"),
            entry("contactName", "Personne à contacter"),
            entry("website", "Site web"),
            entry("birthDate", "Date de naissance"),
            entry("dueDate", "Échéance"),                                  // P07 (AUD-5) — instalment change
            // Invoice sending, company identity (Story 14.2)
            entry("sentTo", "Envoyée au"),
            entry("channel", "Canal d'envoi"),             // Story 20.8 — WhatsApp, SMS or e-mail
            entry("designation", "Désignation"),
            entry("logo", "Logo"),
            // Stores — Bref fields, default sale flow (Story 19.12)
            entry("category", "Catégorie"),
            entry("niu", "NIU"),
            entry("rccm", "RCCM"),
            entry("country", "Pays"),
            entry("defaultSaleFlow", "Parcours de vente par défaut"),
            // Credit notes (Story 14.7)
            entry("creditNoteNumber", "Numéro d'avoir"));

    /** French label of each code value (statuses, types, roles, sectors, export modes…). */
    public static final Map<String, String> VALUES = Map.ofEntries(
            entry("DRAFT", "Brouillon"),
            entry("ACTIVE", "Actif"),
            entry("INACTIVE", "Inactif"),
            entry("PENDING_VALIDATION", "En attente de validation"),
            entry("COMPLETED", "Terminé(e)"),
            entry("CANCELLED", "Annulé(e)"),
            entry("VALIDATED", "Validé"),
            entry("IN_PROGRESS", "En cours"),
            entry("IN_TRANSIT", "En transit"),
            entry("PENDING_SYNC", "En attente de synchronisation"),
            entry("CONFLICT", "En conflit"),
            entry("SALE", "Vente"),
            entry("PURCHASE", "Réception"),
            entry("STOCK_ENTRY", "Entrée de stock"),
            entry("ADJUSTMENT", "Ajustement"),
            entry("TRANSFER_OUT", "Transfert (sortie)"),
            entry("TRANSFER_IN", "Transfert (entrée)"),
            entry("SALE_CANCELLED", "Annulation de vente"),
            entry("INVENTORY", "Inventaire"),
            entry("CASH", "Espèces"),
            entry("MOBILE_MONEY", "Mobile Money"),
            entry("OWNER", "Propriétaire"),
            entry("EMPLOYEE", "Employé"),
            entry("MANAGER", "Gérant"),
            entry("VIEWER", "Lecteur"),
            entry("STORE", "Boutique"),
            entry("WAREHOUSE", "Entrepôt"),
            entry("FULL", "Complet"),
            entry("CATEGORY", "Par catégorie"),
            entry("PARTIAL", "Partiel"),
            // Sectors (identity/onboarding SectorType)
            entry("CLOTHING", "Vêtements & Shopping"),
            entry("ELECTRONICS", "Électronique & Smartphones"),
            entry("BOOKS_STATIONERY", "Librairie & Fournitures scolaires"),
            entry("HOME_APPLIANCES", "Électroménager & Cuisine"),
            entry("FOOD_GROCERY", "Alimentation"),
            entry("PHARMACY", "Pharmacie"),
            entry("HARDWARE", "Quincaillerie"),
            entry("OTHER", "Autre"),
            // Export modes (DataExportedEvent.MODE_*)
            entry("DIRECT", "Téléchargement direct"),
            entry("DIRECT_INCOMPLETE", "Téléchargement interrompu"),
            entry("BACKGROUND", "Préparé en arrière-plan"),
            // Document sending channels (Story 20.8, InvoiceSentEvent.channel)
            entry("WHATSAPP", "WhatsApp"),
            entry("SMS", "SMS"),
            entry("EMAIL", "E-mail"),
            entry("bref", "Bref Point"),                                               // Story 24.6: import source
            // P07 (AUD-5) — metadata kind of an admin module change (ModuleLifecycleService)
            entry("XLSX", "Excel"),                                                  // P07: export format
            entry("CSV", "CSV"),
            entry("PDF", "PDF"),
            entry("PERSON", "Particulier"),                                          // P07: client type
            entry("COMPANY", "Entreprise"),
            entry("BUNDLE", "Pack appliqué"),
            entry("FORCED", "Désactivation forcée"),
            // P07 (AUD-4) — payment method codes sent by the apps (lower case), written in French since P07
            entry("cash", "Espèces"),
            entry("mobile_money", "Mobile Money"),
            entry("card", "Carte bancaire"),
            entry("bank_transfer", "Virement bancaire"),
            entry("cheque", "Chèque"),
            entry("credit", "Crédit"),
            entry("other", "Autre"));

    /**
     * P07 (AUD-4) — French name of a payment method code (lower or upper case: {@code cash}, {@code MOBILE_MONEY}…);
     * a text that is not a known code (already French, free text) is returned unchanged, null stays null.
     */
    public static String paymentMethodLabel(String method) {
        if (method == null || method.isBlank()) {
            return method;
        }
        String code = method.strip().toLowerCase(java.util.Locale.ROOT);
        return switch (code) {
            case "cash", "mobile_money", "card", "bank_transfer", "cheque", "credit", "other" -> VALUES.get(code);
            default -> method;
        };
    }

    /** French label of each context key (metadata, or the context keys of legacy value_after). */
    public static final Map<String, String> CONTEXT = Map.ofEntries(
            entry("justification", "Justification"),
            entry("notes", "Motif"),
            entry("note", "Motif"),
            entry("motif", "Motif"),
            entry("reason", "Motif"),
            entry("scope", "Périmètre"),
            entry("isAutomatic", "Déclenchement"),
            entry("forcedProducts", "Produits forcés"),
            entry("forcedProductNames", "Produits forcés à zéro"),         // P07 (AUD-6) — names, next to the ids
            entry("kind", "Type"),                                         // P07 (AUD-5) — Pack appliqué / Désactivation forcée
            entry("source", "Provenance"),                                 // Story 24.6 — TENANT_IMPORTED {source: bref}
            // v1s-16-23: other store of a transfer
            entry("destinationStoreName", "Vers"),
            entry("sourceStoreName", "Depuis"),
            // P07 (AUD-5) — TENANT_IMPORTED counters, one line each (FinalizeStep.FLAT_COUNT_KEYS)
            entry("entreprisesCreees", "Entreprises créées"),
            entry("comptesCrees", "Comptes créés"),
            entry("accesCrees", "Accès créés"),
            entry("boutiquesImportees", "Boutiques importées"),
            entry("logosImportes", "Logos importés"),
            entry("employesImportes", "Employés importés"),
            entry("elementsDejaImportes", "Éléments déjà importés"),
            entry("membresSupprimesIgnores", "Membres supprimés non repris"),
            entry("comptesRelies", "Comptes reliés"),
            entry("membresInvites", "Membres invités"),
            entry("connexionsImportees", "Moyens de connexion importés"),
            entry("categoriesImportees", "Catégories importées"),
            entry("produitsImportes", "Produits importés"),
            entry("produitsFusionnes", "Produits fusionnés"),
            entry("clientsImportes", "Clients importés"),
            entry("devisImportes", "Devis importés"),
            entry("facturesImportees", "Factures importées"),
            entry("lignesDeFactureImportees", "Lignes de facture importées"),
            entry("paiementsImportes", "Paiements importés"),
            entry("depensesImportees", "Dépenses importées"),
            entry("facturesDuPortailIndexees", "Factures du portail client"),
            entry("comptesWhatsappImportes", "Comptes WhatsApp importés"),
            entry("modelesWhatsappImportes", "Modèles WhatsApp importés"),
            entry("campagnesWhatsappImportees", "Campagnes WhatsApp importées"),
            entry("destinatairesWhatsappImportes", "Destinataires WhatsApp importés"),
            entry("messagesWhatsappImportes", "Messages WhatsApp importés"),
            entry("conversationsIaImportees", "Conversations avec l'assistant importées"),
            entry("notificationsImportees", "Notifications importées"),
            entry("abonnementsWebPushImportes", "Abonnements aux notifications web importés"),
            entry("forfaitsAppliques", "Forfaits appliqués"),
            entry("demandesDePaiementImportees", "Demandes de paiement importées"),
            entry("paiementsEnregistres", "Paiements enregistrés"),
            entry("abonnementsStoreImportes", "Abonnements des magasins d'applications importés"),
            entry("evenementsStoreImportes", "Événements des magasins d'applications importés"),
            entry("creditImporteFcfa", "Crédit importé (FCFA)"),
            entry("unitesSmsImportees", "Unités SMS importées"),
            entry("compteursImportes", "Compteurs d'utilisation importés"),
            entry("modulesInstalles", "Modules installés"),
            // Story 14.7: the invoice a credit note is issued on (« sur la facture FAC-… »)
            entry("detail", "Détail"));

    /**
     * Keys never shown (technical or pure context ids). Any key named {@code id} or ending with
     * {@code Id} / {@code Ids} is hidden too ({@link AuditChangesFormatter#isHiddenKey(String)}).
     */
    public static final Set<String> HIDDEN_KEYS = Set.of(
            "actorLabel",
            "occurredAt",
            "cancelledBy",
            "schemaName",
            "ip",
            "tenantId",
            "datasets",
            "criteria",
            "counts",
            // P07 — timestamps of a snapshot: noise in a change list (V1 did not show them)
            "createdAt",
            "updatedAt");                                                         // P07 — flattened into labelled keys

    /** Keys whose string values are codes (translated through {@link #VALUES}, else humanized). */
    public static final Set<String> CODE_KEYS = Set.of(
            "status", "type", "movementType", "role", "scope", "source", "previousRole", "newRole",
            "storeType", "sectorType", "mode", "channel", "kind", "clientType", "format",
            "method", "paymentMethod"); // P07 (AUD-4): lower-case payment codes of old rows (VALUES cash, mobile_money…)
}
