package ec.edu.espe.order.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class OrderOperationResponse {
    private final String message;
    private final OrderResponse order;
    private final OrderAuditResponse audit;
}
