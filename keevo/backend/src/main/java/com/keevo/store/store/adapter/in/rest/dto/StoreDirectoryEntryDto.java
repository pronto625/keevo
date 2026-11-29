package com.keevo.store.store.adapter.in.rest.dto;

import com.keevo.store.api.StoreType;
import com.keevo.store.store.domain.model.Store;

import java.util.UUID;

/**
 * StoreDirectoryEntryDto — one active store of the company in the directory read by every tenant role
 * ({@code GET /api/v1/stores/directory}): id, name and type only — never the address, phone or figures.
 */
public record StoreDirectoryEntryDto(UUID id, String name, StoreType type) {
    public static StoreDirectoryEntryDto fromDomain(Store store) {
        return new StoreDirectoryEntryDto(store.id(), store.name(), store.type());
    }
}
