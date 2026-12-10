package ec.edu.espe.order.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class OrderAuditResponse {
    private final UUID id;
    private final UUID orderId;
    private final UUID actorId;
    private final String actorUsername;
    private final String actorRole;
    private final String action;
    private final String previousStatus;
    private final String newStatus;
    private final BigDecimal total;
    private final UUID customerId;
    private final String customerUsername;
    private final String reason;
    private final Instant createdAt;
}
