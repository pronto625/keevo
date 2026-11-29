package com.keevo.catalog.product.adapter.in.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Request DTO for updating an existing product
 * 
 * All fields are optional - partial updates supported
 */
public record UpdateProductRequestDto(
        @Size(min = 1, max = 100, message = "Le nom du produit doit contenir entre 1 et 100 caractères")
        String name,
        
        @Size(max = 500, message = "La description ne peut pas dépasser 500 caractères")
        String description,
        
        @Size(min = 10, max = 10, message = "La référence doit respecter le format KEV-XXXXXX")
        String sku,
        
        UUID categoryId,
        
        @Min(value = 0, message = "Le prix ne peut pas être négatif")
        Integer price,
        
        @Min(value = 0, message = "Le prix d'achat ne peut pas être négatif")
        Integer buyPrice,
        
        @Min(value = 0, message = "Le coût de transport ne peut pas être négatif")
        Integer transportCost,
        
        @Min(value = 0, message = "Le stock ne peut pas être négatif")
        Integer stockQuantity,

        /// Story 17.12 — optional stock tracking; absent → unchanged. A change is OWNER-only (403 otherwise),
        /// audited, and never takes a starting quantity (use PUT /api/v1/products/{id}/stock-tracking for that).
        Boolean trackStock,

        /// Story 20.1 — optional free reference or barcode (absent → none / unchanged; blank → cleared). Its length
        /// (≤ 100 once trimmed, else 422) is checked by the use case (ProductKeys.cleanBarcode), not on the raw value.
        String barcode
) {}