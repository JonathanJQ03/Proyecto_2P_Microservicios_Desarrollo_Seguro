package ec.edu.espe.order.dto;

public record OrderAuditContext(
        String ip,
        String userAgent,
        String requestId
) {
}
