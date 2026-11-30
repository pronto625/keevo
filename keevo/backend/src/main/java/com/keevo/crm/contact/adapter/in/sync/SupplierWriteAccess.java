package com.keevo.crm.contact.adapter.in.sync;

import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.security.CurrentActor;

/**
 * P09 — supplier writes received through sync follow the REST rule: OWNER and MANAGER only.
 * Checked before any read so a refused operation touches nothing.
 */
final class SupplierWriteAccess {

    static final String MESSAGE = "Seuls le propriétaire et le gérant gèrent les fournisseurs";

    private SupplierWriteAccess() {
    }

    /** @throws DomainException FORBIDDEN unless the actor is an OWNER or a MANAGER */
    static void require() {
        if (!CurrentActor.isOwner() && !CurrentActor.isManager()) {
            throw new DomainException(ErrorCode.FORBIDDEN, MESSAGE);
        }
    }
}
