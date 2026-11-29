package com.keevo.catalog.product.domain.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import java.time.Instant;

/**
 * TDD Tests for Product domain entity
 * 
 * Tests validation rules:
 * - name non-empty
 * - SKU format KEV-[A-Z0-9]{6}
 * - proper domain validation
 */
class ProductTest {
    
    @Test
    @DisplayName("Should create product with valid data")
    void should_create_product_with_valid_data() {
        // Given
        var id = UUID.randomUUID();
        var name = "Test Product";
        var description = "A test product";
        var sku = "KEV-ABC123";
        var categoryId = UUID.randomUUID();
        var archived = false;
        var status = ProductStatus.ACTIVE;
        var now = Instant.now();
        
        // When
        var product = new Product(id, name, description, sku, categoryId, null, null, null, null, archived, status, now, now);
        
        // Then
        assertEquals(id, product.getId());
        assertEquals(name, product.getName());
        assertEquals(description, product.getDescription());
        assertEquals(sku, product.getSku());
        assertEquals(categoryId, product.getCategoryId());
        assertEquals(archived, product.getArchived());
        assertEquals(status, product.getStatus());
        assertEquals(now, product.getCreatedAt());
        assertEquals(now, product.getUpdatedAt());
    }
    
    @Test
    @DisplayName("Should throw exception when name is null")
    void should_throw_exception_when_name_is_null() {
        // Given/When/Then
        assertThrows(IllegalArgumentException.class, () -> {
            new Product(
                UUID.randomUUID(),
                null, // invalid name
                "Description",
                "KEV-ABC123",
                UUID.randomUUID(),
                null, // price
                null, // buyPrice
                null, // transportCost
                null, // stockQuantity
                false,
                ProductStatus.ACTIVE,
                Instant.now(),
                Instant.now()
            );
        });
    }
    
    @Test
    @DisplayName("Should throw exception when name is empty")
    void should_throw_exception_when_name_is_empty() {
        // Given/When/Then
        assertThrows(IllegalArgumentException.class, () -> {
            new Product(
                UUID.randomUUID(),
                "", // invalid name
                "Description", 
                "KEV-ABC123",
                UUID.randomUUID(),
                null, // price
                null, // buyPrice
                null, // transportCost
                null, // stockQuantity
                false,
                ProductStatus.ACTIVE,
                Instant.now(),
                Instant.now()
            );
        });
    }
    
    @Test
    @DisplayName("Should throw exception when name is blank")
    void should_throw_exception_when_name_is_blank() {
        // Given/When/Then
        assertThrows(IllegalArgumentException.class, () -> {
            new Product(
                UUID.randomUUID(),
                "   ", // invalid name
                "Description",
                "KEV-ABC123", 
                UUID.randomUUID(),
                null, // price
                null, // buyPrice
                null, // transportCost
                null, // stockQuantity
                false,
                ProductStatus.ACTIVE,
                Instant.now(),
                Instant.now()
            );
        });
    }
    
    @Test
    @DisplayName("P07 decision 3: a free reference is accepted; one longer than 20 characters is refused")
    void should_throw_exception_when_sku_is_too_long() {
        assertDoesNotThrow(() -> new Product(UUID.randomUUID(), "Valid Name", "Description", "RIZ-LOCAL 5",
                UUID.randomUUID(), null, null, null, null, false, ProductStatus.ACTIVE, Instant.now(), Instant.now()));
        // Given/When/Then
        assertThrows(IllegalArgumentException.class, () -> {
            new Product(
                UUID.randomUUID(),
                "Valid Name",
                "Description",
                "ABCDEFGHIJKLMNOPQRSTU", // 21 characters: over products.sku VARCHAR(20)
                UUID.randomUUID(),
                null, // price
                null, // buyPrice
                null, // transportCost
                null, // stockQuantity
                false,
                ProductStatus.ACTIVE,
                Instant.now(),
                Instant.now()
            );
        });
    }
    
