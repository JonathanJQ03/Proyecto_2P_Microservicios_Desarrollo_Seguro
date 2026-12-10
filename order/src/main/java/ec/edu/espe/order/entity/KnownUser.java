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

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "known_users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class KnownUser {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", nullable = false, updatable = false, columnDefinition = "char(36)")
    private UUID userId;

    @Column(name = "username", nullable = false, length = 50)
    private String username;

    @Column(name = "email", nullable = false, length = 150)
    private String email;

    @Column(name = "roles", nullable = false, length = 255)
    private String roles;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt;
}
