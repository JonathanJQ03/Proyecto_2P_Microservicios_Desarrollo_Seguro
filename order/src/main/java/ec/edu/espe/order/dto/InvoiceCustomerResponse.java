package ec.edu.espe.order.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class InvoiceCustomerResponse {
    private final UUID id;
    private final String username;
    private final String email;
}