    @Test
    @DisplayName("Should accept valid SKU format KEV-ABC123")
    void should_accept_valid_sku_format_kev_abc123() {
        // Given/When
        var product = new Product(
            UUID.randomUUID(),
            "Valid Name",
            "Description", 
            "KEV-ABC123", // valid SKU
            UUID.randomUUID(),
            null, // price
            null, // buyPrice
            null, // transportCost
            null, // stockQuantity
            false,
            ProductStatus.ACTIVE,
            Instant.now(),
            Instant.now()
        );
        
        // Then
        assertEquals("KEV-ABC123", product.getSku());
    }
    
    @Test
    @DisplayName("Should accept valid SKU format KEV-123XYZ")
    void should_accept_valid_sku_format_kev_123xyz() {
        // Given/When
        var product = new Product(
            UUID.randomUUID(),
            "Valid Name",
            "Description",
            "KEV-123XYZ", // valid SKU with numbers first
            UUID.randomUUID(),
            null, // price
            null, // buyPrice
            null, // transportCost
            null, // stockQuantity
            false,
            ProductStatus.ACTIVE,
            Instant.now(),
            Instant.now()
        );
        
        // Then
        assertEquals("KEV-123XYZ", product.getSku());
    }
    
    @Test
    @DisplayName("Should throw exception when SKU is null")
    void should_throw_exception_when_sku_is_null() {
        // Given/When/Then
        assertThrows(IllegalArgumentException.class, () -> {
            new Product(
                UUID.randomUUID(),
                "Valid Name",
                "Description",
                null, // null SKU
                UUID.randomUUID(),
                null, // price
                null, // buyPrice
                null, // transportCost
                null, // stockQuantity
                false,
                ProductStatus.ACTIVE,
                Instant.now(),
                Instant.now()
            );
        });
    }
    
    @Test
    @DisplayName("Should accept null description")
    void should_accept_null_description() {
        // Given/When
        var product = new Product(
            UUID.randomUUID(),
            "Valid Name",
            null, // null description is allowed
            "KEV-ABC123",
            UUID.randomUUID(),
            null, // price
            null, // buyPrice
            null, // transportCost
            null, // stockQuantity
            false,
            ProductStatus.ACTIVE,
            Instant.now(),
            Instant.now()
        );
        
        // Then
        assertNull(product.getDescription());
    }
    
    @Test
    @DisplayName("Should default archived to false")
    void should_default_archived_to_false() {
        // Given/When
        var product = new Product(
            UUID.randomUUID(),
            "Valid Name",
            "Description",
            "KEV-ABC123",
            UUID.randomUUID(),
            null, // price
            null, // buyPrice
            null, // transportCost
            null, // stockQuantity
            false, // explicitly false
            ProductStatus.ACTIVE,
            Instant.now(),
            Instant.now()
        );
        
        // Then
        assertFalse(product.getArchived());
    }
    
    @Test
    @DisplayName("Should default status to ACTIVE")
    void should_default_status_to_active() {
        // Given/When
        var product = new Product(
            UUID.randomUUID(),
            "Valid Name",
            "Description",
            "KEV-ABC123",
            UUID.randomUUID(),
            null, // price
            null, // buyPrice
            null, // transportCost
            null, // stockQuantity
            false,
            ProductStatus.ACTIVE, // explicitly ACTIVE
            Instant.now(),
            Instant.now()
        );
        
        // Then
        assertEquals(ProductStatus.ACTIVE, product.getStatus());
    }
    
    // ================================
    // TDD Tests for transportCost field (Task 1.1)
    // ================================
    
    @Test
    @DisplayName("Should default transportCost to 0 when null")
    void should_default_transportCost_to_zero_when_null() {
        // Given/When
        var product = new Product(
            UUID.randomUUID(),
            "Valid Name",
            "Description",
            "KEV-ABC123",
            UUID.randomUUID(),
            1000, // price
            500,  // buyPrice
            null, // transportCost - should default to 0
            10,   // stockQuantity
            false,
            ProductStatus.ACTIVE,
            Instant.now(),
            Instant.now()
        );
        
        // Then
        assertEquals(0, product.getTransportCostValue());
    }
    
