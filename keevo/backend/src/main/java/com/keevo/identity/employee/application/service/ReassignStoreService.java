package com.keevo.identity.employee.application.service;

import com.keevo.identity.employee.domain.event.EmployeeStoreReassignedEvent;
import com.keevo.identity.employee.domain.model.Employee;
import com.keevo.identity.employee.domain.port.in.ReassignStoreCommand;
import com.keevo.identity.employee.domain.port.in.ReassignStoreUseCase;
import com.keevo.identity.employee.domain.port.out.EmployeeRepository;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * ReassignStoreService — Reassigns an employee to a different store (Story 3.5 AC6).
 *
 * <p>Story 19.7b — the plan's per-store employee limit of the target store applies ({@link StoreEmployeeLimit}).
 */
@Service
public class ReassignStoreService implements ReassignStoreUseCase {

    private final EmployeeRepository employeeRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final StoreEmployeeLimit storeEmployeeLimit;

    public ReassignStoreService(EmployeeRepository employeeRepository,
                                 ApplicationEventPublisher eventPublisher,
                                 StoreEmployeeLimit storeEmployeeLimit) {
        this.employeeRepository = employeeRepository;
        this.eventPublisher = eventPublisher;
        this.storeEmployeeLimit = storeEmployeeLimit;
    }

    @Override
    @Transactional
    public Employee execute(ReassignStoreCommand command) {
        // 1. Load employee
        Employee employee = employeeRepository.findById(command.employeeId())
                .orElseThrow(() -> new DomainException(ErrorCode.EMPLOYEE_NOT_FOUND));

        UUID oldStoreId = employee.getStoreId();
        storeEmployeeLimit.checkMove(employee, command.newStoreId()); // 19.7b — per-store limit

        // 2. Update store assignment
        Employee updated = employeeRepository.updateStoreId(command.employeeId(), command.newStoreId());

        // 3. No session revocation (Story 16.11): the store is read from the database on every
        //    request (access state, evicted on all instances by the repository write), so the
        //    employee works in the new store at the next request. STORE_REASSIGNED only remains
        //    for tokens carrying a legacy storeId claim (installed V1 apps), which then renew.

        // 4. Publish event
        eventPublisher.publishEvent(new EmployeeStoreReassignedEvent(
                command.actorId(), command.employeeId(),
                oldStoreId, command.newStoreId(), Instant.now()));
        // P07 — the store change in the company's history (« Employé modifié — Boutique »), as the REST update does
        if (!java.util.Objects.equals(oldStoreId, command.newStoreId())) {
            eventPublisher.publishEvent(new com.keevo.shared.event.catalog.employee.EmployeeUpdatedEvent(
                    command.actorId(), com.keevo.shared.infrastructure.persistence.TenantContext.getCurrentTenant(),
                    command.employeeId(), java.util.List.of("storeId"), Instant.now()));
        }

        return updated;
    }
}
