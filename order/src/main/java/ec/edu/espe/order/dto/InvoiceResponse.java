package ec.edu.espe.order.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class InvoiceResponse {
    private final UUID invoiceId;
    private final String invoiceNumber;
    private final UUID orderId;
    private final String status;
    private final String statusCode;
    private final Instant issuedAt;
    private final Instant updatedAt;
    private final InvoiceCustomerResponse customer;
    private final List<InvoiceItemResponse> items;
    private final BigDecimal subtotal;
    private final BigDecimal tax;
    private final BigDecimal total;
    private final String observations;
    private final String acceptedBy;
    private final Instant acceptedAt;
    private final String rejectedBy;
    private final Instant rejectedAt;
    private final String rejectionReason;
}