    @Test
    @DisplayName("Should accept valid positive transportCost")
    void should_accept_valid_positive_transportCost() {
        // Given
        var transportCost = 250;
        
        // When
        var product = new Product(
            UUID.randomUUID(),
            "Valid Name",
            "Description",
            "KEV-ABC123",
            UUID.randomUUID(),
            1000, // price
            500,  // buyPrice
            transportCost,
            10,   // stockQuantity
            false,
            ProductStatus.ACTIVE,
            Instant.now(),
            Instant.now()
        );
        
        // Then
        assertEquals(transportCost, product.getTransportCostValue());
    }
    
    @Test
    @DisplayName("Should accept zero transportCost")
    void should_accept_zero_transportCost() {
        // Given
        var transportCost = 0;
        
        // When
        var product = new Product(
            UUID.randomUUID(),
            "Valid Name",
            "Description",
            "KEV-ABC123",
            UUID.randomUUID(),
            1000, // price
            500,  // buyPrice
            transportCost,
            10,   // stockQuantity
            false,
            ProductStatus.ACTIVE,
            Instant.now(),
            Instant.now()
        );
        
        // Then
        assertEquals(0, product.getTransportCostValue());
    }
    
    @Test
    @DisplayName("Should throw exception when transportCost is negative")
    void should_throw_exception_when_transportCost_is_negative() {
        // Given/When/Then
        assertThrows(IllegalArgumentException.class, () -> {
            new Product(
                UUID.randomUUID(),
                "Valid Name",
                "Description",
                "KEV-ABC123",
                UUID.randomUUID(),
                1000, // price
                500,  // buyPrice
                -100, // INVALID negative transportCost
                10,   // stockQuantity
                false,
                ProductStatus.ACTIVE,
                Instant.now(),
                Instant.now()
            );
        });
    }

    // ── Story 2.3 — minimumThreshold tests ───────────────────────────────────

    @Test
    @DisplayName("Should create product with valid minimum threshold")
    void should_create_product_with_valid_minimum_threshold() {
        // Given
        var id = UUID.randomUUID();
        var now = Instant.now();

        // When — use overloaded constructor with minimumThreshold
        var product = new Product(id, "Test", null, "KEV-ABC123", null,
            1000, 500, 100, 10, false, ProductStatus.ACTIVE, 5, now, now);

        // Then
        assertEquals(5, product.getMinimumThreshold());
    }

    @Test
    @DisplayName("Should default minimum threshold to 0 when not provided")
    void should_default_minimum_threshold_to_zero() {
        // Given
        var id = UUID.randomUUID();
        var now = Instant.now();

        // When — use legacy constructor (no minimumThreshold param)
        var product = new Product(id, "Test", null, "KEV-ABC123", null,
            1000, 500, 100, 10, false, ProductStatus.ACTIVE, now, now);

        // Then
        assertEquals(0, product.getMinimumThreshold());
    }

    @Test
    @DisplayName("Should reject negative minimum threshold")
    void should_reject_negative_minimum_threshold() {
        // Given / When / Then
        assertThrows(IllegalArgumentException.class, () -> {
            new Product(
                UUID.randomUUID(),
                "Valid Name",
                "Description",
                "KEV-ABC123",
                UUID.randomUUID(),
                1000, 500, 100,
                10,   // stockQuantity
                false,
                ProductStatus.ACTIVE,
                -1,   // INVALID negative minimumThreshold
                Instant.now(),
                Instant.now()
            );
        });
    }

    @Test
    @DisplayName("Should accept zero minimum threshold")
    void should_accept_zero_minimum_threshold() {
        var now = Instant.now();
        // zero threshold = no alerts configured
        var product = new Product(UUID.randomUUID(), "P", null, "KEV-ABC123", null,
            0, 0, 0, 0, false, ProductStatus.ACTIVE, 0, now, now);
        assertEquals(0, product.getMinimumThreshold());
    }
}