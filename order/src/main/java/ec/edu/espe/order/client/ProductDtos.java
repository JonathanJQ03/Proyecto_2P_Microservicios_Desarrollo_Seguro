package ec.edu.espe.order.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ProductDtos {

    private ProductDtos() {
    }

    public record ReserveItem(
            UUID productId,
            Integer quantity
    ) {
    }

    public record ReserveRequest(
            UUID orderId,
            UUID userId,
            List<ReserveItem> items
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReservedItem(
            UUID reservationId,
            UUID productId,
            String productSku,
            String productName,
            BigDecimal unitPrice,
            Integer quantity,
            Integer remainingStock
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReserveResponse(
            UUID reservationGroupId,
            UUID orderId,
            String status,
            Instant expiresAt,
            List<ReservedItem> items
    ) {
    }

    public record ReleaseRequest(
            List<UUID> reservationIds
    ) {
    }

    public record ConfirmRequest(
            UUID orderId
    ) {
    }

    public record ResolveItem(
            UUID productId,
            String sku,
            String nombre
    ) {
    }

    public record ResolveRequest(
            List<ResolveItem> items
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ResolvedProduct(
            UUID productId,
            String sku,
            String nombre,
            BigDecimal precioVenta,
            Integer stock
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ResolveResponse(
            List<ResolvedProduct> items
    ) {
    }
}
