package ec.edu.espe.order.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "known_products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class KnownProduct {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "product_id", nullable = false, updatable = false, columnDefinition = "char(36)")
    private UUID productId;

    @Column(name = "sku", nullable = false, length = 50)
    private String sku;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "price", nullable = false, precision = 14, scale = 2)
    private BigDecimal price;

    @Column(name = "stock_available", nullable = false)
    private Integer stockAvailable;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt;
}
