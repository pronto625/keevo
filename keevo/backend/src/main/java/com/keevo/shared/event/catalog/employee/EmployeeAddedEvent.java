package com.keevo.shared.event.catalog.employee;

import com.keevo.shared.event.catalog.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * P07 — a member was added to the team by the owner or a manager (« Employé ajouté », V1 parity). Consumed by
 * AuditEventListener (EMPLOYEE_CREATED): the member's name, store and role, never his phone.
 *
 * @param role the membership role code ({@code MANAGER}, {@code EMPLOYEE}, {@code VIEWER}), null when unknown
 */
public record EmployeeAddedEvent(
        UUID actorId,
        String tenantId,
        UUID employeeId,
        String fullName,
        UUID storeId,
        String role,
        Instant occurredAt
) implements DomainEvent {}
