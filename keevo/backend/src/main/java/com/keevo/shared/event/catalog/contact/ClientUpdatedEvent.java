package com.keevo.shared.event.catalog.contact;

import com.keevo.shared.event.catalog.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * P07 — a client's details changed (name, phone, e-mail, remarks, Bref profile fields). {@code before} /
 * {@code after} hold only the changed fields. Consumed by AuditEventListener (CLIENT_UPDATED « Client modifié »). A
 * change of store keeps its own event ({@link ClientStoreChangedEvent}).
 */
public record ClientUpdatedEvent(
        UUID clientId,
        String name,
        Map<String, Object> before,
        Map<String, Object> after,
        UUID storeId,
        UUID actorId,
        String tenantId,
        Instant occurredAt
) implements DomainEvent {}
