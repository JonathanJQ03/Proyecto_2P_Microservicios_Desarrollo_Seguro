package ec.edu.espe.order.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class RemoveCartItemRequest {

    @NotBlank
    @Size(max = 50)
    private String sku;

    @NotNull
    @Min(1)
    @Max(100)
    private Integer quantity;
}
