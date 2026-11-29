package com.keevo.catalog.product.adapter.out.csv;

import com.keevo.catalog.product.adapter.out.csv.validator.*;
import com.keevo.catalog.product.application.dto.CsvColumnMapping;
import com.keevo.catalog.product.application.usecase.CreateProductUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import com.keevo.catalog.product.domain.entity.Product;

/**
 * ProductCsvRowFactory — Factory Method that creates {@link CreateProductUseCase.CreateProductDto}
 * from a raw CSV row map and a column mapping.
 *
 * <p>GoF Pattern: <b>Factory Method</b> — encapsulates row-to-domain transformation.
 * {@code ImportCsvProductsUseCase} stays free of mapping logic and delegates here.
 *
 * <p>GoF dependency: uses <b>Strategy</b> validators ({@link CsvColumnValidator}) for each field.
 */
@Component
public class ProductCsvRowFactory {

    private static final String SKU_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    /**
     * J12 — French label of each imported field, used as the error column AND inside the
     * message shown on the import result screen (never the raw key such as « prix_vente »).
     */
    public static final String LABEL_NAME = "Nom";

    private final RequiredStringValidator  requiredString  = new RequiredStringValidator();
    private final PositiveIntegerValidator positiveInteger = new PositiveIntegerValidator();
    private final OptionalIntegerValidator optionalInteger = new OptionalIntegerValidator();
    private final OptionalStringValidator  optionalString  = new OptionalStringValidator();
    private final OptionalYesNoValidator   optionalYesNo   = new OptionalYesNoValidator();

    /**
     * Create a {@link CreateProductUseCase.CreateProductDto} from a single CSV row.
     *
     * @param row               header→value map for this row
     * @param mapping           column mapping (required + optional field names)
     * @param lineNumber        1-based data line number for error reporting
     * @param actorId           actor performing the import
     * @param categoryNameToId  tenant category name (lower-cased) → UUID map for category matching
     * @return populated DTO, never null
     * @throws CsvValidationException if a required field is invalid
     */
    public CreateProductUseCase.CreateProductDto fromRow(
            Map<String, String> row,
            CsvColumnMapping mapping,
            int lineNumber,
            UUID actorId,
            Map<String, UUID> categoryNameToId) {

        // Required fields
        String name       = requiredString.validate(  get(row, mapping.nameColumn()),  lineNumber, LABEL_NAME);
        int    priceVente = positiveInteger.validate( get(row, mapping.priceColumn()), lineNumber, "Prix de vente");

        // Optional fields
        int buyPrice      = optionalInteger.validate( get(row, mapping.buyPriceColumn()),      lineNumber, "Prix d'achat");
        int transportCost = optionalInteger.validate( get(row, mapping.transportCostColumn()), lineNumber, "Coût de transport");
        int initialQty    = optionalInteger.validate( get(row, mapping.quantityColumn()),      lineNumber, "Quantité initiale");
        String rawSku     = optionalString.validate(  get(row, mapping.skuColumn()),           lineNumber, "SKU");

        // SKU: a typed reference is kept (P07 decision 3: free text, trimmed, upper-cased); absent or blank →
        // generated; longer than 20 characters → this line is refused in French (never replaced silently)
        String typedSku = Product.normalizeSku(rawSku);
        if (typedSku != null && typedSku.length() > Product.MAX_SKU_LENGTH) {
            throw new CsvValidationException(lineNumber, "Référence",
                    "La référence ne doit pas dépasser " + Product.MAX_SKU_LENGTH + " caractères");
        }
        String sku = typedSku != null ? typedSku : generateSku();

        // Category matching (case-insensitive)
        UUID categoryId = null;
        String rawCategory = optionalString.validate(get(row, mapping.categoryColumn()), lineNumber, "Catégorie");
        if (rawCategory != null && categoryNameToId != null) {
            categoryId = categoryNameToId.get(rawCategory.toLowerCase());
        }

        // threshold
        int threshold = optionalInteger.validate(get(row, mapping.thresholdColumn()), lineNumber, "Seuil minimum");

        // Story 17.12 — stock tracking: optional « suivi_stock » column (oui/non), blank or absent → tracked
        String trackColumn = mapping.trackStockColumn() != null
                ? mapping.trackStockColumn() : CsvColumnMapping.DEFAULT_TRACK_STOCK_COLUMN;
        Boolean tracked = optionalYesNo.validate(getIgnoringCase(row, trackColumn), lineNumber, "Suivi du stock");
        boolean trackStock = tracked == null || tracked;

        return new CreateProductUseCase.CreateProductDto(
                name,
                null,           // description — not in CSV
                sku,
                categoryId,
                priceVente,
                buyPrice,
                transportCost,
                initialQty,
                actorId,
                threshold,
                null,           // status — ACTIVE
                null, null, null, // actorRole / actorName / storeName — set by the import use case if needed
                null,           // clientId — server-generated
                trackStock
        );
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /** Safe getter: returns null if columnName is null or not present in row */
    private String get(Map<String, String> row, String columnName) {
        if (columnName == null || row == null) return null;
        return row.get(columnName);
    }

    /** Story 17.12 — header matched case-insensitively and trimmed (« Suivi_Stock », « SUIVI_STOCK »…). */
    private String getIgnoringCase(Map<String, String> row, String columnName) {
        if (columnName == null || row == null) return null;
        String exact = row.get(columnName);
        if (exact != null) return exact;
        String wanted = columnName.trim();
        for (Map.Entry<String, String> e : row.entrySet()) {
            if (e.getKey() != null && e.getKey().trim().equalsIgnoreCase(wanted)) return e.getValue();
        }
        return null;
    }

    private String generateSku() {
        StringBuilder sb = new StringBuilder("KEV-");
        for (int i = 0; i < 6; i++) {
            sb.append(SKU_CHARS.charAt(ThreadLocalRandom.current().nextInt(SKU_CHARS.length())));
        }
        return sb.toString();
    }
}
