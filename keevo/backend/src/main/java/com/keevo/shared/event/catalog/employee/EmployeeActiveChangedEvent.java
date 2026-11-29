package com.keevo.shared.event.catalog.employee;

import com.keevo.shared.event.catalog.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * P07 — a member was deactivated (sessions closed) or reactivated. Consumed by AuditEventListener
 * (EMPLOYEE_DEACTIVATED « Employé désactivé » / EMPLOYEE_REACTIVATED « Employé réactivé »).
 */
public record EmployeeActiveChangedEvent(
        UUID actorId,
        String tenantId,
        UUID employeeId,
        String fullName,
        boolean active,
        Instant occurredAt
) implements DomainEvent {}
