package ec.edu.espe.order.repository;

import ec.edu.espe.order.entity.KnownUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface KnownUserRepository extends JpaRepository<KnownUser, UUID> {
}
