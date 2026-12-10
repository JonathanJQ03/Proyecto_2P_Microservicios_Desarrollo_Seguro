package ec.edu.espe.order.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "order_items",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_order_item", columnNames = {"order_id", "product_id"})
        },
        indexes = @Index(name = "idx_order_item_product_id", columnList = "product_id")
)
@Check(constraints = "quantity > 0 AND quantity <= 100 AND unit_price >= 0 AND subtotal >= 0")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, updatable = false, columnDefinition = "char(36)")
    private UUID Id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_items_order")
    )
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "product_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_order_item_known_product")
    )
    private KnownProduct product;

    @Column(name = "product_name", length = 150, nullable = false)
    private String productName;

    @Column(name = "product_sku", length = 50, nullable = false)
    private String productSku;

    @Column(name = "unit_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "subtotal", nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "reservation_id", columnDefinition = "char(36)")
    private UUID reservationId;

    @Column(name = "remaining_stock")
    private Integer remainingStock;

    public UUID getProductId() {
        return product == null ? null : product.getProductId();
    }
}
