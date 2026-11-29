package com.keevo.catalog.product.application.usecase;

import com.keevo.catalog.product.domain.entity.Product;
import com.keevo.catalog.product.domain.port.out.ProductRepository;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * P05 (K12) — the product reference rules shared by the creation and the update (REST and sync both go through those
 * use cases): a reference too long and a reference already used are refused with a French {@code VALIDATION_ERROR}
 * (422; in sync, {@code REJECTED VALIDATION_ERROR} with the message in {@code conflictData}), never a 500 and never the
 * word « SKU ». P07 decision 3: the reference is free text (trimmed, upper-cased, ≤ 20 characters); only the length is
 * refused ({@code PRODUCT_SKU_INVALID_FORMAT} is kept as the reason code of that refusal).
 */
final class ProductReferenceRules {

    static final String INVALID_FORMAT_MESSAGE =
            "La référence ne doit pas dépasser " + Product.MAX_SKU_LENGTH + " caractères";
    static final String REASON_INVALID_FORMAT = "PRODUCT_SKU_INVALID_FORMAT";
    static final String REASON_ALREADY_EXISTS = "PRODUCT_SKU_ALREADY_EXISTS";

    private ProductReferenceRules() {
    }

    /** Refuses a reference longer than the column (P07: any other text is accepted). */
    static void requireValidFormat(String sku) {
        if (sku == null || !Product.isValidSku(sku)) {
            throw DomainException.userFacing(ErrorCode.VALIDATION_ERROR, INVALID_FORMAT_MESSAGE,
                    details(REASON_INVALID_FORMAT));
        }
    }

    /**
     * Refuses a reference already carried by another product (one indexed read), naming that product:
     * « Cette référence est déjà utilisée par Savon ».
     */
    static void requireUnused(ProductRepository products, String sku, UUID selfId) {
        products.findBySku(sku)
                .filter(other -> selfId == null || !selfId.equals(other.getId()))
                .ifPresent(other -> {
                    throw DomainException.userFacing(ErrorCode.VALIDATION_ERROR,
                            "Cette référence est déjà utilisée par " + other.getName(),
                            details(REASON_ALREADY_EXISTS));
                });
    }

    private static Map<String, Object> details(String reason) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("reason", reason);
        details.put("field", "sku");
        return details;
    }
}
