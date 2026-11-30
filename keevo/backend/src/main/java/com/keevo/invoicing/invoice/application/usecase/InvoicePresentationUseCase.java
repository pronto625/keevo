package com.keevo.invoicing.invoice.application.usecase;

import com.keevo.invoicing.invoice.domain.model.DocumentPreferences;
import com.keevo.invoicing.invoice.domain.model.Invoice;
import com.keevo.invoicing.invoice.domain.model.InvoicePresentation;
import com.keevo.invoicing.invoice.domain.model.InvoiceStatus;
import com.keevo.invoicing.invoice.domain.model.InvoiceTemplate;
import com.keevo.invoicing.invoice.domain.model.SignatureRole;
import com.keevo.invoicing.invoice.domain.model.TicketWidth;
import com.keevo.invoicing.invoice.domain.port.out.InvoicePresentationRepository;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceRepository;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceSignatureLimits;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceSignatureNormalizer;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceSignatureStorage;
import com.keevo.invoicing.invoice.domain.port.out.InvoiceSignatureStorage.StoredImage;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.event.catalog.invoicing.DocumentPreferencesUpdatedEvent;
import com.keevo.shared.event.catalog.invoicing.InvoiceLayoutChangedEvent;
import com.keevo.shared.event.catalog.invoicing.InvoiceSignatureChangedEvent;
import com.keevo.shared.infrastructure.security.CurrentActor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Story 20.7 (fusion Keevo × Bref, FUS-FR21/22) — how a document is printed, outside its legal content:
 * <ul>
 *   <li>its layout (one of the 8 Bref templates, ticket paper) — any status, issued invoices included (a layout is
 *       not a legal mention);</li>
 *   <li>its client and seller signatures — stored like the logos (re-encoded PNG / JPEG file, the row keeps the file
 *       name). Signing a cancelled invoice or a converted / cancelled quote is refused; on an issued invoice a
 *       signature is added once and never replaced nor removed (evidence of the agreement) — unless its stored file
 *       is missing; on a quote already sent (WhatsApp or public link) the client signature is frozen the same way;
 *       a draft's signature can be replaced or removed;</li>
 *   <li>the tenant's defaults (layout, paper, public link lifetime).</li>
 * </ul>
 * Every change is audited (signature added / removed, layout, document settings). Partial updates: an absent field
 * ({@code null} {@link Optional}) keeps the current value, {@link Optional#empty()} clears it. Pattern of the logos
 * (Ports &amp; Adapters + file swap after commit). Cost: one locked invoice read, one presentation read, one UPDATE,
 * one file write.
 */
@Service
public class InvoicePresentationUseCase {

    private final InvoiceRepository invoices;
    private final InvoicePresentationRepository presentations;
    private final InvoiceSignatureStorage storage;
    private final InvoiceSignatureNormalizer normalizer;
    private final ApplicationEventPublisher events;
    private final int maxUploadBytes;
    private final Clock clock;

    public InvoicePresentationUseCase(InvoiceRepository invoices, InvoicePresentationRepository presentations,
                                      InvoiceSignatureStorage storage, InvoiceSignatureNormalizer normalizer,
                                      ApplicationEventPublisher events, InvoiceSignatureLimits limits, Clock clock) {
        this.invoices = invoices;
        this.presentations = presentations;
        this.storage = storage;
        this.normalizer = normalizer;
        this.events = events;
        this.maxUploadBytes = limits.maxUploadBytes();
        this.clock = clock;
    }

    /**
     * The document's layout; {@code template} / {@code width} {@code null} = unchanged, empty = back to the tenant
     * default. Any status.
     */
    @Transactional
    public Invoice updateLayout(UUID id, Optional<InvoiceTemplate> template, Optional<TicketWidth> width,
                                UUID actorId, String tenantSchema) {
        Invoice invoice = invoices.findByIdForUpdate(id).orElseThrow(InvoiceQueryUseCase::notFound);
        InvoicePresentation current = presentations.find(id).orElse(InvoicePresentation.NONE);
        InvoiceTemplate t = template == null ? current.template() : template.orElse(null);
        TicketWidth w = width == null ? current.ticketWidth() : width.orElse(null);
        Instant now = clock.instant();
        presentations.updateLayout(id, t, w, now);
        events.publishEvent(new InvoiceLayoutChangedEvent(id,
                InvoicePublicLinkUseCase.reference(invoice, current.legacyReference()), invoice.isQuote(),
                t == null ? "Modèle du compte" : t.label(), w == null ? null : widthLabel(w), actorId, tenantSchema,
                now));
        return invoices.findById(id).orElseThrow(InvoiceQueryUseCase::notFound);
    }

    /** Stores the signature of {@code role} (PNG / JPEG; re-encoded, then ≤ the stored-size limit). */
    @Transactional
    public Invoice sign(UUID id, SignatureRole role, byte[] upload, UUID actorId, String tenantSchema) {
        // cheap checks and the re-encoding first: no database work for a refused upload
        if (upload == null || upload.length == 0) {
            throw new DomainException(ErrorCode.INVOICE_SIGNATURE_INVALID, "Empty signature");
        }
        if (upload.length > maxUploadBytes) {
            throw new DomainException(ErrorCode.INVOICE_SIGNATURE_TOO_LARGE,
                    "Signature upload of " + upload.length + " bytes over " + maxUploadBytes);
        }
        StoredImage image = normalizer.normalize(upload);
        Invoice invoice = invoices.findByIdForUpdate(id).orElseThrow(InvoiceQueryUseCase::notFound);
        InvoicePresentation presentation = presentations.find(id).orElse(InvoicePresentation.NONE);
        String previous = presentation.signature(role);
        assertSignable(invoice);
        if (previous != null && frozen(invoice, presentation, role) && fileExists(tenantSchema, previous)) {
            throw DomainException.userFacing(ErrorCode.INVOICE_INVALID_TRANSITION, invoice.isQuote()
                            ? "Ce devis a été envoyé au client : sa signature ne peut plus être remplacée"
                            : "Ce document émis est déjà signé : sa signature ne peut pas être remplacée",
                    Map.of("status", "déjà signé"));
        }
        // Story 22.19 (D21) — the same image again on a signable document (a draft saved with its signatures):
        // nothing rewritten nor audited. The state guards above still apply (a frozen document answers 409).
        if (previous != null && sameImage(tenantSchema, previous, image)) {
            return invoice;
        }
        String fileName;
        try {
            fileName = storage.store(tenantSchema, id, role, image.content(), image.contentType());
        } catch (IOException e) {
            throw new UncheckedIOException("Signature could not be stored", e);
        }
        onCompletion(() -> {
            if (previous != null && !previous.equals(fileName)) storage.delete(tenantSchema, previous);
        }, () -> storage.delete(tenantSchema, fileName));
        Instant now = clock.instant();
        presentations.updateSignature(id, role, fileName, now);
        events.publishEvent(new InvoiceSignatureChangedEvent(id,
                InvoicePublicLinkUseCase.reference(invoice, presentation.legacyReference()), invoice.isQuote(),
                role.label(), false, actorId, tenantSchema, now));
        return invoices.findById(id).orElseThrow(InvoiceQueryUseCase::notFound);
    }

    /**
     * Removes the signature of {@code role} — a draft (invoice or quote) only, and not a sent quote's client
     * signature; not signed = no-op.
     */
    @Transactional
    public Invoice unsign(UUID id, SignatureRole role, UUID actorId, String tenantSchema) {
        Invoice invoice = invoices.findByIdForUpdate(id).orElseThrow(InvoiceQueryUseCase::notFound);
        InvoicePresentation presentation = presentations.find(id).orElse(InvoicePresentation.NONE);
        String previous = presentation.signature(role);
        if (previous == null) {
            return invoice;
        }
        if (frozen(invoice, presentation, role)) {
            throw DomainException.userFacing(ErrorCode.INVOICE_INVALID_TRANSITION, invoice.isQuote()
                            ? "Ce devis a été envoyé au client : sa signature ne peut plus être retirée"
                            : "La signature d'un document émis ne peut pas être retirée",
                    Map.of("status", "émis"));
        }
        Instant now = clock.instant();
        presentations.updateSignature(id, role, null, now);
        onCompletion(() -> storage.delete(tenantSchema, previous), () -> { });
        events.publishEvent(new InvoiceSignatureChangedEvent(id,
                InvoicePublicLinkUseCase.reference(invoice, presentation.legacyReference()), invoice.isQuote(),
                role.label(), true, actorId, tenantSchema, now));
        return invoices.findById(id).orElseThrow(InvoiceQueryUseCase::notFound);
    }

    /** The stored signature image of {@code role}. @throws DomainException INVOICE_SIGNATURE_NOT_FOUND */
    @Transactional(readOnly = true)
    public StoredImage signature(UUID id, SignatureRole role, String tenantSchema) {
        String file = presentations.find(id).orElseThrow(InvoiceQueryUseCase::notFound).signature(role);
        if (file == null) {
            throw notSigned();
        }
        try {
            return storage.read(tenantSchema, file).orElseThrow(InvoicePresentationUseCase::notSigned);
        } catch (IOException e) {
            throw new UncheckedIOException("Signature could not be read", e);
        }
    }

    /**
     * Story 20.7 — a deleted draft's signature files go after the commit (called by the draft deletion, in its
     * transaction, before the row disappears from the reads).
     */
    public void discardSignatures(UUID id, String tenantSchema) {
        InvoicePresentation p = presentations.find(id).orElse(InvoicePresentation.NONE);
        String client = p.clientSignature();
        String seller = p.sellerSignature();
        if (client == null && seller == null) {
            return;
        }
        onCompletion(() -> {
            if (client != null) storage.delete(tenantSchema, client);
            if (seller != null) storage.delete(tenantSchema, seller);
        }, () -> { });
    }

    @Transactional(readOnly = true)
    public DocumentPreferences preferences() {
        return presentations.preferences();
    }

    /**
     * The tenant defaults; each argument {@code null} = unchanged, empty = back to the default. P10 — changing the
     * logo watermark is owner-only (a full-object PUT carrying the current value is accepted).
     */
    @Transactional
    public DocumentPreferences updatePreferences(Optional<InvoiceTemplate> template, Optional<TicketWidth> width,
                                                 Optional<Integer> linkDays, Optional<Boolean> watermark,
                                                 UUID actorId, String tenantSchema) {
        DocumentPreferences current = presentations.preferences();
        boolean logoWatermark = watermark == null ? current.logoWatermark() : watermark.orElse(false);
        if (logoWatermark != current.logoWatermark() && !CurrentActor.isOwner()) {
            throw DomainException.userFacing(ErrorCode.FORBIDDEN,
                    "Seul le propriétaire peut changer le logo en filigrane");
        }
        DocumentPreferences wanted = new DocumentPreferences(
                template == null ? current.template() : template.orElse(null),
                width == null ? current.ticketWidth() : width.orElse(null),
                linkDays == null ? current.publicLinkDays() : linkDays.orElse(null), logoWatermark);
        Instant now = clock.instant();
        presentations.savePreferences(wanted, actorId, now);
        events.publishEvent(new DocumentPreferencesUpdatedEvent(
                wanted.template() == null ? "Modèle Keevo" : wanted.template().label(),
                widthLabel(wanted.ticketWidth() == null ? TicketWidth.DEFAULT : wanted.ticketWidth()),
                wanted.linkDays(), wanted.logoWatermark(), actorId, tenantSchema, now));
        return presentations.preferences();
    }

    /** Cancelled invoice, converted or cancelled quote → 409 French. */
    static void assertSignable(Invoice invoice) {
        InvoiceStatus s = invoice.status();
        if (s == InvoiceStatus.CANCELLED || s == InvoiceStatus.CONVERTED) {
            throw DomainException.userFacing(ErrorCode.INVOICE_INVALID_TRANSITION,
                    invoice.isQuote() ? "Ce devis a été converti ou annulé : il ne peut plus être signé"
                            : "Cette facture est annulée : elle ne peut plus être signée",
                    Map.of("status", s.label(invoice.kind()).toLowerCase(java.util.Locale.FRENCH)));
        }
    }

    /**
     * A signature that can no longer be replaced nor removed: any signature of an issued / paid document; the client
     * signature of a quote already sent (WhatsApp sending count or public link handed out).
     */
    static boolean frozen(Invoice invoice, InvoicePresentation presentation, SignatureRole role) {
        if (invoice.status() != InvoiceStatus.DRAFT) {
            return true;
        }
        return invoice.isQuote() && role == SignatureRole.CLIENT
                && (invoice.delivery().sendCount() > 0 || presentation.linkShared());
    }

    /** « 58 mm », « 80 mm », « A4 ». */
    static String widthLabel(TicketWidth w) {
        return w == TicketWidth.A4 ? "A4" : w.code() + " mm";
    }

    private boolean sameImage(String tenantSchema, String file, StoredImage image) {
        try {
            return storage.read(tenantSchema, file)
                    .filter(stored -> java.util.Arrays.equals(stored.content(), image.content()))
                    .isPresent();
        } catch (IOException e) {
            return false;
        }
    }

    private boolean fileExists(String tenantSchema, String file) {
        try {
            return storage.read(tenantSchema, file).isPresent();
        } catch (IOException e) {
            return true; // unreadable is not missing: stays frozen
        }
    }

    private static DomainException notSigned() {
        return new DomainException(ErrorCode.INVOICE_SIGNATURE_NOT_FOUND, "No such signature");
    }

    /** {@code onCommit} after a commit, {@code onRollback} after a rollback; without a transaction: commit at once. */
    private static void onCompletion(Runnable onCommit, Runnable onRollback) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_COMMITTED) onCommit.run();
                    else if (status == STATUS_ROLLED_BACK) onRollback.run();
                }
            });
        } else {
            onCommit.run();
        }
    }
}
