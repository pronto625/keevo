package com.keevo.sync.sync.adapter.in.rest;

import java.util.Set;

/** Test bridge to the package-private {@code SyncController.entityKeys} (Story P04). */
public final class SyncControllerEntityKeysAccess {

    private SyncControllerEntityKeysAccess() {
    }

    public static Set<String> parse(String entities) {
        return SyncController.entityKeys(entities);
    }
}
