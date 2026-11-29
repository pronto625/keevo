package com.keevo.messaging.notification.application.listener;

import com.keevo.shared.module.ModuleScoped;
import com.keevo.messaging.notification.application.strategy.AutoReportStrategy;
import com.keevo.messaging.notification.application.strategy.ClosureReportStrategy;
import com.keevo.messaging.notification.application.strategy.ManualReportStrategy;
import com.keevo.shared.event.catalog.sale.DayClosedEvent;
import com.keevo.identity.api.OwnerRecipientResolver;
import com.keevo.shared.capability.notification.PlatformMessageKind;
import com.keevo.shared.capability.notification.PlatformWhatsAppMessage;
import com.keevo.shared.capability.notification.WhatsAppSender;
import com.keevo.shared.event.DeliverOnce;
import com.keevo.shared.event.DeliveryFailedException;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.store.api.StoreQueryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Optional;

/**
 * DayClosureWhatsAppListener — GoF Observer pattern, listens to DayClosedEvent.
 * Story 4.4 — Clôture Journalière & Historique des Ventes
 * Story 12.3 — Moved from commerce to messaging with its report strategies: it consumes the catalogue
 * {@link DayClosedEvent} and sends through the core notification capability {@link WhatsAppSender} (implemented by messaging), so commerce no longer
 * depends on messaging. Same bean condition, same phase, same texts.
 *
 * <p>Builds and sends WhatsApp report to the closing tenant's owner using ClosureReportStrategy.
 *
 * <p>v1s-14-16: the recipient is only ever the phone of the OWNER of {@code event.tenantId()}
 * (same rule as ReportHistoryService, v1s-15-7 D1). No owner / no phone → no send, warn only.
 * Runs AFTER_COMMIT of CloseDayService's transaction: no report for a rolled-back closure, and
 * nothing here (lookup, store read, send) can poison or roll back the closure. Every runtime
 * exception is caught and logged. TenantContext is set to {@code event.tenantId()} around the
 * store lookup (other AFTER_COMMIT listeners may have cleared it) and restored afterwards.
 *
 * <p>Story 12.4: still synchronous (ruling R1), recorded by the publication registry.
 * {@link DeliverOnce}: a replay never sends the report twice. A provider failure on the send is rethrown
 * as {@link DeliveryFailedException} (ruling R2) so the publication stays incomplete and is retried; an
 * after-commit exception never reaches CloseDayService (Spring logs it after the commit).
 *
 * <p>Note: with keevo.reporting.legacy-listener=true the owner receives this legacy report IN
 * ADDITION to the EndOfDayReportListener report (double send).
 *
 * <p>DEPRECATED by story 7.2 — replaced by EndOfDayReportListener.
 * Disabled by default; re-enable with keevo.reporting.legacy-listener=true.
 */
@ConditionalOnProperty(name = "keevo.reporting.legacy-listener", havingValue = "true", matchIfMissing = false)
// Story 19.13 — nothing runs for a tenant whose owner disabled « pos » (state DISABLED)
@ModuleScoped("pos")
@Component
public class DayClosureWhatsAppListener {

    private static final Logger log = LoggerFactory.getLogger(DayClosureWhatsAppListener.class);

    private final WhatsAppSender whatsAppSender;
    private final StoreQueryPort storeQuery;
    private final OwnerRecipientResolver ownerRecipientResolver;
    private final ClosureReportStrategy manualReportStrategy;
    private final ClosureReportStrategy autoReportStrategy;

    public DayClosureWhatsAppListener(WhatsAppSender whatsAppSender,
                                      StoreQueryPort storeQuery,
                                      OwnerRecipientResolver ownerRecipientResolver) {
        this.whatsAppSender = whatsAppSender;
        this.storeQuery = storeQuery;
        this.ownerRecipientResolver = ownerRecipientResolver;
        this.manualReportStrategy = new ManualReportStrategy();
        this.autoReportStrategy = new AutoReportStrategy();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @DeliverOnce
    public void onDayClosed(DayClosedEvent event) {
        String previousTenant = TenantContext.getCurrentTenant();
        try {
            log.info("DayClosedEvent received: storeId={}, isAutomatic={}",
                    event.storeId(), event.isAutomatic());
            if (event.silent()) {
                log.info("Day-closure WhatsApp skipped: past day caught up (storeId={})", event.storeId());
                return; // P07 decision 4 — only the latest day of a catch-up is sent
            }

            // v1s-14-16 / v1s-14-17: owner check before building the report — never a fallback recipient.
            // The resolver returns empty for a null/blank tenant, a missing owner or an unusable phone.
            Optional<String> ownerPhone = ownerRecipientResolver.resolveOwnerWhatsAppPhone(event.tenantId());
            if (ownerPhone.isEmpty()) {
                log.warn("Day-closure WhatsApp report skipped for tenant={} storeId={}: no owner WhatsApp phone",
                        event.tenantId(), event.storeId());
                return;
            }

            TenantContext.setCurrentTenant(event.tenantId());
            String storeName = storeQuery.findById(TenantContext.getCurrentTenant(), event.storeId())
                    .map(s -> s.name())
                    .orElse("Boutique #" + event.storeId().toString().substring(0, 8));

            // MVP: employee name from phone (User.fullName not available in this story)
            String employeeName = "Employé";

            ClosureReportStrategy strategy = event.isAutomatic() ? autoReportStrategy : manualReportStrategy;
            String report = strategy.buildReport(event, storeName, employeeName);

            try {
                whatsAppSender.sendNotification(ownerPhone.get(), PlatformWhatsAppMessage.detail(PlatformMessageKind.DAY_CLOSURE, report));
            } catch (RuntimeException e) {
                throw new DeliveryFailedException("Day-closure WhatsApp report send failed", e);
            }
        } catch (DeliveryFailedException e) {
            log.warn("Day-closure WhatsApp report send failed for tenant={} storeId={}: {} — will be retried",
                    event.tenantId(), event.storeId(), e.getCause().getMessage());
            throw e;
        } catch (RuntimeException e) {
            // Closure is already committed (AFTER_COMMIT): log and skip, never propagate.
            log.warn("Day-closure WhatsApp report failed for tenant={} storeId={}: {}: {}",
                    event.tenantId(), event.storeId(), e.getClass().getSimpleName(), e.getMessage(), e);
        } finally {
            if (previousTenant != null) {
                TenantContext.setCurrentTenant(previousTenant);
            } else {
                TenantContext.clear();
            }
        }
    }
}
